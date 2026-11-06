# 06 持久资源、历史版本和跨帧预留

> 待实施代码设计。依赖 [04](04LogicalResources.md)、[07](07PhysicalResourcesBindings.md)、执行章的SubmissionReceipt/CompletionTracker和[共享契约](../SharedContracts.md)。本章只拥有业务有效性与逻辑保留期限，不创建第二套设备分配器。理由见[资源设计思路](../DesignRationale/02ResourcesAssetsHistory.md)。

## 1. 类型清单和不可变值

所有文件新增于完整目录 `Core/src/main/java/BarriEww/Core/Rendering/History/`，包名同路径；每种类型独立同名 `.java`。Foundation身份、范围、错误和Execution提交事实引用各自权威章节，不重复定义。

值类型使用显式final字段、构造校验、防御复制、具名getter与value equality，不用record。无GPU对象所有权；所有byte/float数组均clone。枚举值无隐含wire ordinal。

| 文件 | 字段、构造参数、getter |
| --- | --- |
| PersistentResourceKey.java | `long m_world_identifier`,`long m_camera_identifier`,`long m_view_identifier`,`String m_effect_identifier`,`String m_resource_role`；完整五参数构造，身份>0，字符串非空；getWorldIdentifier/getCameraIdentifier/getViewIdentifier/getEffectIdentifier/getResourceRole |
| HistoryInvalidationReason.java | NONE、FIRST_USE、CAMERA_CUT、WORLD_CHANGED、VIEW_CHANGED、RESOLUTION_CHANGED、FORMAT_CHANGED、ALGORITHM_CHANGED、PRODUCER_FAILED、DEVICE_CHANGED |
| HistoryValidity.java | INVALID、PARTIALLY_DEFINED、PENDING_PRODUCER、AVAILABLE；AVAILABLE仅表示内容合同可读且相应producer已完成，不替代其他reader/WAR条件 |
| HistoryMetadata.java | `ExecutionIdentity m_produced_execution`,`float[] m_view_projection_matrix`长度16、`float m_jitter_horizontal`,`float m_jitter_vertical`,`float m_exposure`正有限、`int m_width`,`int m_height`正；构造七参数，全部finite；getProducedExecution/getViewProjectionMatrix/getJitterHorizontal/getJitterVertical/getExposure/getWidth/getHeight |
| HistoryPlanDependency.java | `ExecutionIdentity m_predecessor_execution`,`long m_predecessor_reservation_identifier`,`long m_dependent_reservation_identifier`,`ResourceHandle m_resource_handle`,`ResourceRange m_range`,`AccessMode m_predecessor_access_mode`；六参数构造，reservation ID>0，BuildTasks后映射实际批次；getPredecessorExecution/getPredecessorReservationIdentifier/getDependentReservationIdentifier/getResourceHandle/getRange/getPredecessorAccessMode |
| HistoryReservationKind.java | READ、WRITE |
| HistoryReservation.java | `long m_reservation_identifier`,`ExecutionIdentity m_execution_identity`,`HistoryReservationKind m_kind`,`ResourceHandle m_resource_handle`,`long m_content_version`,`ResourceRange m_range`,`long m_operation_sequence`；七参数构造，所有版本/sequence>0；getReservationIdentifier/getExecutionIdentity/getKind/getResourceHandle/getContentVersion/getRange/getOperationSequence |
| HistoryProductionState.java | RESERVED、PARTIALLY_SUBMITTED、SUBMITTED、COMPLETED、CANCELLED、INVALIDATED |
| HistoryContentVersion.java | `long m_history_generation`,`long m_content_version`,`ResourceHandle m_storage_handle`,`HistoryMetadata m_metadata`,`List<ResourceRange> m_defined_ranges`,`List<CompletionToken> m_producer_completions`；完整六参数构造；getHistoryGeneration/getContentVersion/getStorageHandle/getMetadata/getDefinedRanges/getProducerCompletions；此值仅在成功submit事实后创建可供未来选择的版本 |
| HistoryRole.java | COLOR、DEPTH、EXPOSURE、AUXILIARY；枚举不以ordinal编码 |
| HistoryRequest.java | `HistoryRole m_role`,`PersistentResourceKey m_key`,`ImageResourceDescription m_description`,`HistoryMetadata m_metadata`,`HistoryInvalidationReason m_invalidation_reason`；五参数构造，getRole/getKey/getDescription/getMetadata/getInvalidationReason；description ownership必须PERSISTENT |

