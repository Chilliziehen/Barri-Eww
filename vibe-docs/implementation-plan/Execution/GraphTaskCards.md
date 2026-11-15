# Graph 实施任务卡

> 全部状态为 **待实施**，不是本轮已修改代码。图模型与算法权威为[01](../CodeDesign/01GraphModel.md)、[02](../CodeDesign/02GraphCompiler.md)、[03](../CodeDesign/03FrameOrchestration.md)；取舍见[设计思路](../DesignRationale/01GraphAndPhases.md)。本文件给出可分派工作边界和退出证据，字段/签名不得另造近义版本。

## 分派与集成规则

生产 Java 根固定为 `Core/src/main/java/BarriEww/Core/Rendering/`，测试根固定为 `Core/src/test/java/BarriEww/Core/Rendering/`。下文“Graph/X.java”等路径精确拼接这两个根，不表示任意同名文件。现有代码迁移完整路径见[源码清单](../Inventory/CurrentCode.md)与[构建迁移](../CodeDesign/15BuildMigrationAndTests.md)。所有任务使用Java25，不新增record。

G04/G05/G06共同编辑同一个RenderGraphCompiler，必须同一agent顺序完成或显式交接后接力，作为一个可合并实现批次。G04/G05是该批次的内部检查点，不准为让阶段独立编译而加入总返回成功、抛UnsupportedOperationException或绕过正确性的production stub。G06以前不得宣称compiler已完成。其他任务可以在依赖已交付后并行；任何共享接口变更先更新SharedContracts及其权威章节。

资源registry/资产/history/Native协议仍由对应资源与执行任务拥有，本组通过已定义接口接线。发现接口缺失需落实其权威契约和owner实现后继续，不在Graph包复制一个假的registry或Native runtime。纯Java FrameRuntimeGateway测试fake只用于状态机测试，不能替代Native验收。

每卡交付均包含实际修改文件列表、对应测试结果、失败注入证据和尚未具备的环境能力。CI里SKIP硬件用例不是该用例通过。只完成类型创建或文档复述不满足退出条件。

## F01 · Foundation 值类型（Java 与 Native 镜像）

> 2026-11-15 所有者批准新增。此前 G01 与 R01 都写“基础任务已交付”，但 67 张卡中没有承担 `00Foundation` §2–§13 的卡；本卡补齐该缺口。权威设计为[00 基础类型](../CodeDesign/00Foundation.md)，取舍见[设计思路](../DesignRationale/05MigrationAndFoundation.md)。

**前置**：B01 完成（Java 包/目录与 Native namespace 已迁移，旧测试与 golden 全绿）。B01 未交付前不得修改既有 ABI 编码或 wire 数值。

**独占文件**（Java，均在 `Foundation/`）：`ResourceKind.java`、`ResourceHandle.java`、`ExecutionIdentity.java`、`CompletionToken.java`、`RenderingErrorCode.java`、`RenderingFailure.java`、`RenderingOperationException.java`、`RenderingLimits.java`、`FormatCapabilities.java`、`DeviceCapabilities.java`、`CancellationToken.java`、`CheckedArithmetic.java`、`CloseableLease.java`、`AccessMode.java`；测试 `Foundation/ResourceHandleTests.java`、`Foundation/ExecutionIdentityTests.java`、`Foundation/CompletionTokenTests.java`、`Foundation/RenderingErrorCodeTests.java`、`Foundation/RenderingFailureTests.java`、`Foundation/RenderingLimitsTests.java`、`Foundation/CheckedArithmeticTests.java`、`Foundation/DeviceCapabilitiesTests.java`、`Foundation/AccessModeTests.java`。

**独占文件**（Native，均在 `Native/include/BarriEww/Rendering/Foundation/`）：`ResourceHandle.hpp`、`ResourceHandleHash.hpp`、`ResourceKind.hpp`、`ExecutionIdentity.hpp`、`ExecutionIdentityHash.hpp`、`CompletionToken.hpp`、`RenderingErrorCode.hpp`、`RenderingFailure.hpp`、`RenderingLimits.hpp`、`FormatCapabilities.hpp`、`DeviceCapabilities.hpp`、`CheckedArithmetic.hpp`、`AccessMode.hpp`；测试 `Native/tests/Rendering/FoundationTests.cpp`。`ResourceRange`/`ResourceRangeKind`/`ImageAspect` 归 G01，本卡不创建。

