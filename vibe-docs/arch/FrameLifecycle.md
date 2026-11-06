# 帧生命周期与阶段协议

配套 PlantUML：[完整帧时序](diagrams/rendered/FrameLifecycle.svg) · [状态与失败分区](diagrams/rendered/FrameStateMachine.svg) · [全部图与源码](diagrams/README.md)。图展示目标设计，不改变实现状态。

> 本文固定当前帧从动态需求到 GPU 完成的顺序。配合 [RenderGraph](RenderGraph.md)、[GPUResourceManager](GPUResourceManager.md) 和 [TaskSchedulingAndSynchronization](TaskSchedulingAndSynchronization.md)。

## 1. 执行单位

`frameSequence` 标识逻辑帧；`executionIdentifier` 区分同帧中的相机/视图/图执行；`frameSlotIndex` 仅标识可复用的 CPU/GPU 容器。三者不能混用。history 还拥有视图身份及自己的提交版本，不用 frame slot 代替时间关系。

一次执行关联：GraphDefinition 版本、SceneSnapshot 版本、材质/资产快照、persistent 读写请求、FramePlan、FrameResourceView、任务集合及提交完成记录。

## 2. 状态机

```text
Created -> Preparing -> Frozen -> Planned -> Resolved -> BuildingTasks
        -> Recording -> ReadyToSubmit -> Submitted -> Completed -> Retired

Preparing/Frozen/Planned/Resolved/BuildingTasks/Recording/ReadyToSubmit
        -> CancelledBeforeSubmit -> ReleasedAfterCpuUse
Submitted -> FailedAfterSubmit -> RetiredWhenCompletionIsKnown
```

`BuildingTasks` 和 `Recording` 在封闭资源快照下可以流水化。第一版推荐完成一个 Pass 的任务集合后发布其录制批次；基线可等全部录制完成再开始提交。不同帧可以处于不同状态，不要求全局停机。

## 3. 阶段输入输出和可变性

| 阶段 | 输入 | 输出 | 可修改的对象 |
| --- | --- | --- | --- |
| Acquire execution slot | 完成记录、宿主可用性 | 可写 slot、执行标识 | 已确认完成的分帧存储 |
| Snapshot | 场景、资产已发布版本、视图 | 当前执行输入视图 | 新快照，不能改旧快照 |
| Prepare | 输入视图、图定义、资源编辑器 | 资源需求、访问集合、Drawer 配置 | 候选描述与请求，不改旧 FramePlan |
| Freeze / Validate | 候选描述 | 规范化声明快照、变化签名 | 只发布新的冻结快照 |
| Compile | 冻结声明 | FramePlan | 新编译数据 |
| Resolve | FramePlan、资源池、外部就绪信息 | FrameResourceView、绑定、上传计划 | 新物理版本及新绑定，不能破坏在途版本 |
| BuildTasks | 稳定物理视图、Drawer 配置、场景 | 结构化 RenderTask 批次 | 执行局部任务存储 |
| Record | 已发布任务与资源租约 | 命令分段、CPU 完成信号 | Worker 私有录制上下文 |
| Submit | 命令分段、GPU 同步计划 | 完成 token、提交版本 | 队列状态及引用的最后使用记录 |
| Complete / Retire | 驱动完成信号 | 归还池、释放租约、指标 | 已无 CPU/GPU 使用的对象 |

## 4. Prepare 的契约

设计级入口：`Prepare(FrameContext, RenderingDescriptionEditor) -> PreparedPass`。

FrameContext 至少包含 execution/view 身份、时间、场景只读视图、输出规格、能力快照、资产解析/持久资源请求入口及预算。它不暴露可随意提交的裸队列。

PreparedPass 至少包含：本次 read/write 声明、声明用途/范围、Drawer 配置列表、任务估计、失败/降级策略、侧效果及输出有效性规则。Drawer 配置可以引用逻辑资源；在此时不要求纹理已经物理分配。

Prepare 可以：

1. 根据阴影需求修改资源集合，生成每视图 Drawer 配置。
2. 按输出尺寸请求 GBuffer / history，声明重置或 copy 工作。
3. 根据材质候选集收集图内纹理读取；候选可保守覆盖实际可见集。
4. 禁用无意义的 Pass，选择已支持能力范围内的路径。
5. 给动态节点注册本次读写和顺序约束。

不能：发布依赖未冻结的 GPU 任务；通过请求入口立即销毁旧纹理；在回调中阻塞等待自己的后继任务。资源请求是声明而不是立即分配承诺。

Prepare 产生的图内上传/初始化工作必须在 Freeze 之前声明。Resolve 若发现缺少外部资产，只能选择已声明的 fallback/等待就绪路径，或退出本次候选计划并重新 Prepare；不能无声插入编译器看不到的上传 Pass。

## 5. 多 Pass 准备与集合消费者

基线先按定义顺序串行调用 helper。写入共享 ResourceNode 的权限只有指定提供者；其他 helper 以声明请求表达需求，避免两处同时改集合。

