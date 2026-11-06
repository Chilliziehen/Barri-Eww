# Barri-Eww

A RenderGraph-driven rendering toolchain in development for Minecraft Java Edition.
The target architecture combines per-frame graph planning, user-defined helpers and Drawers,
asset/material management, and a unified logical-to-physical GPU resource layer. Stable work
can be specialized through JIT; command prerecording is an optional executor-local cache.

正在开发的、面向 Minecraft Java 版的 RenderGraph 驱动渲染工具链。目标架构支持动态帧计划、
用户自定义 helper/Drawer、资产与材质管理，以及统一的逻辑到物理 GPU 资源解析。
稳定部分可以通过 JIT 特化；命令预录属于具体执行器的可选局部缓存。

完整设计入口：[总体架构文档](vibe-docs/arch/README.md)。本次架构修订只更新文档，新模块尚未全部实现。
配套查看：[PlantUML 架构图集与编译说明](vibe-docs/arch/diagrams/README.md) · [16 张图的浏览器预览](vibe-docs/arch/diagrams/Review.html)。
落地实施：[详细工作计划与代码设计](vibe-docs/implementation-plan/README.md) · [阶段与任务依赖](vibe-docs/implementation-plan/Execution/WorkBreakdown.md)。计划按当前 Java 25 工程编写，包含文件、类型、字段、方法、生命周期、算法和验收；属于待实施设计。

---

## Status / 项目状态

**Early development.** The BECS writer/validator/materializer/recorder path is functional
and exercised end to end on a real GPU: compute and indirect dispatch, dynamic-rendering
graphics pipelines, BDA vertex pulling, a committed full-frame module, and compute-produced
non-indexed `DrawIndirect`. Java SE 25 also reaches Native through a real versioned FFM
module-validation boundary. A standalone visible-clear demo and a Native-owned swapchain
runtime are implemented. The Fabric mod now takes over Minecraft 26.2 presentation and
displays a fixed clear color; Windows visible acceptance is recorded in
[ADR-0006 D9.1](vibe-docs/adr/ADR-0006-NativeOwnedMinecraftPresentation.md).
Host-image presentation is specified and planned but not implemented in this checkout.

**早期开发阶段。** BECS 写侧/校验/材质化/录制链已可用，并已在真实 GPU 上端到端跑通：
计算与间接调度、动态渲染图形管线、BDA 顶点拉取、入库的完整整帧模块，以及 compute 产出
参数的非索引 `DrawIndirect`。Java SE 25 也已通过真实的 versioned FFM 模块校验边界进入
Native。独立清色窗口 Demo 与 Native-owned swapchain 运行时已经实现；Fabric mod 已能
接管 Minecraft 26.2 呈现并显示固定纯色，Windows 可见验收记录见上述 ADR。宿主图像呈现
已有规约与实施计划，当前检出版本尚未实现。

The RDG compiler/bytecode generator, visual editor, full Java-to-Native graph
materialization/execution, world-rendering replacement, and DX12/Metal backends remain
unimplemented. The new helper/Drawer protocol, asset/material system, persistent history
manager and unified GPUResourceManager are target designs, not implemented modules.
This is not yet a usable shader replacement mod.

RDG 编译器/字节码生成器、可视化编辑器、完整 Java→Native 图资源创建与执行、世界渲染
替换及 DX12/Metal 后端仍未实现。新 helper/Drawer 协议、资产/材质系统、持久 history 管理器与
统一 GPUResourceManager 仍是目标设计，目前还不能作为可用的光影替代 mod。

---

## What it is / 这是什么

Barri-Eww is infrastructure for shader/rendering mod developers, aiming at the
Iris/OptiFine ecological niche but replacing fixed hook points with a render graph, so
authors gain full control over the pipeline while keeping integration points for modern
techniques (DLSS, real-time ray tracing, neural rendering). It anchors to the newest
Minecraft Java line (26.2+, experimental Vulkan backend, Java SE 25) and deliberately
does not chase compatibility with older versions.

