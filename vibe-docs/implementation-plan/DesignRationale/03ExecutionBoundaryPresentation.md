# 03 执行边界、提交事实与宿主呈现的设计思路

> 本文解释[08任务执行](../CodeDesign/08TaskExecution.md)、[09候选协议](../CodeDesign/09ForeignFunctionProtocol.md)、[10后端与Mod](../CodeDesign/10BackendPresentationMod.md)为何采用这些接口和所有权。它不新增另一套API，也不代表Native异步任务已实现。字段、方法和wire偏移以三篇代码设计为准。

## 1. 将动态工作留在信息已经充分的阶段

每帧的可见物体、光源、Material版本、history有效性及宿主image代际都可能改变。加载期不能可靠决定本帧全部命令。另一方面，shader接口、合法descriptor布局、资源描述规则与后端函数入口多数可以提前准备。设计需要区分这些信息的产生时刻，而不是把“提前做工作”等同于“整图只能预录”。

Prepare决定资源闭包和Drawer配置；Freeze固定逻辑访问；编译生成逻辑依赖和生命期；Realize分配/借用本帧固定backing；BuildTasks根据冻结输入生成当前命令数据；Native Workers录制；owner线程根据实际外部状态提交。每一步只消费前一步已经能证明稳定的事实。

这个顺序允许阴影光源从4变为7时产生7组资源和Drawer，也允许某个未变的Drawer命中局部命令cache。两者都不要求改写一张加载期预录的大矩阵。图计划cache、Pipeline/Binding cache和局部命令cache各有独立key，任何命中都不能复用上一帧的外部layout或完成事实。

## 2. 为什么Core生成任务，Native执行录制

用户扩展需要熟悉场景、材质和渲染策略，Core适合组织Prepare/BuildTasks。Native拥有RHI、descriptor池、command pool及设备能力，适合紧凑地执行后端内建命令。把用户Drawer作为任意Java回调交给Native Worker会引入线程亲和、JVM对象寿命、异常传播、ClassLoader卸载和细粒度FFM开销，且无法直接证明输入不再变化。

首版因此选批量数据交接：Core构造自包含命令流和索引表；Native接受时校验并复制；后续Workers只读Native内存。扩展的自定义空间体现在Prepare如何声明、Drawer如何筛选/排序/生成任务以及shader/Pipeline选择，不意味着用户必须获得一个在任意Native线程上执行Java对象方法的回调孔。

这也解释“Worker运行shader”的说法需要更精确：Worker运行的是CPU录制逻辑，它向command buffer写GPU命令。shader实际在GPU执行，只有driver成功接受提交后才产生可等待的CompletionToken；CPU task完成不是GPU task完成。

## 3. 同步复制不是忽视性能，而是建立可检验的基线

| 方案 | 首版取舍 | 成本/风险 |
| --- | --- | --- |
| Native长期引用Java MemorySegment | 不采用 | Arena必须跨线程/跨异步任务存活，取消/卸载/失败时回收关系复杂；只读视图不能消灭其他可写别名 |
| 每个draw跨FFM调用 | 不采用 | 调用数量与物体数量相关，边界校验和异常上下文碎片化，无法统一背压 |
| 一批同步copy后Native自有 | 采用 | 增加一次有界复制，换取明确生命周期和可重复验证；可以直接用“返回后关闭Arena”测试正确性 |
| Native直接解析未经验证的Java数据 | 不采用 | 检验与读取不同字节、越界、旧generation或未声明访问可能进入driver |

复制长度在最大命令字节/上传字节/任务数等预算内，Native先检查最小头与算术，再复制，再完整校验稳定副本。不能先验证一份可变输入，复制后假定另一份字节同样安全。Java仍承担禁止并发改输入的调用契约，Native完整校验用于防御错误调用和避免把错误推入Vulkan。

性能评估应测每帧编码字节、copy时间、验证时间、录制时间及队列等待，分别定位瓶颈。未来若复制确实占比明显，可设计受租约保护的共享slab；那是明确的新内存模型，而不是删除copy后保留原有close语义。09所有这类downcall均non-critical，因为它们可能分配、锁、调用driver或等待；symbol解析提前完成与critical标记是不同问题。

## 4. checked token保护的是对象身份和代际

Java不应持C++对象地址并在稍后把这个数字强转回指针。地址被复用后，旧ticket可能错误命中新execution；错误对象类型可能被解释为另一个结构；第二次close可能成为double-free。受检registry用slot+generation检查类型、owner runtime与外部owner是否仍有效，内部再返回shared_ptr。

