# 01 · 图模型、资源范围与冻结协议

> 待实施规格，Java25；只修改计划文档。[共享契约](../SharedContracts.md)固定跨模块名字。[设计思路](../DesignRationale/01GraphAndPhases.md)说明取舍。本文是 Foundation.ResourceRange 以及 Graph 定义类型的权威，不另造物理资源 registry。

## 1. 文件约定与通用值对象规则

本文每个列出的类型都新增为独立同名 `.java` 文件。完整主代码根为 `Core/src/main/java/BarriEww/Core/Rendering/`；测试根为 `Core/src/test/java/BarriEww/Core/Rendering/`。下文使用“根 + Foundation/ResourceRange.java”等路径时指这个完整根，不是其他模块。类型所在包严格与路径对应。

所有不可变值对象的共同、可执行规则：构造时检查全部必填引用，防御复制数组与集合；`List.copyOf`拒绝null元素；Set复制为私有EnumSet且只返回不可变视图。字段初值来自同名构造参数，无二次赋值。唯一写者是构造线程；安全发布后任意CPU线程可读；没有GPU对象所有权。getter O(1)，返回数组时O(n)复制。对身份/范围值对象实现精确字段equals/hashCode；不以hash相等代替内容比较。构造参数错误抛IllegalArgumentException/NullPointerException；用户图校验入口捕获并包装GraphValidationException，正常取消不靠异常循环。下表“getter”均为public且无参数；未列setter表示不可变，不得另加可变捷径。

自有类/包PascalCase、全部字段包括static常量为m_small_snake、方法和参数完整camelCase。禁止使用record以免隐式字段/方法破坏规则。所有外部输入先按RenderingLimits计数/字节预算验证再复制。

## 2. Foundation.ResourceRange（图/资源/执行共用）

### 2.1 文件与枚举

- `Core/src/main/java/BarriEww/Core/Rendering/Foundation/ResourceRangeKind.java`：enum，`BUFFER_BYTES(1)`、`IMAGE_SUBRESOURCES(2)`，字段`private final int m_code`；构造枚举常量初始化；`public int getCode()`，`public static ResourceRangeKind fromCode(int code)`逐项switch，未知值失败。数字是新逻辑编码，不能复用旧BECS保留字段。
- `Core/src/main/java/BarriEww/Core/Rendering/Foundation/ImageAspect.java`：enum，`COLOR(1)`、`DEPTH(2)`、`STENCIL(4)`；字段`private final int m_bit_mask`；`public int getBitMask()`。format与aspect兼容性由ImageResourceDescription校验，不由枚举猜测。
- `Core/src/main/java/BarriEww/Core/Rendering/Foundation/ResourceRange.java`：final值对象，以下字段全部private final。

| 字段类型/名称 | 初值与单位 | getter |
| --- | --- | --- |
| ResourceRangeKind m_range_kind | 工厂指定 | getRangeKind():ResourceRangeKind |
| long m_byte_offset | BUFFER非负字节偏移；IMAGE=0 | getByteOffset():long |
| long m_byte_length | BUFFER正字节长度；IMAGE=0 | getByteLength():long |
| int m_aspect_mask | IMAGE非空1/2/4并集；BUFFER=0 | getAspectMask():int |
| int m_base_mipmap_level | IMAGE非负；BUFFER=0 | getBaseMipmapLevel():int |
| int m_mipmap_level_count | IMAGE正数；BUFFER=0 | getMipmapLevelCount():int |
| int m_base_array_layer | IMAGE非负；BUFFER=0 | getBaseArrayLayer():int |
| int m_array_layer_count | IMAGE正数；BUFFER=0 | getArrayLayerCount():int |

私有构造器`ResourceRange(ResourceRangeKind rangeKind, long byteOffset, long byteLength, int aspectMask, int baseMipmapLevel, int mipmapLevelCount, int baseArrayLayer, int arrayLayerCount)`只由校验工厂调用。错kind的getter抛IllegalStateException，序列化必须先switch kind；不能读取未用零字段冒充有效范围。

### 2.2 完整方法与算法

```java
public static ResourceRange forBuffer(long byteOffset, long byteLength);
public static ResourceRange forImage(Set<ImageAspect> aspects,
    int baseMipmapLevel, int mipmapLevelCount, int baseArrayLayer, int arrayLayerCount);
public Set<ImageAspect> getAspects();
public boolean overlaps(ResourceRange otherRange);
public boolean contains(ResourceRange otherRange);
public Optional<ResourceRange> intersection(ResourceRange otherRange);
public List<ResourceRange> subtract(ResourceRange otherRange);
public boolean equals(Object otherObject);
public int hashCode();
public String toString();
```

工厂验证偏移>=0、长度/count>0；`Math.addExact`计算末端，image int末端不得超过Integer.MAX_VALUE；BUFFER末端不得超过Long.MAX_VALUE。范围一律半开。image无像素rect：aspect×mip×layer表示实际image子资源；atlas rect作为Drawer元数据，不能虚构独立layout。

