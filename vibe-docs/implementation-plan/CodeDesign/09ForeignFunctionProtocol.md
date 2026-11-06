# 09 动态渲染 Foreign Function 协议与受检 Native runtime

> **候选新协议，未发布、未实现。** 本章给出可直接实施和做黄金字节测试的首版布局；落代码时必须登记新增导出及命令版本，不能当成既有 Version 1 的隐式扩展。本章不改变 `barriEww*Presentation*Version1`、`barriEwwValidateCommandStreamModuleVersion1`、既有BECS 0.1/BECM记录。职责与票据见[08](08TaskExecution.md)，presentation对象见[10](10BackendPresentationMod.md)，资源描述见[07](07PhysicalResourcesBindings.md)。

## 1. 唯一的内存运输策略

每次输入调用：Java构造完整、只读、native memory、8字节对齐的请求；Native检查边界并复制到Native拥有的有界存储，再验证复制后的稳定副本；通过后才发布异步执行。返回后Native不保存Java地址、不保留Java MemorySegment、不upcall Java。Java可立即关闭输入Arena；异步Worker只能读Native副本。

不要先校验Java可变内存、再复制并直接信任第二份内容。调用契约禁止Java并发改输入，Native仍以自己的副本作为最终验证对象。长度、数量和相互关系在分配前做最小防溢出检查，完整校验在复制后完成。一次批量调用失败不发布半execution，也不暴露半FrameResourceTable。

FFM全部使用普通non-critical downcall：校验/复制可变长数据、创建资源、录制、driver调用、等待均不满足简单无阻塞critical前提。symbol、FunctionDescriptor及MethodHandle在binding创建时解析一次。Java wrapper线程confined，调用者是Core协调/render线程；Worker只存在Native，故不需要共享Java Arena。

## 2. 文件与类型清单

| 目录 | 新增文件 |
| --- | --- |
| `Core/src/main/java/BarriEww/Core/Interoperability/` | `NativeRenderingRuntime.java`、`RenderingRuntimeCreateInfo.java`、`RenderingProtocol.java`、`RenderingRequestWriter.java`、`RenderingResponseReader.java`、`RenderingProtocolOperation.java`、`RenderingProtocolStatus.java`、`NativeRenderingException.java` |
| `Native/include/BarriEww/Rendering/Interoperability/` | `RenderingRuntimeBoundary.hpp`、`RenderingProtocol.hpp`、`RenderingRequestDecoder.hpp`、`RenderingResponseEncoder.hpp`、`OwnedExecutionInput.hpp`、`OwnedFrameRealizationInput.hpp`、`RuntimeValidationContext.hpp`、`RuntimeState.hpp`、`NativeObjectRegistry.hpp`、`RenderingRuntime.hpp` |
| `Native/src/Rendering/Interoperability/` | `RenderingRuntimeBoundary.cpp`、`RenderingRequestDecoder.cpp`、`RenderingResponseEncoder.cpp`、`RenderingRuntime.cpp` |

`RenderingProtocol`保存全部固定偏移、stride、版本及section编码常量；Java所有常量为`m_...`成员。Native值布局不通过reinterpret_cast直接读文件结构，使用memcpy/显式little-endian读写，避免对齐、别名和host布局依赖。可以有同名wire结构辅助static_assert，但解析不信任native padding。每个新增顶层结构的文件在实际文件清单逐一生成；本章的record表是协议描述，不要求每record建立有行为类。

`NativeExecutionTicket/ExecutionProgress/SubmissionReceipt`在08，`PresentationFrameToken/PresentationConfiguration/PresentationOutcome`在10；本章引用它们，不再建立同义对象。

Native规范化计划镜像独立文件还包括`PlannedPassDescription.hpp`、`PlannedResourceUse.hpp`、`SynchronizationRequirement.hpp`、`GraphOutputDeclaration.hpp`、`ResourceLifetime.hpp`、`RenderingScopeDescription.hpp`、`PassAttachmentDescription.hpp`，都位于本章Interoperability头文件根。其字段逐项对应第5节完整record的语义，索引切片解码为受控span/自有数组；作用是保存已验证跨语言输入，不含Java Helper/Drawer对象、不重新编译图。RenderingProtocolOperation/RenderingProtocolStatus枚举按本章完整数值表定义`int m_protocol_value`、`getProtocolValue/fromProtocolValue`，未知值失败；Native使用同数值显式switch。

## 3. Opaque token注册表，禁止裸C++地址

所有runtime/table/ticket/presentation frame/external registration/binding对象使用`uint64_t`受检token：低32位为`slotIndex+1`，高32位为generation。0无效；为兼容Java正long域，generation限1..0x7fffffff，slotIndex最大0xfffffffe；达到上限永久隔离该槽，不回绕。token是进程内能力引用，不可持久化为资产身份。

`NativeObjectRegistry<ObjectType>`字段：`vector<Entry<ObjectType>> m_entries`、`vector<uint32_t> m_free_indices`、`mutex m_registry_mutex`、`uint32_t m_capacity`。`Entry<ObjectType>`为该模板内部节点，字段`uint32_t m_generation=1`、`shared_ptr<ObjectType> m_object`、`uint64_t m_owner_runtime_token=0`、`bool m_is_owner_reference_live=false`、`bool m_is_quarantined=false`。类型参数不是局部变量，使用完整ObjectType。只有登记表管理这些字段。registry类型分开，runtime token不得作为frame token解码成功。

方法：`insert(shared_ptr<ObjectType> object, uint64_t ownerRuntimeToken)`→expected token；`acquire(uint64_t token, uint64_t expectedOwnerRuntimeToken)`→expected shared_ptr；`releaseOwner(uint64_t token, uint64_t expectedOwnerRuntimeToken)`只消费一次外部owner；`collectUnreferenced()`清理无内部引用条目、增加代际；`quarantineGeneration(...)`防device-lost对象再次分配。重复释放旧token返回STALE_HANDLE，Java close在本地幂等；不能把任意地址强转为ObjectType*。

runtime注册表是进程级唯一入口；其生命周期覆盖所有加载binding。queue owner线程身份与device generation在runtime创建时固定。内部shared_ptr保活不替代GPU完成：GPU账本仍独立持有backing、command与binding leases。

## 4. 字节序、公共请求头与section目录

所有整数little-endian；u32/u64进入Java时先检查不超过语义允许的有符号上限。受检opaque token、计数与业务identity使用正long域；bootstrap/外部注册中的真实Vulkan句柄是外部64位bit pattern，Java long可为负，按原位运输，只把0视为null，不能误套业务identity正数规则。长度为字节；offset相对整个envelope起点，除明确写“blob-relative”的字段。8字节对齐，reserved全零；同版本不接受未知flag或未知section。所有数组必须`count * stride == byteSize`且运算不溢出。section不可与header/directory或其他section重叠；blob内部允许多个只读引用共享同一范围，但不允许越界。

请求魔数使用ASCII `BERT`，版本major=1/minor=0。以下`RequestHeader`为96字节：

| 偏移 | 类型 | 含义 |
| --- | --- | --- |
| 0 | u32 | magic，字节42 45 52 54 |
| 4 / 6 | u16/u16 | major=1 / minor=0 |
| 8 / 12 | u32/u32 | headerByteSize=96 / operationCode |
| 16 / 24 | u64/u64 | totalByteSize / requestSequence |
| 32..63 | ExecutionIdentity32 | 无execution的create/configure等请求全部为0 |
| 64 | u64 | sectionDirectoryOffset，基线96 |
| 72 / 76 | u32/u32 | sectionCount / flags=0 |
| 80 | u64 | frameTableToken；非需要操作为0 |
| 88 | u64 | reserved=0 |

