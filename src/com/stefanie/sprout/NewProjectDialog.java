package com.stefanie.sprout;

import com.intellij.ide.impl.ProjectUtil;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.ProjectManager;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.Messages;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.Action;
import javax.swing.AbstractAction;
import java.awt.event.ActionEvent;
import com.intellij.openapi.options.ConfigurationException;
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
    private final Action previous = new AbstractAction("上一步") {
        @Override public void actionPerformed(ActionEvent event) {
            step = 0;
            cards.show(root, "info");
            updateButtons();
        }
    };

    public NewProjectDialog() {
        super(true);
        setTitle("Sprout — 新建 Spring Boot 项目");

        infoStep = builder.createSettingsPanel(null, null);
        depsStep = builder.createDependenciesPanel();
        root.add(infoStep.getComponent(), "info");
        root.add(depsStep.getComponent(), "deps");
        root.setPreferredSize(new java.awt.Dimension(1000, 620));

        init();
        setResizable(true);
        updateButtons();
    }

    @Override
    protected JComponent createCenterPanel() {
        return root;
    }

    @Override
    protected void doOKAction() {
        if (step == 0) {
            try {
            if (!infoStep.validate()) {
                Messages.showWarningDialog("请填写名称，并确保目标目录不存在或为空。", "无法继续");
                return;
            }
            } catch (ConfigurationException error) {
                Messages.showWarningDialog(error.getMessage(), "无法继续");
                return;
            }
            infoStep.updateDataModel();
            depsStep.updateStep();
            step = 1;
            cards.show(root, "deps");
            updateButtons();
            return;
        }

        try {
            if (!depsStep.validate()) return;
        } catch (ConfigurationException error) {
            Messages.showWarningDialog(error.getMessage(), "无法生成");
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
    protected Action[] createActions() { return new Action[]{previous, getOKAction(), getCancelAction()}; }

    @Override protected String getDimensionServiceKey() { return "Sprout.TwoPageProjectWizard"; }

    private void updateButtons() {
        if (step == 0) {
            previous.setEnabled(false);
            setOKButtonText("下一步");
            setCancelButtonText("取消");
        } else {
            previous.setEnabled(true);
            setOKButtonText("生成");
            setCancelButtonText("取消");
        }
    }
}