`HistoryPlanDependency`只是Core计划依赖，不是假CompletionToken。reservation映射到全部实际batch之前不能enqueue依赖执行；映射至Native ticket的契约见第5节。

## 2. 记录和lease的具体字段

`HistoryStorageRecord.java`（协调线程可变）字段：final`ResourceHandle m_storage_handle`,`ImageResourceDescription m_description`；`List<HistoryContentVersion> m_content_versions=new ArrayList<>()`；`Map<Long,HistoryReservation> m_reader_reservations=new HashMap<>()`；`ArrayDeque<HistoryReservation> m_writer_reservations=new ArrayDeque<>()`；`Map<CompletionToken,List<ResourceRange>> m_reader_completions=new HashMap<>()`；`List<CompletionToken> m_writer_completions=new ArrayList<>()`；`long m_next_content_version=1`；`boolean m_is_retiring=false`。writer使用有序队列而不是仅一个布尔占用，允许明确定义的后继计划排队；内容version单调消耗，取消不回绕。getter仅包内；Native backing身份不存这里，后端代际归GraphicsResourceManager。

HistoryContentVersion的contentVersion是业务生产epoch，在同history storage上的多次GPU写不等于资产replaceContent，也不强迫每写新建backing。该storage的ResourceRequestEntry沿用registry描述/驻留版本；每次写内容的差别由本章reservation、defined ranges与真实producer记录区分。resize/格式/设备变化建立新storage logical记录并使旧代退休，不能在旧请求中覆盖描述。Native对同PERSISTENT版本复用backing时仍须处理所有已冻结reader、writer及actual-state依赖。

`PersistentResourceRecord.java`字段：final`PersistentResourceKey m_key`；`long m_history_generation=1`、`long m_next_operation_sequence=1`；`ImageResourceDescription m_description`来自首请求；`List<HistoryStorageRecord> m_storage_records=new ArrayList<>()`；`HistoryContentVersion m_selected_latest=null`；`HistoryInvalidationReason m_last_invalidation=FIRST_USE`；`boolean m_is_retiring=false`。同一key全部变化由同Core协调线程串行；不同key未来可分片，但第一实现不额外引入锁。

`HistoryLease.java` fields：

| 字段 | 类型 / 初值 | 生命周期、读写者 |
| --- | --- | --- |
| `m_owner` | final PersistentResourceManager / 构造 | lease借用manager，manager必须覆盖所有lease |
| `m_key`,`m_execution_identity` | final key/ExecutionIdentity | acquire后固定 |
| `m_history_generation` | final long / acquire代际 | 业务历史代际，不是frameSlot |
| `m_read_content` | final HistoryContentVersion / 可空 | 已选定的同版本颜色+metadata；不能追latest |
| `m_read_reference` | final CanonicalResourceReference / 可空 | valid读才存在 |
| `m_write_reference` | final CanonicalResourceReference / 非空 | 与读范围默认物理/逻辑存储不同 |
| `m_reservations` | final List<HistoryReservation> / acquire新建 | 每项显式含id/kind/canonical handle/range，不能靠列表次序猜读写 |
| `m_plan_dependencies` | final List<HistoryPlanDependency> / acquire快照 | 未提交冲突前驱；不是GPU token |
| `m_write_predecessor_completions` | final List<CompletionToken> / acquire收集 | 待覆盖目标此前所有已提交writer/reader的真实token，表达WAW/WAR |
| `m_applied_receipt_sequences` | Set<Long> / 空 | 协调线程去重，避免poll重复扣lease |
| `m_pending_submission_batches` | Map<Long,Set<Long>> / 空 | reservation ID→尚未成功接受的全部实际batch；bind时一次固定，receipt按精确batch消费 |
| `m_submitted_submission_batches` | Map<Long,Set<Long>> / 空 | reservation ID→已接受batch，用于重复登记/完整producer检查；不是只按range覆盖判断完成 |
| `m_state` | HistoryProductionState / RESERVED | 只由实际receipt/terminal/失效改变 |
| `m_unsubmitted_reservations_released` | boolean / false | cancel一次性消费未提交部分 |

