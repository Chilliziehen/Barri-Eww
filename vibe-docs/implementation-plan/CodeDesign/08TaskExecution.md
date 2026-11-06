# 08 任务构建、Native 并行录制、提交事实与完成追踪

> 待实施代码计划。命名遵循 [共享契约](../SharedContracts.md)。本章是任务、票据、receipt、调度器、提交器和完成追踪器的唯一代码契约；wire 偏移在 [09](09ForeignFunctionProtocol.md)，呈现与宿主队列接入在 [10](10BackendPresentationMod.md)，逻辑资源和物理绑定定义见 [04](04LogicalResources.md)、[07](07PhysicalResourcesBindings.md)。设计原因见 [执行边界设计思路](../DesignRationale/03ExecutionBoundaryPresentation.md)。

## 1. 实施边界与第一条正确路径

当前 `Native/src/Vulkan/CommandBufferRecorder.cpp` 只有同步、无状态的单流录制入口，`THREADED_RECORDING` 构建配置不等于已有 Worker 队列。第一版在 Core 协调线程构建全部任务，将有界输入同步复制到 Native，Native Worker 并行录制；所有必要录制成功后，由拥有队列访问权的线程显式调用 `submitReadyExecution`。Worker 不运行 shader、不 upcall Java、不直接 queue submit。

第一版所有 graphics/compute/copy 均使用具备所需能力的同一 graphics queue。光源、物体、资源和任务数仍可逐帧变化；单队列不意味着固定图。RayTracing 任务在能力实现前结构化拒绝。每个任务录制一个完整 primary；graphics task 必须引用PreparedPass已冻结的一个完整合法PreparedRenderingScope。一个Shadow Pass可有N个独立image的scope，首版拒绝同Pass多个scope覆盖同一附件范围；GBuffer使用一个完整scope/task。禁止把不同 primary 当成一个 scope 的任意续片；以后支持同附件scope拆分时，须增加后续LOAD、明确范围依赖和内容保留验证，不能只放开task数量。跨Pass和独立阴影视图先提供CPU并行度。

## 2. 文件与依赖清单

以下路径为新增，除第 11 节明确标注的既有文件修改。每个顶层类型独占同名文件。

