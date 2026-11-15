# 资源、资产、材质与历史实施任务卡

> 本文件把已批准目标拆为可执行工作，不代替字段、接口与算法设计。仅在实施对应卡片时修改产品代码；本轮文档编写不表示模块已实现。每卡开始前读取CLAUDE、适用规约及链接章节，保留所有既有ABI值和golden；Java25和新命名规则适用于全部新增文件。总调度与跨组依赖以本目录总计划为准。

共同完成标准：声明/实现参数同名；每个新增顶层类型独立文件；跨边界注释为英文并列ThreadSafety/MemoryOwnership；所有结构化错误带execution/pass/resource上下文；生成器、解码器与测试同步修改。不得用“之后再补接口”完成一张有依赖的卡。纯值校验可以先用fake backend验证；涉及GPU正确性的卡必须保留真实驱动验收项，不以fake通过冒充硬件通过。

## R01 — 逻辑身份、登记事务与不可变快照

**前置依赖**：F01（`00Foundation` 的ResourceHandle、ResourceKind、ExecutionIdentity、RenderingLimits、CheckedArithmetic和错误类型）完成；R02的范围规范可先以已冻结接口编译，合入前必须联合测试。

**文件范围**：[04逻辑资源](../CodeDesign/04LogicalResources.md) manifest中的LogicalResourceRegistry、LogicalResourceRecord、ResourceEditTransaction、LogicalResourceSnapshot、ResourceVersionReference及typed descriptions；完整生产根为`Core/src/main/java/BarriEww/Core/Rendering/Resources/`。Foundation不重复实现。测试根同构`Core/src/test/java/BarriEww/Core/Rendering/Resources/`。

**函数实现顺序**：

1. 描述、完整版本引用的构造/防御复制/value equality及checked extent/byte计算；COMPOSITE不能冒充image/buffer。
2. registry槽位、代际、provider权限与单调身份allocator；create在把handle返回helper前永久消耗身份。
3. beginEdit及transaction create/replaceDescription/replaceContent/remove；候选容器与可见record分离。
4. commit先验证全部操作和引用闭包，再原子替换可见记录；abort只回滚内容，不能回滚已发generation。
5. freeze产生精确record快照；旧snapshot在replace/remove后仍返回旧描述与版本；Prepare只读lookup不能在冻结后懒登记。

**失败与回滚**：provider越权、重复remove、未知handle、generation overflow、容器预算不足均在publication前失败；候选handle即使被helper保存，abort后也永不重新有效。计数到顶永久隔离槽位。

**测试输入/观察**：同slot循环create-abort-recreate；旧handle误用；事务中第三个操作失败；旧snapshot迟到读取；描述/内容独立变化；跨registry/错kind；所有失败后已发布record和版本不变。

**完成门**：R01测试验证无ABA；所有状态/字段与04一致；没有Native分配调用；反复热更后的registry计数受控；R02联合测试通过。

## R02 — canonical叶子、派生范围与组合依赖

**前置依赖**：R01；01的Foundation.ResourceRange/AccessMode和checked range操作完成。只引用Foundation范围，不再定义资源侧同名range。

**文件范围**：04的CanonicalResourceReference、LogicalResourceRecord/Snapshot、ImageResourceDescription、BufferResourceDescription、CompositeResourceDescription；关联[01图模型](../CodeDesign/01GraphModel.md)与[02图编译](../CodeDesign/02GraphCompiler.md)。

**函数实现顺序**：

1. Image/Buffer whole-range与typed range包含验证，检查mip/layer/aspect与buffer byte对齐、加法溢出。
2. canonicalize验证view引用中已合成的leaf+范围，返回唯一leaf身份；派生BufferSlice在构造时checked合成父范围偏移。首版不支持独立alias handle，不在registry虚构任意alias链；已canonical输入幂等，错误kind拒绝。
3. 组合依赖遍历enumerateLeaves，检测cycle、深度与数量预算；共享Texture去重，但不同range不被错误合并。
4. getDescription/getDescriptionRevision/getContentVersion/getInitialContentRanges/getDependencies按同snapshot值读取；初始内容仅合同，不制造Native完成事实。
5. Graph Freeze使用统一canonical结果，保留访问mode、usage和初始化/覆盖语义。