`overlaps`：kind必须相同，否则false；BUFFER为`a.start < b.end && b.start < a.end`；IMAGE须aspect交集非空且两个维度区间均重叠。`contains`检查同kind、aspect超集及所有端点包含。两方法O(1)，不分配。

`intersection`：不相交返回Optional.empty；相交返回各维max(start)/min(end)及aspect交集的新值，O(1)。`subtract`：不相交返回只含this的不可变列表；BUFFER相交最多返回左/右2段；IMAGE先输出未相交aspect的完整this矩形，再在相交aspect上输出mip前带、mip后带、中间mip的layer前带、layer后带，最多5块，删去空块。结果两两不交、均包含于this，且`result ∪ intersection = this`。禁止按简单包围盒合并带洞区域。

范围本身只验证算术；`LogicalResourceSnapshot.canonicalize(handle, range)`检查真实capacity、kind和别名到叶子的变换。Material/Mesh不能以范围假装图叶子。

测试文件`.../Foundation/ResourceRangeTests.java`：边界相接不重叠；Long/int溢出；空aspect；buffer左右切分；深度+模板分离；image五块差集；随机小网格逐元素枚举验证交/差/包含与无洞。为真实范围代数写测试，不只重复实现分支。

## 3. Graph 基础枚举与异常

除标明复用Foundation.AccessMode的一行外，以下各为独立文件，完整路径是主代码根加`Graph/<Type>.java`。枚举无实例可变字段，不使用ordinal做跨界编码；当前只是Java语义，新协议编码由ForeignFunction章节显式映射。

| 类型 | 全部值 | 精确语义/方法 |
| --- | --- | --- |
| Foundation.AccessMode（00定义，非本章新增） | READ, WRITE, READ_WRITE | 本章按显式switch判断，使用00的完整方法契约 |
| ResourceReferenceKind | LEAF, RESOURCE_COLLECTION | 直接逻辑叶子或符号集合 |
| InitializationAction | NONE, CLEAR, DISCARD | Pass开始前对声明范围无动作、明确初始化、丢弃旧内容；不是GPU完成状态 |
| WriteCoverage | FULL_RANGE, PRESERVE_UNWRITTEN, NO_DEFINED_CONTENT | 全范围确定写；未写部分需旧值；不能证明内容有效 |
| ResourceStorePolicy | STORE, DISCARD | Pass结束后结果保留或不可再读 |
| AttachmentLoadPolicy | LOAD, CLEAR, DISCARD | LOAD要求进入时有效，CLEAR生成范围内全定义内容 |
| PassExecutionDomain | GRAPHICS, COMPUTE, TRANSFER | 逻辑工作类型；基线均映射到具备能力的graphics queue |
| PassSideEffect | NONE, EXTERNAL_EFFECT | EXTERNAL_EFFECT直接成为活图根；不可藏在helper副作用中 |
| GraphOutputKind | PRESENTATION, PERSISTENT, READBACK, EXTERNAL_EXPORT | 可见效果根与最终交接类型；GUI/swapchain不作为世界图输出资源创建 |

`Core/src/main/java/BarriEww/Core/Rendering/Graph/GraphValidationException.java`：final extends Foundation.RenderingOperationException；无新增字段，复用父类的`private final RenderingFailure m_failure`及`public RenderingFailure getFailure()`。构造`public GraphValidationException(RenderingFailure failure)`调用super(failure)，父类验证非空并设置detail/cause。不跨native边界，错误创建在协调/编译慢路径。失败字段必须带execution/pass/resource及具体range来源，不能只有“invalid graph”。

## 4. 引用、集合与访问值对象

### 4.1 ResourceReference.java

完整路径`Core/src/main/java/BarriEww/Core/Rendering/Graph/ResourceReference.java`，final；表示声明来源而非物理句柄。

| 字段 | 初值/约束 | getter |
| --- | --- | --- |
| ResourceReferenceKind m_reference_kind | 工厂指定 | getReferenceKind():ResourceReferenceKind |
| ResourceHandle m_resource_handle | LEAF非空，collection为null | getResourceHandle():ResourceHandle（错kind失败） |
| ResourceRange m_resource_range | LEAF非空，collection为null | getRange():ResourceRange（错kind失败） |
| long m_resource_node_identifier | collection正数，leaf=0 | getResourceNodeIdentifier():long（错kind失败） |
| List<String> m_member_keys | collection空=所有成员；非空为去重稳定key；leaf空 | getMemberKeys():List<String> |

工厂：`public static ResourceReference forLeaf(ResourceHandle resourceHandle, ResourceRange resourceRange)`；`public static ResourceReference forCollection(long resourceNodeIdentifier, List<String> memberKeys)`。key非空字符串、UTF-8长度受预算；重复key拒绝而非悄悄合并。collection不接受“当前长度”缓存；Freeze后才能展开。相等性逐字段；不存裸image/descriptor index。

### 4.2 ResourceMember.java 与 ResourceNode.java

`Core/src/main/java/BarriEww/Core/Rendering/Graph/ResourceMember.java`：final。

