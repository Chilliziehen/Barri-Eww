# 10 Backend、世界输出与 Presentation、Mod 生命周期接入

> 本章是待实施计划，当前仓库仍主要运行 Version 1 clear presentation 路径。新增符号、类与状态不能写成已经存在。任务与完成事实使用[08](08TaskExecution.md)，候选跨语言布局使用[09](09ForeignFunctionProtocol.md)，资源实现使用[07](07PhysicalResourcesBindings.md)，场景提取使用[11](11SceneAndRenderingPasses.md)。设计理由见[执行边界设计思路](../DesignRationale/03ExecutionBoundaryPresentation.md)。

## 1. 必须保持的边界

世界图产生已声明格式、范围和颜色编码的`WorldGraphOutput`；此处是`GraphOutputDeclaration.getOutputName()`的参考语义名称，不是需要另建的Java/C++类。presentation拥有swapchain、acquire/present、宿主GUI读取及尾段合成。世界Helper不能索取swapchain image，也不把宿主GUI像素当成Material资产。Native只有一个SubmissionCoordinator负责引擎在同一graphics queue上的世界与presentation提交。

首版把ToneMapping的独立瞬态UNORM图像作为世界输出。HDR图像不得靠blit冒充色调映射；直接将history叶子导出给presentation首版拒绝，因为history业务读者还没有关联presentation receipt协议。将来支持该能力时必须同时扩展关联读者登记，不能只删除类型检查。

同一设备、surface和generation不能同时启用旧`NativePresentationRuntime`与新`NativeRenderingRuntime`。复用旧代码中的经过验证的创建逻辑不意味着两个runtime并行拥有swapchain或各自锁住同一个queue。Minecraft自身不获取我们的mutex，故后台线程永远不得靠本方mutex擅自提交宿主queue。

## 2. 文件清单和现有入口

### 2.1 新增类型

