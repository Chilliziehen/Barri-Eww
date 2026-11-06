# 03 · 帧协调、扩展注册与失败收拢

> 待实施；Java25。Prepare/BuildTasks在Core协调线程，Native Worker仅消费复制的数据；GPU提交必须显式通过宿主安全窗口。相关权威：[01模型](01GraphModel.md)、[02编译](02GraphCompiler.md)、[04资源](04LogicalResources.md)、[06历史](06PersistentHistory.md)、[08执行](08TaskExecution.md)、[09协议](09ForeignFunctionProtocol.md)。

## 1. 包、文件与所有权规则

本章新增Java完整根为`Core/src/main/java/BarriEww/Core/Rendering/`。下面每个类/接口/enum均在所示子目录独立同名文件；不使用record或一个源文件塞入多个辅助类型。所有m_字段使用完整snake_case，参数/方法完整camelCase。nullable字段的阶段边界必须在方法前置校验，不能靠随处null判断掩盖状态机。

协调线程在standalone中是render线程，在Mod中是Minecraft允许的render生命周期线程。所有context/editor/helper注册与状态转换在此线程执行；后台资产加载只发布候选，直到下一beginFrame被捕获。Native worker既不访问Minecraft对象，也不反向调用任意Java helper。

## 2. Extensions 扩展契约

### 2.1 接口（无实例状态）

完整路径`Core/src/main/java/BarriEww/Core/Rendering/Extensions/PassExecutionHelper.java`：

```java
public interface PassExecutionHelper {
    PreparedPass prepare(FrameContext frameContext,
        RenderingDescriptionEditor renderingDescriptionEditor)
        throws RenderingOperationException;
    void buildTasks(PreparedPass preparedPass,
        ResolvedPassContext resolvedPassContext, RenderTaskBuilder renderTaskBuilder)
        throws RenderingOperationException;
}
```

prepare可按当前光源/尺寸/材质编辑本Pass声明、资源集合、Drawer配置和history请求；不能物理分配、submit、阻塞等待后继。返回结果必须来自传入editor.finish，pass/transaction必须匹配。所有可追踪资源需求在这里可见。buildTasks只读固定资源视图和快照，可遍历/剔除/排序/分批，任务数可以变化但访问不得扩大；没有满足条件的实现要返回明确失败或已在Prepare声明的fallback。

完整路径`.../Extensions/PreparedDrawerConfiguration.java`：

```java
public interface PreparedDrawerConfiguration {
    String getDrawerTypeIdentifier();
    long getImplementationRevision();
    void validateImmutableSnapshot() throws GraphValidationException;
}
```

实现必须final且字段/集合防御复制；同一配置不得被后续prepare写入。具体Shadow/GeometryBuffer/Lighting/TemporalAntiAliasing配置由场景章逐字段定义。这个检查是受信任Java扩展契约，不能宣称能沙箱验证任意恶意Java代码。图文件只存类型/schema/数据；不反序列化任意闭包。

完整路径`.../Extensions/PassExecutionHelperFactory.java`：

```java
public interface PassExecutionHelperFactory {
    PassExecutionHelper create(HelperReference helperReference)
        throws GraphValidationException;
}
```

create由协调线程在acquire注册lease时调用；检查reference schema与配置字节，返回本执行独享实例（首版不共享有状态helper）。工厂不得发布GPU工作；构造失败无注册引用泄漏。不同execution实例可使用同实现版本，不能互相共享可变Drawer数组。

### 2.2 HelperRegistration.java

完整路径`.../Extensions/HelperRegistration.java`，final，包内构造：

```java
HelperRegistration(String typeIdentifier, long implementationRevision,
    int configurationSchemaVersion, PassExecutionHelperFactory helperFactory);
```

字段：final `String m_type_identifier`、`long m_implementation_revision`、`int m_configuration_schema_version`、`PassExecutionHelperFactory m_helper_factory`；协调线程状态`int m_active_lease_count=0`、`boolean m_is_retiring=false`。ID非空，revision/schema>0；factory强引用保证其代码/ClassLoader在CPU调用期间存活。包内getter `getTypeIdentifier/getImplementationRevision/getConfigurationSchemaVersion/getHelperFactory/getActiveLeaseCount/isRetiring`；包内`void retain()` checked+1，`void release()`要求>0后减，`void markRetiring()`只置true。无GPU资源所有权。

### 2.3 HelperRegistrationLease.java

完整路径`.../Extensions/HelperRegistrationLease.java`，final implements AutoCloseable。

字段final `PassExecutionHelperRegistry m_owner`、`HelperRegistration m_registration`、`PassExecutionHelper m_helper`；`boolean m_is_closed=false`。包内构造接受前三参数；先create完整helper再retain，失败不留半lease。公开`getHelper():PassExecutionHelper`、`getTypeIdentifier():String`、`getImplementationRevision():long`、`isClosed():boolean`；closed后前三方法失败。

`public void close()`要求owner线程，幂等；先标closed再调用registry.releaseRegistration，确保异常路径不会重复减计数。helper无默认close钩子，构建期临时资源由FrameContext受控管理；若扩展自身实现AutoCloseable，不隐式越权关闭其GPU对象。

### 2.4 PassExecutionHelperRegistry.java

完整路径`.../Extensions/PassExecutionHelperRegistry.java`，final implements AutoCloseable。

字段final `Thread m_owner_thread=Thread.currentThread()`、`int m_maximum_registration_count`（构造正数）；`Map<String,NavigableMap<Long,HelperRegistration>> m_registrations=new HashMap<>()`；`boolean m_is_closed=false`。构造`public PassExecutionHelperRegistry(int maximumRegistrationCount)`。

```java
public void register(String typeIdentifier, long implementationRevision,
    int configurationSchemaVersion, PassExecutionHelperFactory helperFactory)
    throws GraphValidationException;
public HelperRegistrationLease acquire(HelperReference helperReference)
    throws GraphValidationException;
public void retire(String typeIdentifier, long implementationRevision)
    throws GraphValidationException;
public void close();
```

register先校验完整key、schema、预算，创建registration，再一次put；同key重复拒绝，即使factory相同也不替换旧实现。热更新是新revision。acquire精确key查找，retiring/缺失/不同schema失败；copy配置传factory，构造成功后retain并返回lease。不得退回最新或最近版本。retire拒绝未来acquire；leaseCount=0立即移除registration，否则等待最后lease.close；只删除Java注册引用，不销毁Native pipeline。close拒绝新注册/acquire，标全部retiring，活lease继续有效；直到active全部0才允许owner卸载ClassLoader。