| 根目录 | 文件 |
| --- | --- |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/` | `RenderTaskKind.java`、`ExecutionState.java`、`RenderTask.java`、`SubmissionBatchDescription.java`、`ExecutionDependency.java`、`RenderTaskBatch.java`、`RenderTaskBuilder.java`、`NativeExecutionTicket.java`、`SubmissionResourceUse.java`、`SubmissionReceipt.java`、`ExecutionProgress.java` |
| `Native/include/BarriEww/Rendering/Execution/` | `RenderTaskKind.hpp`、`ExecutionState.hpp`、`RenderTaskDescription.hpp`、`SubmissionBatchDescription.hpp`、`ExecutionDependency.hpp`、`SubmissionResourceUse.hpp`、`SubmissionReceipt.hpp`、`ExecutionProgress.hpp`、`OwnedFrameExecution.hpp`、`QueuedTask.hpp`、`TaskScheduler.hpp`、`WorkerRecordingContext.hpp`、`RecordedTaskResult.hpp`、`RecordingResourceResolver.hpp`、`FrameRecordingResourceResolver.hpp`、`CommandRecordingAdapter.hpp`、`PendingSubmission.hpp`、`SubmissionCompletionEntry.hpp`、`SubmissionCompletionState.hpp`、`CompletedSubmissionInterval.hpp`、`SubmittedBatchLease.hpp`、`CompletionTracker.hpp`、`SubmissionCoordinator.hpp` |
| `Native/src/Rendering/Execution/` | `OwnedFrameExecution.cpp`、`TaskScheduler.cpp`、`WorkerRecordingContext.cpp`、`FrameRecordingResourceResolver.cpp`、`CommandRecordingAdapter.cpp`、`PendingSubmission.cpp`、`SubmittedBatchLease.cpp`、`CompletionTracker.cpp`、`SubmissionCoordinator.cpp`；其余类型header-only |

Java 包为 `BarriEww.Core.Rendering.Execution`；Native namespace 为 `BarriEww::Rendering::Execution`。`ExecutionIdentity/ResourceHandle/ResourceRange/AccessMode/CompletionToken/RenderingFailure`直接引用 Foundation 权威定义。`FramePlan/PlannedPass/PlannedResourceUse/SynchronizationRequirement`引用图编译定义，不复制另一套图模型。

资源层交接固定为：`std::shared_ptr<const Resources::FrameResourceTable>`是 CPU 租约；表提供 `getExecutionIdentity()`、`getTableIdentifier()`、`resolve(resourceHandle, resourceRange)`及`getBackingLeases()`。`GraphicsResourceManager::recordSubmittedUse(const SubmissionReceipt&) noexcept`在提交成功后执行，容量必须预留；`collectRetired(const CompletionTracker&)`只根据真实使用完成回收。调度层不再次拥有一套物理注册表。

## 3. Core 值类型：完整字段与构造规则

所有 Java 值对象使用显式 `private final` 字段，不用 record。集合在构造时复制为不可变集合；字节不通过可写数组泄露。getter只读对应字段且不复制大块数据，受控字节读取器见09。值对象不拥有 GPU 对象。下表的每个字段均有完整 `get...()`访问器；boolean使用 `is...()`。所有identifier从1开始，索引从0开始，长度不负，checked arithmetic拒绝溢出。

### 3.1 `RenderTaskKind`与`ExecutionState`

`RenderTaskKind`：`GRAPHICS(1)`、`COMPUTE(2)`、`COPY(3)`、`RAY_TRACING(4)`、`UPLOAD(5)`；字段`int m_protocol_value`，`getProtocolValue()`与`fromProtocolValue(int protocolValue)`，未知值失败。UPLOAD属于图TRANSFER域，执行Native已实现的上传计划；枚举值表示类别，不承诺能力可用。

`ExecutionState`：`ACCEPTED(1)`、`WAITING_FOR_RECORDING_DEPENDENCIES(2)`、`RECORDING(3)`、`RECORDED(4)`、`WAITING_FOR_SUBMISSION_DEPENDENCIES(5)`、`PARTIALLY_SUBMITTED(6)`、`SUBMITTED(7)`、`COMPLETED(8)`、`CANCELLED_BEFORE_SUBMIT(9)`、`FAILED_BEFORE_SUBMIT(10)`、`FAILED_AFTER_SUBMIT(11)`、`DEVICE_LOST(12)`、`RETIRED(13)`。同样显式编码，不能用ordinal。Native镜像使用同数值；内部可增加不跨界的细分状态，但输出只能是此枚举。

### 3.2 `RenderTask`

| 字段 | 初值与含义 | 方法 |
| --- | --- | --- |
| `long m_task_identifier` | 构造提供，当前batch集合内唯一 | `getTaskIdentifier()` |
| `long m_pass_identifier` | 必须属于FramePlan活Pass | `getPassIdentifier()` |
| `long m_submission_batch_identifier` | 指定唯一提交批次 | `getSubmissionBatchIdentifier()` |
| `RenderTaskKind m_task_kind` | 非空 | `getTaskKind()` |
| `long m_execution_order_key` | 非负、由Drawer确定的稳定绘制顺序，不用完成时间 | `getExecutionOrderKey()` |
| `long m_rendering_scope_identifier` | graphics>0；纯compute/copy为0 | `getRenderingScopeIdentifier()` |
| `int m_command_stream_index` | 普通task为本批不可变命令流索引；UPLOAD唯一允许-1且不访问流 | `getCommandStreamIndex()` |
| `List<Long> m_upload_identifiers` | UPLOAD非空且各ID唯一；其他kind为空，指向本帧Native UploadPlan | `getUploadIdentifiers()` |
| `List<Integer> m_resource_use_indices` | 指向本批规范化实际候选访问；不能越界 | `getResourceUseIndices()` |
| `List<Long> m_recording_dependency_identifiers` | 同执行中前置CPU录制task，禁止自边和环 | `getRecordingDependencyIdentifiers()` |

构造函数接受以上完整参数，验证局部形状；全局唯一性/归属/拓扑在builder.finish和Native接受点验证。`equals/hashCode`覆盖全部字段。对象生命周期为BuildTasks→同步编码复制→Java释放；不因Java释放撤销Native副本。

### 3.3 `SubmissionBatchDescription`

字段：`long m_submission_batch_identifier`、`long m_pass_identifier`、`int m_stable_order_index`、`List<Long> m_task_identifiers`、`List<Long> m_predecessor_batch_identifiers`、`List<Integer> m_resource_use_indices`。对应getter为`getSubmissionBatchIdentifier/getPassIdentifier/getStableOrderIndex/getTaskIdentifiers/getPredecessorBatchIdentifiers/getResourceUseIndices`。

第一版一个batch对应一个活Pass的一个完整可提交分组，batch内task按orderKey稳定排序；跨batch顺序以FramePlan及显式前驱为准。相同key按taskIdentifier确定，但透明对象必须在Drawer阶段获得正确稳定key。batch实际使用集合是参与命令的资源使用并集，不强制逐对象提交。

### 3.4 `ExecutionDependency`

字段：`NativeExecutionTicket m_predecessor_ticket`、`long m_predecessor_submission_batch_identifier`、`long m_dependent_submission_batch_identifier`。getter逐字段命名。用途是未提交history预留之间的计划依赖，不能用假CompletionToken代替。Core history reservation DAG按拓扑enqueue，引用的前置ticket必须已存在；Native再验证同runtime、前置执行序列小于当前序列、批次存在且无自依赖。若前置失败/取消而未成功提交，依赖批次失败并要求Core取消/重规划；不能永远等待。

### 3.5 `RenderTaskBatch`

字段：`ExecutionIdentity m_execution_identity`、`long m_frame_table_identifier`、`List<RenderTask> m_tasks`、`List<SubmissionBatchDescription> m_submission_batches`、`List<PlannedResourceUse> m_resource_uses`、`List<ExecutionDependency> m_execution_dependencies`、`List<MemorySegment> m_command_streams`、`long m_encoded_byte_count`。getter逐字段提供，streams只能返回只读segment视图，且batch必须保持其owner arena存活。

`close()`只关闭本对象拥有的命令arena并标记关闭；字段另加`Arena m_command_arena`、`boolean m_is_closed=false`。该对象在构建/编码线程使用，不跨Java线程。Native `enqueueFrame`成功或失败返回后均不保留Java输入，故可关闭；Native拒绝前Core仍能选择重建，不得继续改已经finish的batch。`getCommandStreams()`关闭后抛状态错误。不能把`asReadOnly()`当作其他写别名不存在的证明：builder不暴露可写segment、调用方不得保留builder scratch切片。

### 3.6 `SubmissionResourceUse`

字段：`ResourceHandle m_resource_handle`、`ResourceRange m_resource_range`、`AccessMode m_access_mode`、`long m_backing_identifier`、`long m_backing_generation`；全部构造提供、不可变，getter为`getResourceHandle/getResourceRange/getAccessMode/getBackingIdentifier/getBackingGeneration`。

它是Native报告的实际提交事实：logical身份供history登记，backing键供物理层保活。访问可保守覆盖，但必须覆盖真实命令和descriptor可达资源；不能从实际集合删掉隐含上传、索引buffer或附件。一个logical范围分拆到多个backing时输出多条明确记录。

### 3.7 `SubmissionReceipt`

字段：`ExecutionIdentity m_execution_identity`、`long m_receipt_sequence`、`long m_submission_batch_identifier`、`CompletionToken m_completion_token`、`List<SubmissionResourceUse> m_resource_uses`。getter逐字段提供。receiptSequence在runtime内单调增长，不回绕；每个成功driver submit恰好一个receipt，可以覆盖该submit的一个batch，不能由Core自行构造为“成功证明”。

Core以`(runtimeGeneration, receiptSequence)`幂等reconcile。history不得重复增加reader计数或重复发布writer；先校验receipt与ticket身份，再进行业务登记，成功后推进本方cursor。poll可重复返回同一receipt；只有释放ticket才允许Native回收其receipt存储。Native实际保活账本早于对外receipt可见，Core长时间不poll也不会提前释放资源。

### 3.8 `NativeExecutionTicket`与`ExecutionProgress`

`NativeExecutionTicket`字段：`NativeRenderingRuntime m_owner`（引用09的wrapper）、`long m_ticket_token`、`ExecutionIdentity m_execution_identity`、`boolean m_is_released=false`。方法：`getExecutionIdentity()`、`getTokenForOwner(NativeRenderingRuntime owner)`、`isReleased()`、`close()`。跨包wrapper调用getTokenForOwner时验证owner对象身份且未released，不能用package-private方法让另一个包无法访问。close调用releaseExecution，只撤销Java owner租约，不能使Native已提交工作消失；重复close本地幂等。禁止公开任意token构造ticket的便利API。

`ExecutionProgress`字段：`ExecutionIdentity m_execution_identity`、`ExecutionState m_execution_state`、`int m_recorded_task_count`、`int m_terminal_task_count`、`int m_total_task_count`、`List<SubmissionReceipt> m_submission_receipts`、`long m_last_receipt_sequence`、`RenderingFailure m_failure`（可空）、`boolean m_has_unsubmitted_work`、`boolean m_has_pending_device_work`、`PresentationOutcome m_presentation_outcome`（10定义）。对象字段使用`getExecutionIdentity/getExecutionState/getRecordedTaskCount/getTerminalTaskCount/getTotalTaskCount/getSubmissionReceipts/getLastReceiptSequence/getFailure/getPresentationOutcome`；两个boolean精确使用`hasUnsubmittedWork()/hasPendingDeviceWork()`。`isRecordingTerminal()`只由任务终态计数及失败状态判断，`isDeviceComplete()`只在Native明确完成且未device-lost时为true。取消或DEVICE_LOST不能被转换成COMPLETED。wrapper返回截至本次查询已经取得的全部receipt；Core按receiptSequence幂等消费，wire增量cursor只优化运输。

## 4. `RenderTaskBuilder.java`：可写事务到不可变发布

路径为Execution根，单次执行一实例；只由Core协调线程写。字段：`FramePlan m_frame_plan`、`FrameResourceView m_resource_view`、`RenderingLimits m_limits`、`Arena m_command_arena`、预留`ArrayList<RenderTask> m_tasks`、`ArrayList<SubmissionBatchDescription> m_submission_batches`、`ArrayList<MemorySegment> m_command_streams`、`ArrayList<ExecutionDependency> m_execution_dependencies`、`long m_next_task_identifier=1`、`long m_next_batch_identifier=1`、`long m_encoded_byte_count=0`、`boolean m_is_finished=false`、`boolean m_is_closed=false`。首版ArrayList增长只允许在BuildTasks受预算阶段，后续优化可改slab；不把它描述为逐draw零分配实现。

方法与步骤：

| 方法 | 完整行为 |
| --- | --- |
| `RenderTaskBuilder(FramePlan framePlan, FrameResourceView resourceView, RenderingLimits limits)` | 验证同execution且view未关闭；按Prepare估计预留容器；持有view的Java租约直到finish/close。 |
| `long beginSubmissionBatch(long passIdentifier, int stableOrderIndex, List<Long> predecessorBatchIdentifiers)` | 确认活Pass及允许前驱；预留batch ID和可写内部条目，不在此提交。 |
| `long appendTask(long submissionBatchIdentifier, RenderTaskKind taskKind, long executionOrderKey, long renderingScopeIdentifier, MemorySegment completedCommandStream, List<Integer> resourceUseIndices, List<Long> recordingDependencyIdentifiers)` | 检查capacity、stream finish及结构；复制到builder自有arena；检查实际候选访问被该Pass冻结访问覆盖；创建唯一task，拒绝非法scope。失败不向队列发布半任务。 |
| `long appendUploadTask(long submissionBatchIdentifier, long executionOrderKey, List<Long> uploadIdentifiers, List<Integer> resourceUseIndices, List<Long> recordingDependencyIdentifiers)` | 专用UPLOAD task，scope0、streamIndex=-1，无BECS字节；验证UploadPlan标识在本次请求且declaredPassIdentifier匹配，target范围/用途被冻结声明覆盖。普通appendTask拒绝UPLOAD，不能同时带命令和upload。 |
| `void addExecutionDependency(ExecutionDependency dependency)` | 验证同runtime、依赖批次存在、前置ticket未无效；最终DAG在finish再次验证。 |
| `List<SubmissionBatchDescription> getSubmissionBatchDescriptions()` / `List<PlannedResourceUse> getResourceUses()` | finish前返回当前完整批次和规范化使用的不可变复制预览，供所有Drawer构建结束后进行history reservation→真实batch映射；随后只追加ExecutionDependency再finish。若又append task/batch，旧预览不是最终计划，必须重新映射。不能先finish后再补依赖。 |
| `RenderTaskBatch finish()` | 完成batch成员和稳定排序；验证CPU DAG、batch DAG、资源覆盖、输出初始化；生成不可变快照，转移arena ownership；标记finished，不能再次append。 |
| `void close()` | 未finish时释放arena和持有view租约；finish后不关闭已转移arena；重复调用幂等。 |

`appendTask`只检查访问子集，不允许为补贴图创建新ResourceAccess。首次容量超限可以中止候选、回Prepare降级；不得截断commands或默默少画。零task Pass若声明有效写输出，必须有计划内clear/保留语义，否则finish失败。所有大小计算先检查加法、乘法、对齐溢出。

## 5. Native拥有的数据与执行状态

`RenderTaskDescription.hpp`与`SubmissionBatchDescription.hpp`分别使用与Java同义的固定字段及native-owned索引范围；存放在09的`OwnedExecutionInput`连续数组中。`ExecutionDependency.hpp`存`std::shared_ptr<OwnedFrameExecution> m_predecessor_execution`、`uint64_t m_predecessor_submission_batch_identifier/m_dependent_submission_batch_identifier`；不会持Java对象。`SubmissionResourceUse/SubmissionReceipt/ExecutionProgress`是上述值对象的Native镜像：identity和token为Foundation值、列表为vector、Java可空failure为optional、计数用uint32_t、序列用uint64_t，字段/getter语义逐项一致；vector容量在submit前reserve，wire不使用C++内存布局。

### 5.1 `OwnedFrameExecution`

| 字段 | 唯一写者与寿命 |
| --- | --- |
| `uint64_t m_ticket_token`、`ExecutionIdentity m_execution_identity` | runtime接受点写一次；token来自受检表 |
| `std::shared_ptr<const Resources::FrameResourceTable> m_resource_table` | 接受时取得CPU租约；执行、命令及依赖结束后释放 |
| `std::unique_ptr<const Interoperability::OwnedExecutionInput> m_input` | 同步校验复制后转移；只读至CPU工作结束及所需表引用结束 |
| `std::atomic<ExecutionState> m_state=ACCEPTED`、`std::atomic<bool> m_is_cancellation_requested=false` | scheduler/提交线程按状态转移写；release发布 |
| `std::vector<RecordedTaskResult> m_results` | 接受时固定大小；每task只有一个worker写对应slot |
| `std::vector<std::atomic<uint32_t>> m_recording_dependency_counts` | 初始化入度，完成发布后减后继；不得resize |
| `std::atomic<uint32_t> m_terminal_task_count=0`、`m_recorded_task_count=0` | scheduler完成入口原子更新，失败/取消也计终态 |
| `std::vector<SubmissionReceipt> m_receipts` | 容量预留；仅SubmissionCoordinator写，poll在runtime状态锁下复制 |
| `std::vector<ExecutionDependency> m_execution_dependencies` | 接受后不变，前置执行强引用防止ticket提前销毁 |
| `std::optional<CompletionToken> m_associated_presentation_completion`、`std::shared_ptr<PresentationFrameLease> m_associated_presentation_frame` | 10定义的独立尾batch关联；Coordinator写；完成、slot回收和执行退休必须覆盖此真实token，业务receipt列表仍只含世界图 |
| `std::optional<RenderingFailure> m_failure` | 首次失败原子选主后慢路径构造；后续附有界诊断 |
| `std::mutex m_state_mutex`、`std::condition_variable m_state_changed` | 只在批次状态/等待边界使用；不得逐draw获取 |

方法：`void requestCancellation()`设置flag并交scheduler收拢；`void publishTaskResult(uint32_t taskIndex, RecordedTaskResult result)`以release写slot、递增终态并发布后继；`ExecutionProgress makeProgressSnapshot(uint64_t afterReceiptSequence)`在锁内复制一致状态；`bool canRetire(const CompletionTracker& completionTracker) const`要求CPU全部终态、无未消费提交、所有真实token完成、外部owner/依赖引用可释放；`getExecutionIdentity/getResourceTable/getInput`只读返回对应const引用。状态只能CAS/锁内按合法边前进，不能从Submitted跳回未提交取消。

### 5.2 `QueuedTask`与`RecordedTaskResult`

`QueuedTask.hpp`字段仅`shared_ptr<OwnedFrameExecution> m_execution`、`uint32_t m_task_index`；入队前固定，消费后释放。它保活执行而不是存裸Task指针。

`RecordedTaskResult.hpp`字段：`uint64_t m_task_identifier=0`、`VkCommandBuffer m_command_buffer=VK_NULL_HANDLE`、`uint32_t m_worker_index=0`、`uint64_t m_pool_generation=0`、`bool m_is_recorded=false`、`bool m_is_cancelled=false`、`optional<RenderingFailure> m_failure`、`vector<SubmissionResourceUse> m_resource_uses`。command buffer由WorkerRecordingContext拥有，result只持其租约索引；结果析构不直接free池。失败后buffer被reset到可归还状态或标为隔离；只存在成功/取消/失败一种终态。

另持`vector<Bindings::BindingView> m_binding_views`、`vector<Bindings::PipelineLease> m_pipeline_leases`，在录制前按stream上限预留，记录本task实际引用的不可变descriptor和Pipeline租约。不能只留VkDescriptorSet数值；table本身也不拥有所有Worker后来创建的BindingView。录制失败可以释放未提交租约；提交成功必须由下述SubmittedBatchLease保活。

`SubmittedBatchLease.hpp`字段：`CompletionToken m_completion_token`、`shared_ptr<OwnedFrameExecution> m_execution`、`vector<uint32_t> m_task_indices`、`vector<VkCommandBuffer> m_synchronization_command_buffers`、`uint64_t m_coordinator_pool_generation`。构造在submit前预留，成功后绑定真实token；持有execution使result内command/binding/pipeline/table全部继续存活。仅SubmissionCoordinator拥有此对象。`canRetire(const CompletionTracker&)`要求token完成；`retire(TaskScheduler&)`向所属Worker发送池归还请求、归还协调器同步command slots，然后释放execution和token租约。未提交预留不进入此列表；device loss条目转隔离列表，绝不伪造完成后复用。

## 6. `TaskScheduler`：有界、可推进、可关停

字段：`vector<jthread> m_workers`、`vector<unique_ptr<WorkerRecordingContext>> m_recording_contexts`、固定容量`vector<QueuedTask> m_queue_storage`、`size_t m_head_index=0/m_tail_index=0/m_queued_count=0`、`mutex m_queue_mutex`、`condition_variable m_work_available/m_space_available`、`atomic<bool> m_is_stopping=false`、`uint32_t m_queue_capacity`、待发布执行列表`vector<shared_ptr<OwnedFrameExecution>> m_pending_executions`。队列ring slots由mutex保护，初版不宣称lock-free；一次拿一批ready task减少锁频率。

方法：

- `static expected<unique_ptr<TaskScheduler>,RenderingFailure> create(uint32_t workerCount, uint32_t queueCapacity, vector<unique_ptr<WorkerRecordingContext>> recordingContexts)`：调用方先创建全部context/pool和scratch，数量必须等于workerCount且worker index连续；函数取得所有权后再启动线程；任一步失败按逆序退出，不留下半线程池。没有未定义的factory回调或Java upcall。
- `acceptExecution(shared_ptr<OwnedFrameExecution> execution)`：注册CPU DAG；将入度0任务分批加入ready ring。ring满时挂在pending列表，由消费完成主动推进，不在FFM调用中永久等待；总pending内存也受runtime在途预算限制。
- `workerLoop(uint32_t workerIndex, stop_token stopToken)`：条件等待→取ready任务→检查cancel→独占context录制→发布终态。无worker阻塞等待自己的后继；初版禁止worker内派生阻塞任务。
- `completeTask(QueuedTask task, RecordedTaskResult result)`：无论结果成功、失败、取消都调用OwnedFrameExecution的终态发布；失败取消所有依赖该输出的未执行任务；依赖计数只减一次，防double-complete。
- `cancelExecution(shared_ptr<OwnedFrameExecution> execution)`：flag发布；未运行task转换Cancelled，运行task在命令边界或录制结束合作退出，CPU未退场前不得free输入。
- `shutdown()`：禁止接受→取消pending→唤醒→join所有jthread→归还未提交command leases；GPU关联context进入完成后回收路径，不直接destroy pending pool。

伪代码：

```text
workerLoop(workerIndex):
  while dequeueOrStop(task):
    if task.execution.cancelRequested:
      completeTask(task, cancelled)
      continue
    result = context[workerIndex].record(task.execution.input, task.taskIndex,
                                         task.execution.resourceTable)
    if cancelRequested and result.recorded:
      result = recordedAfterCancellationButNotSubmittable(result)
    completeTask(task, result)    // 恰好一次；通知失败也必须发生
