# 04 逻辑资源身份、冻结快照与资源请求

> 待实施代码设计；不修改现有实现。命名、Java 25、Foundation 类型及跨语言边界以 [SharedContracts](../SharedContracts.md) 为准。图的 `ResourceRange`、`AccessMode` 归 Foundation，详细定义在 [图模型](01GraphModel.md)；本章不复制范围算法。物理分配见 [07](07PhysicalResourcesBindings.md)，取舍见 [资源设计思路](../DesignRationale/02ResourcesAssetsHistory.md)。

## 1. 文件清单和统一值类型规则

下列文件全部新增，Java 包为 `BarriEww.Core.Rendering.Resources`，生产目录完整前缀为 `Core/src/main/java/BarriEww/Core/Rendering/Resources/`。表中每个名字各有同名 `.java` 文件，不能合并顶层类型或改用 record。

| 文件 | 顶层类型及边界 |
| --- | --- |
| `ResourceOwnership.java` | 枚举 TRANSIENT、ASSET、PERSISTENT、BORROWED；逻辑保留策略，不代表可以立即释放物理内存 |
| `ResourceUsage.java` | 枚举 TRANSFER_SOURCE、TRANSFER_DESTINATION、SAMPLED、STORAGE、COLOR_ATTACHMENT、DEPTH_STENCIL_ATTACHMENT、VERTEX、INDEX、INDIRECT、UNIFORM、HOST_WRITE、PRESENT、DEVICE_ADDRESS、HOST_READ；wire 数值由新协议显式映射 |
| `ImageDimension.java` | ONE_DIMENSIONAL、TWO_DIMENSIONAL、THREE_DIMENSIONAL；维度不能由width/height/depth等于1推断 |
| `ResourceDescription.java` | sealed interface，仅允许下列三种描述；无字段、无 GPU 所有权 |
| `ImageResourceDescription.java` | final，图像完整规格 |
| `BufferResourceDescription.java` | final，buffer 完整规格 |
| `CompositeResourceDescription.java` | final，Material/Mesh 的逻辑组合描述；不能直接分配为 image |
| `CanonicalResourceReference.java` | final，canonical 叶子 handle 和范围 |
| `ResourceVersionReference.java` | final，完整logical handle + descriptionRevision + contentVersion，不是backing generation |
| `LogicalResourceRecord.java` | final，单个逻辑版本的完整内容 |
| `LogicalResourceRegistry.java` | final，唯一逻辑身份分配者与发布者 |
| `ResourceEditTransaction.java` | final implements AutoCloseable，协调线程编辑事务 |
| `LogicalResourceSnapshot.java` | final implements AutoCloseable，某次执行的不可变记录集合 |
| `ResourceRequestEntry.java` | final，单个叶子的物理需求及实际就绪交接 |
| `ResourceUploadKind.java` | 枚举 HOST_WRITE、BUFFER_COPY、BUFFER_IMAGE_COPY |
| `ResourceUpload.java` | final，已声明上传的不可变内容和目标 |
| `ResourceRequestBatch.java` | final，本次 realization 的完整需求闭包 |
| `FrameResourceView.java` | final implements AutoCloseable，Native 帧资源表的 Java 只读 owner wrapper |
| `ResolvedResourceReference.java` | final，Native 返回的稳定 backing 身份；没有 VkImage/VkBuffer 地址 |
| `ResourceRequestBuilder.java` | final implements AutoCloseable，将 FramePlan 存活资源、快照和 Prepare 请求收束为 batch |

以下规则对所有不可变 final 值类型逐项适用：构造函数参数与字段去掉 `m_` 后的完整 camelCase 名对应；每个字段有本章明确列出的 `get...()` 方法。构造时验证、复制集合为 `List.copyOf` / `Set.copyOf`，byte 数组 clone；getter 返回不可变集合，byte 数组再次 clone；禁止暴露可改数组。全部字段 `private final`，无无参构造，初值为已校验构造实参。发布后任意线程只读；构造失败不修改任何共享对象。值 equality/hashCode 比较所有语义字段，byte 数组按内容；不包含 owner wrapper、回调或诊断显示名。所有计数乘加用 checked arithmetic，溢出转 `RenderingFailure(INVALID_ARGUMENT)` 的边界结果；纯 Java 构造错误可抛 IllegalArgumentException，由 Prepare 边界捕获。没有 GPU 资源可释放。

