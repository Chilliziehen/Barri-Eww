# 跨模块共享代码契约

> 本文固定本计划内部的拼写、所有权及交接方式。具体实现尚未存在。所有字段/方法详表分布在 CodeDesign，不能依据旧图示字段自行另造近义类型。

## 1. 命名与布局

| 项目 | 约定 |
| --- | --- |
| Java 主代码根 | `Core/src/main/java/BarriEww/Core/Rendering/` |
| Java 测试根 | `Core/src/test/java/BarriEww/Core/Rendering/` |
| 新 Java 包 | `BarriEww.Core.Rendering.Foundation`、`Graph`、`Resources`、`Assets`、`Materials`、`History`、`Bindings`、`Scene`、`Execution`、`Extensions`、`Diagnostics`、`Optimization` |
| 现有 Java 包迁移 | `barrieww.core.commandstream` → `BarriEww.Core.CommandStream`；`interoperability` → `Interoperability`；Mod 对应为 `BarriEww.Mod` / `BarriEww.Mod.Mixin` |
| Native 新头文件根 | `Native/include/BarriEww/Rendering/`；实现同构放 `Native/src/Rendering/` |
| Native 新命名空间 | `BarriEww::Rendering::{Foundation,Resources,Bindings,Execution,Interoperability,Diagnostics,Optimization}` |
| Native 既有 namespace | 将项目自有 `barrieww` 迁移为 `BarriEww`；不得改动 `extern "C"` 导出名和 ABI 布局 |
| 成员字段 | 实例、静态成员及类常量统一 `m_full_small_snake`；不得因为 `static final` 绕过成员命名规则 |
| 方法 / 参数 | 完整 camelCase；接口与实现参数名称保持一致；构造函数遵循语言规则 |
| 类型 / 文件 / 包 / namespace | PascalCase，完整单词；每个顶层类型一个同名文件 |
| 枚举项 | 完整 `UPPER_SNAKE_CASE`，数值协议必须显式编码，不能使用 ordinal 作为 wire value |
| 局部变量 | 可以使用短循环变量，但优先完整有意义名称；字段/参数/方法不享受缩写豁免 |
| 外部拼写 | `VkImage`、第三方 API、既有导出 symbol、Minecraft 注入目标、Gradle/Fabric 的固定键是外部兼容契约，不做文本替换 |

不使用 Java record 定义新数据类型：其隐式组件字段与隐式访问器无法同时满足上述字段和方法规则。使用显式 `private final` 字段、构造校验、具名访问器及需要时的 value equality。旧 record 的迁移须保留对外访问器行为、equals/hashCode/toString 语义，另行测试数组与可变集合的防御复制。

概念名到实际代码名：`RDGPassNode` → `RenderPassNode`；`GPUResourceManager` → `GraphicsResourceManager`；`BERenderMaterial` → `RenderMaterial`；`RHI` → `RenderingHardware`；`TAA` → `TemporalAntiAliasing`；`FFM` → `ForeignFunction`。英文正文可使用行业术语，新自有标识符使用完整词。项目名 `BarriEww` 是既有品牌专名。

## 2. 基础身份与错误类型（Foundation 所有）

| 类型 | 精确成员与用途 | 基本公开方法 |
| --- | --- | --- |
| `ResourceHandle` | `long m_registry_identifier`、`int m_slot_index`、`long m_slot_generation`、`ResourceKind m_resource_kind`；稳定逻辑身份，不是物理地址 | 构造校验；`getRegistryIdentifier()`、`getSlotIndex()`、`getSlotGeneration()`、`getResourceKind()`、value equality |
| `ExecutionIdentity` | `long m_graph_identifier`、`long m_definition_revision`、`long m_execution_sequence`、`long m_view_identifier`；不包含 swapchain/history 索引 | 同名 `get...()`，value equality |
| `CompletionToken` | `long m_device_generation`、`int m_queue_identifier`、`long m_submission_sequence`；只代表 Native 已接受的实际提交 | 同名 `get...()`，同设备/队列序列才可比较 |
| `RenderingFailure` | `RenderingErrorCode m_error_code`、`ExecutionIdentity m_execution_identity`（创建前允许为空）、`long m_pass_identifier`（0 表示无）、`ResourceHandle m_resource_handle`（可空）、`String m_operation_name`、`String m_detail`、`Throwable m_cause`（Java-only）；只在慢路径构造 | 只读 `get...()`；不把 Throwable 穿过 native 边界 |
| `RenderingLimits` | 执行中固定的资源数、Pass 数、访问数、任务数、上传字节、在途帧与重规划上限；各字段完整 `m_maximum_...` | 构造时正数、上限与溢出校验；只读访问 |
| `CancellationToken` | `AtomicBoolean m_is_cancellation_requested`；一次执行的 CPU 协作取消，不代表 GPU 已停止 | `requestCancellation()`、`isCancellationRequested()` |

