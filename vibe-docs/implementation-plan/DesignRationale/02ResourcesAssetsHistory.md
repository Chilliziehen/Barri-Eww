# 02 资源、资产、材质与历史的设计思路

> 对应代码设计：[逻辑资源](../CodeDesign/04LogicalResources.md)、[资产材质](../CodeDesign/05AssetsMaterials.md)、[持久历史](../CodeDesign/06PersistentHistory.md)、[物理绑定](../CodeDesign/07PhysicalResourcesBindings.md)。本文解释状态和取舍，不建立第二套公共接口，也不宣称目标功能已实现。

## 1. 把“是什么”“是哪一份内容”“这次用了哪个对象”分开

AssetIdentifier是跨加载、文件路径变化和编辑的内容身份。ResourceHandle是运行时类型化逻辑身份，包含registry/slot/generation。contentVersion描述同一身份的内容修订；descriptionRevision描述尺寸、格式、依赖等规格修订。backingIdentifier/backingGeneration是实际设备表示。ExecutionIdentity把一次冻结选择与具体帧尝试关联。CompletionToken只记录Native真正接受的队列提交。

这些字段不能合成一个frameNumber。Texture像素更新可能不换backing；resize可能保持ResourceHandle而换backing；两个在途帧可以分别引用同一个资产的两个内容版本；一个取消帧没有GPU token但仍曾把handle返回给用户。每个事实更新的时刻不同，混成一个计数将使缓存和销毁同时失真。

成本是更多比较和诊断字段。降低成本应通过批量编码、稠密索引和版本签名，而不是删除语义。帧内slot仍很有用，但只能是本次交付对稳定handle的局部映射，不能复用为持久资产身份。

## 2. 身份消耗与内容事务不能一起回滚

ResourceEditTransaction返回给helper的新句柄可能逃逸，被保存到下一帧、闭包或编辑器。即使本次事务取消，未来复用相同slot/generation也会使这个旧候选句柄突然变合法，产生ABA。因此身份allocator单调消耗，publication事务只回滚可见内容。取消可以归还槽位，但下次必须更高generation；计数到顶永久隔离。

替代方案是禁止句柄在commit前逃逸，但用户helper契约无法证明这一点；仅靠Debug断言不够。使用永不复用全局序列也可正确，但长期运行会扩大索引空间。当前slot+generation兼顾稠密性与安全，代价是取消仍消耗代际，需要显式溢出处理。

旧snapshot保存immutable records，所以删除registry当前记录不会改掉旧帧的逻辑事实。Native物理对象又由自己的lease保活，Java snapshot和GPU寿命不会互相伪装成对方。

资产驻留还需要精确版本retention：新内容发布不能立刻回收旧内容，因为旧AssetSnapshot可能尚未进入realize；全部旧版本永远留到资产卸载又会让长期热更耗尽预算。Core在旧snapshot和依赖pin全部退出后，发送logical handle + descriptionRevision + contentVersion的版本释放，Native再等待自己的recording/cache/GPU条件。两层条件分别回答“未来还可能请求旧内容吗”和“当前设备工作还在使用吗”。

## 3. Prepare、逻辑Freeze和物理发布为什么有三个边界

Prepare需要读取场景、资产和history来决定资源数量与shader用途。此时允许编辑候选描述和声明上传。Freeze固定这些依赖后，图才能正确分析生产、读取、生命周期和同步。Native realization再依据完整计划创建或复用实际对象，最后发布FrameResourceView与稳定BindingPlan。

把物理创建放在helper里，会让多个helper争夺allocation/旧代销毁权；把所有创建留到Worker又会晚于图分析，新增上传与读写无法排序。三阶段的成本是暂存候选需求、两类验证和可能重规划；得到的是明确的失败边界：逻辑准备失败不碰GPU，物理候选失败不污染旧FrameResourceView，Worker不读取全局latest。

图内上传和初始化必须先声明。Realize发现缺失producer时返回重规划，不能利用“实现细节”偷加copy。否则“图已经证明安全”和“后端实际操作了另一组资源”可以同时发生。

## 4. 逻辑描述用typed对象，物理表示允许组合