## 2. 资源描述及其方法

`ResourceDescription` 精确方法：`ResourceKind getResourceKind()`、`ResourceOwnership getOwnership()`、`Set<ResourceUsage> getUsage()`、`void validateRange(ResourceRange resourceRange)`。最后一个方法只检查范围与规格，失败抛 IllegalArgumentException；不查询 Native、资产或当前帧。

`ImageResourceDescription` 构造参数及字段：

| 字段 | 类型 / 单位 / 约束 | getter |
| --- | --- | --- |
| `m_ownership` | ResourceOwnership，非空 | getOwnership |
| `m_dimension` | ImageDimension，非空；一维要求height=depth=1，二维depth=1 | getDimension |
| `m_format` | 迁移后的 `BarriEww.Core.CommandStream.CommandStreamImageFormat`，必须为有效实际格式 | getFormat |
| `m_width`,`m_height`,`m_depth` | int，texel，全部 >0 | getWidth/getHeight/getDepth |
| `m_mipmap_level_count`,`m_array_layer_count` | int，全部 >0；3D 时 layers=1 | getMipmapLevelCount/getArrayLayerCount |
| `m_sample_count` | int，能力无关语法值为 1/2/4/8；真实支持留给 Native | getSampleCount |
| `m_usage` | Set<ResourceUsage>，非空，拒绝 buffer 专用用途 | getUsage |

完整构造函数 `ImageResourceDescription(ResourceOwnership ownership, ImageDimension dimension, CommandStreamImageFormat format, int width, int height, int depth, int mipmapLevelCount, int arrayLayerCount, int sampleCount, Set<ResourceUsage> usage)`；不含dimension的便利重载固定TWO_DIMENSIONAL并要求depth=1，不能猜维度。`getResourceKind()` 常量 IMAGE。`validateRange` 要求 IMAGE_SUBRESOURCES；aspect 与格式一致；mip/layer 半开区间终点不溢出且不超过描述。规格不能因为旧 wire 只支持部分 View 而默认为全部后端可用；Native 能力拒绝须给出细因。

`BufferResourceDescription(ResourceOwnership ownership, long byteSize, long alignment, CommandStreamBufferMemoryKind memoryKind, Set<ResourceUsage> usage)`：字段 `m_ownership`、`m_byte_size`、`m_alignment`、`m_memory_kind`、`m_usage`。字节数 >0，alignment 为正的二次幂，memory kind 在自有资源上不能 NONE；借用可 NONE。getter 为 getOwnership/getByteSize/getAlignment/getMemoryKind/getUsage；getResourceKind 返回 BUFFER。`validateRange` 要求 BUFFER_BYTES 且 offset+length<=byteSize，不要求所有访问范围都满足分配 alignment；特定 descriptor/copy 对齐由对应操作另检。

`CompositeResourceDescription(ResourceKind resourceKind, ResourceOwnership ownership)`：字段 `m_resource_kind` 只能 MATERIAL/MESH，`m_ownership`；getter getResourceKind/getOwnership/getUsage（不可变空集合）。`validateRange` 始终拒绝：组合对象先展开，禁止将 MaterialHandle 直接作为 Shader image 访问。组合依赖保存在 record，不在描述重复保存。

`CanonicalResourceReference(ResourceHandle resourceHandle, ResourceRange range)`：字段 `m_resource_handle`、`m_range`；getter getResourceHandle/getRange。只接受 IMAGE/BUFFER。构造不凭空证明范围在规格内，调用方必须来自 snapshot.canonicalize；诊断构建可限制构造可见性为包内并仅让规范化入口创建。

`ResourceVersionReference(ResourceHandle resourceHandle,long descriptionRevision,long contentVersion)`：private final `m_resource_handle/m_description_revision/m_content_version`，两版本>0，完整值equality与getResourceHandle/getDescriptionRevision/getContentVersion。资产旧版本的Native retention按此精确键撤销，不能拿当前registry.latest或物理backing generation代替。Native新增同名`Native/include/BarriEww/Rendering/Resources/ResourceVersionReference.hpp`镜像，wire见09 ResourceVersion48。

