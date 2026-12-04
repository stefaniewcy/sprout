# Sprout — Spring Boot Project Wizard

面向 IntelliJ IDEA 社区版/免费模式的 Spring Boot 项目生成插件。使用原生 Swing 表单调用 `start.spring.io`，无需内嵌浏览器，也不依赖付费 Spring 插件。

当前版本：**1.4.0**。插件 ID：`com.stefanie.sprout`。

## 功能

- 新建项目向导中的 **Sprout · Spring Boot**，以及 Tools、File → New 菜单中的独立生成对话框。
- 选择 Spring Boot / Java 版本、Maven / Gradle、Java / Kotlin / Groovy、Jar / War，填写项目名称、位置、Group 和 Artifact。
- **两页流程**：第一页填写基本信息，下一步进入完整依赖选择页，可返回修改而不丢失选择。
- **分类依赖选择**：左侧是按官方顺序排列的可折叠分类，右侧上方显示当前依赖介绍，下方汇总已选项；分隔条可拖动，暂不加图标。
- **搜索与介绍**：支持名称、ID、分类和介绍搜索；点击名称/上下键查看介绍，勾选框/空格改变选择。搜索不会隐藏右侧已选项。
- **版本校验**：显示官方兼容范围与文档链接。切换 Boot 版本后保留已选项，不兼容项明确标记并阻止生成。
- **默认选中 Spring Web**，用户取消后不会再次自动勾选。基础启动和测试依赖由 Initializr 按选项生成，不额外默认添加数据库、安全或 Lombok 依赖。
- 选中 Spring Web 时，生成最小 Controller、Service、对应测试和 `SPROUT-EXAMPLE.md`，支持三种语言。
- 使用 Initializr **v2.3 元数据协议**，避免现代 Boot 版本被转换为旧式 `.RELEASE` 标识。
- 新建项目使用标准 Java 模块，自动标记源码、资源和测试目录；打开 Sprout 项目时，自动配置兼容 JDK 并注册 Maven 构建。

## 兼容范围

| 项目 | 当前范围 |
|---|---|
| IDE | IntelliJ IDEA **2026.3 / build `263.*`** |
| 插件运行时 | IDE 自带 JBR 25，当前插件按 Java 25 字节码编译 |
| IDE 插件依赖 | 标准 Java 和 Maven 插件（社区版/免费模式可用），不依赖 Ultimate / 付费 Spring 插件 |
| 网络 | 插件需要访问 `https://start.spring.io`；生成项目构建还需访问 Maven/Gradle 依赖仓库 |
| 项目 JDK | 与表单所选 Java 版本匹配，与插件自身运行时分别配置 |
| 系统 | 当前在 Windows 环境验证；其他系统尚未验证 |

面向社区版不代表兼容所有历史社区版。`plugin.xml` 当前限定 `since-build="263" until-build="263.*"`，其他 IDE 版本需要单独验证平台 API 和向导回调。

Spring Boot、Java 和依赖列表来自服务端，支持范围以当前下拉选项为准。IDEA 版本不会限制 Initializr 服务本身；生成的应用可通过普通 Java 主类或 Maven/Gradle 启动。

## 安装和更新

1. 获取构建好的 `plugin.jar`。
2. IDEA → Settings → Plugins → 齿轮菜单 → **Install Plugin from Disk…**。
3. 选择 JAR，按提示重启 IDEA。

手动替换已安装 JAR 时，先完全退出 IDEA，再备份旧插件并替换。历史安装目录可能保留旧名称，应根据插件 ID 确认更新对象，避免重复安装。

本机的 `应用插件更新.cmd` 和 `codex-workspace/` 中的部署辅助脚本仅用于本地调试，不作为源码分发或安装的前置条件，也不纳入版本控制。

## 使用

通过任一入口进入：

