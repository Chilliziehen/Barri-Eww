# 动态渲染架构工作计划（工作规范 · 阶段门禁 · 循环执行协议）

> 状态：2026-11-15 制定，未开始任何代码实施。
> 路径说明：需求中的 `docs/Implementation` 在本仓库对应 **`vibe-docs/implementation-plan/`**；
> `arch` 目录对应 **`vibe-docs/arch/`**。本文件只做组织与门禁，不定义任何字段、签名、协议或算法。
>
> 权威链（冲突时自上而下裁决）：
> 1. `vibe-docs/spec.md`（T0）与 `vibe-docs/spec/*.md`（§1–§9、§1T）
> 2. `vibe-docs/adr/ADR-0007-DynamicFramePlanningAndUnifiedResources.md`
> 3. `vibe-docs/arch/`（16 篇架构契约 + 16 张图）
> 4. `vibe-docs/implementation-plan/`（`SharedContracts.md` 为跨模块唯一命名与交接约定；`CodeDesign/` 为代码设计；`DesignRationale/` 为取舍；`Execution/` 为任务卡/规程/验证矩阵；`Inventory/` 为现状）
> 5. 本文件

---

## 0. 如何使用本文件

| 场景 | 必读 |
| --- | --- |
| 每轮循环开工 | §2 工作规范、§4 循环执行协议、状态看板 |
| 接一张卡 | 目标卡 → 对应 `CodeDesign` 章节 → `DesignRationale` → `SharedContracts` → 相关 `arch/` 篇 → 适用 spec 节 |
| 阶段验收 | §3 该阶段全部门禁、§5 验证命令、ValidationPlan 对应 V 编号 |
| 换机器/换平台 | §6 端口性验收清单 |
| 发现设计与实现不一致 | §7 决策待办 + WorkBreakdown §6 联动更新路径（禁止在代码旁私设解释） |

---

## 1. 目标与总原则

**交付目标：** 在保留全部既有 Version 1 ABI、命令流编码与 7 份 `.becs` golden 的前提下，把仓库从当前的“命名未迁移 + 仅 Version 1 clear presentation”推进到 ADR-0007 批准的目标架构：Core 每帧 Prepare/冻结/图编译/物理解析/任务生成，Native 拥有设备对象与实际提交权威，Mod 在宿主安全窗口接管呈现与世界输出，Editor 编辑图文档，优化项各自独立开关。

| 原则 | 含义 | 违反示例（禁止） |
| --- | --- | --- |
| **P-A 文档忠诚** | 类型名、字段、方法签名、算法步骤、生命周期、失败路径一律取自 `implementation-plan`；不新造近义类型 | 凭“名字差不多”自建 `ResourceManager`；把伪代码里的便利函数当成已有 API 直接调用 |
| **P-B 架构忠诚** | 模块边界、所有权、提交权威、同步模型按 `arch/` 与 ADR-0007 | Core 自称某次 GPU 提交成功；两套 queue 锁分别提交同一队列；Worker 回调 Java |
| **P-C 阶段化 + 测试门** | 阶段内每卡先单元测试，阶段末全量回归 + 该阶段 V 编号通过后才进入下一阶段 | 用下一阶段的测试给本阶段“兜底”；GPU 用例 SKIP 记作通过 |
| **P-D 循环推进** | 按 §4 协议连续取卡，直到所有卡 `VERIFIED`；只在真实阻塞时停下并按 §4 报告 | 完成一卡就停等指令；把整项目停在“等确认” |
| **P-E 质量与端口性** | 满足 §2 全部规范，任一机器/任一 OS/任一路径含空格都能构建与测试 | 写死 `/Users/...`；只支持当前 macOS；依赖本机残留缓存 |
| **P-F 证据诚实** | 未执行就是未执行，明确列出 profile 与原因 | 把 CI 绿灯当作 GPU 验收；把 mock 结果写成真实 FFM/GPU 证据 |

**计划缺口的处理方式：** 发现文档缺口（例如 §7 的 Foundation 卡缺失）时，不走“先写代码再说”，而是按 `WorkBreakdown` §6 的联动更新路径补齐权威文档（必要时经 `vibe-docs/spec/ProposedExtensions.md` 的提案→批准→台账流程），再进入实施。

---

## 2. 工作规范（强制，逐条可检查）

### 2.1 每个代码文件的通用要求