Barri-Eww 是给光影/渲染 mod 开发者使用的基础设施，对标 Iris/OptiFine 的生态位，但用
render graph 取代固定 hook 点，让作者获得完整的管线控制力，同时为现代技术（DLSS、
实时光追、神经渲染）保留接入点。项目锚定最新的 Minecraft Java 版本线（26.2+，实验性
Vulkan 后端，Java SE 25），并有意不追求对旧版本的兼容。

The scope covers the render graph, rendering assets and materials, persistent runtime resources,
a native execution backend, and Minecraft integration. It does not include a general game engine,
a replacement window system, or multi-GPU scheduling.

范围包括渲染图、渲染资产与材质、跨帧持久资源、原生执行后端，以及 Minecraft 接入。
不扩展为通用游戏引擎、替代窗口系统或多 GPU 调度器。

---

## Core design / 核心设计

**Dynamic frame planning.** A Pass combines logical resource access declarations with a
user-defined execution helper. `Prepare()` determines resource requirements and Drawer
configuration; the engine freezes access declarations, analyzes the graph, and resolves physical
resources. `BuildTasks()` then produces work for parallel command recording and ordered submission.

**动态帧计划。** Pass 的 `RenderingDescription` 并列保存逻辑资源读写声明与自定义执行 helper。
`Prepare()` 决定资源需求及 Drawer 配置；引擎冻结访问声明、分析图并解析物理资源后，
`BuildTasks()` 产生任务，由 Worker 并行录制并按依赖提交。冻结后的资源视图在本次执行中稳定。

**Unified resources.** Assets include Material, Texture, Shader and Mesh. Persistent resources
such as TAA history have their own logical lifetime. A shared GPUResourceManager realizes
logical resources as RHI images, buffers, ranges or composite material representations,
and retires old physical versions only when their CPU/GPU users have finished.

**统一资源。** Material、Texture、Shader、Mesh 属于资产；TAA history 等由持久资源管理器
维护跨帧语义。共用的 GPUResourceManager 将逻辑资源实现为 RHI image、buffer、区间或材质
组合表示，并在 CPU/GPU 使用结束后回收旧物理版本。

**Compilation and recording are separate.** Known layouts, symbols and stable work are
specialized early. Per-frame graph analysis, dynamic task generation and recording are allowed.
Drawers may cache compatible local command sequences; the graph does not require prerecording.

**编译与录制分离。** 已知布局、符号和稳定工作尽早特化；允许每帧图分析、任务生成与录制。
Drawer 可以缓存满足兼容条件的局部命令序列，RenderGraph 不要求整图预录。

**Command-stream IR (BECS).** The versioned flat byte stream remains a batched Java-to-Native
transport. Newly generated content must be validated and frozen before trusted consumption;
existing binary layouts and presentation Version 1 contracts are unchanged by this design update.

**BECS 命令流。** 版本化扁平字节流继续承担 Java→Native 批量运输。新生成内容须重新验证并冻结，
不能继承旧字节的校验资格。本轮设计修订不改变现有二进制布局与 presentation Version 1 契约。

See [ADR-0007](vibe-docs/adr/ADR-0007-DynamicFramePlanningAndUnifiedResources.md) and the
[detailed module designs](vibe-docs/arch/README.md) for responsibilities, lifecycle, synchronization,
cache invalidation, failure handling and implementation gaps.

各模块职责、生命周期、同步、缓存失效、失败处理和实现差距见上述 ADR 与详细设计。

---

## Architecture / 模块架构

The table below describes current module responsibilities; the full target decomposition is in
[ArchitectureOverview](vibe-docs/arch/ArchitectureOverview.md).

下表描述当前模块已有职责；新架构的完整目标分工见上述设计文档。

