# 执行任务卡：Native、边界、Shader、场景与宿主

> 所有卡均为待实施。文件/字段/签名的唯一权威在对应CodeDesign；卡片要求按所列次序实现并验证，不允许自己删掉失败路径。公共前后置检查见 [AgentProcedure](AgentProcedure.md)。G与R编号来自另外两份任务卡。

## X01 — 冻结新增协议与双侧黄金

依赖G01、G02、G06、R01/R02的值合同，阅读09全部表。修改CommandStreamFormat/ProposedExtensions登记独立runtime接口、0.2新增命令、R32_FLOAT=7；新增09列出的Java RenderingRequestWriter/ResponseReader与Native decoder头/实现及TestData/RenderingProtocol目录。先实现header/section目录与checked arithmetic，再实现每个record，最后跨表索引/身份/范围校验。不能先写一个接收任意byte[]并返回成功的native函数。

验收：每operation合法golden、最短截断到每字段边界、溢出/重叠/重复/未知required/非零reserved/版本拒绝；Java写→Native真实validation同字节；旧7个ABI符号、旧BECS0.1字节不变。只有此卡把候选登记为该实现版本，Markdown本身不是修改旧ABI的许可。

## X02 — Native request ownership与opaque token

依赖X01；文件09 OwnedFrameRealizationInput/OwnedExecutionInput、RenderingRequestDecoder、NativeObjectRegistry、RenderingRuntimeBoundary。顺序：同步校验→预算预留→深复制→内部指针修复→一次登记token；token包括类型/generation，拒绝错runtime与过期token。成功返回后任何async引用都不得指向Java入参。

故障注入每一次候选分配和登记；测试downcall返回立即改写/关闭Arena、异线程poll、重复close、旧token换代、library卸载前活runtime拒绝。失败释放全体候选且token不复活，未登记请求无GPU工作。

## X03 — Java任务模型和批次构建

依赖G06、R08；实现08 RenderTask/RenderTaskBatch/RenderTaskBuilder、SubmissionBatchDescription/ResourceSlot/Material slots及UPLOAD入口。先稳定identity/order/scope模型，再有界append，最后finish验证完整使用子集与CPU依赖DAG。所有read/write实际使用都映射本FramePlan resourceUseIndices。

测试scope错配、未声明resource、freeze后变更、透明order、空clear、task预算、uploadIdentifier重复/不属于本frame；append失败不留下半任务。finish后的builder不能再次追加；task数变动无需重编graph，但实际效果不能扩大。

## X04 — Native Worker与线程私有录制资源

依赖X02/X03、R07/R08；实施08 TaskScheduler、QueuedTask、WorkerRecordingContext、OwnedFrameExecution、RecordedTaskResult和CommandBufferRecorder新入口。先单线程跑通相同模型，再启THREADED_RECORDING；每worker拥有command pool/descriptor scratch，queue有界，接收任务后必须产出成功/失败/取消之一的terminal result。

测试任务依赖、无任务、队列满、一个task失败时尚未开始任务取消、已运行任务join、停止唤醒、线程亲和、结果按order而非完成顺序。Native worker只录制，不执行Java callback、不直接queueSubmit、不在hot loop分配无界vector。

## X05 — 提交协调、同步与实际账本

依赖X04、R09；实施08 SubmissionCoordinator/CompletionTracker/ResourceStateTracker与07 ResourceStateTracker联合接口。先确定batch顺序和实际entry state，验证已录制计划的state reservation仍有效，再构造wait/barrier/signal并在owner安全窗口submit；成功driver接受后以不失败写入更新backing lastUse、producer与receipt，再公开结果。

必须模拟submit失败、第二batch失败、present失败、外部state改变、fence reset后submit未发生、device lost。receipt只包含实际接受部分；没有submit成功不得推进资源state/history。当前单队列baseline不伪造跨queue token；timeline扩展另有O卡。

## X06 — polling、receipt分页与取消关闭

依赖X05；实现08/09 ExecutionProgress、SubmissionReceipt、receipt cursor/ack、cancelExecution、releaseExecution、closeRuntime。poll只读/收集事实，不隐式submit；分页重复读取幂等，ack只能释放已处理日志副本，不能释放仍有GPU use的backing。cancel区分queued/recording/recorded/submitted，先阻止新工作再join/退休。

验收：poll重复、分页小buffer、丢失调用方响应后重poll、receipt有序单调、取消部分提交、超时不谎称完成、正常drain与device-lost隔离。Runtime close不得先卸载库再等worker。

## X07 — Java25绑定与协调器gateway

依赖X01/X02/X06；实现09 Core/Interoperability下NativeRenderingRuntime、binding/layout/exception类，03 NativeFrameRuntimeGateway，修改NativeLibraryBindings预解析新符号。先布局offset断言，再真实create/capability，再realize/enqueue/poll/explicit submit/cancel/release，最后old/new runtime共存关闭。

测试实际FFM调用、Arena confined寿命、library scope拥有关系、缺symbol失败、Native错误上下文、资源版本释放、format capability传输；JDK25正式API，不用全局Arena掩盖泄漏。fake gateway仅用于控制状态测试，不能作为此卡集成证据。