**失败与回滚**：canonicalization为只读操作；错误不改registry。超预算停止遍历并报完整引用链，不能截断依赖集合后当成功。

**测试输入/观察**：两个Material共享Texture、nested buffer slice偏移、image相交mip/layer/aspect、越界view、循环组合、部分初始化、相同slot不同generation。图的RAW/WAR/WAW应识别同leaf重叠，不因不同Material入口漏边。

**完成门**：资源/图两组使用同一类型与canonical算法；反例验证无隐藏共享；ResourceKind扩展不会默认落入IMAGE分支；0.3 AS whole-object支持留在其专项能力任务，0.2必须明确拒绝。

## R03 — 资产异步加载、生成输入与依赖快照

**前置依赖**：R01/R02；12资产容器/decoder接口和选择的源格式可独立开发，合入时联验。

**文件范围**：[05资产材质](../CodeDesign/05AssetsMaterials.md) Assets manifest中的AssetIdentifier、AssetSource/Decoder、AssetContent、AssetRecord/Version、AssetLease/Snapshot、AssetManager及内容值类型；[12格式](../CodeDesign/12ShadersAndAssetFormats.md)提供具体解码器；16宿主提取只调用受控生成入口。

**函数实现顺序**：

1. 不可变content及完整依赖身份构造，bytes防御复制；AssetType注册白名单。
2. request去重、有界Executor作业与完成queue；loader只读/解码，不发布record。
3. publishCompletedLoads校验requestGeneration，处理WAITING_DEPENDENCIES、cycle/depth和精确版本pin，完整candidate后原子发布。
4. pinVersion及snapshot闭包；同执行同identity冲突版本拒绝，不能Map覆盖而混用。
5. publishGeneratedAsset同步入口复用同发布事务；无IO等待，所有依赖必须已published；成功更新generation防旧IO结果覆盖。
6. release/close、worker取消、完成queue满与Executor拒绝处理；关闭只影响CPU资产，不销毁GPU对象。

**失败与回滚**：新版本任何依赖/解析/预算失败保留旧published；新dependency pins全部归还；被取消generation的迟到completion只能丢弃。不得把pending AssetLease变成暗中追latest的可变窗口。

**测试输入/观察**：两人request共享一次IO，取消一人不影响另一人；完成queue满、拒绝作业、迟到completion、依赖cycle、重复reload；generated mesh本帧snapshot可见；generated失败保留旧版；snapshot关闭前旧版本不丢。

**完成门**：CPU published与GPU resident在API/状态中分开；所有依赖具有真实pin；资源pack/world代际过期输入由调用者拒绝；没有loader访问游戏活对象或Vulkan。

## R04 — 热更版本、驻留镜像与精确退休

**前置依赖**：R03；R07提供版本retention；09新增releaseResourceVersions/releaseLogicalResources契约完成；08真实receipt接口固定。

**文件范围**：05 AssetResidencyState/Record、AssetUploadLedger、AssetManager.collectUnreferencedVersions、MaterialSystem资源版本映射和释放队列；04 ResourceVersionReference；07 GraphicsResourceManager释放接口；[09边界](../CodeDesign/09ForeignFunctionProtocol.md)op16/17新增协议。

**函数实现顺序**：

1. 登记每AssetVersion实际叶子的handle+descriptionRevision+contentVersion；注册时捕获，释放时不能查latest。
2. UNSCHEDULED→PREPARED→SUBMITTED→COMPLETED镜像，SUBMITTED只能由逐batch receipt覆盖必需上传范围推进。
3. cancelExecutionResources保留已提交区间与token，只撤未提交候选；不同执行看到PREPARED不能伪造readiness。
4. AssetManager仅在版本非published且全部snapshot/dependency pins归零后产生释放事件。
5. collectReleasedResourceVersions返回未消费快照，Native成功后ack；whole identity卸载使用另一接口，热更不能全handle撤保留。
6. Native按精确版本撤retention，仍等recording/cache/GPU完成；重复正确release幂等，不同代际不可误匹配。

**失败与回滚**：FFM失败保留待确认队列；已成功submit不能被CPU上传失败回滚；新设备使旧驻留镜像失效但CPU资产保留。旧FrameResourceTable不改mapping。

