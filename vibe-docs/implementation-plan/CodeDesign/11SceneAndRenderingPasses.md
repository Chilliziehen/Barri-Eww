# 工作计划—代码设计：场景、Drawer 与完整渲染 Pass

> 本章给出从真实对象到任务的实施细节。对应 [场景架构](../../arch/SceneDataAndDrawers.md)、[场景示例](../../arch/RenderingScenarios.md)。设计动机见 [04SceneRenderingAndOptimization](../DesignRationale/04SceneRenderingAndOptimization.md)。公共调用签名以 SharedContracts 和图/材质/任务章节为准；下述算法中的“声明”“emit”等中文步骤是算法操作，不能当作已有 API 直接调用。

## 1. 文件清单与模块落点

所有 Java 文件一类一文件，默认根为 `Core/src/main/java/BarriEww/Core/Rendering/`：

| 子目录/文件 | 类型/作用 |
| --- | --- |
| `Scene/SceneSnapshot.java` | 某次执行稳定的对象、灯光、视图、资产版本根 |
| `Scene/RenderObjectSnapshot.java` | 单对象不可变绘制事实 |
| `Scene/LightSnapshot.java` | 单光源不可变事实 |
| `Scene/LightKind.java` | DIRECTIONAL、POINT、SPOT |
| `Scene/ViewSnapshot.java` | 视图与当前/前次变换、投影、jitter、cut身份 |
| `Scene/MatrixFourByFour.java` | 16个float的不可变列主序矩阵 |
| `Scene/AxisAlignedBounds.java` | 包围盒与相交检查 |
| `Scene/VisibilitySelector.java` | 冻结场景的保守候选/精细筛选 |
| `Scene/DrawPacket.java` | 一个几何片段及其已冻结材质、对象数据、排序信息 |
| `Scene/DrawPacketSorter.java` | 不透明/透明不同排序与稳定tie-break |
| `Scene/RenderDrawer.java` | 用户绘制器接口，不拥有队列 |
| `Scene/DrawerContext.java` | 本次执行的场景、已解析资源与用途输入 |
| `Scene/ShadowViewKey.java` | 稳定light/view/cascade/face身份 |
| `Scene/ShadowViewRequest.java` | 一份逻辑阴影视图需求及投影 |
| `Scene/ShadowDrawerConfiguration.java` | PreparedDrawerConfiguration实现 |
| `Scene/ShadowPassHelper.java`、`ShadowDrawer.java` | 动态阴影Prepare与任务构建 |
| `Scene/GeometryBufferDrawerConfiguration.java` | 附件、候选对象和材质选择的冻结配置 |
| `Scene/GeometryBufferPassHelper.java`、`GeometryBufferDrawer.java` | GBuffer逻辑资源和多材质绘制 |
| `Scene/LightingDrawerConfiguration.java` | 灯光、GBuffer、阴影metadata、输出引用 |
| `Scene/LightingPassHelper.java`、`LightingDrawer.java` | 全屏/计算光照 |
| `Scene/TemporalAntiAliasingDrawerConfiguration.java` | history读写与初帧分支的冻结配置 |
| `Scene/TemporalAntiAliasingPassHelper.java`、`TemporalAntiAliasingDrawer.java` | history导入、重投影任务 |
| `Scene/ForwardTransparencyPassHelper.java`、`ForwardTransparencyDrawer.java` | 独立颜色混合Pass及透明保序 |
| `Scene/RenderingGraphFactory.java` | 内建参考图纯配置；不硬编码用户图引擎 |

测试路径镜像生产包，每个状态类/算法有对应 `Tests.java`；完整场景用 `RenderingScenarioTests.java` 聚合。`Mod/src/main/java/BarriEww/Mod/MinecraftSceneExtractor.java` 负责宿主对象提取，Core不import Minecraft类；其宿主hook接入由后端/Mod章节落实；逐文件的Minecraft提取设计见 [16MinecraftSceneExtraction](16MinecraftSceneExtraction.md)。

## 2. 数学与视图值对象

### 2.1 MatrixFourByFour

字段仅 `private final float[] m_elements`，构造接收精确16元素并clone，拒绝NaN/Infinity；列主序，右乘列向量。getter不能暴露数组：`float getElement(int rowIndex,int columnIndex)`范围0..3；`void writeTo(float[] destination,int destinationOffset)`按16元素复制并验证范围；`MatrixFourByFour multiply(MatrixFourByFour rightMatrix)` 返回新矩阵；`MatrixFourByFour inverse()` 使用双精度中间量的带主元消元，奇异/病态阈值显式拒绝；`static identity()`返回不可变identity对象。字段只在构造写，任意线程读，无GPU所有权。

`multiply` 伪代码：预分配16元素局部数组；外层column/row，内层termIndex求 `left[row,term]*right[term,column]`；完成后校验finite并构造结果。矩阵只在Prepare/场景提取计算，不在逐draw动态分配。`inverse` 成本常数，但可失败，摄像机不可逆时整视图取消或用用户显式声明fallback，不生成undefined motion。

### 2.2 AxisAlignedBounds

字段六个final float：`m_minimum_x/y/z`、`m_maximum_x/y/z`；构造要求finite且min<=max。方法六个 `getMinimumX/.../getMaximumZ()`；`boolean intersects(AxisAlignedBounds otherBounds)`逐轴半开放/闭合选择统一为闭合，边界相接视为相交；`AxisAlignedBounds transform(MatrixFourByFour objectToWorld)`变换8个角并取min/max，不能只变换min/max两个角。对于无限远/非finite投影不使用这个方法；frustum筛选按平面进行。

### 2.3 ViewSnapshot

