# 07 Native 物理资源、上传、绑定与 Pipeline

> 待实施代码设计；只规定实现工作，不声称现有 API 可用。逻辑身份来自[04](04LogicalResources.md)，材质组合来自[05](05AssetsMaterials.md)，执行与真实完成事实来自[08](08TaskExecution.md)及[09](09ForeignFunctionProtocol.md)；若入口索引文件名调整，以目录索引中的对应章节为准。Native是唯一物理分配/销毁权威，不另造Java纹理池。

## 1. 实施边界与源码适配

现有 `Native/include/BarriEww/Vulkan/VulkanImageTable.hpp`、`VulkanBufferTable.hpp`及同构src实现是**整表owner**，不是帧映射；不能让两张旧表都拥有同一Vk对象。适配分两步：保留原Version 1创建入口与测试；抽出本章逐对象创建/销毁机制，由旧表拥有BackingLease数组，slot访问器仍提供原形；新增FrameResourceTable直接持lease，不走旧表重复分配。任何旧构造协议/wire编码保持兼容。

`VulkanImageViewTable`保留格式/范围/usage预检，底层view owner改成逐image lease，原shared_ptr<ImageTable>入口可通过适配器保持行为。`VulkanPipelineTable`/`VulkanGraphicsPipelineTable`旧push-only路径保持；新descriptor布局走独立PipelineDescription，不能把保留位解释成新layout。`CommandBufferRecordingInputs`新增适配构造从FrameResourceTable生成只读lookup，迁移后仍可接收旧表；新Worker不借用Java字节。`VulkanContext`只借宿主device/queues，Native manager生命周期必须短于宿主device。

## 2. Core 绑定描述文件和全部字段

以下每类/枚举新增独立文件于 `Core/src/main/java/BarriEww/Core/Rendering/Bindings/`，包名同路径。所有final值对象按04规则构造、检查、复制、value equality；字段全private final，初值为完整构造实参。所有getters直接读取不可变值，数组防御复制，不含设备对象所有权。

| 文件 | 字段/枚举与方法 |
| --- | --- |
| ShaderStage.java | VERTEX、FRAGMENT、COMPUTE；扩展GEOMETRY/TESSELLATION/RAY_TRACING不预留静默可用入口 |
| DescriptorKind.java | UNIFORM_BUFFER、STORAGE_BUFFER、SAMPLED_IMAGE、STORAGE_IMAGE、SAMPLER、COMBINED_IMAGE_SAMPLER |
| BindingFrequency.java | DEVICE、FRAME、PASS、MATERIAL、OBJECT |
| SamplerFilter.java | NEAREST、LINEAR |
| SamplerAddressMode.java | REPEAT、MIRRORED_REPEAT、CLAMP_TO_EDGE、CLAMP_TO_BORDER |
| SamplerBorderColor.java | TRANSPARENT_BLACK、OPAQUE_BLACK、OPAQUE_WHITE |
| SamplerDescription.java | `SamplerFilter m_minification_filter/m_magnification_filter/m_mipmap_filter`；`SamplerAddressMode m_horizontal_address/m_vertical_address/m_depth_address`；`float m_minimum_level_of_detail/m_maximum_level_of_detail/m_level_of_detail_bias/m_maximum_anisotropy`；`boolean m_anisotropy_enabled/m_comparison_enabled`；`CommandStreamCompareOperation m_comparison_operation`；`SamplerBorderColor m_border_color`。完整14参数构造，finite且min<=max,anisotropy>=1；getMinificationFilter/getMagnificationFilter/getMipmapFilter/getHorizontalAddress/getVerticalAddress/getDepthAddress/getMinimumLevelOfDetail/getMaximumLevelOfDetail/getLevelOfDetailBias/getMaximumAnisotropy/isAnisotropyEnabled/isComparisonEnabled/getComparisonOperation/getBorderColor |
| BindingSlotDescription.java | `String m_channel_name`,`int m_set_index/m_binding_index/m_element_count`,`DescriptorKind m_descriptor_kind`,`Set<ShaderStage> m_visible_stages`,`BindingFrequency m_frequency`,`boolean m_is_optional`；完整八参数构造，索引>=0,count>0,stages非空；getChannelName/getSetIndex/getBindingIndex/getElementCount/getDescriptorKind/getVisibleStages/getFrequency/isOptional |
| BindingLayoutDescription.java | `long m_interface_version`,`List<BindingSlotDescription> m_slots`,`int m_push_constant_byte_size`,`Set<ShaderStage> m_push_constant_stages`；完整四参数构造，接口>0，set/binding唯一，push size>=0且4对齐；getInterfaceVersion/getSlots/getPushConstantByteSize/getPushConstantStages |
| PipelineBlendPreset.java | DISABLED、STRAIGHT_ALPHA、PREMULTIPLIED_ALPHA、ADDITIVE；每值在Native映射到明确src/dst/op及alpha规则，不能用平台默认 |
| PipelineAttachmentDescription.java | `List<CommandStreamImageFormat> m_color_formats`,`CommandStreamImageFormat m_depth_format`可空、`int m_sample_count`；完整三参数构造，color<=8，count在语法白名单；getColorFormats/getDepthFormat/getSampleCount |
| PipelineDescription.java | `List<Materials.ShaderStageProgram> m_stage_programs`,`long m_shader_content_version`,`BindingLayoutDescription m_binding_layout`,`long m_geometry_layout_identifier`,`PipelineAttachmentDescription m_attachments`,`Materials.MaterialRenderState m_render_state`,`PipelineBlendPreset m_blend_preset`,`CommandStreamPrimitiveTopology m_primitive_topology`；完整八参数构造；getStagePrograms/getShaderContentVersion/getBindingLayout/getGeometryLayoutIdentifier/getAttachments/getRenderState/getBlendPreset/getPrimitiveTopology |

PipelineDescription构造校验：compute恰一COMPUTE stage且无graphics附件；graphics恰一VERTEX、至多一FRAGMENT，fragment是否必需依输出/颜色契约校验；不混compute+graphics，不重复stage；每program entry非空。geometryLayoutIdentifier为受控vertex-pulling接口，首版非支持布局明确UNSUPPORTED_CAPABILITY。program bytes/interface/附件format/sample/state/能力全部进入pipeline兼容键，不仅shader版本。wire不能表达的字段在09编码前拒绝；不得丢弃后继续运行。

采样器borderColor、levelOfDetailBias、anisotropyEnabled全部进入cache key和09显式编码，不能把不同采样语义误合并。filter/aniso/sample及usage支持在Native按设备能力校验，Java构造不伪装设备验证。

12批准的0.2格式扩展`CommandStreamImageFormat.R32_FLOAT=7`显式映射`VK_FORMAT_R32_SFLOAT`，bytesPerPixel=4；现有1..6值不变。Java/Native typed description、09 decoder和FormatCapabilities同批增加该值，按实际device分别验证SAMPLED/STORAGE/TRANSFER支持；TAA深度history不能将R32_UINT冒充float，也不能假定D32深度附件可storage写。缺少所需能力在Prepare选已声明关闭TAA路径，Native再次验证，不能分配后默默换格式。

### 2.1 外部借用的Java输入类型

新增`Core/src/main/java/BarriEww/Core/Rendering/Resources/ExternalResourceReadiness.java`，枚举COMPLETION_TOKENS、HOST_QUEUE_ORDERED、ALREADY_COMPLETE，09分别显式编码1/2/3。新增同目录`ExternalResourceRegistration.java`为final不可变注册**请求值**，不是Native已注册owner，也不是AutoCloseable。

全部字段private final、由完整构造一次初始化：`ResourceHandle m_resource_handle`；`long m_native_handle/m_owner_identifier/m_owner_generation`；`ResourceDescription m_description`；`int m_initial_queue_family/m_final_queue_family`；`CommandStreamImageLayout m_initial_layout/m_final_layout`；`long m_source_stage_mask/m_source_access_mask`；`ResourceRange m_range`；`List<CompletionToken> m_producer_completions`；`ExternalResourceReadiness m_readiness`。完整构造`ExternalResourceRegistration(ResourceHandle resourceHandle,long nativeHandle,long ownerIdentifier,long ownerGeneration,ResourceDescription description,int initialQueueFamily,int finalQueueFamily,CommandStreamImageLayout initialLayout,CommandStreamImageLayout finalLayout,long sourceStageMask,long sourceAccessMask,ResourceRange range,List<CompletionToken> producerCompletions,ExternalResourceReadiness readiness)`。