复杂度register/acquire O(log V)，V为同类型版本数；总数硬限额。注册在控制边界，不在逐draw查找。测试必须覆盖reload旧执行仍调用旧helper，factory抛错引用计数不增加，duplicate key拒绝，close后活lease仍可结束。

## 3. Execution 中的公共上下文

### 3.1 FrameContext.java

完整路径`.../Execution/FrameContext.java`，final，包内构造由FrameCoordinator创建：

```java
FrameContext(FrameExecution frameExecution, long passIdentifier,
    LogicalResourceRegistry resourceRegistry, ResourceRequestBuilder resourceRequestBuilder,
    MaterialSystem materialSystem, PersistentResourceManager persistentResourceManager,
    DeviceCapabilities deviceCapabilities, RenderingLimits renderingLimits);
```

字段全部private final且对应参数名：`m_frame_execution/m_pass_identifier/m_resource_registry/m_resource_request_builder/m_material_system/m_persistent_resource_manager/m_device_capabilities/m_rendering_limits`。全部借用本执行owner，不能独立close。只有Prepare阶段可调用可变服务；错线程/错阶段抛GraphValidationException。

公开getter完整集：`getExecutionIdentity():ExecutionIdentity`、`getSceneSnapshot():SceneSnapshot`、`getDeviceCapabilities():DeviceCapabilities`、`getRenderingLimits():RenderingLimits`、`getResourceRegistry():LogicalResourceRegistry`、`getResourceRequestBuilder():ResourceRequestBuilder`、`getMaterialSystem():MaterialSystem`、`getPersistentResourceManager():PersistentResourceManager`、`getCancellationToken():CancellationToken`、`getPassIdentifier():long`、`getUploadPassIdentifier():long`。身份/场景/取消/上传Pass身份从m_frame_execution固定Definition取值，不能访问全局latest；uploadId=0时任何新增上传显式失败，不能猜叫作uploads的节点。

```java
public ResourceHandle createLogicalResource(ResourceDescription resourceDescription,
    List<ResourceHandle> dependencies, List<ResourceRange> initialContentRanges)
    throws GraphValidationException;
public void replaceLogicalResourceDescription(ResourceHandle resourceHandle,
    ResourceDescription resourceDescription, List<ResourceHandle> dependencies,
    List<ResourceRange> initialContentRanges) throws GraphValidationException;
public HistoryLease acquireHistory(PersistentResourceKey historyKey,
    ImageResourceDescription resourceDescription, HistoryMetadata currentMetadata,
    HistoryInvalidationReason invalidationReason) throws GraphValidationException;
public HistoryLeaseGroup acquireHistoryGroup(List<HistoryRequest> historyRequests)
    throws GraphValidationException;
```

createLogicalResource只允许本Pass图临时资源`ResourceOwnership.TRANSIENT`；资产/持久/borrowed由各自owner API创建。图资源providerIdentifier固定等于当前passIdentifier，helper配置中的provider若存在必须相等，不能另外发一份未协调的provider身份。先预留执行created-ledger容量→registry.beginEdit(passIdentifier)→create→把新handle/provider记入ledger→commit→返回。commit失败移出未发布ledger项并close事务；已经发行identity不回退。禁止helper绕过此方法直接registry.create，否则协调器无法收拢孤儿资源。getResourceRegistry在helper仅用于已发布控制状态查询/canonicalize；写操作通过此包装方法。

replaceLogicalResourceDescription确认provider属于当前Pass且handle exact；使用短事务replaceDescription/commit；只能改变逻辑描述，保留旧snapshot；失败不发布部分描述。其成功发布是控制状态变化，即使后续本帧失败也不承诺回滚它。next Prepare必须按新状态重新验证。

acquireHistory先预留执行history-ledger槽→manager.acquireHistory(key,executionIdentity,description,metadata,reason)→登记返回lease（此时不能再发生容器扩容）→返回。若acquire失败manager原子回滚；若后来Prepare失败，协调器对ledger全部cancelUnsubmittedUses。helper不可直接manager.acquire后忘记登记。

acquireHistoryGroup同样先预留group ledger，再调用`manager.acquireHistoryGroup(executionIdentity, historyRequests)`，一次登记完整HistoryLeaseGroup。请求至少含两个不同HistoryRole，逐项身份/描述/metadata兼容由06验证；不能循环调用公开single acquire拼成组。返回group后通过`getLease(HistoryRole)`取成员reference；成员不重复加入single ledger。receipt/bind/cancel调用manager的group重载，使color/depth同一production epoch发布；单成员提交入口拒绝绕过group owner。失败前没有ledger项，成功后的任何Prepare/BuildTasks失败都能由统一group ledger收拢。

### 3.2 ResolvedPassContext.java

完整路径`.../Execution/ResolvedPassContext.java`，final。

构造`public ResolvedPassContext(ExecutionIdentity executionIdentity, PlannedPass plannedPass, FrameResourceView frameResourceView, SceneSnapshot sceneSnapshot, CancellationToken cancellationToken)`；五个private final字段依次`m_execution_identity/m_planned_pass/m_frame_resource_view/m_scene_snapshot/m_cancellation_token`。getter完整为`getExecutionIdentity/getPlannedPass/getFrameResourceView/getSceneSnapshot/getCancellationToken`。构造验证plan/pass/view/execution一致，资源view未closed。

没有registry、可变asset、“latest”、queue或提交接口。BuildTasks只用frameResourceView.resolve/getResolvedMaterial(selectionIdentifier)，需要的MaterialSelectionSnapshot来自plannedPass.getPreparedPass。wrapper是借用context，关闭由FrameExecution管理；用户不得保存到下一次执行。

## 4. Core 状态和值类型

### 4.1 FrameStage.java 与 FrameAdvanceStatus.java

完整路径分别`.../Execution/FrameStage.java`与`FrameAdvanceStatus.java`。

FrameStage全部值：`CREATED, PREPARING, FROZEN, PLANNED, RESOLVED, BUILDING_TASKS, WAITING_FOR_ENQUEUE_DEPENDENCIES, RECORDING, READY_TO_SUBMIT, WAITING_FOR_SUBMISSION_DEPENDENCIES, SUBMITTED, COMPLETED, CANCELLING_BEFORE_SUBMIT, FAILED_AFTER_SUBMIT, RETIRED, DEVICE_ISOLATED`。这是Core工作状态，与Native ExecutionState一一映射的部分必须显式switch；不能用ordinal映射。