**测试输入/观察**：连续数千版本热更、旧snapshot迟到realize、部分上传后取消、重复receipt/重复release、Core长时间不poll、设备代际切换、两个材质共享同Texture版本。记录live/retired峰值，最终稳定回落。

**完成门**：没有“永远留到卸载”的无界旧版本保留，也没有“新内容发布即销毁旧backing”；Native先记账再公开receipt得到集成验证。

## R05 — 材质用途选择、反射与场景资源登记

**前置依赖**：R02/R03；12 Shader manifest与Native独立反射；07/09绑定和pipeline语义接口；11 SceneSnapshot接口。

**文件范围**：05 Materials全部值类型与MaterialSystem；MeshDrawPart/ExpandedMeshContent/MeshResourceMapping；07 Bindings描述；12 ShaderReflectionValidator；11 Scene只消费冻结选择。

**函数实现顺序**：

1. ShaderStageProgram列表、ShaderUsageImplementation用途、schema/通道/renderState及实例/对象覆盖值校验。
2. registerAssetResources按依赖拓扑登记稳定叶子/组合；expandMesh按已登记布局的stride转换为non-indexed表示并生成drawParts，检查乘法和上传预算。m_mesh_resource_versions按AssetVersionReference保留每版immutable mapping，m_latest_mesh_versions只是控制索引；prepareAssetResources幂等复用登记并追加当前execution上传。
3. capture从Scene的AssetSnapshot取精确版本；select合并base→instance→允许object覆盖，按用途解析完整shader可达叶子访问。
4. MaterialSelectionSnapshot聚合per-pass结果；getAccessDeclarations保留mode/usage/覆盖，getSelections稳定排序。
5. describeRepresentation建立参数+纹理+sampler+layout+完整stage pipeline请求；Native PipelineCache最终反射实际program与声明比对。
6. SceneExtractor/Prepare用getMeshResources(assetSnapshot.getVersion(meshIdentifier).getReference())取得精确draw parts/stride并冻结入GeometryView/DrawPacket；Drawer仅消费冻结firstVertex/count，不读latest，不把源MeshPart首索引直接当源顶点偏移。releaseAssetVersion只删已无pin的精确mapping，不能撤新版本或仍被旧snapshot引用的映射。

**失败与回滚**：缺必填通道/错误shaderstage/隐藏binding/不兼容参数schema/不支持pipeline能力拒绝候选；已声明fallback可重新Prepare，BuildTasks不能换latest。MaterialSnapshot借AssetSnapshot，不增第二个close协议。

**测试输入/观察**：同物体Shadow/GBuffer不同shader与通道；共享Texture唯一canonical叶子；storage读写非SAMPLED；材质实例不改共享基底；源index重新排列、多个part、数组binding elementIndex；mesh热更改变part数量/stride而旧snapshot仍选旧版，精确getter返回各自映射、重复登记旧版不降级latest、释放旧版不影响新版；native反射发现manifest漏binding必须拒绝。

**完成门**：一次真实draw通过参数与纹理得到预期像素；无GPU上传发生在DescriptorPool；材质长selectionID与dense index无截断；普通descriptor基线不依赖GPU全局材质数组。

## R06 — 上传请求、参数数据与显式producer

**前置依赖**：R01/R02/R05；01 PreparationDependency、03 Prepare顺序；08 UPLOAD任务和09 ResourceUpload128；12固定参数布局。

**文件范围**：04 ResourceUpload/Kind、ResourceRequestBuilder/Batch/Entry；05 AssetUploadLedger；07 ResourceUploadPlan/PreparedResourceUpload；11 UploadPassHelper/Drawer与参数writer；08 Worker上传录制。

**函数实现顺序**：

1. uploadIdentifier发行、target/range/pitch/bytes/declaredPassIdentifier完整校验与防御复制。
2. ResourceRequestBuilder先收集所有asset/material/object/view/light上传；所有产生请求的helper CPU Prepare先于UploadHelper。
3. UploadHelper用getUploadsForPass预览，声明TRANSFER_DESTINATION/FULL_RANGE后sealUploadPass；GPU顺序Upload必须在consumer前。
4. finish(FramePlan,LogicalResourceSnapshot)核对每项upload对应唯一显式producer与目标覆盖；consumer只声明实际shader读。
5. Native同步复制自有字节，创建staging/mapped候选；getUpload(uploadID)解析唯一source/destination/declaredPass。
6. Worker UPLOAD task只录制这些操作；HOST_WRITE已memcpy仍需visibility/提交合同；真实receipt才更新Asset/history生产事实。