1. **命名**（spec §1.1、P31）：类型/文件/包/命名空间 PascalCase 且用完整词；成员（含 `static final`）`m_small_snake`；方法/形参完整 camelCase，声明与实现参数名一致；全局 `g_small_snake`；枚举项 `UPPER_SNAKE_CASE` 且 wire 值显式编码，不用 ordinal；一个顶层类型一个同名文件；**不新增 `record`**。
2. **注释**（spec §2）：仅 `/** */`，英文；跨语言边界必须有 `@note ThreadSafety`（首行）与 `@warning MemoryOwnership`；`@param` 带类型；注释解释“为什么/所有权/生命周期”，不复述代码；不通过注释与用户对话。
3. **错误与日志**（spec §7）：Java 控制层抛 `RenderingOperationException`；Native 用 `std::expected`/结构化 status；跨 `extern "C"` 捕获一切异常并归一；慢路径构造详细诊断，热路径不分配、不做日志 I/O（受 `BARRIEWW_CRITICAL_HOTPATH_LOG` 约束）。
4. **FFM**（spec §6、09）：符号在绑定创建期解析校验；New Java 侧只用正式 API（Java 25 的 `Arena`/`MemorySegment`/`Linker`），不用预览特性；异步工作只引用 Native 自有副本，不持有 Java `MemorySegment`。
5. **生成产物**（spec §8）：图 JSON、shader manifest、golden 等可重建且字节确定；测试不静默覆写 committed fixture；生成器/解码器/校验器/测试同步修改。
6. **开关**（spec §3.2/§3.3）：任何编译期开关先在注册表登记；不新增未登记宏；不用运行时 flag 代替编译期裁剪。

### 2.2 所有权与生命周期必须先写清楚

接卡后、写代码前，为每个新类型/字段回答六问并落在设计引用：**谁拥有、初值、谁写、谁读、是否跨线程、何时失效、最后谁释放**。答不上来就回到 `CodeDesign` 对应章节，禁止用 `static` 缓存或 `ConcurrentHashMap` 掩盖。

### 2.3 明确禁止

- 让中间状态编译的占位：`UnsupportedOperationException` 生产分支、永远 `true/null/0` 的默认实现、空 `catch`、只创建类不接线的“完成”。
- 将阶段检查点当成阶段完成（G04/G05 不得为独立编译而降低 G06 正确性）。
- 整仓字符串替换 `barrieww`（会破坏 mod id、系统属性、库名、打包路径）。
- 任何绝对路径、`file://`、`~/`、盘符路径写入仓库文件或脚本（唯一例外见 §2.4 R1）。
- 未登记的新 opcode / 资源格式 / descriptor kind / CMake option。
- 以 SKIP、mock 或“画面大致正常”代替真实边界验收。
- 未授权推送、发布或对外发文（本计划仅授权本地实现与测试）。

### 2.4 可移植性与可复现性规范（P-E 的具体化）

目标：**换一台机器、换一个 OS、路径含空格、全新克隆，都能从零构建并通过同一套测试。**

| 编号 | 规则 | 检查方式 |
| --- | --- | --- |
| R1 路径锚定 | 脚本与构建配置一律以**自身所在目录**为锚解析路径；仓库文件内不出现绝对路径。唯一例外：spec §3.6 固定的 `barriewwNativeLibraryPath` 必须为绝对文件路径（这是“精确产物交接”契约，不得扩散到其他 property） | `rg -n "/Users/\|/home/\|[A-Za-z]:\\\\"`；脚本从任意 working directory 调用 |
| R2 不引用本地文件 | 不假设开发者 home 下的 SDK/缓存/工具；不引用本机素材、截图、反编译输出作为构建输入；测试数据经构建系统推导（沿用现有 `BARRIEWW_TEST_DATA_DIRECTORY` 与 Gradle `projectDirectory` 模式） | 全新克隆 + 空缓存下构建 |
| R3 依赖用成熟库 | 路径/JSON/压缩/图像/SPIR-V 反射/哈希等一律用成熟库（`std::filesystem`、`java.nio.file`、`nlohmann/json` 或既定 JSON 库、SPIRV-Reflect 等），不手写解析器；库经 **pin commit + 校验和** 引入；thirdparty 只放在**模块目录内**（`Native/thirdparty/` 或 FetchContent 到构建目录），根目录不得新增构建系统（spec §3.1） | 依赖清单与 license 记录；`URL_HASH`；Gradle 依赖锁 |
| R4 跨 OS 构建 | `build.sh`/`build.bat` 同构 CLI（spec §3.5）；Darwin 用 `.dylib` 并区分 arm64/x86_64；Windows/Linux 同理不把 arm64 当 x64；路径含空格、大小写敏感文件系统、CRLF/LF、UTF-8、locale/时区无关 | 三平台脚本分支测试；含空格路径跑一遍 |
| R5 工具链可复现 | Java 25、Gradle 9.6.1（wrapper + distribution 校验）、CMake 4.4、C++23、Catch2 3.5.4、JUnit 5.11.4、Mockito 5.18.0、Node 26.13.0/npm 11.20.0（E01 落地时）；shader 编译器 manifest 记录版本/参数/include 摘要（spec §8、15§3） | 版本清单与 manifest 比对 |
| R6 能力诚实 | 能力判定以**实际 enabled capability** 为准，不按机器型号/OS 猜；不支持时明确拒绝并保留 CPU/mock 与独立 demo 路径；不创建第二设备绕过宿主借用边界 | capability probe 报告；拒绝路径测试 |
| R7 不依赖本机时序 | 并发测试用 latch/受控 scheduler，不用 `sleep` 猜时序；随机测试固定 seed；文件枚举与依赖输出稳定排序；除 wire/readback 明确规定的位级断言外不做跨平台浮点位级比较 | 测试代码审查 + 重复运行 |
| R8 构建目录可抛弃 | 任意 build 目录可删除重建；`git clean -xdf` 后一键构建通过；不依赖残留 CMakeCache/Gradle 缓存 | 清理后全套构建 |
| R9 离线可重放 | 依赖获取支持“已锁定存档 + 校验和”的离线路径（开发机预取 cache），不能只在有网时可用 | 断网/离线 cache 构建 |
| R10 只读源码目录 | 构建不向源码树写产物（生成物入 build 目录）；committed fixture 只由独立更新命令产生 | 只读挂载/权限测试 |

