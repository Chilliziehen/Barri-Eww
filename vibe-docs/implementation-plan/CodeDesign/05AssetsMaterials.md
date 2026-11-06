# 05 资产加载、材质选择和复合表示

> 待实施；Java 25，全部新包/类名完整 PascalCase，字段统一 `m_small_snake`。依赖 [04](04LogicalResources.md)、[07](07PhysicalResourcesBindings.md) 和 [共享契约](../SharedContracts.md)；设计理由见 [02ResourcesAssetsHistory](../DesignRationale/02ResourcesAssetsHistory.md)。本章覆盖从文件/包/内存源到不可变 CPU 版本，再到每 Pass 的材质选择；不自行创建或销毁设备对象。

## 1. 文件和基础值语义

资产文件完整根为 `Core/src/main/java/BarriEww/Core/Rendering/Assets/`，材质根为 `Core/src/main/java/BarriEww/Core/Rendering/Materials/`。下文每个类型分别新建同名 `.java`，包括接口与枚举。没有现有资产实现可直接改名复用；旧 ShaderModule writer 仅复用最终字节编码。

本章不可变值对象采用04规定的构造校验、防御复制、语义 equality、getter 与不可变发布规则。参数若为byte数组，构造及公开getter均clone；内部批量编码允许包内只读受控访问，不能把内部可写数组交给用户。值对象没有GPU所有权；只有`AssetLease`、`AssetSnapshot`显式close，MaterialSnapshot借用所属帧AssetSnapshot，不独立close。Getter采用get+表中语义字段名，每一个列在表中；枚举没有实例字段。

| Assets 文件 | 类型、字段或枚举值；完整构造/方法 |
| --- | --- |
| AssetIdentifier.java | final；`String m_namespace`,`String m_value`，`AssetIdentifier(String namespace,String value)`；非空、非空白、原样稳定值；getNamespace/getValue；不能用路径/hash代替身份 |
| AssetType.java | TEXTURE、SHADER、MATERIAL、MESH |
| AssetLoadState.java | UNREQUESTED、QUEUED、LOADING、WAITING_DEPENDENCIES、PUBLISHED、RELOADING、FAILED、RELEASE_REQUESTED |
| AssetSource.java | interface，无字段；`byte[] read(AssetIdentifier assetIdentifier, CancellationToken cancellationToken) throws IOException`；加载线程同步读取，返回自有bytes，不能返回共享可变缓存；取消必须在分块读取边界检查 |
| AssetDecoder.java | interface，无字段；`DecodedAssetCandidate decode(AssetIdentifier assetIdentifier, byte[] sourceBytes, CancellationToken cancellationToken)`；加载线程，不访问图/Native/游戏对象 |
| AssetContent.java | interface；`AssetType getAssetType()`、`List<AssetIdentifier> getDependencies()`；permit TextureAssetContent、ShaderAssetContent、MeshAssetContent及Materials.RenderMaterial |
| DecodedAssetCandidate.java | final；`AssetIdentifier m_asset_identifier`,`AssetContent m_content`,`long m_request_generation`；构造同字段参数，generation>0；getAssetIdentifier/getContent/getRequestGeneration |
| AssetVersionReference.java | final；`AssetIdentifier m_asset_identifier`,`long m_content_version`，version>0；构造及getAssetIdentifier/getContentVersion |
| AssetVersion.java | final；`AssetVersionReference m_reference`,`AssetContent m_content`,`List<AssetVersionReference> m_dependencies`；getReference/getContent/getDependencies；依赖必须是完整选定版本，不能运行中追latest |
| AssetLoadCompletion.java | final；`AssetIdentifier m_asset_identifier`,`long m_request_generation`,`DecodedAssetCandidate m_candidate`可空、`RenderingFailure m_failure`可空；candidate/failure恰一非空；getAssetIdentifier/getRequestGeneration/getCandidate/getFailure |
| TextureAssetContent.java | final implements AssetContent；`ImageResourceDescription m_description`,`List<TextureUploadContent> m_initial_uploads`；getDescription/getInitialUploads/getAssetType(TEXTURE)/getDependencies(空)；上传目标在资产登记时替换成分配的稳定handle，解码器候选使用本资产局部目标，不保存其他图局部索引 |
| ShaderAssetContent.java | final implements AssetContent；`List<Materials.ShaderUsageImplementation> m_implementations`,`List<AssetIdentifier> m_dependencies`；getImplementations/getDependencies/getAssetType(SHADER)；依赖为include/编译产物资产的明确闭包，无未声明文件读取 |
| MeshPart.java | final；`long m_first_index`,`long m_index_count`,`int m_material_slot_index`；完整三参数构造，全部非负且checked first+count；getFirstIndex/getIndexCount/getMaterialSlotIndex |
| MeshAssetContent.java | final implements AssetContent；`byte[] m_vertex_bytes`,`byte[] m_index_bytes`,`int m_vertex_stride_bytes`,`List<AssetIdentifier> m_material_slots`,`List<MeshPart> m_parts`,`Scene.AxisAlignedBounds m_local_bounds`,`long m_geometry_layout_identifier`；完整七参数构造；getVertexBytes/getIndexBytes/getVertexStrideBytes/getMaterialSlots/getParts/getLocalBounds/getGeometryLayoutIdentifier/getDependencies/getAssetType(MESH)；stride>0且顶点长度整除，基线32位unsigned索引；part index范围和materialSlot均有效，geometryLayoutIdentifier>0并指11/12定义的通用48-byte或Minecraft兼容64-byte顶点布局；不另造bounds类型 |

`AssetContent`固定采用普通interface加AssetType/decoder白名单；不为跨包sealed限制引入module-info。新增类型须同时登记解码、依赖校验和序列化白名单。