getResourceHandle/getNativeHandle/getOwnerIdentifier/getOwnerGeneration/getDescription/getInitialQueueFamily/getFinalQueueFamily/getInitialLayout/getFinalLayout/getSourceStageMask/getSourceAccessMask/getRange/getProducerCompletions/getReadiness逐字段返回；getResourceKind从完整handle取得，getBackendKind固定int 1（VULKAN），isBorrowed固定true。构造验证owner身份/代际>0、nativeHandle原始64bit位型非0（不能错误拒绝最高位为1的合法第三方句柄）、kind仅IMAGE/BUFFER、description ownership=BORROWED、range包含且类型一致，queue family属于受控宿主约定；buffer的layout按09未使用0编码，不读取image layout语义。列表复制不可变，token必须属于同runtime已接受的device generation，COMPLETION_TOKENS非空，其他readiness首版要求token列表空以消除歧义。

Java构造只验证数据形状；Native注册再次验证真实设备/handle种类与能力。ALREADY_COMPLETE要求宿主证明生产已完成，HOST_QUEUE_ORDERED仅在10实际同queue安全窗口采用，不能由任意helper构造值就建立同步证明。该值由宿主render owner创建并同步编码，Native复制后不持Java对象；注册成功返回09 opaque registration token。源Vk对象仍由宿主拥有，必须detach成功后才释放；同generation合同不能原位修改。错误在FFM前/Native候选发布前返回，失败不转移宿主对象所有权。

## 3. Native 文件清单及共同规则

头文件完整根 `Native/include/BarriEww/Rendering/Resources/`，实现根 `Native/src/Rendering/Resources/`；每下列类型各有同名 `.hpp`，有方法实现的另建同名 `.cpp`。namespace `BarriEww::Rendering::Resources`。Foundation类型共享契约，Vulkan拼写为第三方API保留。

| 文件 | 类型边界 |
| --- | --- |
| ResourceOwnership.hpp | 枚举与Core四值显式映射 |
| ResourceUsage.hpp | 与Core全部用途值逐项显式映射，包含HOST_WRITE/PRESENT/DEVICE_ADDRESS/HOST_READ，不能使用ordinal |
| ImageDimension.hpp | 与Core1D/2D/3D语义显式映射，创建VkImageType不从extent猜测 |
| PhysicalResourceState.hpp | CANDIDATE、PUBLISHED、RETIRING、POOLED、QUARANTINED、DESTROYED |
| ResourceBacking.hpp/.cpp | 一份实际Image/Buffer及内存、backing版本、借用关系 |
| BackingLease.hpp/.cpp | shared_ptr<ResourceBacking>封装，CPU引用计数；不表示GPU完成 |
| ResourceViewBacking.hpp/.cpp | ImageView或BufferSlice派生视图，保住父backing |
| ResolvedResourceReference.hpp | handle+range到固定backing/view的只读值 |
| FrameResourceTable.hpp/.cpp | 一执行的immutable解析表、material/binding/pipeline leases |
| ExternalResourceRegistration.hpp/.cpp | 宿主借用注册及detach协议 |
| ExternalResourceRequest.hpp | 09 ExternalResource192的已验证Native语义值，所有输入自有/值复制 |
| ExternalResourceReadiness.hpp | COMPLETION_TOKENS、HOST_QUEUE_ORDERED、ALREADY_COMPLETE |
| PhysicalAllocationPool.hpp/.cpp | 完成后可复用物理对象池，首版不开同帧别名 |
| ResourceUploadPlan.hpp/.cpp | native自有上传字节、staging、操作与就绪依赖 |
| PreparedResourceUpload.hpp | 单个upload ID到Native自有source/target和声明producer的不可变解析值 |
| RetiredResourceEntry.hpp | 待销毁backing及所有完成条件 |
| GraphicsResourceManager.hpp/.cpp | 唯一物理owner、realization事务、发布和退休 |

Java描述在边界解码成同名Native `ImageResourceDescription.hpp`、`BufferResourceDescription.hpp`、`ResourceRequestEntry.hpp`、`ResourceUpload.hpp`、`ResourceRequestBatch.hpp`（同Resources根，字段与04语义一致，枚举/整数宽度以09为准）。字节和数组全部复制成std::vector，身份/范围为Foundation值对象；这些是双侧语义镜像，不是把Java内存布局reinterpret成C++类。构造/decode检查完整字段和能力后才交给manager。

Native PipelineDescription的`m_render_state`类型明确为`BarriEww::Rendering::Bindings::MaterialRenderState`，新增`Native/include/BarriEww/Rendering/Bindings/MaterialRenderState.hpp`。这是05材质状态的后端投影，字段`bool m_depth_test_enabled/m_depth_write_enabled`、`CommandStreamCompareOperation m_depth_comparison`、`CommandStreamCullMode m_cull_mode`、`CommandStreamFrontFace m_front_face`，完整五参数构造及isDepthTestEnabled/isDepthWriteEnabled/getDepthComparison/getCullMode/getFrontFace。均从09 Pipeline160对应显式字段解码，不创建Native Materials namespace。Java MaterialClassification用于场景选择/排序，不在09重复编码；它引起的实际shader/blend/depth差异已分别进入stage程序、PipelineBlendPreset和以上字段。后端cache key比较全部实际字段，不能凭CPU classification推断缺失wire信息。

方法失败统一 `std::expected<T, Foundation::RenderingFailure>`；noexcept提交账本方法必须事先预留所有容量。所有native类成员采用m_small_snake；getter完整camelCase；布尔getter可is...。所有资源管理可变状态仅宿主render/资源协调线程访问；Worker只读published table、持shared_ptr并使用私有BindingContext。最后一个使用lease退出仅设置原有backing的原子退休请求标志，不在该路径分配队列节点或执行VkDestroy。

## 4. Backing、派生视图、借用和池

`ResourceBacking`字段：

| 字段 | 类型 / 初值 | 写者、所有权、寿命 |
| --- | --- | --- |
| `m_identifier`,`m_generation`,`m_device_generation` | uint64_t / 构造正值 | manager单调分配，溢出拒绝/隔离 |
| `m_logical_handle`,`m_description_revision`,`m_content_version` | optional<ResourceHandle> / uint64_t / uint64_t，构造实参 | 用户资源有完整handle且两版本>0；仅Native私有staging可无handle且两版本0，绝不作为公共resolve结果或伪SubmissionResourceUse返回 |
| `m_device` | VkDevice / 构造借用 | 来自manager context，覆盖对象全部使用与销毁 |
| `m_resource_kind` | Foundation::ResourceKind / IMAGE或BUFFER | immutable |
| `m_ownership` | ResourceOwnership / 构造 | immutable；BORROWED永不free宿主对象 |
| `m_image`,`m_buffer`,`m_memory` | VkImage/VkBuffer/VkDeviceMemory / VK_NULL_HANDLE | 仅对应kind非空；memory只有自有资源 |
| `m_allocation_byte_size`,`m_memory_offset` | uint64_t / 0 | byte；首版独立allocation offset0，预留子分配语义不启用别名 |
| `m_mapped_pointer` | std::byte* / nullptr | 自有host-visible持续映射；借用须显式允许映射合同 |
| `m_memory_property_flags` | VkMemoryPropertyFlags / 0 | 决定flush/invalidate，不把coherent当执行顺序 |
| `m_device_address` | VkDeviceAddress / 0 | 仅buffer+已启用能力；不用作长期逻辑身份 |
| `m_external_registration` | shared_ptr<ExternalResourceRegistration> / 空 | 借用保活注册，不拥有宿主Image/Device |
| `m_state` | PhysicalResourceState / CANDIDATE | manager唯一写者；device lost进入QUARANTINED |
| `m_last_uses` | vector<CompletionToken> / 空 | 每队列压缩最大提交序列；不同device不可比较 |
| `m_recording_lease_count` | atomic<uint32_t> / 0 | 所有非GPU使用lease计数，包含待录制、FrameTable与cache保留；BackingLease构造/copy增加，析构减少；上溢拒绝建立新lease |
| `m_retirement_requested` | atomic<bool> / false | 最后CPU lease释放时release-store；manager acquire-load扫描，不在Worker销毁 |
| `m_has_logical_retention` | bool / ownership为ASSET或PERSISTENT时true | manager唯一写者；按完整ResourceVersionReference显式owner release后false；新内容发布不会自动撤销旧内容retention |