**失败与回滚**：sealed后追加失败；无UploadPass而实际需要上传时在registry publication前失败；image pitch与byte预算溢出拒绝；Native staging失败无部分表；copy提交后失败保留staging至真实完成。

**测试输入/观察**：一个请求遗漏producer、重复ID/错Pass、多mip/rowPitch、非coherent flush、参数相邻slice不越界、先关闭Java arena后异步录制仍正确、取消前后staging保留差异。

**完成门**：真实GPU回读纹理/参数通过；Realize不提交也不暗加copy；每个实际upload能在冻结图和任务中追到其producer；descriptor更新与字节上传明确分离。

## R07 — Native backing候选、借用与退休权威

**前置依赖**：R01/R02；00 Native身份/limits、09 OwnedFrameRealizationInput解码；08 CompletionTracker接口。

**文件范围**：[07物理资源](../CodeDesign/07PhysicalResourcesBindings.md) Resources manifest；旧VulkanImageTable/BufferTable/ImageViewTable抽出逐对象机制并保留Version1适配。借用设备仍由VulkanContext/10宿主拥有。

**函数实现顺序**：

1. ResourceBacking/BackingLease显式recording lease计数、atomic退休请求和完整身份；所有destroy在owner线程。
2. createBacking依次validate→create→requirements→allocate→bind→map/address；每一步立刻放入候选清理。
3. view/slice创建与父lease；构造完整FrameResourceTable候选，所有CPU容器与发布map容量先准备。
4. registerExternalResource固定generation/layout/queue合同、唯一canonical身份；requestDetach停止未来resolve，全部lease/token退出后才告知可销毁。
5. publish表和版本links，失败只撤本次候选；旧表不原地改向新backing。
6. collectRetired按owner retention、recording/cache leases、全部真实token完成合取；device loss隔离；池复用新wrapper/新backing身份转移实际对象唯一所有权。

**失败与回滚**：逐Vk调用/容器分配注入失败；borrowed image绝不VkDestroy；pool取出失败保持原owner；新backingID即使取消仍消耗；多版本表同时存在不能双重销毁。

**测试输入/观察**：resize后旧表resolve旧image；多材质同texture只一leaf；deviceAddress不可用拒绝；pending CPU录制未submit仍保活；GPU完成而cache还保留不销毁；detach阻塞原因可诊断；设备丢失不入正常池。

**完成门**：旧V1回归/golden不变；每个真实对象只有一个分配/销毁owner；所有失败点零泄漏；不依赖shared_ptr.use_count推测安全。

## R08 — FrameResourceTable、descriptor与Pipeline闭环

**前置依赖**：R05/R06/R07；09材质/绑定/pipeline编码与08 Worker结果lease。

**文件范围**：04 FrameResourceView、05 ResolvedMaterial/ResolvedTextureBinding、07 NativeResolvedMaterial/FrameResourceTable，以及Bindings完整manifest；旧push-only PipelineTable保留适配。

**函数实现顺序**：

1. BindingLayout/Slot/Sampler/PipelineDescription typed校验及显式wire映射；unsupported字段拒绝不丢弃。
2. Layout/Sampler/Pipeline候选缓存，完整key包含stage bytes/entry/interface/attachments/sample/geometry/state，反射先于driver创建。
3. resolve parameter/texture range到固定backing与view，建立稳定BindingPlan和dense materialBindingIndex。
4. owner预物化默认BindingView，Worker优先共享；可选worker-private BindingContext仅用自身预留pool/scratch，不修改已发布table。
5. RecordedTaskResult携实际binding/pipeline leases；SubmittedBatchLease延续到completion；descriptor页不因CPU录制完成就reset。
6. Java FrameResourceView验证返回表索引并只读lookup；close只撤本方owner，不破坏Native执行或cache。

**失败与回滚**：pipeline/layout/pool/update任一步失败撤候选引用且旧cacheentry不改；pool capacity不足提交前拒绝；Shader相同但附件格式不同不得错误命中；dense index检查范围，禁止long窄化。