- File → New → Project… → **Sprout · Spring Boot**：基本信息 → 下一步 → 分类依赖选择。
- Tools → **新建 Spring Boot 项目（Sprout）…**：先填写项目信息，再进入依赖选择页。
- File → New → **新建 Spring Boot 项目（Sprout）…**：与 Tools 入口相同。

填写名称和项目父目录，选择版本与构建工具；包名由 Group 和 Artifact 推导。选择依赖后生成，插件下载 `starter.zip`、解压到目标目录，并在选中 Spring Web 时补充示例文件。

依赖页默认展开 Web，其他分类可以独立展开/折叠。左侧保留已选依赖的勾选状态，右侧可以逐项移除或清空。搜索时自动展开命中分类，清空搜索后恢复先前折叠状态。官方介绍目前以英文为主，长介绍和已选项分别滚动；参考文档在系统浏览器中打开。

第一页和依赖页都提供加载失败后的重试入口。若返回第一页改动 Boot 版本，依赖页会重新检查版本范围，要求移除不兼容项或切回兼容版本。

生成项目会先标记源码与资源目录。插件在 `.sprout-project.properties` 中记录选中的 Java 版本；项目打开后选择兼容的已注册 JDK，没有合适的已注册 JDK 时尝试使用版本足够的 IDE 运行时，并自动把 `pom.xml` 注册为 Maven 工程。Maven 导入器也使用选定的 JDK。等待依赖同步完成后，运行生成的 `*Application` 主类。旧版项目通过 `SPROUT-EXAMPLE.md` 识别；Gradle 项目仍需完成 Gradle 导入；额外选中数据库、安全等依赖后，需要补充对应配置。

### 最小 Web 示例

以默认 Java 项目为例，包路径取决于填写的 Group 和 Artifact：

```text
src/main/java/<包路径>/
├── *Application.java             # Initializr 生成的启动类
├── controller/GreetingController.java # GET /api/hello
└── service/GreetingService.java   # 由 Controller 构造方法注入
src/test/java/<包路径>/
├── *ApplicationTests.java        # Initializr 生成的上下文测试
├── service/GreetingServiceTest.java # 业务返回值单元测试
└── controller/GreetingControllerTest.java # 随机端口启动应用，发送真实 HTTP 请求
SPROUT-EXAMPLE.md
```

Kotlin / Groovy 项目分别使用对应语言的源码目录和扩展名。不勾选 Spring Web 时，不附加这组示例。

| 请求 | 默认返回 |
|---|---|
| `GET http://localhost:8080/api/hello` | `Hello, World!` |
| `GET http://localhost:8080/api/hello?name=Sprout` | `Hello, Sprout!` |

Windows PowerShell 中，在**生成项目目录**运行以下对应命令：

```powershell
# Maven 项目
.\mvnw.cmd test
.\mvnw.cmd spring-boot:run

# Gradle 项目
.\gradlew.bat test
.\gradlew.bat bootRun
```

## 源码结构

```text
src/com/stefanie/sprout/
├── SpringBootModuleBuilder.java  # 参数、首屏表单、双列依赖、共享生成流程
├── SpringBootModuleType.java     # 生成器名称与图标
├── NewProjectDialog.java         # 独立对话框
├── NewProjectAction.java         # 菜单入口
├── Initializr.java               # 元数据、ZIP 下载与解压
├── DependencyPicker.java         # 分类树、介绍、已选列表、搜索与折叠状态
├── DependencyCompatibility.java  # 官方版本范围校验
├── SampleProjectWriter.java      # 按语言写入示例，拒绝覆盖同名示例文件
├── GeneratedProjectSupport.java  # 源码/资源根目录类型和 JDK 版本判断
├── SproutProjectStartupActivity.java # 项目打开后的 JDK 配置、Maven 注册
└── Json.java                     # 无第三方依赖的 JSON 解析
resources/
├── META-INF/plugin.xml
├── icons/sprout.svg
└── samples/{java,kotlin}/         # Groovy 复用兼容的 Java 语法模板
test/com/stefanie/sprout/
├── WizardPanelTest.java          # 首屏表单与参数回写
├── DependencySelectionTest.java  # 分类、介绍、搜索隔离、折叠恢复、版本校验与界面渲染
├── SampleProjectTest.java        # 三种语言模板、路径校验与覆盖保护
├── InitializrProtocolTest.java   # 本地 HTTP 服务验证元数据协议
├── GeneratedProjectSupportTest.java # 根目录标记与 JDK 版本策略
├── CrossVolumeUnzipTest.java     # JVM 临时目录与目标目录跨盘时的解压回归测试
├── GenerateSampleProject.java    # 使用实际生成入口创建验证项目
└── TestRun.java                  # 历史联网探针，运行前需检查硬编码输出目录
```