FrameAdvanceStatus：`PROGRESSED, WAITING, COMPLETE, CANCELLED, FAILED, DEVICE_LOST`。WAITING是正常非阻塞结果，不靠异常轮询。COMPLETE仅正常成功结果，device-lost从不转换为COMPLETE。

### 4.2 FrameAdvanceResult.java

完整路径`.../Execution/FrameAdvanceResult.java`。

字段final `ExecutionIdentity m_execution_identity`、`FrameAdvanceStatus m_status`、`FrameStage m_stage`、`RenderingFailure m_failure`（仅失败/取消/deviceLost可非空）、`ExecutionProgress m_native_progress`（未enqueue前null）。构造`public FrameAdvanceResult(ExecutionIdentity executionIdentity, FrameAdvanceStatus status, FrameStage stage, RenderingFailure failure, ExecutionProgress nativeProgress)`；getter `getExecutionIdentity/getStatus/getStage/getFailure/getNativeProgress`，后两者返回Optional。构造验证失败状态带failure、native identity一致。无资源所有权。

### 4.3 GraphPreparationBaseline.java

完整路径`.../Execution/GraphPreparationBaseline.java`。

字段final `long m_graph_identifier/m_definition_revision`、`List<ResourceNode> m_resource_nodes`；构造`public GraphPreparationBaseline(long graphIdentifier,long definitionRevision,List<ResourceNode> resourceNodes)`；getter `getGraphIdentifier/getDefinitionRevision/getResourceNodes`。协调器每graph保存最后一次**Compile成功后**确认的动态ResourceNode集合；它与GraphDefinition结构revision分开。

helper不维护私有light→handle map；使用editor.readResourceNode按稳定key复用。新Definition到来时按节点ID+provider匹配保留对应基线；删除/更换provider节点不会继承旧集合。

### 4.4 FrameExecution.java

完整路径`.../Execution/FrameExecution.java`，final；构造包内由FrameCoordinator完成后转移输入scene的本执行所有权。对外仅暴露identity/stage/lastresult；全部其他变更由同包协调器方法完成。字段如下（状态字段可以package-private供coordinator协作，不向扩展公开）。

| 字段 | 类型 / 初值 | 寿命与写者 |
| --- | --- | --- |
| m_owner | final FrameCoordinator / 构造传入 | 归属校验，退休只读对象仍能受限申请replacement |
| m_execution_identity | final ExecutionIdentity / 新身份 | 全执行 |
| m_graph_definition | final GraphDefinition / begin输入 | immutable借用 |
| m_scene_snapshot | final SceneSnapshot / 成功begin后持有 | 保持间接AssetSnapshot直到执行收拢 |
| m_device_capabilities | final DeviceCapabilities / begin输入 | 设备代际固定 |
| m_cancellation_token | final CancellationToken / new | 本执行，不能reset |
| m_stage | FrameStage / CREATED | 协调线程唯一写者 |
| m_helper_leases | LinkedHashMap<Long,HelperRegistrationLease> / 空 | 每pass固定实现版本 |
| m_history_leases | ArrayList<HistoryLease> / 空 | acquire到receipt/cancel/完成 |
| m_history_lease_groups | ArrayList<HistoryLeaseGroup> / 空 | 成组acquire到receipt/cancel/完成；成员不重复登记single表 |
| m_reservation_to_submission_batches | Map<Long,List<Long>> / Map.of() | BuildTasks完成后一次复制并发布，覆盖本执行每reservation的全部实际batch |
| m_are_history_batches_bound | boolean / false | 映射完成一次置true，WAITING恢复不重复bind |
| m_created_resource_providers | LinkedHashMap<ResourceHandle,Long> / 空 | 本执行create ledger |
| m_resource_request_builder | ResourceRequestBuilder / 构造(execution,limits) | Prepare收集至finish/close |
| m_preparation_transaction | GraphPreparationTransaction / null | PREPARING到Freeze/abort |
| m_logical_resource_snapshot | LogicalResourceSnapshot / null | Freeze后到Java收拢 |
| m_frozen_graph | FrozenGraph / null | Freeze后固定 |
| m_frame_plan | FramePlan / null | Compile后固定 |
| m_resource_request_batch | ResourceRequestBatch / null | finish后到同步realize返回 |
| m_frame_resource_view | FrameResourceView / null | realize成功到关闭本方owner |
| m_task_builder / m_task_batch | RenderTaskBuilder / RenderTaskBatch，null | BuildTasks→同步enqueue返回；各有明确arena owner |
| m_execution_ticket | NativeExecutionTicket / null | enqueue成功到终态及receipt登记结束 |
| m_presentation_frame_token | PresentationFrameToken / null | submitReady时关联；必须消费或终端处置 |
| m_last_applied_receipt_sequence | long / 0 | Core业务reconcile cursor，不是Native解析cursor |
| m_received_receipts | LinkedHashMap<Long,SubmissionReceipt> / 空 | 保留真实receipt直到终态history完成登记 |
| m_last_progress | ExecutionProgress / null | 最近Native查询；不自造成功 |
| m_failure | RenderingFailure / null | 保留首要失败，后续cleanup失败附上下文 |
| m_replan_attempt_count | final int / 消费的预留值，普通新帧0 | 同帧重规划链受限，重新Prepare用新的ExecutionIdentity |
| m_has_reserved_replacement | boolean / false | replacement预留成功后一次置true，避免从同一旧对象无限分叉绕过次数上限 |
| m_has_confirmed_baseline | boolean / false | Compile后一次发布 |
| m_are_unsubmitted_history_uses_cancelled | boolean / false | 防重复收拢 |
| m_are_java_owners_released | boolean / false | 资源/票据wrapper只close一次 |

包内构造`FrameExecution(FrameCoordinator owner,ExecutionIdentity executionIdentity,GraphDefinition graphDefinition,SceneSnapshot sceneSnapshot,DeviceCapabilities deviceCapabilities,RenderingLimits renderingLimits,int replanAttemptCount)`验证全部后初始化；公开`getExecutionIdentity():ExecutionIdentity`、`getStage():FrameStage`、`getFailure():Optional<RenderingFailure>`。取消通过coordinator.requestCancellation，不让调用者改stage。AssetSnapshot/MaterialSelectionSnapshot具体释放规则归05：selection只是借scene所持AssetSnapshot，不对每selection重复close。

### 4.5 FrameReservation.java