ImageResourceDescription与BufferResourceDescription有不同范围、单位、用途和能力检查；用一个充满可空字段的通用字典会把错误推迟到录制。CompositeResourceDescription仅表示Material/Mesh逻辑组合，不允许当作image范围读写。

Material不是一张材质贴图。它的GPU表示至少包含参数BufferSlice、多个Texture/View、Sampler与BindingPlan；shader/Pipeline又是另外的对象缓存。共享Texture通过同一canonical leaf保留共享身份，View附加range；不同Material不能因不同入口而把同一image当成无冲突资源。

代价是Prepare需要展开组合依赖。第一版可保守覆盖实际用途的可达资源集合，再由BuildTasks剔除对象。保守集合降低并行度和裁剪力度，但正确；省略未知bindless访问不属于保守优化。

## 5. Asset状态各自解决什么问题

| 状态 | 必要性与允许动作 | 退出/失败条件与成本 |
| --- | --- | --- |
| UNREQUESTED | 身份已知但无人要求内容；不耗IO | request后进入QUEUED；不强制常驻全部资产 |
| QUEUED | 有需求但等待有界loader预算 | executor拒绝必须回滚需求作业状态，不能永久假LOADING |
| LOADING | 正在读/解码，只产生候选 | worker不能写主record；完成队列带generation防迟到结果复活旧请求 |
| WAITING_DEPENDENCIES | 本体已解码但shader/纹理等依赖尚未完整 | 检cycle/depth；成本是候选内存与依赖lease，需预算 |
| PUBLISHED | 一整套CPU版本及依赖已通过校验 | 可被未来AssetSnapshot选择；不表示GPU上传完成 |
| RELOADING | 新候选工作期间旧完整版本继续可用 | 失败保留旧版；内存短时同时容纳两版，优于发布半新接口 |
| FAILED | 首次内容无法成立或没有合法fallback | 诊断/显式retry；失败不得静默指向默认槽位 |
| RELEASE_REQUESTED | 长期owner不再需要，等待版本/依赖pin退出 | 不直接free GPU；成本是延后回收和可观测的待释放统计 |

采用不可变版本，而不是给共享Material原位换shader，再随后改参数布局，因为在途帧可能在两步之间读取。原子发布不是说所有资产同时永远一个全局版本，而是一个依赖闭包中的配套版本必须一致。

后台只做IO/解码，协调线程发布和登记逻辑资源。这样无需让每个shader属性读取都持锁，用户也不会在Worker里遇到不可预测文件读取。代价是热更可能晚一个发布边界可见，这是明确、可测试的延迟。

已由宿主复制的chunk、实体geometry和纹理像素通过publishGeneratedAsset同步生成候选，再复用同一依赖/版本事务。强迫这些内存数据绕文件线程会人为增加一帧缺失；直接交裸像素给Native又会绕过生命周期。生成入口只省IO等待，不省schema、依赖pin、预算和新版本发布检查。

## 6. 材质、实例、对象覆盖与每Pass选择

共享RenderMaterial保存共同参数和通道。MaterialInstance只保存局部覆盖；MaterialObjectOverrides保存允许的对象差异，transform等高频场景数据仍归Scene。把每个对象都复制成独立完整材质会增加纹理引用/布局/绑定缓存压力；直接编辑共享材质又会污染所有对象。覆盖层使两种操作保持可区分。

同一材质的Shadow、GBuffer、Forward可以使用不同stage程序和通道子集。ShaderUsageImplementation因此保存StageProgram列表：graphics由vertex及按契约需要的fragment组成，compute恰一compute；不能用单个byte blob假装能描述所有graphics stage。

MaterialSelection是本次用途与覆盖后的单条选择；MaterialSelectionSnapshot把本Pass所有选择、访问和版本固定下来。它不负责资产加载，不拥有第二份GPU状态。BuildTasks可以减少候选，但不能从AssetManager拿“更新的shader”与旧参数混合。成本是每帧选择数据；可以按内容/接口/用途/覆盖签名局部缓存，不能将图变化与材质变化合成一位dirty。

## 7. 物理状态和所有权