Texture候选不引用尚未生成的ResourceHandle。`TextureUploadContent.java` final字段为`ResourceRange m_range`,`byte[] m_bytes`,`long m_row_pitch_bytes`,`long m_image_pitch_bytes`；构造同名参数，getRange/getBytes/getRowPitchBytes/getImagePitchBytes；单mip/layer与pitch规则同04。`TextureAssetContent(ImageResourceDescription description,List<TextureUploadContent> initialUploads)`保存这些自有内容，logical handle登记后才构造04 ResourceUpload，不制造无效handle占位。

## 2. AssetManager 的状态和完整加载协议

新增 `AssetRecord.java` 是协调线程私有可变记录：final`AssetIdentifier m_identifier`,`AssetType m_type`；`AssetLoadState m_load_state=UNREQUESTED`、`long m_request_generation=0`、`long m_next_content_version=1`、`AssetVersion m_published_version=null`、`DecodedAssetCandidate m_waiting_candidate=null`、`RenderingFailure m_last_failure=null`、`int m_retained_references=0`、`Map<Long,AssetVersion> m_pinned_versions=new HashMap<>()`、`Map<Long,Integer> m_version_lease_counts=new HashMap<>()`、`CancellationToken m_load_cancellation=null`。counts均checked非负；record不持GPU对象。旧版本仅当版本lease及依赖lease均零且不再published时移除。

`AssetManager`字段：

| 字段 | 类型 / 初值 | owner / 线程 / 生命期 |
| --- | --- | --- |
| `m_records` | Map<AssetIdentifier,AssetRecord> / 空 | manager拥有；仅协调线程读写 |
| `m_sources`,`m_decoders` | Map<AssetType,AssetSource/AssetDecoder> / 构造复制 | 注册后固定；加载线程只读 |
| `m_loading_executor` | ExecutorService / 构造注入 | manager拥有关闭权；有界worker数量 |
| `m_completed_loads` | ArrayBlockingQueue<AssetLoadCompletion> / 构造固定容量 | loader发布，协调线程消费；满时加载线程可取消地等待，协调线程不得等待自己消费 |
| `m_maximum_asset_count`,`m_maximum_source_bytes`,`m_maximum_dependency_depth` | int / 构造正值 | 硬限制，超限产生失败 |
| `m_is_closed` | boolean / false | 协调线程唯一写者 |

AssetRecord另外明确持有`List<AssetLease> m_candidate_dependency_leases=空`和`Map<Long,List<AssetLease>> m_version_dependency_leases=空`：等待候选依赖期间保住已申请作业，成功发布后将整组lease移入对应contentVersion，失败/取消只释放候选列表。不能仅存AssetVersionReference而丢掉实际依赖pin。

完整构造 `AssetManager(Map<AssetType,AssetSource> sources, Map<AssetType,AssetDecoder> decoders, ExecutorService loadingExecutor, int completionCapacity, int maximumAssetCount, int maximumSourceBytes, int maximumDependencyDepth)`；必须预检source/decoder注册成对、容量>0，构造失败不关闭调用者尚未转移成功的executor。

- `AssetLease request(AssetIdentifier assetIdentifier, AssetType assetType)`：协调线程；新record时校验容量、类型，先构造record与lease再增加长期引用。若有Published返回当前版本lease；未完成返回pending lease，其getVersion返回Optional.empty。去重同identity/type的加载任务；类型不一致拒绝。提交executor前生成generation与CancellationToken；RejectedExecutionException回滚新task状态/引用并返回结构化失败，不能保留永不完成的LOADING。
- `void reload(AssetIdentifier assetIdentifier)`：保留published旧版本，递增requestGeneration并取消旧候选作业；进入RELOADING；启动读/解码。generation到Long.MAX_VALUE拒绝，不回绕；旧completion因generation不符被丢弃。
- `AssetVersionReference publishGeneratedAsset(AssetIdentifier assetIdentifier, AssetContent content) throws RenderingOperationException`：协调线程的同步内存输入入口，供已复制宿主geometry/pixels及内建生成资产；不启动IO、不等待依赖。先验证类型白名单、完整immutable内容、字节/数量预算、所有依赖已有完整published版本及无cycle，pin精确依赖版本并预建完整candidate/映射容量。检查requestGeneration/contentVersion可递增；身份/版本一旦发行不回绕。最后一次原子发布替换published与依赖lease组，取消同identity旧IO作业并推进requestGeneration以拒绝迟到completion。提交点前失败释放新pin并保留旧published；提交点后不能再发生容器分配或物理分配。caller在进入前校验world/resource-pack代际，按Texture→Material→Mesh依赖顺序调用；生成资产与文件资产共享同一版本/快照/热更/退休机制，不绕过Native资源权威。
- 加载worker的唯一作业算法：read受maxBytes限制→检查cancel→decode→检查candidate identity/type与requestGeneration→构造completion→可取消地发布queue；catch IOException/解析错误/预算失败转换RenderingFailure。worker绝不改变AssetRecord或发布版本。
- `int publishCompletedLoads(int maximumCompletionCount)`：协调线程，最多处理指定条数（>0）。对每条先检查record仍存在且generation相同；failure只替换lastFailure/state（旧published继续有效）。成功候选解析dependencies，递归request依赖并记录WAITING_DEPENDENCIES；检测完整依赖图cycle/depth，拒绝错误候选。依赖版本就绪后验证shader接口/材质参数一致性；构造完整AssetVersion及依赖lease；所有分配成功后一次替换published/version计数/state=PUBLISHED。发布点后不能执行可能失败的物理分配。受影响材质只向未来帧传播重选请求，已持版本不变。
- `AssetSnapshot snapshot(Collection<AssetIdentifier> requiredAssets)`：在同协调点选定所有published版本并递归取得dependency版本，先构造全部lease，任一缺失按调用方fallback策略返回失败而非混用部分latest；返回immutable snapshot。快照不等待文件IO；O(V+E)。
- 私有 `AssetLease pinVersion(AssetVersionReference assetVersion)`：从record已保留版本exact lookup，预建lease后checked增加该版本pin；不切换latest、不启动IO；构造失败不增加count。snapshot依赖递归必须调用本方法，不能通过request最新版本替代已选依赖。基线同执行同AssetIdentifier只选择一个一致内容版本，闭包若要求两种不兼容版本则拒绝该候选快照并保留上一个完整执行选择，不能覆盖Map条目混用；该限制须有诊断与测试。
- `void release(AssetLease assetLease)`：验证manager/lease来源，幂等消费；递减相应长期引用或版本pin；0时递归释放依赖pin。没有published引用/scene引用/版本lease时进入RELEASE_REQUESTED，撤销加载候选；通知逻辑资源owner撤销未来驻留需求，不能直接destroyNative。
- `void close()`：停止接受request，cancel全部作业，关闭executor并在非录制热路径等worker退出，消费/丢弃完成队列，释放manager长期引用；已有frame snapshot须先由上层关闭，诊断未关闭者。不得因Java资产数据释放而越过Native物理退休协议。

