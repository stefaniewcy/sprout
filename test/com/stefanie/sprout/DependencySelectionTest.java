package com.stefanie.sprout;

import java.awt.Component;
import java.awt.Container;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import javax.swing.JCheckBox;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

public final class DependencySelectionTest {
    private static final class OfflineBuilder extends SpringBootModuleBuilder {
        @Override void ensureLoading() {}
    }

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                OfflineBuilder builder = new OfflineBuilder();
                Initializr.Metadata md = new Initializr.Metadata();
                Initializr.Group group = new Initializr.Group("Web");
                group.items.add(new Initializr.Option("web", "Spring Web"));
                group.items.add(new Initializr.Option("webflux", "Spring Reactive Web"));
                md.groups.add(group);
                Field metadata = SpringBootModuleBuilder.class.getDeclaredField("metadata");
                metadata.setAccessible(true);
                metadata.set(builder, md);
                Method defaults = SpringBootModuleBuilder.class.getDeclaredMethod("applyDefaults");
                defaults.setAccessible(true);
                defaults.invoke(builder);
                check(builder.isDependencySelected("web"), "Spring Web must be selected by default");
                var panel = builder.createDependenciesPanel();
                Method rebuild = panel.getClass().getDeclaredMethod("rebuild");
                rebuild.setAccessible(true);
                rebuild.invoke(panel);
                JPanel available = (JPanel) field(panel, "availablePanel");
                JPanel selected = (JPanel) field(panel, "selectedPanel");
                check(box(available, "web") == null && box(selected, "web") != null, "selected Web must be in right column only");
                box(available, "webflux").doClick();
                check(box(available, "webflux") == null && box(selected, "webflux") != null, "checking moves a candidate right");
                JTextField search = (JTextField) field(panel, "searchField");
                search.setText("does-not-match");
                check(box(selected, "web") != null && box(selected, "webflux") != null, "search must never hide selected items");
                box(selected, "webflux").doClick();
                panel.updateDataModel();
                check(builder.isDependencySelected("web") && !builder.isDependencySelected("webflux"), "search must preserve other selections");
                search.setText("");
                check(box(available, "webflux") != null, "unchecking returns to candidates");
                box(selected, "web").doClick();
                defaults.invoke(builder);
                check(!builder.isDependencySelected("web"), "default selection must not override user deselection");
                System.out.println("PASS: default Web, two columns, immediate movement, search isolation, deselection preserved");
            } catch (Exception e) { throw new RuntimeException(e); }
        });
    }

    private static Object field(Object object, String name) throws Exception {
        Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }
    private static JCheckBox box(Component component, String id) {
        if (component instanceof JCheckBox && id.equals(((JCheckBox) component).getToolTipText())) return (JCheckBox) component;
        if (component instanceof Container) for (Component child : ((Container) component).getComponents()) {
            JCheckBox result = box(child, id);
            if (result != null) return result;
        }
        return null;
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