description保存在构造后的`std::variant<ImageResourceDescription,BufferResourceDescription> m_description`中。私有构造 `ResourceBacking(VkDevice device,uint64_t identifier,uint64_t generation,uint64_t deviceGeneration,const ResourceRequestEntry& resourceRequest)`从完整request初始化logical handle、两版本、description、ownership，不调用driver；GraphicsResourceManager负责后续candidate创建。`getDevice/getIdentifier/getGeneration/getDeviceGeneration/getLogicalHandle/getDescriptionRevision/getContentVersion/getResourceKind/getDescription/getImage/getBuffer/getMappedPointer/getDeviceAddress`只读，wrong-kind getter诊断拒绝。`addSubmittedUse(const CompletionToken& completionToken) noexcept`仅manager调用，使用预留容量；`markRetiring() noexcept`停止新租约；`destroyOnOwnerThread() noexcept`仅全部CPU/cache/GPU条件满足或已进入设备teardown时调用：view先释放→unmap→destroy object→free own memory；BORROWED仅解绑本方派生对象。析构断言已经DESTROYED，不能隐式绕过完成条件。

manager私有staging构造重载 `ResourceBacking(VkDevice device,uint64_t identifier,uint64_t generation,uint64_t deviceGeneration,const BufferResourceDescription& privateUploadDescription)`固定TRANSIENT、logical handle为空；只能用于已声明上传的内部source buffer。它通过08 SubmittedBatchLease中的staging BackingLease保活，不伪造Core registry identity；该对象不得被材质/其他Pass引用或参与未声明alias。

`BackingLease`唯一字段`std::shared_ptr<ResourceBacking> m_backing`，构造非空并checked增加backing的独立m_recording_lease_count；copy增加、move转移不增加、析构减少，到0只release-store m_retirement_requested。`const ResourceBacking& getBacking() const noexcept`只读。manager的注册/退休容器shared_ptr不算CPU使用lease，不能用不稳定的shared_ptr.use_count猜测GPU安全条件。manager扫描原有记录，无Worker末尾队列分配或VkDestroy。

`ResourceViewBacking`字段final `BackingLease m_parent_lease`,`Foundation::ResourceRange m_range`、`VkImageView m_image_view=VK_NULL_HANDLE`、`uint64_t m_view_identifier`、`uint64_t m_buffer_offset/m_buffer_length`；image只view有效，buffer只offset/length有效；`getParentLease/getRange/getImageView/getBufferOffset/getBufferLength/getViewIdentifier`。static `std::expected<std::shared_ptr<ResourceViewBacking>,RenderingFailure> createImageView(const BackingLease& parentLease,const ResourceRange& resourceRange,uint64_t viewIdentifier)`先检查format/aspect/kind/usage/范围，再从parent device调用VkCreateImageView，失败销毁本次候选；static同返回型 `createBufferSlice(const BackingLease& parentLease,const ResourceRange& resourceRange,uint64_t viewIdentifier,uint64_t requiredAlignment)`只校验range/alignment，不分配独立VkBuffer。派生对象销毁同样归owner线程，父lease一直保留。

`ExternalResourceRegistration`字段：`uint64_t m_registration_identifier/m_device_generation/m_host_generation`、`ResourceHandle m_canonical_handle`、`ResourceDescription`对应variant `m_description`、`VkImage m_borrowed_image`/`VkBuffer m_borrowed_buffer`（恰一种非空）、`uint32_t m_queue_family_identifier`、`CommandStreamImageLayout m_entry_layout/m_exit_layout`（buffer不用）、`vector<CompletionToken> m_producer_completions`、`bool m_detach_requested=false`、`bool m_is_detached=false`。09首版仅提供注册及detach，**没有任意更新已注册状态的入口**；同宿主generation固定entry/exit合同，HOST_QUEUE_ORDERED仅在10定义的实际安全窗口成立。变更合同必须先安全detach再登记新generation；未来若增加refresh须单独版本化，不能穿透已发布FrameResourceTable。不异步回调Java。

`ExternalResourceRequest`字段：`ResourceHandle m_resource_handle`、`uint64_t m_native_handle/m_owner_identifier/m_owner_generation`、`variant<ImageResourceDescription,BufferResourceDescription> m_description`、`uint32_t m_initial_queue_family/m_final_queue_family`、`CommandStreamImageLayout m_initial_layout/m_final_layout`、`uint64_t m_source_stage_mask/m_source_access_mask`、`ResourceRange m_range`、`vector<CompletionToken> m_producer_completions`、`ExternalResourceReadiness m_readiness`；完整构造逐项校验09输入，raw handle只来自受控宿主边界。registration保留同样的入口/出口队列、stage/access/readiness，不只保存layout。HOST_QUEUE_ORDERED只能在已证明同宿主queue安全窗口接入，仍需要内存barrier。

`std::expected<uint64_t,RenderingFailure> GraphicsResourceManager::registerExternalResource(const ExternalResourceRequest& externalRequest)`校验device相同、canonical映射不重复、规格兼容、宿主generation稳定；同宿主对象二次注册必须返回同canonical身份或明确已有登记，不能图侧出现两个互不相关handle。`std::expected<bool,RenderingFailure> requestDetach(uint64_t registrationIdentifier)`停止未来resolve，返回true仅已无CPU/cache/GPU使用并完成本方派生对象释放；false保留注册。私有`void completeDetach(ExternalResourceRegistration& registration) noexcept`只在本方所有使用完成后释放自建view/descriptor并记录宿主可销毁事件；不从Worker回调Java。宿主先销毁后通知属于不支持的违约；device close必须先执行drain/detach握手，Mod不能仅log后继续正常访问。

`PhysicalAllocationPool`字段`uint64_t m_byte_budget/m_cached_bytes=预算/0`、`vector<shared_ptr<ResourceBacking>> m_available_backings=空`、`uint64_t m_device_generation`；资源owner线程。`takeCompatible(const ResourceRequestEntry&)->optional<BackingLease>`检查描述/usage/内存条件及无在途lease；池取出后为新内容状态，不能继承initialized=true；`returnCompleted(shared_ptr<ResourceBacking>)`仅已完成且非borrowed/quarantined；`trimToBudget(uint64_t targetBytes)`按确定性LRU(单调使用sequence字段)销毁空闲对象；`discardDeviceGeneration(uint64_t)`隔离旧设备，不放回新设备池。新增LRU字段`uint64_t m_last_pool_use_sequence=0`和pool计数`m_next_pool_use_sequence=1`，溢出做稳定重排计数或拒绝入池，不无符号回绕。

池复用不能改一个旧lease仍可见的ResourceBacking身份。`takeCompatible`仅从lease=0、token全完成、retention已撤且派生view已退出的POOLED记录取对象；先预建新candidate wrapper并发行新backingIdentifier/generation，随后在无失败提交点把VkImage/Buffer/Memory的唯一拥有权从pool wrapper转入新wrapper，旧wrapper清空native handles并终结为DESTROYED。新wrapper写入新logical/version、内容未初始化，池计数减去原bytes；候选分配失败保持原池记录完整。实际Vk对象数值可相同，但旧backing身份永不复活。首版关闭池时保留上述接口语义并直接createBacking。

## 5. FrameResourceTable、查找和realization事务

`ResolvedResourceReference`Native字段：`ResourceHandle m_resource_handle`,`ResourceRange m_range`,`BackingLease m_backing_lease`,`shared_ptr<ResourceViewBacking> m_view`；构造完整校验；getter getResourceHandle/getRange/getBackingIdentifier/getBackingGeneration/getView。后两generation来自固定lease，不查manager.latest。

`FrameResourceTable`字段：final`ExecutionIdentity m_execution_identity`,`uint64_t m_table_identifier`,`vector<ResolvedResourceReference> m_resources`,`vector<BackingLease> m_backing_leases`,`vector<Bindings::BindingPlan> m_binding_plans`,`vector<Bindings::PipelineLease> m_pipeline_leases`,`vector<NativeResolvedMaterial> m_materials`,`vector<CompletionToken> m_external_waits`；`ResourceUploadPlan m_upload_plan`。构造时全部完成，此后不变。`NativeResolvedMaterial.hpp`独立Resources文件，字段镜像05 ResolvedMaterial并以索引引用本表；没有另一套asset ownership。

