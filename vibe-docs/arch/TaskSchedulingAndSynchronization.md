# RenderTask、Worker 调度与同步

配套 PlantUML：[并行录制与 GPU 同步](diagrams/rendered/TaskScheduling.svg) · [全部图与源码](diagrams/README.md)。图展示目标设计，不改变实现状态。

> 状态：2026-11-05 目标架构。本文描述待实现的任务协议，不新增现有 BECS/FFM ABI。
> 关联：[帧生命周期](FrameLifecycle.md)、[场景与 Drawer](SceneDataAndDrawers.md)、[资源管理](GPUResourceManager.md)、[后端边界](RHIAndBackendBoundary.md)。

## 1. 三个独立完成事件

渲染并行化必须分别表达 CPU 数据准备、CPU 命令录制和 GPU 执行。不能用一个布尔 dirty 或一个 CPU barrier 表示全部完成。

| 事件 | 能证明什么 | 不能证明什么 |
| --- | --- | --- |
| 资源视图发布完成 | 本次计划的逻辑到物理映射、绑定与输入已经稳定 | 资源内容已被 GPU 写完 |
| RenderTask 录制完成 | 该 CPU 工作生成的命令可供提交系统使用 | GPU 已执行这些命令 |
| GPU completion token 达到 | 对应提交中受该 token 覆盖的 GPU 工作完成 | 其他未纳入 token 的队列或外部使用者也完成 |

用户提出的上层 Barrier 在本架构中表现为 TaskGroup/JobFence/依赖计数等 CPU 同步设施。图的 GPU 访问依赖则产生 image/buffer barrier、跨队列等待和必要的队列族所有权转移。两者相互配合，但不能互相替代。

## 2. 职责划分

| 模块 | 职责 |
| --- | --- |
| TaskBuilder | 构造符合本 Pass 资源与顺序契约的任务；为任务分配稳定身份 |
| TaskScheduler | 有界排队、CPU 依赖就绪判断、worker 分派、取消及背压 |
| Worker | 使用稳定输入准备绑定、编码或录制命令，发布成功/失败结果 |
| RecordingContext | worker 独占的 command pool、暂存内存及绑定访问能力 |
| SubmissionPlanner | 把已录制工作按 FramePlan 的 GPU 顺序、队列和同步关系组织成提交 |
| SubmissionCoordinator | 统一执行队列提交，保存 completion token，并衔接 presentation |
| RetirementTracker | 综合 CPU 引用与所有相关 GPU token，决定何时回收资源和帧槽 |

这些是职责名，不强制第一版逐一建类。第一版可以共享协调器实现，只要边界及所有权仍可验证。

Worker 的“执行 RenderTask”通常是在 CPU 上录制命令或写命令流。Shader 在 GPU 执行提交后的命令时运行。普通 Drawer 不得以“任务已入队”为理由自行调用 queue submit。

## 3. RenderTask 的概念数据

| 字段 | 用途 |
| --- | --- |
| taskIdentifier | 当前计划内唯一的任务身份 |
| frameSequence / planGeneration | 拒绝混用旧帧或已作废计划的任务 |
| passIdentifier / workGroupIdentifier | 归属、诊断和提交分组 |
| taskKind | Graphics、Compute、Copy、RayTracing 等工作类别；是否支持取决于能力契约 |
| executionOrderKey | 表示需要保留的绘制顺序，不使用 worker 完成时间作为替代 |
| queueRequirement | 需要的队列能力或预先选择的逻辑队列 |
| inputPacketRange | 本任务处理的不可变绘制包/操作范围 |
| resourceViewLease | 解析后资源、descriptor、pipeline 和 staging 数据的版本化引用 |
| sceneViewLease | CPU 处理期间所需场景数据的生命周期引用 |
| cpuDependencies | 数据准备或前置 CPU 工作的完成依赖 |
| renderingScopeContract | 附件、范围、load/store、command buffer 类型等录制约束 |
| resultSlot | worker 独占写入，完成后由协调器读取的结果槽 |
| cancellationGeneration | 取消检查和防止任务被误归入新计划 |

GPU barrier 不应由任意 task 根据“当前看起来的状态”临时推测。其依据来自 FramePlan 的统一访问分析；后端在确定物理身份后将其落为具体同步命令。

## 4. 状态机与发布规则

```text
Created -> WaitingForCpuDependencies -> Ready -> Queued -> Recording
Recording -> Recorded -> AcceptedForSubmission -> Submitted -> GpuCompleted -> Retired
Created/Waiting/Ready/Queued -> Cancelled
Recording -> Failed 或 RecordedAfterCancellation
```