| 状态 | 为什么保留 | 能做与不能做 |
| --- | --- | --- |
| CANDIDATE | realization事务尚未发布，可能失败 | 可以回滚新建对象；不能让Worker取得半表 |
| PUBLISHED | 已被某FrameResourceTable稳定引用 | 可授予合法新lease，不原地改变view/backing映射 |
| RETIRING | 未来需求撤销，但旧CPU/cache/GPU还在使用 | 只等待与收拢，不能立即归池 |
| POOLED | 全部使用结束且规格对象可复用 | 内容按新执行重新初始化；旧像素不意味着valid |
| QUARANTINED | device loss或不可恢复状态，正常完成证据不成立 | 隔离到设备teardown；不能当普通完成资源进入新设备池 |
| DESTROYED | 实际设备对象/本方派生对象已释放 | 不再resolve，opaque token/代际校验拒绝旧引用 |

Logical owner选择保留期限，GraphicsResourceManager执行实际分配与销毁；这不会导致两套authority。AssetManager和PersistentResourceManager都不能直接调用VkDestroy。外部borrowed对象仍由宿主owner释放，本系统只负责自己的View/descriptor及借用期间的访问合同。

CPU lease与GPU token分开：还没submit的录制工作已经捕获句柄，只有GPU完成跟踪不足以保住它；相反，Java wrapper关闭也不代表GPU已经结束。独立CPU使用计数排除manager注册表自身shared_ptr，让回收条件明确，不靠use_count的偶然值推理。

## 8. 为什么先独立allocation与普通descriptor

当前代码已有逐对象VkAllocateMemory和表级RAII回滚，可以抽成单对象机制，先完成正确代际、快照与退休。第一阶段不做同帧内存别名，避免把生命周期分析、队列顺序、memory compatibility与内容初始化一次性绑死。后续池化只复用已安全空闲对象，再引入子分配；收益可单独测量。

普通descriptor能在不依赖descriptor indexing能力的设备上建立Material采样闭环。BindingPlan在realization固定layout/资源/range/version；默认绑定可提前物化，Worker可在私有预留pool中生成task-local BindingView。后者减少集中分配压力，但增加pool分片与尾部碎片；必须验证容量、禁止覆写pending set、保留lease。

DescriptorPool只存descriptor，不传输纹理内容。把upload、update descriptor、bind descriptor、draw混成一个动作，会漏掉upload producer及staging生命周期。把这些独立成明确操作，才能分别计量和同步。

Pipeline cache需要包含shader stage set、布局、geometry接口、附件format/sample、depth/blend/cull等状态。仅以shader id作key可能把透明与不透明、单采样与多采样、不同MRT编码混合。完整key代价较大，加载/Prepare时计算稳定hash并做完整相等核验即可，不应在逐draw反射字符串。

## 9. History不是frameSlot轮换

frameSlot用于CPU scratch、command pool和fence复用；history version保存特定视图/算法的内容及metadata。“最近有效历史”来自真实成功生产，不来自CPU尝试或present次数。取消帧没有新producer，present失败但GPU写已submit仍有真实物理使用。

| History状态/事实 | 必要性 | 正确推进条件 |
| --- | --- | --- |
| INVALID | 首帧、切镜、尺寸/算法变化时旧像素不匹配 | 显式初始化producer，而不是池命中 |
| READ reservation | Prepare已选旧内容但尚未submit | 必须立刻阻止后写覆盖；submit后转真实reader token，cancel后释放 |
| WRITE reservation / RESERVED | 当前计划承诺将使用目标，防两个计划争抢 | 检旧reader和writer，必要时建立无环计划依赖 |
| PARTIALLY_SUBMITTED | 一部分批次已真实接受，其余未接受 | 已接受部分保活，不发布完整有效历史，不整体回滚 |
| PENDING_PRODUCER / SUBMITTED | 必须写范围已提交，但GPU未完成 | 后继可以选择，并接入真实producer等待 |
| AVAILABLE / COMPLETED | producer完成事实明确 | 仍需保护后继reader，不能因为available就无序覆盖 |
| CANCELLED | 只有未提交候选效果被撤销 | 移除未提交预留，取消依赖尚不存在效果的后继 |
| INVALIDATED | 业务或设备有效性失效 | 停止未来选择，保留已存在CPU/GPU使用到其正确终点 |

