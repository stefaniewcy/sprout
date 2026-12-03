package com.stefanie.sprout;

import com.intellij.ide.util.projectWizard.ModuleWizardStep;
import com.intellij.openapi.Disposable;
import javax.swing.JComponent;
import javax.swing.JComboBox;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.lang.reflect.Field;
import java.nio.file.Paths;

/** Uses the installed IDEA API without opening the IDE or accessing the network. */
public final class WizardPanelTest {
    private static final class OfflineBuilder extends SpringBootModuleBuilder {
        @Override void ensureLoading() { /* Deterministic: do not fetch Initializr metadata. */ }
    }
    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                OfflineBuilder builder = new OfflineBuilder();
                Disposable disposable = () -> {};
                ModuleWizardStep step = builder.getCustomOptionsStep(null, disposable);
                check(step != null, "New Project first page must receive a custom options step");
                JComponent component = step.getComponent();
                check(component != null, "custom step must return its complete Swing panel");
                check(count(component, JTextField.class) >= 5, "name/location/group/artifact/search fields must be attached");
                check(count(component, JComboBox.class) == 5, "Boot/Java/build/language/packaging selectors must be attached");
                check(count(component, JScrollPane.class) >= 1, "dependency chooser must be attached to the first page");
                check(component.getPreferredSize().height > 100, "panel must have a non-collapsed preferred height");
                check(builder.createWizardSteps(null, null).length == 0, "additional wizard steps must not repeat the first-page form");
                check(builder.modifySettingsStep(null) == null, "later settings page must not rebuild or reparent the form");
                field(step, "nameField").setText("wizard-panel-test");
                field(step, "locationField").setText(System.getProperty("java.io.tmpdir"));
                field(step, "groupField").setText("cn.stefanie");
                field(step, "artifactField").setText("wizard-panel-test");
                step.updateDataModel();
                check("wizard-panel-test".equals(builder.getName()), "wizard lifecycle must write project name back to builder");
                check(Paths.get(builder.getContentEntryPath()).equals(Paths.get(System.getProperty("java.io.tmpdir"), "wizard-panel-test")), "wizard lifecycle must write location back to builder");
                check(!field(step, "locationField").getText().isEmpty(), "original fields must remain in the same panel");
                SpringBootModuleBuilder.SettingsPanel dialogForm = builder.createSettingsPanel("dialog-project", System.getProperty("java.io.tmpdir"));
                check(count(dialogForm.getComponent(), JComboBox.class) == 5, "standalone dialog form must still work");
                System.out.println("PASS: first-page custom step, complete non-collapsed form, dependency panel, no duplicate steps, model writeback, standalone dialog form");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }
    private static JTextField field(ModuleWizardStep step, String name) throws Exception {
        Field field = step.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (JTextField) field.get(step);
    }
    private static int count(Component component, Class<?> type) {
        int total = type.isInstance(component) ? 1 : 0;
        if (component instanceof Container) for (Component child : ((Container) component).getComponents()) total += count(child, type);
        return total;
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