`SectionEntry`32字节：type u32@0、stride u32@4、byteOffset u64@8、elementCount u64@16、byteSize u64@24。目录必须按type升序，同type只出现一次；空可选section可以省略，必需空列表用count=0/byteSize=0且合法offset表达。拒绝重复section和不可达垃圾数据，尾部padding零填充。

### 4.1 共享嵌套record

| record | 完整偏移 |
| --- | --- |
| `ExecutionIdentity32` | graphIdentifier u64@0、definitionRevision u64@8、executionSequence u64@16、viewIdentifier u64@24；均>0 |
| `ResourceHandle32` | registryIdentifier u64@0、slotIndex u32@8、kind u32@12、slotGeneration u64@16、reserved u64@24=0；kind IMAGE=1/BUFFER=2/MATERIAL=3/MESH=4 |
| `ResourceRange40` | kind u32@0、aspectMask u32@4、baseMipmapLevel u32@8、mipmapLevelCount u32@12、baseArrayLayer u32@16、arrayLayerCount u32@20、byteOffset u64@24、byteLength u64@32。BUFFER_BYTES=1：image字段0、length>0；IMAGE_SUBRESOURCES=2：byte字段0、aspect非空且仅COLOR1/DEPTH2/STENCIL4、两count>0。所有端点加法检查溢出。 |
| `CompletionToken24` | deviceGeneration u64@0、queueIdentifier u32@8、reserved u32@12=0、submissionSequence u64@16；只接受真实登记的token |

Java serializer先switch `ResourceRange.getRangeKind()`再读取对应getter，不能调用错误kind getter并依赖其返回0。模式编码READ=1/WRITE=2/READ_WRITE=3，与Foundation显式值一致。

### 4.2 Section代码与stride

| code | 名称 / stride | 使用操作 |
| --- | --- | --- |
| 1 | RUNTIME_CREATE / 128 | create |
| 2 | RUNTIME_LIMITS / 128 | create |
| 10 | PLANNED_PASSES / 64 | realize |
| 11 | PLANNED_RESOURCE_USES / 128 | realize |
| 12 | SYNCHRONIZATION_REQUIREMENTS / 128 | realize |
| 13 | GRAPH_OUTPUTS / 96 | realize |
| 14 | RESOURCE_LIFETIMES / 64 | realize |
| 15 | IDENTIFIERS / 8 | realize/enqueue索引列表 |
| 16 | PASS_ATTACHMENTS / 128 | realize，冻结的完整附件配置 |
| 17 | RENDERING_SCOPES / 48 | realize，Pass内scope身份、区域与附件分组 |
| 20 | RESOURCE_REQUESTS / 96 | realize |
| 21 | IMAGE_DESCRIPTIONS / 64 | realize/registerExternal |
| 22 | BUFFER_DESCRIPTIONS / 32 | realize/registerExternal |
| 23 | RESOURCE_RANGES / 40 | realize |
| 24 | COMPLETION_TOKENS / 24 | realize |
| 25 | RESOURCE_UPLOADS / 128 | realize |
| 26 | MATERIAL_REQUESTS / 128 | realize |
| 27 | MATERIAL_TEXTURES / 96 | realize |
| 28 | SAMPLERS / 64 | realize |
| 29 | BINDING_LAYOUTS / 32 | realize |
| 30 | LAYOUT_BINDINGS / 32 | realize |
| 31 | PIPELINES / 160 | realize |
| 32 | SHADER_BLOBS / 32 | realize |
| 33 | DATA_BYTES / 1 | 上传、SPIR-V、变长layout数据 |
| 40 | RENDER_TASKS / 96 | enqueue |
| 41 | SUBMISSION_BATCHES / 64 | enqueue |
| 42 | EXECUTION_DEPENDENCIES / 24 | enqueue |
| 43 | USE_INDICES / 4 | enqueue |
| 44 | COMMAND_STREAMS / 16 | enqueue，引用COMMAND_BYTES |
| 45 | COMMAND_BYTES / 1 | enqueue |
| 46 | RESOURCE_SLOTS / 96 | enqueue |
| 47 | BINDING_SLOTS / 16 | enqueue |
| 48 | PIPELINE_SLOTS / 16 | enqueue |
| 49 | TABLE_MODULE_BYTES / 1 | enqueue，仅复用已定义的barrier/rendering template描述 |
| 50 | EXTERNAL_RESOURCE / 192 | registerExternal |
| 60 | PRESENTATION_CONFIGURATION / 128 | configurePresentation |
| 61 | PRESENTATION_FRAME_REQUEST / 32 | acquirePresentation |
| 62 | RESOURCE_HANDLES / 32 | releaseLogicalResources，精确逻辑身份数组 |
| 63 | RESOURCE_VERSIONS / 48 | releaseResourceVersions，精确内容/描述版本数组 |
| 64 | READBACK_REQUEST / 48 | readCompletedOutput |
| 100 | RESOLVED_RESOURCES / 112 | realize响应 |
| 101 | RESOLVED_MATERIALS / 48 | realize响应 |
| 102 | EXECUTION_PROGRESS / 64 | enqueue/poll/submit响应 |
| 103 | SUBMISSION_RECEIPTS / 96 | poll/submit响应 |
| 104 | SUBMITTED_RESOURCE_USES / 96 | poll/submit响应 |
| 105 | FAILURE_CONTEXT / 64 | 错误响应 |
| 106 | DETAIL_TEXT / 1 | UTF-8诊断，最多4096字节 |
| 107 | PRESENTATION_OUTCOME / 32 | acquire/poll/submit响应 |
| 108 | DEVICE_CAPABILITIES / 128 | create响应，Native实际启用能力 |
| 109 | FORMAT_CAPABILITIES / 32 | create响应，实际受支持格式表 |

目录code只是新family内部候选值，不占用旧BECM section编号。

## 5. 创建、资源请求与图计划record

### 5.1 runtime创建

`RuntimeCreate128`：instanceHandle@0、physicalDeviceHandle@8、logicalDeviceHandle@16、graphicsQueueHandle@24、presentQueueHandle@32、surfaceHandle@40、deviceGeneration@48、hostOwnerGeneration@56均u64；graphicsQueueFamily@64、presentQueueFamily@68、workerCount@72、queueCapacity@76、maximumFramesInFlight@80、enabledApplicationProgrammingInterfaceVersion@84均u32；maximumTasksPerExecution@88、maximumInputBytes@96、maximumResourceCount@104、enabledCapabilityMask@112、shutdownTimeoutNanoseconds@120均u64。enabledApplicationProgrammingInterfaceVersion是宿主创建时实际选用API版本，不是physical支持上限；capability mask采用DeviceCapabilities feature bits，另bit64声明实际启用KHR_DYNAMIC_RENDERING扩展入口。presentQueue/surface为0表示headless；可见模式第一版要求graphics与present同队列。borrowed设备句柄只允许在这一受控bootstrap入口出现，不成为逻辑资产handle。

`RuntimeLimits128`：前12个u64依次为00 Foundation的maximumPassCount、maximumResourceCount、maximumResourceAccessCount、maximumResourcePartitionCount、maximumTaskCount、maximumUploadByteCount、maximumCommandByteCount、maximumInFlightExecutionCount、maximumReplanAttemptCount、maximumHistoryVersionCount、maximumAssetDependencyDepth、maximumRetiredByteCount（偏移0..95）；maximumReceiptCount@96、maximumDescriptorCount@104、maximumBarrierCount@112是RenderingRuntimeCreateInfo中的Native额外预算；reserved u64@120=0。所有限制>0且适合目标类型；RuntimeCreate中重复task/resource/in-flight值必须相同，拒绝歧义。Native再与构建/设备硬限制取交集，不接受Java无限预算。enabledCapabilityMask只表示host声称实际启用的features，Native结合函数地址/物理限制验证；未知位拒绝，不从物理支持偷推逻辑设备已启用。

