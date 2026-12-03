package com.stefanie.sprout;

import com.intellij.ide.impl.ProjectUtil;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.ProjectManager;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.Messages;

import javax.swing.JComponent;
import javax.swing.JPanel;
import java.awt.CardLayout;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 独立的「新建 Spring Boot 项目」对话框：纯 Swing 两步表单，
 * 不依赖 New Project 向导的渲染机制，因此不会出现空白面板。
 */
public class NewProjectDialog extends DialogWrapper {

    private final SpringBootModuleBuilder builder = new SpringBootModuleBuilder();
    private final SpringBootModuleBuilder.SettingsPanel infoStep;
    private final SpringBootModuleBuilder.DependenciesPanel depsStep;

    private final CardLayout cards = new CardLayout();
    private final JPanel root = new JPanel(cards);
    private int step;

    public NewProjectDialog() {
        super(true);
        setTitle("Sprout — 新建 Spring Boot 项目");

        infoStep = builder.createSettingsPanel(null, null);
        depsStep = builder.createDependenciesPanel();
        root.add(infoStep.getComponent(), "info");
        root.add(depsStep.getComponent(), "deps");

        init();
        updateButtons();
    }

    @Override
    protected JComponent createCenterPanel() {
        return root;
    }

    @Override
    protected void doOKAction() {
        if (step == 0) {
            if (!infoStep.validate()) {
                Messages.showWarningDialog("请填写名称，并确保目标目录不存在或为空。", "无法继续");
                return;
            }
            infoStep.updateDataModel();
            step = 1;
            cards.show(root, "deps");
            updateButtons();
            return;
        }

        depsStep.updateDataModel();
        final Path target = Paths.get(builder.getContentEntryPath());
        try {
            ProgressManager.getInstance().runProcessWithProgressSynchronously(() -> {
                try {
                    builder.generateTo(target);
                } catch (Exception e) {
                    throw new RuntimeException(e.getMessage() == null ? e.toString() : e.getMessage(), e);
                }
            }, "正在从 start.spring.io 生成项目…", false,
                    ProjectManager.getInstance().getDefaultProject());
        } catch (RuntimeException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            Messages.showErrorDialog("项目生成失败：" + cause.getMessage(), "生成失败");
            return;
        }

        super.doOKAction();
        ProjectUtil.openOrImport(target.toString(), null, true);
    }

    @Override
    public void doCancelAction() {
        if (step > 0) {
            step = 0;
            cards.show(root, "info");
            updateButtons();
            return;
        }
        super.doCancelAction();
    }

    private void updateButtons() {
        if (step == 0) {
            setOKButtonText("下一步");
            setCancelButtonText("取消");
        } else {
            setOKButtonText("生成");
            setCancelButtonText("上一步");
        }
    }
}
