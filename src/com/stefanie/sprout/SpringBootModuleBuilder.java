package com.stefanie.sprout;

import com.intellij.ide.util.projectWizard.ModuleBuilder;
import com.intellij.ide.util.projectWizard.ModuleWizardStep;
import com.intellij.ide.util.projectWizard.SettingsStep;
import com.intellij.ide.util.projectWizard.WizardContext;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.module.ModuleType;
import com.intellij.openapi.module.JavaModuleType;
import com.intellij.openapi.options.ConfigurationException;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.roots.ModifiableRootModel;
import com.intellij.openapi.roots.ui.configuration.ModulesProvider;
import com.intellij.openapi.util.IconLoader;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.GridLayout;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 原生 Swing 的 Spring Boot 项目向导：
 * 第一步填项目信息（名称/位置/版本/构建工具…），第二步勾依赖，Finish 后下载并解压。
 */
public class SpringBootModuleBuilder extends ModuleBuilder {

    private static final String DEFAULT_GROUP = "com.example";
    private static final Icon NODE_ICON = loadNodeIcon();

    /** 图标加载绝不能抛异常：static 初始化失败会导致向导条目静默消失、且日志无痕。 */
    private static Icon loadNodeIcon() {
        try {
            return IconLoader.getIcon("/icons/sprout.svg", SpringBootModuleBuilder.class);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private volatile Initializr.Metadata metadata;
    private volatile String loadError;
    private volatile boolean loading;
    /** modifySettingsStep 里记下的上下文，setupRootModel 用来兜底推导项目目录。 */
    private volatile WizardContext wizardContext;

    private final List<Runnable> metadataListeners = new CopyOnWriteArrayList<>();

    private String bootVersion;
    private String javaVersion;
    private String language = "java";
    private String buildType = "maven-project";
    private String packaging = "jar";
    private String groupId = DEFAULT_GROUP;
    private String artifactId = "";
    private String description = "";
    private final Set<String> dependencies = new LinkedHashSet<>();
    private boolean dependencyDefaultsApplied;

    // ------------------------------------------------------------ 元数据加载

    void ensureLoading() {
        if (metadata != null || loading) {
            return;
        }
        loading = true;
        CompletableFuture.supplyAsync(() -> {
            try {
                return Initializr.load(Initializr.DEFAULT_SERVER);
            } catch (Exception e) {
                loadError = e.toString();
                return null;
            }
        }).thenAccept(md -> SwingUtilities.invokeLater(() -> {
            loading = false;
            if (md != null) {
                metadata = md;
                applyDefaults();
            }
            for (Runnable r : metadataListeners) {
                r.run();
            }
        }));
    }

    Initializr.Metadata metadata() {
        return metadata;
    }

    String loadError() {
        return loadError;
    }

    void whenMetadataReady(Runnable r) {
        metadataListeners.add(r);
        if (metadata != null) {
            SwingUtilities.invokeLater(r);
        }
    }

    private void applyDefaults() {
        Initializr.Metadata md = metadata;
        if (md == null) {
            return;
        }
        if (bootVersion == null) {
            bootVersion = md.defaultBoot;
        }
        if (javaVersion == null) {
            javaVersion = md.defaultJava;
        }
        if (!dependencyDefaultsApplied) {
            for (Initializr.Group group : md.groups) {
                for (Initializr.Option item : group.items) {
                    if ("web".equals(item.id)) dependencies.add(item.id);
                }
            }
            dependencyDefaultsApplied = true;
        }
    }

    // ------------------------------------------------------------ 构建参数

    void setBootVersion(String v) {
        bootVersion = v;
    }

    void setJavaVersion(String v) {
        javaVersion = v;
    }

    void setLanguage(String v) {
        language = v;
    }

    void setBuildType(String v) {
        buildType = v;
    }

    void setPackaging(String v) {
        packaging = v;
    }

    void setGroupId(String v) {
        groupId = v;
    }

    void setArtifactId(String v) {
        artifactId = v;
    }

    void setDescription(String v) {
        description = v;
    }

    void toggleDependency(String id, boolean selected) {
        if (selected) {
            dependencies.add(id);
        } else {
            dependencies.remove(id);
        }
    }

    boolean isDependencySelected(String id) {
        return dependencies.contains(id);
    }

    Set<String> selectedDependencies() {
        return dependencies;
    }

    /** groupId + artifactId 推导包名，去掉非法字符。 */
    static String packageName(String group, String artifact) {
        String g = group == null ? "" : group.trim();
        String a = artifact == null ? "" : artifact.trim();
        String raw = g.isEmpty() ? a : (a.isEmpty() ? g : g + "." + a);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (Character.isLetterOrDigit(c) || c == '.' || c == '_') {
                sb.append(c);
            } else {
                sb.append('_');
            }
        }
        return sb.toString();
    }

    private Map<String, String> buildParams() {
        Map<String, String> p = new LinkedHashMap<>();
        String name = getName() == null || getName().isEmpty() ? "demo" : getName();
        String art = artifactId == null || artifactId.isEmpty() ? name : artifactId;
        p.put("type", buildType);
        p.put("language", language);
        p.put("bootVersion", bootVersion);
        p.put("baseDir", name);
        p.put("groupId", groupId);
        p.put("artifactId", art);
        p.put("name", name);
        p.put("description", description);
        p.put("packageName", packageName(groupId, art));
        p.put("packaging", packaging);
        p.put("javaVersion", javaVersion);
        if (!dependencies.isEmpty()) {
            p.put("dependencies", String.join(",", dependencies));
        }
        return p;
    }

    // ------------------------------------------------------------ ModuleBuilder

    @Override
    public ModuleType<?> getModuleType() {
        return JavaModuleType.getModuleType();
    }

    @Override
    public String getPresentableName() {
        return "Sprout · Spring Boot";
    }

    @Override
    public String getDescription() {
        return "Sprout：用 start.spring.io 生成 Spring Boot 项目，原生 Swing 界面，不加载内嵌浏览器";
    }

    @Override
    public Icon getNodeIcon() {
        return NODE_ICON;
    }

    @Override
    public String getBuilderId() {
        return "SPROUT_SPRING_BOOT_BUILDER";
    }

    @Override
    public ModuleWizardStep[] createWizardSteps(WizardContext context, ModulesProvider modulesProvider) {
        // 项目信息和依赖均在首屏的完整面板中，后续步骤不再重复创建表单。
        return ModuleWizardStep.EMPTY_ARRAY;
    }

    /**
     * IDEA 263 的 ProjectTypeStep 使用此回调取得首屏面板，并调用该 step 的
     * validate/updateDataModel。不要将控件拆散挂到另一个向导阶段的 SettingsStep。
     */
    @Override
    public ModuleWizardStep getCustomOptionsStep(WizardContext context, Disposable parentDisposable) {
        wizardContext = context;
        return new SettingsPanel(defaultNameOf(context), defaultLocationOf(context), true);
    }

    @Override
    public ModuleWizardStep modifySettingsStep(SettingsStep settingsStep) {
        // 首屏已提供完整配置，避免后续 settings 页重建控件、覆盖用户输入。
        return null;
    }

    private static String defaultNameOf(WizardContext context) {
        String n = context == null ? null : context.getProjectName();
        return (n == null || n.isEmpty()) ? "demo" : n;
    }

    private static String defaultLocationOf(WizardContext context) {
        String d = context == null ? null : context.getProjectFileDirectory();
        return (d == null || d.isEmpty()) ? System.getProperty("user.home") : d;
    }

    @Override
    public void setupRootModel(ModifiableRootModel rootModel) throws ConfigurationException {
        String dir = getContentEntryPath();
        if (dir == null || dir.isEmpty()) {
            // 新版向导里位置字段由本插件提供，万一没写回就退到向导上下文推导
            WizardContext ctx = wizardContext;
            String base = ctx == null ? null : ctx.getProjectFileDirectory();
            String nm = getName();
            if (nm == null || nm.isEmpty()) {
                nm = ctx == null ? null : ctx.getProjectName();
            }
            if (nm == null || nm.isEmpty()) {
                nm = "demo";
                setName(nm);
            }
            if (base != null && !base.isEmpty()) {
                dir = base + File.separator + nm;
                setContentEntryPath(dir);
            }
        }
        if (dir == null || dir.isEmpty()) {
            throw new ConfigurationException("请先指定项目位置");
        }
        final Path target = Paths.get(dir);
        try {
            ProgressManager.getInstance().runProcessWithProgressSynchronously(() -> {
                try {
                    generateTo(target);
                } catch (Exception e) {
                    String msg = e.getMessage() == null ? e.toString() : e.getMessage();
                    throw new RuntimeException(msg, e);
                }
            }, "正在从 start.spring.io 生成项目…", true,
                    com.intellij.openapi.project.ProjectManager.getInstance().getDefaultProject());
        } catch (RuntimeException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            String msg = cause.getMessage() == null ? cause.toString() : cause.getMessage();
            throw new ConfigurationException("项目生成失败：" + msg);
        }

        VirtualFile vf = LocalFileSystem.getInstance().refreshAndFindFileByPath(target.toString());
        if (vf != null) {
            GeneratedProjectSupport.configureRoots(rootModel.addContentEntry(vf), target);
        }
        rootModel.inheritSdk();
    }

    // ------------------------------------------------------------ 第一步：项目信息

    final class SettingsPanel extends ModuleWizardStep {

        private final JPanel panel = new JPanel(new GridBagLayout());
        private final JTextField nameField = new JTextField();
        private final JTextField locationField = new JTextField();
        private final JComboBox<Initializr.Option> bootCombo = new JComboBox<>();
        private final JComboBox<Initializr.Option> javaCombo = new JComboBox<>();
        private final JComboBox<Initializr.Option> languageCombo = new JComboBox<>();
        private final JComboBox<Initializr.Option> typeCombo = new JComboBox<>();
        private final JComboBox<Initializr.Option> packagingCombo = new JComboBox<>();
        private final JTextField groupField = new JTextField(DEFAULT_GROUP);
        private final JTextField artifactField = new JTextField();
        private final JLabel packageLabel = new JLabel();

        private int row;
        /** true = 依赖勾选区直接拼在本面板下方（新版 New Project 只渲染单一面板）。 */
        private final boolean withDependencies;
        private DependenciesPanel dependenciesPanel;

        SettingsPanel(String defaultName, String defaultLocation, boolean withDependencies) {
            this.withDependencies = withDependencies;
            buildUi(defaultName, defaultLocation);
            ensureLoading();
            whenMetadataReady(this::fillCombos);
            if (withDependencies) {
                appendDependencies();
            }
        }

        private void buildUi(String defaultName, String defaultLocation) {
            if (defaultName == null || defaultName.isEmpty()) {
                defaultName = "demo";
            }
            nameField.setText(defaultName);
            artifactField.setText(defaultName);

            if (defaultLocation == null || defaultLocation.isEmpty()) {
                defaultLocation = System.getProperty("user.home");
            }
            locationField.setText(defaultLocation);

            panel.setBorder(BorderFactory.createEmptyBorder(8, 0, 8, 0));

            addRow("名称:", nameField, null);
            addRow("位置:", locationField, createBrowseButton());
            addHint("项目将在以下位置创建：" + previewPath());
            addRow("Spring Boot 版本:", bootCombo, null);
            addRow("Java 版本:", javaCombo, null);
            addRow("构建工具:", typeCombo, null);
            addRow("语言:", languageCombo, null);
            addRow("打包:", packagingCombo, null);
            addRow("Group:", groupField, null);
            addRow("Artifact:", artifactField, null);
            addRow("包名:", packageLabel, null);

            nameField.getDocument().addDocumentListener(new SimpleDocumentListener(this::syncDerived));
            locationField.getDocument().addDocumentListener(new SimpleDocumentListener(this::syncDerived));
            groupField.getDocument().addDocumentListener(new SimpleDocumentListener(this::syncDerived));
            artifactField.getDocument().addDocumentListener(new SimpleDocumentListener(this::syncDerived));

            syncDerived();
        }

        private void syncDerived() {
            packageLabel.setText(packageName(groupField.getText(), artifactField.getText()));
            if (hintLabel != null) {
                hintLabel.setText("项目将在以下位置创建：" + previewPath());
            }
        }

        private JLabel hintLabel;

        /** 紧凑模式：把依赖勾选直接拼在同一个面板下面，避免依赖第二个扩展点渲染。 */
        private void appendDependencies() {
            dependenciesPanel = new DependenciesPanel();
            GridBagConstraints c = new GridBagConstraints();
            c.gridy = row++;
            c.gridx = 0;
            c.gridwidth = 3;
            c.weightx = 1;
            c.weighty = 1;
            c.fill = GridBagConstraints.BOTH;
            c.insets = new Insets(12, 0, 0, 0);
            panel.add(dependenciesPanel.getComponent(), c);
        }

        /**
         * 旧版字段注入适配，仅保留兼容代码，不用于 IDEA 263 的首屏。
         * 控件一旦交出会从 GridBag 面板里移除，所以这里之后不再使用 {@link #panel}。
         */
        void attachTo(SettingsStep step) {
            step.addSettingsField("名称:", nameField);

            JPanel locationRow = new JPanel(new BorderLayout(8, 0));
            locationRow.add(locationField, BorderLayout.CENTER);
            locationRow.add(createBrowseButton(), BorderLayout.EAST);
            step.addSettingsField("位置:", locationRow);

            if (hintLabel != null) {
                step.addSettingsComponent(hintLabel);
            }

            step.addSettingsField("Spring Boot 版本:", bootCombo);
            step.addSettingsField("Java 版本:", javaCombo);
            step.addSettingsField("构建工具:", typeCombo);
            step.addSettingsField("语言:", languageCombo);
            step.addSettingsField("打包:", packagingCombo);
            step.addSettingsField("Group:", groupField);
            step.addSettingsField("Artifact:", artifactField);
            step.addSettingsField("包名:", packageLabel);

            if (dependenciesPanel != null) {
                JComponent deps = dependenciesPanel.getComponent();
                deps.setPreferredSize(new Dimension(640, 300));
                deps.setMinimumSize(new Dimension(400, 160));
                step.addSettingsComponent(deps);
            }

            bindLive();
        }

        /** 控件变更即时写回 builder —— SettingsStep 模式没有 updateDataModel 回调。 */
        private void bindLive() {
            javax.swing.event.DocumentListener writeBack = new SimpleDocumentListener(() -> {
                syncDerived();
                writeBackNow();
            });
            nameField.getDocument().addDocumentListener(writeBack);
            locationField.getDocument().addDocumentListener(writeBack);
            groupField.getDocument().addDocumentListener(writeBack);
            artifactField.getDocument().addDocumentListener(writeBack);

            bootCombo.addActionListener(e -> setBootVersion(idOf(bootCombo)));
            javaCombo.addActionListener(e -> setJavaVersion(idOf(javaCombo)));
            typeCombo.addActionListener(e -> setBuildType(idOf(typeCombo)));
            languageCombo.addActionListener(e -> setLanguage(idOf(languageCombo)));
            packagingCombo.addActionListener(e -> setPackaging(idOf(packagingCombo)));

            writeBackNow();
        }

        private void writeBackNow() {
            String name = nameField.getText().trim();
            String dir = locationField.getText().trim();
            if (!name.isEmpty()) {
                setName(name);
                if (!dir.isEmpty()) {
                    setContentEntryPath(dir + File.separator + name);
                    setModuleFilePath(dir + File.separator + name + File.separator + name + ".iml");
                }
            }
            setGroupId(groupField.getText().trim());
            setArtifactId(artifactField.getText().trim());
            setBootVersion(idOf(bootCombo));
            setJavaVersion(idOf(javaCombo));
            setBuildType(idOf(typeCombo));
            setLanguage(idOf(languageCombo));
            setPackaging(idOf(packagingCombo));
        }

        private String previewPath() {
            return locationField.getText().trim() + File.separator + nameField.getText().trim();
        }

        private JButton createBrowseButton() {
            JButton b = new JButton("浏览…");
            b.addActionListener(e -> {
                JFileChooser chooser = new JFileChooser();
                chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
                chooser.setDialogTitle("选择项目位置");
                File current = new File(locationField.getText().trim());
                if (current.isDirectory()) {
                    chooser.setCurrentDirectory(current);
                }
                if (chooser.showOpenDialog(panel) == JFileChooser.APPROVE_OPTION) {
                    locationField.setText(chooser.getSelectedFile().getAbsolutePath());
                }
            });
            return b;
        }

        private void addRow(String label, JComponent field, JComponent extra) {
            GridBagConstraints c = new GridBagConstraints();
            c.insets = new Insets(4, 0, 4, 8);
            c.anchor = GridBagConstraints.WEST;
            c.gridy = row;
            c.gridx = 0;
            panel.add(new JLabel(label), c);

            c.gridx = 1;
            c.weightx = 1;
            c.fill = GridBagConstraints.HORIZONTAL;
            panel.add(field, c);

            if (extra != null) {
                c.gridx = 2;
                c.weightx = 0;
                c.fill = GridBagConstraints.NONE;
                panel.add(extra, c);
            }
            row++;
        }

        private void addHint(String text) {
            hintLabel = new JLabel(text);
            hintLabel.setFont(hintLabel.getFont().deriveFont(Font.PLAIN, hintLabel.getFont().getSize() - 1f));
            hintLabel.setForeground(javax.swing.UIManager.getColor("Label.disabledForeground"));
            GridBagConstraints c = new GridBagConstraints();
            c.gridy = row++;
            c.gridx = 1;
            c.weightx = 1;
            c.fill = GridBagConstraints.HORIZONTAL;
            c.insets = new Insets(0, 0, 6, 8);
            panel.add(hintLabel, c);
        }

        private void fillCombos() {
            Initializr.Metadata md = metadata;
            if (md == null) {
                if (loadError() != null) {
                    bootCombo.addItem(new Initializr.Option("", "加载失败：" + loadError()));
                }
                return;
            }
            fill(bootCombo, md.bootVersions, md.defaultBoot);
            fill(javaCombo, md.javaVersions, md.defaultJava);
            fill(typeCombo, md.types, md.defaultType);
            fill(languageCombo, md.languages, md.defaultLanguage);
            fill(packagingCombo, md.packagings, md.defaultPackaging);
        }

        private void fill(JComboBox<Initializr.Option> combo, List<Initializr.Option> options, String def) {
            combo.removeAllItems();
            for (Initializr.Option o : options) {
                combo.addItem(o);
            }
            Initializr.Option sel = null;
            for (Initializr.Option o : options) {
                if (o.id.equals(def)) {
                    sel = o;
                    break;
                }
            }
            if (sel != null) {
                combo.setSelectedItem(sel);
            }
        }

        @Override
        public JComponent getComponent() {
            return panel;
        }

        @Override
        public void updateDataModel() {
            String name = nameField.getText().trim();
            setName(name);
            String dir = locationField.getText().trim();
            setContentEntryPath(dir + File.separator + name);
            setModuleFilePath(dir + File.separator + name + File.separator + name + ".iml");

            setBootVersion(idOf(bootCombo));
            setJavaVersion(idOf(javaCombo));
            setBuildType(idOf(typeCombo));
            setLanguage(idOf(languageCombo));
            setPackaging(idOf(packagingCombo));
            setGroupId(groupField.getText().trim());
            setArtifactId(artifactField.getText().trim());
            if (dependenciesPanel != null) {
                dependenciesPanel.updateDataModel();
            }
        }

        @Override
        public boolean validate() {
            String name = nameField.getText().trim();
            if (name.isEmpty()) {
                return false;
            }
            String dir = locationField.getText().trim();
            if (dir.isEmpty()) {
                return false;
            }
            Path target = Paths.get(dir, name);
            return !Files.exists(target) || isEmptyDir(target);
        }

        private String idOf(JComboBox<Initializr.Option> combo) {
            Object sel = combo.getSelectedItem();
            return sel instanceof Initializr.Option ? ((Initializr.Option) sel).id : null;
        }
    }

    private static boolean isEmptyDir(Path p) {
        if (!Files.isDirectory(p)) {
            return false;
        }
        try (java.util.stream.Stream<Path> s = Files.list(p)) {
            return s.findAny().isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    // ------------------------------------------------------------ 第二步：依赖

    final class DependenciesPanel extends ModuleWizardStep {

        private final JPanel root = new JPanel(new BorderLayout(0, 8));
        private final JPanel availablePanel = new JPanel();
        private final JPanel selectedPanel = new JPanel();
        private final JLabel availableTitle = new JLabel("未选依赖");
        private final JLabel selectedTitle = new JLabel("已选依赖");
        private final JTextField searchField = new JTextField();
        private final JLabel status = new JLabel("正在加载依赖列表…");

        DependenciesPanel() {
            root.setBorder(BorderFactory.createEmptyBorder(8, 0, 8, 0));
            JPanel top = new JPanel(new BorderLayout(8, 0));
            top.add(new JLabel("搜索未选依赖:"), BorderLayout.WEST);
            top.add(searchField, BorderLayout.CENTER);
            root.add(top, BorderLayout.NORTH);

            JPanel columns = new JPanel(new GridLayout(1, 2, 12, 0));
            columns.add(column(availableTitle, availablePanel));
            columns.add(column(selectedTitle, selectedPanel));
            root.add(columns, BorderLayout.CENTER);
            JPanel footer = new JPanel(new GridLayout(0, 1, 0, 4));
            footer.add(status);
            footer.add(new JLabel("默认选中 Spring Web；选中时生成 Controller、Service 示例及测试。"));
            root.add(footer, BorderLayout.SOUTH);

            searchField.getDocument().addDocumentListener(new SimpleDocumentListener(() -> rebuild(searchField.getText())));
            ensureLoading();
            whenMetadataReady(this::rebuild);
        }

        private JPanel column(JLabel title, JPanel items) {
            JPanel column = new JPanel(new BorderLayout(0, 6));
            title.setFont(title.getFont().deriveFont(Font.BOLD));
            column.add(title, BorderLayout.NORTH);
            items.setLayout(new BoxLayout(items, BoxLayout.Y_AXIS));
            items.setBorder(BorderFactory.createEmptyBorder(0, 6, 6, 6));
            JScrollPane scroll = new JScrollPane(items);
            scroll.setPreferredSize(new Dimension(260, 320));
            scroll.getVerticalScrollBar().setUnitIncrement(16);
            column.add(scroll, BorderLayout.CENTER);
            return column;
        }

        private void rebuild() {
            rebuild(searchField.getText());
        }

        private void rebuild(String filter) {
            Initializr.Metadata md = metadata;
            if (md == null) {
                status.setText(loadError() == null ? "正在加载依赖列表…" : "加载失败：" + loadError());
                return;
            }
            String f = filter == null ? "" : filter.trim().toLowerCase(Locale.ROOT);
            availablePanel.removeAll();
            selectedPanel.removeAll();
            int shown = 0;
            int selectedCount = 0;
            for (Initializr.Group g : md.groups) {
                boolean groupMatches = f.isEmpty() || g.name.toLowerCase(Locale.ROOT).contains(f);
                boolean availableHeader = false;
                boolean selectedHeader = false;
                for (Initializr.Option item : g.items) {
                    boolean selected = isDependencySelected(item.id);
                    boolean match = groupMatches
                            || item.name.toLowerCase(Locale.ROOT).contains(f)
                            || item.id.toLowerCase(Locale.ROOT).contains(f);
                    if (!selected && !match) continue;
                    JPanel destination = selected ? selectedPanel : availablePanel;
                    if (selected ? !selectedHeader : !availableHeader) {
                        JLabel h = new JLabel(g.name);
                        h.setFont(h.getFont().deriveFont(Font.BOLD));
                        h.setBorder(BorderFactory.createEmptyBorder(8, 0, 4, 0));
                        destination.add(h);
                        if (selected) selectedHeader = true;
                        else availableHeader = true;
                    }
                    JCheckBox box = new JCheckBox(item.name, selected);
                    box.setToolTipText(item.id);
                    box.addActionListener(e -> {
                        toggleDependency(item.id, box.isSelected());
                        rebuild();
                    });
                    destination.add(box);
                    if (selected) selectedCount++;
                    else shown++;
                }
            }
            if (shown == 0) {
                availablePanel.add(new JLabel(f.isEmpty() ? "没有未选依赖" : "没有匹配的未选依赖"));
            }
            if (selectedCount == 0) selectedPanel.add(new JLabel("尚未选择依赖，勾选左侧即可添加"));
            availableTitle.setText("未选依赖（当前显示 " + shown + " 项）");
            selectedTitle.setText("已选依赖（" + selectedCount + " 项）");
            availablePanel.add(Box.createVerticalGlue());
            selectedPanel.add(Box.createVerticalGlue());
            status.setText("已选 " + selectedDependencies().size() + " 项 / 可选项 " + countItems(md) + " 项");
            root.revalidate();
            root.repaint();
        }

        private int countItems(Initializr.Metadata md) {
            int n = 0;
            for (Initializr.Group g : md.groups) {
                n += g.items.size();
            }
            return n;
        }

        @Override
        public JComponent getComponent() {
            return root;
        }

        @Override
        public void updateDataModel() {
            // Selection is written through on click; filtered-out items retain their state.
        }

        @Override
        public boolean isStepVisible() {
            return true;
        }
    }

    // ------------------------------------------------------------ 供独立对话框复用

    SettingsPanel createSettingsPanel(String defaultName, String defaultLocation) {
        return new SettingsPanel(defaultName, defaultLocation, false);
    }

    DependenciesPanel createDependenciesPanel() {
        return new DependenciesPanel();
    }

    /** 直接生成到目标目录，不经过 IDEA 的向导流程。 */
    void generateTo(Path target) throws Exception {
        Map<String, String> params = buildParams();
        byte[] zip = Initializr.starterZip(Initializr.DEFAULT_SERVER, params);
        Initializr.unzip(zip, target);
        SampleProjectWriter.write(target, params);
        Files.writeString(target.resolve(".sprout-project.properties"), "java.version=" + params.get("javaVersion") + "\n");
    }

    // ------------------------------------------------------------ 小工具

    private interface ChangeAction {
        void run();
    }

    private static final class SimpleDocumentListener implements javax.swing.event.DocumentListener {
        private final ChangeAction action;

        SimpleDocumentListener(ChangeAction action) {
            this.action = action;
        }

        @Override
        public void insertUpdate(javax.swing.event.DocumentEvent e) {
            action.run();
        }

        @Override
        public void removeUpdate(javax.swing.event.DocumentEvent e) {
            action.run();
        }

        @Override
        public void changedUpdate(javax.swing.event.DocumentEvent e) {
            action.run();
        }
    }
}