**实现顺序**：`ResourceKind` 显式 protocol code 与未知值拒绝 → `ResourceHandle` 四字段校验与 value equality → `ExecutionIdentity` → `CompletionToken`（`isSameQueue`/`compareWithinQueue` 的跨域拒绝）→ `RenderingErrorCode`（1..18、`m_is_retryable_before_submission`、`fromProtocolCode`）→ `RenderingFailure`/`RenderingOperationException` → `CheckedArithmetic` → `RenderingLimits`（12 项默认值与 checked 校验）→ `FormatCapabilities`/`DeviceCapabilities`（`requireFormat`/`requireQueueOperations`/`requireSameDevice`）→ `CancellationToken`/`CloseableLease`/`AccessMode`。Native 镜像在 Java 语义冻结后按 09 的宽度规则实现，`*Hash` 只作进程内桶索引。

**失败/回滚**：纯值构造失败不发布对象；身份发行到 `Long.MAX_VALUE` 永久拒绝、不回绕；`CheckedArithmetic` 溢出转明确错误而非静默截断；Native 反序列化拒绝超出 Java 正数域的 unsigned 值；`RenderingFailure` 不携带跨语言 Throwable。

**测试与退出**：构造非法值、无回绕 identity、generation/序号比较无溢出、跨设备/跨队列 token 拒绝、retryable 标志与 `NOT_READY` 语义分离、跨语言数值上限一致、getter 不分配、无 record 隐式命名；Java 与 `FoundationTests.cpp` 均需在 B01 旧回归之上独立通过。本卡 VERIFIED 后，G01 范围代数与 R01 registry 才能引用这些类型，两处不得各自另造 `ResourceHandle`/`AccessMode`。

## G01 · 基础范围值与命名接口接线

**前置**：B01（P31命名/目录迁移按15建立可构建基线）与 F01（00 Foundation 值类型）完成。保留旧ABI数值、黄金数据和外部C symbol。


**独占文件**：`Foundation/ResourceRangeKind.java`、`Foundation/ImageAspect.java`、`Foundation/ResourceRange.java`、`Graph/GraphIdentityAllocator.java`；测试`Foundation/ResourceRangeTests.java`、`Graph/GraphIdentityAllocatorTests.java`。不改00已交付基础类型布局；若需补方法，与Foundation owner协调。

**实现顺序**：先枚举显式code/mask与未知值拒绝；再半开区间工厂的checked端点；实现overlaps/contains/intersection/subtract；最后实现完整getter、复制、equals/hashCode/toString和AtomicLong身份发行。错kind getter拒绝，不用未使用字段0蒙混序列化。image difference最多五块，不能用包围盒填洞。

**失败/回滚**：纯值构造失败不发布对象；ID一旦发行永不回退，包括后续事务失败。Long.MAX_VALUE处永久拒绝，不回绕到1。所有后续图模块复用这套range代数。

**测试与退出**：小网格独立逐元素oracle覆盖交/差/包含；buffer端点相接、极值溢出；深度模板aspect拆分；并发ID唯一、abort不复活。完成后资源与执行模块能共同引用Foundation范围，两个层次没有相互依赖Graph的替代range类。

## G02 · 图不可变模型、附件与多scope

**前置**：G01；04 ResourceDescription/ResourceUsage与05 MaterialSelectionSnapshot、03 PreparedDrawerConfiguration接口已明确。只依赖这些真实类型，不复制同名占位实现。

**独占文件**（均Graph）：`ResourceReferenceKind.java`、`InitializationAction.java`、`WriteCoverage.java`、`ResourceStorePolicy.java`、`AttachmentLoadPolicy.java`、`PassExecutionDomain.java`、`PassSideEffect.java`、`GraphOutputKind.java`、`GraphValidationException.java`、`ResourceReference.java`、`ResourceMember.java`、`ResourceNode.java`、`ResourceAccess.java`、`RenderArea.java`、`AttachmentConfiguration.java`、`PassAttachmentConfiguration.java`、`PreparedRenderingScope.java`、`GraphOutputDeclaration.java`、`HelperReference.java`、`RenderingDescription.java`、`RenderPassNode.java`、`PreparationDependency.java`、`PassOrderConstraint.java`、`GraphDefinition.java`、`PreparedPass.java`、`FrozenGraph.java`。Editor/transaction属于G07。