完整路径`.../Execution/FrameReservation.java`，package-private final，只用于Scene捕获前的预算/身份预留。字段private final `ExecutionIdentity m_execution_identity`、`GraphDefinition m_graph_definition`、`int m_replan_attempt_count`；包内构造`FrameReservation(ExecutionIdentity executionIdentity, GraphDefinition graphDefinition, int replanAttemptCount)`检查图ID/revision一致、attempt非负；getter `getExecutionIdentity/getGraphDefinition/getReplanAttemptCount`返回对应类型。无Scene/Asset/GPU所有权。协调器将它从reserved map移入FrameExecution时消费，cancel只删除map项，不回退issued identity。

## 5. 可测试的 runtime 适配边界

### 5.1 FrameRuntimeGateway.java（接口，无状态）

完整路径`.../Execution/FrameRuntimeGateway.java`，生产方法严格等价于09，不改变Native唯一提交owner：

```java
public interface FrameRuntimeGateway {
    FrameResourceView realizeFrame(FramePlan framePlan, ResourceRequestBatch resourceRequests)
        throws NativeRenderingException;
    NativeExecutionTicket enqueueFrame(FrameResourceView resourceView, RenderTaskBatch taskBatch)
        throws NativeRenderingException;
    ExecutionProgress pollExecution(NativeExecutionTicket executionTicket)
        throws NativeRenderingException;
    ExecutionProgress submitReadyExecution(NativeExecutionTicket executionTicket,
        PresentationFrameToken presentationFrameToken) throws NativeRenderingException;
    void cancelExecution(NativeExecutionTicket executionTicket) throws NativeRenderingException;
    PresentationOutcome completePresentationFallback(PresentationFrameToken presentationFrameToken)
        throws NativeRenderingException;
    void releaseLogicalResources(List<ResourceHandle> resourceHandles)
        throws NativeRenderingException;
    void releaseResourceVersions(List<ResourceVersionReference> resourceVersions)
        throws NativeRenderingException;
    boolean drain(long timeoutNanoseconds) throws NativeRenderingException;
}
```

gateway不拥有device。测试fake只验证Core状态和调用次序，不能算GPU结果验收。`NativeRenderingException`及Presentation类型使用09/10权威定义，不能另造同名类。

### 5.2 NativeFrameRuntimeGateway.java

完整路径`.../Execution/NativeFrameRuntimeGateway.java`，final implements FrameRuntimeGateway。唯一字段`private final NativeRenderingRuntime m_runtime`，构造`public NativeFrameRuntimeGateway(NativeRenderingRuntime runtime)`要求非空；上述九方法签名完全相同，每个只直接调用m_runtime同名方法并传相同参数，透传返回与异常，不捕获并改写accepted事实，不增加queue mutex或后台submit。

getRuntime不公开；close不在gateway定义，runtime由宿主/应用owner最后关闭。FrameResourceView.close和NativeExecutionTicket.close释放各自owner，Native继续保留自身在途引用。

## 6. FrameCoordinator.java 字段与接口

完整路径`.../Execution/FrameCoordinator.java`，final。构造：

```java
public FrameCoordinator(GraphIdentityAllocator identityAllocator,
    LogicalResourceRegistry resourceRegistry, MaterialSystem materialSystem,
    PersistentResourceManager persistentResourceManager,
    HistoryDependencyCoordinator historyDependencyCoordinator,
    PassExecutionHelperRegistry helperRegistry, RenderGraphCompiler graphCompiler,
    FrameRuntimeGateway runtimeGateway, RenderingLimits renderingLimits);
```

对应final字段`m_identity_allocator/m_resource_registry/m_material_system/m_persistent_resource_manager/m_history_dependency_coordinator/m_helper_registry/m_graph_compiler/m_runtime_gateway/m_rendering_limits`；`Thread m_owner_thread=Thread.currentThread()`；`LinkedHashMap<ExecutionIdentity,FrameExecution> m_executions=空`；`LinkedHashMap<ExecutionIdentity,FrameReservation> m_reserved_executions=空`；`Set<Long> m_released_graph_identifiers=空`（禁止release后以相同身份复活）；`Map<Long,GraphPreparationBaseline> m_published_resource_nodes=空`；`Map<ResourceHandle,Long> m_graph_resource_providers=空`（本协调器创建的TRANSIENT所有权）；`LinkedHashMap<ResourceHandle,Long> m_pending_logical_removals=空`；`boolean m_is_accepting=true/m_is_device_isolated=false`。

```java
public ExecutionIdentity reserveExecutionIdentity(GraphDefinition graphDefinition,
    long viewIdentifier) throws GraphValidationException;
public ExecutionIdentity reserveReplacementExecution(FrameExecution supersededExecution)
    throws GraphValidationException;
public void cancelReservedExecution(ExecutionIdentity executionIdentity)
    throws GraphValidationException;
public FrameExecution beginFrame(GraphDefinition graphDefinition, SceneSnapshot sceneSnapshot,
    DeviceCapabilities deviceCapabilities, long viewIdentifier) throws GraphValidationException;
public FrameAdvanceResult prepareAndEnqueue(FrameExecution frameExecution);
public FrameAdvanceResult poll(FrameExecution frameExecution);
public FrameAdvanceResult submitReadyFrame(FrameExecution frameExecution,
    PresentationFrameToken presentationFrameToken);
public FrameAdvanceResult requestCancellation(FrameExecution frameExecution);
public boolean drain(long timeoutNanoseconds);
public void releaseGraph(long graphIdentifier) throws GraphValidationException;
public void collectReleasedResources() throws RenderingOperationException;
```

所有方法owner线程；wrong-thread属于编程错误立即IllegalStateException，不悄悄把宿主queue访问搬到任意executor。先检查FrameExecution.m_owner同this；prepare/poll/submit/cancel还要求m_executions内活对象，已收拢的取消再次调用返回其终态。reserveReplacementExecution允许本owner已退休对象。跨coordinator/frame ticket拒绝。没有隐式无限while驱动整帧，也没有每frame queueWaitIdle。

包内/私有完整方法：`List<Long> orderPreparation(GraphDefinition graphDefinition)`；`void confirmPreparedBaseline(FrameExecution frameExecution)`；`void reconcileProgress(FrameExecution frameExecution,ExecutionProgress executionProgress)`；`void bindHistorySubmissionBatches(FrameExecution frameExecution)`；`Map<Long,List<Long>> collectReservationSubmissionBatches()`；`void cancelUnsubmittedHistoryUses(FrameExecution frameExecution)`；`void releaseJavaOwners(FrameExecution frameExecution)`；`void queueUnusedLogicalResources(FrameExecution frameExecution)`；`void collectUnusedLogicalResources()`；`FrameAdvanceResult failExecution(FrameExecution frameExecution,RenderingFailure renderingFailure)`。校验/运行失败按主方法结果收敛；orderPreparation/内部校验可throws GraphValidationException，由主入口捕获。