- 字段：`String m_member_key`（非空稳定light/view等key）、`ResourceHandle m_resource_handle`（非空IMAGE/BUFFER）、`ResourceRange m_resource_range`（非空）、`byte[] m_metadata_bytes`（构造复制，空数组合法）、`int m_metadata_schema_version`（>=1）。
- 构造：`public ResourceMember(String memberKey, ResourceHandle resourceHandle, ResourceRange resourceRange, byte[] metadataBytes, int metadataSchemaVersion)`。
- getter逐项：`getMemberKey():String`、`getResourceHandle():ResourceHandle`、`getRange():ResourceRange`、`getMetadataBytes():byte[]`（复制）、`getMetadataSchemaVersion():int`。
- metadata保存viewport/cascade等用户数据，不能携带未声明GPU资源。具体schema由Drawer配置解析；变化与成员映射在同次Freeze发布。列表index不是稳定身份。

`Core/src/main/java/BarriEww/Core/Rendering/Graph/ResourceNode.java`：final。

- 字段：`long m_resource_node_identifier`、`long m_provider_pass_identifier`（0仅定义态固定集合、helper不得编辑）、`long m_definition_revision`（>=1）、`List<ResourceMember> m_members`。
- 构造：`public ResourceNode(long resourceNodeIdentifier, long providerPassIdentifier, long definitionRevision, List<ResourceMember> members)`，检查稳定key唯一、handle/range非空和计数预算在transaction入口完成。
- getter：`getResourceNodeIdentifier():long`、`getProviderPassIdentifier():long`、`getDefinitionRevision():long`、`getMembers():List<ResourceMember>`。
- `public Optional<ResourceMember> findMember(String memberKey)`基线线性查找O(n)，无额外hash缓存；freeze建立本执行index再批量展开。
- `public ResourceNode withMembers(List<ResourceMember> members, long issuedRevision) throws GraphValidationException`只给transaction调用：内容完全相同返回this，否则使用GraphIdentityAllocator已发出的issuedRevision构造新对象，须大于旧revision；ID/修订分配器溢出抛GraphValidationException包装BUDGET_EXCEEDED，不回绕。调用方先完成权限和预算验证。

ResourceNode是逻辑定义快照，不拥有资源backing；其成员减少只撤销未来需求，不销毁旧帧纹理。dirty入口就是transaction比较旧/新revision；不需强迫用户维护多个bool。

### 4.3 ResourceAccess.java

完整路径`Core/src/main/java/BarriEww/Core/Rendering/Graph/ResourceAccess.java`。

```java
public ResourceAccess(ResourceReference resourceReference, AccessMode accessMode,
    ResourceUsage usage, InitializationAction initializationAction,
    WriteCoverage writeCoverage, ResourceStorePolicy storePolicy, String sourceDescription);
```

字段均private final，对应为`m_resource_reference`、`m_access_mode`、`m_usage`（Resources.ResourceUsage）、`m_initialization_action`、`m_write_coverage`、`m_store_policy`、`m_source_description`。getter分别`getResourceReference/getAccessMode/getUsage/getInitializationAction/getWriteCoverage/getStorePolicy/getSourceDescription`，返回对应构造类型。sourceDescription用于标记Material selection/对象/图插槽来源，不能为空。

READ只接受NONE、NO_DEFINED_CONTENT、STORE（后两项对只读不产生效果）。WRITE/READ_WRITE必须明确coverage。DISCARD不能与PRESERVE_UNWRITTEN同时声明，因为丢弃旧内容后不能保证保留未写部分。READ_WRITE不能同时CLEAR/DISCARD，因为该条声明要求先读旧内容；需要先clear再storage处理的任务拆为两个可分析Pass。`PRESERVE_UNWRITTEN`会产生隐含旧内容依赖，即使调用者写的是WRITE；否则partial raster会把未写像素误当初始化。

一条访问只含一种usage；同一Pass同range的多个usage在编译器合并为read/write usage集合，不能保留最后一项而丢其他阶段。默认graphics sampled+attachment write feedback loop拒绝；ReadWrite不是后端能力授权。

读/写列表的语义：纯READ仅进readResources，纯WRITE仅进writeResources；READ_WRITE在两列表中引用同一个ResourceAccess实例或等价值。Freeze去重，不制造两个逻辑资源。编辑器addAccess负责该规则，不让用户手工保持两套状态。

## 5. 附件与输出

以下路径均为`Core/src/main/java/BarriEww/Core/Rendering/Graph/<Type>.java`。

### 5.1 RenderArea.java / AttachmentConfiguration.java

`RenderArea`字段`int m_offset_x/m_offset_y/m_width/m_height`；构造`RenderArea(int offsetX,int offsetY,int width,int height)`检查非负offset、正extent与addExact；getOffsetX/getOffsetY/getWidth/getHeight返回int。无GPU所有权。

`AttachmentConfiguration`表示一个attachment slot：