公开只读方法：getKey/getExecutionIdentity/getHistoryGeneration/getReadReference/getWriteReference/getPlanDependencies/getWritePredecessorCompletions/getState；`List<HistoryReservation> getReservations()`返回immutable预留列表供03映射真实批次；`boolean isReadValid()`仅检查read_content存在且generation/格式有效，不宣称producer已完成；`Optional<HistoryMetadata> getReadMetadata()`；`List<CompletionToken> getProducerCompletions()`返回read_content真实producer tokens或空。getReadReference返回Optional，调用方不得对invalid读强制解包。没有用户可直接写valid标志的方法。写目标ResourceRequestEntry也必须接入getWritePredecessorCompletions，不能只给历史读添加等待。

lease不是可自动提交的AutoCloseable：用户关闭不能制造producer；显式`cancelUnsubmittedUses`用于准备失败或跳过，已提交部分按token保活。上层frame owner在finally调用cancel释放剩余未提交部分，幂等。

## 3. PersistentResourceManager和acquire事务

构造 `PersistentResourceManager(LogicalResourceRegistry resourceRegistry, HistoryDependencyCoordinator dependencyCoordinator, int maximumHistoryKeys, int minimumStorageCount, int maximumStorageCount)`；最小存储>=2，最大>=最小；预算由策略与RenderingLimits进一步限制。字段final`m_resource_registry/m_dependency_coordinator/m_maximum_history_keys/m_minimum_storage_count/m_maximum_storage_count`；`Map<PersistentResourceKey,PersistentResourceRecord> m_records=空`、`Map<Long,HistoryLease> m_leases=空`、`long m_next_reservation_identifier=1`、`boolean m_is_closed=false`。身份计数溢出失败，不复用已发行ID。

`HistoryLease acquireHistory(PersistentResourceKey historyKey, ExecutionIdentity executionIdentity, ImageResourceDescription resourceDescription, HistoryMetadata currentMetadata, HistoryInvalidationReason invalidationReason)`仅协调线程，在Prepare调用。算法：

```text
validate key, same view metadata, persistent ownership, limits and execution is not cancelled
obtain record; compare description and explicit invalidation
if incompatible:
    construct candidate new history generation (checked +1)
    do not choose old generation as read; keep old storage records retiring
choose newest policy-compatible successfully submitted content version
    pending GPU producer is allowed only with actual CompletionToken
choose write storage distinct from read reference
    first free compatible slot; then grow within count/byte budget
    otherwise inspect previous writer and all older readers
build candidate read reservation and write reservation
    add true producer/reader completion dependencies for in-flight submitted uses
    add plan dependencies for unsubmitted readers and prior pending writer
reject dependency cycles; reserve dependency graph nodes/edges and lease containers
commit all read+write reservations and selected lease atomically
return lease; no native allocation or GPU submission
```

pending读预留必须在acquire提交点登记，不能等BuildTasks或submit再登记。选择被覆盖slot时，检查所有相关range的旧reader、writer；即便旧写结果无人读，WAW仍存在。新read只选已经成功提交的历史producer；不会读“可能马上submit”的尚未提交写预留。排队write只能依赖已存在的older operation sequence，不允许形成相互等待。