### 5.2 图计划固定记录

| record | 完整字段与偏移 |
| --- | --- |
| `PlannedPass64` | passIdentifier u64@0；stableOrderIndex u32@8；domain u32@12（GRAPHICS1/COMPUTE2/TRANSFER3，按01枚举映射）；flags u32@16（bit0 sideEffect、bit1 retainedOutput，其余0）；firstScope u32@20（引用RENDERING_SCOPES）；firstUse/count u32@24/28；firstPredecessor/count u32@32/36（引用IDENTIFIERS）；firstSynchronization/count u32@40/44；executionOrderIndex u32@48；scopeCount u32@52；reserved@56..63=0。执行拓扑顺序不得被定义顺序替代。 |
| `RenderingScope48` | passIdentifier u64@0；renderingScopeIdentifier u64@8；renderAreaX/Y i32@16/20；renderAreaWidth/Height u32@24/28；firstAttachment/count u32@32/36（PASS_ATTACHMENTS）；flags u32@40=0；reserved u32@44=0。area从01被冻结配置取得，非负origin、正extent且落于附件mip；task RenderingTemplate area必须完全相等，不能用缩小clear区域破坏初始化证明。每scope至少一个附件。 |
| `PassAttachment128` | passIdentifier u64@0；handle32@8；range40@40；attachmentSlot i32@80（color>=0/depth=-1/stencil=-2）；loadPolicy u32@84（LOAD1/CLEAR2/DISCARD3）；storePolicy u32@88（STORE1/DISCARD2）；writeCoverage u32@92（同下文）；clearValues[4] f32@96/100/104/108；renderingScopeIdentifier u64@112；clearStencil u32@120；flags u32@124（bit0 isReadOnly，其余0）。颜色使用四float，depth使用第0值，stencil单独u32无float精度损失；无用clear项0。只读只允许depth/stencil的LOAD+STORE+NO_DEFINED_CONTENT，Native检查对应冻结READ访问、只读layout及Pipeline关闭depth/stencil写。PlannedPass附件切片按已冻结PreparedRenderingScope分组，每组format/sample/mip尺寸兼容，graphics task的renderingScopeIdentifier与RenderingTemplate均须逐项匹配。首版允许同Shadow Pass多个独立image scope，拒绝同Pass scope重叠附件范围。 |
| `PlannedResourceUse128` | passIdentifier u64@0；handle32@8；range40@40；accessMode u32@80；initializationAction u32@84；writeCoverage u32@88；storePolicy u32@92；readUsageMask u64@96；writeUsageMask u64@104；reserved@112..127=0。read/write usage为Graph的集合，不丢最后一个以外的用途。 |
| `Synchronization128` | sourcePassIdentifier u64@0（0外部）；destinationPassIdentifier u64@8（0导出）；handle32@16；range40@48；sourceUsageMask u64@88；destinationUsageMask u64@96；hazardMask u32@104（READ_AFTER_WRITE1/WRITE_AFTER_READ2/WRITE_AFTER_WRITE4/STATE_TRANSITION8/EXTERNAL_ENTRY16/OUTPUT_EXIT32）；reserved@108..127=0。 |
| `GraphOutput96` | handle32@0；range40@32；outputNameBlobRelativeOffset u64@72；outputNameByteCount u32@80；outputKind u32@84（PRESENTATION1/PERSISTENT2/READBACK3/EXTERNAL_EXPORT4）；requiredFinalUsage u32@88；reserved u32@92=0。名称引用DATA_BYTES中合法UTF-8，非空、最多256字节，按完整名称比较，不能hash碰撞冒充输出身份。 |
| `ResourceLifetime64` | handle32@0；firstExecutionOrderIndex i32@32；lastExecutionOrderIndex i32@36；requiredUsageMask u64@40；flags u32@48（bit0 externallyOwned、bit1 exported）；reserved@52..63=0。只允许02规定的纯外部导出使用-1/-1，其他范围0<=first<=last。 |

usageMask采用明确位：SAMPLED1、COLOR_ATTACHMENT2、DEPTH_STENCIL_ATTACHMENT4、STORAGE8、VERTEX16、INDEX32、INDIRECT64、TRANSFER_SOURCE128、TRANSFER_DESTINATION256、UNIFORM512、HOST_WRITE1024、PRESENT2048、DEVICE_ADDRESS4096、HOST_READ8192；映射与04资源枚举、双侧`RenderingProtocol`保持一致，不得直接ordinal。单个usage字段存相应单bit值。initializationAction NONE=1/CLEAR=2/DISCARD=3；writeCoverage FULL_RANGE=1/PRESERVE_UNWRITTEN=2/NO_DEFINED_CONTENT=3；ResourceStorePolicy STORE=1/DISCARD=2，完整保持01/02语义，不能用“FULL_OVERWRITE初始化动作”替代coverage。

这些record不是任意Java `FramePlan`对象的内存dump。Native检验Pass引用、稳定顺序、访问集合、range、用途组合和依赖闭包；baseline不实现同帧memory alias，因此拒绝别名要求，而非忽略生命周期重叠。

### 5.3 资源请求与上传

`ResourceRequest96`：handle32@0；descriptionRevision u64@32；contentVersion u64@40；descriptionKind u32@48；ownership u32@52（TRANSIENT1/ASSET2/PERSISTENT3/BORROWED4）；descriptionIndex u64@56；firstInitialRange/count u32@64/68；firstProducerCompletion/count u32@72/76；externalRegistrationToken u64@80（自有为0）；reserved u64@88=0。

`ImageDescription64`：format u32@0、width@4、height@8、depth@12、mipmapLevelCount@16、layerCount@20、sampleCount@24、dimension@28（ONE_DIMENSIONAL1/TWO_DIMENSIONAL2/THREE_DIMENSIONAL3）；usageMask u64@32；reserved@40..63。不能从height/depth=1推断image维度。格式使用07明确的neutral白名单，不能把VkFormat原数值直接透传。`BufferDescription32`：byteSize u64@0、alignment u64@8、usageMask u64@16、memoryKind u32@24（DEVICE_LOCAL1/UPLOAD2/READBACK3、BORROWED允许NONE0），显式转换04使用的既有neutral枚举，不采用ordinal；reserved u32@28。alignment需二次幂且满足设备要求；image维度/mip/usage需与支持范围匹配。

`ResourceUpload128`：targetHandle32@0、targetRange40@32、kind u32@72（HOST_WRITE1/BUFFER_COPY2/BUFFER_IMAGE_COPY3）、reserved u32@76、blobRelativeOffset u64@80、byteCount u64@88、rowPitchBytes u64@96、imagePitchBytes u64@104、declaredPassIdentifier u64@112、uploadIdentifier u64@120（>0、本执行唯一）。HOST_WRITE也必须与冻结访问/visibility契约对应；BUFFER_COPY的字节视作Native staging源，不传Java地址。图像row/image pitch、压缩格式block尺寸、layer/depth和总字节均检查，不能仅比较width*height。此版不支持的格式返回UNSUPPORTED_CAPABILITY。