完整构造 `ViewSnapshot(long viewIdentifier,long cameraGeneration,int width,int height,MatrixFourByFour worldToView,MatrixFourByFour viewToClip,MatrixFourByFour previousWorldToClip,float jitterX,float jitterY,float previousJitterX,float previousJitterY,boolean isCameraCut, ExecutionIdentity previousTransformExecution)`。

对应字段同名 `m_view_identifier/m_camera_generation/m_width/m_height/m_world_to_view/m_view_to_clip/m_previous_world_to_clip/m_jitter_x/m_jitter_y/m_previous_jitter_x/m_previous_jitter_y/m_is_camera_cut`，另有可空ExecutionIdentity `m_previous_transform_execution`，全部final。identity>0、extent>0，jitter单位明确为像素，矩阵是引用不可变值。getter全称`getViewIdentifier/getCameraGeneration/getWidth/getHeight/getWorldToView/getViewToClip/getPreviousWorldToClip/getJitterX/getJitterY/getPreviousJitterX/getPreviousJitterY/isCameraCut/getPreviousTransformExecution`。

`getWorldToClip()`不要每次计算new矩阵：构造时预计算额外final `m_world_to_clip`；这是真实需加入字段表的派生缓存，由构造者一次写，全帧共用。previous矩阵与所有对象previous transform来自同一已捕获执行，m_previous_transform_execution记录该身份。TAA helper校验它等于group.getReadMetadata().map(HistoryMetadata::getProducedExecution)中存在的身份；若history选择更旧或身份为空，首版整视图historyWeight=0并初始化，不能把N-1 motion用于N-2 history。多epoch对象变换回溯留给明确的后续优化。切镜或首次无前次数据时标cut，motion可清零但history weight必须0。

## 3. SceneSnapshot 与对象、光源

### 3.1 RenderObjectSnapshot

字段：`long m_object_identifier`、`ResourceHandle m_geometry_handle`（MESH）、`ResourceHandle m_material_handle`（MATERIAL）、`MatrixFourByFour m_object_to_world`、`MatrixFourByFour m_previous_object_to_world`、`AxisAlignedBounds m_world_bounds`、`long m_visibility_mask`、`boolean m_casts_shadow`、`boolean m_is_transparent`、`int m_geometry_part_index`、`int m_material_slot_index`、`MaterialInstance m_material_instance`（可空，表示基材质）、`MaterialObjectOverrides m_material_overrides`、`long m_object_data_version`、`MeshDrawPart m_geometry_draw_part`（来自本snapshot选定资产表示的不可变范围）。构造以此顺序接收完整camelCase实参；identifier/version>0、part>=0；handle类型检查但不查询latest；matrix/bounds非空；是否透明必须与已选材质渲染状态一致，Freeze前不一致返回诊断。

逐字段getter：`getObjectIdentifier/getGeometryHandle/getMaterialHandle/getObjectToWorld/getPreviousObjectToWorld/getWorldBounds/getVisibilityMask/castsShadow/isTransparent/getGeometryPartIndex/getMaterialSlotIndex/getMaterialInstance/getMaterialOverrides/getObjectDataVersion/getGeometryDrawPart`。无setter。对象消失后旧snapshot可用于已计划工作，借用的geometry/material由AssetSnapshot/FrameResourceView保活；禁止保留Java宿主实体对象供Worker读取。

### 3.2 LightSnapshot / LightKind

LightKind三个枚举值；每值完整语义、稳定显式encode不使用ordinal。LightSnapshot字段：`long m_light_identifier`、`LightKind m_light_kind`、`float m_position_x/y/z`、`float m_direction_x/y/z`、`float m_color_red/green/blue`、`float m_intensity`、`float m_range`、`float m_inner_cone_cosine/m_outer_cone_cosine`、`boolean m_casts_shadow`、`int m_shadow_priority`、`long m_content_version`。所有final，完整构造逐字段接收；颜色/强度非负finite；position finite；方向归一化（零向量拒绝）；point/spot range>0；spot内锥cos>=外锥cos且[-1,1]；directional range作为配置的shadow有效距离，不能悄悄当物理衰减半径。

每字段对应get访问器（boolean `castsShadow`）；`boolean affects(AxisAlignedBounds bounds)`用于保守灯影响域：directional true，point用球与盒最近点距离，spot初版可仅使用包围球保证不漏光，精确锥筛选可优化。该方法不分配、不发GPU调用，O(1)。阴影priority只用于预算确定排序，不改变稳定lightIdentifier。

### 3.3 SceneSnapshot

字段：final `ExecutionIdentity m_execution_identity`、`long m_scene_revision`、`AssetSnapshot m_asset_snapshot`（拥有本次快照租约）、`RenderObjectSnapshot[] m_render_objects`、`LightSnapshot[] m_lights`、`ViewSnapshot m_view_snapshot`；可变 `boolean m_is_closed=false`，只由FrameCoordinator关闭。构造复制两个数组，元素本身不可变；拒绝重复object/light标识；sceneRevision>0；AssetSnapshot版本覆盖所有引用及依赖。

方法：完整构造；`getExecutionIdentity/getSceneRevision/getViewSnapshot/getAssetSnapshot`；`getObjectCount/getLightCount`；`getObject(int objectIndex)/getLight(int lightIndex)`范围检查并返回不可变元素；`close()`幂等关闭自己拥有的asset snapshot lease，不关闭别的执行共享的资产内容或物理对象。无返回裸数组的getter。

构建失败时SceneExtractor必须关闭刚取得的asset lease，不能半发布snapshot。关闭与读取不并发，FrameCoordinator先join所有Java任务构建工作；Native已复制数据并拥有独立物理lease。测试：宿主并发修改不影响快照，数组外部写隔离，重复ID拒绝，双close无重复释放，关闭后访问拒绝，快照释放不提前销毁Native在途纹理。