初始化不隐式发生：read无效则helper声明clear/current-color-copy/首帧shader；该写仍是未来消费者需要的持久图输出。getInitialContentRanges只针对真正已有版本；新slot没有有效内容。颜色和HistoryMetadata必须同一HistoryContentVersion；元数据若改为GPU buffer，必须作为独立图叶子加入同一生产组，不可只传CPU地址。

失败回滚：候选lease、依赖edge、reservation尚未发布时全部丢弃；已经分配给候选的逻辑handle如需撤销，通过registry正常remove（identity不回滚）。既有已发布代际和reservation不被部分覆盖。新代际物理realize失败，helper取消候选执行；旧内容可以保活但不能伪装成新分辨率有效history。

`HistoryLeaseGroup acquireHistoryGroup(ExecutionIdentity executionIdentity, List<HistoryRequest> historyRequests)`支持多通道原子组，详细类型与提交点见第7节；按稳定key排序，预检全部、构造全部候选、一次发布所有reservation。不能逐个调用公开acquire并在失败后假装没有可观察中间状态。

## 4. 真实提交、取消和有效性

- `void commitSubmittedUses(HistoryLease historyLease, SubmissionReceipt submissionReceipt)`：只从Native `submitReadyExecution` 返回或其poll读取的实际receipt调用；校验同execution、device generation、未重复receiptSequence。按receipt.submissionBatchIdentifier匹配该reservation已绑定batch，再逐SubmissionResourceUse匹配canonical handle/range/mode；成功读登记reader completion，成功写登记writer completion及defined ranges，并把该batch从pending移入submitted。**同一range被两个batch读取/写入时，第一个batch即使覆盖全range也不能撤第二个尚未提交的预留**。仅全部绑定batch已消费/明确取消才撤对应pending reservation，之前保守保留其全range即可。Native已先登记物理lastUse再公开receipt，因此Core处理延迟不会导致提前销毁。
- 只有全部必需writer batch实际提交、全部必需输出范围已定义且初始化/覆盖合同成立时，构造HistoryContentVersion，state=SUBMITTED、发布selected_latest及同版本metadata；这时producer可能尚未完成，后续读带token等待。多个writer覆盖同range时producer集合必须包含最终顺序中的实际写，保守保留全部writer tokens亦可。部分写state=PARTIALLY_SUBMITTED，不得因较早batch全范围写过便提前发布尚有后续写的完整历史。
- `void cancelUnsubmittedUses(HistoryLease historyLease)`：删除尚未转换为token的read/write预留，撤销相应DAG边；state无提交时CANCELLED，否则保留PARTIALLY_SUBMITTED/SUBMITTED事实。取消已提交GPU不能通过删除token实现。依赖此取消前驱的计划按第5节传播取消/重规划。
- `void markCompleted(List<CompletionToken> completedTokens)`：仅消费Native已确认完成事实，验证device generation；移除相应reader/writer in-flight记录；某content所有producer完成时可标AVAILABLE/COMPLETED。不能在Java按frame number推断完成。设备丢失token不能走此成功完成入口。
- 私有 `void collectUnusedHistoryVersions()`：每次markCompleted/cancel/releaseScope后扫描，保留latest完整single/group版本、所有未结束lease的read/write版本及未完成producer/reader对应版本，删除其他业务版本记录。没有reader预留不代表在途reader token已完成；两者都消失才可删占用记录。旧generation的storage只有全部业务lease退出且提交记录完成后才registry.remove并进入Native releaseLogicalResources待确认队列；失败重试不丢释放事件。新增字段`ArrayDeque<ResourceHandle> m_pending_native_releases=空`，公开`List<ResourceHandle> collectReleasedLogicalResources()`只读快照与`void acknowledgeReleasedLogicalResources(List<ResourceHandle> resourceHandles)`确认消费；由03同资产释放批次机制驱动，不在manager直接调用FFM。
- `void invalidate(PersistentResourceKey historyKey, HistoryInvalidationReason invalidationReason)`：禁止NONE；checked提升history generation，停止未来读取旧代，清selected_latest；旧lease和所有submitted token继续保活。只撤销尚未提交且依赖失效内容的候选工作，不让旧帧视图指向新代。
- `void releaseScope(long worldIdentifier, long cameraIdentifier)`：撤销该作用域未来需求，标retiring；取消未提交lease；已提交记录仍保留直到Native报告完成/设备失效teardown。logical资源remove只撤销未来registry记录，不能direct free。
- `void onDeviceLost(long deviceGeneration)`：相关history全部INVALIDATED，撤销未提交计划；按Native隔离协议释放业务引用，不把丢失设备的token加入completed。新设备须新history generation并重新初始化。
- `void close()`：拒绝acquire，取消全部未提交reserve；要求上层runtime先停止新提交并drain/teardown，随后清记录。若仍有活Native使用，保留物理owner，由runtime处理，不允许调用宿主destroy来“强制完成”。

