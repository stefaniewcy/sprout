package com.stefanie.sprout;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/** Adds a runnable Web example using only project dependencies, independent of IDE Spring support. */
final class SampleProjectWriter {
    private SampleProjectWriter() {}

    static void write(Path directory, Map<String, String> params) throws IOException {
        if (!Arrays.asList(params.getOrDefault("dependencies", "").split(",")).contains("web")) return;
        String language = params.getOrDefault("language", "java");
        String extension;
        switch (language) {
            case "java": extension = "java"; break;
            case "kotlin": extension = "kt"; break;
            case "groovy": extension = "groovy"; break;
            default: throw new IOException("不支持示例代码的语言：" + language);
        }
        String packageName = params.get("packageName");
        if (packageName == null || !packageName.matches("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)*")) {
            throw new IOException("示例代码需要有效的包名：" + packageName);
        }
        Path root = directory.toAbsolutePath().normalize();
        Map<Path, String> files = new LinkedHashMap<>();
        String templates = "kotlin".equals(language) ? "kotlin" : "java";
        for (String name : new String[]{"GreetingService", "GreetingController", "GreetingServiceTest", "GreetingControllerTest"}) {
            String sourceSet = name.endsWith("Test") ? "test" : "main";
            String layer = name.startsWith("GreetingController") ? "controller" : "service";
            Path target = root.resolve("src/" + sourceSet + "/" + language + "/" + packageName.replace('.', '/') + "/" + layer + "/" + name + "." + extension);
            String resource = "/samples/" + templates + "/" + name + ".txt";
            try (InputStream input = SampleProjectWriter.class.getResourceAsStream(resource)) {
                if (input == null) throw new IOException("缺少示例模板：" + resource);
                files.put(target, new String(input.readAllBytes(), StandardCharsets.UTF_8).replace("@PACKAGE@", packageName));
            }
        }
        files.put(root.resolve("SPROUT-EXAMPLE.md"), """
                # Spring Web 示例

                IDEA 社区版可使用 Maven/Gradle 导入项目，配置与所选 Java 版本匹配的 JDK，运行 Application 主类。

                Maven：`mvnw.cmd test` / `mvnw.cmd spring-boot:run`
                Gradle：`gradlew.bat test` / `gradlew.bat bootRun`
                macOS/Linux 使用 `./mvnw` 或 `./gradlew`。

                启动后访问 http://localhost:8080/api/hello ，返回 `Hello, World!`。
                访问 http://localhost:8080/api/hello?name=Sprout ，返回 `Hello, Sprout!`。

                controller.GreetingController 通过构造方法注入 service.GreetingService，启动类保留在根包。
                测试目录中的 controller、service 包与主源码结构保持一致。
                GreetingServiceTest 验证业务返回值；GreetingControllerTest 使用随机端口启动真实应用并发送 HTTP 请求。
                这些示例不要求付费版 Spring 插件。主动添加数据库或安全依赖后，还需要对应配置。
                """);
        // Check every destination before writing; never replace user files.
        for (Path target : files.keySet()) {
            if (!target.startsWith(root) || Files.exists(target)) throw new IOException("示例文件已存在或路径无效：" + target);
        }
        for (Map.Entry<Path, String> file : files.entrySet()) {
            Files.createDirectories(file.getKey().getParent());
            Files.writeString(file.getKey(), file.getValue(), StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
        }
    }
}