## 7. beginFrame 与串行 Prepare 的完整步骤

### 7.1 预留身份、捕获Scene与beginFrame

SceneSnapshot本身必须含ExecutionIdentity，因此先reserve、再捕获场景、最后beginFrame；不能beginFrame才发identity又要求输入scene已经含相同identity。

reserveExecutionIdentity检查owner、accepting、device未隔离、graph未release、view>0，计数预算为`reserved_executions.size + 尚未退休executions.size`。先分配有界map容量，再由GraphIdentityAllocator发executionSequence并构造ExecutionIdentity(graphId,definitionRevision,sequence,viewId)，创建attempt=0的FrameReservation，最后一次put发布。发行后分配失败也不回退序列。返回identity供SceneExtractor.capture使用；reservation只保留CPU定义且占一个在途预算位，不创建资产lease。

cancelReservedExecution：存在则删除预留并归还预算；同coordinator已取消的有效identity再次调用为幂等无操作，未知未预留identity也不创建状态；若identity已被beginFrame消费且仍在m_executions，则抛INVALID_ARGUMENT并提示requestCancellation。它不能关闭调用者持有的SceneSnapshot。Scene捕获失败时调用者在finally取消预留并关闭捕获到一半的asset lease；成功但不调用beginFrame时同样负责关闭Scene。

reserveReplacementExecution只用于同帧取消后的重规划，要求旧执行属于本owner、尚无任何receipt、已CPU终态且完成未提交取消（可以已RETIRED）、hasReservedReplacement=false，从旧attempt+1检查`getMaximumReplanAttemptCount()`。随后用旧graph/view但新ExecutionIdentity建立预留并把旧对象标hasReservedReplacement；每个执行最多一个replacement，预留取消也不撤销此标志。旧snapshot不能直接改identity重用，必须重新捕获Scene。已有实际submit的执行不能作为同帧重规划重放。普通下一帧调用reserveExecutionIdentity从attempt=0开始，不把过去已完成帧的次数累计到未来。

beginFrame按以下步骤消费预留：

1. 检owner、accepting、device未隔离、graph未release；读取scene.getExecutionIdentity，在reserved map精确查找。不存在、已经消费、definition对象/revision不匹配全部拒绝。
2. 验证viewIdentifier>0且与identity及scene.getViewSnapshot().getViewIdentifier一致；资产snapshot覆盖场景引用；DeviceCapabilities必须来自当前runtime设备代际，不使用物理设备“支持”代替“已启用”。
3. 构造FrameExecution及有界容器，带入reservation的replanAttemptCount；身份不再重新分配，预留预算位转换为执行预算位而不是额外占一位。
4. 容器/FrameExecution完成后调用historyDependencyCoordinator.addDependencies(identity,List.of())建立执行节点；还没有history时空依赖合法。成功后注册m_executions并删除reserved项，才转移scene本次使用所有权。此提交点的map容量须已预留，不允许在两个更新之间因扩容发布半状态；若提交点前失败，撤销刚建的空DAG节点，预留仍在，调用者持scene，可修正输入重试或close scene + cancelReservedExecution。

### 7.2 orderPreparation

仅使用PreparationDependency做Kahn拓扑，ready队列按Definition顺序；引用缺失/self/cycle报DEPENDENCY_CYCLE并附路径。provider资源集合可被消费者符号引用，不要求消费者先知道长度；若消费者要读provider当前metadata建Drawer，必须显式加CPU Prepare边。图有Upload Pass时，从反向CPU边遍历其祖先，要求全部其余Pass均可达Upload，确保所有动态helper需求在seal前产生；缺失拒绝INVALID_ARGUMENT并指出需补PreparationDependency。初版保守要求全部helper在Upload前，不推测自定义helper“应该不会上传”。复杂度O((P+E)logP)。GPU资源边此时尚未建立，不能借未完成FramePlan排序Prepare。Upload在Definition索引0而Prepare最后合法，两者不是同一个拓扑。

### 7.3 prepareAndEnqueue：Prepare到PublishResourceView

允许CREATED开始完整Prepare；WAITING_FOR_ENQUEUE_DEPENDENCIES仅恢复§8.2后半的依赖解析/finish/enqueue，不能再调用helper或重复映射reservation。其他阶段返回当前状态或INVALID_ARGUMENT，不重复调用helper。流程：

```text
check cancellation
create GraphPreparationTransaction from last confirmed node baseline
materialSystem.prepareAssetResources(sceneSnapshot.getAssetSnapshot(),
    resourceRequestBuilder, graphDefinition.getUploadPassIdentifier())
for pass in preparationOrder:
    acquire exact HelperRegistrationLease
    create FrameContext with this pass identifier
    openPassEditor
    invoke helper.prepare(context, editor)
    verify returned PreparedPass is exactly editor-finished result
    check cancellation and all budgets before next pass
freeze LogicalResourceRegistry snapshot after every provider finished
freeze graph with this snapshot, including selections and drawer configurations
compile frozen graph
confirm Prepared ResourceNode baseline atomically
finish ResourceRequestBuilder(framePlan, logicalSnapshot)
realizeFrame(framePlan, requests)
check received execution identity and complete view publication
```

stage依次PREPARING/FROZEN/PLANNED/RESOLVED；每阶段前检查cancel，若触发走未提交收拢。Graph Freeze不是只冻结access，还固定成员metadata、Material选择、Drawer配置、全部独立rendering scope附件和helper版本。Compile成功后才confirm baseline；先完整构造GraphPreparationBaseline，再一次map.put并置flag，失败保留旧基线。

从旧baseline构造transaction输入前，按本次Definition资源节点顺序合并：provider=0的固定集合总取Definition；provider非0且旧node ID/provider均相同时保留旧成员快照；新增/更换provider节点取新Definition初值；已删除节点不传入。需要明确重置动态集合时控制侧换新node ID，不依赖碰巧较大的revision猜测。此合并O(nodes+members)并先做预算；最后交给GraphPreparationTransaction的列表必须恰好覆盖当前Definition节点集合。confirm后把旧/新节点差集用于待逻辑删除计算。