## 5. 未提交计划DAG与Native门控

新增 `HistoryDependencyCoordinator.java`字段：`Map<ExecutionIdentity,Set<ExecutionIdentity>> m_predecessors=空`、`Map<ExecutionIdentity,Set<ExecutionIdentity>> m_successors=空`、`Map<ExecutionIdentity,List<HistoryPlanDependency>> m_reservation_dependencies=空`、`Map<ExecutionIdentity,Execution.NativeExecutionTicket> m_registered_tickets=空`、`Map<ExecutionIdentity,List<SubmissionReceipt>> m_receipts=空`、`Set<ExecutionIdentity> m_cancelled_executions=空`、final`int m_maximum_execution_count`与`int m_maximum_dependency_count`。完整reservation关系为权威，execution级set是其聚合索引；同执行对的一个reader关系消失不能删掉仍有writer关系的边。全部Core协调线程，生命周期覆盖所有相关在途/准备中执行；只保留尚有依赖的节点，不能无限累计历史。

公开方法及步骤：

1. `void addDependencies(ExecutionIdentity executionIdentity, List<HistoryPlanDependency> dependencies)`：拒绝self-edge、未知生命周期前驱、超过capacity；DFS检查从前驱是否可达当前执行，visited受limits约束；全部检查和容器容量准备后一次写双向边。失败无半条边。
2. `List<ExecutionIdentity> getEnqueueOrder(Collection<ExecutionIdentity> readyExecutions)`：稳定Kahn拓扑排序；尚缺前驱ticket者保持pending，不伪造ticket0。所有前驱已registered才允许生成对应Native dependency records。CPU录制可先于前驱GPU完成，但不得越过Native accepted receipt门控提交。
3. `void registerTicket(ExecutionIdentity executionIdentity, NativeExecutionTicket executionTicket)`：validate同runtime/device/execution，单次登记；Java释放ticket owner后，本DAG及Native后继仍保留需要的生命周期引用。
4. `List<ExecutionDependency> resolveDependencies(ExecutionIdentity executionIdentity, Map<Long,List<Long>> reservationToSubmissionBatches)`：调用方先用getEnqueueOrder筛选已具备全部前驱ticket的执行；对每个edge要求前序/当前reservation均绑定全部实际批次，再按所需batch组合构造execution章`ExecutionDependency(predecessorTicket, predecessorSubmissionBatchIdentifier, dependentSubmissionBatchIdentifier)`；不能只取“第一个batch”。前置映射缺失是调用违约INVALID_ARGUMENT，不以空List冒充等待；空List仅表示无依赖。去重相同三元关系并检查容量。
5. `void acceptReceipt(SubmissionReceipt submissionReceipt)`：保存实际receipt并通知相关lease；Native自身已将等待前批转换为真实token，Core不另submit。receipt去重且sequence单调检验。
6. `List<ExecutionIdentity> cancelExecution(ExecutionIdentity executionIdentity)`：标cancel，BFS遍历依赖其未提交效果的后继；返回必须取消/重Prepare执行集合。已提交后继不可能依赖未成功提交前驱；如出现为内部一致性错误并停止该设备后续提交。若前驱部分submit，只保留已有真实receipt覆盖的边，其余传播取消。
7. `void releaseExecution(ExecutionIdentity executionIdentity)`：仅无未解决前驱/后继、Core lease已释放、Native票据生命周期可关闭后删除节点；避免把句柄复用成不同执行。
8. 包内 `void removeUnusedReservations(ExecutionIdentity executionIdentity, Set<Long> reservationIdentifiers)`：只接受BuildTasks已封闭且证明没有实际访问的本执行未提交reservation；先验证全体，再删除指向这些read/write预留的精确关系并重建受影响execution聚合边，其他关系保持。它证明该操作从未发生，不是假装取消已提交事实；普通执行失败仍走cancelExecution传播。