**当前已核实的端口性缺陷（纳入 P0/B03 修复，不是假设）：**

| 缺陷 | 证据 |
| --- | --- |
| 根 `build.sh` 只区分 `.so` 与 `.dll`，无 Darwin `.dylib` 分支 | `build.sh:133`、`build.sh:135` |
| Core demo 的 LWJGL native classifier 只按 OS 选 `natives-macos`，不区分 arm64 | `Core/build.gradle.kts:117` |
| Mod 打包资源路径只登记 `windows-x86_64` 与 `linux-x86_64` | `Mod/build.gradle.kts:21`、`:23` |
| CI 无 macOS GPU、Windows 无 Vulkan 执行；GPU 用例缺 driver 时无条件 SKIP | `CurrentCode.md` §5.3 |
| Editor 无 `package.json`，CI job 永久跳过（绿灯不代表验证） | `CurrentCode.md` §1、§5.3 |

### 2.5 第三方依赖引入流程

1. 先确认标准库/既有依赖能满足，避免新增。
2. 在模块内以 pin commit + `URL_HASH`（CMake FetchContent）或 Gradle 版本锁定引入；记录 license 与用途。
3. 只链接实际需要的 target；不把测试框架带入正式产物。
4. 需要 patch 时保留 patch 文件与说明，不直接改 vendor 代码。
5. 更新依赖清单/锁文件与对应文档（`15BuildMigrationAndTests.md` §2–§3），同一提交内完成。

### 2.6 测试规范（spec §4 + ValidationPlan）

- 顺序：**纯状态/值测试 → 负例与故障注入 → 该卡真实边界（FFM/GPU/宿主）**。
- 期望值必须来自独立 oracle（小规模逐元素枚举、独立引用/完成模型、手算 shader 场景、固定 wire 字节），**不得复制生产算法当期望**。
- 每张卡的测试要能定位失败路径（构造失败、取消、部分提交、设备丢失、重复 close、宿主失效）。
- 覆盖率门 ≥90%（Java/C++）、≥70%（TS）；不为达标写无意义 getter 测试。
- 变体矩阵：Native `BARRIEWW_BACKEND_VULKAN` ON/OFF × `THREADED_RECORDING` ON/OFF；Java 测试与 `nativeIntegrationTest`/`demoTest`/`renderingIntegrationTest` 分离。
- 硬件不可用：CI required profile 缺失必须失败；本地 optional 才允许 skip，并在证据里写未验收项。

### 2.7 Git 与交付证据

- 分支前缀 `feature|fix|hotfix|chore|docs|test|refactor/<work>`；功能只合入 `dev`；`master` 只从 `dev` 来（spec §5）。
- 提交正文六字段：`改动点 / 影响范围 / 相关文件 / 改动思路 / 功能性变化 / 非功能性变化`。
- 每卡交付四项事实：改动文件与职责、关键实现与生命周期、验证命令与真实 profile（含 skip 数）、尚未完成项。
- 每卡完成后同批更新 `Inventory/CurrentCode.md` 与 `Inventory/FileIndex.md` 的实现状态。

### 2.8 Minecraft 源码反编译（允许，但有边界）

- **允许**：为确认本地目标版本（26.2）的类/方法 descriptor、字段名、Mixin 注入点、渲染类型支持面，可获取并反编译目标 jar。
- **工具与版本固定**：Vineflower 或 Fabric Loom `genSources` 的精确版本写入 `Mod/tools/` 脚本与文档；记录目标 jar 的 SHA-256 与映射表版本。
- **产物不入库**：反编译输出只落在被 gitignore 的 `build/`/临时目录，不提交、不作为编译输入、不打包进 jar。
- **只提交结论**：把命中的类名、方法签名、行号范围、注入点证据写进 `CodeDesign/16MinecraftSceneExtraction.md` 与对应测试断言；不复制第三方源码片段进仓库。
- **验收要求**：X10/X11/X12 的 hook 必须由“目标 jar 精确 descriptor + Mixin 命中测试”证明，不按旧版本印象或社区记忆编写。

---

## 3. 阶段计划（P0–P12）

阶段编号对应 `WorkBreakdown` 的 M0–M10；每阶段列出卡片、产物、**单元测试门（阶段内）**、**故障注入门**、**集成门**、**变体门**、**端口性门**、**退出口**。任一门未过，阶段保持 `IN_PROGRESS`，不得进入下一阶段。

### P0 — 基线冻结与命名/端口性迁移（M0）