registry短事务成功发布的描述是控制状态，图后续失败不回滚它；已发行handle/generation/revision也不回退。新的TRANSIENT句柄若不被确认节点/当前owner引用，进入待逻辑删除ledger；remove不销毁在途Native backing。已确认node保留的新句柄可供下次Prepare复用，即使本次realize失败。这是清楚的“逻辑需求已确认、物理实现本帧失败”，不能称为资源已ready。

资产入口同时填写resource requests和确切ResourceUpload；各consumer helper继续产生参数/灯光/视图上传，declaredPassIdentifier全部为固定Upload Pass。消费者只声明shader读，UploadPassHelper在Prepare最后通过getUploadsForPass快照声明HOST_WRITE/TRANSFER_DESTINATION全范围定义写，调用sealUploadPass后任何追加均拒绝。Freeze前检测所有上传都有显式producer并且被seal；物理Realize复制staging但不擅自新增GPU工作。UploadDrawer按冻结uploadIdentifier产生08的UPLOAD任务，Private staging仅由Native UploadPlan解析，不伪造逻辑resource handle。

资源创建/Shader/配置错误在主入口捕获RenderingOperationException并使用其RenderingFailure；GraphValidationException和NativeRenderingException为其语义子类。普通未知RuntimeException包装INTERNAL_FAILURE并附当前阶段/pass；不捕获Error伪装成正常取消。FrameContext提供的窄GraphValidationException包装入口在收到资源manager的RenderingOperationException时保留原failure再包装，不抹掉已发布控制事实。按policy可由调用者通过reserveReplacementExecution启动新的ExecutionIdentity重Prepare，计数不超过getMaximumReplanAttemptCount；旧执行不能reset复用identity。默认不自动改变分辨率/Shader，不猜fallback。

## 8. BuildTasks、history映射与有界接受

### 8.1 任务构建

RESOLVED后新建`RenderTaskBuilder(framePlan,view,limits)`，stage BUILDING_TASKS。按framePlan.getPasses执行序遍历，每Pass用相同helper lease调用buildTasks(prepared,context,builder)。同Pass可有动态数量Drawer，每个Drawer配置必须来自PreparedPass固定列表；不允许从用户可变registry临时取新的类型/版本。

仅本阶段串行调用Java helper/Drawer；Native并行发生于已复制任务的CPU录制。任务数变化不要求重编图，但所有实际access必须通过FramePlan.allowsAccess检查。空对象不等于空输出：有CLEAR/需要scope的Pass，builder须生成合法scope工作；没有有效写实现则拒绝finish。透明顺序以orderKey进入任务，不用Worker完成时间。

`builder.finish()`发布不可变RenderTaskBatch并转移arena owner；随后builder.close不关闭batch arena。失败时builder.close释放未发布arena，不留下半task。

### 8.2 history预留与batch映射

bindHistorySubmissionBatches对每独立HistoryLease及每HistoryLeaseGroup的各成员`getReservations()`读取reservation id/kind/canonical handle/range，遍历TaskBuilder只读batch/use预览，按canonical handle/range/AccessMode交集计算全部覆盖batch。构造完整HistoryReservationBinding列表，每个reservation恰好一项；无实际访问的项用空batch list明确表示unused。分别调用`PersistentResourceManager.bindSubmissionBatches(lease, bindings)`及group重载；不可只取第一个batch。manager全部校验后原子撤销空项对应的未提交reservation/精确DAG边，保留其他项；不能用cancel整个lease替代。例如TAA有效读被epoch检查拒绝后，read空但writer仍须正常提交。全部成功后复制到frame.m_reservation_to_submission_batches并置m_are_history_batches_bound，等待恢复时直接使用。group若任何required role写覆盖不足，整组不能发布有效history，具体取消/保留已提交范围由06负责。group成员不再调用single bind/commit/cancel。

collectReservationSubmissionBatches遍历本coordinator仍保留的全部FrameExecution，合并已bound的上述map，供resolveDependencies同时查询前驱和当前reservation；ID在history manager身份域内唯一，重复ID不同batch映射拒绝INTERNAL_FAILURE。总条目/边数受limits约束，复杂度O(全部在途reservations及batch引用数)。有未解决后继的前驱记录不能提前从m_executions删除；releaseExecution的DAG条件负责阻止此行为。临时合并map仅本次依赖解析使用，不长期复制另一份全局history权威。

HistoryDependencyCoordinator将未提交前驱预留映射为ExecutionDependency。先通过getEnqueueOrder筛选当前execution：需要前驱ticket或batch映射而尚不存在时，不返回该execution，stage WAITING_FOR_ENQUEUE_DEPENDENCIES，返回WAITING并保持builder arena/资源view，不能伪造ticket/token。只有筛选ready后调用resolveDependencies，缺失映射是调用违约而非用空List表达等待；空List唯一表示真正没有依赖。所有等待执行仍计入在途预算，调度前驱必须公平推进，不能在本线程阻塞自己。

当前builder在finish前需要ExecutionDependency；实施顺序是：先产生任务/批次草稿→根据builder的`getSubmissionBatchDescriptions():List<SubmissionBatchDescription>`与`getResourceUses():List<PlannedResourceUse>`复制只读preview绑定reservation→resolveDependencies(executionIdentity,Map<Long,List<Long>>)→addExecutionDependency→finish。map为reservation identifier到全部实际batch identifier列表，前驱和当前所有相关批次组合完整形成依赖并去重，不取first/last近似。取预览后冻结任务/批次构建步骤，仅允许添加execution依赖。等待前驱时保留builder而非已finish batch；前驱到齐后继续add+finish，不能finish后改依赖，也不能再次执行Drawer。依赖解析全部成功后才批量添加，避免WAITING重试重复部分边。

### 8.3 enqueue

按history.getEnqueueOrder中可接受执行调用gateway.enqueueFrame(view,batch)。Native同步校验/复制成功才返回ticket；接受失败不能注册假ticket。成功后history.registerTicket，stage RECORDING。finally关闭Java taskBatch（同步调用已消费/复制全部输入）与requestBuilder临时集合；Native自有副本持lease，不依赖已关闭Java arena。

若Native返回ticket成功后Core登记抛错，必须保存ticket并cancel，不得丢掉已经接受的工作。先预留m_executions/history登记容量，使正常登记提交点不分配；异常仍用ticket收拢。FrameResourceView的Javaowner可保守保留到终态，关闭也不能使Native lease失效。