公开接口：`ExecutionIdentity getExecutionIdentity() const noexcept`、`uint64_t getTableIdentifier() const noexcept`、`std::expected<ResolvedResourceReference,RenderingFailure> resolve(const ResourceHandle& resourceHandle,const ResourceRange& resourceRange) const`、`std::span<const BackingLease> getBackingLeases() const noexcept`、`const BindingPlan& getBindingPlan(uint64_t bindingPlanIdentifier) const`、`const PipelineLease& getPipeline(uint64_t pipelineIdentifier) const`、`std::span<const CompletionToken> getExternalWaits() const noexcept`、`const ResourceUploadPlan& getUploadPlan() const noexcept`。resolve只允许table范围子集；validated内层可用已验证索引，公共路径仍拒绝越界。table以shared_ptr<const FrameResourceTable>在Javaowner token、Native execution、录制结果、局部缓存间分享CPU lease。

`GraphicsResourceManager`字段：

- `const VulkanContext& m_device_context`借用，`uint64_t m_device_generation`固定；`PhysicalAllocationPool m_allocation_pool`、`Bindings::PipelineCache m_pipeline_cache`、`Bindings::BindingLayoutCache m_binding_layout_cache`、`Bindings::SamplerCache m_sampler_cache`自有。
- `unordered_map<ResourceHandle,vector<shared_ptr<ResourceBacking>>,Foundation::ResourceHandleHash> m_backing_versions`，初始空；使用00定义的全字段hash与完整value equality，不另造弱slot-only比较；所有完整generation参与key。
- `unordered_map<uint64_t,shared_ptr<ResourceBacking>> m_all_backings=空`统一保留所有已发布物理对象，包括无公开logical handle的staging；private对象不塞入m_backing_versions。创建成功发布时入表，实际destroy后删除；由此Worker最后lease释放不会在无owner情形直接析构设备对象。
- `unordered_map<uint64_t,shared_ptr<const FrameResourceTable>> m_frame_tables=空`，Javaopaque owner表；`unordered_map<ExecutionIdentity,weak_ptr<const FrameResourceTable>,ExecutionIdentityHash> m_execution_tables=空`用于receipt定位，Native execution必持强引用。
- `vector<RetiredResourceEntry> m_retired_resources=空`、`unordered_map<uint64_t,shared_ptr<ExternalResourceRegistration>> m_external_resources=空`；延迟释放以backing的atomic通知标记表示，不另建可失败的Worker释放队列。
- `uint64_t m_next_backing_identifier/m_next_table_identifier/m_next_view_identifier=1`；`bool m_device_lost=false`、`bool m_is_closed=false`。全部ID单调消耗，候选失败不回滚已发ID，避免opaque token ABA。

完整构造接收context、deviceGeneration、RenderingLimits，初始化所有有界容器/池，失败不接管宿主device。方法：

精确构造 `GraphicsResourceManager(const VulkanContext& deviceContext,uint64_t deviceGeneration,const Foundation::RenderingLimits& renderingLimits)`；private `std::expected<BackingLease,RenderingFailure> createBacking(const ResourceRequestEntry& resourceRequest)`复用旧表逐对象步骤：校验真实format/features/limits→创建Image/Buffer→查询requirements→选择required/preferred memory type→分配/bind→可映射buffer map→按能力取得deviceAddress。每一步成功立刻纳入candidate RAII清理；失败按image/buffer/memory逆依赖释放，CPU异常在边界转failure。新建独立allocation offset=0，禁止超预算后再悄悄缩小尺寸。

`std::expected<std::shared_ptr<const FrameResourceTable>,RenderingFailure> realizeFrame(const Interoperability::OwnedFrameRealizationInput& realizationInput)`。该类型归09，拥有execution、规范化计划数组与ResourceRequestBatch，不是Java对象地址。算法：

```text
Core/src/main/java/BarriEww/Core/Rendering/Resources/ExternalResourceReadiness.java
Core/src/main/java/BarriEww/Core/Rendering/Resources/ExternalResourceRegistration.java
check owner thread, device generation, execution identity and all capacities
validate all logical handles/descriptions/usage/ranges and frozen producer contracts
preflight pipeline/layout capabilities and upload format/pitch/budget
build candidate table + rollback list without publishing global latest
for each live canonical leaf:
    borrow registered external object, reuse safe compatible backing, or create new backing
    preserve old frame backing; no overwrite of in-flight ranges without planned ordering
    resolve/create views and checked BufferSlice
material requests -> parameter/texture representations, complete BindingPlan, ready PipelineLease
copy upload bytes into Native-owned staging or mapped upload ranges
verify all readiness waits and initialization are already represented by frozen plan
construct immutable FrameResourceTable and reserve owner-map insertion capacity
publish table token and logical->physical version links atomically
return stable table; any earlier failure rolls back candidates and returns failure/replan
```

发布点是candidate完整且所有绑定布局/Pipeline可用之后；上传GPU执行可以尚未发生，但必须有图内已声明producer或真实外部token。pool命中不省初始化。发现未声明GPU工作、不可兼容fallback或新访问返回重规划失败，不直接append隐式命令。候选rollback只销毁本次尚未被任何提交引用的对象/释放新lease，不销毁从池/旧帧借来的共享backing；已发布旧表完全不改。

- `std::expected<std::shared_ptr<const FrameResourceTable>,RenderingFailure> retainFrame(uint64_t frameTableIdentifier)`：owner线程lookup当前runtime/device受检token，复制强引用；关闭/失效拒绝新retain。
- `void releaseFrame(uint64_t frameTableIdentifier)`：消费Javaowner token一次，eraseowner表；execution/cache引用仍保留；不得立即destroy其Vk对象。双重释放在边界拒绝/按consumed状态处理。
- `std::expected<void,RenderingFailure> releaseLogicalResources(std::span<const ResourceHandle> resourceHandles)`：显式撤销ASSET/PERSISTENT owner保留；先验证全数组exact handle/device与重复项，再批量把当前版本m_has_logical_retention=false并markRetiring。旧frame/cache/GPU使用不受影响；不允许同slot不同generation误释放新资源。09新增独立操作承载，不能借releaseFrame偷清资产保留。基线不自主驱逐仍被owner保留的资产；以后驱逐必须向Core失效内容可用合同。
- `std::expected<void,RenderingFailure> releaseResourceVersions(std::span<const ResourceVersionReference> resourceVersions)`：按完整logical handle + descriptionRevision + contentVersion选择所有对应backing，先校验再一次撤销其retention；重复已释放或从未实现的版本幂等无操作，不能匹配相同slot的新generation或同handle新内容。Core只在该旧版本全部AssetSnapshot/dependency pins退出后调用。未知规范非法键报错，正确但已无对象的键成功；真实销毁仍等lease和GPU完成。卸载的releaseLogicalResources撤该完整handle所有版本；热更只用本接口精确撤旧版本。
- `std::expected<void,RenderingFailure> prepareSubmittedUseCapacity(uint32_t receiptCount,uint64_t resourceUseCount)`：SubmissionCoordinator提交前调用，预留receipt/每backing/descriptor/pipeline使用账本与retire容器；checked乘加与硬预算，失败在vkQueueSubmit前退出。单owner线程保证预留不被别的submit抢走。
- `void recordSubmittedUse(const Execution::SubmissionReceipt& submissionReceipt) noexcept`：仅driver成功且CompletionTracker已准备发布token时调用；按真实resourceUses匹配frame table backingIdentifier/generation，登记每队列lastUse；本批录制引用的BindingView/PipelineLease也保活至token完成。保守基线允许把所属FrameResourceTable全部绑定/pipeline关联本批token，代价是晚回收；worker-local binding由recording result携lease，不能遗漏。此步骤不得分配失败或调用Java。
- `void collectRetired(const Execution::CompletionTracker& completionTracker)`：资源线程扫描atomic通知与retired；必须该精确版本逻辑retention已撤销、m_recording_lease_count为0、cache lease退出、全部token isComplete且外部detach条件满足，才按view→image/buffer→memory顺序回收；新版本发布本身不撤旧资产版本retention。未知token失败不按完成处理。扫描基线O(retired count)，后续可按队列completion桶优化，接口不变。
- `void markDeviceLost() noexcept`：停止resolve/new retain，当前代backing/pool全部QUARANTINED；不调用isComplete伪造完成，不把旧对象放新池；执行系统先终结Worker/receipt，再走明确设备失效teardown。
- `void close()`：资源owner线程，先上层停止enqueue/submit并drain或device-lost teardown，检查CPU lease无逃逸；按依赖反序释放，再结束外部detach；最后才允许借用VulkanContext寿命结束。

`RetiredResourceEntry`字段`shared_ptr<ResourceBacking> m_backing`,`vector<CompletionToken> m_required_completions`,`bool m_requires_external_detach`；构造三参数，引用尚未完成的每队列最大token；不能仅把retire时间设为frame+N。

