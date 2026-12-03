package com.stefanie.sprout;

import java.nio.file.Path;

/** Live verification through the same generation method as both UI entry points. */
public final class GenerateSampleProject {
    public static void main(String[] args) throws Exception {
        Initializr.Metadata metadata = Initializr.load(Initializr.DEFAULT_SERVER);
        SpringBootModuleBuilder builder = new SpringBootModuleBuilder();
        String name = args.length > 2 ? args[2] : "sprout-verification";
        builder.setName(name);
        builder.setArtifactId(name);
        builder.setBootVersion(metadata.defaultBoot);
        builder.setJavaVersion("17");
        builder.setLanguage(args.length > 1 ? args[1] : "java");
        builder.toggleDependency("web", true);
        builder.generateTo(Path.of(args[0]));
        System.out.println("GENERATED: " + args[0] + ", Spring Boot " + metadata.defaultBoot);
    }
}