初始内容range不等于GPU完成；ProducerCompletion必须属于当前device generation并已真实accepted，或外部registration携带已验证宿主队列入口契约。Native Realize发现未声明copy/clear必须返回需重新准备的UNDECLARED_ACCESS，不悄悄加工作。

### 5.4 材质、绑定与Pipeline描述

`MaterialRequest128`：selectionIdentifier u64@0；parameterHandle32@8；parameterRange40@40；shaderVersion u64@80；interfaceVersion u64@88；firstTexture/count u32@96/100；bindingLayoutIndex u32@104；pipelineIndex u32@108；reserved@112..127。

`MaterialTexture96`：channelIdentifier u64@0；handle32@8；range40@40；samplerIndex u32@80；layoutBindingNumber u32@84；viewKind u32@88；elementIndex u32@92。elementIndex必须小于对应binding的descriptorCount，且同binding/element不可重复。

`Sampler64`：minFilter/magFilter/mipmapMode/addressU/addressV/addressW u32@0/4/8/12/16/20；compareEnabled u32@24；compareOperation u32@28；minimumLevel/maximumLevel/levelBias/maximumAnisotropy f32@32/36/40/44；anisotropyEnabled u32@48；borderColor u32@52；reserved@56..63。float必须finite，受limits约束；filter NEAREST1/LINEAR2，address REPEAT1/MIRRORED_REPEAT2/CLAMP_EDGE3/CLAMP_BORDER4；compare值与既有neutral CompareOperation显式映射；borderColor TRANSPARENT_BLACK1/OPAQUE_BLACK2/OPAQUE_WHITE3。禁用功能仍验证无效值不能藏NaN。

`BindingLayout32`：layoutIdentifier u64@0、interfaceVersion u64@8、firstBinding/count u32@16/20、pushConstantByteCount u32@24、pushConstantStageMask u32@28。`LayoutBinding32`：setNumber u32@0、bindingNumber u32@4、descriptorKind u32@8、descriptorCount u32@12、stageMask u32@16、frequencyDomain u32@20、flags u32@24（optional bit0，其余0）、reserved u32@28。descriptorKind SAMPLER1/COMBINED_IMAGE_SAMPLER2/SAMPLED_IMAGE3/STORAGE_IMAGE4/UNIFORM_BUFFER5/STORAGE_BUFFER6；stageMask VERTEX1/FRAGMENT2/COMPUTE4，baseline不接受ray stages；frequency DEVICE1/FRAME2/PASS3/MATERIAL4/OBJECT5。

`Pipeline160`：pipelineIdentifier u64@0、shaderVersion u64@8、layoutIndex u32@16、kind u32@20（GRAPHICS1/COMPUTE2）、vertexShaderBlobIndex u32@24、fragmentShaderBlobIndex u32@28、computeShaderBlobIndex u32@32、topology u32@36、cullMode u32@40、frontFace u32@44、depthTest u32@48、depthWrite u32@52、depthCompare u32@56、sampleCount u32@60、colorAttachmentCount u32@64、depthFormat u32@68、stencilFormat u32@72、dynamicStateMask u32@76（VIEWPORT1/SCISSOR2）、colorFormats[8] u32@80..111、blendMode[8] u32@112..143、vertexInterface u32@144（VERTEX_PULLING1）、reserved@148..159。未使用shader index为UINT32_MAX；entry point基线固定`main`。color count<=8，unused数组元素0。blend DISABLED0/STRAIGHT_ALPHA1/PREMULTIPLIED_ALPHA2/ADDITIVE3为完整受控预设；非预设状态拒绝，后续minor扩展新描述不能挤reserved。topology/cull/frontface/compare与现有neutral catalog显式转换。vertex pulling采用现有地址命令，普通vertex/index输入作为后续命令增量，不在首版谎称已支持。

`ShaderBlob32`：blobRelativeOffset u64@0、byteCount u64@8、contentVersion u64@16、stage u32@24、reserved u32@28；字节4对齐、SPIR-V头与长度校验，shader内容与反射layout一致；传输层不在Worker内运行shader编译。Pipeline创建发生Realize/prewarm，Worker只取Ready lease；fallback必须是冻结计划内兼容描述。

这组首版描述是07完整对象的可实现子集：07对象若含首版无法编码的状态，writer必须明确拒绝，不能丢字段后创建“近似”Pipeline。扩展采用新minor section/schema并同步双侧capability协商。

## 6. enqueue数据、实际使用与新命令覆盖

`RenderTask96`：taskIdentifier/passIdentifier/submissionBatchIdentifier/executionOrderKey/renderingScopeIdentifier u64@0/8/16/24/32；commandStreamIndex u32@40；taskKind u32@44；firstUse/count u32@48/52；firstRecordingDependency/count u32@56/60（IDENTIFIERS）；flags u32@64=0；firstUpload/count u32@68/72（IDENTIFIERS）；reserved@76..95。kind映射08：GRAPHICS1/COMPUTE2/COPY3/RAY_TRACING4/UPLOAD5。同ticket内ID唯一，DAG和scope检查见08。UPLOAD必须scope0、commandStreamIndex=UINT32_MAX、uploadCount>0，其他kind必须uploadCount=0且stream index有效；Native按当前table UploadPlan解析私有staging与目标，不接收伪造staging逻辑handle，不在Realize偷偷submit。

`SubmissionBatch64`：batchIdentifier/passIdentifier u64@0/8；stableOrderIndex u32@16；firstTask/count u32@20/24；firstPredecessor/count u32@28/32；firstUse/count u32@36/40；flags u32@44=0；reserved@48..63。firstTask引用IDENTIFIERS中的task IDs，use引用USE_INDICES。

`ExecutionDependency24`：predecessorTicketToken u64@0、predecessorBatchIdentifier u64@8、dependentBatchIdentifier u64@16。前置ticket必须已经注册；Native取得强引用并检查早于当前execution，不接受未来裸序列。

`CommandStream16`：commandBlobRelativeOffset u64@0、byteCount u64@8，切出COMMAND_BYTES里的完整stream。`ResourceSlot96`：handle32@0、range40@32、viewFormat u32@72、viewKind u32@76、tableEntryIdentifier u64@80、reserved u64@88。viewKind显式BUFFER1/IMAGE_ONE_DIMENSIONAL2/IMAGE_TWO_DIMENSIONAL3/IMAGE_THREE_DIMENSIONAL4/IMAGE_TWO_DIMENSIONAL_ARRAY5/CUBE6/CUBE_ARRAY7，MaterialTexture同一映射；不支持的维度/view兼容组合拒绝，不按大小猜测。slot引用本次FrameResourceTable内的稳定对象，不从全局latest取。`BindingSlot16`与`PipelineSlot16`均为selectionIdentifier u64@0、planIdentifier u64@8，必须属于该frame table；没有裸VkDescriptorSet或VkPipeline。

TABLE_MODULE_BYTES允许使用既有BECM作为barrier/rendering-template的自包含纯数据容器；必须重新执行容器、相关table schema及全部跨表索引验证。动态资源绑定由ResourceSlot完成，不能调用旧`createFromTable`再分配一套重复资源。source/destination barrier必须与本次FramePlan推导匹配，不能让任意stream建立未声明访问。

### 6.1 BECS增量候选：版本0.2，不改变0.1

保留0.1 parser/recorder和golden测试。新runtime接受0.1已支持子集和新的0.2；旧加载器遇到0.2应明确版本不支持。0.2仍用原stream/command header和对齐规则，增加以下完成材质/深度路径必需的定义：