**测试输入/观察**：多帧同时使用同材质旧新Texture、sampler-only descriptor、数组element、buffer slice移动、shader接口改版、page reset时尚pending、cache关闭输出等价。

**完成门**：baseline普通descriptor真实采样绘制通过；Worker内不编译pipeline、不访问Java资产、无不受控每draw分配；所有GPU引用可追到table或recording result lease。

## R09 — actual-state、同步实例与提交后无失败记账

**前置依赖**：R07/R08；02逻辑同步要求；08显式宿主提交门/SubmissionBatchDescription/CompletionTracker与10安全queue窗口。

**文件范围**：07 ResourceStateRecord/BarrierDescription/SynchronizationPlan/SynchronizationInstance/StateTracker，GraphicsResourceManager包装；08 SubmissionCoordinator委托07 ResourceStateTracker建立owner同步primary。

**函数实现顺序**：

1. usage→layout/stage/access映射及按backing+range的accepted状态分区，保留所有reader/writer scope；预算不足拒绝。
2. Realize prepare仅生成不可变内部用途/入口要求/出口模板，不能把本时刻跨执行source固定成未来事实。
3. 实际前驱receipt齐全后prepareSubmissionSynchronization(table,batch,actualUses,resolvedDependencies)，从当前accepted事实实例化pre/post barrier候选。
4. Coordinator自己的pool录制同步primary；不插入Worker已关闭primary，也不修改FrameResourceTable。
5. prepareSubmittedUseCapacity预留所有receipt/use/state分区空间；validate候选source仍兼容；driver成功后CompletionTracker→commitSubmittedStates→recordSubmittedUse→公开receipt，全段不分配失败。
6. source单独变化只重新实例化同步包；任务内部假设/queue ownership不兼容才取消未提交任务并重新规划。失败批次不推进accepted状态。

**失败与回滚**：同步primary录制失败释放候选；提交失败abandonPendingSubmission；部分成功保留前缀真实状态/token；device loss隔离；任何不存在的前驱token不进入等待。

**测试输入/观察**：两帧提前Realize而前帧随后提交、same-layout不同access、多个reader后写、不同range、宿主重新接入、旧同步实例过期、partial-submit、提交后Core延迟poll。观察正确barrier而非仅queue顺序。

**完成门**：常见history多帧不因正常accepted推进强制整帧重录；真实GPU延迟WAR/WAW回读正确；driver接受后所有账本更新都保证noexcept且故障注入无法制造无记账提交。

## R10 — 单张history、未提交reader与writer预留

**前置依赖**：R01/R02/R07/R09；03 frame取消ledger；08真实receipts及ExecutionDependency。

**文件范围**：[06持久历史](../CodeDesign/06PersistentHistory.md) single history类型、PersistentResourceManager、HistoryDependencyCoordinator/ReservationBinding；03 FrameContext/Coordinator接入；07真实完成/退休。

**函数实现顺序**：

1. key/metadata/generation/storage/content版本值类型；业务生产epoch不等同registry内容版本或frameSlot。
2. acquire先选最近已真实submit的兼容内容，再检查目标全部旧readers/writers；原子登记read+write reservation及无环计划依赖。
3. BuildTasks后读取getReservations，映射每项到全部实际batch；空batch表示明确未用，仅撤该reservation和精确DAG关系。
4. getEnqueueOrder拓扑接入已注册ticket；resolveDependencies生成前后实际batch三元关系，不生成未来token。
5. commitSubmittedUses按receipt/range逐项转换预留为真实使用；只有全部必需写范围提交才发布metadata+content。
6. cancel/partial-submit/invalidate/releaseScope/deviceLost分别收拢；collectUnusedHistoryVersions和Native待确认release队列有界回收。

**失败与回滚**：acquire候选失败无半条预留/边；已发行身份不回滚；前驱取消传播未提交依赖，已接受使用不抹除；槽预算不足延迟/取消，不能阻塞等待同线程未来工作。

**测试输入/观察**：2槽3帧、acquire后尚未enqueue的reader、两个待写者、前驱无ticket/有ticket无receipt、单lease多batch、重复receipt、切镜/resize/device loss；frameSlot顺序不同仍选正确producer metadata。