| 根目录 | 文件与用途 |
| --- | --- |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/` | `PresentationConfiguration.java`、`PresentationFrameToken.java`、`PresentationOutcome.java`、`PresentationMode.java`、`PresentationOutcomeState.java`、`PresentationColorEncoding.java`、`PresentationAlphaMode.java`、`PresentationCompositionPolicy.java`、`PresentationHostContentKind.java`；值对象及受控owner引用 |
| `Native/include/BarriEww/Rendering/Execution/` | `PresentationSession.hpp`、`PresentationFrameLease.hpp`、`PresentationFrameState.hpp`、`PresentationImageSlot.hpp`、`PresentationAcquireSlot.hpp`、`PresentationSubmission.hpp`；首版Native呈现状态与租约 |
| `Native/src/Rendering/Execution/` | `PresentationSession.cpp`；本章其余Execution值/lease/slot类型header-only，其行为由session统一管理 |
| `Native/include/BarriEww/Rendering/Interoperability/` | `BackendDispatchTable.hpp`、`BorrowedDeviceLifetime.hpp`；设备函数选择与借用寿命 |
| `Native/src/Rendering/Interoperability/` | `BackendDispatchTable.cpp`、`BorrowedDeviceLifetime.cpp` |
| `Mod/src/main/java/BarriEww/Mod/` | `MinecraftRenderingBridge.java`、`MinecraftSceneSnapshotAdapter.java`、`MainRenderTargetGenerationTracker.java`、`MainRenderTargetGeneration.java`、`WorldRenderingDecision.java`、`RenderingBridgeState.java`；宿主胶水，不含引擎资源分配算法 |
| `Mod/src/main/java/BarriEww/Mod/Mixin/` | `GameRendererMixin.java`、`LevelRendererMixin.java`、`RenderTargetMixin.java`、`MinecraftMixin.java`；新增钩子按本章职责分开，既有surface/backend/device mixin修改而非重复注册 |

以上Java包沿用SharedContracts的Execution与Mod，不新建另一套Presentation根模块。Native值对象`PresentationConfiguration.hpp/PresentationOutcome.hpp`及枚举`PresentationMode.hpp/PresentationOutcomeState.hpp/PresentationColorEncoding.hpp/PresentationAlphaMode.hpp/PresentationCompositionPolicy.hpp/PresentationHostContentKind.hpp`均在Execution头文件根逐字段镜像本章Java定义，header-only；wire不直接dump这些对象。

### 2.2 现有源码的实际状态与修改点

| 当前路径 / 方法 | 事实与计划改动 |
| --- | --- |
| `Core/src/main/java/barrieww/core/interoperability/NativePresentationRuntime.java` | 旧接口使用confined Arena、绑定现有presentation符号，销毁消费旧地址。保留旧factory/ABI回归；新票据、异步录制、checked token只进入09新wrapper。随命名任务迁包，不在旧方法里偷偷改生命周期。 |
| `Native/src/Vulkan/VulkanPresentationRuntime.cpp::create` | 可提取surface capability、swapchain创建和候选rollback步骤为内部共同实现；旧Version 1仍按旧ABI返回。新session必须有独立明确owner，不能持两个拥有相同swapchain的对象。 |
| 同文件`beginFrame` | 当前路径没有完整already-open保护，且逐image等待/reset返回处理不完整。新路径校验open token、等待真实accepted token，不在尚无submit时预先reset一个下一帧必等的fence；legacy缺陷修复独立保留回归。 |
| 同文件`submitAndPresentFrame` | 目前单command buffer提交，submit失败与present失败的可观察事实不足。新路径使用08Coordinator+receipt，不从旧8字节结果反推GPU提交。旧入口不能作为异步新runtime内部提交权威。 |
| 同文件`destroyOwnedObjects` | 当前忽略queueWaitIdle结果后继续销毁，不可搬到新runtime。新close依据drain/设备失效终态，错误不能当完成。 |
| `Native/src/Vulkan/VulkanFrameLoop.cpp` | 当前已有graphics fence循环，但reset后submit失败可能留下无signal fence。保留legacy行为测试并修失败状态；新tracker只发布已accepted token。 |
| `Native/src/Vulkan/CommandBufferRecorder.cpp` | 当前直接使用core dynamic-rendering入口，需增加按实际启用能力选择core/KHR的dispatch；临时vector替换为08 Worker scratch，不能每个barrier批次分配。 |
| `Mod/.../PresentationTakeoverCoordinator.java` | 当前负责configure、prime clear、frame失败保留runtime、terminal interception和消费式close。将选择legacy/new mode的唯一决策保留在一处；新模式委托MinecraftRenderingBridge，不能两套coordinator都取消同一宿主方法。 |
| `Mod/.../mixin/VulkanBackendMixin.java` | BDA协商在内部createDevice调用前，能力发布在外层createDevice RETURN；不是在createVma。继续只发布实际启用的device generation/capability；新增能力按真实feature chain验证。 |
| `Mod/.../mixin/VulkanDeviceMixin.java` | 当前close HEAD只清理capability state，不是安全drain屏障。新关停需在宿主销毁资源前完成，device hook只做最终断言/清理。 |
| `Mod/.../mixin/VulkanGpuSurfaceMixin.java` | 当前construct TAIL、configure HEAD、acquire HEAD、blit HEAD、present HEAD及close HEAD负责clear takeover；close非cancellable且只log后继续host teardown，不足以保护新异步资源。新增早期checked shutdown门，详见第9节。 |
| `Mod/.../MinecraftVulkanBootstrapHandles.java`、`MinecraftClearTakeoverReadiness.java` | 可复用借用句柄验证与正向color texture readiness；后者故意不要求resize中旧image extent立即匹配。新host-copy/composite仍在候选发布前检查最终exact extent，不能把clear readiness当合成ready。 |
| `Mod/.../BarriEwwClientInitializer.java`、`NativeLibraryExtractor.java` | 当前初始化主要提取库，当前bundle支持Windows/Linux x86_64；Mac不因此自动具备可运行Minecraft Vulkan后端。新bridge只在平台/宿主能力满足时创建，否则明确保持vanilla；平台交付按构建计划实施。 |

表内`Mod/.../`是上述当前`Mod/src/main/java/barrieww/mod/`的简写；实施命名迁移后路径转为`BarriEww/Mod/`，Mixin目标Minecraft名称和外部描述符保持原样。

## 3. Core呈现值对象与方法契约

所有值对象显式final字段、完整构造和getter；集合不存在时不额外制造可变builder。全部枚举有`int m_protocol_value`、`getProtocolValue()`及严格`fromProtocolValue(int protocolValue)`。协议值与09一致。

| 枚举 | 完整首版值 |
| --- | --- |
| `PresentationMode` | `CLEAR(1)`、`HOST_COPY(2)`、`WORLD_WITH_HOST_OVERLAY(3)` |
| `PresentationOutcomeState` | `NONE(0)`、`ACQUIRED(1)`、`PRESENTED(2)`、`SUBOPTIMAL(3)`、`RECREATE_REQUIRED(4)`、`SURFACE_UNAVAILABLE(5)`、`FAILED(6)`、`DEVICE_LOST(7)` |
| `PresentationColorEncoding` | `UNKNOWN(0)`、`LINEAR(1)`、`SRGB_ENCODED(2)`；声明的是图像存储值的编码，不仅是VkFormat名称 |
| `PresentationAlphaMode` | `UNKNOWN(0)`、`OPAQUE(1)`、`STRAIGHT(2)`、`PREMULTIPLIED(3)` |
| `PresentationCompositionPolicy` | `EXACT_COPY(1)`、`SAME_ENCODING_BLEND(2)` |
| `PresentationHostContentKind` | `FULL_FRAME(1)`、`GUI_ONLY(2)` |

### 3.1 `PresentationConfiguration`

字段：`long m_surface_handle/m_host_image_registration_identifier/m_host_generation`；`int m_framebuffer_width/m_framebuffer_height/m_host_format/m_requested_surface_format/m_frames_in_flight`；`PresentationMode m_mode/m_fallback_mode`；`String m_graph_output_name`；`float m_clear_red/m_clear_green/m_clear_blue/m_clear_alpha`；`PresentationColorEncoding m_world_color_encoding/m_host_color_encoding/m_output_color_encoding`；`PresentationAlphaMode m_host_alpha_mode`；`PresentationCompositionPolicy m_composition_policy`；`PresentationHostContentKind m_host_content_kind`。全部由构造提供，没有随后可改的resolution setter。

getter为字段去`m_`后的完整`get...`。构造校验正extent、有限clear值、framesInFlight预算、surface!=0、非CLEAR需受检host registration>0、fallback只能CLEAR或HOST_COPY。surface保留外部Vulkan句柄64位bit pattern，不把Java负long误判null。格式由07 neutral映射解析，不能把任意int当VkFormat。generation代表完整host attachment契约，不只宽高；image handle、view范围、usage、format、color/alpha来源任何变化都要新generation。

WORLD_WITH_HOST_OVERLAY要求GUI_ONLY、world和host编码已知且符合显式policy、host alpha已证明、世界输出声明的getOutputName()与graphOutputName完整相等、格式/采样/extent兼容。名称不能通过hash碰撞匹配。不能把包含vanilla世界的FULL_FRAME图像叠到新世界上。HOST_COPY可使用FULL_FRAME，按exact copy规则保留字节与编码；若无法证明格式和编码契约，使用已配置CLEAR fallback或拒绝generation。

### 3.2 `PresentationFrameToken`

字段：`NativeRenderingRuntime m_owner`、`long m_frame_token/m_host_generation/m_frame_sequence`、`int m_framebuffer_width/m_framebuffer_height`、`boolean m_is_consumed=false`。构造由runtime响应解析器内部受控创建，用户不能凭数字制造。方法`getHostGeneration/getFrameSequence/getFramebufferWidth/getFramebufferHeight/isConsumed`只读；`getTokenForOwner(NativeRenderingRuntime owner)`检验引用同一owner且未消费，供跨包wrapper调用；`markConsumedForOwner(NativeRenderingRuntime owner)`只在Native明确消费响应后置true。

本类型**不实现AutoCloseable**：离开作用域不能凭空释放已acquire的image。调用者必须选`submitReadyExecution(ticket, frameToken)`或`completePresentationFallback(frameToken)`，同一token至多一次submit/present消费。NOT_READY返回不消费；失败后Native记录的frame state和09响应flags.bit2决定是否可fallback，Java不能仅在catch里把token清空。flags.bit3表示Native保留终端恢复责任，Java owner已消费也不意味着open image被安全复用。响应丢失时下次同token调用会返回已消费状态/既有outcome，绝不重复queueSubmit；generation与frame sequence用于核对恢复结果。

token不是CompletionToken，没有`waitUntilGpuDone`方法。消费表示该open frame已交给已接受提交或终端恢复路径，不表示GPU已完成。acquire不可用时09 wrapper抛带SURFACE_UNAVAILABLE/NOT_READY的受控失败，返回值不得是带0token的半对象；bridge把该结果作为当帧无presentation处理。

### 3.3 `PresentationOutcome`

字段：`PresentationOutcomeState m_state`、`boolean m_was_submission_accepted`、`int m_present_result/m_submit_result`、`long m_host_generation/m_frame_sequence`。getter为`getState/wasSubmissionAccepted/getPresentResult/getSubmitResult/getHostGeneration/getFrameSequence`。没有present调用时`presentResult`使用明确未调用标记`Integer.MIN_VALUE`，不能冒充VK_SUCCESS；无submit时同理。wire中整型是VkResult诊断，不作为跨后端业务枚举。

状态PRESENTED只描述present调用被接受；GPU完成由Tracker判断。SUBOPTIMAL仍可能有成功receipt；RECREATE_REQUIRED在acquire阶段可能无提交，在present阶段可能已提交，必须结合wasSubmissionAccepted和Native账本，不能只看枚举名。

## 4. Native session、image/slot与所有权

所有下面类型在Execution namespace，队列owner线程读写状态。Worker只持其录制所需的稳定资源租约，不触碰swapchain状态。

| 类型 | 字段与初值 |
| --- | --- |
| `PresentationFrameState` | `ACQUIRED/TAIL_RECORDED/SUBMIT_ACCEPTED/PRESENT_ATTEMPTED/CONSUMED/RECOVERY_REQUIRED/DEVICE_LOST`；不是GPU完成状态 |
| `PresentationImageSlot` | `VkImage m_borrowed_image`、`VkImageView m_owned_view`、`VkSemaphore m_render_finished_semaphore`、`uint32_t m_image_index`、`optional<CompletionToken> m_last_render_completion`、`bool m_has_pending_present_wait=false`、canonical handle/backing lease；image由swapchain拥有，本方只销毁view与自建semaphore |
| `PresentationAcquireSlot` | `VkSemaphore m_image_available_semaphore`、`optional<CompletionToken> m_last_acquire_wait_completion`、`bool m_is_in_use=false`；由session拥有，不在accepted wait未完成时复用 |
| `PresentationFrameLease` | `uint64_t m_frame_token/m_host_generation/m_frame_sequence`、`uint32_t m_image_index/m_acquire_slot_index`、`PresentationFrameState m_state=ACQUIRED`、`shared_ptr<const Resources::FrameResourceTable> m_presentation_resource_table`、`optional<CompletionToken> m_tail_completion`、`PresentationOutcome m_outcome`、`bool m_is_owner_reference_live=true`；只表示当前open frame的强状态，不含Java地址 |
| `PresentationSubmission` | `shared_ptr<PresentationFrameLease> m_frame`、`VkCommandBuffer m_command_buffer`、`VkSemaphore m_wait_semaphore/m_signal_semaphore`、`VkPipelineStageFlags m_wait_stage_mask`、`vector<SubmissionResourceUse> m_resource_uses`、`vector<Bindings::BindingView> m_binding_views`、`vector<Bindings::PipelineLease> m_pipeline_leases`；move-only、容量预留；pre-submit候选没有CompletionToken |

`PresentationSession`字段：borrowed`VkDevice m_logical_device/VkPhysicalDevice m_physical_device/VkSurfaceKHR m_surface`；`VkSwapchainKHR m_swapchain=VK_NULL_HANDLE`自有；`PresentationConfiguration m_configuration`；`vector<PresentationImageSlot> m_images`、`vector<PresentationAcquireSlot> m_acquire_slots`；`shared_ptr<PresentationFrameLease> m_open_frame`初始空；`uint64_t m_generation/m_next_frame_sequence=创建值/1`；`VkCommandPool m_command_pool`及预留tail command buffers；`Bindings::BindingContext m_binding_context`由queue owner独占；`bool m_requires_reconfiguration=false/m_is_device_lost=false/m_is_closed=false`；借用Coordinator/Tracker/ResourceManager/BackendDispatchTable引用。

另有`uint64_t m_last_consumed_frame_token=0`与`PresentationOutcome m_last_consumed_outcome`，保存最近消费结果供同步response丢失后立即重试；检查该tombstone先于普通owner registry acquire。下一帧acquire前caller必须已处理上次outcome；更老token返回STALE_HANDLE，永远不重新submit。tombstone不持GPU对象，实际在途frame由token/lease账本保活，避免为了幂等永久保留全部frame对象。

`renderFinished` semaphore按**swapchain image**持有，不能仅按framesInFlight循环重用：graphics fence完成并不证明presentation已经消费该semaphore。再次acquire同一image证明上次呈现释放了该image，相应semaphore才可供下一次signal。`imageAvailable`按acquire slot持有，只有等待该semaphore的实际提交完成后才复用。不能将两个不同寿命的binary semaphore都简化成“frameIndex % 2”。

### 4.1 完整方法

- `static expected<unique_ptr<PresentationSession>,RenderingFailure> create(const PresentationConfiguration& configuration, BorrowedDeviceLifetime& deviceLifetime, SubmissionCoordinator& submissionCoordinator, Resources::GraphicsResourceManager& resourceManager)`：验证owner/capabilities/颜色契约→查询surface→选择严格支持format/extent/present mode→创建全部候选对象→成功后发布。零extent不创建swapchain。旧generation必须已drain或以不复用旧对象的安全并存迁移维护明确租约，首版采用drain后替换。
- `expected<shared_ptr<PresentationFrameLease>,RenderingFailure> acquireFrame(uint32_t framebufferWidth,uint32_t framebufferHeight,uint64_t expectedHostGeneration)`：拒绝已有open frame、generation不符或extent变化；选可用acquire slot，等其真实token；执行acquire；SUCCESS/SUBOPTIMAL创建token与lease，OUT_OF_DATE/零surface不创建；每image等待既有render token并检查结果。尚未submit时不reset一枚将来必须wait的frame fence。
- `expected<PresentationSubmission,RenderingFailure> prepareWorldPresentation(const Resources::FrameResourceTable& worldResourceTable,const GraphOutputDeclaration& outputDeclaration,const shared_ptr<PresentationFrameLease>& frame)`：固定world backing/view，生成presentation内部table，解析host与swapchain canonical资源，计算边界同步、tail pipeline/descriptor并完整录制。能力/布局/颜色不匹配在submit前返回失败，不能换另一个未声明world output。
- `expected<PresentationSubmission,RenderingFailure> prepareFallback(const shared_ptr<PresentationFrameLease>& frame)`：按固定fallbackMode录制HOST_COPY或CLEAR；不需要world图成功。HOST_COPY不可用时只有配置明确允许CLEAR才降级；不能擅自把未知alpha图当透明GUI。
- `void commitAcceptedSubmission(PresentationSubmission& submission,const CompletionToken& completionToken) noexcept`：仅协调器driver submit成功后调用；记录frame、image、acquire slot真实token，预留lease全部转入在途集合，不能再失败。
- `PresentationOutcome presentAcceptedFrame(const shared_ptr<PresentationFrameLease>& frame)`：必须SUBMIT_ACCEPTED且未present过；通过Coordinator的唯一queue访问窗口执行一次present；完整记录结果，成功/失败都不撤销已接受token。
- `void collectCompleted(const CompletionTracker& completionTracker)`：只回收GPU使用已完成的tail命令和绑定；present semaphore的复用另遵守image重新acquire或显式queue-idle/rebuild规则。
- `expected<bool,RenderingFailure> drain(uint64_t timeoutNanoseconds)`：停止新acquire，open frame先fallback消费或进入终端恢复；等待accepted tokens及必要present queue idle；false保留对象和borrowed lifetime，不假装closed。
- `void close()`：只允许drain完成，或经整个runtime进入设备失效销毁协议后关闭；view→descriptor/tail command→semaphore→swapchain顺序，最后解除host registration与device lease。重复成功close幂等，失败不提前清owner。

## 5. 世界提交与presentation尾批次

world与presentation使用同一Coordinator，但presentation是独立内部执行：拥有内部ExecutionIdentity、只读FrameResourceTable、独立尾batch和Native receipt。内部graphIdentifier由runtime保留域分配，不与Core注册graph重号；device generation变化后全部作废。资源manager的内部`buildPresentationTable`按07相同事务发布规则建立表，输入是已解析world lease、host registration和当前swapchain image，不能通过“同描述创建”分配另一张空world图像。

世界ticket的`getSubmissionReceipts()`只返回world业务receipt；presentation内部receipt仍必须记录world输出读取、host读取/恢复、swapchain写入的真实使用，并在对外outcome可见前登记Tracker与resource ledger。内部receipt由session持有至GPU完成。首版世界输出是独立瞬态，故没有遗漏history reader业务登记；其物理backing仍通过真实tail token保活。

`OwnedFrameExecution`追加`optional<CompletionToken> m_associated_presentation_completion`与`shared_ptr<PresentationFrameLease> m_associated_presentation_frame`，只有Coordinator写。ExecutionProgress的`hasPendingDeviceWork()`、`isDeviceComplete()`以及COMPLETED状态必须包含关联tail token；world batches完成而tail未完成时仍有pending work。ticket owner提前close也不能释放session、table或slot。tail失败未accepted时无关联token，但open-frame恢复租约仍由session持有，不能从world状态推导present已结束。

```text
at host render-thread queue-safe window:
  check recorded world ticket and current generation
  instantiate this frame's external states and prior RAW/WAR/WAW facts
  submit world batches through the only SubmissionCoordinator
  publish every accepted world receipt after Native accounting commits
  if world output is valid:
      build a separate presentation table borrowing that exact output backing
      prepare world + GUI tail
  else:
      prepare declared host-copy or clear fallback
  reserve tail fence, receipt storage and physical-use ledger
  submit tail, waiting acquired image semaphore at its first actual use stage
  if accepted:
      commit token and internal receipt; associate tail token with world ticket
      present once; store present result independently
  else:
      abandon unaccepted token reservation; recover acquired frame explicitly
