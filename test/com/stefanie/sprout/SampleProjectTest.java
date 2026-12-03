package com.stefanie.sprout;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.LinkedHashMap;

public final class SampleProjectTest {
    public static void main(String[] args) throws Exception {
        Path workspace = Path.of(args[0]).toAbsolutePath();
        Path fixture = Files.createTempDirectory(workspace, "sample-fixture-");
        for (String language : new String[]{"java", "kotlin", "groovy"}) {
            Map<String, String> params = new LinkedHashMap<>(Map.of("language", language, "dependencies", "web", "packageName", "com.example.demo"));
            Path target = fixture.resolve(language);
            SampleProjectWriter.write(target, params);
            String extension = language.equals("kotlin") ? "kt" : language;
            Path controller = target.resolve("src/main/" + language + "/com/example/demo/controller/GreetingController." + extension);
            check(Files.readString(controller).contains("/api/hello"), "controller endpoint missing");
            check(Files.readString(controller).contains("package com.example.demo.controller"), "controller package must match folder");
            check(Files.readString(controller).contains("import com.example.demo.service.GreetingService"), "controller must import service from its package");
            Path service = target.resolve("src/main/" + language + "/com/example/demo/service/GreetingService." + extension);
            check(Files.readString(service).contains("package com.example.demo.service"), "service package must match folder");
            check(Files.readString(target.resolve("src/test/" + language + "/com/example/demo/controller/GreetingControllerTest." + extension)).contains("RANDOM_PORT"), "real HTTP integration test missing");
            check(Files.readString(target.resolve("src/test/" + language + "/com/example/demo/service/GreetingServiceTest." + extension)).contains("package com.example.demo.service"), "service test package must match folder");
            check(!Files.exists(target.resolve("src/main/" + language + "/com/example/demo/GreetingController." + extension)), "no flat duplicate controller");
            boolean rejected = false;
            try { SampleProjectWriter.write(target, params); }
            catch (java.io.IOException expected) { rejected = true; }
            check(rejected, "existing sample files must never be overwritten");
            params.put("dependencies", "");
            Path noWeb = target.resolve("without-web");
            SampleProjectWriter.write(noWeb, params);
            check(!Files.exists(noWeb), "no web dependency must mean no web sample");
            params.put("dependencies", "web");
            params.put("packageName", "../escape");
            rejected = false;
            try { SampleProjectWriter.write(target.resolve("invalid"), params); }
            catch (java.io.IOException expected) { rejected = true; }
            check(rejected, "invalid package paths must be rejected");
        }
        System.out.println("PASS: Java/Kotlin/Groovy templates, HTTP tests, overwrite protection, optional Web, package validation");
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
