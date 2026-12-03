package com.stefanie.sprout;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.WriteAction;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.projectRoots.JavaSdk;
import com.intellij.openapi.projectRoots.ProjectJdkTable;
import com.intellij.openapi.projectRoots.Sdk;
import com.intellij.openapi.roots.ProjectRootManager;
import com.intellij.openapi.startup.StartupActivity;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.vfs.LocalFileSystem;
import org.jetbrains.idea.maven.project.MavenProjectsManager;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Runs only for Sprout projects, after the IDE opens their module model. Maven support is free. */
public final class SproutProjectStartupActivity implements StartupActivity, DumbAware {
    private static final Logger LOG = Logger.getInstance(SproutProjectStartupActivity.class);

    @Override public void runActivity(Project project) {
        String base = project.getBasePath();
        if (base == null || (!Files.isRegularFile(Path.of(base, ".sprout-project.properties"))
                && !Files.isRegularFile(Path.of(base, "SPROUT-EXAMPLE.md")))) return;
        ApplicationManager.getApplication().invokeLater(() -> {
            if (project.isDisposed()) return;
            try {
                Path directory = Path.of(base);
                configureSdk(project, GeneratedProjectSupport.requiredJava(directory));
                var pom = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(directory.resolve("pom.xml"));
                if (pom != null) {
                    MavenProjectsManager manager = MavenProjectsManager.getInstance(project);
                    Sdk sdk = ProjectRootManager.getInstance(project).getProjectSdk();
                    if (sdk != null) manager.getImportingSettings().setJdkForImporter(sdk.getName());
                    if (manager.isManagedFile(pom)) manager.forceUpdateAllProjectsOrFindAllAvailablePomFiles();
                    else manager.addManagedFilesOrUnignore(List.of(pom));
                }
            } catch (Exception error) {
                LOG.warn("Sprout project setup failed", error);
                Messages.showErrorDialog(project, "项目已生成，但自动配置失败：" + error.getMessage()
                        + "\n请检查 Project SDK，并在 pom.xml 上选择 Add as Maven Project。", "Sprout 项目配置");
            }
        });
    }

    private static void configureSdk(Project project, int required) {
        ProjectRootManager roots = ProjectRootManager.getInstance(project);
        Sdk current = roots.getProjectSdk();
        if (current != null && current.getSdkType() instanceof JavaSdk
                && GeneratedProjectSupport.usableJdkFeature(current.getHomePath()) >= required) return;
        ProjectJdkTable table = ProjectJdkTable.getInstance();
        Sdk best = null;
        int bestFeature = Integer.MAX_VALUE;
        for (Sdk sdk : table.getAllJdks()) {
            int feature = sdk.getSdkType() instanceof JavaSdk ? GeneratedProjectSupport.usableJdkFeature(sdk.getHomePath()) : 0;
            if (feature >= required && feature < bestFeature) {
                best = sdk;
                bestFeature = feature;
            }
        }
        if (best == null) {
            String home = System.getProperty("java.home");
            int feature = GeneratedProjectSupport.usableJdkFeature(home);
            if (feature < required) throw new IllegalStateException("需要完整可用的 JDK " + required + " 或更高版本，请先配置匹配的 JDK");
            String name = "Sprout JDK " + feature;
            for (int suffix = 2; table.findJdk(name) != null; suffix++) name = "Sprout JDK " + feature + " (" + suffix + ")";
            String sdkName = name;
            best = WriteAction.compute(() -> {
                Sdk registered = JavaSdk.getInstance().createJdk(sdkName, home, false);
                table.addJdk(registered);
                return registered;
            });
        }
        Sdk selected = best;
        WriteAction.run(() -> roots.setProjectSdk(selected));
    }
}