| 字段 | 初值/约束 | getter |
| --- | --- | --- |
| int m_color_attachment_slot | 颜色>=0，深度模板=-1 | getColorAttachmentSlot():int |
| ResourceReference m_resource_reference | 只允许单leaf，不允许整个集合隐式变MRT | getResourceReference():ResourceReference |
| AttachmentLoadPolicy m_load_policy | 构造值 | getLoadPolicy():AttachmentLoadPolicy |
| ResourceStorePolicy m_store_policy | 构造值 | getStorePolicy():ResourceStorePolicy |
| double[] m_clear_values | 颜色4项或深度模板2项，有限值；不用clear时空 | getClearValues():double[]（复制） |
| WriteCoverage m_draw_write_coverage | raster通常PRESERVE_UNWRITTEN；全覆盖须有明确drawer保证 | getDrawWriteCoverage():WriteCoverage |
| boolean m_is_read_only | 仅深度/模板附件允许true；颜色必须false | isReadOnly():boolean |

构造`public AttachmentConfiguration(int colorAttachmentSlot, ResourceReference resourceReference, AttachmentLoadPolicy loadPolicy, ResourceStorePolicy storePolicy, double[] clearValues, WriteCoverage drawWriteCoverage, boolean isReadOnly)`。深度clear在[0,1]，stencil是可精确表示的非负uint值且不超对应format位宽；颜色finite。slot重复、format/aspect、mip尺寸、sample兼容性在Freeze结合description校验。只读深度/模板要求LOAD、STORE、空clearValues和NO_DEFINED_CONTENT，pipeline depth/stencil write均关闭；它生成READ而不是伪造READ_WRITE。一个bool应用于该range全部aspect，初版不提供深度与模板不同读写策略。

### 5.2 PassAttachmentConfiguration.java

字段`List<AttachmentConfiguration> m_color_attachments`、`AttachmentConfiguration m_depth_stencil_attachment`（可null）、`RenderArea m_render_area`（无附件时null）；构造`public PassAttachmentConfiguration(List<AttachmentConfiguration> colorAttachments, AttachmentConfiguration depthStencilAttachment, RenderArea renderArea)`；getter `getColorAttachments():List<AttachmentConfiguration>`、`getDepthStencilAttachment():Optional<AttachmentConfiguration>`、`getRenderArea():Optional<RenderArea>`。

基线颜色slot连续0..n-1；每附件单mip、单layer（array能力增量前明确拒绝多layer），samples相同；renderArea在对应mip extent内。CLEAR只允许覆盖本次被声明有效的整个子资源：第一版要求renderArea等于完整mip extent。atlas首帧在同一scope完整clear后多viewport绘制；局部缓存更新走LOAD并要求原完整内容有效，不虚构rect子资源状态。无附件值使用empty列表/null/null。

### 5.3 PreparedRenderingScope.java

完整路径`Core/src/main/java/BarriEww/Core/Rendering/Graph/PreparedRenderingScope.java`，final不可变。字段private final `long m_scope_identifier`、`PassAttachmentConfiguration m_attachment_configuration`；构造`public PreparedRenderingScope(long scopeIdentifier, PassAttachmentConfiguration attachmentConfiguration)`要求ID>0且配置至少一个附件。getter `getScopeIdentifier():long`、`getAttachmentConfiguration():PassAttachmentConfiguration`。不拥有command buffer或GPU对象，仅描述本执行允许的一个完整rendering scope。

一个Pass可以有多个scope。动态阴影在同一Shadow Pass下每个light view登记独立depth scope；不能把多盏灯当作一个scope里多个depth attachment。GBuffer默认只有一个scope，ID取passIdentifier。首版同Pass不同scope的附件canonical范围必须两两不重叠，即使相同只读范围也保守拒绝；独立image/mip/layer合法。重复附件拆多个primary并LOAD续写属于后续内部scope序列扩展，需新增冻结内部顺序/初始化合同，当前明确拒绝，不让Worker自由决定clear几次。

PreparedPass.getRenderingScopes是完整冻结权威；RenderingDescription.getAttachmentConfiguration仅保留默认scope模板。task的renderingScopeIdentifier必须精确匹配PreparedRenderingScope，scope内附件格式、范围、load/store/readOnly、clear值和renderArea都逐项匹配。无附件compute/transfer任务scopeIdentifier=0。

### 5.4 GraphOutputDeclaration.java

字段`String m_output_name`、`ResourceReference m_resource_reference`（单leaf）、`GraphOutputKind m_output_kind`、`ResourceUsage m_final_usage`；构造`public GraphOutputDeclaration(String outputName, ResourceReference resourceReference, GraphOutputKind outputKind, ResourceUsage finalUsage)`；getter `getOutputName/getResourceReference/getOutputKind/getFinalUsage`。

输出声明是执行末尾消费的范围：将最后生产其内容的Pass作为活根，要求内容完整。PERSISTENT用于history写，即使本帧无人读也保留。PRESENTATION只交世界GraphOutput，不把GUI/swapchain放入图；实际格式/状态/lease由资源和presentation章节交接。多个output可引用同一leaf；相反的出口usage要求拒绝，不能同时承诺不兼容最终状态。

