package com.stefanie.sprout;

import javax.swing.*;
import javax.swing.tree.*;
import java.awt.*;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.*;
import java.util.List;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

public final class DependencySelectionTest {
    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                Initializr.Metadata md = new Initializr.Metadata();
                group(md, "Developer Tools", new Initializr.Option("devtools", "DevTools"));
                group(md, "Web", new Initializr.Option("web", "Spring Web", "REST applications using MVC", "", List.of(new Initializr.DocLink("Reference", "https://docs.spring.io/{bootVersion}/web"))), new Initializr.Option("webflux", "Reactive Web"));
                group(md, "SQL", new Initializr.Option("limited", "Limited SQL", "Version restricted", "[4.0.0,4.3.0-M1)", List.of()));
                group(md, "NoSQL", new Initializr.Option("redis", "Redis", "Cache and data structures", "", List.of()));
                Set<String> selected = new LinkedHashSet<>(List.of("web"));
                DependencyPicker picker = new DependencyPicker(selected, () -> {});
                check(picker.validationError() != null, "must not generate while metadata is loading");
                picker.setMetadata(md, "4.2.0", "test");
                check(picker.tree.isExpanded(category(picker, "Web")), "Web category must be expanded initially");
                check(groupName(picker, 0).equals("Developer Tools"), "preserve official category order");
                check(picker.description.getText().contains("REST applications"), "default focus must show Web introduction");
                check(picker.description.getText().contains("4.2.0/web"), "resolve reference URL template");
                picker.focus("webflux");
                check(!selected.contains("webflux"), "focus must not select the dependency");
                picker.toggle("webflux");
                check(selected.contains("webflux") && removeButton(picker, "webflux") != null, "checkbox selection must appear in chosen list");
                picker.searchField.setText("does-not-match");
                check(root(picker).getChildCount() == 0, "search must filter the category tree");
                check(removeButton(picker, "web") != null && removeButton(picker, "webflux") != null, "search must never hide selected dependencies");
                removeButton(picker, "webflux").doClick();
                check(!selected.contains("webflux") && selected.contains("web"), "selected removal must preserve other choices");
                picker.searchField.setText("");
                TreePath web = category(picker, "Web");
                picker.tree.collapsePath(web);
                picker.searchField.setText("data structures");
                check(root(picker).getChildCount() == 1 && groupName(picker, 0).equals("NoSQL"), "search descriptions across categories");
                picker.searchField.setText("");
                check(!picker.tree.isExpanded(category(picker, "Web")), "restore collapse state after search");
                picker.toggle("limited");
                check(selected.contains("limited"), "compatible dependency can be selected");
                picker.setMetadata(md, "4.3.0-M1", "new version");
                check(selected.contains("limited") && picker.validationError() != null, "version change must preserve but flag incompatible selection");
                picker.toggle("limited");
                check(picker.validationError() == null, "incompatible dependency can be removed");
                picker.toggle("limited");
                check(!selected.contains("limited"), "incompatible dependency cannot be added");
                check(DependencyCompatibility.allows("[4.0.0,4.3.0-M1)", "4.2.0"), "inclusive lower/exclusive upper range");
                check(!DependencyCompatibility.allows("[4.0.0,4.3.0-M1)", "4.3.0"), "stable release must exceed prerelease upper bound");
                check(DependencyCompatibility.allows("[4.3.0-M1,4.3.0)", "4.3.0-RC1"), "RC must be between milestone and release");
                if (args.length > 0) {
                    Path metadata = Path.of(args[0], "dependency-design-metadata.json");
                    if (Files.exists(metadata)) {
                        var parse = Initializr.class.getDeclaredMethod("parseMetadata", String.class);
                        parse.setAccessible(true);
                        Initializr.Metadata live = (Initializr.Metadata) parse.invoke(null, Files.readString(metadata));
                        check(live.groups.get(0).name.equals("Developer Tools"), "parser must preserve official group order");
                        Initializr.Option option = live.groups.stream().flatMap(g -> g.items.stream()).filter(i -> i.id.equals("web")).findFirst().orElseThrow();
                        check(!option.description.isBlank() && !option.links.isEmpty(), "parser must retain descriptions and references");
                        picker = new DependencyPicker(new LinkedHashSet<>(List.of("web")), () -> {});
                        picker.setMetadata(live, live.defaultBoot, "Boot " + live.defaultBoot + " · Java 17 · Maven");
                    }
                    picker.focus("web");
                    picker.setSize(1000, 620);
                    layout(picker);
                    BufferedImage preview = new BufferedImage(1000, 620, BufferedImage.TYPE_INT_RGB);
                    Graphics2D graphics = preview.createGraphics();
                    picker.paint(graphics);
                    graphics.dispose();
                    ImageIO.write(preview, "png", Path.of(args[0], "dependency-picker-preview.png").toFile());
                }
                System.out.println("PASS: official grouped tree, focus/selection separation, description links, search isolation, collapse restoration, version revalidation, preview render");
            } catch (Exception error) { throw new RuntimeException(error); }
        });
    }
    private static void group(Initializr.Metadata md, String name, Initializr.Option... options) {
        Initializr.Group group = new Initializr.Group(name);
        group.items.addAll(Arrays.asList(options));
        md.groups.add(group);
    }
    private static DefaultMutableTreeNode root(DependencyPicker picker) { return (DefaultMutableTreeNode) picker.tree.getModel().getRoot(); }
    private static String groupName(DependencyPicker picker, int index) { return ((Initializr.Group) ((DefaultMutableTreeNode) root(picker).getChildAt(index)).getUserObject()).name; }
    private static TreePath category(DependencyPicker picker, String name) {
        for (int i = 0; i < root(picker).getChildCount(); i++) if (groupName(picker, i).equals(name)) return new TreePath(((DefaultMutableTreeNode) root(picker).getChildAt(i)).getPath());
        throw new AssertionError(name);
    }
    private static JButton removeButton(DependencyPicker picker, String id) { return findButton(picker.selectedPanel, "移除 " + id); }
    private static JButton findButton(Component component, String tooltip) {
        if (component instanceof JButton button && tooltip.equals(button.getToolTipText())) return button;
        if (component instanceof Container container) for (Component child : container.getComponents()) { JButton found = findButton(child, tooltip); if (found != null) return found; }
        return null;
    }
    private static void layout(Container container) { container.doLayout(); for (Component child : container.getComponents()) if (child instanceof Container nested) layout(nested); }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