```

此伪代码中的`recordedAfterCancellationButNotSubmittable`是结果状态转换步骤，不额外建立未定义类。底层command lease必须返还到所属context，直到没有GPU使用才reset。

## 7. 录制context、资源解析与旧Recorder适配

`WorkerRecordingContext`字段：borrowed`VkDevice m_logical_device`、`uint32_t m_queue_family_index/m_worker_index`、自有`VkCommandPool m_command_pool`、`uint64_t m_pool_generation=1`、预分配`vector<VkCommandBuffer> m_command_buffers`、`vector<uint32_t> m_available_command_indices`、`vector<uint32_t> m_pending_return_indices`、`mutex m_return_queue_mutex`、预留`vector<VkMemoryBarrier> m_memory_barriers`、`vector<VkBufferMemoryBarrier> m_buffer_barriers`、`vector<VkImageMemoryBarrier> m_image_barriers`、`vector<VkRenderingAttachmentInfo> m_color_attachments`、07的`Bindings::BindingContext m_binding_context`。每context只由所属worker录制；归还/退休由队列owner向context发布有界回收索引，不跨线程直接操作同pool。

`expected<void,RenderingFailure> reserveForExecution(uint32_t taskBudget,uint32_t barrierBudget,uint32_t attachmentBudget)`只在受控准备边界扩容，超预算返回BUDGET_EXCEEDED。`RecordedTaskResult record(const OwnedExecutionInput& input,uint32_t taskIndex,const Resources::FrameResourceTable& resourceTable)`取得command slot，构造固定Resolver，录制，记录实际use；失败reset/free该未提交buffer并返回完整错误。`void retireCommands(span<const RecordedTaskResult> completedResults)`验证worker/pool generation与command slot，在无pending GPU使用后入回收队列，Worker收取后实际reset。`expected<void,RenderingFailure> resetPool()`必须所有slot lease归还；`void close()`在join且GPU完成后销毁descriptor分配域和command pool。device loss时不回正常自由列表，统一交runtime隔离清理。

`RecordingResourceResolver.hpp`是内部纯虚接口，无自有GPU对象，生命周期覆盖record调用。方法均const：`resolveBuffer(uint32_t slotIndex)`、`resolveImage(uint32_t slotIndex)`返回`expected<Resources::ResolvedResourceReference,RenderingFailure>`并做kind检查；`resolveImageView(uint32_t slotIndex)`返回`expected<shared_ptr<const Resources::ResourceViewBacking>,RenderingFailure>`；`resolvePipeline(uint32_t slotIndex)`返回`expected<Bindings::PipelineLease,RenderingFailure>`；`resolveBinding(uint32_t slotIndex)`返回`expected<reference_wrapper<const Bindings::BindingPlan>,RenderingFailure>`。`getBarrierBatch(uint32_t slotIndex)`、`getRenderingTemplate(uint32_t slotIndex)`返回`expected<span<const byte>,RenderingFailure>`，切片仅覆盖09已验证的对应完整table record，recording核心解码到scratch，不能返回Java字节。虚调用位于opcode/批次粒度，后续可模板特化；不能每个材质属性字符串查找。

新增同Execution目录`FrameRecordingResourceResolver.hpp/.cpp`为具体实现，字段只有借用`const Resources::FrameResourceTable& m_resource_table`和`const Interoperability::OwnedExecutionInput& m_execution_input`，构造验证execution相同；覆写上述全部方法：先验证slot/table kind和membership，再以固定handle/range调用table.resolve或按binding/pipeline identifier查固定租约；barrier/template切片来自已复制input且范围已校验。对象栈上存在于一次record调用，绝不查全局latest，不拥有GPU对象。

`CommandRecordingAdapter`无长期字段；`recordTask(VkCommandBuffer commandBuffer, const RenderTaskDescription& taskDescription, const OwnedExecutionInput& executionInput, RecordingResourceResolver& resourceResolver, WorkerRecordingContext& recordingContext)`返回`expected<RecordedTaskResult,RenderingFailure>`。先检查用途能力和stream结构、scope合法性，再调用迁移后的录制核心。source stream的validation资格只适用于本次不可变副本和槽表。

旧 `CommandBufferRecorder::record(commandBuffer, streamView, recordingInputs)`保留为legacy adapter；新增以Resolver+scratch为输入的内部核心，旧入口构建兼容Resolver。现有`VulkanBufferTable`等私有owning表不能通过const_cast塞动态物理句柄；新Resolver从FrameResourceTable解析。旧C++注释中的“加载期唯一录制”一并改为legacy使用说明，不能改旧黄金字节。

需要补实现的命令覆盖、binding与常量payload在09逐项定义；不能只因`CommandStreamOpcode`目录已有值就跳过实现。graphics scope结束后方可end command buffer；任何失败不提交半录结果。

UPLOAD分支不进入BECS解释器：Worker按`resourceTable.getUploadPlan().getUpload(uploadIdentifier)`取得07稳定上传项、Native staging lease与target view，核验执行/Pass/范围，录制buffer或buffer-image copy。staging没有Core伪造逻辑handle，作为Native内部实际使用租约随RecordedTaskResult/SubmittedBatchLease保留；目标写仍出现在SubmissionResourceUse。HOST_WRITE在Realize已memcpy/flush到安全独立范围，此task负责该已声明producer的可见性交接，Coordinator按HOST_WRITE源用途生成host→device依赖；没有copy也必须完成合法空/同步primary并经提交receipt确认，Realize不能暗中submit。上传staging租约字段为`vector<Resources::BackingLease> m_internal_resource_leases`，由RecordedTaskResult持有，容量按UploadPlan预留。

## 8. `CompletionTracker`与fence-backed token

`PendingSubmission.hpp`是内部move-only预留：`uint64_t m_submission_sequence`、`VkFence m_fence`、`uint32_t m_ledger_slot`、`bool m_is_committed=false`。构造只有tracker可调用，析构不能偷偷把未signal fence标complete。预留编号可以留下空洞，不能回绕或把空洞作为可等待token发布。

`CompletionTracker`字段：borrowed`VkDevice m_logical_device`、`uint64_t m_device_generation`、`uint32_t m_queue_identifier=1`、`uint64_t m_next_submission_sequence=1`、预分配`vector<SubmissionCompletionEntry> m_entries`、`vector<uint32_t> m_available_entry_indices`、`bool m_is_device_lost=false`。`SubmissionCompletionEntry`在同名独立头文件定义：`uint64_t m_submission_sequence=0`、`VkFence m_fence=VK_NULL_HANDLE`、`SubmissionCompletionState m_state=ABANDONED`、`uint32_t m_reference_count=0`、`VkResult m_last_result=VK_SUCCESS`；状态枚举在独立`SubmissionCompletionState.hpp`，值`RESERVED/ACCEPTED/COMPLETE/ABANDONED/QUARANTINED`。所有写入均由queue owner线程执行，poll输出在runtime锁下快照。

| 方法 | 契约 |
| --- | --- |
| `reserveSubmission()` | 返回`expected<PendingSubmission,RenderingFailure>`；提前分配账本、取得unsignaled fence与序列，尚无CompletionToken。 |
| `commitSubmission(PendingSubmission& pendingSubmission) noexcept` | 只在vkQueueSubmit成功后执行；设置ACCEPTED并返回CompletionToken。不得分配、失败或调用driver。 |
| `abandonSubmission(PendingSubmission& pendingSubmission) noexcept` | 未提交失败归还预留，未signal fence不可被后继等待；允许reset/reuse，因为从未pending。 |
| `pollCompleted()` | 查询ACCEPTED fence；SUCCESS→COMPLETE；NOT_READY保持；DEVICE_LOST隔离；其他错误返回结构化失败。 |
| `isComplete(const CompletionToken& completionToken) const noexcept` | 验证设备/队列/accepted序列，只有COMPLETE为true；缺失或隔离token不能成功。 |
| `waitForCompletion(const CompletionToken& completionToken, uint64_t timeoutNanoseconds)` | 返回`expected<bool,RenderingFailure>`；false表示timeout；只能queue owner慢路径，不允许worker等待后继。 |
| `retainToken/releaseToken(const CompletionToken& completionToken)` | 资源/执行/缓存账本保留已完成事实；最后引用释放且complete后才复用fence/slot；同序列不会复用。 |
| `markDeviceLost() noexcept` | 把未完成accepted条目隔离，不伪造COMPLETE。 |

不要用`lastCompletedSequence>=token.sequence`草率覆盖ABANDONED或未知token。可以优化同队列完成前缀，但必须先验证该token实际被接受且该队列顺序成立。多个队列将来各有序列与timeline能力路径，本版拒绝queueIdentifier!=1的自有提交。

已完成token在fence复用后仍能查询。新增`CompletedSubmissionInterval.hpp`（同Execution目录）字段`uint64_t m_first_submission_sequence/m_last_submission_sequence`，只表示该闭区间内每个序列均实际accepted且complete；Tracker新增`vector<CompletedSubmissionInterval> m_completed_intervals`，owner写、预留容量。在回收entry前把完成序列插入并与相邻无空洞区间合并；abandoned/未知序列绝不夹在区间中。`isComplete`先查live entry，再查该有序区间表，不因fence slot重用丢事实。reserveSubmission提前保留最坏新增区间容量，区间预算耗尽在driver前拒绝新工作或要求安全重建runtime，不能在driver成功后分配失败。序列通常连续因此合并成少量区间；故障导致的空洞也有明确有界成本。

## 9. `SubmissionCoordinator`：唯一提交权威

字段：borrowed`VkQueue m_graphics_queue/m_present_queue`、`thread::id m_owner_thread`、`CompletionTracker& m_completion_tracker`、`Resources::GraphicsResourceManager& m_resource_manager`、10定义的`PresentationSession* m_presentation_session`（可空）、预留command buffer及wait/signal数组、`uint64_t m_next_receipt_sequence=1`、`bool m_is_accepting_submissions=true`。不设一个假装覆盖Minecraft的后台queue mutex：真正约束是只在宿主允许的render线程窗口提交。离屏runtime也固定owner线程。

另有owner-thread专属`VkCommandPool m_synchronization_command_pool`、预留`vector<VkCommandBuffer> m_synchronization_command_buffers`、`vector<SubmittedBatchLease> m_submitted_batch_leases`及池slot/代际数组。它们用于本次提交时才可确定的外部状态和跨帧同步。Worker primary结束后不能在其内部插入barrier；协调器为每个必要task边界录制独立完整同步primary，按`pre-barrier primary → task primary → post-barrier primary`放入同次submit。首版同Pass scope不覆盖同一附件范围；以后支持连续scope时仍需合法LOAD与同步，不能仅以同queue自然排序代替内存依赖。协调器scratch在接受/预提交阶段reserve，录制循环不扩容。

方法：`submitReadyExecution(shared_ptr<OwnedFrameExecution> execution, optional<shared_ptr<PresentationFrameLease>> presentationFrame)`、`submitFallbackPresentation(shared_ptr<PresentationFrameLease> presentationFrame, RenderingFailure cause)`、`pollCompletion()`、`stopAccepting()`、`drain(uint64_t timeoutNanoseconds)`；后两者不销毁borrowed设备。Native边界把受检frame token解析为10的PresentationFrameLease，不直接持Java PresentationFrameToken。PresentationSession只能向协调器贡献独立尾批次命令、acquire waits和present动作，不能独立vkQueueSubmit；尾批次资源表/receipt及世界ticket关联规则见10第5节。

提交前：所有必需CPU task成功；依赖前批已accepted；导入状态/跨帧RAW/WAR/WAW针对本次真实backing实例化；frame lease及binding/pipeline有效；预留receipt、资源账本、tracker和命令数组容量。未提交history计划依赖先查前置execution的批次receipt，不能虚构future GPU token。

精确资源接口使用07：`prepareSubmissionSynchronization(const FrameResourceTable&,const SubmissionBatchDescription&,span<const SubmissionResourceUse> actualResourceUses,span<const CompletionToken> resolvedDependencies)`返回本批`ResourceSynchronizationInstance`；按其pre/post记录协调器同步primary；紧邻driver前调用`validateSubmissionStates(const ResourceSynchronizationInstance&)`复核accepted-source revision。事实变化且只影响外部边界时重新实例化同步primary，不改FrameResourceTable；若与已录task内部假设或queue contract不兼容，拒绝并重新realize/record。driver成功后`commitSubmittedStates(const ResourceSynchronizationInstance&,const CompletionToken&) noexcept`与`recordSubmittedUse(receipt)`一起执行，之后才发布receipt。表在BuildTasks之前产生，不会凭空知道batchIdentifier→task边界，因此这里必须传完整batch description和实际uses，不能仅凭裸ID查表。

```text
submitReadyExecution(execution, presentationFrame):
  assertOwnerThreadAndHostQueueWindow()
  validateAllRecordedResultsAndDependencyClosure()
  for batch in stableSubmissionOrder:
    if cancellation or prerequisite failed:
      cancelRemainingUnsubmittedBatches()
      break
    resolveRealPredecessorReceiptsAndExternalStates(batch)
    reserve receipt + physical-use ledger + PendingSubmission
    attach barriers and optional presentation tail to legal complete primaries
    result = vkQueueSubmit(graphicsQueue, submitInformation, pending.fence)
    if result != SUCCESS:
      abandon unaccepted reservation; retain previous accepted receipts
      enter failure or device-lost state; break
    token = completionTracker.commitSubmission(pending)
    receipt = fillPreallocatedReceipt(actualUses, token, nextReceiptSequence)
    resourceManager.commitSubmittedStates(synchronizationInstance, token)
    resourceManager.recordSubmittedUse(receipt)  // noexcept，容量已预留
    publishReceiptAndStateRelease(receipt)       // 之后Core才能看到
  if presentation tail was accepted:
    presentOutcome = performPresentOnce()        // 与submit结果分开
  else if presentationFrame was acquired:
    consumeByDefinedFallbackOrTerminalRecovery()