| opcode | payload，偏移相对command起点 | 实现要求 |
| --- | --- | --- |
| `BindResourceBindings = 0x0009`（候选新值） | bindingSlot u32@8、bindPoint u32@12（graphics1/compute2）、firstSet u32@16、dynamicOffsetCount u32@20、offsets u32[]@24；总byteSize=align8(24+4N) | 从frame BindingPlan解析BindingView；校验layout、stage、动态offset数与范围；调用07 BindingContext，不上传像素。 |
| 既有分配值`PushConstants = 0x0005`首次实现 | pushOffset u32@8、stageMask u32@12、byteCount u32@16、reserved u32@20=0、数据@24；size=align8(24+byteCount) | offset/size四字节对齐，必须落在已绑定pipeline layout的范围；复制的数据已在Native副本。 |
| 既有`ClearDepthStencilImage = 0x0044`首次实现 | imageSlot u32@8、layout u32@12、depth f32@16、stencil u32@20、aspectMask u32@24、baseMip/mipmapLevelCount/baseLayer/layerCount u32@28/32/36/40、reserved u32@44=0；size48 | 只允许合法depth/stencil格式和用途，range已声明，depth finite且[0,1]；同步按FramePlan。 |

Render graph shadow也可以用RenderingTemplate的depth clear/load操作，无需额外clear task。以上opcode不是本轮批准改变已发布wire的声明；落实现前将候选扩展纳入CommandStreamFormat/ProposedExtensions并保留旧版本回归。未实现indexed draw、RayTracing、opaque extension不得仅跳过opcode。普通mesh首版采用已支持vertex pulling；完整vertex/index方式在场景阶段按明确增量实施。

## 7. 响应、receipt分页与错误

ResponseHeader96：magic `BERO` u32@0；major/minor@4/6；headerByteSize u32@8=96；operationStatus u32@12；totalByteSize u64@16；requestSequence u64@24；runtimeToken u64@32；subjectToken u64@40；RenderingErrorCode u32@48（成功0）；nativeResult i32@52；errorByteOffset u64@56（无UINT64_MAX）；directoryOffset u64@64=96；sectionCount u32@72；executionState u32@76（非执行0）；lastReceiptSequence u64@80；flags u64@88（bit0有未提交工作，bit1有GPU待完成工作，bit2本次presentation frame owner已消费，bit3由Native接管终端frame恢复，其余0）。

operationStatus：SUCCESS0、INVALID_ARGUMENT1、UNSUPPORTED_VERSION2、STALE_HANDLE3、BUDGET_EXCEEDED4、OPERATION_FAILED5、BUFFER_TOO_SMALL6、NOT_READY7、DEVICE_LOST8、INTERNAL_FAILURE9。Foundation error另表达语义原因；既有Version1数值不混用。

| 响应record | 完整布局 |
| --- | --- |
| `ResolvedResource112` | handle32@0；range40@32；backingIdentifier u64@72；backingGeneration u64@80；capabilityMask u64@88；tableEntryIdentifier u64@96；reserved u64@104。无Vk句柄。 |
| `ResolvedMaterial48` | selectionIdentifier u64@0；bindingPlanIdentifier u64@8；pipelineIdentifier u64@16；parameterResourceEntryIdentifier u64@24；interfaceVersion u64@32；materialBindingIndex u32@40；reserved u32@44=0。index按07本帧稳定分配，必须小于本帧material/descriptor表容量；严禁截断long selectionIdentifier。详细纹理解析通过对应ResourceSlot和资源view，不能动态换代。 |
| `ExecutionProgress64` | state/recordedTaskCount/terminalTaskCount/totalTaskCount u32@0/4/8/12；firstAvailableReceiptSequence u64@16；lastAvailableReceiptSequence u64@24；returnedReceiptCount u32@32；requiredResponseByteCount u32@36；flags u64@40；reserved@48..63。 |
| `SubmissionReceipt96` | receiptSequence u64@0；batchIdentifier u64@8；completionToken24@16；executionIdentity32@40；firstUse/count u32@72/76；reserved@80..95。 |
| `SubmittedResourceUse96` | handle32@0；range40@32；accessMode u32@72；reserved u32@76；backingIdentifier u64@80；backingGeneration u64@88。 |
| `FailureContext64` | errorCode u32@0；phase u32@4；passIdentifier u64@8；commandIndex u64@16（无UINT64_MAX）；nativeResult i32@24；reserved u32@28；resourceHandle32@32（无全零）。operationName/detail位于DETAIL_TEXT，UTF-8且长度有界。 |
| `DeviceCapabilities128` | deviceGeneration u64@0；graphicsQueueIdentifier u32@8；maximumImageDimension u32@12；graphicsQueueOperationBits u64@16（GRAPHICS1/COMPUTE2/TRANSFER4）；maximumColorAttachmentCount u32@24；reserved u32@28；maximumStorageBufferRange u64@32；uniformBufferOffsetAlignment u64@40；storageBufferOffsetAlignment u64@48；enabledFeatureMask u64@56（DYNAMIC_RENDERING1/SYNCHRONIZATION_TWO2/BUFFER_DEVICE_ADDRESS4/DESCRIPTOR_INDEXING8/TIMELINE_SEMAPHORE16/RAY_TRACING32）；firstFormat/count u32@64/68；reserved@72..127=0。 |
| `FormatCapabilities32` | formatCode u32@0；supportedSampleCountBits u32@4（sample1/2/4/8对应bit1/2/4/8）；supportedUsageBits u64@8；isFilterable u32@16；isComparisonSampled u32@20；reserved u64@24=0。boolean只能0/1，format唯一。 |

`pollExecution(ticket, afterReceiptSequence)`无副作用提交；返回cursor之后的全部receipt，若输出段不足，返回BUFFER_TOO_SMALL与requiredResponseByteCount，不推进任何消费cursor、不释放receipt。Java可以受预算地扩容并重试。执行接受时已按最大batch数预留Native receipt容量，因此无无限日志增长。Java对象保存最后reconciled receiptSequence并幂等处理；不能以“上次调用成功”代替业务登记已完成。

FailureContext.phase显式VALIDATION1/REALIZATION2/RECORDING3/SUBMISSION4/PRESENTATION5/RETIREMENT6/HOST_READ7/SHUTDOWN8；unknown拒绝。DETAIL_TEXT编码为合法UTF-8的`operationName + 换行 + detail`，仅第一个换行为分界；operationName非空、无换行且最多128字节，整个section最多4096字节。NativeResult/commandIndex等额外诊断由response reader放入有界detail，不能丢失执行/资源结构化身份。无错误时不要求FailureContext/Text section。

输入输出指针均只在调用期借用。任何失败先清空可写响应头并填明确status；输出容量不足96则只能返回函数status，绝不越界写头。接口函数返回u32 operationStatus，响应头若存在必须一致。C++异常在边界contained为INTERNAL_FAILURE，不能跨FFM展开。

## 8. 候选导出与Java公开方法

以下所有导出返回`uint32_t`且`noexcept`。参数名严格相同，指针仅input/output字节，不传Java对象：