## 3. 逻辑记录、身份分配和编辑事务

`LogicalResourceRecord` 字段均 immutable：`ResourceHandle m_resource_handle`、`ResourceDescription m_description`、`long m_description_revision`、`long m_content_version`、`List<ResourceHandle> m_dependency_handles`、`List<ResourceRange> m_initial_content_ranges`、`long m_provider_identifier`。revision/contentVersion/providerIdentifier 从 1 起；依赖按完整 handle 去重，不能凭名称合并；初始有效范围是 owner 提交的内容合同，不是 GPU completion 事实。getter 分别 getResourceHandle/getDescription/getDescriptionRevision/getContentVersion/getDependencyHandles/getInitialContentRanges/getProviderIdentifier。构造校验 kind 一致、范围有效、组合依赖不含自身；跨记录循环由事务提交校验。

`LogicalResourceRegistry(long registryIdentifier, int maximumResourceCount)` 仅 Core 协调线程读写发布状态。`registryIdentifier` 由 runtime/世界 owner 提供唯一正值，不用 hashCode。字段：

| 字段 | 类型 / 初值 | owner、线程、生命期 |
| --- | --- | --- |
| `m_registry_identifier` | final long / 构造值 | registry 身份，存活期间不变 |
| `m_maximum_resource_count` | final int / 构造正值 | 硬上限，不动态扩成无界 |
| `m_published_records` | Map<ResourceHandle,LogicalResourceRecord> / Map.of() | registry 拥有不可变已发布版本；单协调线程替换 |
| `m_slot_generations` | long[] / 全 0，长度 maximumResourceCount | 0 未用，首次分配变 1；Long.MAX_VALUE 槽永久隔离 |
| `m_available_slots` | ArrayDeque<Integer> / 0..limit-1 | 已发布删除槽在commit后归还；未发布新槽取消可归还，但代际永不回滚 |
| `m_revision` | long / 1 | 每个成功提交 +1，不回绕 |
| `m_open_transaction` | ResourceEditTransaction / null | 同时最多一个，禁止嵌套 |
| `m_is_closed` | boolean / false | close 后禁止创建新的快照/事务 |

方法：

- `ResourceEditTransaction beginEdit(long providerIdentifier)`：校验线程、未关闭、无现有事务；构造候选 Map（基线 O(N) 浅拷贝、record immutable）；身份allocator不参与publication事务快照。全部成功后设置 m_open_transaction。每帧建议把同 provider 多个更新合入事务；优化为持久映射不改变接口。
- `LogicalResourceSnapshot freeze(ExecutionIdentity executionIdentity)`：校验无未提交事务；捕获 m_published_records 和 m_revision，建立只读 snapshot。snapshot 自有 Java 强引用，因此逻辑槽未来复用不影响旧 snapshot；旧和新完整 handle 可同时存在于不同 snapshot。这里无 Native 分配，也不产生“已就绪”保证。
- `long getRevision()`：返回逻辑发布 revision；不得用它判断 GPU 完成。
- `ResourceDescription getDescription(ResourceHandle resourceHandle)`、`CanonicalResourceReference canonicalize(ResourceHandle resourceHandle, ResourceRange resourceRange)`：仅协调线程Prepare查询当时已发布逻辑内容，exact handle检查与snapshot对应方法相同；不提供跨线程latest读取。Prepare选择之后到最终Freeze之间若相关描述改变，最终校验必须重Prepare，不继续使用不兼容选择。
- `void close()`：协调线程幂等；撤销未提交事务、拒绝未来发布，清掉 registry 当前 map/可用队列。旧 snapshot 继续持其 immutable records；关闭不调用 Native destroy，物理 owner 由帧/资产/持久需求释放协议决定。

`ResourceEditTransaction` 字段：final `LogicalResourceRegistry m_registry`、`long m_provider_identifier`；候选 `Map<ResourceHandle,LogicalResourceRecord> m_candidate_records`；`List<ResourceHandle> m_issued_handles`和`List<ResourceHandle> m_removed_handles`初始空，记录新发身份和待提交删除；`boolean m_is_finished=false`。所有方法仅发起协调线程；registry 持事务仅至 commit/close。