新 `AssetLease.java`字段：final`AssetManager m_owner`,`AssetIdentifier m_identifier`、`long m_requested_generation`、`AssetVersion m_selected_version`可空；`boolean m_is_closed=false`。`Optional<AssetVersion> getVersion()`只返回选定值，pending lease不会隐式切换latest；调用方在下个Prepare重新request。`getAssetIdentifier()`；`close()`委托owner.release，协调线程幂等。

新 `AssetSnapshot.java`字段：final`Map<AssetIdentifier,AssetVersion> m_versions`,`List<AssetLease> m_leases`；`boolean m_is_closed=false`。包内构造先取得全体lease再发布。`AssetVersion getVersion(AssetIdentifier assetIdentifier)`exact lookup；`List<AssetVersion> getVersions()`返回确定性按namespace/value排序结果；`close()`逐lease释放，反序依赖释放，重复无效。SceneSnapshot持有它；Pass选择不重新读取AssetManager最新状态。

## 3. 材质文件、用途、纹理和实例的完整类型

以下全在Materials目录，每个枚举/值类型独立文件。所有版本从1起，selectionIdentifier在单执行内唯一正数，由MaterialSystem分配，溢出拒绝当前执行。

| 文件 | 精确字段与构造/访问器 |
| --- | --- |
| MaterialPurpose.java | SHADOW、DEPTH、GEOMETRY_BUFFER、FORWARD、COMPUTE、FULLSCREEN |
| MaterialClassification.java | OPAQUE、ALPHA_TESTED、TRANSPARENT |
| MaterialParameterType.java | FLOAT、SIGNED_INTEGER、UNSIGNED_INTEGER、FLOAT_VECTOR_TWO、FLOAT_VECTOR_THREE、FLOAT_VECTOR_FOUR、FLOAT_MATRIX_FOUR |
| MaterialParameterDefinition.java | `String m_name`,`MaterialParameterType m_type`,`int m_element_count`,`int m_byte_offset`,`int m_byte_size`；构造五参数，name唯一性由schema检查；offset>=0,size/count>0；getName/getType/getElementCount/getByteOffset/getByteSize |
| MaterialParameterSchema.java | `long m_interface_version`,`int m_byte_size`,`List<MaterialParameterDefinition> m_definitions`；构造三参数，checked区间不重叠且满足shader反射布局；getInterfaceVersion/getByteSize/getDefinitions |
| MaterialTextureReferenceKind.java | ASSET、LOGICAL_RESOURCE、FRAME_SEMANTIC |
| MaterialTextureChannel.java | `String m_name`,`MaterialTextureReferenceKind m_reference_kind`,`AssetIdentifier m_asset_identifier`可空、`ResourceHandle m_resource_handle`可空、`String m_frame_semantic`可空、`ResourceRange m_range`,`Bindings.SamplerDescription m_sampler_description`,`boolean m_is_required`；三种引用恰一有效；getName/getReferenceKind/getAssetIdentifier/getResourceHandle/getFrameSemantic/getRange/getSamplerDescription/isRequired；用途读写取自shader反射而非通道名猜测 |
| MaterialRenderState.java | `MaterialClassification m_classification`,`boolean m_depth_test_enabled`,`boolean m_depth_write_enabled`,`CommandStreamCompareOperation m_depth_comparison`,`CommandStreamCullMode m_cull_mode`,`CommandStreamFrontFace m_front_face`；构造六参数，getter getClassification/isDepthTestEnabled/isDepthWriteEnabled/getDepthComparison/getCullMode/getFrontFace；blend具体因子由PipelineDescription明确定义 |
| RenderMaterial.java | implements AssetContent；`AssetIdentifier m_shader_identifier`,`MaterialParameterSchema m_parameter_schema`,`byte[] m_parameter_bytes`,`List<MaterialTextureChannel> m_texture_channels`,`Set<MaterialPurpose> m_supported_purposes`,`MaterialRenderState m_render_state`,`Map<String,Boolean> m_feature_values`；构造七参数；getShaderIdentifier/getParameterSchema/getParameterBytes/getTextureChannels/getSupportedPurposes/getRenderState/getFeatureValues/getAssetType(MATERIAL)/getDependencies(Shader及资产纹理去重闭包直接边) |
| MaterialInstance.java | `AssetIdentifier m_base_material`,`long m_instance_version`,`Map<String,byte[]> m_parameter_overrides`,`Map<String,MaterialTextureChannel> m_texture_overrides`；构造四参数，deep copy值；getBaseMaterial/getInstanceVersion/getParameterOverrides/getTextureOverrides；只能覆盖schema允许项，不复制未改纹理 |
| MaterialObjectOverrides.java | `long m_object_identifier`,`long m_override_version`,`Map<String,byte[]> m_parameter_overrides`；构造三参数，deepcopy；getObjectIdentifier/getOverrideVersion/getParameterOverrides；transform等高频对象字段归Scene，不强制改共享Material版本 |
| ShaderStageProgram.java | `Bindings.ShaderStage m_stage`,`String m_entry_point`,`byte[] m_program_bytes`；完整三参数构造，entry非空、program满足后端产物对齐/魔数及大小限制；getStage/getEntryPoint/getProgramBytes；bytes防御复制 |
| ShaderUsageImplementation.java | `MaterialPurpose m_purpose`,`List<ShaderStageProgram> m_stage_programs`,`long m_interface_version`,`Bindings.BindingLayoutDescription m_binding_layout`,`List<ShaderResourceRequirement> m_resource_requirements`；构造五参数；getPurpose/getStagePrograms/getInterfaceVersion/getBindingLayout/getResourceRequirements；compute恰一COMPUTE，graphics含VERTEX及按用途契约选择FRAGMENT，不混stage、不重复；program为已编译后端产物，不能在Worker编译源码 |
| ShaderResourceRequirement.java | `String m_channel_name`,`Foundation.AccessMode m_access_mode`,`Resources.ResourceUsage m_usage`,`boolean m_is_optional`；构造四参数；getChannelName/getAccessMode/getUsage/isOptional；参数buffer的需求也显式列入，反射动态数组须给保守可达集合 |
| ShaderSelection.java | `AssetVersionReference m_shader_version`,`ShaderUsageImplementation m_implementation`,`Map<String,Boolean> m_feature_values`；构造三参数，getShaderVersion/getImplementation/getFeatureValues；variant key覆盖全部影响程序与访问的配置 |
| MaterialSnapshot.java | final owner wrapper；`AssetSnapshot m_asset_snapshot`,`AssetVersionReference m_material_version`,`RenderMaterial m_material`,`MaterialInstance m_instance`可空；包内构造由MaterialSystem建立，getMaterialVersion/getMaterial/getInstance/getAssetSnapshot；本对象借用所属执行AssetSnapshot，不单独close，不加第二份不协调refcount |
| MaterialSelection.java | `long m_selection_identifier`,`MaterialSnapshot m_snapshot`,`MaterialPurpose m_purpose`,`byte[] m_parameter_bytes`,`List<Graph.ResourceAccess> m_access_declarations`,`ShaderSelection m_shader_selection`,`Bindings.PipelineDescription m_pipeline_description`；构造七参数；getSelectionIdentifier/getSnapshot/getPurpose/getParameterBytes/getAccessDeclarations/getShaderSelection/getPipelineDescription；getResourceReferences()由声明的已canonical叶子派生且去重 |

