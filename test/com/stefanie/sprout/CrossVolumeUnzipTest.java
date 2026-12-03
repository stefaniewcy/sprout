package com.stefanie.sprout;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Invoke with a C-drive fixture parent while java.io.tmpdir is on D: to reproduce Windows rename failure. */
public final class CrossVolumeUnzipTest {
    public static void main(String[] args) throws Exception {
        Path parent = Path.of(args[0]).toAbsolutePath().normalize();
        Files.createDirectories(parent);
        Path target = Files.createTempDirectory(parent, "cross-volume-");
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            entry(zip, "demo/.gitignore", "target/\n");
            entry(zip, "demo/.mvn/wrapper/maven-wrapper.properties", "distributionUrl=example\n");
            entry(zip, "demo/pom.xml", "<project/>\n");
            entry(zip, "demo/src/main/java/com/example/DemoApplication.java", "package com.example; class DemoApplication {}\n");
        }
        Initializr.unzip(buffer.toByteArray(), target);
        if (!Files.isRegularFile(target.resolve(".mvn/wrapper/maven-wrapper.properties"))
                || !Files.isRegularFile(target.resolve("pom.xml"))
                || !Files.isRegularFile(target.resolve("src/main/java/com/example/DemoApplication.java"))) {
            throw new AssertionError("Every nested directory must reach the target across volumes");
        }
        System.out.println("PASS: nested ZIP extraction with JVM temp=" + System.getProperty("java.io.tmpdir") + ", target=" + target);
    }

    private static void entry(ZipOutputStream zip, String name, String body) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(body.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