**实现顺序**：枚举与异常继承→引用/成员/集合→AccessMode约束→附件和scope→输出/helper引用→Pass/Definition→Prepared/Frozen值对象。所有列表/byte数组防御复制；GraphDefinition明确uploadPassIdentifier，非0必须定义序第一个TRANSFER Pass；Definition关系与CPU Prepare关系独立保存。PreparedPass持单个MaterialSelectionSnapshot、scope列表和动态output列表。

**特别约束**：只读depth/stencil LOAD生成READ；普通LOAD为READ_WRITE。CLEAR承诺完整mip范围初始化。一个Shadow Pass可有多个不重叠depth scope，default scope ID=passIdentifier；不能借单Pass只有一个depth字段的限制偷偷变成每light动态加Pass。ResourceNode成员删除不销毁GPU对象。

**失败/回滚**：构造不改变共享图，任何错误保留旧定义。ID/key重复、越界、非法READ_WRITE+CLEAR、只读depth却开启写、非法scope范围全部显式失败；GraphValidationException沿用RenderingOperationException的failure字段。

**测试与退出**：ResourceReferenceTests、ResourceNodeTests、AttachmentConfigurationTests、PreparedRenderingScopeTests、GraphDefinitionTests、FrozenGraphTests。测试外部集合修改不改变对象；稳定key3→5→2；两个scope同范围拒绝、三个独立shadow scope合法；无上传图id=0，伪造Upload Pass拒绝。输出一份已编译公共API清单供04/08/09比对。

## G03 · canonical资源与图输入合同接线

**前置**：G02；04 LogicalResourceRegistry/Snapshot真实实现及其generation/事务测试完成。Native尚非此任务前置。

**独占文件**：Graph模型中涉及资源验证的调用处，主测试新增`Graph/GraphResourceContractTests.java`；可扩展既有`Graph/ResourceReferenceTests.java`与`Graph/FrozenGraphTests.java`。04 Resources文件归资源任务，不能同时修改其身份分配器。

**实现顺序**：用Snapshot.canonicalize校验叶子→验证Description.validateRange/getUsage→展开共享Material/View为相同canonical handle→读取getInitialContentRanges内容合同→绑定execution/description/content版本。组合Material/Mesh不能假装image/buffer叶子。纯符号collection等全部provider结束后再展开。

**失败/回滚**：stale generation、不同registry、错误kind、超range、旧snapshot与新request版本混用立即拒绝；不得去latest查找“修好”旧帧。图abort不回退registry已经发布的控制版本，不关闭其他执行的snapshot。

**测试与退出**：同纹理被直接引用/材质引用仍同一身份；两个view重叠区间可见；旧snapshot在remove/resize后仍自洽；新资源initial空；仅部分有效不能当整图初始化；无Native完成token被存入Graph定义。资源agent确认接口/所有权一致后，compiler可用真实snapshot做纯CPU测试。

## G04 · 访问展开、分区和规范化

**前置**：G03。与G05/G06作为同一compiler实现批次，禁止其他agent并发修改同一文件。

**独占文件**：`Graph/ResourcePartition.java`、`Graph/GraphCompilationWorkspace.java`、`Graph/PlannedResourceUse.java`，以及`Graph/RenderGraphCompiler.java`中的validateDefinition/expandAndPartitionResources/normalizePassAccesses阶段；测试`Graph/ResourcePartitionTests.java`、`Graph/ResourceAccessNormalizationTests.java`。

**实现顺序**：合并Definition和PreparedPass动态outputs并校验名唯一→展开collection稳定key→canonicalize→按byte或aspect/mip/layer端点分区→计算初始有效范围完整覆盖→聚合同Pass同cell读写usage与来源→验证scope/format/feedback。规范化READ_WRITE只处理一次；PRESERVE_UNWRITTEN补旧值读取，CLEAR覆盖是明确初始化合同。

**失败/回滚**：先检查边界数量乘积再分配，MaximumResourcePartitionCount与MaximumResourceAccessCount分别受限。budget超限或矛盾init/store/coverage时丢workspace；不发布半FramePlan，不把不同write合同取最强FULL_RANGE蒙混。

**测试与退出**：随机小网格与独立oracle相同；两个分段不能授权中间洞；不同usage保留；同一Pass多个scope完整展开；readonly depth不成为writer；READ+CLEAR合并也拒绝未建模内部顺序。检查点产物由G06公共compile回归验证，当前不单独合并未完成compiler。

## G05 · 值来源、多writer与初始化证明

**前置**：G04。

**独占文件**：同一`Graph/RenderGraphCompiler.java`中的buildValueDependencies与相应workspace状态；测试`Graph/ValueDependencyTests.java`。其他阶段的字段新增必须记录到02，不另造共享状态Map。