`MaterialTextureChannel`、RenderMaterial等宽构造可增加受控builder，但第一实现必须先提供上述完整值构造和校验，不能用宽松Map代替字段契约。`MaterialSelection`是单条用途选择；以下两个类型也各自新增文件。

`MaterialSelectionKey.java`：final字段`long m_object_identifier`（0仅无对象/全屏）、`int m_material_slot_index`（>=0）、`MaterialPurpose m_purpose`；完整三参数构造；getObjectIdentifier/getMaterialSlotIndex/getPurpose及value equality。

`MaterialSelectionSnapshot.java`：PreparedPass持有的每Pass聚合；final字段`ExecutionIdentity m_execution_identity`、`Map<MaterialSelectionKey,MaterialSelection> m_selections`，二参数构造，防御复制、校验key用途与selection一致，selectionIdentifier不得重复。`getExecutionIdentity()`返回身份；`getSelection(MaterialSelectionKey selectionKey)`exact lookup，缺失失败；`getSelections()`按objectIdentifier/materialSlotIndex/purpose稳定顺序返回不可变List；`getAccessDeclarations()`聚合所有选择，只有完全相同声明才去重，不丢失读写用途。全局SceneSnapshot持AssetSnapshot，不能与本Pass选择混用。

## 4. MaterialSystem 和 Prepare 算法

新增 `MaterialPreparationContext.java` immutable：`ExecutionIdentity m_execution_identity`,`LogicalResourceRegistry m_resource_registry`,`Map<String,CanonicalResourceReference> m_frame_semantics`,`Bindings.PipelineAttachmentDescription m_attachments`,`long m_geometry_layout_identifier`。构造五参数；getExecutionIdentity/getResourceRegistry/getFrameSemantics/getAttachments/getGeometryLayoutIdentifier；geometryLayoutIdentifier为Scene已注册布局身份，不是Vk句柄。

`MaterialSystem`字段：`long m_next_selection_identifier=1`（每执行开始重置须与executionidentity配对）、`ExecutionIdentity m_current_execution=null`、`Map<AssetIdentifier,ResourceHandle> m_material_handles=空`、`Map<AssetIdentifier,ResourceHandle> m_texture_handles=空`、`Map<ResourceHandle,AssetIdentifier> m_material_identifiers=空`、final`LogicalResourceRegistry m_registry`。协调线程唯一写者；逻辑身份按资产保持，内容版本经registry更新，旧帧snapshot保留旧内容合同。

补齐同类字段：final`long m_provider_identifier`（构造正值，registry编辑权限）、`Map<AssetVersionReference,MeshResourceMapping> m_mesh_resource_versions=空`、`Map<AssetIdentifier,AssetVersionReference> m_latest_mesh_versions=空`、`Map<AssetIdentifier,Set<Long>> m_registered_content_versions=空`。前者是精确版本绘制映射的权威，后者只是协调线程登记新版本时的控制索引，不对Drawer提供latest查询。两者由同一发布事务修改；旧snapshot有pin时保留其旧mapping。完整构造 `MaterialSystem(LogicalResourceRegistry resourceRegistry,long providerIdentifier)`，不在构造内加载资产或分配Native资源。