## 6. 上传计划和可见性

`ResourceUploadPlan`字段`vector<ResourceUpload> m_uploads`（自有bytes）、`vector<BackingLease> m_staging_leases`、`vector<CompletionToken> m_external_producers`，以及`uint64_t m_total_byte_size`；构造时checked汇总。static `std::expected<ResourceUploadPlan,RenderingFailure> prepare(const ResourceRequestBatch& resourceRequests,std::span<const ResolvedResourceReference> resolvedResources,std::span<const BackingLease> stagingLeases,const Foundation::RenderingLimits& renderingLimits)`在table发布前从已解析leaf数组和manager已创建的staging leases生成，不依赖尚未构造的FrameResourceTable以避免循环；公开结果只读getUploads/getStagingLeases/getExternalProducers/getTotalByteSize。staging是已声明上传操作的私有物化细节，预算和操作数量在Freeze时已知；不暴露给任意其他Pass、无外部alias，08 SubmittedBatchLease直接保住它到copy完成。不能让本类私自拥有另一个Vk分配器或新增用户可见依赖。

`PreparedResourceUpload`字段final `ResourceUpload m_upload_description`、`std::optional<BackingLease> m_staging_lease`、`ResolvedResourceReference m_destination`；构造三参数，copy种类必须有staging、HOST_WRITE无staging，description target与destination一致；getDescription/getStagingLease/getDestination、getUploadIdentifier/getDeclaredPassIdentifier（代理description）。ResourceUploadPlan另持`vector<PreparedResourceUpload> m_prepared_uploads`和`unordered_map<uint64_t,size_t> m_upload_indices`，prepare时填完并验证唯一ID。`const PreparedResourceUpload& getUpload(uint64_t uploadIdentifier) const`受检lookup；未知ID报结构化recording失败。

08 UPLOAD任务只携本帧uploadIdentifiers；Worker检查getDeclaredPassIdentifier匹配当前Pass，读取Native staging/target录制copy；HOST_WRITE虽已memcpy，也由对应UPLOAD任务及visibility关系承接实际producer，直到真实submit receipt才发布内容可用。Realize只准备，不自行提交GPU上传。

HOST_WRITE路径先选择未在GPU读取的独立BufferSlice，memcpy到映射区；非coherent按nonCoherentAtomSize向外对齐flush范围并检查allocation bounds；上传写作为host stage/access进入提交内存依赖。buffer/image copy路径先复制到staging，然后由已声明transfer任务录制copy，消费者等待相应barrier/queue token。staging在copy真实提交完成前不复用；取消未submit可释放CPU lease，部分submit按真实token保留。readback采用invalidate+完成检查，不能在host pointer已返回时当数据ready。

读取结果的完整闭环采用`ResourceUsage.HOST_READ=8192`（新0.2协议值，既有DEVICE_ADDRESS=4096不变）：11 Readback Pass声明image TRANSFER_SOURCE与READBACK内存buffer TRANSFER_DESTINATION，输出GraphOutputKind.READBACK/finalUsage HOST_READ；Native同步lowering在copy之后生成TRANSFER_WRITE→HOST_READ的HOST stage屏障。09 `readCompletedOutput`仅在实际producer token及相关输出使用已确认完成、所请求range已定义时，按nonCoherentAtomSize扩大到合法allocation范围invalidate后同步复制Native bytes到response，Java拿自有结果。未完成返回明确状态，不返回映射指针或旧像素；本次复制期间仍持table/backing lease。映射内存或缓存一致性不替代GPU完成和HOST_READ屏障。

首版READBACK输出严格限定`ResourceOwnership.TRANSIENT`且buffer memoryKind为READBACK；Compile/Native realization双侧拒绝PERSISTENT/ASSET/BORROWED读回输出。该输出table或ticket owner仍保留时，**其backing内容属于本次执行，不允许后帧原位复用或覆写，即使旧producer已完成**。realize对另一个execution的同canonical logical handle分配不同backing，不能仅因description/content版本相同命中旧backing；只能从全部owner lease退出且GPU完成的池对象建立新backing身份。readCompletedOutput持table lease至同步复制结束，返回Java自有bytes后才释放本次读取lease。这样旧ticket晚读得到旧帧内容；等待旧token本身不能防新帧覆盖。未来持久readback必须先增加显式CPU内容读预留及取消/完成协议，不能直接放宽ownership条件。

GPU-local image首次layout为undefined，来自pool也不得凭残留像素宣布内容有效。外部producer导入必须带真实状态、queue owner和completion；Java不能随意发一个“loaded=true”。参数小不意味着可省同步。

## 7. Native Bindings 类型、字段和接口

以下头文件根 `Native/include/BarriEww/Rendering/Bindings/`，实现根 `Native/src/Rendering/Bindings/`，namespace `BarriEww::Rendering::Bindings`；所有类独立.hpp/.cpp。Core描述的Native镜像：ShaderStage、DescriptorKind、BindingFrequency、SamplerFilter、SamplerAddressMode、SamplerBorderColor、SamplerDescription、BindingSlotDescription、BindingLayoutDescription、PipelineAttachmentDescription、PipelineDescription、PipelineBlendPreset（枚举仅.hpp），字段语义逐项同第2节，宽度/校验由09解码负责。另建`ShaderStageProgram.hpp`：ShaderStage m_stage、std::string m_entry_point、std::vector<std::byte> m_program_bytes，构造与getter同05；Native没有凭空引用Materials namespace。

| 类型 | 字段、初值、所有权 |
| --- | --- |
| BindingLayoutBacking | `uint64_t m_identifier`>0；`BindingLayoutDescription m_description`；`vector<VkDescriptorSetLayout> m_set_layouts`；`VkPipelineLayout m_pipeline_layout=VK_NULL_HANDLE`；layout cache创建，lease期间不可改 |
| BindingLayoutCache | `VkDevice m_device`借用；`vector<shared_ptr<const BindingLayoutBacking>> m_entries=空`，`uint64_t m_next_identifier=1`；资源owner线程；首版描述全相等线性查找，预算内可接受，后续hash必须完整比较防碰撞 |
| SamplerBacking | `uint64_t m_identifier`；`SamplerDescription m_description`；`VkSampler m_sampler=VK_NULL_HANDLE`，Native自有 |
| SamplerCache | `VkDevice m_device`；`vector<shared_ptr<const SamplerBacking>> m_entries=空`；`uint64_t m_next_identifier=1`；资源owner创建、不可变共享 |
| BindingResource | `BindingSlotDescription m_slot`；`uint32_t m_element_index`；`optional<Resources::ResolvedResourceReference> m_resource_reference`；`shared_ptr<const SamplerBacking> m_sampler`可空；资源与descriptor种类一致；sampler-only的resource为空，image/buffer种类必须非空，不伪造image引用 |
| BindingPlan | `uint64_t m_identifier`；`shared_ptr<const BindingLayoutBacking> m_layout`；`vector<BindingResource> m_resources`；`BindingFrequency m_frequency`；发布后固定身份/范围/layout/backing版本，不存可变global lookup |
| DescriptorPoolPage | `VkDescriptorPool m_pool=VK_NULL_HANDLE`；`uint64_t m_page_generation=1`；`uint32_t m_capacity/m_allocated_count=构造/0`；`uint32_t m_owner_worker_identifier`；`vector<CompletionToken> m_last_uses=预留`；`bool m_is_retiring=false`；单Worker分配，owner线程完成后reset |
| BindingAllocation | `shared_ptr<DescriptorPoolPage> m_page`；`vector<VkDescriptorSet> m_sets`；`shared_ptr<const BindingLayoutBacking> m_layout`；`vector<Resources::BackingLease> m_resource_leases`；`vector<shared_ptr<const SamplerBacking>> m_sampler_leases`；完整绑定不可变，不修改在途set |
| BindingView | `uint64_t m_binding_plan_identifier`；`shared_ptr<const BindingAllocation> m_allocation`；getBindingPlanIdentifier/getAllocation，标准copy/move保持CPU lease |
| BindingContext | `uint32_t m_owner_worker_identifier`；`vector<shared_ptr<DescriptorPoolPage>> m_pages=预留`；`vector<VkWriteDescriptorSet> m_write_scratch=预留`；`vector<VkDescriptorBufferInfo> m_buffer_scratch=预留`；`vector<VkDescriptorImageInfo> m_image_scratch=预留`；`vector<BindingView> m_local_cache=有界预留`；frame recording context独占 |
| PipelineBacking | `uint64_t m_identifier`；`PipelineDescription m_description`；`VkPipeline m_pipeline=VK_NULL_HANDLE`；`shared_ptr<const BindingLayoutBacking> m_layout`；`vector<CompletionToken> m_last_uses=预留`；Native自有，layout被保活 |
| PipelineLease | `shared_ptr<const PipelineBacking> m_backing`；copy/move；getBacking只读 |
| PipelineCache | `VkDevice m_device`借用；`vector<shared_ptr<const PipelineBacking>> m_entries=空`；`uint64_t m_next_identifier=1`；`VkPipelineCache m_driver_cache=VK_NULL_HANDLE`可选；`size_t m_maximum_pipeline_count`；资源owner线程创建/发布 |