```cpp
barriEwwCreateRenderingRuntimeVersion1(
    const void* requestBytes, uint64_t requestByteCount,
    void* responseBytes, uint64_t responseCapacity);
barriEwwRealizeRenderingFrameVersion1(
    uint64_t runtimeToken, const void* requestBytes, uint64_t requestByteCount,
    void* responseBytes, uint64_t responseCapacity);
barriEwwEnqueueRenderingFrameVersion1(
    uint64_t runtimeToken, const void* requestBytes, uint64_t requestByteCount,
    void* responseBytes, uint64_t responseCapacity);
barriEwwPollRenderingExecutionVersion1(
    uint64_t runtimeToken, uint64_t ticketToken, uint64_t afterReceiptSequence,
    void* responseBytes, uint64_t responseCapacity);
barriEwwSubmitReadyRenderingExecutionVersion1(
    uint64_t runtimeToken, uint64_t ticketToken, uint64_t presentationFrameToken,
    void* responseBytes, uint64_t responseCapacity);
barriEwwCancelRenderingExecutionVersion1(
    uint64_t runtimeToken, uint64_t ticketToken,
    void* responseBytes, uint64_t responseCapacity);
barriEwwReleaseRenderingExecutionVersion1(
    uint64_t runtimeToken, uint64_t ticketToken,
    void* responseBytes, uint64_t responseCapacity);
barriEwwReleaseRenderingFrameResourcesVersion1(
    uint64_t runtimeToken, uint64_t frameTableToken,
    void* responseBytes, uint64_t responseCapacity);
barriEwwRegisterRenderingExternalResourceVersion1(
    uint64_t runtimeToken, const void* requestBytes, uint64_t requestByteCount,
    void* responseBytes, uint64_t responseCapacity);
barriEwwDetachRenderingExternalResourceVersion1(
    uint64_t runtimeToken, uint64_t registrationToken, uint64_t timeoutNanoseconds,
    void* responseBytes, uint64_t responseCapacity);
barriEwwConfigureRenderingPresentationVersion1(
    uint64_t runtimeToken, const void* requestBytes, uint64_t requestByteCount,
    void* responseBytes, uint64_t responseCapacity);
barriEwwAcquireRenderingPresentationFrameVersion1(
    uint64_t runtimeToken, const void* requestBytes, uint64_t requestByteCount,
    void* responseBytes, uint64_t responseCapacity);
barriEwwCompleteRenderingPresentationFallbackVersion1(
    uint64_t runtimeToken, uint64_t presentationFrameToken,
    void* responseBytes, uint64_t responseCapacity);
barriEwwDrainRenderingRuntimeVersion1(
    uint64_t runtimeToken, uint64_t timeoutNanoseconds,
    void* responseBytes, uint64_t responseCapacity);
barriEwwDestroyRenderingRuntimeVersion1(
    uint64_t runtimeToken, void* responseBytes, uint64_t responseCapacity);
barriEwwReleaseLogicalRenderingResourcesVersion1(
    uint64_t runtimeToken, const void* requestBytes, uint64_t requestByteCount,
    void* responseBytes, uint64_t responseCapacity);
barriEwwReleaseRenderingResourceVersionsVersion1(
    uint64_t runtimeToken, const void* requestBytes, uint64_t requestByteCount,
    void* responseBytes, uint64_t responseCapacity);
barriEwwReadCompletedRenderingOutputVersion1(
    uint64_t runtimeToken, uint64_t ticketToken,
    const void* requestBytes, uint64_t requestByteCount,
    void* responseBytes, uint64_t responseCapacity);
```

header operationCodes依上表次序1..18，16为RELEASE_LOGICAL_RESOURCES，17为RELEASE_RESOURCE_VERSIONS，18为READ_COMPLETED_OUTPUT；没有request bytes的函数由参数决定op，response仍填写相应op诊断。所有read/write参数包含在边界注释的ThreadSafety/MemoryOwnership首行规则中。submit/acquire/configure/present/drain/destroy要求创建线程；poll/cancel/readback也通过同一Java wrapper线程发出，Native异步state由内部锁保护。没有任何调用可以让同一宿主队列在未知host线程并发提交。

### 8.1 `NativeRenderingRuntime.java`字段与方法

字段：`Arena m_library_arena`、每个导出一个`MethodHandle m_<operation>_handle`（例如`m_submit_ready_execution_handle`）、`long m_runtime_token`、`long m_device_generation`、`Thread m_owner_thread`、`MemorySegment m_response_segment`、`long m_response_capacity`、`long m_next_request_sequence=1`、`boolean m_is_draining=false`、`boolean m_is_closed=false`、`RenderingLimits m_limits`、`DeviceCapabilities m_device_capabilities`。响应arena独立字段`Arena m_response_arena`，扩容只在前次同步调用已结束时替换；library arena不跟随响应扩容关闭。

receipt运输缓存字段为`Map<Long,List<SubmissionReceipt>> m_receipt_cache`、`Map<Long,Long> m_wire_receipt_cursors`，key受控ticket token；每个ticket不超过已接受batch/receipt预算，releaseExecution成功后删除Java缓存。Core自己的业务reconcile cursor不存这里。create首个响应预留16384字节，首版neutral格式表上限256项（尚未发布的候选协议固定上限）；Native若需要更多在创建并发布runtime之前拒绝，不能先创建成功再用BUFFER_TOO_SMALL诱导重复create。

方法：