## X08 — 最小动态图GPU闭环

依赖G12、R07–R09、X07；新增15 DynamicFrameIntegrationTests与DynamicWorldDemo最小clear/copy图。以Core GraphDefinition→Prepare→Compile→Realize→BuildTasks→Worker→Submit→Completion→readback走完整链；driver头less即可，首个场景先不接Minecraft。

变体至少空图可见clear、extent变化、resource成员1→3→2、两帧并存、创建故障取消。断言输出像素、实际receipt、所有lease最终为0；不是只验证JNI/FFM返回SUCCESS。跨语言稳定后才进入复杂shader与宿主。

## X09 — presentation改造与世界输出接续

依赖X08、S09；按10修改NativePresentationRuntime/NativeFrameLoop，接入统一SubmissionCoordinator和GraphicsResourceManager，不另建queue mutex。实现PresentationFrameToken/GraphOutput连接、acquire失败/resize/suboptimal、world output read lease、host image import与必要composition。

测试submit成功present失败、acquire后任务失败、swapchain image与frameSlot不同、binary semaphore安全复用、GUI-only/fullframe合同、编码/alpha组合、borrowed不可销毁。尾段提交必须产生内部真实资源使用账本；world ticket结束不能过早释放tail仍读的image。

## X10 — Mod生命周期与宿主queue安全窗口

依赖X09；按10实际Mixin方法描述符接入BarriEwwClient、MinecraftPresentationBridge、VulkanBackendMixin/VulkanDeviceMixin/VulkanSurfaceMixin。能力发布在VulkanBackend.createDevice返回后的实际位置；world enqueue可早做，submitReadyExecution必须在明确宿主安全窗口由owner调用，后台线程不碰共享queue。

先仅clear/native world测试，不抢世界提取hook；覆盖设备创建失败、world退出、窗口最小化、surface重建、device.close、Mixin未命中检测。没有安全窗口证明时feature保持禁用，保留宿主路径；禁止新旧两条world都submit后再以截图判断似乎正常。

## X11 — Minecraft静态世界提取

依赖X10、S01/S03/S04，细节16。新增MinecraftSceneExtractor及chunk capture/cache、world generation、section key/rebuild result和材质映射类型；对本地26.2 jar确认descriptor，复制MeshData在其有效寿命内的CPUbytes，不在Native worker读游戏对象。

按空世界→单section→异步重建→卸载→世界切换实施。稳定section identity与content revision独立；迟到旧world构建结果拒绝；snapshot asset pin覆盖任务生成；未支持world feature按明确完整视图回退。验证方块tint、light/overlay、透明/alpha、资源包变化，无色彩/光照丢失才可称兼容。

## X12 — Minecraft动态对象和资源包

依赖X11、S08；按16实现EntityRenderDispatcher/SubmitNodeCollector对应捕获、动态mesh/transform history、texture/lightmap/overlay与resource pack reload。每对象previous transform附带同一previousTransformExecution，history epoch不匹配时TAA初始化。第三方render type要有明确支持表，不能通用反射猜字段。

测试entity生成/消失/变形、多材质、动画、粒子/天气等支持范围、资源包热更和cancel；未支持项如不能在共享depth/color上合法合成则整个view回退宿主，不能声称无缝混合。记录实际可见验收与支持矩阵。

## X13 — 正常关闭、设备丢失和重建

依赖X06/X10/X12、R04/R11；按10关闭协议逐步停止场景发布→取消未接受工作→join录制→drain真实GPU→释放尾段/租约→销毁自有对象→归还borrowed→关闭库。Device lost走隔离终止分支，不能无限等待永远不signal的fence。

测试每生命周期状态触发退出，加载中关闭、重建中关闭、close重复、旧设备token访问新device、日志销毁顺序。用户关窗口的默认流程不得因后台队列永久挂起；失败报告清楚，仍遵守宿主可继续销毁的实际合同。

## X14 — 诊断、query时间与回放

依赖X08、X06；实现14 Diagnostics全部类型、15 replaymanifest与错误artifact设施。先有界CPU诊断和graph dump，再Native Worker批量事件，再真实querypool计时；dump复制值而不保活GPU；正常日志不在逐draw路径。

验证计时不可用原因、query wrap/reset/未submit、丢日志计数可见、receipt日志不可丢、dump后资源仍退休、同seed重放与资产digest不符拒绝。性能报告不能只显示命中率；CPU各阶段和GPU完成计时分开。

## S01 — 资产容器与导入工具

依赖R03，阅读12格式。实现RenderingAssetContainerReader/AssetDocumentReader与Texture/Mesh/Shader/Material解码器；先长度/offset/未知字段/重复键，再typed decode，再离线TextureImportTool与容器写工具。Core固定JSON依赖和checksum；decoder不做隐式相对路径IO。

测试raw纹理mip、颜色/alpha、mesh索引边界、48-byte展开预算、依赖循环/缺blob、非法UTF8、超深JSON、partial output清理。导入成功可重新decode且digest一致；失败不覆盖旧资产文件。

