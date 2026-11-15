# 动态渲染架构实施工作计划

> 编写基线：2026-11-06。以当前仓库源码、ADR-0007 和 `vibe-docs/arch/` 为依据。本目录是待实施的代码设计，不表示文件、接口、协议或测试已经落地。本轮仅编写计划，不修改业务实现。
>
> 所有者已澄清：Java 继续使用 25；项目自有类型、包、命名空间使用 PascalCase；成员使用 `m_small_snake`；方法和形参使用完整 camelCase；除局部变量外不使用缩写。既有外部接口拼写与二进制格式必须按兼容迁移规则处理。

## 1. 本计划必须达到的交付粒度

每个实施单元给出新增/修改路径、类型边界、字段类型与初值、所有者、写入线程、读者、有效期、释放条件、方法签名、前后置条件、算法步骤、失败回滚、同步要求及测试。代码块可以是接近可编译的骨架或明确标注的伪代码；不能把伪代码中的便利函数当成现有接口。

`CodeDesign/` 是“工作计划—代码设计”；`DesignRationale/` 是“工作计划—设计思路”；`Execution/` 是可分派给普通 agent 的实施顺序、任务卡与验证；`Inventory/` 记录现状和文件覆盖关系。跨模块命名及接口以 [SharedContracts](SharedContracts.md) 为唯一约定，具体类的完整实现契约归其代码设计章节。

## 2. 阅读顺序

1. 当前源码盘点、SharedContracts、基础类型。
2. 命名迁移及构建/兼容门禁。
3. 逻辑资源与图模型、图编译、帧协调。
4. 物理资源、任务执行、新增跨语言接口及呈现接入。
5. 资产/材质、history、场景和完整渲染效果。
6. 编辑器/诊断及有独立正确基线的优化。

同一项字段或方法只有一个权威定义；其他章节通过类型和链接引用，不维护另一套近似接口。涉及新 wire record 的表是本计划的候选实现规格，不能自行改写现有 Version 1 或已登记的命令流数值。

## 3. 冻结的实施边界

- 复用现有 Core / Native / Mod / Editor 四个模块，不在仓库根部增加构建系统。
- Core 使用 Java 25，Native 使用 C++23；新 Java 代码不依赖预览特性。
- 第一条可运行基线：串行 Prepare、整执行冻结、确定性图分析、单 graphics 队列、无同帧内存别名、普通 descriptor、Native Worker 并行录制、录制完成后协调提交。光源/物体/材质/资源数量均可逐帧变化。
- 图编译不生成强制整图预录矩阵。图计划、绑定/Pipeline 与局部命令缓存独立存在、独立失效。
- 新 Foreign Function 接口采用同步校验并复制 Java 输入，异步工作只引用 Native 自有副本；第一版不持有异步 Java MemorySegment，也不从 Native Worker 回调 Java 对象。
- Native 是设备对象和实际提交完成事实的唯一权威。Core 拥有逻辑身份与业务版本，不能自行宣称某次 GPU 提交已成功或某个 fence 已完成。
- 世界图与 presentation 协同使用同一提交协调器；不得让两套队列锁或两套状态跟踪器同时独立提交同一个队列。
- 现有 Version 1 接口、命令编码、黄金文件保留回归；动态功能通过独立新增接口接入。

## 4. 如何判断一个任务完成

不是“类已经创建”或“伪实现能编译”。必须满足该任务的输入输出契约、成功/失败/取消路径、生命周期、并发可见性、测试和集成门禁；不会使用的占位类、永远返回成功的 stub、未实现的默认分支不能算完成。

本计划中 optional 的含义是运行时可以关闭该能力、且有正确基线，并非可以省略该能力的设计或失效规则。没有当前平台支持的硬件功能要有明确能力拒绝及独立测试环境，不能用静默跳过冒充验收。

## 5. 工作计划—代码设计目录