- `ResourceHandle create(ResourceDescription description, List<ResourceHandle> dependencies, List<ResourceRange> initialContentRanges)`：先验证描述/依赖/预算；从registry身份allocator取槽，立即永久消耗generation checked+1（首次0到1），再构造handle/record（版本均1）入候选。身份消耗点在handle返回用户前。构造失败或事务取消可归还槽，但不得回滚generation；下次同槽必须更高generation。已发候选handle即使逃逸到用户helper也永不因未来重用重新有效。最大代际槽永久隔离。
- `void replaceDescription(ResourceHandle resourceHandle, ResourceDescription description, List<ResourceHandle> dependencies, List<ResourceRange> initialContentRanges)`：找到候选 exact handle，provider 必须相同；不允许改 kind；语义描述/依赖改变才 descriptionRevision+1；内容规格改变必须明确提交有效范围，默认空。构造完整替代 record 后替换候选。未改动字段沿旧 immutable 值。
- `void replaceContent(ResourceHandle resourceHandle, long contentVersion, List<ResourceRange> initialContentRanges)`：contentVersion 必须严格大于旧值；只替代内容版本与内容合同；不偷改描述、访问列表或任何 Native 对象。传入“有内容”只表示必须附实际 producer 交接；Native realization 复核。
- `void remove(ResourceHandle resourceHandle)`：仅本 provider；候选record删除并记录待提交删除；原published槽尚不归还。剩余 record 若仍依赖该 handle，commit 必须失败。旧 snapshot 不改写。
- `void commit()`：校验全部引用exact handle存在、无循环组合依赖、range合法和预算；构造不可变map并预留归还槽容量后，替换registry map/revision，将删除槽归还，置finished并清open_transaction。提交点前失败不改变已发布内容，但已发身份代际永不回滚；提交点后不执行可能失败工作。
- `void close()`：幂等丢弃候选、清registry open_transaction；不推进publication revision，将本事务未发布的新槽归还而保留已消耗generation。不能跨线程close掩盖违约。

## 4. Snapshot 规范化

`LogicalResourceSnapshot` 字段：final `ExecutionIdentity m_execution_identity`、`long m_registry_revision`、`Map<ResourceHandle,LogicalResourceRecord> m_records`；`boolean m_is_closed=false`（协调线程关闭；关闭前可安全发布给只读任务构造代码）。getter getExecutionIdentity/getRegistryRevision。只有协调线程负责关闭，读者生命周期由帧 owner 约束，不能并发 close/read。

精确方法与算法：

- `ResourceDescription getDescription(ResourceHandle resourceHandle)`、`long getDescriptionRevision(ResourceHandle resourceHandle)`、`long getContentVersion(ResourceHandle resourceHandle)`、`List<ResourceHandle> getDependencies(ResourceHandle resourceHandle)`、`List<ResourceRange> getInitialContentRanges(ResourceHandle resourceHandle)`：先检未关闭，再 exact key 查找；无匹配为 STALE_HANDLE；返回 immutable record 对应字段。不读 registry.latest。
- `CanonicalResourceReference canonicalize(ResourceHandle resourceHandle, ResourceRange resourceRange)`：查 record；拒绝 MATERIAL/MESH；description.validateRange；返回该原始叶子 identity+range。View 不单独分配 ResourceHandle，只作为此派生引用。两个 Material 引同一 TextureHandle 或不同 View，必然回到相同叶子；共享范围由图计算 overlap。
- `List<ResourceHandle> enumerateLeaves(ResourceHandle resourceHandle)`：显式栈深度优先展开依赖，visited exact handle 去重；IMAGE/BUFFER加入结果；遇到循环/缺失返回结构化 Prepare 失败；结果排序用 registry/slot/generation，不能用 hash iteration 顺序。复杂度 O(V+E)，按 RenderingLimits 受限。用途差异由 MaterialSelection 先筛选，本方法不猜 shader 用途。
- `void close()`：幂等标记关闭并释放帧 owner 对 snapshot 的引用；实际字段为 final 时可由外层 owner 放弃引用，不要求强制清 final map。旧 Native 表持自己的副本与 backing，不依赖 Java snapshot。