计数/identity 使用正数，0 表示无效或缺省 sentinel 的字段必须逐项注明。slot 从 0 开始；generation/registry/execution/submission 从 1 开始。任何代际或计数溢出显式失败/永久隔离槽位，禁止回绕。初版不把逻辑身份压进一个 long，不把 Java hashCode 当持久身份。Native 可用不同内存布局，跨语言布局由新协议逐偏移定义。

`ResourceKind` 至少有 IMAGE、BUFFER、MATERIAL、MESH；Shader 属 CPU 资产与 Pipeline 依赖，不强行成为可读写 image。View 是 canonical 叶子与范围的派生引用。ResourceKind 扩充必须同时更新校验和序列化白名单。

`RenderingErrorCode` 最小类别：INVALID_ARGUMENT、STALE_HANDLE、TYPE_MISMATCH、INVALID_RANGE、UNDECLARED_ACCESS、UNINITIALIZED_READ、DEPENDENCY_CYCLE、UNSUPPORTED_CAPABILITY、BUDGET_EXCEEDED、ALLOCATION_FAILED、PIPELINE_FAILED、RECORDING_FAILED、SUBMISSION_FAILED、PRESENTATION_FAILED、DEVICE_LOST、CANCELLED、INTERNAL_FAILURE、NOT_READY。按顺序显式code1..18；NOT_READY用于非阻塞结果读取，不能当提交失败或无限重规划条件。各子系统可附结构化细因，不在每处创建另一份跨界状态枚举。

## 3. 模块之间唯一的交接对象

| 阶段 | 输入 / 输出 | 权威定义章节 |
| --- | --- | --- |
| 场景提取 | `SceneSnapshot`，对象/光源/视图、资产版本引用与冻结使用期 | 场景与渲染 Pass |
| 资源登记 | `LogicalResourceRegistry` / `LogicalResourceSnapshot` | 逻辑资源 |
| 用户 Prepare | `FrameContext` + `RenderingDescriptionEditor` → `PreparedPass` | 图模型与帧协调 |
| Freeze | `FrozenGraph`，固定访问/成员/材质选择/Drawer 配置 | 图模型 |
| 编译 | `RenderGraphCompiler.compile(FrozenGraph, DeviceCapabilities, RenderingLimits)` → `FramePlan` | 图编译 |
| 物理解析 | `NativeRenderingRuntime.realizeFrame(FramePlan, ResourceRequestBatch)` → `FrameResourceView` | 物理资源 + ForeignFunction |
| 用户任务生成 | `PassExecutionHelper.buildTasks(PreparedPass, ResolvedPassContext, RenderTaskBuilder)` | 帧协调 + 任务 |
| 数据交付 | `RenderTaskBatch`，只包含不可变描述/命令字节/本帧引用 | 任务执行 |
| 接受异步执行 | `NativeRenderingRuntime.enqueueFrame(FrameResourceView, RenderTaskBatch)` → `NativeExecutionTicket` | ForeignFunction + 任务 |
| 查询执行 | `NativeRenderingRuntime.pollExecution(NativeExecutionTicket)` → `ExecutionProgress` | ForeignFunction + 提交 |
| 显式提交门 | `NativeRenderingRuntime.submitReadyExecution(NativeExecutionTicket, PresentationFrameToken)` → `ExecutionProgress`；无呈现时第二参为空 | ForeignFunction + 宿主接入 |
| 业务提交登记 | `ExecutionProgress` 中逐批成功 submit 的 `SubmissionReceipt`，携带真实 `CompletionToken` | 任务提交 + history |
| 物理退休 | Native `GraphicsResourceManager.recordSubmittedUse(...)` / `collectRetired(...)` | 物理资源 |

这里的 `realizeFrame` 是 Java 便利接口，其方法内编码新协议请求并调用 Native，不把 Java `FramePlan` 对象地址直接传给 C++。`FrameResourceView` 的 Native owner 由 runtime 管理的受检 opaque token 表示，不暴露 C++ 指针或把 `VkImage` 当公共逻辑资源。

异步票据表示“Native 已复制并接收候选任务”，**不表示 GPU 提交成功**。只有 receipt 才能发布 history producer。Core 提前结束 Java 对输入 Arena 的使用，不能使 Native 副本、帧资源租约或 GPU backing 失效。

`enqueueFrame` 只启动异步 CPU 录制，`pollExecution` 只查询。宿主使用的 Vulkan 队列可能也被 Minecraft 提交；本系统自己的 mutex 无法约束宿主。因而 `submitReadyExecution` 必须由宿主 render/queue owner 线程在明确的安全交接窗口调用，Worker 不暗中提交；离屏执行也由其指定 owner 线程驱动此门。呈现 acquire 后取消仍须按 PresentationFrameToken 消费/归还协议处理。