```

以上步骤是一个Native状态事务：对外receipt可见前tracker和物理使用账本都已提交；driver成功之后任何内存分配失败都不能让系统“忘记”GPU工作。因此所有可能失败的reserve必须在driver之前完成。receipt中实际访问由Recorder/绑定解析计算并与声明校验，不信任Java谎报的“实际使用集合”。

若多batch前几批已成功、后批失败：成功token照常保活；未成功history writer不发布；输出部分有效性由业务策略判定，不把整帧失败解释为无GPU工作。Present失败只改变PresentationOutcome，不删除世界提交receipt。

## 10. 取消、卸载和对象退休的完整顺序

1. Core取消标记后调用09 cancel接口；Native标记execution，不阻塞等待GPU。
2. Scheduler停止该执行的新task发布；运行task结束后给终态；未提交command leases归还。
3. SubmissionCoordinator不再提交取消后的batch；已accepted不可能撤销。
4. acquire已发生时必须消费对应PresentationFrameToken，采取clear fallback或设备丢失的终端处置；不得再等reset但永未submit的fence。
5. Runtime停止新帧→join CPU→poll/wait GPU或进入device-lost隔离→释放executions/frame tables/cache→销毁自有pools→最后解除borrowed device lease。
6. Java close ticket/frame view只减少外部owner，不直接销毁Native使用中的对象。代码模块与library Arena要等runtime完成关停；不得在Worker仍执行函数时卸载shared library。

## 11. 必须修改的现有入口

| 现有路径 | 修改任务与兼容界限 |
| --- | --- |
| `Native/include/BarriEww/Vulkan/CommandBufferRecorder.hpp`及`Native/src/Vulkan/CommandBufferRecorder.cpp` | 分离legacy adapter与Resolver核心；替换每barrier/per-scope临时vector为context scratch；失败reset；检测完整scope；入口依能力使用core/KHR dynamic rendering，详10。 |
| `Native/include/BarriEww/Vulkan/CommandBufferRecordingInputs.hpp` | 保留旧表输入；新动态输入另用Resolver，不原位改变既有表拥有关系。 |
| `Native/src/Vulkan/VulkanFrameLoop.cpp` | 保留legacy测试路径；修复提交失败后的未signal fence/取消入口作为独立行为增量；目标runtime不用它建立第二套completion authority。 |
| `Native/src/Vulkan/VulkanPresentationRuntime.cpp` | 接入共享SubmissionCoordinator、拆分accepted与present事实、完整检查wait/reset；旧Version1适配保留既有wire，详10。 |
| `Core/.../CommandStreamWriter.java`及`CommandStreamModuleWriter.java` | 包/字段迁移，保留黄金格式；新增任务编码走09新writer；不得把静态module ArrayList拼装当录制热路径。 |

## 12. 测试、失败注入与任务验收

新增Java测试位于`Core/src/test/java/BarriEww/Core/Rendering/Execution/`：`RenderTaskBuilderTests`、`SubmissionReceiptTests`、`ExecutionProgressTests`。覆盖访问超集拒绝、orderKey稳定、CPU/batch环、容量溢出、finish/close所有权、部分提交receipt重复reconcile及已关闭ticket。

新增Native测试`Native/tests/Rendering/Execution/`：`TaskSchedulerTests.cpp`、`WorkerRecordingContextTests.cpp`、`CommandRecordingAdapterTests.cpp`、`SubmissionCoordinatorTests.cpp`、`CompletionTrackerTests.cpp`。注入点包括第N个录制失败、queue满、取消与完成竞态、下游依赖失败、driver submit失败、present失败、fence timeout/device-lost、receipt容量不足。随机Worker完成顺序不得改变透明提交；队列容量1仍能推进；失败/取消总能唤醒等待执行终态的协调器。

实际Vulkan测试同时验证：无命令缓存动态两帧；旧view在新view发布后仍存活；partial submit后资源不早退；同Shadow Pass的多个独立scope正确、首版拒绝重复覆盖同attachment范围；关闭Java输入Arena后Native副本仍能完成；禁止背景线程并发碰宿主queue。回归保留现有`CommandBufferRecorderTests.cpp`、`VulkanFrameLoopFailureTests.cpp`和presentation边界测试。