- **卡片**：B01、B03
- **步骤**：
  1. 保存现状证据：Native（Vulkan ON/OFF × THREADED_RECORDING ON/OFF）构建 + `ctest`；`./Core/gradlew -p Core test`、`nativeIntegrationTest`、`demoTest`；`./Mod/gradlew -p Mod check`。记录执行数、跳过数、失败项与机器 profile。
  2. Java：`barrieww.core.commandstream` → `BarriEww.Core.CommandStream`；`interoperability` → `BarriEww.Core.Interoperability`；demo/demoTest、Mod 同理。仅大小写变化用“原路径→临时名→目标名”两步 rename。
  3. Core 17 / Mod 3 个 `record` 转显式 `final` 类：保留构造顺序、具名访问器、`equals/hashCode/toString` 语义，数组与集合防御复制。
  4. 同批更新 `runVisibleDemo.mainClass`、`fabric.mod.json`、`barrieww.mixins.json`、反射字符串、Mixin 自有 `barrieww$*` 标识；`@Shadow` alias、`@Accessor("backend")`、Mojang descriptor、mod id、Gradle property、库名、打包路径不改。
  5. Native：`namespace barrieww` → `BarriEww`，成员 `m_small_snake`；7 个 `extern "C"` symbol 与 `.becs` 字节不动；`CMakeLists.txt` 显式源文件列表同步。
  6. 新增 `Core/scripts/VerifyNaming.py`、`Native/scripts/VerifyNaming.py`、`Core/src/namingCheck/java/BarriEww/Core/Tools/NamingConventionVerifier.java`（Tree API / Clang AST，不用正则判定声明）。
  7. B03：修 `build.sh` Darwin `.dylib` 与架构识别、Core LWJGL arm64 classifier、Mod `macos/aarch64` 与 `macos/x86_64` 资源映射与原子解包、`Core/scripts/VerifyRenderingEnvironment.py`。
- **单元测试门**：全部既有 JUnit/Catch2 用例在迁移后通过；命名检查 0 违规。
- **故障注入门**：大小写迁移在大小写不敏感文件系统上仍产生正确 git 记录；未知架构明确失败（不落到 x64）。
- **集成门**：7 个 C symbol 真实 lookup；7 份 golden byte-exact；Fabric/Mixin 类名可加载。
- **变体/端口性门**：Native 四变体；Linux/Windows/macOS 至少各完成一次构建（macOS 另验证 arm64 库加载）。
- **退出口**：变化只有命名与等价显式类，无任何动态图功能改动。

### P1 — Foundation 值类型（M1 入口；F01，已批准）

- **卡片**：**F01**（已批准；范围：`00Foundation` §2–§13 的 Java 类型与 Native 镜像）
- **实现顺序**：`ResourceKind`/`ResourceHandle` → `ExecutionIdentity` → `CompletionToken` → `RenderingErrorCode`/`RenderingFailure`/`RenderingOperationException` → `CheckedArithmetic` → `RenderingLimits`/`FormatCapabilities`/`DeviceCapabilities` → `CancellationToken`/`CloseableLease`/`AccessMode` 与 Native `*Hash` 镜像。
- **单元测试门**：非法构造、溢出、无回绕 identity、跨语言数值上限一致；不依赖 driver。
- **退出口**：无占位方法；后续模块可直接引用且不自造第二套。

### P2 — 纯逻辑资源与图值模型（M1）

- **卡片**：R01、R02（CPU 部分）、G01、G02、G03、G09
- **退出口**：G01/G02/G03/G09、R01/R02 全测试通过（含独立 oracle）；V001–V005、V014、V015、V020 纯状态部分通过；无 driver 依赖。
- **并行**：G02 与 R01 可并行；`Foundation.ResourceRange` 只归 G01；`SharedContracts` 单集成人。

### P3 — 图编译与帧协调（M2）

- **卡片**：G04→G05→G06（同一 agent 连续）、G07、G08
- **退出口**：G04–G06 测试联跑 + ≥90% 覆盖；G07/G08 fake gateway 状态机完备；V006–V013、V016–V019 通过。
- **禁止**：为单卡独立编译加 stub。

### P4 — 物理资源、跨语言协议与任务模型（M3 前半）

- **卡片**：R07、R08、R09、X01、X02、X03、B02
- **退出口**：X01 每 operation golden + 最短截断/溢出/版本拒绝；X02 “返回后立即关闭 Arena”用例；X03 未声明资源/预算失败；旧 7 symbol 与旧 BEC 字节不变；V028–V031、V053–V055、V064 通过。

### P5 — 录制、提交与执行闭环（M3 后半）

- **卡片**：X04、X05、X06、X07
- **退出口**：录制不 submit、submit 成功先记账、部分提交只推进已接受批次、device lost 隔离；V032–V035、V056–V063 通过。

### P6 — 第一条真实动态图（M4 里程碑）

- **卡片**：R06、G10、G12、X08、S03（最小值）
- **退出口**：连续两次动态执行确定像素 readback；resize 旧 backing 延后退休；取消/空场景 clear/member 1→3→2 通过；V017、V041–V043、V063 通过；失败不得悄悄回退 V1 清屏。