| Module / 模块 | Language / 语言 | Build / 构建 | Role / 职责 |
| --- | --- | --- | --- |
| `Native/` | C++23 | CMake 4.4 | Native rendering backend (Vulkan): validates and records command streams, executes frame pacing and submission. / 原生渲染后端（Vulkan）：校验并录制命令流，执行帧节拍与提交。 |
| `Core/` | Java SE 25 | Gradle | BECS writers, Panama/FFM bindings, and standalone demo; RDG compilation/code generation is planned. / BECS 写侧、Panama/FFM 绑定和独立 Demo；RDG 编译与代码生成待实现。 |
| `Mod/` | Java SE 25 | Gradle | Thin Fabric loader: Native library extraction, Vulkan capability negotiation, presentation takeover, and lifecycle integration. / 薄 Fabric 加载器：Native 库提取、Vulkan 能力协商、呈现接管与生命周期挂接。 |
| `Editor/` | TypeScript | npm + Electron | Visual render graph editor producing graph JSON (not implemented yet). / 可视化渲染图编辑器，产出图 JSON（尚未实现）。 |

Target per-frame flow (the new architecture is documented, not yet fully implemented)
/ 目标逐帧流程（新架构已文档化，尚未完整实现）:

```text
Graph definition + scene/assets/history
  -> Helper.Prepare: resource requirements and Drawer configuration
  -> Freeze declarations -> compile FramePlan
  -> GPUResourceManager: FrameResourceView and bindings
  -> Helper.BuildTasks -> Drawer -> RenderTask batches
  -> Worker recording / validated BECS batches -> Native RHI
  -> world command segments + GraphOutput contract -> presentation tail
  -> dependency-aware GPU submission / present -> completion -> retirement
```

FFM calls remain batched rather than per draw. Resource allocation, graph-plan caching,
command recording and optional local command caching have separate invalidation rules.
The fixed command matrix specified for presentation is a local strategy, not a world-graph
requirement. The current visible-clear implementation records its clear command each frame;
the host-image matrix and full dynamic graph submission are separate planned increments.

FFM 保持批量跨界，避免逐 draw 调用。资源分配、图计划缓存、命令录制和局部命令缓存
分别处理失效。presentation 设计中的固定命令矩阵是局部策略，不限制世界图。
当前可见清色实现仍逐帧录制 clear 命令；宿主图像矩阵和完整动态图提交属于独立的待实现增量。

---

## Current capabilities / 当前能力

Implemented and covered by tests / 已实现且有测试覆盖:

- BECS command-stream format: module container, per-lane streams, all current resource and
  template tables, dynamic-rendering graphics state, `Draw`, and single-draw
  `DrawIndirect`, with load-time validators/materializers/recorders and dual Java/C++
  writers/readers.
- Cross-language conformance: committed golden binaries asserted byte-exactly by both
  Java and C++, plus a real Java `MemorySegment` → Panama → Native module/lane validation
  boundary with stable checked-error translation.
- Native execution on a real GPU: buffer/image transfers, barriers, frame pacing, compute,
  GPU-generated indirect dispatch, ordinary graphics, BDA vertex pulling, committed
  full-frame-module execution, and compute-produced non-indexed indirect draw.
- Presentation: versioned FFM creation/begin/submit/destroy operations, Native-owned
  swapchain and synchronization, frame status/metrics, and a GLFW visible-clear demo.
- Minecraft integration: packaged Native library extraction, borrowed Vulkan bootstrap
  handles, feature negotiation, primed clear-color takeover, generation replacement,
  safe fallback, and single-attempt teardown.

已实现且有测试覆盖:

- BECS 命令流格式：模块容器、逐 lane 流、当前全部资源/模板表、动态渲染图形状态、`Draw`
  与单次 `DrawIndirect`；具备加载期校验/材质化/录制，以及 Java/C++ 双侧写读。
- 跨语言一致性：入库 golden 由 Java 与 C++ 逐字节共同断言；同一 Java-owned
  `MemorySegment` 还会经真实 Panama 调用进入 Native 模块/lane 校验边界，并稳定转译受检错误。
- 真实 GPU 原生执行：缓冲/图像传输、屏障、帧节拍、计算、GPU 生成的间接调度、普通图形、
  BDA 顶点拉取、完整整帧模块执行，以及 compute 产出参数的非索引间接绘制。
- 呈现：版本化 FFM 创建/开始帧/提交/销毁接口、Native-owned swapchain 与同步、帧状态与
  指标，以及 GLFW 可见清色 Demo。