## 4. 候选筛选、DrawPacket 与排序

`VisibilitySelector` 无跨执行可变字段，仅final `RenderingLimits m_rendering_limits`。方法：

- `int[] collectCandidates(SceneSnapshot sceneSnapshot,long requiredVisibilityMask,boolean requireShadowCaster)`：按冻结对象顺序，先mask/投影者条件，再保守frustum；收集到有上限的int缓冲并一次裁切。分配发生Prepare。空集合合法；所有以后可能被选中的材质/geometry均在这个候选中。
- `int refineVisibleObjects(SceneSnapshot sceneSnapshot,int[] candidateObjectIndices,ViewSnapshot viewSnapshot,int[] destinationIndices)`：只从候选做进一步剔除，写调用方预留空间，返回数量；空间不足报budget错误，不能截断当成功。不得新选候选外对象。
- `boolean intersectsView(AxisAlignedBounds bounds,ViewSnapshot viewSnapshot)`：按投影约定提取六平面，平面常量缓存到PreparedDrawerConfiguration或局部prepare数据；避免逐对象inverse。包围盒若边界不确定按可见处理，宁可多画不能漏画。

`DrawPacket` 字段（final）：`long m_object_identifier`、`int m_geometry_part_index`、`ResourceHandle m_geometry_handle`、`long m_material_selection_identifier`、`long m_pipeline_compatibility_key`、`long m_object_parameter_byte_offset`、`long m_first_vertex/m_vertex_count`、`int m_primitive_count`、`float m_view_depth`、`long m_stable_order_key`。它不持可变Material对象或VkPipeline。构造校验selectionIdentifier有效、byteOffset非负且与已解析buffer range一致、primitiveCount>=0；key是优化排序辅助，碰撞必须进一步比较真实compatibility，不能用于正确性判定。每字段get方法；无close，随本次PreparedPass/TaskBuilder池归还。

`DrawPacketSorter` 无成员状态：`void sortOpaque(DrawPacket[] packets,int packetCount)`按pipeline兼容域→material selection→geometry→稳定object key；`void sortTransparent(...)`先后向前的viewDepth，再stableOrderKey；Depth含NaN拒绝。使用稳定归并或sort已有不可变key数组，scratch由执行arena预留，O(N log N)。透明不能以pipeline key优先；排序完的ordinal进入task orderKey，Worker完成先后不改变ordinal。

测试：两个不同shader同附件pass，shared材质对象覆盖独立；透明A/B交换Worker完成时间画面不变；候选冻结后新物体仅下帧生效；key碰撞仍分成真实兼容批；空draw仍可能保留clear。

## 5. RenderDrawer 与 DrawerContext

`RenderDrawer` 接口无字段：`void buildTasks(DrawerContext drawerContext,RenderTaskBuilder taskBuilder) throws RenderingOperationException`。它的职责是筛选/分批/写任务，不是执行driver命令。关闭接口不放在所有无状态Drawer上强制实现，持缓存的Drawer在优化阶段使用显式cache owner。

`DrawerContext` final字段：`PreparedDrawerConfiguration m_configuration`、`SceneSnapshot m_scene_snapshot`、`ResolvedPassContext m_resolved_pass_context`、`MaterialSelectionSnapshot m_material_selection_snapshot`、`CancellationToken m_cancellation_token`。构造要求执行身份和pass一致，所有资源/材质版本兼容；getter按字段名完整camelCase。只借用这些owner，寿命不超过本次helper.buildTasks调用或已join的Java子任务，不能交给异步Native保存对象指针。它无close，lease由FrameCoordinator管理。

每个具体Configuration实现三个方法：`getDrawerTypeIdentifier()`返回已注册稳定字符串（如`builtin.shadow.v1`，这是序列化类型标识不是Java包名）；`getImplementationRevision()`返回1起的版本；`validateImmutableSnapshot()`检查描述、候选和资产版本，不进行GPU分配。字段如int数组构造clone，访问器复制或提供count/index；不返回可写集合。

## 6. 动态阴影

### 6.1 ShadowViewKey / ShadowViewRequest

Key四个final字段：`long m_light_identifier`、`int m_cascade_index`、`int m_face_index`、`long m_view_identifier`。directional face=0、point cascade=0且face0..5、spot两者0；key自身只检查非负，request按lightKind核验。构造/四个getters/equals/hashCode/compareTo（按view/light/cascade/face）均O(1)，不使用当前数组index作长期身份。

Request字段：`ShadowViewKey m_key`、`MatrixFourByFour m_world_to_shadow_clip`、`int m_resolution`、`ResourceHandle m_depth_resource`、`int m_array_layer`、`int m_viewport_x/y/width/height`、`float m_depth_bias_constant/m_depth_bias_slope`、`boolean m_should_clear`、`long m_content_revision`。完整构造逐字段，深度IMAGE，尺寸/rect范围合法，layer非负；所有getters返回冻结值。基线每view独立2D image，layer=0、rect全图、shouldClear=true；array/atlas作为后续显式策略，不能提前绕过现有单层view能力。

### 6.2 ShadowDrawerConfiguration

final字段：`ShadowViewRequest m_shadow_view_request`、`int[] m_candidate_object_indices`、`int m_maximum_objects_per_task`、`long m_pass_identifier`、`long m_rendering_scope_identifier`（Prepare中editor.addRenderingScope返回，>0）。maxObjectsPerTask>0，候选有序去重且来自SceneSnapshot；`getShadowViewRequest/getCandidateObjectCount/getCandidateObjectIndex/getMaximumObjectsPerTask/getPassIdentifier/getRenderingScopeIdentifier`加接口三方法。对象clear规则属于request，不随每个task独立clear。