第一版READBACK输出要求finalUsage=HOST_READ、canonical叶子为支持host映射的BUFFER，Freeze结合BufferResourceDescription验证；图像读回通过明确TRANSFER Pass先复制到该buffer，不能让Realize发现READBACK标记后偷偷增加copy。HOST_READ出口只是内容和可见性需求，实际CPU读取仍须等待Native确认完成并处理非coherent invalidate。

## 6. Pass、图定义与排序

### 6.1 HelperReference.java / RenderingDescription.java

`Core/src/main/java/BarriEww/Core/Rendering/Graph/HelperReference.java`：字段`String m_type_identifier`（反向域名式稳定字符串不要求是包）、`long m_implementation_revision`>=1、`int m_configuration_schema_version`>=1、`byte[] m_configuration_bytes`（复制）；构造按该顺序；getter `getTypeIdentifier():String`、`getImplementationRevision():long`、`getConfigurationSchemaVersion():int`、`getConfigurationBytes():byte[]`。纯图数据保存这个引用，不序列化Java闭包或物理句柄。

`Core/src/main/java/BarriEww/Core/Rendering/Graph/RenderingDescription.java`：字段`List<ResourceAccess> m_read_resources/m_write_resources`、`HelperReference m_execution_helper`、`PassAttachmentConfiguration m_attachment_configuration`。构造`public RenderingDescription(List<ResourceAccess> readResources,List<ResourceAccess> writeResources,HelperReference executionHelper,PassAttachmentConfiguration attachmentConfiguration)`；getter `getReadResources/getWriteResources/getExecutionHelper/getAttachmentConfiguration`返回对应类型。读取、写入和执行引用在同一级，不把资源藏进helper。构造验证列表所属模式；扩展prepare后也使用同一类型。

### 6.2 RenderPassNode.java

字段：`long m_pass_identifier`>=1、`String m_name`非空、`RenderingDescription m_rendering_description`、`PassExecutionDomain m_execution_domain`、`PassSideEffect m_side_effect`。构造`public RenderPassNode(long passIdentifier,String name,RenderingDescription renderingDescription,PassExecutionDomain executionDomain,PassSideEffect sideEffect)`；getter `getPassIdentifier/getName/getRenderingDescription/getExecutionDomain/getSideEffect`。该类型immutable；定义列表位置即稳定默认顺序，名称不作为身份。

### 6.3 两种关系各一文件

`PreparationDependency.java`字段`long m_before_pass_identifier/m_after_pass_identifier`；`PassOrderConstraint.java`同字段。两者分别构造`(long beforePassIdentifier,long afterPassIdentifier)`，getter `getBeforePassIdentifier/getAfterPassIdentifier`。身份正数且不相等。

PreparationDependency只决定Core串行Prepare顺序，例如消费者Drawer配置需要provider元数据。它不产生GPU同步边。PassOrderConstraint只决定GPU活Pass顺序，不自动成为保活数据边；需要不可裁剪副作用时使用EXTERNAL_EFFECT。两种关系都须引用存在Pass，独立检测环。

### 6.4 GraphDefinition.java

字段private final：`long m_graph_identifier/m_definition_revision`（>=1）、`List<RenderPassNode> m_pass_nodes`、`List<ResourceNode> m_resource_nodes`、`List<PreparationDependency> m_preparation_dependencies`、`List<PassOrderConstraint> m_order_constraints`、`List<GraphOutputDeclaration> m_output_declarations`、`long m_upload_pass_identifier`（0表示此图不接受上传，>0指定显式upload producer）。

构造`public GraphDefinition(long graphIdentifier,long definitionRevision,List<RenderPassNode> passNodes,List<ResourceNode> resourceNodes,List<PreparationDependency> preparationDependencies,List<PassOrderConstraint> orderConstraints,List<GraphOutputDeclaration> outputDeclarations,long uploadPassIdentifier)`；getGraphIdentifier/getDefinitionRevision/getUploadPassIdentifier返回long，其余getPassNodes/getResourceNodes/getPreparationDependencies/getOrderConstraints/getOutputDeclarations返回对应List。

构造检查所有ID唯一、provider存在或0、所有关系端点存在、输出名唯一；uploadPassIdentifier>0时必须指向定义序首个Pass且其domain=TRANSFER。此Pass在GPU值扫描中先于所有消费者，但CPU Prepare关系必须让其在全部其他helper完成之后汇总请求；03独立校验该顺序合同。结构变更由控制侧构造新GraphDefinition及新revision后在执行边界替换。第一条基线不在正在Prepare的候选里动态加Pass；阴影动态数组由已有Pass的ResourceNode/Drawer列表表达。以后运行时节点展开须先形成新的Definition候选，再执行同一完整协议。

## 7. PreparedPass、冻结结果与编辑事务

### 7.1 PreparedPass.java

完整路径`Core/src/main/java/BarriEww/Core/Rendering/Graph/PreparedPass.java`。