图侧补充类型：`ResourceRange`、`AccessMode` 放 `Foundation`；范围定义归 CodeDesign/01GraphModel，AccessMode定义归 CodeDesign/00Foundation；`PreparedDrawerConfiguration` 放 `Extensions`，暴露 `getDrawerTypeIdentifier()`、`getImplementationRevision()`、`validateImmutableSnapshot()`；具体场景配置实现该接口。`Materials.MaterialSelectionSnapshot` 是每 Pass 选定用途/版本/依赖的快照，由材质章节定义，不能与整个场景的 AssetSnapshot 混为一谈。

## 4. 双侧资源与执行职责

- Core `LogicalResourceRegistry` 分配逻辑身份；Native 只验证并映射这些身份，不能独立重用同一逻辑槽位。
- Native `GraphicsResourceManager` 负责真实分配、backing generation、borrowed owner、视图、CPU/cache leases、完成集合及销毁。
- Core `FrameResourceView` 是 Native `FrameResourceTable` 的受控只读表示。发布后不得追踪全局 latest；关闭 Java wrapper 只是释放本方 lease，不能替执行中的 Native 任务销毁对象。
- Core 的资产内容版本、MaterialSnapshot、history lease 与 Native backing 是不同生命周期。所有上传在 Prepare 中被声明；Realize 只满足已声明需求。
- Native `SubmissionCoordinator` 是世界图和 presentation 的唯一 queue 提交权威。任务只录制，不能 submit；presentation 不旁路提交协调器。
- Native `CompletionTracker` 登记实际被 driver 接受的提交。基线用 fence-backed token；单队列通过提交顺序和资源 barrier 处理访问。跨队列优化可使用 timeline semaphore，但不能把未启用能力视为已存在。
- Prepare/BuildTasks 默认在 Core 协调线程执行。Native Worker 只执行已复制的任务数据与后端内建录制逻辑，不执行任意 Java 回调。

## 5. 方法契约的统一记录格式

每个实现类在 CodeDesign 必须有以下内容，不能仅写“负责管理资源”：

1. **文件和类型**：完整项目路径、包/namespace、顶层类型、是否新增/修改/迁移、依赖文件。
2. **字段表**：类型、初值、意义/单位、唯一写者、读者、何时可变、拥有/借用、释放/退休条件。
3. **方法表或逐方法小节**：完整参数/返回、调用线程、前置条件、步骤或伪代码、提交点、失败回滚、复杂度/分配、后置条件。
4. **生命周期**：创建→发布→使用→逻辑失效→CPU 释放→GPU 完成→物理退休；不适用的阶段明确写无 GPU 所有权。
5. **测试**：输入/扰动、必须观测的结果、失败注入点、与现有测试的连接。
6. **设计思路链接**：为什么选择该数据结构、替代方案、避免的错误和性能代价。

纯枚举/不可变值对象也要列出字段/值、构造校验、复制及 equality 语义；getter 可以使用同一组规则展开，但必须列出方法名称和返回字段。无字段或无实例生命周期的接口显式注明，不凭空创造状态。

## 6. 必须保持的安全不变式

1. 冻结后新增访问只能取消候选重新 Prepare；任务的实际访问是已声明访问子集。
2. 图的 RAW/WAR/WAW 分析处理重叠范围、多 writer、ReadWrite 自边和未初始化内容；不能把顺序号当跨队列 happens-before。
3. 裁剪应基于值生产依赖保留必要 producer；纯 WAR/WAW 顺序边不应无条件保留全部被覆盖的死写。先确定活工作，再重建它们的同步边。
4. 本次提交失败不能向未来计划登记从未 signal 的 token；部分成功的批次仍拥有真实使用租约。
5. history 在 acquire 时登记未提交 reader 和 writer 预留，不能等 submit 才防止覆盖。
6. Material 的共享 Texture/View 回到同一 canonical leaf；bindless index 不掩盖访问集合。
7. layout/stage/access、queue ownership、producer readiness 和 GPU completion 是不同事实。
8. generation 更新不修改旧 FrameResourceView；池回收不早于全部 CPU/cache/GPU 使用结束。
9. borrowed image/device 不能被本系统销毁；宿主 teardown 前必须完成明确的 detach/drain 协议。
10. 取消、正常完成、部分提交失败、device loss 分别收拢。设备丢失的对象不能回到正常可用池。

## 7. 功能阶段边界

阶段化不缩减最终设计：先实现保守串行队列与正确动态录制，再加入池化、精准子资源、并行 BuildTasks、跨队列、bindless、计划/命令缓存、运行时代码特化、安全别名和 RayTracing。每一优化有独立开关/能力前置与关闭后等价测试，不修改既有 ABI 保留字段。

编辑器产生纯数据与扩展类型标识，不把任意代码序列化进图。P25/P26 的 TA 参数 DSL 与本次受信任 helper/Drawer 不是同一扩展通道，不在本计划中暗自批准未裁决语言能力。
