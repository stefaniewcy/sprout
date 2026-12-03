package com.stefanie.sprout;

import com.intellij.openapi.roots.ContentEntry;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jetbrains.jps.model.java.JavaSourceRootType;
import org.jetbrains.jps.model.java.JavaResourceRootType;

public final class GeneratedProjectSupportTest {
    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory(Path.of(args[0]), "root-marking-");
        for (String relative : new String[]{"src/main/java", "src/test/java", "src/main/resources", "src/test/resources"}) Files.createDirectories(directory.resolve(relative));
        Map<String, Object> roots = new LinkedHashMap<>();
        ContentEntry entry = (ContentEntry) Proxy.newProxyInstance(ContentEntry.class.getClassLoader(), new Class<?>[]{ContentEntry.class}, (proxy, method, values) -> {
            if (method.getName().equals("getUrl")) return "file:///test-project";
            if (method.getName().equals("addSourceFolder")) roots.put((String) values[0], values[1]);
            return null;
        });
        GeneratedProjectSupport.configureRoots(entry, directory);
        check(roots.size() == 4, "only existing source/resource folders must be registered");
        check(roots.get("file:///test-project/src/main/java") == JavaSourceRootType.SOURCE, "mark Java sources");
        check(roots.get("file:///test-project/src/test/java") == JavaSourceRootType.TEST_SOURCE, "mark test sources");
        check(roots.get("file:///test-project/src/main/resources") == JavaResourceRootType.RESOURCE, "mark resources");
        check(roots.get("file:///test-project/src/test/resources") == JavaResourceRootType.TEST_RESOURCE, "mark test resources");
        check(GeneratedProjectSupport.javaFeature("java version \"1.8.0_432\"") == 8, "detect incompatible JDK 8");
        check(GeneratedProjectSupport.javaFeature("openjdk version \"25.0.4.1\"") == 25, "detect current JBR feature");
        Path fakeJdk = directory.resolve("incomplete-jdk");
        Files.createDirectories(fakeJdk);
        Files.writeString(fakeJdk.resolve("release"), "JAVA_VERSION=\"17.0.2\"\n");
        check(GeneratedProjectSupport.usableJdkFeature(fakeJdk.toString()) == 0, "reject registered JDK with missing java and javac");
        check(GeneratedProjectSupport.usableJdkFeature(null) == 0, "reject SDK without a home path");
        check(GeneratedProjectSupport.usableJdkFeature(System.getProperty("java.home")) == Runtime.version().feature(), "accept complete IDE JDK and read its disk version");
        Files.writeString(directory.resolve("pom.xml"), "<project><properties><java.version>21</java.version></properties></project>");
        check(GeneratedProjectSupport.requiredJava(directory) == 21, "read requested project JDK from POM");
        Files.writeString(directory.resolve(".sprout-project.properties"), "java.version=25\n");
        check(GeneratedProjectSupport.requiredJava(directory) == 25, "read selected JDK for all Sprout projects including Gradle and projects without Web");
        System.out.println("PASS: source/resource/test root types and JDK version compatibility policy");
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