### 6.3 ShadowPassHelper

字段：final `LogicalResourceRegistry m_resource_registry`、`MaterialSystem m_material_system`（具体入口见材质章）、`VisibilitySelector m_visibility_selector`、`RenderingLimits m_rendering_limits`、`long m_provider_identifier`、`long m_resource_node_identifier`（注册后固定）。Helper不保存私有published映射；通过RenderingDescriptionEditor.readResourceNode读取协调器上一份确认的稳定key→handle映射，候选成员归本次编辑事务。

`prepare(FrameContext frameContext,RenderingDescriptionEditor descriptionEditor)`算法：

```text
verify execution, view, capability, provider ownership
select shadow-casting lights using priority then stable light identifier
expand point => six faces; directional => configured cascade count; spot => one
validate per-view resolution and total pixel/byte/view budget BEFORE allocating
for each stable ShadowViewKey:
    reuse existing compatible logical identity or request a new logical image
    update description only through resource edit transaction
    compute projection, frustum and light metadata
    renderingScopeIdentifier = editor.addRenderingScope(depth attachment configuration)
    scope automatically declares depth write + required clear/initialization
collect conservative caster object/material set, including alpha-tested textures
declare all mesh/parameter/material leaves and metadata upload producer
configure immutable ShadowDrawerConfiguration entries
publish metadata and member list as one revision, not as two independent updates
return PreparedPass containing same-revision material selections/configurations
```

事务语义：ResourceNode成员候选由FrameCoordinator在Compile成功后确认；Registry短事务已发布的控制描述不因图失败而假装回滚，旧执行仍使用自己的snapshot。新图资源必须通过FrameContext.createLogicalResource(description, dependencies, initialContentRanges)创建并进入执行创建ledger；abort删除没有已确认节点/资产/history owner的孤儿图资源，已发generation不回退。Helper不持私有latest map。删除光源释放未来逻辑需求，由统一物理层等旧lease结束后回收。

`buildTasks(PreparedPass preparedPass,ResolvedPassContext resolvedPassContext,RenderTaskBuilder taskBuilder)`：只遍历prepared configs，校验type/pass，构造DrawerContext并调用ShadowDrawer；不重新枚举当前场景光源，不resize。执行CPU临时状态统一由FrameCoordinator的执行ledger清理；PreparedPass没有close，Helper不新增释放入口，不自行关闭history或物理资源。

阴影数为0：Prepare选择无阴影Lighting用途，或写/导入已初始化默认深度资源并声明其访问；不能让空集合导致Shader越界。预算不足：稳定降级到较低分辨率/较少灯，并在冻结前反映；不能Realize之后静默改shadow count。

### 6.4 ShadowDrawer

字段只final `VisibilitySelector m_visibility_selector`、`DrawPacketSorter m_packet_sorter`；无每帧全局可变缓存。`buildTasks`先按该shadow projection细剔除既有候选、取已选择ShadowCaster shader实现与参数、产生DrawPacket后分批。

主路径初版“一shadow view一个完整rendering scope”，批内可并行生成packet但Native并行按view或完整scope task录制；避免跨primary延续scope。首版禁止同view拆多个primary续接scope，仅多个独立view并行；objectsPerTask作为内部编码分块，不等于多primary。后续若实现同附件续scope，必须扩展冻结scope重叠规则、首段CLEAR/后段LOAD与顺序验证，不能在Drawer临时变更。

Alpha test读取opacity/albedo通道，阈值、UV变换与主材质一致；opaque可选不读取texture的shadow shader。空caster仍发clear任务，使Lighting读取有效深度；缓存静态shadow更新另在优化章，不由dirty直接关闭绘制。

## 7. GeometryBuffer Pass

`GeometryBufferDrawerConfiguration`字段final：`List<ResourceHandle> m_color_attachments`、`ResourceHandle m_depth_attachment`、`ResourceHandle m_velocity_attachment`、`int[] m_candidate_object_indices`、`ViewSnapshot m_view_snapshot`、`long m_attachment_schema_revision`。这里velocity是否同时出现在color list必须统一：**color list按槽包含velocity，单独velocity字段仅为同一handle的语义别名**；构造验证没有新identity和重复绑定。建议槽0基色+金属度、槽1法线+粗糙度、槽2运动。getters给count/index或不可变列表以及上述语义值；接口三方法。

`GeometryBufferPassHelper`字段：registry/materialSystem/visibilitySelector/limits/providerIdentifier、`long m_resource_node_identifier`（稳定附件集合节点；extent从本次ViewSnapshot取得，旧handle从editor.readResourceNode读）。`prepare`：按当前extent和设备format能力创建/更新attachment描述，声明clear/write/store；选opaque与alpha-tested候选并展开全部mesh/material依赖；为对象当前/previous transforms声明参数buffer上传；按选定用途验证Shader output schema；准备Configuration。缺少用途按明确材质策略fallback/forward/skip，若属于必要输出不能悄悄成功。

`buildTasks`把唯一配置交给GeometryBufferDrawer。Drawer借只读scene和resolved材料，用稳定排序批次发任务。不同shader可同Pass，只要location、format、sample、深度和属性编码契约一致。每个pipeline必须重新绑定必要state，不能依赖另一个command buffer中的绑定。