- `static NativeRenderingRuntime create(Path nativeLibraryPath, RenderingRuntimeCreateInfo createInfo, RenderingLimits limits)`：检查绝对路径/owner/limits→开library Arena→一次解析全部需要symbol→编码create→调用→验证response→构造wrapper。失败关闭Java临时Arena；若Native已返回有效runtime token但Java对象构造失败，执行明确destroy/drain rollback，不泄漏token。
- `DeviceCapabilities getDeviceCapabilities()`：返回create响应108/109构造的不可变快照，包含实际已启用能力；wrapper关闭后不允许用于新执行，device generation切换必须重新获取。
- `FrameResourceView realizeFrame(FramePlan framePlan, ResourceRequestBatch resourceRequests)`：同execution校验、writer编码、同步Native realize，解析完整table token与entries；返回07的受控view，拒绝半表。任何输出不足时Native不能重复创建一张新表：采用先足量上限response或在响应中稳定返回已创建subjectToken并让后续查询取结果；本版采用预计算最大响应容量后一次调用，超预算在创建前拒绝。
- `NativeExecutionTicket enqueueFrame(FrameResourceView resourceView, RenderTaskBatch taskBatch)`：验证owner/identity；复制、校验、取得native frame lease、注册ticket、排CPU工作；返回ticket只表示接受，不表示submit。最小响应固定可预留，不能在成功enqueue后因small buffer重复enqueue。
- `ExecutionProgress pollExecution(NativeExecutionTicket executionTicket)`：传该ticket本地已取得cursor或内部全receipt缓存；查询，不调用submit。低层重试不吞receipt。推荐wrapper保存按ticket的已解码receipt缓存，Core coordinator保存已reconciled cursor；两者不能混淆。
- `ExecutionProgress submitReadyExecution(NativeExecutionTicket executionTicket, PresentationFrameToken presentationFrameToken)`：传null为0；执行08唯一提交门，NOT_READY不消费presentation token，任何accepted事实通过receipt返回并可重新poll；即使Java响应解码失败，重新poll不得再次submit同一batch。已进入执行的录制/提交/设备错误返回带failure的ExecutionProgress，包括之前已accepted的receipts；只对尚无执行副作用的参数/协议/owner前置错误抛NativeRenderingException。wrapper不能看见非零operationStatus就先抛异常而丢弃完整执行进度。
- `void cancelExecution(NativeExecutionTicket executionTicket)`：请求取消；不等待GPU，不立即关闭frame table。
- `void releaseExecution(NativeExecutionTicket executionTicket)`与`void releaseFrameResources(long frameTableIdentifier)`：只释放外部owner，内部引用继续保活；token再次使用返回stale。
- `void releaseLogicalResources(List<ResourceHandle> resourceHandles)`：同步编码section62，Native先验证整个数组属于当前registry/runtime且代际精确、无重复，再原子撤销这些ASSET/PERSISTENT逻辑保留。不是销毁命令：旧frame/cache/descriptor/GPU租约继续生效，完成后才能退休；不得把旧handle释放误施加到新generation。空列表为无副作用成功。首版资产不自主驱逐，逻辑owner显式释放前保留已上传表示。
- `void releaseResourceVersions(List<ResourceVersionReference> resourceVersions)`：04定义精确逻辑版本，section63每项ResourceVersion48为handle32@0、descriptionRevision u64@32、contentVersion u64@40，两revision>0，不是backing generation。先验证整批再撤销对应版本retention；Core只在旧AssetSnapshot与依赖pin归零后调用。合法但从未realize/已释放的版本也幂等成功，最多写非失败诊断，不为释放创建物理记录、不让Core永久重试；wrong runtime、格式或非法generation仍拒绝。不能按当前latest释放，旧frame/cache/GPU lease仍保留真正使用的表示。避免每次hot reload旧版永久滞留到整个资产卸载。
- `byte[] readCompletedOutput(NativeExecutionTicket executionTicket,String outputName,long byteOffset,int byteCount)`：只读该ticket已声明GraphOutputKind.READBACK、finalUsage=HOST_READ、ownership=TRANSIENT且memoryKind=READBACK的buffer，byteOffset相对输出声明范围而非allocation起点，byteCount>0且预算内。该输出在ticket/frame-table owner持有期间固定内容版本，后帧不得复用/覆写相同backing范围；只等旧producer而忽略新writer不能保证读的是该帧。精确producer必须已accepted并真实完成；未完成返回传输NOT_READY及Foundation.NOT_READY(18)，wrapper抛可区分的NativeRenderingException，不能返回空bytes伪装成功。device-lost/未成功producer明确失败。持frame table/backing租约到同步复制结束，Native对noncoherent范围按atom size检查并invalidate，再复制到响应DATA_BYTES；Java再复制为自有byte[]。绝不返回mapped pointer或临时MemorySegment。重复读取无提交副作用，ticket已release则stale。持久readback未来需另加显式内容/CPU读预留，首版不放开。
- `long registerExternalResource(ExternalResourceRegistration registration)` / `boolean detachExternalResource(long registrationIdentifier, long timeoutNanoseconds)`：registration权威见07，wire见9节；detach成功后host才可销毁借用对象。
- `void configurePresentation(PresentationConfiguration configuration)`、`PresentationFrameToken acquirePresentationFrame(int framebufferWidth, int framebufferHeight)`、`PresentationOutcome completePresentationFallback(PresentationFrameToken presentationFrameToken)`：10详细定义，不能把frame token作为GPU token。
- `boolean drain(long timeoutNanoseconds)`：stop accepting→cancel未提交→join/pump CPU→等待已接受GPU；超时false保留runtime与library Arena，不能closed。device-lost专用清理完成后也可返回true，语义为可安全销毁runtime；执行仍保持DEVICE_LOST且不能发布COMPLETED，详情见10第7节。
- `void close()`：owner线程；先drain预算，完成后destroy消费token并关闭Arena；NOT_READY或不确定失效时抛`NativeRenderingException`且保留可诊断owner，不重复旧V1那种无条件消费。设备丢失走10显式隔离关停协议，不能假成功。

`RenderingRuntimeCreateInfo.java`保存5.1所有bootstrap与容量参数，私有final字段`m_instance_handle/...`和同名完整getter，另有`long m_maximum_receipt_count/m_maximum_descriptor_count/m_maximum_barrier_count`用于RuntimeLimits额外容量；构造拒绝nulldevice、非法family/zero generation，borrowed owner在runtime关闭前不得销毁对象。`NativeRenderingException`继承00的RenderingOperationException并用其failure字段/`getFailure()`，不重复持有同义字段；它表示Native边界owner/协议/生命周期错误，执行中的失败仍以ExecutionProgress交付。

### 8.2 编码器、解码器和Native runtime

`RenderingRequestWriter`字段：borrowed`MemorySegment m_target`、`long m_write_offset`、预分配section元数据、`boolean m_is_finished`；`computeRequiredBytes(...)`checked arithmetic、`writeHeader(...)`、每record具名`write...(...)`、`finish()`校验并返回只读slice。constructor接受目标容量，不自行静默增长。其方法均在owner线程，不保留资源对象到同步调用之后。

`RenderingResponseReader`无长期字段；`readFrameResourceView/ readExecutionProgress/readPresentationOutcome(MemorySegment response, NativeRenderingRuntime owner)`先验证头/目录/总长/operation/status，再逐record解码；拒绝未知码、未知token、计数关系错误与receipt非单调；不将错误响应解成SUCCESS默认值。

`RenderingRequestDecoder`无共享mutable状态；`copyAndValidate(span<const byte> requestBytes, const RuntimeValidationContext& validationContext)`返回`expected<unique_ptr<const OwnedExecutionInput>,RenderingFailure>`。`RuntimeValidationContext`在同名独立hpp定义：runtimeToken、deviceGeneration、limits、FrameResourceTable强引用、token registry只读解析能力；调用期借用，复制产物不保存其裸指针。

`OwnedExecutionInput`字段：`ExecutionIdentity m_execution_identity`、自有`vector<byte> m_payload_bytes`、规范化`vector<RenderTaskDescription> m_tasks`、`vector<SubmissionBatchDescription> m_submission_batches`、`vector<ExecutionDependency> m_dependencies`、`vector<PlannedResourceUse> m_resource_uses`、验证后的commands/table索引；getter返回const span。依赖资源与前置execution通过08强租约保活。decode失败由unique_ptr自动回滚内存，无GPU submission。

`OwnedFrameRealizationInput.hpp`负责另一种操作输入，不能把无task的realize误装为execution。字段：`ExecutionIdentity m_execution_identity`、`vector<byte> m_payload_bytes`、`vector<PlannedPassDescription> m_passes`、`vector<PlannedResourceUse> m_resource_uses`、`vector<SynchronizationRequirement> m_synchronization_requirements`、`vector<GraphOutputDeclaration> m_output_declarations`、`vector<ResourceLifetime> m_resource_lifetimes`、`Resources::ResourceRequestBatch m_resource_requests`；这些Native镜像逐字段遵守02/04及本章wire表，属于本类型的规范化plan记录，不含Java引用。每个镜像顶层类型在Native `Rendering/Interoperability/`同名头文件定义，枚举与Foundation/Resources复用，不再建立独立图编译器。方法`getExecutionIdentity/getPasses/getResourceUses/getSynchronizationRequirements/getOutputDeclarations/getResourceLifetimes/getResourceRequests`返回const引用/span；`RenderingRequestDecoder::decodeRealization(...)`返回`expected<unique_ptr<const OwnedFrameRealizationInput>,RenderingFailure>`。资源manager唯一入口固定`realizeFrame(const Interoperability::OwnedFrameRealizationInput& realizationInput)`，表发布前复制/保留后续需要的稳定记录。临时input销毁不使frame table悬空。

`RenderingResponseEncoder`无跨调用状态，`requiredResponseBytes(...)`先计算，`writeResponse(..., span<byte> target)`容量足够才写完整payload；header可写时错误按固定头返回，不输出半receipt。

`RenderingRuntime`字段：device bootstrap/owner thread、Resources::GraphicsResourceManager、Bindings对象（07）、Execution::TaskScheduler/SubmissionCoordinator/CompletionTracker、10 PresentationSession、frame/ticket/external registries、limits、state mutex、`RuntimeState m_state=OPEN`。`RuntimeState`独立hpp枚举OPEN/DRAINING/DEVICE_LOST/CLOSED；每个方法对应上面导出，边界只解析token/参数并转发，不复制业务逻辑。所有new对象和依赖先创建成功再向进程registry发布runtime token。