- Minecraft 集成：内嵌 Native 库提取、借用 Vulkan 引导句柄、功能协商、首帧验证后的纯色
  接管、generation 换代、安全回退与仅尝试一次的销毁。

The planned presentation increment is [host-image presentation composition](docs/superpowers/specs/2026-08-02-host-image-presentation-composition-design.md),
with an [implementation plan](docs/superpowers/plans/2026-08-02-host-image-presentation-composition.md).
It keeps Minecraft world rendering intact and presents its complete main color target
through Native, with output matching the original presentation. GUI alpha investigation
and replacing the world with graph output are later, separate milestones.

呈现子系统已规划上述宿主图像合成增量：保留 Minecraft 世界渲染，由 Native 呈现完整主颜色目标，
要求画面与原版一致。GUI alpha 实测和使用图输出替换世界属于其后的独立里程碑。

The dynamic rendering architecture has its own staged
[migration and validation plan](vibe-docs/arch/MigrationAndValidation.md); the presentation
plan is not the complete implementation roadmap for assets, resources and task scheduling.

动态渲染架构另有上述分阶段迁移与验证计划；呈现增量计划不覆盖完整的资产、资源和任务系统。

---

## Building / 构建

Prerequisites / 前置条件:

- CMake 4.4, a C++23 compiler, and Vulkan headers/loader plus a usable driver for GPU tests.
- JDK 25 for `Core/` and `Mod/`; both include Gradle wrappers.
- Network access on the first build for Catch2, Gradle, Maven, and Minecraft dependencies.

- CMake 4.4、C++23 编译器、Vulkan 头文件与 loader；GPU 测试还需要可用驱动。
- JDK 25（用于 `Core/` 和 `Mod/`；两者均内置 Gradle wrapper）。
- 首次构建需要联网下载 Catch2、Gradle、Maven 和 Minecraft 依赖。

Run the following commands from the repository root. On Windows, use `gradlew.bat`
and the `.dll` Native library path instead of the POSIX commands below.

以下命令从仓库根目录执行。Windows 使用 `gradlew.bat`，并将 Native 库路径换成 `.dll`。

### Native and Core / Native 与 Core

```sh
cmake -S Native -B Native/build -DCMAKE_BUILD_TYPE=Debug
cmake --build Native/build --config Debug
ctest --test-dir Native/build -C Debug --output-on-failure
./Core/gradlew -p Core test assemble
```

`Core:test` excludes real Native integration tests. To run the FFM and presentation
binding suites against the exact library just built (Linux example):

`Core:test` 不包含真实 Native 集成测试。使用刚构建的库运行 FFM 与呈现绑定测试（Linux 示例）：

```sh
./Core/gradlew -p Core test nativeIntegrationTest demoTest \
  jacocoTestReport jacocoTestCoverageVerification \
  -PbarriewwNativeLibraryPath="$(pwd)/Native/build/ffm/libBarriEwwNativeFfm.so"
```

The Native shared library is under the chosen build directory's `ffm/` subdirectory:
`BarriEwwNativeFfm.dll` on Windows, `libBarriEwwNativeFfm.so` on Linux, and
`libBarriEwwNativeFfm.dylib` for local macOS builds. Native-only backend-neutral
tests can be built with `-DBARRIEWW_BACKEND_VULKAN=OFF`; that library has no presentation
symbols, so do not run `demoTest` against it.

Native 共享库输出至所选构建目录的 `ffm/`，平台文件名如上。
`-DBARRIEWW_BACKEND_VULKAN=OFF` 可构建不依赖 Vulkan 的 Native 测试，但生成的库不含呈现
符号，不能用于 `demoTest`。`-DTHREADED_RECORDING=ON/OFF` 控制录制构建变体。

### Visible demo and Minecraft / 可见 Demo 与 Minecraft

On a supported display/Vulkan environment, launch the standalone clear demo:

在具备显示窗口和 Vulkan 支持的环境中运行独立清色 Demo（Linux 示例）：

