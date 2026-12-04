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
        int loads;
        @Override void ensureLoading() { loads++; /* Do not fetch Initializr metadata. */ }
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
                check(count(component, JTextField.class) == 4, "page 1 must contain basic fields only");
                check(count(component, JComboBox.class) == 5, "Boot/Java/build/language/packaging selectors must be attached");
                check(count(component, JScrollPane.class) == 0, "dependency chooser must not be attached to the first page");
                check(component.getPreferredSize().height > 100, "panel must have a non-collapsed preferred height");
                ModuleWizardStep[] following = builder.createWizardSteps(null, null);
                check(following.length == 1, "dependencies must be a separate second page");
                check(following[0] == builder.createWizardSteps(null, null)[0], "revisiting must reuse selection state");
                check(builder.getIgnoredSteps().contains(com.intellij.ide.projectWizard.ProjectSettingsStep.class), "skip duplicate generic third settings page");
                com.intellij.ide.util.newProjectWizard.StepSequence sequence = new com.intellij.ide.util.newProjectWizard.StepSequence(step);
                sequence.addSpecificStep(builder.getBuilderId(), following[0]);
                sequence.setType(builder.getBuilderId());
                check(sequence.getSelectedSteps().size() == 2, "IDE StepSequence must expose exactly two selected pages");
                check(sequence.getNextStep(step) == following[0], "native Next must navigate to dependency page");
                check(sequence.getPreviousStep(following[0]) == step, "native Previous must navigate back to basic page");
                Field loadError = SpringBootModuleBuilder.class.getDeclaredField("loadError");
                loadError.setAccessible(true);
                loadError.set(builder, "network unavailable");
                int loads = builder.loads;
                following[0].updateStep();
                check(builder.loads == loads, "failed metadata callback must not start an endless retry loop");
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
                System.out.println("PASS: separate basic/dependency pages, native StepSequence Next/Previous, no duplicate settings page, model writeback, shared selection");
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