**实现顺序**：按Definition顺序每cell先读pre-state→登记value predecessor→延迟保存内容错误→按writeCoverage/init/store更新validity和lastWriter→按outputs读取最终内容并登记根。ReadWrite不生成self edge。discard仍覆盖lastWriter，不能回溯到被丢弃前版本。

**失败/回滚**：活性尚未知时仅保存每Pass首个UNINITIALIZED_READ；类型/越界仍即时拒绝。output无效立即失败。任一工作阶段失败只丢CPU workspace，不改逻辑registry或设备状态。

**测试与退出**：完整写覆盖无效旧值；partial写依赖旧内容；LOAD读取旧值；CLEAR空场景仍定义；STORE DISCARD阻止后读；两个不重叠writer共同初始化完整输出；ReadWrite只有前驱无自己。G06完成后公共compile证明死错误可裁剪、活错误必失败。

## G06 · 活图裁剪、同步边与FramePlan发布

**前置**：G05；本任务是G04—G06整体compiler合并门。

**独占文件**：`Graph/HazardKind.java`、`Graph/PlannedPass.java`、`Graph/PassDependency.java`、`Graph/SynchronizationRequirement.java`、`Graph/ResourceLifetime.java`、`Graph/FramePlan.java`与RenderGraphCompiler剩余全部阶段；测试`Graph/PassCullingTests.java`、`Graph/LiveDependencyRebuildTests.java`、`Graph/DeterministicSchedulingTests.java`、`Graph/SynchronizationPlanTests.java`、`Graph/FramePlanAccessTests.java`、`Graph/RenderGraphCompilerTests.java`。

**实现顺序**：沿valuePredecessors保活→抛活Pass内容错误→只对活图重建RAW/WAR/WAW→image状态usage变化连接整个前读者组→加显式活Pass约束→稳定Kahn和环路径→生成入口/内部/出口需求→聚合含output finalUsage的寿命→完整不可变FramePlan一次发布。allowsAccess用range subtraction证明整个请求被覆盖。

**失败/回滚**：边数、分区、fragment全部有预算；拓扑冲突失败而不是重新选择writer。无native token写进计划；EXTERNAL_ENTRY不能自造已完成producer；纯外部出口无需转换才允许无Pass。没有同帧alias优化，没有假设timeline已启用。

**测试与退出**：A全写/B覆盖/输出保留B且裁A；活reader→后覆盖writer保WAR；被裁节点不残留indegree；read-read状态变更等待全部前读者；图随机插入顺序产出相同计划；静态小图参考解释器比较可见值来源。G04/G05所有测试联跑通过，≥90%门禁按15执行；三个阶段无stub/TODO，才能完成compiler任务。

## G07 · Prepare编辑事务与冻结发布

**前置**：G02、G03、G06。只串行Prepare，不引入共享编辑锁或Worker回调。

**独占文件**：`Graph/RenderingDescriptionEditor.java`、`Graph/GraphPreparationTransaction.java`；测试`Graph/RenderingDescriptionEditorTests.java`、`Graph/GraphPreparationTransactionTests.java`以及FrozenGraphTests补充。

**实现顺序**：owner/open/transaction身份校验→openPassEditor唯一性→provider范围内replaceResourceMembers→addAccess双列表规则→default/custom scope编辑→动态outputs→finish并入材质与全部scope访问→validatePreparedResult检查唯一返回对象→全provider完成后freeze绑定LogicalResourceSnapshot。finish成功后所有mutator拒绝。

**失败/回滚**：每次编辑先复制/校验/预算后单点替换；finish任一步失败不登记PreparedPass；freeze失败不允许修补并继续执行旧候选，必须close后新建。图abort只丢候选，不回退已发revision，也不关闭snapshot/asset/history owner。

**测试与退出**：非provider不能改集合；不同顺序provider结束仍可统一展开；手写READ_WRITE不重复；setAttachments多次不残留旧clear；多scope/材料/config输出冻结一致；同transaction假冒PreparedPass返回被拒；freeze后热更仅影响下执行。核对所有公开方法与03/11调用可编译。

## G08 · 执行identity、帧阶段和所有权收拢

**前置**：G07、G09；04/05/06资源/材质/history合同真实可用；08/09 Native接口可先通过精确测试gateway验证状态，但真实验收必须等Native任务完成。

