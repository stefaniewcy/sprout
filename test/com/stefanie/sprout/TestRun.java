package com.stefanie.sprout;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;

/** 离线自检：验证 metadata 解析 + starter.zip 下载解压，不依赖 IDE。 */
public class TestRun {
    public static void main(String[] args) throws Exception {
        Initializr.Metadata md = Initializr.load(Initializr.DEFAULT_SERVER);
        System.out.println("Boot 版本: " + md.bootVersions.size() + " 个, 默认=" + md.defaultBoot);
        System.out.println("Java 版本: " + md.javaVersions);
        System.out.println("构建工具: " + md.types);
        System.out.println("语言: " + md.languages);
        System.out.println("打包: " + md.packagings);
        System.out.println("依赖分组: " + md.groups.size());
        int items = 0;
        for (Initializr.Group g : md.groups) {
            items += g.items.size();
        }
        System.out.println("依赖条目: " + items);
        if (!md.groups.isEmpty()) {
            Initializr.Group g0 = md.groups.get(0);
            System.out.println("  示例分组: " + g0.name + " -> " + g0.items.subList(0, Math.min(3, g0.items.size())));
        }

        Map<String, String> p = new LinkedHashMap<>();
        p.put("type", "maven-project");
        p.put("language", "java");
        p.put("bootVersion", md.defaultBoot);
        p.put("baseDir", "sb-demo");
        p.put("groupId", "com.example");
        p.put("artifactId", "sb-demo");
        p.put("name", "sb-demo");
        p.put("description", "demo");
        p.put("packageName", "com.example.sbdemo");
        p.put("packaging", "jar");
        p.put("javaVersion", md.defaultJava);
        p.put("dependencies", "web,lombok");

        byte[] zip = Initializr.starterZip(Initializr.DEFAULT_SERVER, p);
        System.out.println("zip 大小: " + zip.length + " bytes");

        Path target = Paths.get("D:/Users/Jiango/workbuddy/workspace/2026-12-03-10-50-36/_probe/gen");
        Initializr.deleteRecursively(target);
        Initializr.unzip(zip, target);
        System.out.println("解压到: " + target);
        try (var s = Files.walk(target)) {
            s.filter(Files::isRegularFile).limit(20).forEach(f -> System.out.println("   " + target.relativize(f)));
        }
        System.out.println("文件总数: " + Files.walk(target).filter(Files::isRegularFile).count());
    }
}