这些Backing的销毁都由manager退休执行，不依赖任意线程shared_ptr析构直接VkDestroy。每个getter以表字段去m_改get完整CamelCase；布尔isRetiring；raw Vulkan句柄getter只供Native内建录制，不能穿过Java公共资源API。

BindingContext补字段`vector<shared_ptr<BindingAllocation>> m_available_allocations=预留`、`uint32_t m_maximum_cache_entries`正值、`uint64_t m_next_cache_sequence=1`和`vector<uint64_t> m_cache_sequences`与cache平行。prepareCapacity必须预创建allocation对象、shared_ptr控制块及其sets/resource/sampler vectors容量；resolveBindings不能在逐draw调用make_shared或增长vector。满cache按最旧sequence淘汰自己的CPU引用，recording/SubmittedBatchLease的引用不受影响；不能以cache淘汰为由reset仍在用的pool。allocation只有全部使用完成后才能回available列表，容量耗尽受控失败/由Prepare选择共享绑定路径，不临时堆分配。

默认共享路径：GraphicsResourceManager字段`Bindings::BindingContext m_preparation_binding_context`（owner identifier=0，仅资源协调线程）；Realize阶段根据完整BindingPlan生成共享BindingView。FrameResourceTable额外final`vector<Bindings::BindingView> m_shared_binding_views`；`std::optional<BindingView> getSharedBindingView(uint64_t bindingPlanIdentifier) const`返回已发布副本。Worker优先使用它；只有明确选用局部策略且容量已预留才走私有resolveBindings。两条路径都固定到相同BindingPlan，不修改FrameResourceTable。

完整操作：

- `BindingLayoutCache::resolve(const BindingLayoutDescription&)->expected<shared_ptr<const BindingLayoutBacking>,RenderingFailure>`：描述/limits/device features预检→按完整描述查cache→候选依次创建set layouts及pipeline layout→全成功后发布；失败反序destroy候选，已有entry不变。跨stage push范围兼容与descriptor array count必须检查。
- `SamplerCache::resolve(const SamplerDescription&)->expected<shared_ptr<const SamplerBacking>,RenderingFailure>`：完整key、能力验证、创建/发布；失败不插cache；aniso能力不可用必须拒绝或在Prepare使用已声明兼容描述，不能Native静默改值。
- `BindingContext::prepareCapacity(uint32_t maximumBindingCount,uint32_t maximumWriteCount)->expected<void,RenderingFailure>`：录制前预分配pool pages/scratch/cache容量；超预算在任务接受前失败。Worker inner loop不创建无界vector或等待全局cache锁。
- `BindingContext::resolveBindings(const BindingPlan& bindingPlan,const Resources::FrameResourceTable& resourceTable)->expected<BindingView,RenderingFailure>`：验证plan属于table；完整key查worker cache（layout+backing/version+view/range+sampler+数组元素）；未命中从私有page分配sets，填预留descriptor info/write数组，VkUpdateDescriptorSets后生成immutable allocation/view。候选失败释放/废弃本次slot，既有set不变；pool容量耗尽返回受控recording failure，不能临时改全局映射。只依据stable plan，不回写FrameResourceTable。
- `BindingContext::recordBindings(const BindingView& bindingView,VkCommandBuffer commandBuffer,VkPipelineBindPoint pipelineBindPoint) const noexcept`：绑定已存在sets，按layout的连续set groups录制；索引及dynamic offsets在任务验证阶段确定。该方法不upload、不编译shader、不创建Pipeline。
- `BindingContext::resetCompletedPages(const Execution::CompletionTracker&)`：在Worker停止使用对应page并所有allocation lease退出、token完成后才reset；page generation+1，旧BindingView永不重新有效。reset失败隔离page并报告，不复用坏pool。
- `PipelineCache::requestPipeline(const PipelineDescription& pipelineDescription)->expected<PipelineLease,RenderingFailure>`：按完整key查→resolve layout→创建全部stage modules→组装graphics/compute→create pipeline→始终释放临时shader modules→成功才发布。graphics配置含format/sample/depth/cull/topology/blend/vertex接口/动态state；不复用旧push-only PipelineLayout。失败rollback所有候选对象；保留旧key版本。
- `PipelineCache::collectRetired(const CompletionTracker&)`：停止持有不再被业务/帧/cache引用的entry，完成后destroy pipeline再layout；驱动磁盘cache不作为正确性条件，拒绝跨device/driver错误复用。

blend preset固定映射：DISABLED关闭；STRAIGHT_ALPHA颜色srcAlpha/oneMinusSrcAlpha，alpha one/oneMinusSrcAlpha；PREMULTIPLIED_ALPHA颜色one/oneMinusSrcAlpha，alpha同前；ADDITIVE颜色one/one、alpha one/one；操作全部ADD。shader透明分类与输出是否premultiplied必须Prepare明确匹配。

首版普通descriptor不需要descriptor indexing能力。后续bindless单独新增table/page generation+slot lease和实际可达资源访问集合；不把descriptor index当AssetIdentifier。现有PushDescriptorSet opcode不等于本章已实现，新增命令按09版本化。

## 7.1 Presentation尾段的资源读租约

presentation不另建物理分配权威。10定义的内部尾段执行通过同GraphicsResourceManager建立只读FrameResourceTable，导入world GraphOutput**既有canonical handle及固定backing**，不能按相同description再分配另一张空image。宿主图与swapchain按外部借用/呈现owner合同登记。尾段实际submit产生内部receipt，登记读取world output、host image和写swapchain的使用及所需binding leases；这些token必须参与关联world执行的pending/device-complete和frame-slot回收。

Native内部构建入口 `std::expected<std::shared_ptr<const FrameResourceTable>,RenderingFailure> createPresentationResourceTable(const ExecutionIdentity& presentationExecutionIdentity,const ResolvedResourceReference& worldOutput,std::span<const ResolvedResourceReference> externalAttachments)`：只允许10已验证的引用和state合同，按候选表同样预算/rollback/publish；复制lease不复制像素、不创建另一个canonical对象。首版直接把history叶子作为presentation输出拒绝；ToneMapping写独立瞬态world output，避免额外尾段reader绕过history reservation协议。扩展此能力时必须把尾段读加入history reader登记，不能只保Vk对象而漏内容覆盖约束。

## 8. 失败注入与可执行验收

### 8.1 Native资源状态实例化

新增Resources根的`ResourceStateRecord.hpp`、`PassResourceState.hpp`、`ResourceBarrierDescription.hpp`、`ResourceSynchronizationPlan.hpp/.cpp`、`ResourceSynchronizationInstance.hpp/.cpp`、`ResourceStateTracker.hpp/.cpp`。这些类型处理layout/stage/access/queue状态，不与第3节PhysicalResourceState（生命周期）混为同一枚举。02 FramePlan只含逻辑usage，具体后端barrier必须由此落地。

`ResourceStateRecord`字段：`uint64_t m_backing_identifier/m_backing_generation`、`ResourceRange m_range`、`VkImageLayout m_image_layout`（buffer固定UNDEFINED仅作未使用标记）、`VkPipelineStageFlags2 m_stage_mask`、`VkAccessFlags2 m_access_mask`、`uint32_t m_queue_family_identifier`、`uint64_t m_state_revision`、`vector<CompletionToken> m_accepted_uses`。新自有image初始layout UNDEFINED、stage/access=NONE；buffer同无内容合同，外部对象从已验证registration初始化。只在真实submit后推进accepted状态；它描述已接受队列工作执行后的逻辑状态，不要求CPU等待GPU完成。