## S02 — Shader编译、反射与pipeline接口

依赖S01、R05/R08；按12新增Native反射library/离线tool、固定SPIRV-Reflect commit、受控glslc任务、Java embedded reflection validator。GPU创建前Native对实际SPIR-V再反射核对；缓存key含完整bytes/entry/实现revision。

测试多stage、额外binding、stage mismatch、push越界、attachment输出、include变更旧产物、源码编译target环境；未反射可信的shader不能进runtime。既有6组shader fixture回归，新增manifest记录compiler/options/include digests。

## S03 — Scene值类、参数布局与上传

依赖G01、R06、S01；实现11数学/SceneSnapshot/RenderObject/Light/View/VisibilitySelector/DrawPacket及12 ShaderParameterLayoutWriter。按矩阵→bounds→view→对象/灯→snapshot租约→选择/排序→固定offset写入次序。SceneExtractor先reserveExecutionIdentity，失败cancel；snapshot previous epoch明确。

测试非均匀缩放normal、Vulkanclip/motion、浮点finite、空scene、大ID、透明保序、数组防御复制、snapshot双close；参数byte-exact与GLSL reflection一致；禁止BuildTasks改已复制upload。

## S04 — GBuffer与两种材质shader

依赖X08、S02/S03、R05；实现11 GeometryBuffer helper/config/drawer与12通用VertexPull/GBuffer shader。第一个对象先opaque，第二个使用不同shader但同attachment schema；每对象pipeline/material选择来自Frozen snapshot。

检查空scene仍clear、两shader输出一致接口、alpha mask、geometry part、resize旧backing保活、task实际访问子集。首版一个完整scope，错误pipeline/descriptorlayout在submit前失败；不同材质不为每对象新建Graph pass。

## S05 — 动态多光源阴影

依赖S04、G02多scope；实现ShadowViewKey/Request、helper/config/drawer及depth/alpha shader。先spot单view，再point六面、directional级联；provider stable key查ResourceNode，逐view editor.addRenderingScope，metadata和成员同一候选revision。

覆盖光源0→3→5→2、移除中间光、resolution变化、空caster、同frame在途、alpha一致、shadow预算降级；每scope仅clear一次且附件匹配，shader索引与metadata共版本。不得通过定义无界Pass来替代动态ResourceNode测试。

## S06 — 光照与统一颜色约定

依赖S05；实现LightingPass/Drawer与DeferredLighting shader、灯/阴影metadata uploads。普通descriptor模式绑定已声明阴影集合，数量0用合法无shadow分支；HDR输出format capability核对，世界坐标重建与阴影投影统一。

测试已知灯位置/强度/范围、PCF边缘、pointface/cascade选择、normal/roughness、0灯、非finite拒绝；输出与可手算场景/受限readback参考比较。gamma仅在明确转换处发生，不能每pass重复decode。

## S07 — 完整TAA而非仅历史贴图

依赖R11、S06；实现11 TAA helper/config/drawer、12两compute shader及R32_FLOAT=7映射。Prepare acquireHistoryGroup，动态PERSISTENT输出，读motion epoch校验，两个storage writes，真实receipt成组发布；ToneMapping消费有效本次颜色。

测试首帧/静态收敛/移动/遮挡/cut/resize/取消/部分提交；COLOR和DEPTH同epoch；N-2 history与N-1 motion强制weight0；旧读预留阻止覆盖；真实GPU不允许storage D32假设。只有两张贴图ping-pong不完成此卡。

## S08 — 透明路径与保守时域策略

依赖S06；实现ForwardTransparency配置/helper/drawer及blend/depth-readonly pipeline，显式READ_WRITE color、只读depth。packet按depth优先稳定排序，Worker完成不改order。首版透明候选非空整view weight0，不宣称已实现reactive区域mask。

测试相交透明层、前后遮挡、alpha模式、depth不被意外写、任务拆分保序、透明shader所需texture都声明。若新增reactive mask优化，必须独立资源清除/写/读/格式/同步任务，不能改一个shader常量就通过。

## S09 — ToneMapping与GraphOutput

依赖S06（无TAA）或S07（有TAA）；实现ToneMapping helper/config/drawer和shader，线性HDR→明确编码UNORM瞬时输出，editor.addOutputDeclaration(PRESENTATION)；不直接导出history槽给presentation。

测试exposure、clamp、黑白/灰阶、输出alpha、编码往返、无TAA/有TAA同输出合同；X09据此取得明确资源范围/状态/lease。frame完成和presentation tail完成分开验证。

## S10 — 参考图与可见demo

依赖S04–S09、G10；实现RenderingGraphConfiguration/Factory，稳定Upload Pass身份、CPU prepare依赖、GPU数据依赖、多用途材质和能力fallback；完善DynamicWorldDemo控件：对象/光源增减、resize、材质热更、cache开关、history reset。

demo调用同生产路径，不在demo写第二个资源manager。验收记录规定seed与帧数、持续变更内存稳定、输出可检查、错误注入恢复；GLFW窗口关闭执行X13同协议。截图补充readback/ledger证据，不作为唯一验证。