`ExecutionDependency`权威字段/文件归08，精确三字段为predecessorTicket、predecessorSubmissionBatchIdentifier、dependentSubmissionBatchIdentifier；不包含未经提交的CompletionToken。单队列基线也必须处理这些CPU计划门控；不能通过GPU queue顺序修复一个尚未提交reader被后写覆盖。

FrameCoordinator.beginFrame先调用`addDependencies(executionIdentity,List.of())`登记即使没有history的执行节点；后续acquire在同一原子预留步骤追加所需边。getEnqueueOrder只返回可enqueue项，正常尚未就绪由“不返回该执行”表达，不通过异常或空依赖列表伪装。

本章的新 `HistoryReservationBinding.java` 记录`long m_reservation_identifier`,`List<Long> m_submission_batch_identifiers`，构造两参数、非空项的批次正数且去重，**列表允许为空，明确代表该reservation没有实际使用**；getReservationIdentifier/getSubmissionBatchIdentifiers。`PersistentResourceManager.bindSubmissionBatches(HistoryLease historyLease,List<HistoryReservationBinding> reservationBindings)`在BuildTasks完成后要求覆盖本lease所有reservation且每项恰一次；非空项校验全部真实访问范围到全部batch，空项只撤该尚未提交reservation并调用removeUnusedReservations，不取消整个lease。重复绑定必须全等，若任务又变化须重新封闭候选，不能撤销已被enqueue消费的映射。

例如TAA选中了有效read group，但最终因motion epoch不匹配或透明对象选择初始化用途：两个read reservation映射空，两个write仍非空。撤reader不会撤writer，初始化成功后仍发布完整新group。若所有必需write都为空，则该候选没有新producer，不发布history；部分required role空而另role提交时仍不发布完整组，真实提交按token保活。原有read group仍可合法保留。

## 6. 池策略、边界和验收

默认最少两个history存储，物理资源实际可以有更多帧backing；逻辑history槽不等于CPU frame slot。策略顺序固定：可立即安全复用→预算内新增存储→对已存在计划建立无环依赖→无法安全安排则延迟本效果/取消计划。不能在acquire阻塞等待同协调线程尚未发布的工作。

同key多次相机渲染用ExecutionIdentity区分，metadata含真实producer执行；不同相机/双眼严格隔离。Present失败但write已经submit，物理引用不释放；算法owner若不愿采用该帧，可invalidate业务有效性，但不撤销提交事实。

新增测试完整根 `Core/src/test/java/BarriEww/Core/Rendering/History/`，文件 `PersistentResourceManagerTests.java`、`HistoryDependencyCoordinatorTests.java`、`HistorySubmissionTests.java`、`HistoryFailureTests.java`：