- 任务提交队列前，输入已冻结，资源 lease 已取得。
- 队列发布具有 release/acquire 或等价的内存可见性；不能只传指针而不发布其内容。
- `Recording` 状态由单个 worker 拥有，不允许另一 worker 同时修改命令或结果。
- `Recorded` 发布后，worker 不再修改命令缓冲、命令流字节及其引用表。
- 已被队列接受的每个任务都必须产生终态通知，包括取消和失败；否则 TaskGroup 会永久等待。
- `Submitted` 后不可“撤销 GPU 工作”。取消只影响后续生产和提交，已提交工作按完成 token 退休。
- `RecordedAfterCancellation` 的命令不会再进入新提交，但其 CPU 引用和所借用的命令池仍需按正确路径归还。

TaskGroup 的完成计数必须包括失败和取消。等待者读取的是整体结果，不应把“计数归零”误认为全部成功。

## 5. 粒度、队列与背压

### 5.1 粒度选择

推荐按对象区间、状态批次、几何成本或独立 rendering scope 划分工作。小物体可合并，大物体或昂贵材质可拆分。单个 RenderTask 不承诺对应一个对象、一个 command buffer 或一次 submit。

worker 数量、批次大小和 queue 深度是执行器的调度配置，不写死为图的拓扑。实现策略的构建变体仍遵循 BuildSystem；当前设计不新增运行时后端切换或编译开关。

### 5.2 有界存储

任务描述、结果槽、命令流片段和临时数组优先来自 frame arena、预分配 slab 或 worker 本地池。Prepare 可统计需求并预留容量；首次增长与异常容量应走明确的慢路径，不能让热循环退化为逐对象 heap allocation。

队列满时必须有可验证策略：

1. 暂停或分批推进任务生产，使 worker 消费已就绪工作。
2. 采用调度器允许的协助执行策略，但不得在不满足线程约束的宿主线程调用任意扩展。
3. 需求超过资源预算时，回到准备阶段降低可选工作预算，或取消本帧。

禁止静默丢任务、无限增长队列，或所有 worker 阻塞等待只有它们自己才能消费的子任务。第一版可以禁止 worker 内嵌阻塞式派生任务，统一由协调器构建依赖图。

## 6. CPU 并行与 GPU 顺序

### 6.1 两张依赖图

CPU 依赖描述“录制命令之前需要哪些数据”。GPU 依赖描述“这些命令执行时需要哪些资源访问已经完成”。它们不必具有相同拓扑。

例如 Shadow 和 Lighting 都使用已经确定的 image/view/descriptor，Lighting 的命令可以与 Shadow 命令并行录制；只要 Shader 执行前等待阴影写入并完成相应资源状态转换即可。没有必要让 Lighting 的 CPU worker 等待 Shadow 的 GPU 完成。

相反，如果某任务需要 CPU 计算出的剔除结果，其 CPU 数据依赖必须满足，不能仅在 GPU 上加 barrier。

### 6.2 顺序规则

- 同一 graphics queue 上按提交计划组织执行顺序，并发录制不改变此顺序。
- 提交顺序本身不自动提供所有资源访问的内存可见性；RAW、WAR、WAW 等冲突仍要有符合后端规则的同步。
- 透明绘制等有序任务保留稳定排序键，结果按键聚合，禁止按“先录完先提交”重排。
- 不相交且无其他依赖的工作可以并行；针对同一附件/重叠范围的写入不能因来自两个 worker 就当作互不相关。
- 同一资源的 view、buffer slice 和别名解析为底层身份及范围后再判断冲突。

### 6.3 跨队列

队列能力、逻辑队列分配和资源访问由图计划确定。跨队列依赖需生成信号/等待；需要时生成 release/acquire 和队列族所有权转移。仅 CPU 等待两个 worker 录制完不能替代这些操作。

并行队列上的 completion token 需要聚合。资源只有在所有使用它的提交完成后才可退休；不能只检查 graphics queue 的最后一个 fence。

### 6.4 跨帧

TAA history、缓存阴影等持久资源需要跨帧访问关系。资源管理器将上一生产提交的 readiness/completion 信息交给新计划，避免 CPU 帧号递增但 GPU 仍在写入时直接复用。

frame slot 回收需要 GPU 完成及相关 CPU 任务结束；swapchain image index、frame slot index、历史读写槽位、frameSequence 是不同概念。