不同外部导入名映射同一宿主对象时，由外部注册系统返回同一 canonical handle；不能分别 create 两个 handle 后期望图自动知道 VkImage 相同。第一阶段不支持 arbitrary alias handle；内存别名优化另有显式分配计划，不把相同 description 当 alias。

## 5. 请求条目与上传

`ResourceRequestEntry(ResourceHandle resourceHandle, long descriptionRevision, long contentVersion, ResourceDescription description, List<ResourceRange> initialContentRanges, List<CompletionToken> producerCompletions, long externalRegistrationIdentifier)` 字段对应 `m_resource_handle/m_description_revision/m_content_version/m_description/m_initial_content_ranges/m_producer_completions/m_external_registration_identifier`；getters 为同名 get...。只允许叶子；两版本>0；externalRegistrationIdentifier 仅 BORROWED >0，其余=0。CompletionToken 必须是真实已提交 token；未提交 history 计划依赖不得放这里。

`ResourceUpload(long uploadIdentifier, ResourceHandle targetHandle, ResourceRange targetRange, ResourceUploadKind uploadKind, byte[] contentBytes, long rowPitchBytes, long imagePitchBytes, long declaredPassIdentifier)` 字段对应上述参数，包括`long m_upload_identifier/m_declared_pass_identifier`；getter getUploadIdentifier/getTargetHandle/getTargetRange/getUploadKind/getContentBytes/getRowPitchBytes/getImagePitchBytes/getDeclaredPassIdentifier。uploadIdentifier>0、单执行唯一；declaredPassIdentifier>0且必须是冻结计划中明确承担上传的producer Pass，不让writer从多个候选猜测。byte数组非空，受 batch 总上传预算。BUFFER_COPY/HOST_WRITE(buffer) pitches=0，byte长度必须与范围一致；BUFFER_IMAGE_COPY 初版一条只覆盖一个 mip、一个 layer，pitch显式以 byte表示，extent从image描述和mip推得，需覆盖完整上传范围且满足格式块约束；多 mip/layer拆条目。没有生产者、越界或不合法压缩格式在 Prepare 被拒绝。HOST_WRITE仅对已声明可映射且不存在无序在途读取的独立区间使用，不能只因 host coherent 就忽略执行同步。

`ResourceRequestBatch` 字段：final `ExecutionIdentity m_execution_identity`、`List<ResourceRequestEntry> m_entries`、`List<ResourceUpload> m_uploads`、`List<Materials.MaterialRepresentationRequest> m_material_requests`。构造 `ResourceRequestBatch(ExecutionIdentity executionIdentity, List<ResourceRequestEntry> entries, List<ResourceUpload> uploads, List<MaterialRepresentationRequest> materialRequests)`；getter getExecutionIdentity/getEntries/getUploads/getMaterialRequests。校验 handle唯一、所有上传和材质叶子都在entries中、每版本一致、长度/总bytes checked求和、所有上传已被FramePlan中的已冻结操作覆盖。构造本身不创造图 producer。

`ResourceRequestBuilder`：final `ExecutionIdentity m_execution_identity`、`RenderingLimits m_rendering_limits`；候选`m_entries`使用LinkedHashMap<ResourceHandle,ResourceRequestEntry>、`m_uploads`/`m_material_requests`使用ArrayList，初始空；`boolean m_is_finished=false`。完整构造`ResourceRequestBuilder(ExecutionIdentity executionIdentity, RenderingLimits renderingLimits)`，协调线程专用，在Prepare前即可建立，不提前冻结全图registry。

补字段`long m_next_upload_identifier=1`、`Set<Long> m_issued_upload_identifiers=空`、`Set<Long> m_sealed_upload_passes=空`。`long allocateUploadIdentifier()`在Prepare checked递增、发行本执行ID，失败/取消不退回已发ID；完整身份是execution+uploadId，不能跨执行复用旧引用。