- acquire后尚未enqueue的reader阻止覆盖；两个pending writer排队形成WAW，不被布尔标记覆盖。
- 3帧在飞/2history槽：逐条验证RAW、全部WAR与WAW，冻结lease指向原metadata和storage。
- 前驱无ticket、前驱有ticket但无receipt、录制ready但未submit三种状态均不能发布producer。
- 取消前驱、部分submit、被裁剪Pass、初始化失败、budget满、依赖cycle：无伪token，无永不signal等待，后继按受影响范围取消。
- receipt重复poll去重；一lease跨多个batch，仅全部必须写范围成功才完整发布；共享同backing不同range不误释放其他reader。
- 切镜/resize/shader格式变化/device loss：旧代停止未来读取而旧使用保活；旧尺寸不能冒充新history。
- 不同world/camera/view互不串用，generation/operationSequence/reservationID溢出拒绝且无复活。
- Native集成通过人为延迟read、后续write回读内容；单纯检查Java列表不足以证明GPU同步。

## 7. Color + Depth 的原子历史生产组

新增 `HistoryLeaseGroup.java`、`HistoryGroupKey.java`、`HistoryGroupRecord.java`、`HistoryGroupVersion.java`（均本章History目录）。单张effect继续用single acquire；TAA必须使用group，不能两次独立acquire碰巧读到相邻版本。

`HistoryGroupKey` immutable字段`long m_world_identifier/m_camera_identifier/m_view_identifier`、`String m_effect_identifier`；完整四参数构造，正数/非空；getWorldIdentifier/getCameraIdentifier/getViewIdentifier/getEffectIdentifier及value equality。group内各HistoryRequest的key四项必须一致、role唯一；独立role不能同时被single-acquire更新，manager检查role归属。

`HistoryGroupVersion` immutable字段`long m_production_epoch`、`HistoryMetadata m_metadata`、`Map<HistoryRole,HistoryContentVersion> m_role_versions`；完整三参数构造、全部必需role存在、所有metadata/producer execution一致；getProductionEpoch/getMetadata/getRoleVersions。epoch是manager单调发行正数，取消消耗不退回，不等于frameSlot、CPU尝试次数或present次数。

`HistoryGroupRecord`字段final`HistoryGroupKey m_key`、`Set<HistoryRole> m_required_roles`；`HistoryGroupVersion m_latest_complete_version=null`、`Map<Long,HistoryLeaseGroup> m_pending_productions=空`；其role storage records仍由同manager拥有，不能另开物理池。

`HistoryLeaseGroup`字段final`HistoryGroupKey m_key`,`ExecutionIdentity m_execution_identity`,`long m_production_epoch`,`Map<HistoryRole,HistoryLease> m_role_leases`,`Set<HistoryRole> m_required_roles`,`HistoryGroupVersion m_read_version`可空、`HistoryMetadata m_candidate_metadata`；可变`Set<HistoryRole> m_fully_submitted_roles=空`,`HistoryProductionState m_state=RESERVED`,`boolean m_is_cancelled=false`。构造包内，全部候选成功后才发布；getKey/getExecutionIdentity/getProductionEpoch/getState；`HistoryLease getLease(HistoryRole historyRole)`缺失拒绝；`boolean isReadValid()`检查完整read group；`Optional<HistoryMetadata> getReadMetadata()`返回group统一metadata；`List<HistoryLease> getRoleLeases()`按明确role顺序返回不可变列表。

manager新增`Map<HistoryGroupKey,HistoryGroupRecord> m_group_records=空`、`long m_next_production_epoch=1`。group acquire必须先选**一个**最新兼容HistoryGroupVersion，再从它取COLOR/DEPTH，不能逐role分别挑latest；任何role缺失/尺寸不兼容/失效使整组读invalid。为所有role构造读预留和独立写预留、统一DAG cycle/预算检查，成功后一次加入manager/record；失败清全部候选，已发行epoch/handle永不回滚。