token不是业务资产身份，也不是跨进程可持久化handle。ResourceHandle保留完整registry/slot/generation/kind；frame table/ticket/registration token只指Native owner对象。VkImage/VkBuffer只在受控bootstrap/外部注册入口出现，不成为用户Material的公共字段。

generation不回绕，槽位溢出就隔离。Java wrapper可把重复close本地幂等化，Native仍必须验证重复释放和错误owner，不能因“正常Java不会这样调用”省去边界检查。

## 5. 稳定FrameResourceTable与Worker descriptor分配并不冲突

FrameResourceTable稳定的是本次逻辑叶子到backing/view、BindingPlan、Pipeline和上传计划的映射。Worker可以依据这个固定BindingPlan在自己的descriptor pool分配descriptor set、填入已经解析的view/buffer/sampler，然后产生不可变BindingView。这是实现已冻结绑定，不是更改逻辑资源集合。

descriptor更新不是Texture像素上传；Texture数据上传是声明过的HOST_WRITE或copy producer。若Worker为缺贴图临时加载并改绑另一个全局latest资源，就越过了Freeze边界：同步、初始化、history以及资源退休都不知道新访问。正确失败是取消候选或请求回Prepare选择已声明fallback。

同样，Worker不编译Pipeline。Realize在能力/格式/Shader接口齐备时请求Ready PipelineLease；热重载创建新版本并保留旧版本直到旧任务完成。descriptor pool和command pool按Worker隔离，避免共享pool外部同步和全局cache锁进入每draw路径。

结果必须保留BindingView与PipelineLease，不能只保留command buffer和resource handles。command buffer中引用的descriptor如果在CPU录制结束就释放，GPU即使晚一毫秒才执行也已经悬空。08的SubmittedBatchLease把这些CPU租约延长到实际完成token，最后在正确线程归还pool slot。

## 6. 为什么CPU依赖与GPU同步分别建模

CPU job依赖描述“生成B所需的CPU结果是否已发布”，Worker调度器据此递减入度。GPU资源依赖描述“读取新值、覆盖旧值以及image状态转换需要怎样的执行/内存顺序”。它们不是同一张图。

CPU上先录制A后录制B不能使GPU上A的写自动对B可见；CPU上B先录完也不妨碍最终按A→B提交。透明排序更不能由Worker完成先后决定。Drawer生成稳定orderKey，协调器按图拓扑和key组合command buffers，所需barrier使用真实范围和用途。

首版每task为完整primary，graphics有完整rendering scope。这降低secondary inheritance、共享scope切片和局部缓存合法性复杂度。一个大GBuffer task仍可能成为CPU瓶颈，先测量后再加合法secondary或独立scope划分。拆成多primary时后续LOAD及attachment依赖必须明确，不能把中间command buffer当成同一render scope的续写。

## 7. 外部同步事实为何必须在本次提交时重新实例化

FramePlan描述资源逻辑关系，不存某个fence已经完成的结论。资源池复用、前一帧是否提交成功、宿主本帧是否写image、history前置计划是否取消，都可能让两帧相同图结构拥有不同的物理入口状态。

因此Native在Realize验证静态物理兼容性，在提交前根据真实backing账本、前置receipt及host交接状态补齐本次RAW/WAR/WAW与layout/queue ownership要求。缓存命中仍经过这一步。对暂时未提交的前置计划保留ExecutionDependency，不把预计序号构造成未来token。

Worker录好的primary已经关闭，不能在其内部“补几条barrier”。08给Coordinator独立同步command pool：在正确task边界插入独立完整pre/post同步primary，与task primary顺序提交。scope内部确实需要的操作由task在录制时根据冻结计划完成；边界规划必须明确，不能让“稍后补同步”成为任意未定义的修复口。

## 8. 有界队列必须既能拒绝超载，也能继续推进

一物体一task不是规范要求。Drawer按range、实例批、阴影视图或独立dispatch生成适量task。任务粒度太小会增加command buffer、queue mutex和descriptor解析开销；太大则录制并行度低。首版保留稳定正确的batch接口，之后用测量选择阈值。

ready ring满时enqueue不能永久等待Worker腾位置，否则Core帧线程可能卡住并同时阻止其他必要生命周期操作。Native对整个execution先做预算和接受，再把尚未入ring的ready tasks挂在有界pending列表，消费和完成事件继续推进它们。总在途execution和pending字节也受预算，不能把有界ring的压力转移到无界vector。

