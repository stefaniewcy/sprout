package com.stefanie.sprout;

import com.intellij.ide.BrowserUtil;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.tree.*;
import java.awt.*;
import java.awt.event.*;
import java.util.List;
import java.util.*;

/** Shared dependency page. Focus, selection and category expansion have independent state. */
final class DependencyPicker extends JPanel {
    final JTextField searchField = new JTextField();
    final JTree tree = new JTree(new DefaultMutableTreeNode("dependencies"));
    final JEditorPane description = new JEditorPane("text/html", "");
    final JPanel selectedPanel = new JPanel();
    final JLabel selectedTitle = new JLabel();
    final JLabel status = new JLabel("正在加载依赖列表…");
    final JLabel summary = new JLabel("② 选择依赖");
    final JButton retryButton = new JButton("重试");
    private final Set<String> selected;
    private final Runnable retry;
    private final Map<String, Initializr.Option> options = new LinkedHashMap<>();
    private final Map<String, String> categories = new LinkedHashMap<>();
    private final Set<String> expanded = new LinkedHashSet<>();
    private Initializr.Metadata metadata;
    private String bootVersion;
    private String focusedId = "web";
    private boolean searching;
    private boolean rebuilding;
    private final JScrollPane treeScroll;

    DependencyPicker(Set<String> selected, Runnable retry) {
        super(new BorderLayout(0, 10));
        this.selected = selected;
        this.retry = retry;
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        setPreferredSize(new Dimension(960, 560));
        setMinimumSize(new Dimension(680, 420));
        JPanel top = new JPanel(new BorderLayout(0, 10));
        summary.setFont(summary.getFont().deriveFont(Font.BOLD));
        top.add(summary, BorderLayout.NORTH);
        JPanel search = new JPanel(new BorderLayout(8, 0));
        search.add(new JLabel("搜索依赖"), BorderLayout.WEST);
        search.add(searchField, BorderLayout.CENTER);
        searchField.setToolTipText("搜索名称、ID、分类或介绍；不影响已选依赖");
        searchField.getAccessibleContext().setAccessibleName("搜索依赖");
        top.add(search, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);

        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        tree.setRowHeight(30);
        tree.setExpandsSelectedPaths(false);
        tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        tree.setCellRenderer(new Renderer());
        tree.getAccessibleContext().setAccessibleName("按分类选择依赖");
        treeScroll = new JScrollPane(tree);
        treeScroll.setMinimumSize(new Dimension(300, 240));
        tree.addTreeSelectionListener(event -> {
            Object value = nodeValue(tree.getSelectionPath());
            if (!rebuilding && value instanceof Initializr.Option option) focus(option.id);
        });
        tree.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent event) {
                TreePath path = tree.getPathForLocation(event.getX(), event.getY());
                if (path == null) return;
                Object value = nodeValue(path);
                if (value instanceof Initializr.Option option) {
                    tree.setSelectionPath(path);
                    Rectangle bounds = tree.getPathBounds(path);
                    if (SwingUtilities.isLeftMouseButton(event) && bounds != null && event.getX() < bounds.x + 24) toggle(option.id);
                }
            }
        });
        tree.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), "toggleDependency");
        tree.getActionMap().put("toggleDependency", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) {
                if (nodeValue(tree.getSelectionPath()) instanceof Initializr.Option option) toggle(option.id);
            }
        });

        description.setEditable(false);
        description.setOpaque(false);
        description.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
        description.setFont(UIManager.getFont("Label.font"));
        description.addHyperlinkListener(event -> {
            if (event.getEventType() == javax.swing.event.HyperlinkEvent.EventType.ACTIVATED) {
                String href = event.getDescription();
                if (href != null && (href.startsWith("https://") || href.startsWith("http://"))) BrowserUtil.browse(href);
            }
        });
        JScrollPane details = new JScrollPane(description);
        details.setBorder(BorderFactory.createTitledBorder("当前依赖介绍"));
        details.setMinimumSize(new Dimension(240, 150));
        selectedPanel.setLayout(new BoxLayout(selectedPanel, BoxLayout.Y_AXIS));
        JPanel chosen = new JPanel(new BorderLayout(0, 8));
        JPanel chosenHeader = new JPanel(new BorderLayout(8, 0));
        chosenHeader.add(selectedTitle, BorderLayout.CENTER);
        JButton clear = new JButton("清空");
        clear.addActionListener(event -> { selected.clear(); rebuild(); });
        chosenHeader.add(clear, BorderLayout.EAST);
        chosen.add(chosenHeader, BorderLayout.NORTH);
        chosen.add(new JScrollPane(selectedPanel), BorderLayout.CENTER);
        chosen.setMinimumSize(new Dimension(240, 200));
        JSplitPane right = new JSplitPane(JSplitPane.VERTICAL_SPLIT, details, chosen);
        right.setResizeWeight(0.34);
        right.setDividerLocation(170);
        right.setBorder(null);
        JSplitPane columns = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, treeScroll, right);
        columns.setResizeWeight(0.6);
        columns.setDividerLocation(550);
        columns.setBorder(null);
        add(columns, BorderLayout.CENTER);
        JPanel footer = new JPanel(new BorderLayout(8, 0));
        status.setPreferredSize(new Dimension(500, 24));
        status.setMinimumSize(new Dimension(100, 24));
        footer.add(status, BorderLayout.CENTER);
        retryButton.addActionListener(event -> { retryButton.setVisible(false); status.setText("正在重新加载…"); this.retry.run(); });
        retryButton.setVisible(false);
        footer.add(retryButton, BorderLayout.EAST);
        add(footer, BorderLayout.SOUTH);
        expanded.add("Web");
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { rebuild(); }
            @Override public void removeUpdate(DocumentEvent event) { rebuild(); }
            @Override public void changedUpdate(DocumentEvent event) { rebuild(); }
        });
        showDetails();
        updateSelected();
    }

    void setMetadata(Initializr.Metadata metadata, String version, String context) {
        this.metadata = metadata;
        this.bootVersion = version;
        summary.setText("① 基本信息  →  ② 选择依赖     " + context);
        options.clear();
        categories.clear();
        for (Initializr.Group group : metadata.groups) for (Initializr.Option option : group.items) {
            options.put(option.id, option);
            categories.put(option.id, group.name);
        }
        retryButton.setVisible(false);
        rebuild();
    }

    void showLoadError(String error) {
        status.setText(error == null ? "正在加载依赖列表…" : "加载失败：" + error);
        status.setToolTipText(error);
        retryButton.setVisible(error != null);
    }

    void focus(String id) { focusedId = id; showDetails(); }

    void toggle(String id) {
        Initializr.Option option = options.get(id);
        if (selected.contains(id)) selected.remove(id);
        else if (option != null && DependencyCompatibility.allows(option.versionRange, bootVersion)) selected.add(id);
        focus(id);
        rebuild();
    }

    String validationError() {
        if (metadata == null) return "依赖数据尚未加载，请等待或重试。";
        List<String> invalid = selected.stream().filter(id -> !options.containsKey(id)
                || !DependencyCompatibility.allows(options.get(id).versionRange, bootVersion)).toList();
        return invalid.isEmpty() ? null : "以下已选依赖不兼容 Spring Boot " + bootVersion + "：" + String.join("、", invalid) + "。请移除或返回上一步更换版本。";
    }

    private void rememberExpansion() {
        for (int i = 0; i < tree.getRowCount(); i++) {
            TreePath path = tree.getPathForRow(i);
            if (nodeValue(path) instanceof Initializr.Group group) {
                if (tree.isExpanded(path)) expanded.add(group.name);
                else expanded.remove(group.name);
            }
        }
    }

    void rebuild() {
        if (metadata == null) return;
        String filter = searchField.getText().trim().toLowerCase(Locale.ROOT);
        if (!searching) rememberExpansion();
        searching = !filter.isEmpty();
        int scroll = treeScroll.getVerticalScrollBar().getValue();
        DefaultMutableTreeNode root = new DefaultMutableTreeNode("dependencies");
        TreePath focusPath = null;
        int shown = 0;
        for (Initializr.Group group : metadata.groups) {
            DefaultMutableTreeNode category = new DefaultMutableTreeNode(group);
            for (Initializr.Option option : group.items) {
                String text = (group.name + " " + option.name + " " + option.id + " " + option.description).toLowerCase(Locale.ROOT);
                if (!filter.isEmpty() && !text.contains(filter)) continue;
                DefaultMutableTreeNode leaf = new DefaultMutableTreeNode(option);
                category.add(leaf);
                shown++;
            }
            if (category.getChildCount() > 0) root.add(category);
        }
        rebuilding = true;
        try {
            tree.setModel(new DefaultTreeModel(root));
            for (int i = 0; i < root.getChildCount(); i++) {
                DefaultMutableTreeNode category = (DefaultMutableTreeNode) root.getChildAt(i);
                Initializr.Group group = (Initializr.Group) category.getUserObject();
                TreePath path = new TreePath(category.getPath());
                if (searching || expanded.contains(group.name)) tree.expandPath(path);
                for (int j = 0; j < category.getChildCount(); j++) {
                    DefaultMutableTreeNode leaf = (DefaultMutableTreeNode) category.getChildAt(j);
                    if (((Initializr.Option) leaf.getUserObject()).id.equals(focusedId)) focusPath = new TreePath(leaf.getPath());
                }
            }
            if (focusPath != null) tree.setSelectionPath(focusPath);
        } finally { rebuilding = false; }
        updateSelected();
        showDetails();
        String error = validationError();
        status.setText(error != null ? error : "显示 " + shown + " / " + options.size() + " 项 · 已选 " + selected.size() + " 项" + (shown == 0 ? " · 没有匹配的依赖" : ""));
        status.setToolTipText(error);
        treeScroll.getVerticalScrollBar().setValue(scroll);
        revalidate();
        repaint();
    }

    private void updateSelected() {
        selectedPanel.removeAll();
        selectedTitle.setText("已选依赖（" + selected.size() + "）");
        if (selected.isEmpty()) selectedPanel.add(new JLabel("尚未选择依赖，请在左侧勾选。"));
        for (String id : List.copyOf(selected)) {
            Initializr.Option option = options.get(id);
            boolean compatible = option != null && DependencyCompatibility.allows(option.versionRange, bootVersion);
            JPanel row = new JPanel(new BorderLayout(8, 0));
            row.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
            JButton name = new JButton((option == null ? id : option.name) + (compatible ? "" : "（不兼容）"));
            name.setHorizontalAlignment(SwingConstants.LEFT);
            name.setBorderPainted(false);
            name.setContentAreaFilled(false);
            name.addActionListener(event -> focus(id));
            JButton remove = new JButton("×");
            remove.setToolTipText("移除 " + id);
            remove.getAccessibleContext().setAccessibleName("移除 " + id);
            remove.addActionListener(event -> { selected.remove(id); rebuild(); });
            row.add(name, BorderLayout.CENTER);
            row.add(remove, BorderLayout.EAST);
            selectedPanel.add(row);
        }
        selectedPanel.add(Box.createVerticalGlue());
        selectedPanel.revalidate();
        selectedPanel.repaint();
    }

    private void showDetails() {
        Initializr.Option option = options.get(focusedId);
        if (option == null) { description.setText("<html><body>选择左侧依赖查看介绍；勾选框或空格键用于添加。</body></html>"); return; }
        StringBuilder html = new StringBuilder("<html><body><h3>").append(escape(option.name)).append("</h3><p>")
                .append(escape(categories.get(option.id))).append(" · ").append(escape(option.id)).append("</p><p>")
                .append(escape(option.description.isBlank() ? "官方暂未提供介绍。" : option.description)).append("</p>");
        if (!option.versionRange.isBlank()) html.append("<p>Boot 兼容范围：").append(escape(option.versionRange)).append("</p>");
        if (!DependencyCompatibility.allows(option.versionRange, bootVersion)) html.append("<p><b>不兼容当前 Boot 版本，请返回上一步修改版本或移除此依赖。</b></p>");
        for (Initializr.DocLink link : option.links) {
            String href = link.href().replace("{bootVersion}", bootVersion == null ? "" : bootVersion);
            if (href.startsWith("https://") || href.startsWith("http://")) html.append("<p><a href=\"").append(escape(href)).append("\">").append(escape(link.title())).append("</a></p>");
        }
        description.setText(html.append("</body></html>").toString());
        description.setCaretPosition(0);
    }

    private static String escape(String value) {
        return value == null ? "" : value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("\n", "<br>");
    }

    private static Object nodeValue(TreePath path) {
        return path == null ? null : ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
    }

    private final class Renderer implements TreeCellRenderer {
        @Override public Component getTreeCellRendererComponent(JTree tree, Object value, boolean active, boolean expanded, boolean leaf, int row, boolean focus) {
            Object data = ((DefaultMutableTreeNode) value).getUserObject();
            JComponent component;
            if (data instanceof Initializr.Option option) {
                boolean allowed = DependencyCompatibility.allows(option.versionRange, bootVersion);
                JCheckBox box = new JCheckBox(option.name + (allowed ? "" : "（不兼容）"), selected.contains(option.id));
                box.setEnabled(allowed || selected.contains(option.id));
                box.setToolTipText(option.id);
                component = box;
            } else {
                Initializr.Group group = data instanceof Initializr.Group g ? g : null;
                long count = group == null ? 0 : group.items.stream().filter(option -> selected.contains(option.id)).count();
                JLabel label = new JLabel(group == null ? "" : group.name + "  " + count + "/" + group.items.size());
                label.setFont(label.getFont().deriveFont(Font.BOLD));
                component = label;
            }
            component.setOpaque(true);
            component.setBackground(UIManager.getColor(active ? "Tree.selectionBackground" : "Tree.textBackground"));
            component.setForeground(UIManager.getColor(active ? "Tree.selectionForeground" : "Tree.textForeground"));
            component.setBorder(BorderFactory.createEmptyBorder(2, 4, 2, 8));
            return component;
        }
    }
}