## 9. 外部资源与Presentation wire

`ExternalResource192`：handle32@0；nativeHandle u64@32；ownerIdentifier u64@40；ownerGeneration u64@48；resourceKind u32@56；backendKind u32@60（VULKAN1）；initialLayout u32@64；initialQueueFamily u32@68；sourceStageMask u64@72；sourceAccessMask u64@80；finalLayout u32@88；finalQueueFamily u32@92；range40@96；firstProducer/count u32@136/140；readinessKind u32@144（COMPLETION_TOKENS1/HOST_QUEUE_ORDERED2/ALREADY_COMPLETE3）；descriptionIndex u32@148；flags u64@152（borrowed=1）；reserved@160..191。这里只能借用、不能转移host image allocation所有权。HOST_QUEUE_ORDERED仅在同graphics queue的受控host提交窗口成立，且仍需内存barrier；其他队列外部生产在首版没有明确同步能力时拒绝，不伪造engine token。

`PresentationConfiguration128`：surfaceHandle u64@0；hostImageRegistrationToken u64@8；hostGeneration u64@16；framebufferWidth/Height u32@24/28；hostFormat u32@32；requestedSurfaceFormat u32@36；framesInFlight u32@40；mode u32@44（CLEAR1/HOST_COPY2/WORLD_WITH_HOST_OVERLAY3）；graphOutputNameBlobRelativeOffset u64@48；clearRed/Green/Blue/Alpha f32@56/60/64/68；flags u64@72=0；worldColorEncoding u32@80、hostColorEncoding u32@84、outputColorEncoding u32@88（UNKNOWN0/LINEAR1/SRGB_ENCODED2）；hostAlphaMode u32@92（UNKNOWN0/OPAQUE1/STRAIGHT2/PREMULTIPLIED3）；compositionPolicy u32@96（EXACT_COPY1/SAME_ENCODING_BLEND2）；hostContentKind u32@100（FULL_FRAME1/GUI_ONLY2）；fallbackMode u32@104（CLEAR1/HOST_COPY2）；graphOutputNameByteCount u32@108；reserved@112..127。outputName引用DATA_BYTES，WORLD模式非空、最多256 UTF-8字节并与GraphOutputDeclaration完整相等；其他模式可空。WORLD_WITH_HOST_OVERLAY只有10定义的颜色/alpha证明已满足且能力开启时可用；D9.1模式不读hostimage，D9.2 exact extent不得省略。这些是全新候选record的显式字段，绝不复用既有Version1 reserved字节。

`PresentationFrameRequest32`：framebufferWidth/Height u32@0/4；expectedHostGeneration u64@8；reserved@16..31。acquire没有可用surface时返回NOT_READY且subjectToken=0，不创建半frame token。`PresentationOutcome32`：state u32@0（NONE0/ACQUIRED1/PRESENTED2/SUBOPTIMAL3/RECREATE_REQUIRED4/SURFACE_UNAVAILABLE5/FAILED6/DEVICE_LOST7）；wasSubmissionAccepted u32@4；presentResult i32@8；submitResult i32@12；hostGeneration u64@16；frameSequence u64@24。实际GPU token仍在receipt，不能把此bool当可等待凭据。

`ReadbackRequest48`：outputNameBlobRelativeOffset u64@0、outputNameByteCount u32@8、reserved u32@12=0、byteOffset u64@16、byteCount u32@24、reserved@28..47=0。名称引用输入DATA_BYTES合法UTF-8，规则同GraphOutput。响应DATA_BYTES必须恰好byteCount；容量不足返回BUFFER_TOO_SMALL不改变状态。直接image readback不支持：11 Readback Pass先声明image TRANSFER_SOURCE→READBACK buffer TRANSFER_DESTINATION→最终HOST_READ。既有`CopyImageToBuffer` opcode0x0047/byteSize64已在CommandStreamWriter与Native Recorder实现，按现有CommandStreamFormat字段复用并加frame resolver访问校验，不能重分配opcode。首版仍遵守其tightly-packed、mip/layer/格式覆盖能力限制，超出时明确扩展任务或拒绝。

## 10. 双侧校验顺序与协议演化

先检查调用线程和token registry→固定头/版本/总长→目录及算术→预算→copy→稳定副本完整校验→typed descriptions与能力→logical generation及frame membership→资源范围/访问子集→task/batch/CPU/外部依赖DAG→输出完整性→保留对象及预留全部结果容量→发布对象。Native不把Java校验作为信任边界，Java提前检查为了诊断与避免浪费。

协议major不兼容则拒绝；minor只在显式实现的schema/capability集合内接受，不对任意更高minor宽容。新record字段/section用新minor及真实header长度，reserved仍零；不能用“保留字段以后再解释”让旧实现误接受。新增方法可以同family版本追加独立symbol，旧factory按能力解析必要集合；当前候选首版factory要求本章完整最小symbol集。

测试必须逐record验证sizeof/offset的生成常量与golden bytes；对所有count/offset/stride做截断、溢出、重叠、未知值、错误UTF-8、重复token释放、generation陈旧、Wrong-kind range、response不足扰动。执行测试在enqueue返回后立刻关闭Java输入Arena，再等Native Worker完成，证明无悬空Java地址。取消/部分提交/重复poll/Java解码异常后重poll均不得丢receipt。旧Version1、BECS 0.1黄金与静态module路径全部保留回归。

### 10.1 精确测试与golden文件清单

- `Core/src/test/java/BarriEww/Core/Interoperability/RenderingRequestWriterTests.java`、`RenderingResponseReaderTests.java`、`RenderingProtocolGoldenTests.java`、`NativeRenderingRuntimeTests.java`、`NativeRenderingReadbackTests.java`：分别验证布局算术、错误/receipt解码、跨语言固定字节、owner/复制/取消/关停、完成/范围/内容版本读回。
- `Native/tests/Rendering/Interoperability/RenderingRequestDecoderTests.cpp`、`RenderingResponseEncoderTests.cpp`、`RenderingRuntimeBoundaryTests.cpp`、`RenderingRuntimeTests.cpp`、`NativeObjectRegistryTests.cpp`、`RenderingReadbackTests.cpp`：fake driver可控错误和真正复制后异步消费，所有异常contained，wrong-generation与双release拒绝，未完成readback返回NOT_READY。
- `TestData/RenderingProtocol/RuntimeCreateRequestVersionOne.bin`、`FrameRealizationRequestVersionOne.bin`、`FrameEnqueueRequestVersionOne.bin`、`PartialSubmissionResponseVersionOne.bin`、`ReadbackResponseVersionOne.bin`：沿用仓库共享TestData根，Java写入与Native读写必须引用同一份提交的fixture，不复制两套。fixture内固定identity/token由假registry harness精确建立，不解释为真实设备句柄。
- `Core/src/test/java/BarriEww/Core/Interoperability/RenderingProtocolGoldenGenerator.java`：无实例字段，`main(String[] arguments)`只按显式目标目录生成上述新fixture；生成不自动覆盖旧BECS/Version1文件。测试额外按独立字节偏移断言关键字段，不能仅让同一个writer写出后又用自己的reader读回。

Native本章除第2节四个.cpp外，其余template、enum及纯owned描述为header-only，便于FileIndex无歧义列出真实实施文件；有行为的runtime/decoder/encoder/boundary不在header制造重复符号。