基线GeometryBufferDrawer字段packetSorter和visibilitySelector；方法 `buildTasks`。内部私有 `collectPackets(DrawerContext,DrawPacket[] destination)`返回count，逐对象读取选择索引/geometry part并验证访问子集；`emitPacketBatches(...)`按任务预算写完整scope或secondary策略（首版完整单scope）。这两个辅助方法也必须实现边界校验、取消检查和有界scratch，不能在Worker查Java AssetManager。

测试：空场景仍clear；两shader同输出；材质用途错位被拒；resize旧帧backing不受影响；mask变化只缩小candidate；上一帧transform缺失history weight0。

### 7.1 ClearPassHelper（G12 最小 producer）

GeometryBuffer helper 落地前，G12 的最小动态链路需要一个**有类型定义**的 clear producer；不允许在测试里塞匿名 helper，也不允许借 V1 清色伪装新链。新增 `Scene/ClearGraphConfiguration.java`、`Scene/ClearPassHelper.java`、`Scene/ClearDrawerConfiguration.java`：

`ClearGraphConfiguration` final字段 `int m_width`、`int m_height`、`double[] m_clear_color`（4 个有限值）、`float m_clear_depth`（0..1）、`int m_clear_stencil`（0..255）、`CommandStreamImageFormat m_color_format`、`CommandStreamImageFormat m_depth_format`、`String m_readback_output_name`、`long m_readback_byte_count`；构造校验 extent 正数、颜色格式属于 RGBA8/RGBA16F、深度格式属于 D32/D24S8、readback 字节数等于 `width*height*4`（首版固定 RGBA8 回读），逐字段 getter，不持资源句柄。

`ClearPassHelper` final字段 `long m_pass_identifier`、`ClearGraphConfiguration m_configuration`、`RenderingLimits m_rendering_limits`；helper 类型 `builtin.clear.v1`，revision 1。静态 `declareClearPass(RenderingDescriptionEditor editor, ClearGraphConfiguration configuration, ResourceHandle colorImage, ResourceRange colorRange, ResourceHandle depthImage, ResourceRange depthRange)`：颜色附件槽 0、深度槽 -1，两者均 `AttachmentLoadPolicy.CLEAR` + `ResourceStorePolicy.STORE` + `WriteCoverage.FULL_RANGE`，clearValues 直接取配置（颜色 4 个；深度 2 个 = depth+stencil），`RenderArea(0,0,width,height)`，然后 `editor.setAttachments(...)` 复用既有机制合成 `WRITE/FULL_RANGE/CLEAR` 访问。空场景（0 个 RenderObject）同样走这条路径：clear 是 producer，不按 candidate 数量裁剪。

`ClearDrawerConfiguration` final字段 `ResourceHandle m_color_attachment`、`ResourceHandle m_depth_attachment`、`ResourceRange m_color_range`、`ResourceRange m_depth_range`、`double[] m_clear_color`、`float m_clear_depth`、`int m_clear_stencil`、`int m_width`、`int m_height`；实现 `PreparedDrawerConfiguration`（`builtin.clear.drawer.v1`，revision 1），`validateImmutableSnapshot` 校验 image range 与 extent/值一致。Drawer 首版不产生 draw packet：clear 由渲染作用域的 `loadOp=CLEAR` 完成，一个 GRAPHICS task 携带空命令流即可；`buildTasks` 在 frame-orchestration 卡（G08）落地后按该契约接线，本卡先交付类型契约与纯数据 clear 图，使 `RenderingGraphFactory.createClearGraph` 能编译出可执行计划。

回读侧按第 14 节：`ReadbackPassHelper` 声明 `TRANSFER_SOURCE` 读与 `TRANSFER_DESTINATION` 写并挂 `READBACK`/`HOST_READ` 输出；G12 的最小图使用空 GBuffer 的必要颜色输出 → Readback Pass。

## 8. Lighting Pass

Configuration字段final：`List<ResourceHandle> m_geometry_buffer_inputs`、`ResourceHandle m_shadow_collection_metadata`、`List<ResourceHandle> m_shadow_depth_inputs`、`ResourceHandle m_light_parameter_buffer`、`ResourceHandle m_color_output`、`int m_width/m_height`、`boolean m_is_shadow_sampling_enabled`。depth清单与metadata必须来自同一冻结集合，getter返回不可变列表；类型ID`builtin.lighting.v1`。

Helper字段registry/provider/materialSystem/limits及不可变效果配置。`prepare`读取GBuffer资源引用和Shadow集合符号访问（在全provider完成后统一展开），构建灯光上传需求，声明读取和颜色写；选择有/无shadow用途并验证Definition固定执行域。compute或fullscreen graphics的选择由RenderingGraphFactory依据DeviceCapabilities在创建GraphDefinition时确定；Prepare不能暗改RenderPassNode.executionDomain。设备能力变化需新Definition，TAA缺compute/storage能力时工厂选择完整无TAA图。Color输出线性高动态范围，描述格式必须实际可用。

Drawer不遍历RenderObject，仅构建一个full-screen triangle draw或dispatch；dispatch group count用 `(extent + groupSize - 1)/groupSize` checked计算，shader边界检查。字段final `int m_workgroup_width/m_workgroup_height`（compute模式），构造>0；`buildTasks`读本次配置并发一个task；不逐光源创建Graph Pass。

Light buffer按stable light id排序并和shadow metadata索引在同次上传发布。shadow record无效时Shader明确不采样；图中仍需覆盖shader可能访问的所有shadow depth成员。

## 9. TemporalAntiAliasing Pass