字段：`long m_pass_identifier`、`long m_transaction_identifier`（协调器私有执行事务>=1）、`boolean m_is_enabled`、`RenderingDescription m_rendering_description`、`MaterialSelectionSnapshot m_material_selection_snapshot`（Materials定义，同execution）、`List<PreparedDrawerConfiguration> m_drawer_configurations`（Extensions定义）、`long m_estimated_task_count`（>=0，估算不是硬上限）、`List<GraphOutputDeclaration> m_output_declarations`（本Pass动态输出，初始可空）、`List<PreparedRenderingScope> m_rendering_scopes`（本Pass全部独立scope，初始可空）。所有构造参数初始化，私有/包级构造由editor.finish调用。

包内构造完整签名：`PreparedPass(long passIdentifier, long transactionIdentifier, boolean isEnabled, RenderingDescription renderingDescription, MaterialSelectionSnapshot materialSelectionSnapshot, List<PreparedDrawerConfiguration> drawerConfigurations, long estimatedTaskCount, List<GraphOutputDeclaration> outputDeclarations, List<PreparedRenderingScope> renderingScopes)`。动态输出与scope列表在构造中再次复制，不能指向editor的ArrayList。

完整getter：`getPassIdentifier():long`、`getTransactionIdentifier():long`、`isEnabled():boolean`、`getRenderingDescription():RenderingDescription`、`getMaterialSelectionSnapshot():MaterialSelectionSnapshot`、`getDrawerConfigurations():List<PreparedDrawerConfiguration>`、`getEstimatedTaskCount():long`、`getOutputDeclarations():List<GraphOutputDeclaration>`、`getRenderingScopes():List<PreparedRenderingScope>`。

材质selection持完整MaterialSnapshot/Shader选择及访问声明，不能BuildTasks取latest。Drawer config由可信扩展提供immutable实现，必须通过registry schema与`validateImmutableSnapshot`；具体配置均防御复制。PreparedPass不是GPU lease owner，不关闭共享MaterialSnapshot；执行级owner统一保活/归还。

### 7.2 FrozenGraph.java

完整路径`Core/src/main/java/BarriEww/Core/Rendering/Graph/FrozenGraph.java`。

字段private final：`ExecutionIdentity m_execution_identity`、`GraphDefinition m_graph_definition`、`List<PreparedPass> m_prepared_passes`（定义顺序）、`List<ResourceNode> m_resource_nodes`（本执行完成provider后的成员与metadata）、`LogicalResourceSnapshot m_resource_snapshot`、`long m_frozen_revision`（事务修订>=1）。构造为package-private，只有GraphPreparationTransaction.freeze允许创建。

完整签名：`FrozenGraph(ExecutionIdentity executionIdentity, GraphDefinition graphDefinition, List<PreparedPass> preparedPasses, List<ResourceNode> resourceNodes, LogicalResourceSnapshot resourceSnapshot, long frozenRevision)`。快照必须同execution；它只借用snapshot，不实现AutoCloseable。

getter `getExecutionIdentity/getGraphDefinition/getPreparedPasses/getResourceNodes/getResourceSnapshot/getFrozenRevision`返回对应类型。FrozenGraph固定资源描述/成员/访问/材质选择/Drawer配置，不含物理地址。snapshot属于本执行选定logical/initial-content合同，实际producer readiness必须继续由request batch/leases进入Native。

### 7.3 RenderingDescriptionEditor.java

完整路径`Core/src/main/java/BarriEww/Core/Rendering/Graph/RenderingDescriptionEditor.java`。唯一写者为Core协调线程；每Pass一次Prepare期间有效，finish/rollback后全部mutator失败。字段：

| 字段 | 初值/作用/生命周期 |
| --- | --- |
| GraphPreparationTransaction m_transaction | 借用当前事务，不跨执行 |
| RenderPassNode m_pass_node | 借用固定定义 |
| ArrayList<ResourceAccess> m_read_resources/m_write_resources | 复制定义模板；只在本Prepare可变 |
| PassAttachmentConfiguration m_attachment_configuration | 模板附件；set后替换候选 |
| ArrayList<GraphOutputDeclaration> m_output_declarations | 初始空，保存本Pass动态history/export声明 |
| LinkedHashMap<Long,PreparedRenderingScope> m_rendering_scopes | 模板有附件时先放默认scope(passIdentifier)，否则空；随后可新增独立scope |
| boolean m_is_finished | false；finish成功后true |
| PreparedPass m_result | null；finish成功发布唯一结果 |

包内构造`RenderingDescriptionEditor(GraphPreparationTransaction transaction, RenderPassNode passNode)`复制模板列表并检查transaction当前owner/open状态。包内`PreparedPass getFinishedResult()`要求finished且result非空，仅供协调器通过transaction验证返回对象身份；不对用户提供再次finish或替换结果方法。

```java
public void addAccess(ResourceAccess resourceAccess) throws GraphValidationException;
public void clearAccesses() throws GraphValidationException;
public void addOutputDeclaration(GraphOutputDeclaration outputDeclaration)
    throws GraphValidationException;
public void setAttachments(PassAttachmentConfiguration attachmentConfiguration)
    throws GraphValidationException;
public long addRenderingScope(PassAttachmentConfiguration attachmentConfiguration)
    throws GraphValidationException;
public void replaceResourceMembers(long resourceNodeIdentifier, List<ResourceMember> members)
    throws GraphValidationException;
public ResourceNode readResourceNode(long resourceNodeIdentifier) throws GraphValidationException;
public PreparedPass finish(boolean isEnabled,
    MaterialSelectionSnapshot materialSelectionSnapshot,
    List<PreparedDrawerConfiguration> drawerConfigurations, long estimatedTaskCount)
    throws GraphValidationException;
```