消费者可以持有“读取整个 ResourceNode 集合”的符号声明。Freeze 在所有提供者准备完成后统一展开，因此无需消费者提前知道集合长度。如果消费者必须根据生产者结果创建自己的 Drawer 配置，声明 Prepare 依赖并按该顺序运行；Prepare 依赖是 CPU 准备关系，不自动等同于 GPU 资源边。

冻结前统一检查集合归属、资源可解析性和必需输出。存在循环 Prepare 依赖时失败，不以反复执行 helper 直到“碰巧稳定”作为默认策略。

## 6. Freeze 和变化处理

冻结快照包含资源身份/描述、集合成员、规范化访问、材质依赖版本和 Drawer 配置。读取 dirty 后生成候选版本，成功冻结后确认已处理的版本；期间新变化仍保持待处理，不丢事件。

第一版可以始终编译冻结图。支持计划缓存后，必须比对所有影响计划的输入，而不只比较一个 dirty bool。物理绑定版本、参数内容和拓扑变化分别影响不同缓存。

冻结后发生的游戏或资产更新进入下一次执行快照。资源尚未可用等必需错误可取消未提交计划、重新准备；不允许 Worker 修补共享列表并假定原有同步仍然正确。

## 7. 图分析与物理解析的顺序

图编译先做资源效果验证、裁剪、依赖、生命周期和队列安排；GPUResourceManager 依据存活资源的描述实现物理对象。只有这个顺序才能避免为被裁剪资源分配，并为安全复用提供依据。

物理创建失败不发布半成品 FrameResourceView。已建立但未提交的候选对象可以在 CPU 使用结束后回收；共享池和已发布资源保持有效。改变分辨率或格式的降级需要重新校验计划，不能悄悄返回不兼容资源。

物理映射建立后，后端会把逻辑同步计划落实到具体对象、子资源与队列，并接入导入资源的实际入口状态和外部 completion token。

## 8. BuildTasks 的契约

设计级入口：`BuildTasks(PreparedPass, ResolvedPassContext, TaskBuilder)`。

ResolvedPassContext 提供当前 Pass 允许访问的资源、映射版本、附件、材料实现、场景视图以及同步/排序约束。TaskBuilder 负责绑定执行身份、资源租约和工作组。

Drawer 可进一步剔除物体、分批、排序，实际访问必须是冻结声明的子集。不能把更新后的 Material 最新版本替换进旧任务；若其纹理依赖不同，旧计划不会自动安全。

任务数量可以与 Prepare 估计不同；超预算时通过分块、背压或受控失败处理，不能静默丢 draw。生成零个任务与“已履行写入输出”不同：被读取输出仍须明确 clear/fallback/有效保留，或在 Freeze 前消除该依赖。

## 9. Record / Submit / Completion

CPU 录制可以跨 Pass 并行。GPU 依赖由提交图保证，不能用 Worker 出队或完成顺序替代。一个 attachment 作用域可以由主命令组织、多个绘制分段贡献；不能让每个分段任意重复 clear。

提交前预留资源使用记录、写版本及完成 token；只有实际提交成功后才提交这些记录并发布 producer/last-use。失败的提交不能让后续工作等待永远不会 signal 的 token。历史写入版本只在实际成功提交后成为可选择的 pending producer；消费者必须等待相应 GPU 依赖，或选用明确的已完成旧版本。Present 失败与渲染提交失败不是同一事件，需分别记录。

完成阶段读取 fence/timeline 等驱动状态后，归还命令/descriptor/参数区间，推进资源退休和指标。不能仅因 frameSequence 增加就回收。

## 10. 失败、取消和关停

- **Prepare/Compile 失败**：撤销未发布请求，提供 Pass/Resource/Material 路径诊断。可用的 fallback 必须在产品层明确，不能假定接管后的宿主仍有原始呈现路径。
- **Resolve/BuildTasks/Record 失败**：停止发布新任务，等待已运行 CPU 任务结束，丢弃未提交命令。归还尚无 GPU 使用的候选资源。
- **部分提交后失败**：保留所有可能被 GPU 引用的资源，记录哪些提交成功。等待或按 device-lost 策略隔离，不把整帧按“未执行”释放。
- **宿主已 acquire 但世界图取消**：presentation 根据现行协议 clear/回退并完成帧，不能遗失 acquired image 或等待未提交 fence。
- **关停**：停止新帧与资产发布，取消未提交任务，收拢 CPU 工作，处理 GPU 完成或 device-lost，按依赖逆序释放，最后归还借用宿主对象。

## 11. 必须验证的时序

1. Prepare 添加资源后，所有集合消费者看到同一成员版本。
2. Freeze 后热更新不改变已生成任务的材质或映射。
3. 物理创建中途失败不留下可被 Resolve 查询的半成品版本。
4. Worker 全部完成但 GPU 尚未完成时，仍不能回收物理资源。
5. 部分 submit 失败和 acquire 后取消各自走正确回收/呈现路径。
6. frame slot 复用与 history 内容版本的选择相互独立。
7. 图计划缓存和命令缓存全部关闭时，帧协议仍完整正确。