**独占文件**（Execution）：`FrameContext.java`、`ResolvedPassContext.java`、`FrameStage.java`、`FrameAdvanceStatus.java`、`FrameAdvanceResult.java`、`GraphPreparationBaseline.java`、`FrameExecution.java`、`FrameReservation.java`、`FrameRuntimeGateway.java`、`NativeFrameRuntimeGateway.java`、`FrameCoordinator.java`。

**实现顺序**：身份预留占预算→Scene捕获后beginFrame消费一次→建立空history DAG节点→从已确认ResourceNode基线合并候选→串行Prepare/Freeze/Compile→确认基线→finish requests/Realize→BuildTasks→绑定全部history reservation→等待前驱ticket→enqueue复制→纯poll→显式owner安全窗口submit→receipt幂等登记→完成/取消/设备隔离分类收拢。

**失败/回滚**：begin失败Scene仍归调用者；双cancel预留幂等；replacement单链限次数且禁止重放已submit。registry控制发布、候选baseline确认、物理view发布分别记录。前提交取消释放候选；部分submit先登记receipt；deviceLost不markCompleted、不回正常池；presentation open token必须fallback/终端处理。ticket解析不确定先poll，不能重复submit批次。collectReleasedResources按资产旧版本/卸载/history三个队列collect→Native确认→ack，不把TRANSIENT当有独立logical retention。

**测试与退出**：FrameContextTests、FrameReservationTests、PreparationOrderingTests、FrameCoordinatorTests、FramePublicationFailureTests、FrameSubmissionGateTests、FrameCancellationTests、FrameReceiptTests、FrameDeviceLossTests、GraphResourceRetirementTests、LogicalOwnerReleaseTests。fake脚本断言enqueue/poll不submit、部分成功token保留、无owner双close；Native接线后验证Arena关闭和GPU延迟完成。所有阶段都能非阻塞返回WAITING，不在render线程等待自身后继。

## G09 · Helper版本注册与用户扩展入口

**前置**：G02；00异常与limits。编号不代表必须晚于G08；本任务可与compiler并行，G08实际依赖它。

**独占文件**（Extensions）：`PassExecutionHelper.java`、`PreparedDrawerConfiguration.java`、`PassExecutionHelperFactory.java`、`HelperRegistration.java`、`HelperRegistrationLease.java`、`PassExecutionHelperRegistry.java`；测试`Extensions/PassExecutionHelperRegistryTests.java`。14 ExtensionCatalog/Metadata不是此处另一套执行注册器。

**实现顺序**：定义prepare/buildTasks抛RenderingOperationException的接口→不可变Drawer配置契约→精确type/schema/revision factory→registration lease计数→register/acquire/retire/close。factory每执行返回独享helper；状态共享优化以后另立合同。

**失败/回滚**：factory构造成功后才retain；重复key拒绝，不替换旧factory；retire拒绝新acquire而旧lease仍可完成。close不卸载尚有活lease的ClassLoader，不关闭Native Pipeline。用户扩展不持queue、不Worker回调、不访问latest。

**测试与退出**：reload时旧配置调用旧实现；未知版本/不同schema清晰失败；factory抛错计数不增加；错误线程调用拒绝；retiring最后一个lease关闭才移除。准备和执行可以分别用用户定义helper/Drawer，同时所有资源访问仍经冻结子集验证。

## G10 · 上传producer与任务桥

**前置**：G08；04 ResourceUpload唯一ID、getUploadsForPass/sealUploadPass真实实现；05 prepareAssetResources；07 Native UploadPlan；08 appendUploadTask及09 UPLOAD协议已经交付。

**独占文件**：`Scene/UploadPassHelper.java`、`Scene/UploadDrawerConfiguration.java`、`Scene/UploadDrawer.java`；修改`Scene/RenderingGraphFactory.java`中Upload身份/CPU关系接线；FrameCoordinator只补对应既定调用。资源/Native owner的实现不能由此卡在另一个包复制。

**实现顺序**：图固定uploadPassIdentifier且Definition序0→Coordinator先捕获资产上传请求→每consumer Prepare只声明读并追加参数upload→CPU最后的Upload helper取快照、验证目标冲突、声明HOST_WRITE/TRANSFER_DESTINATION全定义写并seal→冻结uploadIdentifier列表→Drawer按上限分批appendUploadTask→Native依本执行UploadPlan解析私有staging。

**失败/回滚**：seal后追加拒绝；无Upload Pass却需要上传明确失败；同范围冲突不能按偶然插入顺序覆盖。Realize只复制数据/准备物理表示，GPU copy由显式任务提交。未提交取消不把资产标ready；部分提交仅登记实际上传receipt。上传目标初始化和consumer shader读不塞进同一READ_WRITE。