失败、取消也必须发布终态。只对成功task递减计数会让shutdown和下游永远等不到完成；对失败task仍执行依赖shader则会读未定义结果。调度器把依赖失败传播给未运行后继，并保证每task恰好一次terminal发布。Worker内禁止等待由同一个满队列执行的子任务，避免经典线程池自锁。

## 9. submit是一条不可逆事实边界

```text
before driver:
  validate closure and generation
  reserve receipt, actual-use ledger, fence, retained command/binding leases
  prepare every array required by submission

driver accepts:
  commit accepted token without allocation
  commit physical last-use/producer facts without failure
  publish receipt last, with release visibility

driver rejects:
  abandon the unaccepted reservation
  keep earlier accepted receipts unchanged
  never publish or wait on the rejected fence's prospective sequence
```

driver成功以后，GPU可能立即执行。此时资源账本如果还要分配一个vector并可能失败，系统就会出现“GPU在用，但CPU没有记录”的失控状态。因此所有容量准备在driver之前完成；commit路径noexcept并使用预留slot，receipt发布最后发生。Core晚poll甚至暂时完全不poll，不影响Native的真实使用保活。

receiptSequence在runtime内单调、poll可重复返回。Core只在成功reconcile后推进自己的cursor，这比让poll“消费并删除”更能处理Java异常或业务登记失败。history reader/writer登记按receipt幂等，避免重复poll令reader计数永远不归零。

## 10. 取消、CPU完成、GPU完成、对象退休是四件事

| 事件 | 可以做什么 | 仍不能做什么 |
| --- | --- | --- |
| cancel被请求 | 停止发布新CPU工作与新submit | 不能销毁仍被Worker读的副本，也不能撤销GPU accepted工作 |
| CPU录制全终态 | 释放不再被命令/验证引用的输入，回收未提交候选 | 已提交command pool、descriptor、backing仍须保留 |
| accepted token完成 | 归还其GPU使用租约 | 其他CPU/cache/另一个token仍可能持有同一对象 |
| 所有owner/lease和使用退出 | 在owner线程实际销毁或进可复用池 | 不能让旧generation句柄重新有效 |

在途对象至少有Javaowner、NativeCPU、局部cache及实际GPU使用四类引用。使用shared_ptr只解决CPU强引用问题，不能代替GPU fence；只等fence也不能证明仍在录制的CPU或旧命令cache已退出。ASSET/PERSISTENT另有逻辑owner retention：frame table暂时无人持有不表示资产卸载，否则Core下一帧认为已上传而Native已经驱逐。首版显式releaseLogicalResources撤销这种保留，后续自主驱逐必须有内容重新驻留协议。

设备丢失是隔离终态，不是完成。允许按失效设备规则清理对象，也不允许把那些token标COMPLETED、把history作为成功producer或把旧内存放进新device池。drain在失效清理后返回“可安全销毁runtime”，与业务执行成功不同。

## 11. 基线单graphics queue的价值与限度

单队列减少首版队列所有权转移、timeline协商和独立queue submit排序的组合；compute/transfer任务仍可以执行，只要该graphics queue实际具有所需操作能力。它不会把所有CPU录制串行化，也不限制光源数量或图动态变化。

单队列仍需要memory barrier、明确布局、跨帧读写约束以及binary semaphore正确寿命。以后增加async compute/transfer时，要为每队列维护accepted序列和token，增加release/acquire ownership和timeline信号等待；不把两个队列序列作普通数值大小比较。没有这套新增证明前，不提供一个“线程越多就多queue”的开关。

## 12. 宿主queue窗口必须来自真实调用顺序

Minecraft借给引擎device和queue，并不等于把queue永久交给引擎。我们的mutex不能约束Minecraft原生提交，因此Native不能在任意Worker线程自动submit。enqueue只录制，poll只查询，显式submitReadyExecution由render/queue owner线程在已经核验的安全窗口调用。

Mod bridge的window boolean用于断言调用顺序，不会自行生成宿主同步。必须确认hook之前Minecraft已提交host GUI生产命令，期间无另一线程访问同queue，且外层surface状态仍正确。Minecraft升级改变顺序时应关闭takeover并给出诊断，不能继续相信旧函数名。

这条边界也使关闭和resize可检查：宿主销毁借用image之前，bridge能停止新引用、取消未提交、排空真实使用、detach registration。现有surface close只log异常后继续teardown不够，新路径必须提前在可阻止后续销毁的入口握手。timeout是仍有owner未退出的结果，不能为了返回而清空runtime字段。

## 13. 为什么presentation拥有独立尾batch