新增重载 `void commitSubmittedUses(HistoryLeaseGroup historyLeaseGroup, SubmissionReceipt submissionReceipt)`：内部对各role调用“不允许单独发布”的范围及batch登记步骤；某role全部必需writer batch和范围完整提交后加fully_submitted_roles，但不改变group latest。只有全部requiredRoles的必需写批次/范围均实际submit且metadata一致，构造HistoryGroupVersion并一次发布latest_complete_version，状态SUBMITTED。producer tokens可未完成，但每role读取均带真实等待。禁止外部对group成员调用single commit绕过聚合；HistoryLease新增`HistoryLeaseGroup m_group_owner`（single为null），single公开入口检查归属。

新增重载 `void cancelUnsubmittedUses(HistoryLeaseGroup historyLeaseGroup)`：统一释放尚未提交的所有读写预留，并传播DAG取消；若任一必需role未完整成功，整组不发布。已经提交COLOR但DEPTH失败时，COLOR backing按真实token保活至完成，此颜色不能与旧DEPTH拼为有效history；group状态PARTIALLY_SUBMITTED/INVALIDATED，下一帧走旧完整group或初始化。全组写已提交但present失败，仅owner策略决定是否invalidate，不抹除提交事实。

新增 `void bindSubmissionBatches(HistoryLeaseGroup group,List<HistoryReservationBinding> bindings)`：覆盖所有role实际批次、按reservation唯一归属校验，原子登记；FrameContext.acquireHistoryGroup必须把group加入frame取消ledger，不能只登记第一个role。

group overload同样要求全部reservation映射，包括空read/空write项；先验证整个group再统一撤空预留和登记非空项，不逐role半提交。测试weight=0初始化时只撤reads而writes依然发布，以及一个执行对有多条关系时删一条不会误删剩余WAR/WAW依赖。

测试补充：COLOR已提交DEPTH失败；两个角色不同Worker完成顺序；同组不同批次receipt重复/乱序poll；某role resize/格式改变；两个CPU候选共享同readgroup但写不同epoch；确认任何有效group颜色与深度都来自同productionEpoch/metadata，未完成角色没有“借用上一帧填空”的隐式行为。


## Complete new-file manifest

```text
Core/src/main/java/BarriEww/Core/Rendering/History/PersistentResourceKey.java
Core/src/main/java/BarriEww/Core/Rendering/History/HistoryInvalidationReason.java
Core/src/main/java/BarriEww/Core/Rendering/History/HistoryValidity.java
Core/src/main/java/BarriEww/Core/Rendering/History/HistoryMetadata.java
Core/src/main/java/BarriEww/Core/Rendering/History/HistoryPlanDependency.java
Core/src/main/java/BarriEww/Core/Rendering/History/HistoryReservationKind.java
Core/src/main/java/BarriEww/Core/Rendering/History/HistoryReservation.java
Core/src/main/java/BarriEww/Core/Rendering/History/HistoryProductionState.java
Core/src/main/java/BarriEww/Core/Rendering/History/HistoryContentVersion.java
Core/src/main/java/BarriEww/Core/Rendering/History/HistoryRole.java
Core/src/main/java/BarriEww/Core/Rendering/History/HistoryRequest.java
Core/src/main/java/BarriEww/Core/Rendering/History/HistoryStorageRecord.java
Core/src/main/java/BarriEww/Core/Rendering/History/PersistentResourceRecord.java
Core/src/main/java/BarriEww/Core/Rendering/History/HistoryLease.java
Core/src/main/java/BarriEww/Core/Rendering/History/PersistentResourceManager.java
Core/src/main/java/BarriEww/Core/Rendering/History/HistoryDependencyCoordinator.java
Core/src/main/java/BarriEww/Core/Rendering/History/HistoryReservationBinding.java
Core/src/main/java/BarriEww/Core/Rendering/History/HistoryLeaseGroup.java
Core/src/main/java/BarriEww/Core/Rendering/History/HistoryGroupKey.java
Core/src/main/java/BarriEww/Core/Rendering/History/HistoryGroupRecord.java
Core/src/main/java/BarriEww/Core/Rendering/History/HistoryGroupVersion.java
```