`ResourceBarrierDescription`字段：`uint64_t m_destination_pass_identifier`、`ResourceHandle m_resource_handle`、`ResourceRange m_range`、`ResourceStateRecord m_expected_source`、`ResourceStateRecord m_destination_state`、`vector<CompletionToken> m_required_completions`。只表达冻结计划允许的资源/范围；新stage/access来源可以保守扩大，不能隐藏新资源。队列族转移同时具有release/acquire位置；首版单graphics queue，非同queue要求在能力不足时拒绝。

`PassResourceState`不可变字段`uint64_t m_pass_identifier`、`ResourceHandle m_resource_handle`、`ResourceStateRecord m_state`；完整三参数构造，pass>0且handle/backing/range属于同表，getPassIdentifier/getResourceHandle/getState只读。此包装把模板状态映射到具体Pass，不能用没有pass关联的裸state数组猜第几个batch使用哪个入口。

`ResourceSynchronizationPlan`字段final`ExecutionIdentity m_execution_identity`、`vector<ResourceBarrierDescription> m_internal_barriers`、`vector<PassResourceState> m_required_entries`、`vector<PassResourceState> m_exit_states`。完整构造四参数，所有backing属于FrameResourceTable、范围可覆盖、Pass ID存在且拓扑顺序满足要求；getExecutionIdentity/getInternalBarriers/getRequiredEntries/getExitStates只读span。FrameResourceTable增加final`ResourceSynchronizationPlan m_synchronization_plan`及`getSynchronizationPlan()`。这是冻结的用途、任务内部假设和合法边界模板；**跨执行真实source状态不是Realize时永久冻结的结论**。Worker只录制已确定的任务内部同步，提交协调器拥有任务之间及批次入口/出口的同步primary，不能向已关闭Worker primary插命令。

`ResourceSynchronizationInstance`是每次提交尝试的不可变候选，字段`ExecutionIdentity m_execution_identity`、`uint64_t m_submission_batch_identifier`、`vector<ResourceBarrierDescription> m_pre_barriers/m_post_barriers`、`vector<ResourceStateRecord> m_observed_entries/m_submitted_exit_states`、`vector<CompletionToken> m_required_completions`。完整七参数构造，批次>0、所有范围来自plan；getExecutionIdentity/getSubmissionBatchIdentifier/getPreBarriers/getPostBarriers/getObservedEntries/getSubmittedExitStates/getRequiredCompletions返回值/只读span。owner是SubmissionCoordinator的候选同步包，连同owner command-pool lease保留到实际token完成；它不回写FrameResourceTable，不拥有新的逻辑资源。某次候选取消可直接释放尚未提交的包。

`ResourceStateTracker`字段`uint64_t m_device_generation`、`vector<ResourceStateRecord> m_accepted_states=空`、`uint32_t m_maximum_partition_count`；全部资源/提交owner线程访问，没有Worker写入。记录按backing+generation+range分区，首版可扩大到整个image subresource或buffer，扩大必须保守保留全部source stage/access及访问依赖；超分区预算显式BUDGET_EXCEEDED，不丢历史writer。构造`ResourceStateTracker(uint64_t deviceGeneration,uint32_t maximumPartitionCount)`。

方法：

- `std::expected<ResourceSynchronizationPlan,RenderingFailure> prepare(const Interoperability::OwnedFrameRealizationInput& realizationInput,std::span<const ResolvedResourceReference> resolvedResources) const`：将每个逻辑usage映射Vk stage/access及legal image layout；根据02顺序与state-transition约束模拟内部状态，生成任务所需入口/内部barrier/出口模板。完整映射规则：attachment使用color/depth attachment阶段和读写；sampled用实际shader stage集合并SHADER_READ；storage使用GENERAL及shader read/write；transfer用TRANSFER读写及src/dst layout；host-write用HOST/HOST_WRITE并接后续consumer；HOST_READ输出用HOST/HOST_READ且源包含transfer写；present只外部尾段可用。映射必须校验能力；legacy后端不能表示sync2高位时拒绝或使用已实现的sync2入口，不截断。
- `std::expected<ResourceSynchronizationInstance,RenderingFailure> instantiate(const ResourceSynchronizationPlan& synchronizationPlan,const Execution::SubmissionBatchDescription& submissionBatch,std::span<const Execution::SubmissionResourceUse> actualResourceUses,std::span<const CompletionToken> resolvedDependencies) const`：所有实际前驱receipt可用、宿主安全窗口成立后，按已验证batch的pass/实际uses选择模板；读本tracker最新accepted source状态和依赖，合并所有重叠reader/writer scope，构造从actual source到固定task入口的pre-barriers及出口post-barriers。只有source变化时通常只需重新录制owner同步primary；不能让每个排队history执行被迫重新realize。若queue所有权合同缺失、任务内部假设或允许访问不兼容，返回RECORDING_FAILED并要求取消/重新规划相应未提交任务。绝不新增未声明资源。FrameResourceTable先于BuildTasks发布，不在其中伪造尚不存在的batch映射。
- `std::expected<void,RenderingFailure> validateEntryStates(const ResourceSynchronizationInstance& synchronizationInstance) const`：driver前检查observed状态仍等于accepted事实；revision变化但layout/queue/scopes/waits仍被候选覆盖可复用，否则报告候选同步包过期，由协调器再次instantiate/录制该包。所有操作在同owner线程串行，正常情况没有该竞争；host重新接入事实同样经过合同验证。单队列免除额外semaphore不免除内存barrier。
- `void commitSubmittedStates(const ResourceSynchronizationInstance& synchronizationInstance,const CompletionToken& completionToken) noexcept`：driver成功后按该候选真实出口和范围推进accepted states、stage/access联合及queue owner，checked revision预先留余量；所需分区/vector容量已在提交前准备。失败批次不能推进；partial submit只推进成功前缀。Core慢poll与本事实无关。
- `void markDeviceLost() noexcept`清正常可安排状态，未来prepare失败；旧GPU对象仍由隔离teardown处理，不声称完成。

GraphicsResourceManager持`ResourceStateTracker m_resource_state_tracker`；公开包装`std::expected<ResourceSynchronizationInstance,RenderingFailure> prepareSubmissionSynchronization(const FrameResourceTable& frameResourceTable,const Execution::SubmissionBatchDescription& submissionBatch,std::span<const Execution::SubmissionResourceUse> actualResourceUses,std::span<const CompletionToken> resolvedDependencies) const`、`std::expected<void,RenderingFailure> validateSubmissionStates(const ResourceSynchronizationInstance& synchronizationInstance) const`和`void commitSubmittedStates(const ResourceSynchronizationInstance& synchronizationInstance,const CompletionToken& completionToken) noexcept`供08调用。submit步骤固定：预留所有容量→实例化actual state→录制owner同步primary→validate entry→driver submit→CompletionTracker记录→commit状态及recordSubmittedUse→公开receipt。录制或候选取消不会改变accepted状态。

若本批依赖同执行尚未提交的前序batch，内部required entry由FramePlan前序exit构造，但actual source的实例化只能在前序成功receipt后进行。跨执行未提交前驱仍由06/08计划依赖门控；前驱取消会取消后继，不产生不存在的token。同步包重新实例化或任务重录次数均受RenderingLimits约束，反复争用时上层延迟该帧，不能无限循环。

新增`Native/tests/Rendering/Resources/ResourceStateTrackerTests.cpp`：same-layout不同access、多个reader联合source scope、future plan取消、两次Realize之间其他执行提交、错queue family、undefined首次clear、partial submit、device loss；测试观察实际提交前拒绝陈旧barrier及成功后才更新state。此模块新增文件完整路径在本段前缀中唯一确定，后附manifest同样补列。

Native测试完整目录`Native/tests/Rendering/Resources/`：`GraphicsResourceManagerTests.cpp`、`PhysicalResourceFailureTests.cpp`、`ExternalResourceLeaseTests.cpp`、`FrameResourceTableTests.cpp`、`ResourceUploadTests.cpp`；`Native/tests/Rendering/Bindings/`：`BindingContextTests.cpp`、`PipelineCacheTests.cpp`、`BindingLifetimeTests.cpp`。Core `.../Rendering/Bindings/`新增`BindingDescriptionTests.java`和`PipelineDescriptionTests.java`。