Configuration字段：final `ResourceHandle m_current_color/m_depth/m_motion/m_history_color_read/m_history_color_write/m_history_depth_read/m_history_depth_write`，两个historyRead仅在 `boolean m_is_history_valid=false`时允许空；`HistoryLeaseGroup m_history_lease_group`（引用仅供只读配置，owner是FrameCoordinator ledger）、`ViewSnapshot m_view_snapshot`、`float m_history_weight`、`float m_depth_rejection_threshold`、`long m_history_metadata_revision`。weight范围[0,1)，阈值正数finite；有效history必须具有匹配dimensions/format/view/camera/projection与真实producer依赖。lease方法精确名称由06定义，不另造一套预留。

Helper字段persistentResourceManager/registry/materialSystem/providerIdentifier/limits。`prepare`通过FrameContext.acquireHistoryGroup请求COLOR/DEPTH两个role的成组读写预留；无效时选择初始化shader，读currentColor/currentDepth、写historyColorWrite/historyDepthWrite；有效时再读取motion/historyColorRead/historyDepthRead，按相同production epoch的metadata重投影。输出色在图内由historyColorWrite供ToneMapping读取，ToneMapping写独立瞬时GraphOutput；presentation不直接读history。两项历史写分别调用editor.addOutputDeclaration(new GraphOutputDeclaration(稳定用途名,writeReference,PERSISTENT,STORAGE))成为动态可见效果根，不能因呈现输出无人消费就裁掉有效历史更新。

如果历史读写backing可能冲突，选择另一存储/推迟或与前序计划建立无环依赖；不在Native返回FrameResourceView后才发现偷偷追加等待。取消Prepare释放未提交lease；BuildTasks失败交coordinator统一取消；提交后只有对应历史写batch的实际receipt才能commit，present失败不能自动抹掉成功history写。

Drawer无可变字段，`buildTasks`发一个compute task，写COLOR/DEPTH两个history目标（存储depth使用可写的R32浮点颜色格式而非假定D32支持storage）。ToneMapping在其后生成独立GraphOutput。shader公式、motion定义和数值测试见12。Task完成只表示录制完成，Drawer没有 `commitHistory` 方法。

## 10. ForwardTransparency Pass

Helper与Drawer作为单独Pass，不塞进GBuffer的shader兼容表。Helper字段registry/materialSystem/selector/providerIdentifier，Prepare声明读取不透明depth与相关材质，颜色attachment LOAD+混合写；读写同color规范化READ_WRITE；depth使用只读测试，不默认写入；所有必要采样仍在访问表中。

可直接复用 `GeometryBufferDrawerConfiguration` 不合适，因为其attachment schema与clear语义不同；新增同路径 `ForwardTransparencyDrawerConfiguration.java`：final colorHandle/depthHandle/candidateIndices/viewSnapshot，字段分别 `m_color_attachment/m_depth_attachment/m_candidate_object_indices/m_view_snapshot`，明确color load、depth readOnly与blend schema固定于此类型，getter与三接口方法齐全。

Drawer字段DrawPacketSorter；`buildTasks`按viewDepth降序稳定排序后生成order-preserving batches。批次不得按pipeline任意交换；仅相邻且真实兼容packet可合并。透明是否在TAA前由参考图固定为先透明后TAA；首版任何冻结透明候选非空都使本视图TAA historyWeight=0（仍写下一组history），以保守策略防止错误motion造成拖影；没有区域reactive mask资源时不声称按区域禁用。后续区域mask必须新增明确叶子/clear与Forward写/TAA读/Shader绑定。

## 11. RenderingGraphFactory

无实例字段，静态 `createDeferredGraph(RenderingGraphConfiguration configuration, PassExecutionHelperRegistry helperRegistry, GraphIdentityAllocator identityAllocator, DeviceCapabilities deviceCapabilities)` 返回GraphDefinition。新增 `Scene/RenderingGraphConfiguration.java`：final shadowResolution/cascadeCount/isTransparencyEnabled/isTemporalAntiAliasingEnabled/isRayTracingEnabled以及输出格式和预算引用，完整构造校验、逐字段getters；真正的能力开启需要设备能力及对应构建实现，不只布尔。

工厂构造纯数据节点：uploads、Shadow、GBuffer、Lighting、可选Forward、可选RT、TAA或copy、ToneMapping、GraphOutput。依赖来自访问，不额外强加Shadow→GBuffer顺序。每个resource/pass稳定ID由GraphIdentityAllocator单调分配；helper类型为注册表ID，无匿名lambda序列化。`createClearGraph`复用GeometryBuffer helper的空场景完整scope clear，再由明确动态READBACK/PRESENTATION输出保活；不新增未定义Clear类型、不借V1清色伪装新链，作为最小端到端回归；`createOffscreenGraph`导出读回效果但不假装拥有swapchain。

## 12. 场景级失败、测试与实施顺序

### 12.1 与统一 Prepare / 材质 API 的精确对接

所有Helper使用 `FrameContext.getExecutionIdentity/getSceneSnapshot/getDeviceCapabilities/getRenderingLimits/getResourceRegistry/getResourceRequestBuilder/getMaterialSystem/getPersistentResourceManager/getCancellationToken/getPassIdentifier` 取得本次服务；不从全局singleton取得“当前帧”。对每个候选对象：

```text
materialSnapshot = materialSystem.capture(assetSnapshot, materialHandle, materialInstance)
selection = materialSystem.select(materialSnapshot, purpose, objectOverrides, preparationContext)
key = new MaterialSelectionKey(objectIdentifier, materialSlotIndex, purpose)
append key -> selection to this pass's selection map
representation = materialSystem.describeRepresentation(selection, parameterHandle, parameterRange)
requestBuilder.addMaterial(representation)
requestBuilder.addUpload(each already-declared parameter or asset upload)
```

