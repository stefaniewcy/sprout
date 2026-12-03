package com.stefanie.sprout;

import com.intellij.openapi.roots.ContentEntry;
import com.intellij.util.lang.JavaVersion;
import org.jetbrains.jps.model.java.JavaResourceRootType;
import org.jetbrains.jps.model.java.JavaSourceRootType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.util.regex.Pattern;

final class GeneratedProjectSupport {
    private GeneratedProjectSupport() {}

    static void configureRoots(ContentEntry entry, Path directory) {
        String url = entry.getUrl();
        for (String language : new String[]{"java", "kotlin", "groovy"}) {
            add(entry, directory, url, "src/main/" + language, false, false);
            add(entry, directory, url, "src/test/" + language, true, false);
        }
        add(entry, directory, url, "src/main/resources", false, true);
        add(entry, directory, url, "src/test/resources", true, true);
        entry.addExcludeFolder(url + "/target");
        entry.addExcludeFolder(url + "/build");
    }

    private static void add(ContentEntry entry, Path directory, String url, String relative, boolean test, boolean resources) {
        if (!Files.isDirectory(directory.resolve(relative))) return;
        if (resources) entry.addSourceFolder(url + "/" + relative, test ? JavaResourceRootType.TEST_RESOURCE : JavaResourceRootType.RESOURCE);
        else entry.addSourceFolder(url + "/" + relative, test ? JavaSourceRootType.TEST_SOURCE : JavaSourceRootType.SOURCE);
    }

    static int javaFeature(String version) {
        JavaVersion parsed = version == null ? null : JavaVersion.tryParse(version);
        return parsed == null ? 0 : parsed.feature;
    }

    /** SDK table version strings can outlive a removed or incomplete JDK installation. */
    static int usableJdkFeature(String home) {
        if (home == null || home.isBlank()) return 0;
        try {
            Path directory = Path.of(home);
            String suffix = java.io.File.separatorChar == '\\' ? ".exe" : "";
            if (!Files.isRegularFile(directory.resolve("bin/java" + suffix))
                    || !Files.isRegularFile(directory.resolve("bin/javac" + suffix))) return 0;
            var release = new java.util.Properties();
            try (var reader = Files.newBufferedReader(directory.resolve("release"))) { release.load(reader); }
            return javaFeature(release.getProperty("JAVA_VERSION", "").replace("\"", ""));
        } catch (IOException | java.nio.file.InvalidPathException error) {
            return 0;
        }
    }

    static int requiredJava(Path directory) throws IOException {
        Path marker = directory.resolve(".sprout-project.properties");
        if (Files.isRegularFile(marker)) {
            var properties = new java.util.Properties();
            try (var reader = Files.newBufferedReader(marker)) { properties.load(reader); }
            String version = properties.getProperty("java.version");
            if (version != null && version.matches("[0-9]+")) return Integer.parseInt(version);
        }
        Path pom = directory.resolve("pom.xml");
        if (!Files.isRegularFile(pom)) return 17;
        var matcher = Pattern.compile("<java\\.version>\\s*([0-9]+)\\s*</java\\.version>").matcher(Files.readString(pom));
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : 17;
    }
}