`codex-workspace/` 保存本机构建、验证项目、日志、安装记录和旧插件备份；`out/`、`dist/`、JAR、编译参数文件也属于本地产物。上述内容由 `.gitignore` 排除。源码、示例模板和测试源码需要提交。

## 从源码构建

插件构建只需 IDEA 2026.3 自带的 `javac` 和 Python 3 标准库，不需要下载 IntelliJ SDK，也不需要 Maven/Gradle。以下命令在 Windows PowerShell 的**插件项目根目录**运行；将 `IDEA_HOME` 改为本机安装路径。

```powershell
$env:IDEA_HOME = 'D:\Program Files\JetBrains\IntelliJ IDEA 2026.3.0.1'
@'
from pathlib import Path
import os
import subprocess
import tempfile
import zipfile

root = Path.cwd()
ide = Path(os.environ["IDEA_HOME"])
workspace = root / "codex-workspace"
workspace.mkdir(exist_ok=True)
classes = Path(tempfile.mkdtemp(prefix="build-", dir=workspace)) / "classes"
classes.mkdir()
classpath = ";".join(str(ide / part) for part in (
    "lib/*", "plugins/java/lib/*", "plugins/java/lib/modules/*", "plugins/maven-plugin/lib/*"))
sources = sorted(str(p) for p in (root / "src").rglob("*.java"))
assert sources, "Run this command from the plugin project root"
subprocess.run([str(ide / "jbr/bin/javac.exe"), "-encoding", "UTF-8",
                "-cp", classpath, "-d", str(classes), *sources], check=True)
with zipfile.ZipFile(root / "plugin.jar", "w", zipfile.ZIP_DEFLATED) as jar:
    for base in (classes, root / "resources"):
        for path in sorted(base.rglob("*")):
            if path.is_file():
                jar.write(path, path.relative_to(base).as_posix())
print("Built:", root / "plugin.jar")
'@ | python -
if ($LASTEXITCODE -ne 0) { throw 'Plugin build failed' }
```

此流程会把**全部 resources** 打包，包括 `samples/`，且不依赖本机 `codex-workspace` 中已有的脚本。历史 `build.sh` 仍依赖仓库外的 `../_probe/Pack.java`，独立获取源码时请优先使用上述流程。

## 验证结果与限制

1.3.0 已在 Windows / IDEA 2026.3 API / JBR 25 环境完成：

- 四组离线检查：首屏表单、依赖双列行为、示例文件生成、Initializr 协议。
- 实际请求 Initializr 生成 Java、Kotlin、Groovy 三个 Maven 项目，以 Java 17 为编译目标、JBR 25 为运行环境执行测试。
- 每个项目的上下文测试、Service 测试、真实 HTTP Controller 测试通过，共 **9 个测试通过**。

以上构建验证不替代所有 IDE 版本的交互测试。Gradle、War、其他 JDK 运行环境和其他操作系统未在这轮验证中覆盖。