`MaterialPreparationContext` 由execution、registry、frameSemantics、attachmentDescription、geometryLayoutIdentifier五项构造。parameterHandle通过FrameContext.createLogicalResource建立独立buffer或准备阶段已分配参数区间；consumer helper只声明shader读；ResourceUpload写由独立UploadPassHelper统一声明，避免同一Pass未初始化READ_WRITE。ResourceUpload.declaredPassIdentifier固定为图中Upload Pass ID。selection的访问由editor.finish按MaterialSelectionSnapshot统一并入，不手动重复添加。再形成ResourceUpload和representation。禁止让场景层另造binding布局。配置完成使用 `descriptionEditor.setAttachments(...)`、`replaceResourceMembers(...)`，最后 `finish(isEnabled, materialSelectionSnapshot, drawerConfigurations, estimatedTaskCount)` 返回PreparedPass。

BuildTasks取 `preparedPass.getDrawerConfigurations/getMaterialSelectionSnapshot`；通过 `resolvedPassContext.getFrameResourceView().getResolvedMaterial(selection.getSelectionIdentifier())` 得到稳定组合表示。`MaterialSelectionKey`是选择身份，`selectionIdentifier`是本次执行解析索引，二者都不是长期descriptor index。

TAA调用 `FrameContext.acquireHistoryGroup(List<HistoryRequest>)`；两个request角色为COLOR/DEPTH，wrapper自动绑定execution并写入ledger。配置保存group与各lease read/write references；getPlanDependencies/getProducerCompletions/getWritePredecessorCompletions进入本次请求/提交接续。commitSubmittedUses(group,receipt)、cancelUnsubmittedUses(group)只由协调器调用，保留实际已提交部分；单history用途仍可用FrameContext.acquireHistory，不能从helper绕过wrapper直接调用manager。

### 12.2 顺序与验收

实施：不可变数学/scene → clear/copy Drawer → GBuffer单物体 → 两材质不同shader → 零对象clear → 动态Shadow → Lighting → history初始化 → TAA → Forward透明 → optionalRT。每步先离屏，再真实FFM，再presentation，最后Mod宿主hook。

必须覆盖：光源0/1/多/删除中间ID；point六view；cascade数变化；3→5资源新旧帧并存；无shadow材质/alpha mask；冻结后热更；shader输出布局不兼容；超预算降级；viewport和scissor范围；FrameResourceView错执行；同atlas不同rect清除策略（优化）；空任务必要clear；surface失效后的候选取消；历史pre-submit reader阻止覆盖；透明稳定顺序；明显可预测场景pixel/readback比较。

每条测试明确assert输出图像或结构性效果，不只assert方法被调用。CPU模拟可测选择与顺序，真实GPU测试负责布局/绑定/输出和同步。指标收集Prepare/packet/sort/record独立时间，任何优化必须和禁用优化的像素/资源效果等价比较。

## 13. Upload Pass：准备最后、GPU执行最先

新增 `Scene/UploadPassHelper.java`、`UploadDrawerConfiguration.java`、`UploadDrawer.java`。这是参考图的显式producer，不在Realize中隐式提交GPU copy。GraphDefinition中Upload Pass的GPU定义顺序在消费者前；PreparationDependency则从每个可能产生上传需求的helper指向Upload，让它最后汇总。两种关系分别属于CPU准备与GPU资源依赖，不构成同一张图的环。

`UploadPassHelper` final字段 `long m_pass_identifier`、`RenderingLimits m_rendering_limits`；完整构造正ID、非空limits。`prepare(frameContext,descriptionEditor)`：校验pass ID；取得builder.getUploadsForPass(m_pass_identifier)的只读候选快照；每项确认uploadIdentifier唯一、目标handle/range合法、declaredPassIdentifier为本Pass；按ResourceUploadKind分支声明目标写：HOST_WRITE用ResourceUsage.HOST_WRITE，BUFFER_COPY/BUFFER_IMAGE_COPY用TRANSFER_DESTINATION，均WRITE/NONE/FULL_RANGE/STORE且实际覆盖范围经验证；同目标重叠上传只有内容完全相同可去重，否则拒绝（初版不支持同帧覆盖式多producer upload）。总byte/count checked后调用builder.sealUploadPass，构造config，再editor.finish(true,empty material selections,List.of(config),estimated count)。无uploads时可返回disabled且无访问，但不能禁用被其他可见效果要求的显式transfer。

资产入口 `MaterialSystem.prepareAssetResources(assetSnapshot,requestBuilder,uploadPassIdentifier)`在FrameCoordinator正式helper Prepare前执行并返回本次资产上传候选；mesh/texture未ready时按05已声明的fallback或延期策略处理。对象/View/Light/Shadow metadata参数由对应consumer Prepare创建请求；它们都把declaredPassIdentifier写成Upload Pass ID，自己仅声明shader读取。这里的上传目标在图编译时由独立producer初始化，不能把consumer的READ改READ_WRITE来逃避未初始化检测。

`UploadDrawerConfiguration` final字段 `List<Long> m_upload_identifiers`、`List<ResourceAccess> m_destination_accesses`、`long m_total_byte_count`。完整构造复制列表、ID去重、size非负、与预算匹配；getUploadIdentifiers/getDestinationAccesses/getTotalByteCount，getDrawerTypeIdentifier返回builtin.upload.v1，implementationRevision=1，validateImmutableSnapshot检查这些约束。配置不持byte[]副本；bytes归ResourceRequestBatch，经realize同步复制后归Native UploadPlan，避免每个Drawer再复制大纹理。