### P7 — 资产、材质与完整画面（M5）

- **卡片**：R03–R06、R10、R11、S01、S02、S04–S10
- **退出口**：V021–V027、V036–V040、V044–V052、V065–V070 通过；shader 反射与参数 byte-exact；TAA 成组发布。

### P8 — 呈现与 Minecraft 宿主（M6）

- **卡片**：X09–X13
- **退出口**：V071–V077 通过；26.2 精确 descriptor 与 Mixin 命中证据（按 §2.8）；无安全窗口证明则 feature 关闭。

### P9 — 工具、文档与证据（M7，可与 P2 起并行）

- **卡片**：G11、X14、R12、B04、E01–E05
- **退出口**：图文档往返（>2^53 标识、未知 schema 拒绝）；有界 dump/replay/metrics；Editor 全流程 + 打包启动；CI required profile 缺失即红。

### P10 — 独立优化（M8）

- **卡片**：O01–O07（逐项开关 + 开/关等价 + 预算/退休完整）

### P11 — 光追（M9）

- **卡片**：O08、O09（硬件不支持则保持 disabled 并留未验收项）

### P12 — 联合交付（M10）

- **卡片**：O10 + 所有已启用能力；长时动态压力、可复现构建、文档状态一致性审计。

---

## 4. 循环执行协议（agent 必须连续工作直到全部完成）

### 4.1 角色

| 角色 | 职责 |
| --- | --- |
| Coordinator（主 agent） | 维护状态看板与依赖图、派卡、验收、处理阻塞、维护 `SharedContracts` |
| Worker（每卡一名） | 按 §2 实现并自证；共享文件只有一个 owner |
| Integrator | 合并同文件多卡改动后重跑跨边界合同测试 |

### 4.2 单轮算法（每轮必须完整走完，不得跳步）

```text
LOOP
  1. 读取状态看板与 WorkBreakdown 依赖，选编号最小的可执行卡（blockedBy 为空且前置 VERIFIED）
  2. 若不存在可执行卡：
       若存在 NOT_STARTED/BLOCKED → 输出阻塞清单（卡号、缺什么、谁能解除），继续尝试解除（补环境/补文档）；
       若全部 VERIFIED → 跳到 4.4 最终审计
  3. 认领（状态 IN_PROGRESS，记负责人/分支），读 §0 规定的全部文档
  4. 写出文件清单 + 将调用的确切 public 签名 + owner/线程/失效/释放（写前检查，缺接口回 §7 修订）
  5. 实现次序：值类型与校验 → 候选状态 → 核心算法 → 失败回滚 → 发布/释放 → 调用方接线
  6. 测试：纯状态 → 负例/故障注入 → 真实边界（按卡要求 FFM/GPU/宿主）
  7. 质量门：§2.1–§2.4 自查 + 阶段对应门禁命令；变体矩阵按需
  8. 更新看板与 Inventory 状态，写四项交付事实；提交（§2.7 六字段）
  9. 状态置 VERIFIED；回到 1
```

### 4.3 状态机与阻塞规则

- `NOT_STARTED → IN_PROGRESS → IMPLEMENTED_UNVERIFIED → VERIFIED`；失败回 `IN_PROGRESS`；确缺输入/环境用 `BLOCKED` 并写解除条件与负责人。
- `BLOCKED` **不得**让整个项目停下：继续执行所有不受该阻塞影响的卡；同一阻塞连续三轮无进展才升级给所有者。
- 禁止把卡拆成“先建类，后接线”的两张卡来提前标完成；禁止用 TODO 列表代替未完成路径。
- 同一文件的并行修改必须先指定 Integrator；合并后必须重跑跨边界合同测试，不能只解文本冲突。

### 4.4 终止条件与最终审计

只有在**全部卡 VERIFIED** 时才终止循环，并执行最终审计：

1. 全量回归：Native 四变体 `ctest`、Core `test`/`nativeIntegrationTest`/`demoTest`/`renderingIntegrationTest`、Mod `check`/`remapJar`、Editor `typecheck`/`test`/`build`/`package`。
2. 契约审计：旧 7 symbol、旧 `.becs` 字节、既有 presentation ABI 未变；新增协议已登记。
3. 清理审计：CPU 线程/租约/backing 归零；无永久增长。
4. 端口性审计：§6 清单全过（含换机/换 OS/路径含空格/离线）。
5. 文档一致性：`README`、`arch/` 实现状态、`Inventory` 与真实代码一致；未验收能力明确列出，不删行。
6. 输出仍未完成项清单（若存在）并说明原因——**不得**为了“全部完成”而删除验收项。

---

## 5. 验证命令与证据矩阵