新增 `MeshDrawPart.java` 于Materials：immutable字段`long m_first_vertex/m_vertex_count`、`int m_material_slot_index`；完整三参数构造，first>=0,count>0,slot>=0且checked first+count，getFirstVertex/getVertexCount/getMaterialSlotIndex及value equality。它描述实际绘制表示，不能与源MeshPart的index范围混用。

新增 `MeshResourceMapping.java` 于Materials：immutable字段`ResourceHandle m_mesh_handle`,`ResourceHandle m_vertex_buffer_handle`,`ResourceHandle m_index_buffer_handle`,`int m_vertex_stride_bytes`,`long m_index_count`,`long m_vertex_count`,`List<MeshDrawPart> m_draw_parts`；完整七参数构造，kind分别MESH/BUFFER/可空BUFFER，stride>0、两count非负、所有draw part在vertexCount内；getMeshHandle/getVertexBufferHandle/getIndexBufferHandle/getVertexStrideBytes/getIndexCount/getVertexCount/getDrawParts。首版只建立展开后的non-indexed顶点表示（通用48-byte，Minecraft专用64-byte），indexBufferHandle=null且indexCount=0；源indices留在AssetContent供验证和未来RT/indexed扩展，不创建无消费者的index GPU资源。m_draw_parts与源parts同序，11用geometryPartIndex取对应firstVertex/count，绝不能直接读源vertexBuffer并把firstIndex当vertex offset。

新增 `ExpandedMeshContent.java` 于Materials：immutable字段`byte[] m_vertex_bytes`,`List<MeshDrawPart> m_draw_parts`,`long m_vertex_count`,`int m_vertex_stride_bytes`；完整四参数构造、防御复制，byteLength=checked vertexCount*stride，getVertexBytes/getDrawParts/getVertexCount/getVertexStrideBytes。它是登记事务内的候选中间值，上传bytes复制/保有后可释放，不是新AssetIdentifier。MaterialSystem私有 `ExpandedMeshContent expandMesh(MeshAssetContent meshContent, long maximumExpandedByteCount) throws RenderingOperationException`：有indices则逐u32校验并按其顺序复制meshContent.getVertexStrideBytes()个bytes源vertex，layout/stride只允许已登记的1/48或2/64组合，expandedVertexCount=indexCount，每源part映射firstVertex=firstIndex、vertexCount=indexCount；此数值相等只因输出被显式展开，不能用于源buffer。无indices的生成内容以MeshPart的序列位置视作vertex范围，需显式无索引合同、count%3=0。分配前checked字节预算，失败丢候选且原资产/已发布mapping不变。输出布局标识保持12固定vertex-pulling layout。

`void registerAssetResources(AssetSnapshot assetSnapshot) throws RenderingOperationException`是协调线程纯逻辑登记入口，供SceneExtractor在取得精确AssetSnapshot后、构造RenderObjectSnapshot前调用；它不接收execution或requestBuilder，不生成上传请求、不调用Native。完整算法如下：

1. 按AssetSnapshot依赖拓扑顺序收集完整版本，先Texture/Mesh叶子，后Material/Mesh组合。Shader只作为CPU程序资产，不生成伪image。
2. 为Mesh先运行expandMesh并检查总预算，再开本provider ResourceEditTransaction；对每个AssetIdentifier首次创建稳定logical handle；已登记身份沿用，描述改变replaceDescription、像素/参数内容更新replaceContent。新generation只在实际删除后重建。首版Mesh创建展开vertices叶子，组合handle依赖它；未来indexed表示需要单独登记能力与Draw协议，不能偷偷改此mapping。
3. 构造该AssetVersionReference专属的完整MeshResourceMapping、精确资源版本引用及UNSCHEDULED驻留镜像；Mesh logical/vertex handle在资产生命周期内可以稳定，但draw parts、vertex stride/count及布局对应的内容不能借用另一版本。没有真实producer的内容initialContentRanges为空，不因CPU bytes存在就宣称GPU已有内容。Material组合依赖可达Texture叶子，selected purpose实际access仍由select收缩。
4. 预建所有Map替代值和candidate容量，registry commit成功后无失败地一次替换m_material_handles/m_texture_handles/反向身份、m_mesh_resource_versions及其他版本映射；只在登记更新版本时推进m_latest_mesh_versions，不移除仍有pin的旧映射。事务前失败释放候选，已发身份不回滚。相同snapshot精确版本重复登记是幂等读查，不replaceContent、不消耗新handle；再次遇到已登记旧snapshot只复用其精确mapping，不能把global latest降级。没有完整旧版本映射的迟到旧请求明确失败，不拿新版本mapping伪装成功；已pin版本在正常生命周期内不应出现此情况。
5. 新增字段`Map<AssetVersionReference,ExpandedMeshContent> m_expanded_mesh_versions=空`，保存精确Mesh版本的展开candidate供本帧上传与重试，避免Scene登记和Prepare再次展开。其字节计入资产CPU预算，releaseAssetVersion仅在该版本无snapshot/dependency pin后移除；Frame请求另持自有内容，Native仍同步复制，不借缓存数组。

`List<ResourceUpload> prepareAssetResources(AssetSnapshot assetSnapshot,ResourceRequestBuilder resourceRequestBuilder,long uploadPassIdentifier) throws RenderingOperationException`是当前execution的上传准备入口：先按资产驻留状态预检是否需要上传、producer ID及总预算，再调用幂等registerAssetResources。逐TextureUploadContent或m_expanded_mesh_versions生成本执行唯一ResourceUpload ID，记录精确版本ledger并加入同一builder；SUBMITTED/COMPLETED资源只带真实producer/ready合同，不重复上传。每项declaredPassIdentifier固定为传入ID，返回本次实际新增的immutable列表，UploadHelper最后声明写并seal。追加失败取消当前execution请求与未提交驻留候选，已经发布的完整资产逻辑登记保持有效，下一帧可重试；不创建第二套handle或把新GPU访问留到Realize。