**测试与退出**：新增`Scene/UploadPassTests.java`与`Scene/UploadTaskIntegrationTests.java`；共享纹理只上传一次；CPU最后准备/GPU首先执行；host-visible和staging两路可见性；input bytes后改不污染Native；空上传Pass裁剪；上传失败/部分submit/上传成功而draw失败分别保留正确内容状态。实际资源回读一致后才能称上传桥完成。

## G11 · 图文档加载、纯数据边界和版本映射

**前置**：G07、G09；14 ExtensionCatalog与12受限AssetDocumentReader已交付；与Editor文件任务协作而不同时写其UI代码。

**独占文件**（Extensions）：`GraphDocument.java`、`GraphDocumentReader.java`、`GraphDocumentWriter.java`、`GraphDocumentMigrator.java`、`GraphDefinitionLoader.java`；数据`TestData/Schemas/GraphDocument.Version1.schema.json`、`TestData/GraphDocuments/DynamicDeferred.Version1.json`、`EmptyScene.Version1.json`、`InvalidCycle.Version1.json`；对应`Extensions/GraphDocumentTests.java`与`GraphDefinitionLoaderTests.java`。精确schema字段以14为准，并须能表达01 uploadPassIdentifier。

**实现顺序**：受限JSON读与重复键/深度/字节校验→schema/version精确识别→十进制字符串ID不经过double→文档稳定key映射本引擎allocator身份→精确helper metadata配置→形成资源节点模板和CPU/GPU关系→构造GraphDefinition→候选完整验证→只在执行边界替换。保存canonical编码确定性，迁移不能静默尝试多套解释。

**失败/回滚**：加载失败不改当前Definition；外部文档不能重新发旧runtime graph ID，不含裸Vk/descriptor/ResourceHandle跨运行值。动态成员由provider Prepare产生，资产引用保持稳定AssetIdentifier，持久/外部资源用受控语义解析。没有任意Java闭包或浏览器脚本执行入口。

**测试与退出**：往返不丢数组顺序；2^53以上标识精确；未知schema/扩展版本、重复provider、错误Upload身份、资源依赖环拒绝；旧执行保持原definition/revision；新候选通过G06编译。Editor→JSON→Core→保存对照可作为集成门，不能用Reader单测替代编辑器交付。

## G12 · 新动态通路的端到端clear

**前置**：G08/G10、07物理管理、08任务/09协议、10standalone设备owner；11场景快照和GeometryBuffer helper/Drawer已实现。目标是新动态链路，旧Version1清屏只保留回归对照。

**独占文件**：`Scene/RenderingGraphFactory.java`的createClearGraph接线；Core测试`Scene/ClearGraphIntegrationTests.java`，Native对应`Native/tests/Rendering/Execution/ClearGraphIntegrationTests.cpp`；可见demo接线按15明确拥有的既有demo文件修改。若需要专用Clear helper，必须先在11定义完整类型后再分派，不能在测试里塞production匿名实现。

**实现顺序**：选定空对象场景与合法颜色/深度附件→使用空GBuffer的完整scope clear实现最小producer→显式Readback Pass复制image到host-visible buffer并声明READBACK/HOST_READ出口做首轮验收→reserve identity/capture scene/Prepare/Freeze/Compile/Realize/BuildTasks/enqueue→确认录制完成后owner提交→查询真实receipt/completion→完成必要invalidate再读像素→下一执行改变extent/clear配置→验证旧视图仍存活。Presentation阶段使用独立符合颜色/alpha约定的GraphOutput接线，不把GBuffer的metallic通道当alpha。

**失败/回滚**：0个RenderObject仍必须clear；计划不能因drawCount=0裁掉输出producer。realize失败保留旧执行；录制失败未submit收拢；部分提交或present失败保留真实lease。每一步失败不得悄悄切回V1清屏然后报新架构通过。

**测试与退出**：至少连续两次动态执行的确定像素readback、resize旧backing延后退休、未提交取消、input Arena提前关闭、空场景clear实际GPU结果；deviceLost分支由明确注入测试覆盖。Native无验证层错误，真实环境不能运行时标未完成并保留纯CPU证据，不以SKIP代替。通过后才继续两Shader/GBuffer、动态Shadow、Lighting、TAA场景；不要求先实现JIT或任何命令缓存。