世界图输出与宿主GUI、swapchain有不同owner、不同generation和不同失败语义。将swapchain插入每个用户世界图会把acquire/present状态泄漏给Helper，并让resize影响所有图定义。presentation独立消费世界输出更清楚：世界图只承诺一个完整的可见图像，presentation做宿主交接。

尾batch仍走同一SubmissionCoordinator，获得自己的内部FrameResourceTable和真实receipt，记录对世界输出的读取、host读取及swapchain写入。它不能从世界输出描述复制分配一个新image，必须借用同一canonical backing。内部receipt保障物理寿命；关联tail token使世界ticket的device complete不会早于尾批次。

首版限制世界输出为ToneMapping独立瞬态，避免presentation读取history叶子却未在Core history业务账本登记reader。这个限制不是物理系统做不到共享，而是当前对外receipt协议还没有关联presentation读者的表达。将来扩展时同时增加关联receipt和history消费规则，不能只删除检查。

## 14. acquire与present的状态不能揉成一个“帧成功”

acquire成功意味着持有一个需明确消费的swapchain image，以及一个可能已signal的imageAvailable semaphore。此时世界Prepare失败也不能直接忘掉frame token；需要已声明fallback提交消费，或进入明确的swapchain恢复/设备失效路径。

submit成功而present返回OUT_OF_DATE时，GPU仍可能正在读取world/GUI并写swapchain。保留completion并要求重建，而不是把整帧作为“没有发生”回滚。相反，submit失败时不能等待那枚未signal fence，更不能提前发布history producer。10将SubmissionOutcome与PresentationOutcome分离，避免旧Version 1紧凑状态的歧义进入新架构。

binary semaphore还有独立寿命：graphics fence完成不证明present已经消耗renderFinished。首版按swapchain image持有renderFinished，再次acquire相同image或安全drain提供复用证明；imageAvailable按实际等待提交完成后复用。frame slot数字不能替代这两种证明。

## 15. 明确颜色契约比猜测格式更可扩展

UNORM存储可以包含linear值，也可以包含已做sRGB编码的值；“看起来颜色对”不能证明alpha模式正确。世界HDR还需要明确ToneMapping。presentation不能通过一次blit猜出这些处理，也不能把带vanilla世界的FULL_FRAME host图像当GUI_ONLY覆盖层。

首版提供两个明确行为：完全兼容的EXACT_COPY；在已声明同编码数值域进行SAME_ENCODING_BLEND。straight与premultiplied分别使用对应公式，且预乘所在数值域也必须相同。若产品要线性光合成，增加明确转换shader策略和像素测试，再输出目标编码。

UNKNOWN不是“试试看”的值：关闭新合成，选已声明HOST_COPY/CLEAR回退。这个门禁同时防止用户关闭vanilla世界后界面透明背景未清、alpha未定义而得到偶发正确图像。颜色、alpha、extent和usage都属于host generation契约，任何变化都重新验证。

## 16. 保留旧ABI但不继承旧全局限制

旧BECS0.1、BECM和presentation Version1仍有回归价值，既有文件、golden bytes和静态模块加载路径继续可用。新runtime单独新增versioned导出与envelope，明确解析到新受检对象；不得拿旧reserved字节悄悄塞新含义。

命令流版本与FFM runtime family版本是两层协议。新每帧stream必须重新冻结和验证；旧流一次校验的信任资格不覆盖新生成的字节。新增descriptor、push constants及depth clear只在候选0.2明确支持的范围内接受；RayTracing进一步版本化，未实现的opcode必须拒绝，不能跳过后宣称帧成功。

presentation过去的预录矩阵可作为这个局部执行器的cache，key要含resource generation、format、extent、pipeline、descriptor与同步兼容性。它不能重新变成世界图必须加载期预录的限制。动态无cache路径必须先通过正确性验收，cache关闭时仍能完整渲染。

## 17. 实施时如何验证选择没有被写成口号

先实现fake driver下可控的失败/延迟，检查状态与账本；再用真实Vulkan validation与像素读回验证命令、同步和颜色。每个抽象都对应一个反例测试：复制协议用“enqueue返回后关闭Arena”，受检token用“复用slot后旧generation调用”，receipt事务用“第N次submit失败”，队列背压用“capacity=1”，资源退休用“世界完成但tail延迟”。

性能验证把编码、copy、validate、record、submit前同步准备、GPU时长分开。任务批量阈值、cache、bindless、多queue属于后续可衡量优化，不能通过省略失败路径或提前释放对象实现纸面速度。正确动态基线是后续每项优化能够独立开关、比较并回退的前提。