所有方法先`transaction.assertOwnerAndOpen(passIdentifier)`；不能由Worker调用。addAccess按mode加入对应列表（READ_WRITE同一对象两边）；检查计数累加溢出，失败不修改。addOutputDeclaration检查名称与本编辑器重复、资源范围及预算，候选保存；最终Freeze将所有Pass动态输出和Definition固定输出合并，重复名拒绝。PERSISTENT历史写必须在这里声明，不能依赖静态GraphDefinition预知每帧写槽。clearAccesses仅清本Pass手写列表，不删除资源节点或scope。setAttachments替换默认scope配置：非空附件以当前passIdentifier覆盖默认scope，空附件移除默认scope；不改变已add的自定义scope。addRenderingScope要求非空配置、当前计数小于getMaximumTaskCount()，先完成复制/预算检查、再向transaction领取新scopeIdentifier、一次put成功后返回ID。失败不会发布半scope，已发行ID不回退。finish才统一生成全部scope附件访问，防止多次set遗留旧访问。replaceResourceMembers只允许该node.provider==当前pass；先完整校验/复制新集合，成功后替换事务map，失败保留旧候选。readResourceNode返回当前immutable node：若依赖provider结果，定义必须有PreparationDependency；否则消费整个collection用符号引用即可，无需取当前长度。

finish顺序：验证enabled规则→复制material/config→验证schema/不可变性→将materialSelectionSnapshot.getAccessDeclarations逐项并入→从全部rendering scopes附件生成规范访问→校验列表与预算→构造PreparedPass→登记transaction唯一结果→置finished。同Pass各scope范围不重叠检查最终以snapshot canonicalize后再验证，不能仅比较原始ref。每一步失败均不登记结果；当前事务随后整体abort，不允许半成品被Freeze。disabled只允许无副作用且输出不依赖其写入，完整检查在compiler；disabled配置不生成任务。

附件生成：只读depth/stencil为READ、NONE、NO_DEFINED_CONTENT、STORE；其他LOAD为READ_WRITE、NONE、PRESERVE_UNWRITTEN；CLEAR为WRITE、CLEAR、FULL_RANGE；DISCARD为WRITE、DISCARD、配置指定coverage。STORE/DISCARD照填。同一附件已有手写访问必须等价或显式兼容，不能相互矛盾。Clear引起的scope内部blending读不等于读前一Pass内容；后端access仍包括attachment用途要求。

复杂度：add O(1)摊销，replace O(m)，finish O(a+materialDependencies+configBytes)，都受预算。编辑器不分配GPU、不submit、不阻塞等待后继任务。

### 7.4 GraphPreparationTransaction.java

完整路径`Core/src/main/java/BarriEww/Core/Rendering/Graph/GraphPreparationTransaction.java`，final implements AutoCloseable。

字段：`ExecutionIdentity m_execution_identity`、`GraphDefinition m_definition`、`RenderingLimits m_limits`、`Thread m_owner_thread`（构造时currentThread）、`long m_transaction_identifier`（执行协调器分配）、`LinkedHashMap<Long,ResourceNode> m_resource_nodes`（按Definition节点顺序从publishedResourceNodes复制，首次取Definition）、`LinkedHashMap<Long,PreparedPass> m_prepared_passes`（初始空）、`HashSet<Long> m_open_editors`（空）、`GraphIdentityAllocator m_identity_allocator`（借用引擎永久分配器）、`long m_revision`（分配器发出）、`boolean m_is_frozen/m_is_closed`（false）。唯一写者owner thread；没有并行Prepare基线。集合只暴露复制结果。

```java
public GraphPreparationTransaction(ExecutionIdentity executionIdentity,
    GraphDefinition definition, List<ResourceNode> publishedResourceNodes,
    RenderingLimits limits, long transactionIdentifier, GraphIdentityAllocator identityAllocator);
public RenderingDescriptionEditor openPassEditor(long passIdentifier)
    throws GraphValidationException;
public void validatePreparedResult(long passIdentifier, PreparedPass preparedPass)
    throws GraphValidationException;
public FrozenGraph freeze(LogicalResourceSnapshot resourceSnapshot)
    throws GraphValidationException;
public void close();
```

包级精确协作方法：`void assertOwnerAndOpen(long passIdentifier)`、`ResourceNode readResourceNode(long resourceNodeIdentifier)`、`void replaceResourceMembers(long passIdentifier,long resourceNodeIdentifier,List<ResourceMember> members)`、`void acceptPreparedPass(PreparedPass preparedPass)`、`long allocateRenderingScopeIdentifier(long passIdentifier)`，失败均GraphValidationException。allocate先assert当前pass的editor仍open，再委托identityAllocator.allocateIdentifier；不是复用pass list index。

