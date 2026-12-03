#!/usr/bin/env bash
# 重新编译并打包 sprout-idea-plugin 插件
# 用法: bash build.sh   （输出 plugin.jar）
set -e
cd "$(dirname "$0")"

IDEA="${IDEA_HOME:-/d/Program Files/JetBrains/IntelliJ IDEA 2026.3.0.1}"
JAVAC="$IDEA/jbr/bin/javac"
JAVA="$IDEA/jbr/bin/java"

# 注意：JavaSdk / JavaModuleType 在 plugins/java/lib/modules/intellij.java.jar，
# MavenProjectsManager 在 plugins/maven-plugin/lib/intellij.maven.jar，
# 少这两组会在 SproutProjectStartupActivity 上直接编译失败。
CP=$(ls "$IDEA"/lib/*.jar \
        "$IDEA"/plugins/java/lib/*.jar \
        "$IDEA"/plugins/java/lib/modules/*.jar \
        "$IDEA"/plugins/maven-plugin/lib/*.jar \
        "$IDEA"/plugins/maven-plugin/lib/modules/*.jar 2>/dev/null \
      | sed 's|^/d/|D:/|' | tr '\n' ';')

{
  echo "-nowarn"
  echo "-encoding UTF-8"
  echo "-d out"
  printf -- "-cp \"%s\"\n" "$CP"
  find src -name "*.java"
} > javac.args

rm -rf out && mkdir -p out
"$JAVAC" @javac.args

# 打包工具（只需 javac 一次）
if [ ! -f ../_probe/Pack.class ]; then
  "$JAVAC" -d ../_probe ../_probe/Pack.java
fi

rm -rf dist && mkdir -p dist
cp -r out/com dist/
cp -r resources/. dist/

rm -f plugin.jar
"$JAVA" -cp ../_probe Pack plugin.jar dist

echo "done: plugin.jar"