```sh
./Core/gradlew -p Core runVisibleDemo \
  -PbarriewwNativeLibraryPath="$(pwd)/Native/build/ffm/libBarriEwwNativeFfm.so"
```

Mod packaging currently accepts **Windows/Linux x86_64 only**. Build Native and the
Core jar first, then package or run the Minecraft 26.2 client:

Mod 打包目前仅接受 **Windows/Linux x86_64**。先构建 Native 和 Core jar，再打包或启动客户端：

```sh
./Mod/gradlew -p Mod check remapJar \
  -PbarriewwCoreLibraryPath="$(pwd)/Core/build/libs/BarriEwwCore-0.1.0.jar" \
  -PbarriewwNativeLibraryPath="$(pwd)/Native/build/ffm/libBarriEwwNativeFfm.so"
# Replace "check remapJar" with "runClient" to launch Minecraft with the Vulkan backend.
```

Successful takeover currently displays a fixed cyan clear color, not the game image.
This is the expected D9.1 milestone behavior.

接管成功后目前显示固定青色，而非游戏画面；这是 D9.1 阶段的预期行为。

### Root build scripts / 根构建脚本

`build.sh` / `build.bat` implement the [§3.5 CLI contract](vibe-docs/spec/BuildSystem.md).
Select modules explicitly while Editor is unimplemented:

`build.sh` / `build.bat` 已实现 §3.5 契约。Editor 尚未实现时，应显式选择模块：

```sh
./build.sh --module native --configuration debug --threaded-recording on
./build.sh --module core --configuration debug
./build.sh --module mod --configuration debug
```

`--module all` is the default and includes Editor, so it currently fails rather than
silently skipping that module. Mod requires the matching Native/Core artifacts to
exist already. On macOS, use the direct CMake/Gradle commands: the root script's
Native library path selection currently handles only Windows and Linux.

默认 `--module all` 包含 Editor，目前会明确失败而不会静默跳过。单独构建 Mod 前必须
已有匹配的 Native/Core 产物。macOS 请直接调用 CMake/Gradle：根脚本的 Native 库路径选择
目前仅处理 Windows 和 Linux。

### macOS development environment / macOS 开发环境

With Xcode command-line tools and Homebrew installed:

已安装 Xcode 命令行工具和 Homebrew 后：

```sh
brew install openjdk@25 cmake ninja vulkan-headers vulkan-loader vulkan-tools molten-vk shaderc
export JAVA_HOME="$(brew --prefix openjdk@25)/libexec/openjdk.jdk/Contents/Home"
export PATH="$JAVA_HOME/bin:$PATH"
java -version
vulkaninfo --summary
```