构造验证publishedResourceNodes的node ID/provider与Definition一致；已确认动态成员可不同，保证helper下帧readResourceNode能按稳定key复用。open只允许定义内Pass且未open/finish；复制模板后记录editor；重复拒绝。replace先检查provider与成员预算，调用withMembers(members,identityAllocator.allocateIdentifier())；新版本不同时revision再分配新值；成功后一次map.put。accept检查pass/transaction/helper引用一致，移出open_editors并put；后续不可替换该Pass结果。validatePreparedResult要求当前owner/open且pass已finish，比较`m_prepared_passes.get(passIdentifier) == preparedPass`；不同对象、不同事务、null均拒绝。它使Execution包协调器可以核验helper返回值，不借助访问Graph包内editor字段。

freeze前置：owner、未关闭、所有定义Pass都已finish、无open editor。步骤：按定义顺序收集PreparedPass→对每collection建立稳定key索引→所有引用选择的key都存在（空集合整体引用合法，attachment单资源不允许空）→验证所有leaf通过snapshot.canonicalize及description→验证material/config版本与helper注册snapshot相同→检验每scope附件与access一致、全部scope ID唯一、同Pass不同scope canonical附件范围互不重叠→构造FrozenGraph→置frozen。成员列表、metadata和物理请求所用snapshot在同一提交点绑定。失败保持未冻结但协调器必须close后重建，不能修补已经发布的任务。

close幂等：未frozen时丢弃所有候选；frozen时只释放transaction临时map，不能清空FrozenGraph防御复制数据。不自行关闭资源snapshot/材质lease，执行级owner处理。已经commit到registry的控制描述不随图abort回滚；新建而无owner的TRANSIENT由03创建ledger撤销未来逻辑登记，history未提交预留由03单独取消。事务不操作历史GPU状态。

## 8. ID与修订号发行，不随abort回滚

新增完整文件`Core/src/main/java/BarriEww/Core/Rendering/Graph/GraphIdentityAllocator.java`，final。字段`private final AtomicLong m_next_identifier = new AtomicLong(1L)`；构造`public GraphIdentityAllocator()`；方法`public long allocateIdentifier() throws GraphValidationException`使用CAS：读取next，若为Long.MAX_VALUE则永久拒绝，CAS(next,next+1)成功返回旧next。多线程调用安全，单次期望O(1)，不分配直到异常。实例生命周期覆盖整个引擎Graph身份域，不能每帧重建。

Graph、Pass、ResourceNode、transaction以及公开revision新值均从该分配器领取；重用既有稳定逻辑对象身份是引用已有对象，不是重新分配。没有remove/freeIdentifier/rollbackCounter方法。abort只撤销候选发布：已返回helper的ID/revision绝不重新发给另一对象。允许已发布definition仍保持旧revision，但下一候选必须得到新的已发行值。外部图文档的字符串节点key先在控制侧映射为引擎ID，不用hashCode或文件内数组index作为此ID。

新增测试`.../Graph/GraphIdentityAllocatorTests.java`：并发唯一、严格递增发行；候选失败后下次新值大于已暴露值；接近MAX永久拒绝且不回绕。事务测试保存被abort的candidate node/revision，下一候选不得通过相等revision假装其复活；ResourceHandle generation的同类机制由LogicalResourceRegistry负责。

## 9. 本章必须实现的测试

测试均位于`Core/src/test/java/BarriEww/Core/Rendering/Graph/`，每文件一个测试类：

| 文件 | 核心场景与可观测结果 |
| --- | --- |
| ResourceReferenceTests.java | 空/重复key拒绝；leaf kind/range校验；collection展开前不取长度 |
| ResourceNodeTests.java | 稳定key 3→5→2；相同成员不改revision；删除不改变旧node快照；溢出拒绝 |
| RenderingDescriptionEditorTests.java | READ_WRITE两列表同语义；material访问并入；clear→load替换无旧clear残留；预算失败不部分追加 |
| AttachmentConfigurationTests.java | slot重复、颜色/深度类型错、部分区域CLEAR、sample不兼容、空附件规则、只读depth生成READ且禁写pipeline |
| PreparedRenderingScopeTests.java | 同Pass三个独立shadow depth scope；scope ID唯一；重复range拒绝；task不能换冻结renderArea；default与custom scopes独立 |
| GraphPreparationTransactionTests.java | 非provider编辑拒绝；双editor/重复finish拒绝；provider晚完成仍全局展开；未完成不能freeze；freeze后写拒绝 |
| FrozenGraphTests.java | 改调用方list/byte[]不改变快照；Material选择/Drawer配置固定；新更新只影响新事务；rollback不释放旧执行lease |
| GraphDefinitionTests.java | ID/输出名重复、关系端点缺失、provider缺失；CPU/GPU关系分别保存 |

每个失败断言errorCode、pass/resource/key与执行身份，不只断言“抛异常”。方法默认线程隔离必须有错误线程调用测试。附件/材质结合的端到端访问分析由02测试继续验证；不要用尚未实现Native接口给此章造永远成功stub。