## 9. poll、宿主安全提交与receipt

### 9.1 poll

只有已ticket时查询gateway.pollExecution；无ticket且等待enqueue依赖时只推进依赖，不submit。native progress必须execution一致。先reconcile全部receipt再更新stage，不能先读FAILED就漏掉之前成功的submit。

映射：ACCEPTED/WAITING_FOR_RECORDING_DEPENDENCIES/RECORDING→RECORDING；RECORDED→READY_TO_SUBMIT；WAITING_FOR_SUBMISSION_DEPENDENCIES→同名Core阶段；PARTIALLY_SUBMITTED/SUBMITTED→SUBMITTED；FAILED_AFTER_SUBMIT→FAILED_AFTER_SUBMIT；COMPLETED在真实device complete且CPU终态后COMPLETED；DEVICE_LOST独立DEVICE_ISOLATED。CANCELLED/FAILED_BEFORE_SUBMIT也必须等CPU终态才能释放Java调用/注册lease。

poll绝不调用submitReadyExecution/queue submit/present。它只返回PROGRESSED或WAITING，允许游戏循环继续处理消息、其它帧和宿主逻辑。

### 9.2 submitReadyFrame

仅owner/render线程在宿主已结束其本次queue操作的安全窗口调用；本项目mutex无法保护Minecraft自己没有使用该mutex的提交。standalone由统一render loop给窗口；Mod在10规定的host提交之后present hook调用。

前置：stage READY_TO_SUBMIT、WAITING_FOR_SUBMISSION_DEPENDENCIES，或SUBMITTED且lastProgress.hasUnsubmittedWork()（前次仅部分批次提交）；Native录制完整，继续提交不能重录/重放已accepted批次。token若非null须属于当前presentation session/open acquire且未消费；已有open token只允许传同一个，已消费token不能重传。先保存token到FrameExecution，再调用gateway.submitReadyExecution(ticket,token)。NOT_READY返回WAITING且不消费token；host必须明确等待可提交执行或调用fallback结束open frame，不能下一帧继续留着acquire。

结果先reconcile，再按receipt有无区分未提交失败/部分失败。即使Java响应解析失败，也保留ticket并poll找实际receipt；不得重放同一个batch提交。成功accepted事实只由Native报告；Core不从Worker完成、frameSequence增加或Present返回推断。

### 9.3 reconcileProgress

按receiptSequence升序；校验execution/runtime/device；跳过<=lastApplied且已知相同的receipt，重复同序不同内容为INTERNAL_FAILURE并停止新submit。对每未应用receipt：historyDependencyCoordinator.acceptReceipt→分别对该execution的独立historyLease与historyLeaseGroup调用对应commitSubmittedUses（manager按实际range匹配，group等待所有required role）→写本执行receivedReceipts→最后推进lastApplied。06的方法按receipt幂等，允许中间发生异常后重试，不重复计数。组成员不额外重复single commit。

只有Native确认整个ticket相关device work完成且非deviceLost，才将它已收集receipt中的真实CompletionToken交`PersistentResourceManager.markCompleted`。更细批次提前完成可后续加入显式completed token事件，不按CPU时间推断。

Present失败但图submit成功：receipt照常登记，资源照常保活；是否把结果作为算法history由owner invalidate策略决定，不能因present失败释放正在GPU使用的图输出。

## 10. 取消、部分失败、device loss与关停

### 10.1 未提交取消

requestCancellation置CancellationToken，未ticket时停止Prepare/BuildTasks并关闭候选；有ticket则gateway.cancelExecution请求Native合作取消。不能立即关闭Native仍可能读取的数据所有者；它持自有副本，Core仍等待明确isRecordingTerminal以保证result/终态协议。

收拢顺序：停止新helper调用→关闭未finish builder/batch→cancelUnsubmittedHistoryUses（独立lease与group各走对应入口）→graphTransaction.close→queueUnusedLogicalResources→关闭logical snapshot/scene/helper leases→关闭FrameResourceView/NativeExecutionTicket本方owner（有ticket先终态收齐）→stage RETIRED。已acquire token必须在owner安全窗口completePresentationFallback或按deviceLost终端处置；不能丢open frame。

### 10.2 部分提交失败

先reconcile成功receipt，再只cancel尚未提交history预留与剩余task，保留submitted版本与token。依赖未成功前驱的后续execution由HistoryDependencyCoordinator.cancelExecution返回集合逐一requestCancellation，不发布永远不signal的token。此状态不会退回CREATED，不重用同execution重录提交。

CPU终态并不代表GPU完成；FrameResourceView/ticket的Native内部lease直到全部accepted批次完成才可退休。Core可释放不再需要的CPU材料/场景后仍保留receipt/history业务记录；第一版为简单证明保守保留整个FrameExecution到device工作终态。

### 10.3 DEVICE_ISOLATED独立终态

一旦DEVICE_LOST：m_is_accepting=false、m_is_device_isolated=true；撤销尚未消费的FrameReservation（调用者仍负责未转移Scene），标所有同设备执行DEVICE_ISOLATED，取消未提交逻辑预留，`PersistentResourceManager.onDeviceLost(generation)`；由Native后端隔离/teardown旧设备对象。不得markCompleted旧token，不把旧资源/pool/frame slot归还正常可用池，不走COMPLETED→RETIRED成功复用路径。

Java注册/场景引用仍要在所有CPU调用退出后释放；Native runtime/library owner在10的终端处置完成前保持可诊断存活。重建设备创建新的runtime/device generation与新coordinator，不reset旧实例掩盖丢失的身份域。

### 10.4 drain与releaseGraph

drain(timeoutNanoseconds)拒绝负值，置accepting=false；撤销所有尚未消费的FrameReservation（不关闭仍归调用者的Scene）→请求所有未提交取消→在安全owner线程处理presentation fallback→调用gateway.drain(remainingBudget)，预算用monotonic clock扣减；返回false时保留owner/票据/库，不宣称closed。true后逐execution最终poll/reconcile/markCompleted/cleanup，再释放图逻辑owner并collectReleasedResources；释放确认失败仍返回false且保留owner，不宣称完整关闭。deviceLost按独立处置，不把drain true当普通完成token。

releaseGraph(graphIdentifier)将ID加入released集合并撤销该graph尚未消费的reservation，永久禁止本coordinator以相同graph身份再次接受；移除published baseline，撤销其TRANSIENT未来保留，加入pending logical removal；已有FrozenGraph/Native lease保持独立版本。资产与history manager不在此全局close，借用宿主device也不销毁。