```

同queue的submit先后顺序不是完整内存可见性协议。world output→shader读取/transfer读取、host output→sample/copy、swapchain→present都需要针对本次布局和access的barrier。跨帧WAR/WAW与外部宿主状态每次实例化，即使图计划或tail命令cache命中。录制内容与资源代际不匹配则重新录制，不修改旧pending command buffer。

## 6. 颜色、alpha与最小合成规则

首版EXACT_COPY只支持明确兼容的format、sample count=1、同extent、同subresource范围和已声明输出编码；不做缩放、resolve、色调映射或隐式格式转换。不同extent在generation更新前拒绝，不能读旧size越界。surface colorSpace与图像编码需共同核对；UNORM格式本身不能证明数据是linear或sRGB编码。

SAME_ENCODING_BLEND是显式策略：世界、GUI和输出具有相同已声明的数值编码，shader在该数值域做合成。STRAIGHT使用`gui.rgb * gui.a + world.rgb * (1 - gui.a)`；PREMULTIPLIED使用`gui.rgb + world.rgb * (1 - gui.a)`，预乘的数值域必须与当前域一致。首版世界输出alpha=1，输出alpha按surface compositeAlpha能力和配置固定；GUI_ONLY的背景必须有已验证透明clear，不能读未初始化alpha。

该策略不宣称自动实现linear-light blending。若目标要求线性光合成而输入是sRGB编码，需增加明确shader转换策略、传输函数与测试，再编码输出；这是独立已声明的处理，不由blit或format猜测补齐。UNKNOWN color/alpha不允许进入WORLD_WITH_HOST_OVERLAY；必须保留vanilla FULL_FRAME+HOST_COPY，或使用明确CLEAR fallback并记录诊断。

首版world replacement启用条件除了录制ready，还包含宿主GUI-only producer已验证。Minecraft原main target默认不被假定满足这个契约；场景接入任务须验证关闭vanilla world后仍有正确GUI producer、clear颜色与alpha、编码以及访问状态。证据不足时保持vanilla世界，不能用“看起来有界面”作为正确性验收。

## 7. Backend dispatch与borrowed device寿命

`BackendDispatchTable`字段：borrowed`VkDevice m_logical_device`、`PFN_vkCmdBeginRendering m_begin_rendering`、`PFN_vkCmdEndRendering m_end_rendering`、所需buffer-device-address/调试等实际启用入口、`bool m_uses_core_dynamic_rendering`、`DeviceCapabilities m_capabilities`（00的Native能力镜像）。PFN类型与外部Vulkan拼写保留。`static create(device, applicationProgrammingInterfaceVersion, enabledExtensions, enabledFeatures)`只在bootstrap解析：实际启用Vulkan 1.3且core入口齐全则用core，否则实际启用`VK_KHR_dynamic_rendering`且KHR入口齐全才可采用KHR函数；缺任一能力返回失败。不得因为physical device支持就推定logical device已启用。

`beginRendering(commandBuffer,renderingInformation)`/`endRendering(commandBuffer)`只调用预先选定函数，不每draw查符号。同步首版采用已有受控legacy barrier API；将来Synchronization2增加独立capability实现，不能未经协商调用core或KHR命令。所有command使用同一device dispatcher，不在Worker混用不同generation函数表。

`BorrowedDeviceLifetime`字段：`uint64_t m_device_generation/m_host_owner_generation`、borrowedinstance/physical/device/queue/surface句柄、`thread::id m_owner_thread`、`uint32_t m_active_runtime_count`、`bool m_is_host_teardown_requested=false/m_is_released=false`。它是宿主握手账本，**不拥有VkDevice**。`retainRuntime()`只在host未teardown时成功；`requestHostTeardown()`禁止新runtime；`canReleaseToHost()`要求runtime CPU停止且自有对象正常drain完成或已完成明确device-lost清理；`releaseRuntime()`最终减引用；`assertOwnerThread()`用于所有宿主敏感入口。

正常shutdown timeout仍保留borrowed设备及library Arena；不直接调用vkDestroyDevice。设备确实丢失时Runtime进入DEVICE_LOST，停止任务、join Worker、隔离所有pending token，按Vulkan允许的失效设备清理自有对象；此过程不是GPU完成，history不发布成功，资源不进可复用池。09 `drain`在该失效清理完成后允许返回true，含义是“runtime已可安全销毁”，不把ExecutionProgress改为COMPLETED。若借用宿主无法保证清理期间device继续存活，bridge进入终端错误并阻止正常teardown继续越过安全门。

## 8. Mod bridge与场景适配的具体字段/方法

### 8.1 `MainRenderTargetGeneration`与tracker

`MainRenderTargetGeneration`不可变字段：`long m_generation_identifier/m_device_generation`；`RenderTarget m_render_target_identity`（仅Mod比较对象身份，不跨FFM）；`long m_image_handle`；`int m_width/m_height/m_format/m_usage_mask/m_sample_count`；`PresentationColorEncoding m_color_encoding`；`PresentationAlphaMode m_alpha_mode`；`PresentationHostContentKind m_content_kind`。构造完整验证；所有getter仅owner线程访问宿主对象，交给Core/Native的是提取后的纯值和registration。

`MainRenderTargetGenerationTracker`字段：`MainRenderTargetGeneration m_current_generation`可空、`long m_next_generation_identifier=1`、`int m_mutation_depth=0`、`boolean m_is_mutating=false`、`MinecraftRenderingBridge m_bridge`。只追踪当前main RenderTarget对象，忽略不相关离屏目标。`beforeMutation(RenderTarget renderTarget)`在深度0时通知bridge停止新引用、drain/detach，成功后增加深度，失败不能继续destroy；`afterMutation(RenderTarget renderTarget)`配对减深度，仅归0时读取重建后的实物并发布新generation；若是独立destroy导致无有效image则保持不可用代，不制造半规格。`captureCurrentGeneration()`只返回稳定非mutating代；`clearAfterDetach()`在场景/设备卸载完成后清空。所有操作render线程；无后台读取Minecraft对象。

### 8.2 `MinecraftSceneSnapshotAdapter`

字段：`MinecraftSceneExtractor m_scene_extractor`（11定义实际几何/light/material映射）、`MainRenderTargetGenerationTracker m_generation_tracker`、`Thread m_owner_thread`。方法`SceneSnapshot captureSnapshot(ExecutionIdentity executionIdentity)`从11 extractor取得本帧不可变场景数据，viewIdentifier已在ExecutionIdentity，不用两个long猜graphIdentifier/definitionRevision；验证scene/world/view generation一致且main target不在mutation。对象引用只在snapshot捕获阶段访问，Worker永不读取Minecraft Entity/Level/RenderTarget Java对象。

adapter不重新定义mesh/material缓存，不在每draw调用Native；详尽实体、区块、动态物体、光照、相机与资产映射归11。它的`close()`在world unload撤销本方snapshot producer引用，已发布snapshot由FrameCoordinator租约保留；不能clear一个仍由BuildTasks读取的共享ArrayList。

### 8.3 `RenderingBridgeState`与`WorldRenderingDecision`

`RenderingBridgeState`：`DISABLED/CONFIGURING/READY/FRAME_OPEN/RECONFIGURING/DRAINING/TERMINAL_FAILURE/CLOSED`。`WorldRenderingDecision`：`VANILLA/WORLD_GRAPH`。枚举不作为wire；方法`getState()`只读bridge state。WORLD_GRAPH决策必须在vanilla world draw取消前固定，本帧不能因后续错误伪装成已重新画vanilla。

### 8.4 `MinecraftRenderingBridge`

字段：`Path m_native_library_path`、`Thread m_owner_thread`、`NativeRenderingRuntime m_runtime`可空、03 `FrameCoordinator m_frame_coordinator`、`MinecraftSceneSnapshotAdapter m_scene_adapter`、`MainRenderTargetGenerationTracker m_generation_tracker`、`PresentationFrameToken m_presentation_frame`可空、`NativeExecutionTicket m_world_ticket`可空、`WorldRenderingDecision m_world_rendering_decision=VANILLA`、`RenderingBridgeState m_state=DISABLED`、`boolean m_host_queue_window_open=false`、`RenderingFailure m_terminal_failure`可空、`long m_current_host_generation=0`。runtime/FrameCoordinator各只有此一owner，ticket更细业务状态归03，本字段仅当帧引用。

方法：

| 方法 | 前置、步骤与后置 |
| --- | --- |
| `configure(MainRenderTargetGeneration generation, RenderingRuntimeCreateInfo createInfo)` | render线程、无open frame；排空旧generation→注册真实external资源→创建候选runtime/session→能力/颜色校验→prime明确fallback→原子发布READY；失败关闭候选，只有未接管过surface且host状态可恢复才回VANILLA，否则terminal interception。 |
| `beginHostFrame()` | READY；acquire presentation，记token与generation；不可用时不造token，保持可解释的skip/reconfigure状态。重入拒绝。 |
| `prepareWorldExecution(ExecutionIdentity executionIdentity)` | captureSnapshot→调用03的Prepare/freeze/compile/realize/BuildTasks/enqueue顺序；具体03接口直接引用，不再在bridge复制资源生命周期；失败保留vanilla decision。 |
| `WorldRenderingDecision chooseWorldRendering()` | vanilla world draw前检查recorded成功、完整输出契约、GUI-only producer、同generation和frame token；满足才固定WORLD_GRAPH，否则VANILLA并取消该帧未提交候选。首版允许提前准备或受限轮询recording，不能无界阻塞游戏线程。 |
| `void enterHostQueueWindow()` / `void leaveHostQueueWindow()` | 只在已核验Minecraft完成本帧host command提交且不会并发用同queue的hook范围设置标志；成对try/finally，重入/错误线程拒绝。这个标志是宿主执行顺序证明的检查，不是创造同步的锁。 |
| `void finishHostFrame()` | 必须window内；WORLD_GRAPH调用runtime.submitReadyExecution并将receipt交03 reconcile；VANILLA走已声明FULL_FRAME host-copy或clear；异常仍处理open token的明确fallback/terminal路径；消费后清Java当前引用，但Native在途租约继续存在。 |
| `boolean prepareHostResourceMutation(long timeoutNanoseconds)` | 禁新帧→cancel尚未提交→消费open acquired frame→drain真实使用→detach external；成功才允许host destroy/resize，timeout保留owner和资源。 |
| `void onWorldUnloaded()` | 停止scene producer、取消未提交该world tasks、通知history失效，已accepted照常等完成；不关闭仍由其他视图使用的device。 |
| `boolean shutdownBeforeHostTeardown(long timeoutNanoseconds)` | 进入DRAINING，完成第9节；成功CLOSED，失败TERMINAL_FAILURE且保留诊断/owner，不能只log后让宿主正常销毁。 |
| `void close()` | 只作同线程显式shutdown包装；失败抛受控异常、不把runtime字段先置null；成功才清持有对象。 |

如果世界已决定WORLD_GRAPH却在submit阶段失败，本帧只能显示已声明的host/clear/上一完整输出策略；首版只支持前两者，不能把“上一帧”当隐式可读缓存。此时不会再次调用vanilla LevelRenderer补画，避免重复宿主状态和不完整场景。

## 9. 宿主钩子、队列窗口与关闭时序

以下描述符已对仓库Minecraft 26.2依赖jar作只读核验，实施时还需hook测试校验实际调用位置。外部Minecraft类名不按项目命名规则改写：

| 目标 | 描述符 / 用途 |
| --- | --- |
| `GameRenderer.extract`、`GameRenderer.render` | `(Lnet/minecraft/client/DeltaTracker;Z)V`；提取与渲染两阶段，snapshot只在数据一致的提取边界产生 |
| `GameRenderer.renderLevel` | `(Lnet/minecraft/client/DeltaTracker;)V`；world调用链入口，不能在这里误取消GUI |
| `LevelRenderer.render` | `(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/renderer/state/level/CameraRenderState;Lorg/joml/Matrix4fc;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V`；只有WORLD_GRAPH已固定才cancel world绘制 |
| `GameRenderer.resize`、`RenderTarget.resize` | `(II)V`；resize前detach，后捕获新generation；嵌套调用用tracker mutation深度/同对象去重，不重复destroy |
| `RenderTarget.destroyBuffers` | `()V`；宿主image真正销毁前必须完成借用释放 |
| `Minecraft.setLevel`、`GameRenderer.setLevel` | `(Lnet/minecraft/client/multiplayer/ClientLevel;)V`；world切换失效通知，不重复生成两次execution |
| `Minecraft.renderFrame` | `(Z)V`；一帧外围控制与成对queue window审计 |
| `Minecraft.close`、`Minecraft.exitWorldAndClose`、`Minecraft.stop`、`GameRenderer.close` | `()V`；早期shutdown入口，只有一个owner执行幂等握手 |

现有`VulkanGpuSurfaceMixin.present()V` HEAD是候选提交窗口，但方法名本身不是证据。实施任务必须在Minecraft当前版本调用链验证host command提交先于此hook、同queue不会在其他线程并发提交、外层GpuSurface acquired/presented状态仍正确。如果验证不成立，应移动hook到实际queue owner提交边界，不能只加本方synchronized。版本升级时该顺序回归是启用takeover的必要门禁。

新hook组织：GameRendererMixin负责snapshot时点与world/unload胶水；LevelRendererMixin只读本帧decision并有条件cancel；RenderTargetMixin调用before/after mutation；MinecraftMixin负责早期shutdown及帧边界。既有VulkanGpuSurfaceMixin将新路径acquire/present转到bridge，legacy路径保留原协调器，二者由唯一mode选择。

正常关闭严格顺序：

1. 在Minecraft较早、可阻止后续销毁的关闭入口调用bridge shutdown，关闭新的Prepare/enqueue/acquire。
2. cancel未提交工作；已acquire frame执行fallback消费或进入明确终端处置。
3. join Native Worker；输入、scene snapshot与临时command租约此时才能释放。
4. 等实际accepted world/tail token，等待必要present完成；timeout保留runtime与borrowed device，不假装完成。
5. retirement释放descriptor、pipeline、views、allocation；detach host image；销毁自有swapchain/semaphores/pools。
6. 销毁新runtime受检token并关闭Java library Arena；才允许host main target/surface/device按原序销毁。

早期hook可阻止继续teardown并报告终端错误；必须避免自动无限重试关闭。现有surface close非cancellable logger仅保留为legacy兼容和最终断言，不作为新安全门。操作系统终止整个进程是另一事件，不能在正常关闭测试里把进程退出当作GPU同步成功。

## 10. 失败分区与可执行验收

| 失败位置 | 必须行为 |
| --- | --- |
| configure/acquire前 | 没有open token；回退vanilla或跳帧/reconfigure，不等待不存在的fence |
| acquire成功、world尚未submit | 对应imageAvailable和image必须由fallback实际wait/submit/present消费；不是简单丢token |
| 部分world batch已accepted | 保留所有receipt及backing/token；剩余world取消；tail按fallback处理；未提交history writer不发布 |
| tail submit未accepted | 不造completion；保留/隔离acquired state。设备仍可用时有限fallback重试；不可恢复则drain queue并重建swapchain，不能等待未signal fence。若缺乏安全recovery能力直接terminal，禁止同generation再acquire |
| tail accepted、present失败 | 真实tail completion继续追踪；image/present semaphore按实际结果进入recreate/terminal；world receipt不撤销 |
| device lost | 保留失败事实，取消CPU，pending backing/token隔离，按第7节清理；history无成功发布、旧pool不复用 |
| resize/detach超时 | host旧image仍不得销毁；bridge不发布新代，诊断保留旧代哪些execution/lease阻塞 |

新增测试分别位于Core Execution/Interoperability、Native Execution/Interoperability和Mod对应包。至少覆盖：

1. token wrong-owner、重复consume、NOT_READY不消费、response丢失恢复不会重复submit。
2. acquire后任意阶段失败均无遗失open frame；没有等待reset却未submit的fence；present失败保留真实completion。
3. 使用三个swapchain images与两个acquire slots，延迟present消费，确认renderFinished按image复用，不能在仅graphics fence完成时重signal。
4. host/世界/swapchain三者范围及exact extent检查；同extent不同host image也增加generation；resize前detach完成。
5. alpha=0/0.5/1的straight与premultiplied测试图，sRGB编码与linear明确差异；UNKNOWN拒绝；UNORM不被自动推断为linear。
6. world completion先于presentation completion时ticket仍pending；world output backing直到tail结束不可回收；Java提前close票据不影响Native。
7. core与KHR-only dynamic-rendering假driver各走正确函数；仅supported未enabled能力被拒绝；符号只初始化解析。
8. MC hook顺序测试验证GUI保留、world只取消一次、vanilla回退不会混合两套世界；宿主queue window外submit明确拒绝。
9. 正常关闭、有限timeout、device-lost清理分别验证设备借用寿命；surface close不能越过早期失败门；Worker退出前library不卸载。
10. 旧Version 1 clear smoke、黄金ABI及原coordinator状态测试仍通过；新模式没有借用旧binary状态伪造receipt。截图验收只能补充像素断言和同步验证，不能代替它们。

精确新增文件：`Core/src/test/java/BarriEww/Core/Rendering/Execution/PresentationConfigurationTests.java`、`PresentationFrameTokenTests.java`、`PresentationOutcomeTests.java`；`Native/tests/Rendering/Execution/PresentationSessionTests.cpp`、`PresentationSemaphoreLifetimeTests.cpp`、`WorldOutputPresentationTests.cpp`；`Native/tests/Rendering/Interoperability/BackendDispatchTableTests.cpp`、`BorrowedDeviceLifetimeTests.cpp`；`Mod/src/test/java/BarriEww/Mod/MinecraftRenderingBridgeTests.java`、`MainRenderTargetGenerationTrackerTests.java`、`MinecraftSceneSnapshotAdapterTests.java`；`Mod/src/test/java/BarriEww/Mod/Mixin/WorldRenderingTakeoverHookTests.java`。测试类型按文件名同名，分别覆盖本节对应状态/时序/像素效果，不用一个万能integration test隐藏失败分区。