Scene顺序固定为：AssetManager.snapshot→registerAssetResources→getMeshResources(assetSnapshot.getVersion(meshIdentifier).getReference())/getMaterialHandle→构造RenderObjectSnapshot/SceneSnapshot；随后FrameCoordinator创建requestBuilder并调用prepareAssetResources。场景提取拿到的GeometryView、draw parts与stride来自同一精确资产版本；在场景/Prepare冻结后Drawer只读该值，不重新查MaterialSystem。不能先构造伪handle等Prepare回填。

uploadPassIdentifier为0只允许该快照所有所需叶子均已SUBMITTED/COMPLETED而本次无上传。发现需要新上传且没有显式producer时在当前execution追加请求前拒绝；Scene阶段已经独立发布的完整逻辑登记保留，不倒退其身份或版本。不能按Pass名称猜测或临时插Pass。

`ResourceHandle getMaterialHandle(AssetIdentifier materialIdentifier)`、`ResourceHandle getTextureHandle(AssetIdentifier textureIdentifier)`只返回已完整登记的稳定身份，材质内容选择仍由AssetSnapshot决定。`MeshResourceMapping getMeshResources(AssetVersionReference meshVersion) throws RenderingOperationException`只在m_mesh_resource_versions查完整identity+contentVersion，返回immutable映射；缺失/错类型为结构化Prepare失败，不懒创建、不回退latest。**不提供getMeshResources(AssetIdentifier)的公开重载**，避免场景冻结时误拿其他版本draw parts。registry最终Freeze仍复核所选资源版本合同，异步热更只能在下一次发布边界生效。

### 4.1 上传去重、就绪事实和释放闭环

新增Assets目录 `AssetResidencyState.java`：UNSCHEDULED、PREPARED、SUBMITTED、COMPLETED、FAILED；`AssetResidencyRecord.java`（协调线程可变）字段final`ResourceHandle m_resource_handle`,`long m_content_version`；`AssetResidencyState m_state=UNSCHEDULED`、`ExecutionIdentity m_upload_execution=null`、`List<ResourceRange> m_required_ranges`来自完整内容、`List<ResourceRange> m_submitted_ranges=空`、`List<CompletionToken> m_producer_completions=空`、`RenderingFailure m_failure=null`。这是Native事实的Core业务镜像，不是第二个物理分配或完成权威。MaterialSystem增加`Map<ResourceHandle,Map<Long,AssetResidencyRecord>> m_residency_records=空`。

prepareAssetResources对每个handle+contentVersion按如下精确状态处理：UNSCHEDULED/可重试FAILED才生成上传请求，在加入本执行请求ledger后置PREPARED；同执行重复请求只复用已声明producer；其他执行看到PREPARED且无真实token时不得伪造readiness，必须选已声明fallback或延迟/取消该候选执行。SUBMITTED复用其真实producerCompletions并在ResourceRequestEntry接入等待，不重复上传；COMPLETED复用同内容和驻留合同。Native初版保留ASSET逻辑owner直到显式release，所以Core不会在后台不知情时继续引用已驱逐内容。

`void acceptSubmissionReceipt(SubmissionReceipt submissionReceipt)`：逐实际WRITE use匹配uploadExecution/handle/version（版本从所属执行上传ledger查询，不从latest推断）；累加成功覆盖range、去重token；全部required ranges已提交才SUBMITTED，部分仍PREPARED但保留已提交事实。`void markResourceUsesCompleted(List<CompletionToken> completionTokens)`只接受runtime确认完成的列表，所有producer完成才COMPLETED。`void cancelExecutionResources(ExecutionIdentity executionIdentity)`删除尚未提交上传候选，完整未submit置UNSCHEDULED；部分submit保留其token和范围，后续补传必须重新声明缺失range，不能整体重置后无序覆盖。`void invalidateDeviceResources(long deviceGeneration)`撤销相应镜像ready状态，新设备重新驻留；CPU AssetVersion保留。

新增 `AssetUploadLedger.java` 于Assets：final`ExecutionIdentity m_execution_identity`、`Map<ResourceHandle,Long> m_content_versions`、`Map<ResourceHandle,List<ResourceRange>> m_required_ranges`；构造三参数不可变，getExecutionIdentity/getContentVersions/getRequiredRanges。MaterialSystem字段`Map<ExecutionIdentity,AssetUploadLedger> m_upload_ledgers=空`；candidate接受前建立，receipt/cancel按它准确关联版本；所有submit/未submit均收拢后释放，不无限积累执行。

精确旧版本保留：MaterialSystem新增`Map<AssetVersionReference,List<ResourceVersionReference>> m_asset_resource_versions=空`，在登记该资产版本时捕获其每个实际叶子的logical handle/descriptionRevision/contentVersion；不能到释放时才查询latest。新增`ArrayDeque<ResourceVersionReference> m_pending_native_version_releases=空`。AssetManager确认某版本不再published且全部snapshot/dependency pin为0后，releaseAssetVersion把其精确叶子版本入待释放队列；相同Texture资产版本仍被其他材质依赖时不会生成释放事件。

`List<ResourceVersionReference> collectReleasedResourceVersions()`返回待确认列表快照，**不消费队列**；协调器调用`NativeRenderingRuntime.releaseResourceVersions(...)`成功后，`void acknowledgeReleasedResourceVersions(List<ResourceVersionReference> resourceVersions)`逐项验证并删除对应pending项。失败保留待确认状态。重复Native release是幂等的、完整版本键匹配，绝不清掉新content/description版本；Native收到只撤retention，仍等recording/cache/GPU事实。热更期间旧AssetSnapshot可迟到realize，因为其pin尚未释放时不会撤销旧版本retention。