- `void addResource(ResourceRequestEntry resourceRequest)`：收集不可变候选需求；重复handle必须所有语义相同才去重，否则报错；不允许后写覆盖前写，最终版本到finish与冻结snapshot核对。
- `void addUpload(ResourceUpload resourceUpload)`、`void addMaterial(MaterialRepresentationRequest materialRequest)`：检查预算，保存immutable值，失败不追加；upload ID必须由本builder发行且未重复，producer Pass未seal。材质selectionIdentifier同样不允许重复覆盖。
- `List<ResourceUpload> getUploadsForPass(long passIdentifier)`：协调线程Prepare只读预览，过滤declaredPassIdentifier并按uploadIdentifier稳定排序，返回List.copyOf；不暴露candidate容器。正数Pass ID，无匹配返回空，不自动生成上传。
- `void sealUploadPass(long passIdentifier)`：UploadPassHelper最后Prepare并声明所有相应写访问后调用；校验正ID后登记sealed集合，之后addUpload指向它即报UNDECLARED_ACCESS。所有其他产生上传的helper通过PreparationDependency先于UploadPass；GPU图稳定顺序仍Upload在消费者前。
- `ResourceRequestBatch finish(FramePlan framePlan, LogicalResourceSnapshot resourceSnapshot)`：验证execution相同及每个描述/内容版本与最终snapshot一致；遍历FramePlan存活访问与初始化/上传操作，确认每个叶子有请求；去掉不存活且无外部保留副作用的候选需求；验证材质只引用冻结访问允许的集合。先构造完整batch再finished=true，构造失败可关闭帧；不自动为缺失访问加Pass。FramePlan公开遍历接口归图编译章，builder消费该只读结果。整帧取消不回滚已提交的控制侧逻辑更新，只释放本执行未提交请求和租约。
- `void close()`：协调线程幂等清空候选容器并禁止后续add/finish；已返回immutable batch自行持值，不受影响。只释放Java请求数据，不移除已发布逻辑资源，不冒充取消Native提交。

## 6. Native 结果的 Java 表示

`ResolvedResourceReference(ResourceHandle resourceHandle, ResourceRange range, long backingIdentifier, long backingGeneration)`：字段 `m_resource_handle/m_range/m_backing_identifier/m_backing_generation`；全部身份正数，range合法；getResourceHandle/getRange/getBackingIdentifier/getBackingGeneration。identifier只作受检会话内对象标识，不是地址。对外不暴露 memory allocation、mapped pointer或descriptor裸地址。

`FrameResourceView` 字段：final `ExecutionIdentity m_execution_identity`、`long m_frame_table_identifier`、`Map<ResourceHandle,List<ResolvedResourceReference>> m_resources`、`Map<Long,Materials.ResolvedMaterial> m_materials`、`NativeRenderingRuntime m_runtime`；`boolean m_is_closed=false`。构造包内，由 `BarriEww.Core.Interoperability.NativeRenderingRuntime.realizeFrame(FramePlan, ResourceRequestBatch)` 解码成功结果后调用；getter getExecutionIdentity/getFrameTableIdentifier。runtime强引用防库先卸载，token>0且与runtime设备代际匹配。

- `ResolvedResourceReference resolve(ResourceHandle resourceHandle, ResourceRange resourceRange)`：查本表身份及包含范围；找不到为UNDECLARED_ACCESS，不回查registry或native latest；只读、无FFM。
- `ResolvedMaterial getResolvedMaterial(long selectionIdentifier)`：必须同帧已解析selection；缺失为INVALID_ARGUMENT；只读。
- `int getMaterialBindingIndex(long selectionIdentifier)`：查同帧ResolvedMaterial的显式dense index，范围为0..materialCount-1且不超过绑定/参数表capacity；不得把long selectionIdentifier窄化或截断为int。此index只在本执行有效，返回值由Native结果逐项校验；shader参数不得把它存成长期资产标识。
- `void close()`：runtime所属协调线程，幂等释放Java owner token；由runtime同步Native releaseFrame，Native异步执行/缓存仍各持表lease。close后不能enqueue新任务，已接受任务继续合法。失败消费状态按09规定，不盲目重试opaque token；runtime最终drain兜底回收。