## 11. 逻辑资源清理与事务一致性

confirmPreparedBaseline的提交点仅更新图候选ResourceNode及其metadata。registry已发布版本不原地回退；物理realize另有事务，Native失败不等于逻辑注册撤销。三种状态分别记录：控制需求已发布、候选图已确认、物理视图已实现。

m_graph_resource_providers记录通过FrameContext创建且已确认归图保留的TRANSIENT。confirmPreparedBaseline先为新baseline和新增provider映射预留容量，再一并发布；Compile前失败的新handle仍在execution.created ledger，由cleanup直接排入pending，不必先伪造已确认owner。对每执行created ledger及新旧baseline差集计算未来图引用；不再被任何已确认node/固定output要求的句柄进入pending logical removal。已有FrozenGraph读取自己的LogicalResourceSnapshot，不因registry.remove失效；Native对象继续按lease退休。

collectUnusedLogicalResources按provider分组开短ResourceEditTransaction.remove；存在仍被其它逻辑组合引用的handle不能强删，保留pending并在下一控制更新重试。该pending总数受registry资源硬限额，压力下新create受控失败，不无限积累。ASSET/PERSISTENT/BORROWED不进入此列表。删除commit成功后移除pending及graph_resource_providers条目，只撤销未来logical记录，不调用Native destroy；TRANSIENT没有独立logical retention，frame/cache/GPU lease结束后正常退休，不为它发送仅属于ASSET/PERSISTENT的保留释放请求。abort前已发出的handle/generation永久不回滚，下一创建不能复活旧候选句柄。

collectReleasedResources是owner线程控制维护入口，无GPU提交权限，不作用于DEVICE_ISOLATED旧设备。先collectUnusedLogicalResources，再取得MaterialSystem.collectReleasedResourceVersions、MaterialSystem.collectReleasedLogicalResources和PersistentResourceManager.collectReleasedLogicalResources三个不可变pending快照。非空旧版本批次调用gateway.releaseResourceVersions，确认成功才acknowledgeReleasedResourceVersions；两个完整handle批次分别调用releaseLogicalResources及相应owner的acknowledgeReleasedLogicalResources，不能先消费队列再发请求。失败抛RenderingOperationException且未确认批仍保留，已经确认的批不重新添加；合法已释放/从未realize的精确键Native幂等成功，不误作用于新generation/content。owner保留撤销也不能越过在途lease。

宿主在正常帧终态cleanup后、资产热更/卸载控制边界及drain尾声驱动此维护；对应错误作为维护失败报告，不把已经GPU完成的帧改写成“从未提交”。队列受资源预算限制，压力时拒绝更多更新而不提前销毁；deviceLost走后端隔离销毁后的专用owner收拢，不能把旧token当完成后调用正常池回收。

每个releaseJavaOwners操作幂等，异常记录首失败和清理细因；任何Native token释放结果不确定时交runtime owner drain处置，不盲重试消费旧地址。MaterialSelectionSnapshot无close；SceneSnapshot的AssetSnapshot拥有生命周期。Helpers只借节点快照，不需要commit/abort私有缓存钩子。

releaseJavaOwners必须从m_executions移除已经完成收拢的FrameExecution，归还在途预算；调用者可继续持其终态只读对象以发起受限replacement或诊断。移除前先让historyDependencyCoordinator.releaseExecution通过，仍有未解决前驱/后继则保留轻量ticket/receipt记录并计入预算，不丢引用。m_released_graph_identifiers也是受控控制数据：达到getMaximumResourceCount上限后拒绝新graph注册/预留，要求创建新的图身份域与协调器，而不是无限追加或清空集合复活已release图。

## 12. 实施测试与可观测验收

完整测试根`Core/src/test/java/BarriEww/Core/Rendering/`，每项一个同名文件：

| 文件 | 重点用例 |
| --- | --- |
| Extensions/PassExecutionHelperRegistryTests.java | exact schema/revision、reload旧lease、factory失败、退役等待、错误线程 |
| Execution/FrameContextTests.java | create前预留ledger、commit失败不泄漏、发行ID不回滚、history acquire后失败必cancel |
| Execution/FrameReservationTests.java | Scene捕获前发行identity、预留占预算、begin消费一次、失败仍归调用者、双cancel幂等、重规划链上限且不重放已提交执行 |
| Execution/PreparationOrderingTests.java | provider CPU依赖、符号消费者无需提前长度、CPU环失败且不污染GPU边 |
| Execution/FrameCoordinatorTests.java | 全成功阶段、冻结含material/config、动态图3→5→0、BuildTasks任务数变化但访问子集 |
| Execution/FramePublicationFailureTests.java | 第N helper失败、Freeze失败、Compile失败、realize失败的三类发布状态；旧帧视图不变 |
| Execution/FrameSubmissionGateTests.java | enqueue/poll从不submit；只能安全render窗口submit；NOT_READY token未消费；响应解码失败不重放batch |
| Execution/FrameCancellationTests.java | before-enqueue/queued/recording/recorded取消，每已接受任务有终态；partial receipts先登记再cancel |
| Execution/FrameReceiptTests.java | 重复/乱序receipt幂等、同序不同内容拒绝、present失败保留图成功、history分范围覆盖 |
| Execution/FrameDeviceLossTests.java | deviceLost永不markCompleted/正常pool复用；同设备所有执行隔离，旧library保持至teardown |
| Execution/GraphResourceRetirementTests.java | 删除成员只撤销未来需求；跨帧旧snapshot存活；候选孤儿清理；仍被组合引用不强删 |
| Execution/LogicalOwnerReleaseTests.java | 热更旧版本/卸载/旧history代际分别collect→确认→ack；失败保留批；从未realize幂等；TRANSIENT不发送owner保留释放 |

fake gateway按明确脚本返回ACCEPTED→RECORDING→RECORDED→SUBMITTED→COMPLETED，可在每调用点注入异常；必须断言调用序列、receipt ledger与所有owner关闭次数，而不是只看stage。真实Native集成后另以CPU工作完成/GPU完成错开验证无早退；Mod真实宿主窗口与透明顺序通过11/10验收，不能由mock声称完成。

性能度量分别记录Prepare、Freeze、Compile、Realize、BuildTasks、enqueue复制、CPU录制、等待提交窗口、GPU执行与退休延迟；每帧dynamic合法不等于所有阶段无限分配。队列/缓存关闭基线首先通过，再单独优化，不把JIT或预录作为上述协议前置。
