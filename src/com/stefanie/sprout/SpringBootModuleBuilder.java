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
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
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
    private DependenciesPanel dependencyStep;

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
        return new ModuleWizardStep[]{createDependenciesPanel()};
    }

    /**
     * Keep the basic form on ProjectTypeStep; the dependency chooser is a native second step.
     * Each page owns its components and writes to the same builder model.
     */
    @Override
    public ModuleWizardStep getCustomOptionsStep(WizardContext context, Disposable parentDisposable) {
        wizardContext = context;
        return new SettingsPanel(defaultNameOf(context), defaultLocationOf(context));
    }

    @Override
    public ModuleWizardStep modifySettingsStep(SettingsStep settingsStep) {
        // 首屏已提供完整配置，避免后续 settings 页重建控件、覆盖用户输入。
        return null;
    }

    @Override
    public List<Class<? extends ModuleWizardStep>> getIgnoredSteps() {
        // Name/location are already collected on page 1. Do not append a duplicate page 3.
        return List.of(com.intellij.ide.projectWizard.ProjectSettingsStep.class);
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
        SettingsPanel(String defaultName, String defaultLocation) {
            buildUi(defaultName, defaultLocation);
            ensureLoading();
            whenMetadataReady(this::fillCombos);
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
            JButton reload = new JButton("重新加载");
            reload.addActionListener(event -> {
                if (loading) return;
                String chosen = idOf(bootCombo);
                if (chosen != null && !chosen.isBlank()) setBootVersion(chosen);
                metadata = null;
                loadError = null;
                bootCombo.removeAllItems();
                bootCombo.addItem(new Initializr.Option("", "正在加载…"));
                ensureLoading();
            });
            addRow("Spring Boot 版本:", bootCombo, reload);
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
                    bootCombo.removeAllItems();
                    bootCombo.addItem(new Initializr.Option("", "加载失败：" + loadError()));
                }
                return;
            }
            fill(bootCombo, md.bootVersions, bootVersion == null ? md.defaultBoot : bootVersion);
            fill(javaCombo, md.javaVersions, javaVersion == null ? md.defaultJava : javaVersion);
            fill(typeCombo, md.types, buildType);
            fill(languageCombo, md.languages, language);
            fill(packagingCombo, md.packagings, packaging);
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
            if (wizardContext != null) {
                wizardContext.setProjectName(name);
                wizardContext.setProjectFileDirectory(getContentEntryPath());
            }

            setBootVersion(idOf(bootCombo));
            setJavaVersion(idOf(javaCombo));
            setBuildType(idOf(typeCombo));
            setLanguage(idOf(languageCombo));
            setPackaging(idOf(packagingCombo));
            setGroupId(groupField.getText().trim());
            setArtifactId(artifactField.getText().trim());
        }

        @Override
        public boolean validate() throws ConfigurationException {
            if (metadata == null || idOf(bootCombo) == null || idOf(bootCombo).isBlank()) {
                throw new ConfigurationException(loadError == null ? "正在加载版本数据，请稍候再点击下一步。" : "版本数据加载失败，请重新进入或重试：" + loadError);
            }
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
        private final DependencyPicker picker = new DependencyPicker(dependencies, () -> {
            if (!loading) {
                metadata = null;
                loadError = null;
                ensureLoading();
            }
        });

        DependenciesPanel() {
            whenMetadataReady(this::updateStep);
        }

        @Override public JComponent getComponent() { return picker; }

        @Override public void updateStep() {
            // A failed load also notifies this listener. Only a user retry may start it again.
            if (metadata == null && loadError == null) ensureLoading();
            Initializr.Metadata md = metadata;
            if (md == null) picker.showLoadError(loadError);
            else picker.setMetadata(md, bootVersion, "Boot " + bootVersion + " · Java " + javaVersion + " · " + buildType);
        }

        @Override public void updateDataModel() { /* Shared set is updated by the picker. */ }

        @Override public boolean validate() throws ConfigurationException {
            String error = picker.validationError();
            if (error != null) throw new ConfigurationException(error);
            return true;
        }

        @Override public boolean isStepVisible() { return true; }
    }

    // ------------------------------------------------------------ 供独立对话框复用

    SettingsPanel createSettingsPanel(String defaultName, String defaultLocation) {
        return new SettingsPanel(defaultName, defaultLocation);
    }

    DependenciesPanel createDependenciesPanel() {
        if (dependencyStep == null) dependencyStep = new DependenciesPanel();
        return dependencyStep;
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