- 请使用不存在或为空的目标目录。UI 会校验目录，但 ZIP 搬运层仍可能覆盖冲突文件，不能把已有项目作为生成目标。
- 网络请求使用 JDK `HttpClient`，不会自动采用 IDEA 的代理配置；生成失败时需检查 JVM 所在环境的连通性。
- 元数据加载失败后的重试和错误展示仍可改进；当前没有可配置的 Initializr 服务地址，地址定义于 `Initializr.DEFAULT_SERVER`。
- 官方服务不保证提供历史 Boot/JDK 组合。更换为自建服务还需验证元数据协议、版本和示例模板兼容性。

### 首屏空白问题说明

1.2.1 起使用 `getCustomOptionsStep(WizardContext, Disposable)` 修复首屏渲染。1.4.0 将首屏改为基本信息，通过 `createWizardSteps()` 提供独立依赖页，并用 `getIgnoredSteps()` 跳过重复的通用设置页。每页独立持有控件，共用 builder 的选择状态。

原因是本机 build 263 的 `ProjectTypeStep` 通过 `showCustomOptions()` 获取首屏，而部分 `SettingsStep` 组件注入方法是空实现。后续适配其他 IDE 版本时，应检查实际调用链，不能仅放宽版本声明。

## 更新日志

### 1.4.0

- 原生 New Project 与 Tools 入口均采用基本信息、依赖选择两页流程，Tools 单独提供上一步与取消按钮。
- 左侧依赖按官方分类折叠展示；右侧上方介绍及文档、下方已选依赖，支持拖动分隔条。
- 保留官方分类顺序，解析介绍、文档链接和版本范围；搜索支持介绍并保留已选项、恢复分类折叠状态。
- 焦点与勾选分离，支持上下键浏览、空格选择；切换版本后标记不兼容依赖，校验通过才能生成。
- 新增原生步骤序列和依赖界面回归检查；暂不提供图标。

### 1.3.3

- JDK 自动选择增加磁盘校验：必须存在 `bin/java`、`bin/javac`（Windows 为 `.exe`），并从 `release` 文件读取实际版本。
- 跳过安装不完整或已失效的 SDK，不再仅凭 IDEA 缓存的版本号选择 JDK。
- IDE 运行时兜底也检查完整性，并避免重复的 SDK 名称。

### 1.3.2

- Controller 放入 `controller` 包，Service 放入 `service` 包，测试使用对应的分包结构。
- 同步 Java、Kotlin、Groovy 模板的包名和导入；启动类保留在根包，自动扫描下级组件。
- 新项目使用标准 Java 模块，自动标记主源码、主资源、测试源码和测试资源目录。
- Sprout 项目打开时自动选择兼容 JDK，并通过免费 Maven 插件注册、同步 `pom.xml`，避免仅按普通 XML/空模块处理。

### 1.3.1

- 修复 Windows 系统临时目录与项目目录位于不同盘符时，移动 `.mvn` 等非空目录失败、项目缺少源码的问题。
- ZIP 临时解压目录改为创建在目标项目目录内，保证目录移动发生在同一文件系统，并在结束后清理。
- 增加 D 盘 JVM 临时目录 → C 盘目标目录的回归验证。

### 1.3.0

- 依赖分为未选/已选两列，支持实时移动和左侧搜索。
- 默认选中最小 Web 依赖，保留用户主动取消的状态。
- 添加 Controller + Service 示例、单元测试、HTTP 集成测试与使用说明。
- 新建项目向导和独立对话框共用示例生成逻辑。
- 修复元数据协议导致的旧式 Boot 版本标识问题。

### 1.2.1

- 修复新建项目向导首屏空白及重复组件问题。
- 插件更名为 Sprout，包名和插件 ID 为 `com.stefanie.sprout`。

### 1.0.0–1.2.0

- 实现 Initializr 客户端、原生表单、独立对话框和菜单入口。
- 保留旧版向导适配过程，后续由 1.2.1 的首屏实现替代。

## License

[MIT](LICENSE) © 2026 stefanie。IntelliJ IDEA 为 JetBrains 商标，本项目为独立插件。