`releaseAssetVersion`确认某asset最后版本/依赖不再保留时，除registry逻辑remove，还把叶子handle排入MaterialSystem的`ArrayDeque<ResourceHandle> m_pending_native_releases`；`List<ResourceHandle> collectReleasedLogicalResources()`协调线程取出待释放列表，交给`NativeRenderingRuntime.releaseLogicalResources(List<ResourceHandle>)`（09独立操作）。只有Native确认成功才从待确认释放批删除；失败保留重试状态，exact generation幂等处理，不能误释放新代。该操作只撤销retention，不越过FrameTable/缓存/GPU token。Material/Mesh组合本身无单独Vk对象，释放时展开真正不再共享的叶子。

上句collect同样只返回pending快照；`void acknowledgeReleasedLogicalResources(List<ResourceHandle> resourceHandles)`在Native确认后删队列，重复确认幂等。首次releaseVersion尚未Native实现过的版本无需创建物理记录；Native返回已无保留可视为已确认，不为此重新加载资产。

材质参数为本执行独立BufferSlice时按TRANSIENT处理，不强迫放进长期AssetResidencyRecord。其上传与consumer仍在同图显式声明；对象参数变化不使Texture重新上传。

方法：

- `void beginExecution(ExecutionIdentity executionIdentity)`：前执行已封闭选择后切换，清本执行selection计数；不清持久资产到逻辑handle映射，不等于旧Native表释放。
- `MaterialSnapshot capture(AssetSnapshot assetSnapshot, ResourceHandle materialHandle, MaterialInstance materialInstance)`：先由m_material_identifiers找资产身份，再在给定assetSnapshot查MATERIAL版本，校验instance.base相同；构造wrapper只借用该snapshot。失败不触发IO。
- `MaterialSelection select(MaterialSnapshot materialSnapshot, MaterialPurpose materialPurpose, MaterialObjectOverrides objectOverrides, MaterialPreparationContext preparationContext)`：

```text
validate same execution and required purpose
choose ShaderUsageImplementation from selected Shader AssetVersion
merge base parameter bytes -> instance overrides -> allowed object overrides
validate byte types/ranges against selected reflected schema
for each shader requirement:
    resolve ASSET to this AssetSnapshot's Texture version + stable logical handle
    resolve LOGICAL_RESOURCE directly; resolve FRAME_SEMANTIC from context map
    missing optional -> use explicit predeclared default; missing required -> failure
    canonicalize handle/range and preserve requirement AccessMode + ResourceUsage
    form Graph.ResourceReference.forLeaf(handle, range)
    form Graph.ResourceAccess with initialization/write coverage/store contract
construct compatible PipelineDescription from selected shader/layout/geometry/attachments/state
allocate complete immutable selection; only then increment selection identifier
```

读access：initialization NONE，write coverage NO_DEFINED_CONTENT，STORE。写/storage读写不能盲设FULL_RANGE：只有用途契约保证完整覆盖才FULL_RANGE，否则PRESERVE_UNWRITTEN并要求已有内容或显式初始化。具体Graph.ResourceAccess构造及枚举归图模型章。所选资源进入RenderingDescription再Freeze；禁止BuildTasks临时换shader/channel。

- `MaterialRepresentationRequest describeRepresentation(MaterialSelection materialSelection, ResourceHandle parameterHandle, ResourceRange parameterRange)`：参数handle/range必须已在Prepare分配并声明上传/读；检查长度、alignment与schema。把selection转为07可实现的参数+纹理+layout+pipeline需求，不上传、不创建descriptor。
- `void releaseAssetVersion(AssetVersionReference assetVersion)`：仅消费AssetManager确认无pin的版本；先从m_registered_content_versions对应集合删除版本，并exact remove该版本的m_mesh_resource_versions和m_expanded_mesh_versions，不删除其他版本。若m_latest_mesh_versions恰指向该已释放版本则撤该控制索引，不把它改指仍被旧snapshot保留的旧版；正常热更先登记新版本再释放旧版，最新索引不受旧版释放影响。仍有同资产版本或依赖者则保留稳定handle；全部版本无引用才由registry事务remove组合和不再共享的叶子，并同时删除相应身份映射。旧snapshot和Native帧独立保活。AssetManager新增 `ArrayDeque<AssetVersionReference> m_released_versions`（初始空）以及 `List<AssetVersionReference> collectUnreferencedVersions()`：协调线程排空已实际无pin且非published的版本事件，上层按次调用MaterialSystem.releaseAssetVersion；事件不在loader线程发起物理释放。

首次选择纹理时逻辑登记必须发生在可编辑Prepare事务中；不得在`LogicalResourceSnapshot`已冻结后懒创建handle。协调器先调用prepareAssetResources登记闭包，select使用同owner的registry候选合同构建选择，所有helper结束后才freeze snapshot；不能在Compile或Realize补依赖。

## 5. 物理表示请求与结果

新增 `MaterialTextureBindingRequest.java`：immutable字段`String m_channel_name`,`int m_element_index`,`CanonicalResourceReference m_resource_reference`,`SamplerDescription m_sampler_description`；完整四参数构造，elementIndex>=0；getChannelName/getElementIndex/getResourceReference/getSamplerDescription。shader数组的每个元素明确编号，不依赖Map迭代次序。

`MaterialRepresentationRequest.java`字段：`long m_selection_identifier`,`AssetVersionReference m_material_version`,`ShaderSelection m_shader_selection`,`ResourceHandle m_parameter_handle`,`ResourceRange m_parameter_range`,`List<MaterialTextureBindingRequest> m_texture_bindings`,`BindingLayoutDescription m_binding_layout`,`PipelineDescription m_pipeline_description`；完整构造八参数；对应getSelectionIdentifier/getMaterialVersion/getShaderSelection/getParameterHandle/getParameterRange/getTextureBindings/getBindingLayout/getPipelineDescription。所有引用必须在同ResourceRequestBatch中，material content/interface版本固定，参数范围长度与schema一致。