| 层 | 命令 | 断言 | 证据 |
| --- | --- | --- | --- |
| Native 纯状态 | `cmake -S Native -B build/<variant> && cmake --build build/<variant> && ctest --test-dir build/<variant> --output-on-failure` | 变体目录各自独立；0 意外 skip | ctest 摘要 + 变体名 |
| Core 单元 | `./Core/gradlew -p Core test` | 排除 integration tag | 测试数与失败项 |
| Core 旧 FFM | `./Core/gradlew -p Core nativeIntegrationTest -PbarriewwNativeLibraryPath=<绝对库路径>` | 缺库/缺 symbol 必须失败 | 调用与异常上下文 |
| Core 呈现 | `./Core/gradlew -p Core demoTest -P...` | 需 Vulkan-enabled 库 | 帧指标 |
| 覆盖率 | `./Core/gradlew -p Core jacocoTestReport jacocoTestCoverageVerification` | ≥90%，不排除 Rendering 包 | 报告路径 |
| Mod | `./Mod/gradlew -p Mod check`、`remapJar -P...` | hook 与打包 property 校验 | jar manifest |
| 动态闭环 | 新 `renderingIntegrationTest`（P4 建立） | Java→Native→GPU→readback | readback 像素/ledger |
| 命名/端口性 | `python Core/scripts/VerifyNaming.py`、`python Native/scripts/VerifyNaming.py`、`python Core/scripts/VerifyRenderingEnvironment.py` | 0 违规；环境报告含未运行项 | 结构化 JSON |
| 换机验收 | §6 清单 | 见清单 | 构建日志 |

V 编号分配：P0 无；P2 V001–V005、V014、V015、V020；P3 V006–V013、V016–V019；P4 V028–V031、V053–V055、V064；P5 V032–V035、V056–V063；P6 V017、V041–V043、V063；P7 V021–V027、V036–V040、V044–V052、V065–V070；P8 V071–V077；P9/P10 见 ValidationPlan §7。

---

## 6. 换机与端口性验收清单（每个阶段末与最终交付各跑一次）

- [ ] 全新克隆（无残留 `build/`、无 Gradle/CMake 缓存）：`./build.sh --module all --tests on` 成功。
- [ ] 另一 OS（至少两个：Linux + Windows；macOS 覆盖 arm64 与 x86_64 分类器）。
- [ ] 仓库路径含空格：构建、测试、脚本调用全部成功。
- [ ] 从非仓库工作目录调用 `build.sh`/`build.bat`：行为一致（spec §3.5-6）。
- [ ] 大小写敏感文件系统：Java 包迁移记录正确、无重复大小写包。
- [ ] 离线模式：使用锁定依赖的本地 cache 完成构建。
- [ ] 源码树只读：构建不写源码目录；生成物只在 build 目录。
- [ ] `rg` 扫描仓库无绝对路径、无 `file://`、无 `~/`（§2.4 R1/R2）。
- [ ] 三平台 native 库命名（`.dll`/`.so`/`.dylib`）与 Mod 打包资源条目一致。
- [ ] 环境报告（`VerifyRenderingEnvironment.py`）明确区分“文件存在”“symbol 可解析”“设备能力可用”。

---

## 7. 决策待办（执行前必须结清）

| 编号 | 事项 | 证据 | 处置 |
| --- | --- | --- | --- |
| P-1 | **Foundation 值类型无任务卡**：G01/R01 都写“已由基础任务交付”，原 67 张卡中无此卡 | `GraphTaskCards.md` G01 前置、`ResourceTaskCards.md` R01 前置 | **已批准并落地（2026-11-15）**：新增 F01 卡（范围见 P1），`WorkBreakdown` §1/§2/§3 与 G01、R01 前置行同步更新，功能卡总数 68 |
| P-2 | **M0 顺序需改写**：G01 原列入 M0 却依赖 B01 与 Foundation | 同上 | **已批准并落地（2026-11-15）**：M0 = B01、B03；M1 入场为 F01、G01、R01/R02、G02/G03/G09 |
| P-3 | 硬件/宿主证据缺口：Windows Vulkan、macOS GPU、真实 MC 世界图无 CI；GPU 用例缺 driver 无条件 SKIP | `CurrentCode.md` §5.3 | 每阶段证据显式记录未执行 profile；B04 后才把 required profile 变红/绿门禁 |
| P-4 | Editor 无 `package.json`，CI job 永久跳过 | `CurrentCode.md` §1、§5.3 | E01 前实测并锁定 npm 版本；未生成 lockfile 前不改 required |
| P-5 | 端口性要求与 spec §3.6 的张力：`barriewwNativeLibraryPath` 按契约必须是绝对路径 | spec §3.6、`Mod/build.gradle.kts:117` | 保留该唯一例外并在文档写明理由；其他一律相对锚定。若要改变契约须走 `ProposedExtensions.md` |
| P-6 | 反编译产物的仓库边界 | §2.8 | 只提交 descriptor 结论与工具 pin；输出目录 gitignore |

---

## 8. 状态看板（每轮更新）

