package com.stefanie.sprout;

import com.intellij.ide.util.projectWizard.ModuleBuilder;
import com.intellij.openapi.module.ModuleType;
import com.intellij.openapi.util.IconLoader;

import javax.swing.Icon;

/** 模块类型：决定向导列表里显示的名字、图标、描述。 */
public class SpringBootModuleType extends ModuleType<SpringBootModuleBuilder> {

    public static final String ID = "SPROUT_SPRING_BOOT_MODULE";
    private static final Icon ICON = loadIcon();

    private static Icon loadIcon() {
        try {
            return IconLoader.getIcon("/icons/sprout.svg", SpringBootModuleType.class);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public SpringBootModuleType() {
        super(ID);
    }

    @Override
    public SpringBootModuleBuilder createModuleBuilder() {
        return new SpringBootModuleBuilder();
    }

    @Override
    public String getName() {
        return "Sprout · Spring Boot";
    }

    @Override
    public String getDescription() {
        return "Sprout：用 start.spring.io 生成 Spring Boot 项目，原生 Swing 界面，不加载内嵌浏览器";
    }

    @Override
    public Icon getNodeIcon(boolean isOpened) {
        return ICON;
    }

    public static ModuleBuilder create() {
        return new SpringBootModuleBuilder();
    }
}