`UploadPassHelper.buildTasks`取得同执行配置，构造DrawerContext后调用UploadDrawer。`UploadDrawer`仅final `int m_maximum_uploads_per_task`（正数）；`buildTasks`从FrameResourceView取得已解析上传计划索引，在预算内按uploadIdentifier稳定顺序分块；每块调用 `RenderTaskBuilder.appendUploadTask(batchIdentifier,executionOrderKey,uploadIdentifiers,resourceUseIndices,recordingDependencyIdentifiers)`。新task kind是UPLOAD，scope=0、commandStreamIndex=-1，不伪造空BECS再让Worker猜任务含义。每项use必须属于该Pass冻结写范围。

Native消费该task只录制table拥有的copy/visibility操作：device-local目标用staging copy；host-visible直接写在Realize复制候选时已完成，但真正producer状态/可见性和receipt仍属于此任务的提交。无GPU工作时也必须沿统一submission计划证明消费者前的host写可见，不能伪造一个不存在的completion token。上传失败不发布ready资产；提交成功但后续draw失败，上传producer仍可被后帧带真实token复用。

测试：两个consumer共享一贴图只上传一次；消费者先声明读、Upload最后Prepare仍compile得到正确producer；Upload seal后新增请求被拒；同目标范围冲突拒绝；空Upload被安全裁剪；部分上传task提交仅更新对应资产；realize返回后改Java bytes不改变Native上传；upload数据从未被提交时取消释放staging且不标ready。

新增Mesh draw映射接线：SceneExtractor取得AssetSnapshot并registerAssetResources后读取该选定版本的MeshResourceMapping，将MeshDrawPart以及vertex layout/资源引用冻结进RenderObjectSnapshot；Prepare可进一步复制到配置。Drawer只从冻结对象取得getGeometryDrawPart，填DrawPacket.firstVertex/vertexCount并checked转换为命令u32；不在BuildTasks调用可变MaterialSystem.getMeshResources。首版indexHandle为空/indexCount=0，不能把源MeshPart.firstIndex当源vertex offset；source mesh保留给工具/未来RT，当前只绑定展开representation。

## 14. 显式离屏回读

新增 `Scene/ReadbackPassHelper.java`、`ReadbackDrawerConfiguration.java`、`ReadbackDrawer.java`。Helper字段 `long m_resource_node_identifier/m_provider_identifier`、`String m_output_name`、`ResourceReference m_source_reference`、`RenderingLimits m_rendering_limits`；全构造固定配置，图内source通过语义引用在Prepare解析，不能指向上一frame物理slot。`prepare`验证源image格式/维度，首版仅单mipmap、单layer、非压缩RGBA8或RGBA16_FLOAT；checked width*height*bytesPerTexel，创建ownership=TRANSIENT、memoryKind=READBACK的buffer并复用本node稳定逻辑身份；物理backing按execution隔离，ticket/table lease尚存时绝不被后帧复用或覆写。声明source TRANSFER_SOURCE READ、buffer TRANSFER_DESTINATION WRITE/FULL_RANGE/STORE；调用editor.addOutputDeclaration，kind READBACK、finalUsage HOST_READ。HOST_READ新增中立bit8192，Native在copy末对transfer write→host read做明确内存依赖。

`ReadbackDrawerConfiguration` final字段sourceHandle、destinationHandle、sourceRange、destinationRange、width/height、bytesPerTexel、outputName；字段完整m_拼写，全部getter+PreparedDrawerConfiguration三方法；构造检查destinationByteCount与extent精确一致，CPU端读取不返回Native mapped地址。`ReadbackDrawer`无跨帧成员；`buildTasks`解析frame-local image/buffer slot，调用既有 `CommandStreamWriter.appendCopyImageToBuffer(imageSlot,bufferSlot,imageLayout,aspectMaskValue,mipmapLevel,baseArrayLayer,arrayLayerCount,bufferByteOffset,copyWidth,copyHeight,copyDepth)`，opcode0x0047已有实现；包装COPY task且uses严格匹配冻结声明。读取深度或其他format时先显式转换Pass，不把不同格式bytes假解码。

调用方持NativeExecutionTicket至复制结果完成；通过 `NativeRenderingRuntime.readCompletedOutput(ticket,outputName,byteOffset,byteCount)`读取。未完成返回NOT_READY受检失败；实际producer全部完成后Native invalidate非coherent映射、同步复制到本次response，再返回独立Java byte[]；后者可在ticket关闭后继续读。分片读取每次范围受限，票据close后再读取STALE_HANDLE；缺named READBACK output拒绝，不准任意读所有frame buffers。

测试正确像素/row packing、部分切片、越界/溢出、未完成重试、producer未submit、readback时取消/close线程规则、noncoherent invalidate与allocation bounds、帧释放不改变已返回Java bytes。

**G12 首轮验收的拷贝机制（2026-11-24 所有者批准）**：首轮端到端 readback 由 runtime 在读取时执行——`VulkanFrameOutputReader` 对导出的图像做 `ATTACHMENT → TRANSFER_SRC_OPTIMAL` 屏障、`vkCmdCopyImageToBuffer` 到 host-visible staging、恢复原布局并按窗口返回自有字节；图的契约不变（显式 READBACK 输出 + `TRANSFER_SOURCE` 读声明 + `HOST_READ` 终态）。`CommandStreamWriter.appendCopyImageToBuffer`（0x0047）的 BECS COPY 任务仍是后续真实绘制图的正式通路：当前 `CommandBufferRecorder` 依赖的 `VulkanBufferTable`/`VulkanImageTable` 是拥有型（析构销毁句柄），要复用它们必须新增帧资源的借用视图，因此不在首轮验收中引入。G12的最小图使用empty GBuffer必要颜色输出→Readback Pass，真正走新动态链；用于presentation时另走ToneMapping/输出编码，不能拿alpha未定义的GBuffer颜色直接宣称可呈现。