1. 各VkCreate/Allocate/Bind/Map/View/Layout/Pool/Pipeline失败点逐个注入；旧已发布表不变，新候选零泄漏；CPU容器分配失败同样cover。
2. resize/new generation：旧table仍resolve旧backing，新的table用新backing；同Texture跨Material只分配一次canonical叶子；alias View保住父Image。
3. host borrow：读取/写入按合同正确，释放本方view不destroy宿主Image；有未提交CPU lease或GPU token时detach未完成；device lost不回正常池。
4. recording完成但未submit不销毁CPU捕获资源；submit成功Core尚未poll时Native lastUse已登记；部分submit只保实际使用且未提交候选可取消。
5. descriptor在多帧在飞时不原位修改；page reset必须等待全部allocations；worker私有绑定不改table；cache key漏view/range/代际的变体测试。
6. Material参数buffer、纹理copy、采样draw回读像素；非coherent平台验证flush/invalidate边界；copy后消费同步和staging重用验证。
7. Pipeline变化覆盖stage program/interface/layout/format/sample/state/geometry；不支持wire字段明确拒绝，旧golden/Version1测试不变。
8. 压力测试记录峰值backing/待退休bytes/descriptor pages/Pipeline数量/等待时间；关闭缓存输出相同。性能优化不以测试只检查“没有崩溃”结项。


## Complete new-file manifest

```text
Core/src/main/java/BarriEww/Core/Rendering/Bindings/ShaderStage.java
Core/src/main/java/BarriEww/Core/Rendering/Bindings/DescriptorKind.java
Core/src/main/java/BarriEww/Core/Rendering/Bindings/BindingFrequency.java
Core/src/main/java/BarriEww/Core/Rendering/Bindings/SamplerFilter.java
Core/src/main/java/BarriEww/Core/Rendering/Bindings/SamplerAddressMode.java
Core/src/main/java/BarriEww/Core/Rendering/Bindings/SamplerBorderColor.java
Core/src/main/java/BarriEww/Core/Rendering/Bindings/SamplerDescription.java
Core/src/main/java/BarriEww/Core/Rendering/Bindings/BindingSlotDescription.java
Core/src/main/java/BarriEww/Core/Rendering/Bindings/BindingLayoutDescription.java
Core/src/main/java/BarriEww/Core/Rendering/Bindings/PipelineBlendPreset.java
Core/src/main/java/BarriEww/Core/Rendering/Bindings/PipelineAttachmentDescription.java
Core/src/main/java/BarriEww/Core/Rendering/Bindings/PipelineDescription.java
Native/include/BarriEww/Rendering/Resources/ResourceOwnership.hpp
Native/include/BarriEww/Rendering/Resources/ResourceUsage.hpp
Native/include/BarriEww/Rendering/Resources/ImageDimension.hpp
Native/include/BarriEww/Rendering/Resources/PhysicalResourceState.hpp
Native/include/BarriEww/Rendering/Resources/ImageResourceDescription.hpp
Native/include/BarriEww/Rendering/Resources/BufferResourceDescription.hpp
Native/include/BarriEww/Rendering/Resources/ResourceVersionReference.hpp
Native/include/BarriEww/Rendering/Resources/ResourceRequestEntry.hpp
Native/include/BarriEww/Rendering/Resources/ResourceUpload.hpp
Native/include/BarriEww/Rendering/Resources/ResourceRequestBatch.hpp
Native/include/BarriEww/Rendering/Resources/ResolvedResourceReference.hpp
Native/include/BarriEww/Rendering/Resources/RetiredResourceEntry.hpp
Native/include/BarriEww/Rendering/Resources/ExternalResourceRequest.hpp
Native/include/BarriEww/Rendering/Resources/ExternalResourceReadiness.hpp
Native/include/BarriEww/Rendering/Resources/NativeResolvedMaterial.hpp
Native/include/BarriEww/Rendering/Bindings/ShaderStage.hpp
Native/include/BarriEww/Rendering/Bindings/DescriptorKind.hpp
Native/include/BarriEww/Rendering/Bindings/BindingFrequency.hpp
Native/include/BarriEww/Rendering/Bindings/SamplerFilter.hpp
Native/include/BarriEww/Rendering/Bindings/SamplerAddressMode.hpp
Native/include/BarriEww/Rendering/Bindings/SamplerBorderColor.hpp
Native/include/BarriEww/Rendering/Bindings/SamplerDescription.hpp
Native/include/BarriEww/Rendering/Bindings/BindingSlotDescription.hpp
Native/include/BarriEww/Rendering/Bindings/BindingLayoutDescription.hpp
Native/include/BarriEww/Rendering/Bindings/PipelineAttachmentDescription.hpp
Native/include/BarriEww/Rendering/Bindings/PipelineDescription.hpp
Native/include/BarriEww/Rendering/Bindings/MaterialRenderState.hpp
Native/include/BarriEww/Rendering/Bindings/PipelineBlendPreset.hpp
Native/include/BarriEww/Rendering/Bindings/ShaderStageProgram.hpp
Native/include/BarriEww/Rendering/Resources/ResourceBacking.hpp
Native/src/Rendering/Resources/ResourceBacking.cpp
Native/include/BarriEww/Rendering/Resources/BackingLease.hpp
Native/src/Rendering/Resources/BackingLease.cpp
Native/include/BarriEww/Rendering/Resources/ResourceViewBacking.hpp
Native/src/Rendering/Resources/ResourceViewBacking.cpp
Native/include/BarriEww/Rendering/Resources/FrameResourceTable.hpp
Native/src/Rendering/Resources/FrameResourceTable.cpp
Native/include/BarriEww/Rendering/Resources/ExternalResourceRegistration.hpp
Native/src/Rendering/Resources/ExternalResourceRegistration.cpp
Native/include/BarriEww/Rendering/Resources/PhysicalAllocationPool.hpp
Native/src/Rendering/Resources/PhysicalAllocationPool.cpp
Native/include/BarriEww/Rendering/Resources/ResourceUploadPlan.hpp
Native/src/Rendering/Resources/ResourceUploadPlan.cpp
Native/include/BarriEww/Rendering/Resources/PreparedResourceUpload.hpp
Native/include/BarriEww/Rendering/Resources/ResourceStateRecord.hpp
Native/include/BarriEww/Rendering/Resources/PassResourceState.hpp
Native/include/BarriEww/Rendering/Resources/ResourceBarrierDescription.hpp
Native/include/BarriEww/Rendering/Resources/ResourceSynchronizationPlan.hpp
Native/src/Rendering/Resources/ResourceSynchronizationPlan.cpp
Native/include/BarriEww/Rendering/Resources/ResourceSynchronizationInstance.hpp
Native/src/Rendering/Resources/ResourceSynchronizationInstance.cpp
Native/include/BarriEww/Rendering/Resources/ResourceStateTracker.hpp
Native/src/Rendering/Resources/ResourceStateTracker.cpp
Native/include/BarriEww/Rendering/Resources/GraphicsResourceManager.hpp
Native/src/Rendering/Resources/GraphicsResourceManager.cpp
Native/include/BarriEww/Rendering/Bindings/BindingLayoutBacking.hpp
Native/src/Rendering/Bindings/BindingLayoutBacking.cpp
Native/include/BarriEww/Rendering/Bindings/BindingLayoutCache.hpp
Native/src/Rendering/Bindings/BindingLayoutCache.cpp
Native/include/BarriEww/Rendering/Bindings/SamplerBacking.hpp
Native/src/Rendering/Bindings/SamplerBacking.cpp
Native/include/BarriEww/Rendering/Bindings/SamplerCache.hpp
Native/src/Rendering/Bindings/SamplerCache.cpp
Native/include/BarriEww/Rendering/Bindings/BindingResource.hpp
Native/src/Rendering/Bindings/BindingResource.cpp
Native/include/BarriEww/Rendering/Bindings/BindingPlan.hpp
Native/src/Rendering/Bindings/BindingPlan.cpp
Native/include/BarriEww/Rendering/Bindings/DescriptorPoolPage.hpp
Native/src/Rendering/Bindings/DescriptorPoolPage.cpp
Native/include/BarriEww/Rendering/Bindings/BindingAllocation.hpp
Native/src/Rendering/Bindings/BindingAllocation.cpp
Native/include/BarriEww/Rendering/Bindings/BindingView.hpp
Native/src/Rendering/Bindings/BindingView.cpp
Native/include/BarriEww/Rendering/Bindings/BindingContext.hpp
Native/src/Rendering/Bindings/BindingContext.cpp
Native/include/BarriEww/Rendering/Bindings/PipelineBacking.hpp
Native/src/Rendering/Bindings/PipelineBacking.cpp
Native/include/BarriEww/Rendering/Bindings/PipelineLease.hpp
Native/src/Rendering/Bindings/PipelineLease.cpp
Native/include/BarriEww/Rendering/Bindings/PipelineCache.hpp
Native/src/Rendering/Bindings/PipelineCache.cpp
```