`ResolvedTextureBinding.java`字段：`String m_channel_name`,`int m_element_index`,`ResolvedResourceReference m_resource_reference`,`long m_sampler_identifier`；完整构造四参数；getChannelName/getElementIndex/getResourceReference/getSamplerIdentifier。samplerIdentifier为Native会话内受检标识，不是裸句柄。

`ResolvedMaterial.java`字段：`long m_selection_identifier`,`int m_material_binding_index`,`AssetVersionReference m_material_version`,`long m_shader_content_version`,`long m_interface_version`,`ResolvedResourceReference m_parameter_reference`,`List<ResolvedTextureBinding> m_texture_bindings`,`long m_binding_plan_identifier`,`long m_pipeline_identifier`；完整构造九参数；getter逐项getSelectionIdentifier/getMaterialBindingIndex/getMaterialVersion/getShaderContentVersion/getInterfaceVersion/getParameterReference/getTextureBindings/getBindingPlanIdentifier/getPipelineIdentifier。dense materialBindingIndex显式非负、受本帧materialCount和descriptor/参数capacity限制，按稳定selectionIdentifier排序分配，不能截断long。其所有Native标识只在所属FrameResourceView lease内有效；关闭Java值对象不单独释放descriptor。Material的GPU表示是组合，参数区间移动或纹理backing换代可能使binding变化，不能以materialVersion未变断言缓存命中。

普通descriptor基线不在对象GPU参数中消费dense materialBindingIndex；12的materialParameterOffset是在Prepare已知的参数buffer相对偏移，实际Draw绑定本selection的descriptor。dense索引先用于诊断/可选bindless；未来bindless参数打包必须在请求集合封闭并分配dense索引后完成，不能BuildTasks改写已发布上传字节。

## 6. 失败、线程和验收

失败处理矩阵：首次加载失败返回可诊断缺失，由Prepare选择已声明fallback/跳过/取消；热更失败保留旧完整版本；shader接口变化失败不得发布新shader配旧schema；上传失败与CPU资产发布失败分开，不能回滚已经成功submit的传输；重复request共享作业，取消一个lease不会取消其他需求。

新增测试目录 `Core/src/test/java/BarriEww/Core/Rendering/Assets/`：AssetManagerTests、AssetDependencyTests、AssetSnapshotTests；`.../Materials/`：MaterialSystemTests、MaterialSelectionTests、MaterialRepresentationTests（均各 `.java`）。必须包括：

- 两请求共享一次加载，单个取消不影响另一请求；取消完成晚到、reload generation失配、队列满和executor拒绝。
- publishGeneratedAsset同步发布成功后本帧可snapshot；旧IO completion晚到不能覆写；依赖未发布/类型不符/预算失败保留旧版，部分准备的dependency pins完全回滚；连续生成mesh版本按真实无pin时退休。
- 依赖cycle/depth、shader+schema原子发布、旧帧pin、release后异步completion不复活资源。
- 同Texture跨材质canonical身份一致；实例覆盖不改共享对象；shader不同用途仅展开相应通道。
- storage读写、reflection图输出、参数上传全部进入Graph.ResourceAccess；未知frame semantic在Freeze前失败。
- 参数覆盖类型/大小不匹配、整形溢出、动态数组越界、缺少用途fallback、透明分类改变Pipeline/排序的因果。
- bytes/集合防御复制；CPU PUBLISHED但尚未GPU-ready必须有依赖，不能无等待读取。
- 实际Native图形测试在07增量加入纹理采样与材质参数；旧push-address管线、golden字节仍通过。
- 连续数千次热更：无pin旧版本精确释放，Native驻留峰值受限；保留一个旧AssetSnapshot并延迟realize，确认旧内容仍可用；重复releaseResourceVersions不伤新版本，同slot换generation后旧释放请求不匹配新对象。


## Complete new-file manifest

```text
Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetIdentifier.java
Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetType.java
Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetLoadState.java
Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetSource.java
Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetDecoder.java
Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetContent.java
Core/src/main/java/BarriEww/Core/Rendering/Assets/DecodedAssetCandidate.java
Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetVersionReference.java
Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetVersion.java
Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetLoadCompletion.java
Core/src/main/java/BarriEww/Core/Rendering/Assets/TextureAssetContent.java
Core/src/main/java/BarriEww/Core/Rendering/Assets/TextureUploadContent.java
Core/src/main/java/BarriEww/Core/Rendering/Assets/ShaderAssetContent.java
Core/src/main/java/BarriEww/Core/Rendering/Assets/MeshAssetContent.java
Core/src/main/java/BarriEww/Core/Rendering/Assets/MeshPart.java
Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetRecord.java
Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetManager.java
Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetLease.java
Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetSnapshot.java
Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetResidencyState.java
Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetResidencyRecord.java
Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetUploadLedger.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialPurpose.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialClassification.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialParameterType.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialParameterDefinition.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialParameterSchema.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialTextureReferenceKind.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialTextureChannel.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialRenderState.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/RenderMaterial.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialInstance.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialObjectOverrides.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/ShaderStageProgram.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/ShaderUsageImplementation.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/ShaderResourceRequirement.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/ShaderSelection.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialSnapshot.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialSelection.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialSelectionKey.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialSelectionSnapshot.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialPreparationContext.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialSystem.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/MeshResourceMapping.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/MeshDrawPart.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/ExpandedMeshContent.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialTextureBindingRequest.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialRepresentationRequest.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/ResolvedTextureBinding.java
Core/src/main/java/BarriEww/Core/Rendering/Materials/ResolvedMaterial.java
```