Native `FrameResourceTable`、租约和bindings/pipeline实体归07；这里只读取并校验结果。Native复制Java输入完成后，输入Arena可以关闭；FrameResourceView拥有的Java值均为独立副本。

## 7. 既有代码适配与逐条验收

修改清单：迁移后的 `Core/src/main/java/BarriEww/Core/CommandStream/CommandStream{Buffer,Image,ImageView}HandleTableWriter.java` 继续输出既有固定表；新增mapper在新协议边界将本次logical handle转换为局部slot，不改wire字段。旧Writer注释的“compile-time唯一”“imported已经绑定”按真实实现更新；新registry不能继承旧slot身份。Native旧表改造详07，不在本章重复分配逻辑。

新增测试根 `Core/src/test/java/BarriEww/Core/Rendering/Resources/`，分别新增 `ResourceDescriptionTests.java`、`LogicalResourceRegistryTests.java`、`LogicalResourceSnapshotTests.java`、`ResourceRequestBatchTests.java`、`FrameResourceViewTests.java`：

1. 创建/删除/槽复用：旧snapshot解析旧代，新snapshot拒绝旧handle；generation最大值隔离，不回绕。
2. 事务中途分配/验证失败：published map和publication revision不变；已发身份generation继续消耗。捕获取消事务返回的handle，再同槽create，旧候选handle永不复活；重复close幂等。
3. 两Material共享Texture及不同View：canonical handle相同，交叠range图侧可辨认；组合循环和悬空依赖拒绝。
4. provider不匹配、类型改变、越界/溢出、超容量：失败定位到handle与操作；没有部分发布。
5. snapshot初始内容范围不能代替Native producer；伪造或未满足token在realize拒绝/依赖接续，不默认为ready。
6. upload bytes/selection/版本不一致拒绝；新未声明访问不得被builder自动补入图。
7. Java wrapper关闭后，fake runtime证明本方lease只释放一次；已接受Native execution拥有独立lease。FFM集成使用真实Native计数验证。
8. 所有新增类型以构造/值相等/防御复制测试覆盖；不得用只测getter返回同字段的测试充数。


## Complete new-file manifest

```text
Core/src/main/java/BarriEww/Core/Rendering/Resources/ResourceOwnership.java
Core/src/main/java/BarriEww/Core/Rendering/Resources/ResourceUsage.java
Core/src/main/java/BarriEww/Core/Rendering/Resources/ImageDimension.java
Core/src/main/java/BarriEww/Core/Rendering/Resources/ResourceDescription.java
Core/src/main/java/BarriEww/Core/Rendering/Resources/ImageResourceDescription.java
Core/src/main/java/BarriEww/Core/Rendering/Resources/BufferResourceDescription.java
Core/src/main/java/BarriEww/Core/Rendering/Resources/CompositeResourceDescription.java
Core/src/main/java/BarriEww/Core/Rendering/Resources/CanonicalResourceReference.java
Core/src/main/java/BarriEww/Core/Rendering/Resources/ResourceVersionReference.java
Core/src/main/java/BarriEww/Core/Rendering/Resources/LogicalResourceRecord.java
Core/src/main/java/BarriEww/Core/Rendering/Resources/LogicalResourceRegistry.java
Core/src/main/java/BarriEww/Core/Rendering/Resources/ResourceEditTransaction.java
Core/src/main/java/BarriEww/Core/Rendering/Resources/LogicalResourceSnapshot.java
Core/src/main/java/BarriEww/Core/Rendering/Resources/ResourceRequestEntry.java
Core/src/main/java/BarriEww/Core/Rendering/Resources/ResourceUploadKind.java
Core/src/main/java/BarriEww/Core/Rendering/Resources/ResourceUpload.java
Core/src/main/java/BarriEww/Core/Rendering/Resources/ResourceRequestBatch.java
Core/src/main/java/BarriEww/Core/Rendering/Resources/FrameResourceView.java
Core/src/main/java/BarriEww/Core/Rendering/Resources/ResolvedResourceReference.java
Core/src/main/java/BarriEww/Core/Rendering/Resources/ResourceRequestBuilder.java
```