## 7. Command pool、descriptor 与 rendering scope

### 7.1 线程所有权

command pool 及其分配/重置遵守后端外部同步规则。可使用每 worker、每帧槽的 pool，或由单线程池服务分配；不能并发写同一 command buffer。

descriptor 分配与缓存访问由绑定系统提供线程安全接口。可采用 worker 本地池、只读共享缓存加延迟合并等策略；不得假设一个共享 Vulkan descriptor pool 可以被任意 worker 无同步操作。

录制过程中可创建 binding cache 条目，但不能改变已发布 FrameResourceView 的资源身份。引用这些新绑定的提交必须纳入同一代际的退休管理。

### 7.2 命令缓冲与任务的边界

已批准的 presentation 设计以世界图 primary 和 presentation primary 拼接提交为基线；当前
Native `submitAndPresentFrame` 仍接收单个 command buffer，批量拼接接口需要后续实现。
新任务系统沿用这个设计方向，不要求立即引入 secondary command buffer，也不能把目标接口当成现有能力。

任务调度设计不能假设一个 primary 开始的 dynamic rendering scope 可以由另一个 primary 隐式继续。合法选择包括：

- 多个任务先产生中间命令包，由同一 scope 的录制拥有者合并录制。
- 将工作划分为完整且独立的 rendering scope，每个 primary 有合法 begin/end、明确的 load/store 和必要同步。
- 未来明确实现、测试后采用 secondary/inheritance 路径；这是一项后端能力增量，而不是任务协议默认保证。

同一 GBuffer 附件被多个完整 scope 顺序写入时，后续 scope 的 load 和依赖必须保证保留前面结果。不能为了并行而重复 clear。对 atlas 的不同 viewport，也不能仅凭矩形不重叠就忽略 image subresource 级别的后端状态约束。

## 8. 提交与失败恢复

### 8.1 未提交阶段失败

停止发布新任务，等待或取消已接受 CPU 工作，销毁未提交的命令结果并归还只被 CPU 持有的资源。依赖失败输出的后续工作不得提交。尚未 acquire 的帧可以直接放弃；已经 acquire 的 presentation 帧必须按宿主帧循环契约处理，不能遗留 open frame。

### 8.2 已有部分提交

保存成功提交的 completion token；这些资源不能按“帧失败”立即释放。未提交工作可以取消，但跨队列等待不得引用永远不会被 signal 的提交。

提交计划应在发出第一批工作前检查依赖闭包，按可实现的失败策略排序 signal/wait。若底层 submit 失败，应进入后端规定的恢复或 device-lost 路径，不能伪造完成信号继续渲染。

持久资源管理器只有在生产提交被接受后，才登记它作为后续帧可等待的生产者；取消、失败或未写全的输出不能成为有效 TAA history。

### 8.3 场景与实现重载

重载只影响新计划。旧 worker 仍可能调用旧 Drawer/编码器实现，因此模块、ClassLoader、代码指针和其持有的资源都要延迟卸载，直到相应 CPU 工作完成；若已录命令引用 GPU 资源，资源还要继续等 GPU token。

## 9. 诊断数据

每个任务保留 frame/plan/pass/drawer/work-group 标识、资源代际和可选调试标签。记录任务数、批次大小分布、排队等待、CPU 录制时间、取消原因、descriptor 命中率和提交批次数。

GPU 计时按完成帧读取，不能把 CPU 录制完成当成 GPU 时长。诊断默认通过有界结构和完成后汇总实现，热路径日志及指标开关遵守现有规约。

## 10. 验证清单

- 随机化 worker 完成顺序，最终透明绘制和 Pass 提交顺序不变。
- 队列容量降到极小仍能推进，无丢任务、无限增长或死锁。
- TaskGroup 中任意任务失败/取消，等待者都收到终态。
- 同一 command pool 的并发使用被禁止或正确同步，reset 不早于最后使用完成。
- 两帧和多队列同时引用旧资源时，换代不会提前销毁旧 backing/descriptor。
- Shadow 与 Lighting 并行录制，GPU 验证仍无读写冲突。
- 同一附件拆成多个 scope 时不重复 clear，load/store 与 barrier 正确。
- worker 失败后未提交结果被清理；部分提交失败时已提交资源仍按真实 token 退休。
- CPU 输入缺失与 GPU 依赖缺失分别被对应层识别，而非依赖全局 device idle 掩盖问题。
- 停机、场景卸载、窗口重建和图重载不会留下悬空任务、永不 signal 的等待或过早关闭的 Arena。