On Apple Silicon with macOS 26+, install the
[LunarG Vulkan SDK](https://vulkan.lunarg.com/doc/view/latest/mac/getting_started.html)
with KosmicKrisp for GPU execution with the current bootstrap. Unlike MoltenVK,
KosmicKrisp does not require portability enumeration. Select it explicitly (SDK
1.4.363.1 example, installed under the user directory):

Apple Silicon + macOS 26 及更新系统可安装带 KosmicKrisp 的 LunarG Vulkan SDK，供当前
引导代码执行 GPU 测试。KosmicKrisp 无需 MoltenVK 所需的 portability enumeration。
以用户目录中的 SDK 1.4.363.1 为例：

```sh
export VULKAN_SDK="$HOME/VulkanSDK/1.4.363.1/macOS"
export PATH="$VULKAN_SDK/bin:$PATH"
export DYLD_LIBRARY_PATH="$VULKAN_SDK/lib${DYLD_LIBRARY_PATH:+:$DYLD_LIBRARY_PATH}"
export VK_DRIVER_FILES="$VULKAN_SDK/share/vulkan/icd.d/libkosmickrisp_icd.json"
export VK_ADD_LAYER_PATH="$VULKAN_SDK/share/vulkan/explicit_layer.d"
vulkaninfo --summary
```

Use the direct Native/Core commands above; pass the absolute `.dylib` path for FFM
tests. MoltenVK and KosmicKrisp translate Vulkan to Metal; neither is this project's
planned Metal backend. With MoltenVK alone, the current GPU test bootstrap can skip
tests because it does not enable portability enumeration. A green summary with skips
does not prove GPU execution. macOS Mod packaging remains unsupported.

使用前述 Native/Core 直接构建命令，FFM 测试传入 `.dylib` 绝对路径。MoltenVK 与
KosmicKrisp 将 Vulkan 转译至 Metal，均非本项目计划中的 Metal 后端。仅用 MoltenVK 时，
当前测试引导因未启用 portability enumeration 而可能跳过 GPU 测试；包含跳过项的绿色
结果不能视为 GPU 执行通过。macOS Mod 打包仍未支持。

The standalone demo also needs ARM64 LWJGL natives and first-thread startup. Until
these are part of the project build, use a local Gradle init script with KosmicKrisp:

独立 Demo 还需要 ARM64 LWJGL 本地库与首线程启动。目前可通过本地 Gradle init 脚本
补充启动配置，配合 KosmicKrisp 运行：

```groovy
/** Save outside the repository as macos-demo.init.gradle. */
gradle.afterProject { project ->
    if (project.name == "BarriEwwCore") {
        project.dependencies.add("demoRuntimeOnly", "org.lwjgl:lwjgl:3.3.4:natives-macos-arm64")
        project.dependencies.add("demoRuntimeOnly", "org.lwjgl:lwjgl-glfw:3.3.4:natives-macos-arm64")
        project.tasks.named("runVisibleDemo", JavaExec) {
            jvmArgs("-XstartOnFirstThread")
            systemProperty("org.lwjgl.vulkan.libname",
                System.getenv("VULKAN_SDK") + "/lib/libvulkan.1.dylib")
        }
    }
}
```

```sh
./Core/gradlew -p Core -I /absolute/path/to/macos-demo.init.gradle runVisibleDemo \
  -PbarriewwNativeLibraryPath="$(pwd)/Native/build/ffm/libBarriEwwNativeFfm.dylib"
```

## Tests and project conventions / 测试与工程约定

- Catch2 for Native; JUnit 5 for Core/Mod; shared golden data in `TestData/`.
- CI tests Native with threaded recording ON/OFF: Linux uses Vulkan/lavapipe;
  Windows covers the backend-neutral build. Windows Vulkan and macOS are not CI gates.
- Native, Core, and Mod each require at least 90% line coverage under the configured gates.
- Read [CLAUDE.md](CLAUDE.md), [the engineering spec](vibe-docs/spec.md), and the relevant
  [ADRs](vibe-docs/adr/) and [architecture](vibe-docs/arch/README.md) before implementation. Development merges target `dev`; `master`
  receives `dev` through reviewed, passing CI changes.

Native 使用 Catch2，Core/Mod 使用 JUnit 5，共享 golden 位于 `TestData/`。CI 在 Linux
通过 lavapipe 验证 Vulkan，在 Windows 验证后端无关构建，均覆盖 threaded recording
ON/OFF；Windows Vulkan 与 macOS 不在当前 CI 门禁内。Native/Core/Mod 行覆盖率门槛均为
90%。开发前应阅读上述规约与 ADR，开发分支经 MR 和 CI 合入 `dev`，再由 `dev` 合入 `master`。

---

## Repository layout / 目录结构

```
Native/     C++ Vulkan backend            C++ Vulkan 后端
Core/       BECS writers + FFM + demo      BECS 写侧、FFM 与 Demo
Mod/        Fabric presentation takeover  Fabric 呈现接管
Editor/     Visual editor (planned)       可视化编辑器（计划中）
TestData/   Cross-language golden files   跨语言 golden 文件
vibe-docs/  Specs, architecture and ADRs   工程规约、详细架构与决策
  arch/     Detailed module designs       新总体架构及模块职责
docs/       Designs and execution plans   设计与实施计划
```

---

## License / 许可证

Released under the MIT License. See [LICENSE](LICENSE).

以 MIT 许可证发布。见 [LICENSE](LICENSE)。