| 阶段 | 卡片 | 状态 | 分支/提交 | 证据 | 阻塞 |
| --- | --- | --- | --- | --- | --- |
| P0 | B01, B03 | VERIFIED | `feature/rendering-naming-baseline`（8a2f296、73735c6、5c5f780、3111a26、d6bac0f、ce56804、393a3eb、0729975、c11196a） | Core 56、Mod 86、nativeIntegrationTest 6、demoTest 4；Native 四变体 100/100 与 44/44；两侧命名检查 0 违规；7 C符号与7 golden 未变 | — |
| P1 | F01 | VERIFIED | `feature/rendering-naming-baseline`（ceeea98 Java侧、0d02303 Native镜像） | Java 14类型+59测试；Native 13头文件+12 Catch2用例；两语侧命名0违规；Native 112项、Core 118项全通过 | — |
| P2 | R01, R02, G01, G02, G03, G09 | IN_PROGRESS（软件侧收尾 + 真机通路） | `feature/rendering-naming-baseline`（…、1375638 绑定器、ce0c3ff FFM 绑定） | 软件收尾完成：Core test/verifyNaming/nativeIntegrationTest/jacoco（≥90%）全绿，Native 210 用例 6966 断言 + shutdown 11 断言；0.2 边界十个符号已导出并有 Java FFM 绑定，真实 FFM create/destroy 已测；清单见 [2026-11-24-software-wrap-up](2026-11-24-software-wrap-up.md)。2026-11-24 真机进展（Apple M5 Max / MoltenVK 1.4.363）：探测程序去掉未声明的 `VK_KHR_portability_subset` 后 `vkCreateDevice` 成功；新增 `RenderingRuntime::installBackendAttachment` 钩子与 `VulkanDeviceRuntimeBinding`（真实句柄组合），boundary create → realize（真实分配 2 backing + 真实上传）→ release → drain → destroy 全通；`RenderingCommandDispatcher` 的 ClearDepthStencilImage 经 `VkDeviceCommandSink` 在真实 D32 图像执行，读回 4096/4096 texel = 1.0；`cmdCopyBufferToImage` 的 `bufferRowLength` 改为按 texel 换算，非 texel 整数倍的行距由 `buildUploadPlan` 明确拒绝 | 剩余（硬件/接线）：G10/G12 动态图（clear→copy→readback 的协议面与 Java 图接线）
| P3 | G04–G08 | NOT_STARTED | | | |
| P4 | R07–R09, X01–X03, B02 | NOT_STARTED | | | |
| P5 | X04–X07 | NOT_STARTED | | | |
| P6 | R06, G10, G12, X08, S03 | IN_PROGRESS（G10/G12 部分交付） | `feature/rendering-naming-baseline` | 2026-11-24：G10 落地 `ResourceRequestBuilder.getUploadsForPass/isUploadPassSealed`（seal 后 addUpload 已拒绝）、`Scene/UploadPassHelper`（候选收集/冲突拒绝/相同重复去重/全定义写/seal）、`UploadDrawerConfiguration`、`UploadDrawer`（按块 appendUploadTask，use 按 handle+range 精确匹配）；测试 `Scene/UploadPassTests` 4 用例、`Scene/UploadTaskIntegrationTests` 2 用例。G12 落地设计文档 11 §7.1 类型契约、`Scene/ClearGraphConfiguration`、`ClearPassHelper`、`ClearDrawerConfiguration`、`RenderingGraphFactory.createClearGraph`（clear producer + readback TRANSFER pass + PRESENTATION/READBACK 输出）；测试 `Scene/ClearGraphIntegrationTests` 4 用例（空场景仍 clear、计划不裁剪、两次 extent/clear 各自成计划）。另已交付 Java→Native 请求编码器 `RenderingFrameRequestEncoder` + `ReadbackDeclaration`（commit 928eb5a）：realize 段已被真实 Native 解码器与计划一致性校验接受（`ClearGraphRequestEncodingTests` nativeIntegration 返回预期的 “no resource driver is attached”，非解码失败），enqueue 段有 envelope/窗口/DATA_BYTES 断言。门禁：Core test 全绿、verifyNaming 0、jacoco 行覆盖 0.9002 另已交付 Native readback 接线（commit 39e01c5）：帧表保留命名输出并可 `findOutput`，新增 `FrameOutputReader`/`VulkanFrameOutputReader`（映射 host-visible 缓冲返回自有字节），boundary enqueue 校验 readback 段（帧表存在/名字已声明/种类 READBACK），poll 在 COMPLETED 后取一次并写入响应 DATA_BYTES；`FrameReadbackTests` 3 用例。另已交付读取时拷贝（commit 182dfad，经所有者批准偏离 §14 的 BECS 机制）：READBACK 输出直接声明在被清除的颜色图上，`VulkanFrameOutputReader` 在读取时做 image→staging（屏障/`vkCmdCopyImageToBuffer`/恢复布局）；真机探测颜色 clear 后读回 1024/1024 texel 匹配。已补协议级真机链路（commit 9b49285）：`ClearGraphProtocolFixtures` 用生产编码器生成 clear+readback 的 realize/enqueue golden，设备可执行 `Native/tests/Rendering/Execution/ClearGraphIntegrationTests.cpp` 跑 create→realize→enqueue→submit→poll→读回，结果 256/256 depth==1.0、无残留。已补 0.2 作用域清屏（commit 19a3acc）：帧表保留作用域/附件，录制器按 `loadOp=CLEAR` 清颜色与深度（每批同作用域只清一次，未知作用域明确失败），`RenderingCommandSink` 新增 `cmdClearColorImage`；fixture 改为颜色槽 0 + 深度槽 -1 均 CLEAR、回读颜色，真机 **256/256 texel == (64,128,191,255)**。已补 G05 资产准备入口（commit 2d8f010）：`AssetResourcePreparer` 把纹理/网格资产变成资源请求与 upload-producer 拥有的上传候选，同一资产每执行只准备一次，不支持类型明确报错。已补 G08 编排契约（commit 576322b）：`PreparePassContext` + `PassExecutionHelper.prepare/buildTasks`（默认实现报 UNSUPPORTED_CAPABILITY），假 helper 走通 prepare→freeze→compile→buildTasks 全链。已补 Coordinator 流水线（commit 见本条提交）：`Execution/FramePipeline.run` 串起 beginFrame→beginPreparation→资产准备→各 helper prepare（CPU 顺序，upload producer 最后）→freeze→compile→资源解析→buildTasks（按计划的 GPU 顺序，故 upload producer 任务最先）→publishTaskBatch；缺 helper 的 pass 明确报错。**记录（第 1 项，暂缓）**：把 `ClearPassHelper` 接到该契约曾被"0.2 路径没有真动态渲染"阻塞——带 scope 的 GRAPHICS 任务需要一个可解析的非空命令流，而空流/未知操作码都会被拒绝，且 `vkCmdClearDepthStencilImage` 在渲染实例内非法；因此 clear pass 目前仍靠录制器按 `loadOp=CLEAR` 清屏。**2026-11-25 更新**：0.2 动态渲染已落地（commit 6f64e3a，`RenderingScopeAttachmentFactory` + `vkCmdBeginRendering/EndRendering` + scope-only 批次），真机读回 256/256 texel；`ClearPassHelper.buildTasks` 已接入（commit 514b0ac，scope-only 批次 + `ClearPassHelperPipelineTests`），`UploadPassHelper` 也接上 prepare/buildTasks。|
已支持 load-op 来源布局与两帧连续验证（commit 286b9fd）：录制器按 (backing, aspect) 跟踪布局，LOAD 从上次布局转换、无来源布局时明确失败；fixture 改为 clear→LOAD 两 pass，真机两帧都读回 256/256 texel。已补持久 backing 复用与跨执行布局状态（commit ebc731c）：PERSISTENT 请求按句柄+描述签名复用 backing、帧表释放跳过、runtime 关闭时释放；`VulkanImageStateCache` 由 binder 持有并经工厂注入录制器。**纯 LOAD 帧已可行**（commit 9cd8ab8）：BORROWED 资源按 `m_external_registration_token` 解析到宿主导入的 backing（描述不匹配/缺注册明确拒绝，释放不销毁），编译器把 BORROWED 视为入口已初始化；设备测试第三帧导入前帧 backing 后只 load 不 clear，读回 256/256 texel。| 剩余：presentation（GraphOutput→swapchain）；宿主已可用 `barriEwwAttachVulkanDeviceVersion1` 挂真实设备（commit 8dd88cf，设备测试已改走该路径），并按宿主 `VkImage` 句柄导入（commit 11dddcf，`barriEwwImportExternalImageVersion1`，宿主声明初始布局写入共享缓存，借用句柄不会被销毁），设备测试已用宿主自建图像验证纯 load 帧；但 Mod 侧尚未调用；G05 资产准备与流水线接线；BECS COPY 保留为后续真实绘制图通路 |
| P7 | R03–R06, R10, R11, S01, S02, S04–S10 | NOT_STARTED | | | |
| P8 | X09–X13 | NOT_STARTED | | | |
| P9 | G11, X14, R12, B04, E01–E05 | NOT_STARTED | | | |
| P10 | O01–O07 | NOT_STARTED | | | |
| P11 | O08, O09 | NOT_STARTED | | | |
| P12 | O10 | NOT_STARTED | | | |

## 9. 完成定义（DoD）

- **卡级**：契约（字段/方法/阶段/所有权）按 `CodeDesign` 落地；成功/失败/取消/关闭四类路径都有测试；无占位；文档与 Inventory 同步；四项交付事实齐全。
- **阶段级**：阶段内全部卡 VERIFIED；该阶段 V 编号通过；变体门与端口性清单通过。
- **项目级**：§4.4 最终审计全过；启用能力均有真实边界证据，未验收项显式列出；保留全部旧 ABI 与 golden；换机可复现构建。

## 10. 立即开始的三步

1. ~~确认 P-1（新增 F01）与 P-2（M0 顺序）~~ **已完成（2026-11-15）**：F01 与阶段顺序已写入 `GraphTaskCards`、`WorkBreakdown`、`ResourceTaskCards` 与本文件。
2. 执行 P0 第 1 步：冻结现状测试与 ABI 证据（含 skip 数与机器 profile）。
3. 开 `feature/rendering-naming-baseline`：先 Java 包/目录与 record 显式化 → 跑旧回归 → Native namespace → 命名检查器 → B03 端口性修复。