只有完成token不够：一个尚在BuildTasks中的reader还没有GPU token，后来帧若直接复用同history槽，会覆盖它即将读取的版本。acquire必须原子登记reader与writer。未提交计划依赖是CPU DAG，只有前序实际submit后才能转成GPU依赖；不能创建一个没有任何提交会signal的虚假token。

第一策略优先选择无冲突slot，预算内可增加存储。有限池需要等待/依赖时，Core按DAG拓扑enqueue，Native只引用已注册前序ticket并在宿主安全提交窗口检查receipt。DAG周期检测与取消传播有管理成本，但比CPU阻塞等待同线程未来工作可终止且可诊断。

## 10. TAA Color/Depth必须原子成组

完整disocclusion检查需要历史颜色与历史深度对应同productionEpoch及相机metadata。如果分别查询两张“最新”图，一张生产成功、另一张失败时会得到N与N-1混合，错误可能只呈现为难复现的ghosting而非校验错误。

HistoryLeaseGroup先选择一个完整HistoryGroupVersion，再取得所有role读版本；所有写预留统一检查/发布。receipt可逐批到达，但只有全部必需role的写都被接受才原子发布新group。某role失败不会把已提交的另一role销毁，也不会把旧role补上拼成有效组。

代价是部分成功的存储暂时不能作为完整组消费，以及更保守的取消范围。替代方案可让算法理解分角色时间戳并自行重建，但那是另一种算法契约；本轮TAA不采用隐式混帧。

## 11. 为什么需要显式submit窗口和先Native后Core记账

Native Worker完成只证明命令已录好；enqueue只证明Native已复制输入。只有宿主render线程在安全队列窗口调用submitReadyExecution并得到driver接受，才能形成SubmissionReceipt。Native先更新CompletionTracker和资源lastUse，再把receipt公开给Core，否则Core延迟poll可能造成实际已提交资源被当未使用回收。

提交后的记账必须不失败，所以所有receipt/lastUse/BindingLease容量在vkQueueSubmit前预留。若提交成功后才发现要扩容且内存不足，就无法安全“回滚GPU事实”。这是比一般容器reserve更强的事务边界，必须故障注入验证。

同理，世界图输出被presentation尾段读取时，尾段也要登记真实读取token。独立presentation表导入既有canonical backing，不再分配一张同名像素图；world完成不能提前释放仍被tail读取的输出。首版ToneMapping输出独立瞬态图像，避免把history读写协议与外部presentation读取混在一起。

资源layout/stage/access的accepted状态同样只在真实提交后推进，但它表示排队工作执行后的状态，不等于已经GPU完成。FrameResourceTable冻结的是任务用途和内部假设；每批提交前以最新accepted事实实例化同步包，由协调器自己的primary连接固定任务。这样前帧刚提交导致入口变化时通常只重录很小的同步primary，不必丢弃所有后续任务；只有任务内部或queue合同本身不兼容才重新规划。代价是额外同步包与state分区账本，收益是动态多帧既不使用过期barrier，也不因正常前驱推进而失去并行录制。

## 12. 更新、降级和测试为什么按事实划分

普通参数值更新主要改变内容/上传；BufferSlice移动改变binding及捕获偏移的命令；Texture重建改变view/backing；shader接口改变schema/layout/pipeline；附件format改变pipeline兼容；history切镜改变业务有效性。dirty只提示有修改，签名/版本决定局部更新范围。

Fallback必须在Prepare声明并在能力边界验证。Native发现新GPU工作时不能静默补图，Worker不能临时加载缺失资产。代价是候选帧可能取消或重规划；收益是旧已发布版本仍可安全使用，错误不会隐藏为只在某些队列时序触发的读写冲突。

验证分层：纯值/事务测试证明版本与回滚；失败注入证明不半发布和不漏销毁；真实GPU回读证明upload/descriptor/shader及同步；多帧延迟测试证明CPU lease+GPU token联合退休。仅看画面一次正常、或断言队列非空，都无法验证这些不变式。优化关闭后必须仍能每帧生成计划、绑定、录制并得到同样结果，缓存命中不是正确性的前提。