| 文档 | 实施内容 |
| --- | --- |
| [00 基础类型](CodeDesign/00Foundation.md) | 身份/代际、完成token、访问模式、错误、限制、能力、取消、checked arithmetic |
| [01 图模型](CodeDesign/01GraphModel.md) | 资源范围与引用、ResourceNode、访问、附件/多scope、输出、定义、编辑事务 |
| [02 图编译](CodeDesign/02GraphCompiler.md) | 展开/分区、初始化、RAW/WAR/WAW、裁剪、生命周期、FramePlan |
| [03 帧协调](CodeDesign/03FrameOrchestration.md) | 扩展注册、执行身份预留、Prepare/Freeze/BuildTasks、任务提交门、取消/释放 |
| [04 逻辑资源](CodeDesign/04LogicalResources.md) | Registry/事务/快照、canonical叶子、版本、资源请求、Upload、FrameResourceView |
| [05 资产与材质](CodeDesign/05AssetsMaterials.md) | 异步加载/依赖/热更、驻留、Mesh展开、多stage Shader、材质用途选择与组合表示 |
| [06 持久历史](CodeDesign/06PersistentHistory.md) | 单资源与COLOR/DEPTH成组history、未提交预留、实际批次回执、跨执行依赖 |
| [07 物理资源与绑定](CodeDesign/07PhysicalResourcesBindings.md) | Native backing/池/租约/退休、外部import、descriptor/pipeline、真实状态实例化 |
| [08 任务执行](CodeDesign/08TaskExecution.md) | TaskBuilder、Native queue/Worker/私有池、CPU fence、submit/completion、部分失败 |
| [09 跨语言协议](CodeDesign/09ForeignFunctionProtocol.md) | Java25 FFM、新候选C入口、逐字节offset、owned复制、token、回执/回读及旧ABI兼容 |
| [10 后端与呈现](CodeDesign/10BackendPresentationMod.md) | Vulkan资源适配、swapchain、host image/GUI、shared queue窗口、Mod生命周期 |
| [11 场景与Pass](CodeDesign/11SceneAndRenderingPasses.md) | 数学/scene快照、Drawer、Shadow/GBuffer/Lighting/TAA/透明、Upload/Readback、参考图 |
| [12 Shader与资产格式](CodeDesign/12ShadersAndAssetFormats.md) | 资产容器、解码/导入、反射、参数offset、实际Shader函数、ToneMapping与Minecraft变体 |
| [13 优化与光追](CodeDesign/13OptimizationsAndRayTracing.md) | 计划/局部命令缓存、bindless、并行Prepare、别名、Java特化、AS/SBT/RT0.3候选 |
| [14 编辑器与诊断](CodeDesign/14EditorAndDiagnostics.md) | 图JSON/schema、扩展metadata、参数表达式、dump/query计时、Electron/TypeScript逐文件设计 |
| [15 构建迁移与测试设施](CodeDesign/15BuildMigrationAndTests.md) | 全量命名迁移、Gradle/CMake/CI、macOS打包、工具链锁、fake/oracle与集成测试 |
| [16 Minecraft场景提取](CodeDesign/16MinecraftSceneExtraction.md) | 26.2真实hook证据、chunk/entity/材质/lightmap、资源包变更、兼容与回退边界 |

各章代码骨架/算法是待实施规格，文档中路径是目标路径。不要据此import尚不存在的类后把编译失败解释成环境问题；先按依赖卡实现它们。

## 6. 工作计划—设计思路目录

| 文档 | 解释的决定 |
| --- | --- |
| [01 图与阶段](DesignRationale/01GraphAndPhases.md) | 为什么分Prepare/冻结/编译/解析/任务，依赖与初始化算法的取舍 |
| [02 资源、资产、历史](DesignRationale/02ResourcesAssetsHistory.md) | 逻辑/物理身份、所有权、快照/热更、history预留、绑定和退休 |
| [03 执行边界与呈现](DesignRationale/03ExecutionBoundaryPresentation.md) | CPU/GPU同步区分、复制协议、Worker/submit、宿主边界与关闭 |
| [04 场景、Shader与优化](DesignRationale/04SceneRenderingAndOptimization.md) | 多材质共Pass、动态shadow scopes、TAA epoch、颜色域、局部缓存和RT |
| [05 基础、迁移与工具](DesignRationale/05MigrationAndFoundation.md) | 字段/owner/错误模型、Java25/P31、Editor纯数据、可观测性和验证方法 |

## 7. 分派与验证入口

- [总工作分解](Execution/WorkBreakdown.md)：M0–M10阶段、68张任务卡、依赖、并行分派和完成门。
- [普通agent实施规程](Execution/AgentProcedure.md)：接卡、逐字段/函数实现、失败路径、测试与交付步骤。
- [图任务卡](Execution/GraphTaskCards.md)、[资源任务卡](Execution/ResourceTaskCards.md)、[运行时与场景任务卡](Execution/RuntimeAndIntegrationTaskCards.md)、[工具与优化任务卡](Execution/ToolsAndOptimizationTaskCards.md)。
- [验证矩阵](Execution/ValidationPlan.md)：V001–V077基础/故障场景，以及优化、Editor、平台、真实宿主验收。
- [当前源码盘点](Inventory/CurrentCode.md)：真实已有文件、行为和缺口；[新增与修改文件索引](Inventory/FileIndex.md)：目标文件、类型和权威章节。
- [执行工作计划](../../docs/superpowers/plans/2026-11-15-dynamic-rendering-work-plan.md)（`docs/superpowers/plans/`）：工作规范、P0–P12阶段门禁、循环执行协议、端口性与换机验收清单、状态看板；不定义新契约，只组织本目录已批准的任务卡。

## 8. 已消除的跨模块歧义

执行身份先预留再捕获scene；Scene提取先进行纯逻辑资产登记，当前执行Prepare再创建上传请求。上传是显式Pass，CPU准备最后汇总、GPU在消费者前执行。阴影一个Pass包含多个冻结rendering scope。history读写保留从CPU计划起追踪，按全部实际batch而不是第一条覆盖receipt释放/发布；颜色与深度同epoch成组。物理资源实际entry状态在提交前实例化，Worker不擅自submit。Readback只读本execution独立backing，presentation尾段有自己的最后使用账本。

上述选择都已落实到具体接口、字段与测试，不再依赖“dirty后重新绑定”一句话解释所有变化。dirty只触发必要重新准备/解析，不能替代版本、初始化、CPU任务完成或GPU完成。