**完成门**：完整RAW/WAR/WAW映射及取消传播测试；真实GPU覆盖测试通过；未提交reader受保护；作用域销毁后逻辑retention与物理backing最终回落。

## R11 — 多角色history原子生产组

**前置依赖**：R10；11/12 TemporalAntiAliasing COLOR+DEPTH需求与R32_FLOAT能力扩展。

**文件范围**：06 HistoryRole/Request/GroupKey/GroupVersion/GroupRecord/LeaseGroup、PersistentResourceManager group overload；11 group取消ledger；12两history storage输出。

**函数实现顺序**：

1. acquireHistoryGroup预检同world/camera/view/effect、唯一role、所有规格/预算；从同一完整GroupVersion取所有read角色。
2. 一次构造并提交全部read/write预留及DAG边；单张入口不能独立更新已归group的role。
3. bindSubmissionBatches对整个group一次验证；因weight=0初始化时只撤空read，保留实际writes。
4. commitSubmittedUses(group,receipt)累计每role范围与token；全部required roles写成功才原子发布productionEpoch+metadata。
5. cancelUnsubmittedUses(group)收拢未提交部分；已写COLOR而DEPTH失败保活COLOR但不发布混帧group。
6. group失效/旧版本回收与single共同storage规则，不能建立第二物理池。

**失败与回滚**：第二role预算/登记失败撤第一role候选；组提交点之前无可见半组；单role错误不能把旧depth与新color拼成有效history；present失败只改变业务采用策略不删除物理事实。

**测试输入/观察**：两个角色分不同batch、receipt乱序/重复poll、COLOR成功DEPTH失败、只有DEPTH resize、两个CPU候选读取同epoch、透明/运动epoch不匹配仅写初始化；有效group全部角色的metadata/productionEpoch必须相同。

**完成门**：TAA两storage真实输出、disocclusion用对应历史深度；不支持R32_FLOAT storage时在Prepare选择已声明关闭路径；partial-submit后下一帧选择旧完整组或初始化而非混组。

## R12 — 资源生命周期压力、故障注入与回归收敛

**前置依赖**：R01–R11，08/09/10完整动态闭环，11/12可观测场景。此卡不是把先前测试延后；各卡已带局部测试，本卡验证组合行为。

**文件范围**：各章明确测试目录；综合场景放`TestData/Rendering/`与Native/Core渲染集成测试，诊断指标复用14而不另造第二套完成权威；CI入口与覆盖率由15统一接入。

**执行顺序**：

1. 固定seed驱动多相机/可变光数/材质热更/texture resize/对象增删/多mip范围，记录每帧实际访问、选择版本、receipt和退休事件。
2. 系统性注入每个create/allocate/map/view/layout/pipeline/容器分配失败；分别在Prepare、Realize、recording、driver submit前后取消。
3. 延迟reader、令Core暂不poll、限制history槽、限制descriptor预算；验证无提前覆盖/销毁和无永不signal等待。
4. 连续数千资产版本与history代际更替，再停止需求、drain、释放作用域；所有live/retired计数回预期基线，borrowed宿主对象未被destroy。
5. device loss隔离及新设备初始化；外部detach协议和presentation tail读取world output完成后才归还slot。
6. 开关池/普通descriptor缓存/局部命令缓存进行等价对照；先验证画面/访问/退休，再报告性能，不能用命中率代替正确性。

**回滚/定位输出**：每个故障记录完整execution、logical版本、backing版本、pass/batch/receipt/token；允许更保守等待，禁止丢错误当成功。失败保留最小重放输入，不将本机地址写入golden。

**完成门**：Java/C++要求的覆盖率及现有测试通过；旧V1字节golden不变，新0.2协议双端相同；至少一条真实Vulkan链从资产→上传→descriptor→shader→history→呈现尾段→安全退休通过；能力不足的机器明确标记未验硬件项，不伪报全部完成。没有无限增长的版本、lease、descriptor页、未完成计划节点或待确认释放队列。

## 卡片交付格式

每次实施交付应列：实际新增/修改文件；完成的函数与原设计差异；通过的单测/失败注入/真实GPU测试；仍需硬件或其他卡片的具体阻塞；Native对象与Core版本最终计数。只有本卡完成门全部满足才标完成；接口被其他卡先行实现时复用并补联验，不能因文件已存在跳过语义验证。
