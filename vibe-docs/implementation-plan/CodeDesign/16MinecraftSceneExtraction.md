# 16 Minecraft 26.2 场景、几何、纹理与光照提取

> 待实施、仅文档。宿主生命周期与薄适配器归[10](10BackendPresentationMod.md)，Core场景类型归[11](11SceneAndRenderingPasses.md)，资产发布归[05](05AssetsMaterials.md)，shader/顶点布局归[12](12ShadersAndAssetFormats.md)。本章把实际Minecraft对象转换到这些契约，不新增一套Native资产管理器。首版不承诺任意第三方RenderType都兼容；不支持的可见世界内容必须在取消vanilla前使整个view回退，不能漏画后称接管成功。

## 1. 本地源码证据和版本门禁

本轮只读检查的依赖是`Mod/.gradle/loom-cache/minecraftMaven/net/minecraft/minecraft-merged-043a8b3edf/26.2/minecraft-merged-043a8b3edf-26.2.jar`。用`javap -p -s`核验签名，并对CompileTask、ModelFeatureRenderer、DefaultVertexFormat和关键发布方法检查`javap -c`字节码；这证明当前依赖结构，不证明Mixin已写好或已经运行。实施前将依赖摘要、方法描述符与关键调用数量写入hook契约测试，Minecraft/Fabric升级必须重新验证。

关键事实：26.2使用`LevelExtractor`、`EntityRenderDispatcher.extractEntity/submit`、`SubmitNodeCollector`和feature renderer链路；不能照旧版本教程假定`EntityRenderer.render(..., MultiBufferSource,...)`存在。当前`DefaultVertexFormat.BLOCK`包含Position/Color/UV0/UV2，**没有Normal**；ENTITY另外含UV1/Normal。静态chunk法线必须从四边形/三角形几何重建或在更早的模型输出阶段捕获，不得按旧固定偏移读不存在的字段。

| 已核验目标 | 精确入口 / 描述符 | 计划用途 |
| --- | --- | --- |
| `SectionCompiler.compile` | `(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;` | 复制已完成的CPU mesh，而非读取宿主GPU uber buffer |
| `SectionRenderDispatcher$RenderSection$CompileTask.doTask` | `(Lnet/minecraft/client/renderer/SectionBufferBuilderPack;)Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection$SectionTask$SectionTaskResult;` | 包裹内部compile调用，附加不可变build ticket；字节码显示compile→CompiledSectionMesh构造→上传→MeshData.close |
| `CompiledSectionMesh.<init>` | `(Lnet/minecraft/client/renderer/chunk/TranslucencyPointOfView;Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;)V` | 将本方候选copy与真实host mesh身份关联 |
| `RenderSection.setSectionMesh` | `(Lnet/minecraft/client/renderer/chunk/SectionMesh;)Lnet/minecraft/client/renderer/chunk/SectionMesh;`，private | 真正getAndSet发布后产生本方publication事件；不是compile返回就假定被采纳 |
| `RenderSection.setSectionNode/reset` | `(J)V` / `()V` | 防止同RenderSection对象/index被移动或重用后旧异步结果复活 |
| `LevelExtractor.extract` | `(Lnet/minecraft/client/DeltaTracker;Lnet/minecraft/client/Camera;F)V` | 宿主提取阶段；最终scene capture在相关GameRenderer.extract完成后进行，避免读半更新相机/光照 |
| `EntityRenderDispatcher.extractEntity` | `(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;` | 取得当前render state并关联稳定entity身份 |
| `EntityRenderDispatcher.submit` | `(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lnet/minecraft/client/renderer/state/level/CameraRenderState;DDDLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V` | 在受控CPU提取中向本方collector输出模型/feature，不向GPU提交 |
| `BlockEntityRenderDispatcher.tryExtractRenderState` | `(Lnet/minecraft/world/level/block/entity/BlockEntity;FLnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;Z)Lnet/minecraft/client/renderer/blockentity/state/BlockEntityRenderState;` | 方块实体当前状态，null合法表示无renderer |
| `BlockEntityRenderDispatcher.submit` | `(Lnet/minecraft/client/renderer/blockentity/state/BlockEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V` | 方块实体几何collector入口 |
| `Model.setupAnim/renderToBuffer` | `(Ljava/lang/Object;)V` / `(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V` | 当前ModelFeatureRenderer实际顺序为setupAnim后renderToBuffer，三个int为light/overlay/tint |
| `TextureAtlas.upload` | `(Lnet/minecraft/client/renderer/texture/SpriteLoader$Preparations;)V` | atlas generation和CPU sprite/mip副本入口 |
| `ReloadableTexture.apply` | `(Lnet/minecraft/client/renderer/texture/TextureContents;)V` | 普通纹理新CPU内容在host释放前复制 |
| `DynamicTexture.upload/setPixels` | `()V` / `(Lcom/mojang/blaze3d/platform/NativeImage;)V` | 动态像素版本更新，不保存NativeImage pointer |
| `TextureManager.reload` | `(Lnet/minecraft/server/packs/resources/PreparableReloadListener$SharedState;Ljava/util/concurrent/Executor;Lnet/minecraft/server/packs/resources/PreparableReloadListener$PreparationBarrier;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;` | reload事务，按future完成与宿主apply边界提交整个代 |
| `LightmapRenderStateExtractor.extract` | `(Lnet/minecraft/client/renderer/state/LightmapRenderState;F)V` | 复制当帧lightmap参数；原版Lightmap.render为GPU生成，不能假定有CPU图片 |
| `ClientLevel.unload/removeEntity/setSectionDirtyWithNeighbors` | `(Lnet/minecraft/world/level/chunk/LevelChunk;)V` / `(ILnet/minecraft/world/entity/Entity$RemovalReason;)V` / `(III)V` | 撤销scene owner/内容预留、更新geometry generation；不直接free Native |

`GameRenderer.extract/render/renderLevel`及关闭/resize描述符已在10列出。private target使用明确`@Mixin(targets=...)`与受限Accessor/Invoker，不能依赖反射遍历任意字段名或lambda ordinal。完整Mixin注入描述符来自上表；只对核验过的INVOKE次数声明require=1，测试不匹配时禁用接管并给出版本诊断。

## 2. 文件清单、通用规则与依赖

新主代码均在`Mod/src/main/java/BarriEww/Mod/`；为保持所有自有包PascalCase，场景相关类型置`Scene/`，Mixin置`Mixin/`。只有`MinecraftSceneExtractor.java`放Mod根，与11/10引用保持一致。每表项一个同名文件，Java类不用record。

| 组 | 文件 |
| --- | --- |
| 总协调 | `MinecraftSceneExtractor.java`；`Scene/MinecraftSceneExtractionConfiguration.java`、`MinecraftSceneExtractionOutcome.java`、`MinecraftSceneCoverage.java`、`MinecraftFeatureKind.java` |
| 稳定身份/运动 | `Scene/MinecraftObjectCategory.java`、`MinecraftObjectKey.java`、`MinecraftObjectIdentityRegistry.java`、`MinecraftMotionEntry.java`、`MinecraftMotionHistory.java` |
| chunk | `Scene/MinecraftSectionKey.java`、`MinecraftSectionBuildTicket.java`、`MinecraftCapturedSectionGeometry.java`、`MinecraftSectionPublication.java`、`MinecraftSectionGeometryRegistry.java`、`MinecraftCapturedMeshLayer.java` |
| 几何 | `Scene/MinecraftVertexAttribute.java`、`MinecraftVertexLayout.java`、`MinecraftGeometryConverter.java`、`MinecraftVertexConsumer.java`、`MinecraftGeometryCollector.java`、`MinecraftOrderedGeometryCollector.java`、`MinecraftCapturedDraw.java` |
| 材质/像素 | `Scene/MinecraftMaterialKey.java`、`MinecraftMaterialMapper.java`、`MinecraftTextureSnapshot.java`、`MinecraftSpriteSnapshot.java`、`MinecraftSpriteFrame.java`、`MinecraftTextureCaptureRegistry.java`、`MinecraftGeneratedAssetPublisher.java` |
| 光照 | `Scene/MinecraftLightingMode.java`、`MinecraftLightmapSnapshot.java`、`MinecraftLightmapGenerator.java`、`MinecraftDynamicLightCandidate.java`、`MinecraftDynamicLightProvider.java`、`MinecraftLightExtractor.java` |
| chunk钩子 | `Mixin/SectionCompileTaskMixin.java`、`SectionCompilerResultsMixin.java`、`CompiledSectionMeshMixin.java`、`RenderSectionMixin.java`；配对桥接接口`Scene/SectionCompilationCapture.java`、`SectionMeshCapture.java` |
| 宿主状态/材质/纹理钩子 | `Mixin/LevelExtractorAccessor.java`、`RenderTypeAccessor.java`、`RenderSetupAccessor.java`、`TextureBindingAccessor.java`、`SpriteContentsAccessor.java`、`SpriteAnimationAccessor.java`、`TextureAtlasMixin.java`、`ReloadableTextureMixin.java`、`DynamicTextureMixin.java`、`TextureManagerMixin.java`、`ClientLevelMixin.java` |

10已有MinecraftSceneSnapshotAdapter/GameRendererMixin等不另建重名文件，按本章补它们的调用。Accessor无自有字段，只提供本章明确需要的只读值/原有字段访问；不会把Minecraft对象送到Core或Native。宿主接口方法如`setUv`、`renderToBuffer`是外部拼写，不按本项目命名规则重命名。

GameRenderer已有public `gameRenderState()Lnet/minecraft/client/renderer/state/GameRenderState;`，优先调用它，再同步复制其public level/lightmap state；不为已公开状态额外造GameRenderStateAccessor。LevelExtractorAccessor仅在测试/覆盖判断需要private levelRenderState时使用，不重复所有public getter。

以下不可变值类型统一：所有字段`private final m_...`，完整构造逐字段输入并校验，getter为去`m_`后完整`get...`；boolean用`is...`或明确`has...`；数组clone，buffer复制为本方byte[]，集合防御复制，value equality比较全部语义字段。身份/版本>0、长度checked、字节预算先检查；不能用宿主object hashCode作为持久ID。可变registry只在其指定owner线程写，异步发布通过有界队列和明确原子代际。

## 3. 整体capture事务与覆盖判断

`MinecraftSceneExtractionConfiguration`字段：`int m_maximum_section_publications_per_frame/m_maximum_entity_count/m_maximum_block_entity_count/m_maximum_draw_count`、`long m_maximum_geometry_copy_bytes/m_maximum_texture_copy_bytes`、`MinecraftLightingMode m_lighting_mode`、`boolean m_is_shadow_candidate_expansion_enabled`。完整构造全正预算；默认不以静默截断替代失败。getters逐字段，immutable，无GPU owner。

`MinecraftSceneCoverage`字段：`Set<MinecraftFeatureKind> m_required_features/m_supported_features`、`List<String> m_rejection_reasons`、`boolean m_has_unknown_visible_material/m_has_untracked_deformation/m_is_host_overlay_contract_ready`。`isComplete()`要求required被supported覆盖、无未知材质、宿主overlay契约ready；未跟踪deformation不必禁止绘制，但禁止TAA history复用。`MinecraftFeatureKind`为`TERRAIN/FLUID/ENTITY_MODEL/BLOCK_ENTITY_MODEL/ITEM/MOVING_BLOCK/CUSTOM_GEOMETRY/WORLD_TEXT/PARTICLES/WEATHER/SKY/CLOUDS/WORLD_BORDER/OUTLINE/CRUMBLING/EMISSIVE_OVERLAY`；每项明确标记支持与拒绝，不能把空default分支当“已支持”。

`MinecraftSceneExtractionOutcome`字段：`SceneSnapshot m_scene_snapshot`可空、`MinecraftSceneCoverage m_coverage`、`RenderingFailure m_failure`可空；成功要求snapshot完整且coverage完整，失败不返回半snapshot；`requireSnapshot()`成功转移本次owner给10 adapter，失败抛RenderingOperationException；`close()`只释放尚未转移的snapshot。失败对象仍能说明哪个feature使当前view回退。

`MinecraftSceneExtractor`字段：owner `Thread m_owner_thread`、borrowed `Minecraft m_minecraft`、`AssetManager m_asset_manager`、`MaterialSystem m_material_system`、本章的section/object/texture/material/motion/light registries、`MinecraftSceneExtractionConfiguration m_configuration`、`long m_world_generation=1/m_resource_pack_generation=1/m_scene_revision=1`、`ExecutionIdentity m_last_published_execution`可空、`boolean m_is_reloading=false/m_is_closed=false`。getter只有`getWorldGeneration/getResourcePackGeneration`供生成ticket使用，generation发布到异步线程采用atomic快照，不能让Worker读整个extractor对象。

方法：

- `MinecraftSceneExtractionOutcome capture(ExecutionIdentity executionIdentity)`：owner线程、宿主extract已完成；消费有限section publications；读取稳定world/pack generation；捕获view、lightmap、实体/方块实体和所需chunk copies；转换几何/material；按texture→shader/material→mesh拓扑发布generated资产；AssetSnapshot精确pin完整依赖；调用05 `MaterialSystem.registerAssetResources(assetSnapshot)`完成纯逻辑身份登记，再由getMeshResources/getMaterialHandle取得真实ResourceHandle并构造Core对象数组及ViewSnapshot；核验coverage/generation未变；最后一次性发布SceneSnapshot、sceneRevision及motion candidate。实际Upload请求由随后FrameCoordinator的prepareAssetResources添加，本步不分配Native物理资源、不submit。任何失败关闭刚取得的asset lease，丢弃本次motion候选，保留上个完整scene索引和vanilla决策；已发布逻辑登记不伪装全局回滚，未来正常owner清理。

构造每个`RenderObjectSnapshot`时，从本次AssetSnapshot选定的精确mesh版本取得`MeshResourceMapping`，按已验证`geometryPartIndex`选择immutable `MeshDrawPart`并冻结为`m_geometry_draw_part`。同一版本的vertexBufferHandle、vertexStrideBytes、firstVertex、vertexCount必须同时匹配；expanded non-indexed表示不能使用源mesh的firstIndex/indexCount解释源buffer。后续Prepare只复用本snapshot已选版本，BuildTasks的Drawer从冻结的draw part生成`DrawPacket`，不能再查询MaterialSystem的最新mapping，否则热更新会把旧buffer与新范围拼在一起。
- `void beginResourceReload()`：pack candidate generation+1、冻结新world takeover；不改变已发布asset版本和在途snapshot。
- `void completeResourceReload(boolean isSuccessful)`：成功且全部必要atlas/model候选兼容时发布新pack代、使旧chunk/geometry候选失效、请求host重编；失败保留旧资产但本帧仍只在宿主与本方代一致时允许takeover。
- `void changeWorld(ClientLevel clientLevel)`：world generation+1；取消旧section tickets、清未来对象映射、history cut；旧snapshot/Native leases继续持有旧资产。新world尚未完成捕获时vanilla。
- `void close()`：禁capture、停止publication接受、排空本方CPU副本并关闭长期asset leases；不调用Native device destroy，物理关停由10统一完成。

10 adapter的精确实现为`extractor.capture(executionIdentity)`→校验outcome→`requireSnapshot()`，不自己再遍历Minecraft。capture失败必须发生在`chooseWorldRendering()`固定WORLD_GRAPH之前。首版不支持“缺失几个物体仍交vanilla局部画”这种未经证明的混合：两个世界depth、透明、后处理与GUI边界未对齐时整view回退FULL_FRAME宿主。

## 4. 稳定对象身份、坐标和previous transform

`MinecraftSectionKey`字段：`long m_world_generation/m_section_node`、`String m_dimension_identifier`。sectionNode使用宿主SectionPos打包值作为坐标内容，不能用RenderSection.index。`MinecraftObjectCategory`为`SECTION/ENTITY/BLOCK_ENTITY/DYNAMIC_BLOCK`。

`MinecraftObjectKey`字段：`long m_world_generation`、`String m_dimension_identifier`、`MinecraftObjectCategory m_category`、`UUID m_entity_unique_identifier`可空、`long m_block_or_section_position`、`String m_renderer_identity`、`int m_part_index`。category决定有效字段，unused字段归0/null；UUID为外部Java类型。ENTITY采用world+UUID+稳定renderer/part，BLOCK_ENTITY采用world+block position+type+part，SECTION采用world+section coordinate+layer/part。宿主数值entity ID只可辅助查找，复用后不能继承旧motion。

`MinecraftObjectIdentityRegistry`字段`Map<MinecraftObjectKey,Long> m_identifiers`、`long m_next_identifier=1`、`long m_world_generation`；`long resolve(MinecraftObjectKey objectKey)`在owner线程分配稳定正ID；`removeAbsent(Set<MinecraftObjectKey> retainedObjects)`撤未来映射不动旧snapshot；`resetWorld(long worldGeneration)`换代。ID不回绕、不用集合index，预算用configuration对象上限。

`MinecraftMotionEntry`字段：`MatrixFourByFour m_object_to_world`、`long m_geometry_content_version`、`ExecutionIdentity m_execution_identity`；`MinecraftMotionHistory`字段`Map<MinecraftObjectKey,MinecraftMotionEntry> m_published_entries`及candidate map、`ExecutionIdentity m_published_execution`。方法`beginCandidate(executionIdentity)`、`Optional<MinecraftMotionEntry> findPrevious(objectKey)`、`recordCandidate(objectKey,objectToWorld,geometryVersion)`、`commitPublishedSnapshot()`、`discardCandidate()`、`resetWorld()`。只有完整snapshot发布后commit；不能在单entity转换成功时提前推进。

场景大坐标用double计算相对view origin，再编码finite float。static chunk mesh保持section局部坐标，objectToWorld为section origin到引擎工作坐标的变换；entity collector在实体局部/已声明camera-relative空间捕获，明确转换一次，不能将PoseStack中的camera位移和objectToWorld重复应用。view origin改变需同步变换上一帧对象/视图，无法保持时cut。

ViewSnapshot的`previousTransformExecution`必须等于motion table来源的完整ExecutionIdentity。TAA再与真实history producer epoch核验；不匹配则初始化。新实体、传送、world换代、renderer拓扑变化没有可用previous时previous=current并记录无有效motion。首版模型动画直接CPU烘成新顶点，但64布局无previous vertex position，任何本帧不可跟踪deformation将当前view标cut、TAA weight0；不能仅用previous object matrix声称腿部动画motion正确。后续增加骨骼/previous vertex流需独立布局和访问声明。

与12的像素合同一致，current/previous对象矩阵及含各自jitter的view projection都取上述已发布execution来源，motion.xy编码`previousStoredUv - currentStoredUv`，TAA在`currentUv + motion.xy`采样历史，不再额外减jitter。motion.z保存前次对象投影的`expectedPreviousDepth`，motion.w保存有效性；与历史depth核验可拒绝遮挡变化，不能用当前depth代替前次投影深度。本基线没有reactive mask；任何非空透明候选令整个view的TAA weight为0。extractor不得把未发布的motion候选推进为previous，也不能以frameCounter-1猜测对应execution。

## 5. 异步chunk编译与安全publication

### 5.1 类型字段

| 类型 | 完整字段及所有权 |
| --- | --- |
| `MinecraftSectionBuildTicket` | `MinecraftSectionKey m_section_key`、`long m_section_slot_generation/m_build_sequence/m_resource_pack_generation`、`AtomicBoolean m_is_cancelled=false`；构造时捕获，序列由owner分配，异步线程只读或置cancel |
| `MinecraftCapturedMeshLayer` | `String m_layer_identifier`、`MinecraftVertexLayout m_source_layout`、`byte[] m_vertex_bytes/m_index_bytes`、`int m_vertex_count/m_index_count/m_index_element_bytes`、`PrimitiveTopology m_primitive_topology`（不可变外部枚举，只留Mod内部）、`boolean m_is_translucent`；纯CPU自有副本，索引无时空数组 |
| `MinecraftCapturedSectionGeometry` | `MinecraftSectionBuildTicket m_build_ticket`、`List<MinecraftCapturedMeshLayer> m_layers`、`AxisAlignedBounds m_local_bounds`、`long m_copied_byte_count`、`AtomicBoolean m_is_closed=false`；close恰一次归还capture预算，不销毁宿主MeshData |
| `MinecraftSectionPublication` | `MinecraftSectionKey m_section_key`、`long m_section_slot_generation/m_build_sequence/m_resource_pack_generation`、`MinecraftCapturedSectionGeometry m_geometry`可空、`boolean m_is_removed`；有几何/移除恰一种，生产者只移交本方copy |
| `MinecraftSectionGeometryRegistry` | `ArrayBlockingQueue<MinecraftSectionPublication> m_completed_publications`、owner-only `Map<MinecraftSectionKey,MinecraftCapturedSectionGeometry> m_published_sections`、`ConcurrentHashMap<MinecraftSectionKey,Long> m_latest_requested_builds`、`AtomicLong m_reserved_copy_bytes`、`long m_maximum_copy_bytes`、`AtomicBoolean m_is_accepting`；bounded producer队列，不让host worker无限等本方 |

`SectionCompilationCapture`接口无字段：`setCapturedGeometry(MinecraftCapturedSectionGeometry geometry)`、`takeCapturedGeometry()`，由Results mixin实现，take转移一次。`SectionMeshCapture`接口：`getCapturedGeometry()`、`releaseCapturedGeometry()`，CompiledSectionMesh mixin持唯一候选owner；进入Core AssetContent时复制/转移受控内容，不能两次归还budget。

### 5.2 精确hook与算法

SectionCompileTaskMixin在constructor TAIL保存本方ticket（含RenderSection当前位置、slotGeneration、world/pack generation及新buildSequence）。对doTask中唯一`SectionCompiler.compile`调用使用限定INVOKE包装/redirect：先执行原compile；返回后立即遍历Results.renderedLayers，将MeshData的vertex/index ByteBuffer按position/limit复制到本方有界存储，读取DrawState格式/数量；给Results附candidate；然后原样返回宿主Results。捕获失败只记录coverage缺口，不改变宿主返回值、不关闭宿主MeshData、不抛异常破坏vanilla编译。

CompiledSectionMesh constructor RETURN把Results中的本方candidate转移到mesh。RenderSection.setSectionMesh RETURN在真实host发布完成后读取新mesh的candidate，向registry.offerPublication；空mesh也发布清空事件。cancel/reset/setSectionNode增加slotGeneration并撤销旧ticket；不能只比较sectionNode坐标，因为同位置重新加载也可能复用。host在上传callback之后才setSectionMesh的非空路径同样处理，不能以compile SUCCESSFUL替代真正发布。

`boolean offerPublication(publication)`为非阻塞有界offer；失败关闭本方copy并标记section未覆盖，宿主继续运行。`int consumePublications(int maximumCount,long worldGeneration,long resourcePackGeneration)`只在owner线程：校验generation、latestBuildSequence、slotGeneration和当前section驻留；陈旧候选close；新候选完整转换和发布generated mesh成功后替换本方published索引，旧版本从未来需求移除。重复publication幂等，不重复增加asset pin。

`void invalidateSection(sectionKey,long slotGeneration)`立刻停止未来snapshot引用旧candidate，异步晚到结果不能复活；当前帧已冻结的旧snapshot保留正常租约。`void resetWorld(long worldGeneration)`关闭所有未提交CPU候选，排空queue并更新接受代。对queue overflow/cancel/reload等导致尚无本方geometry的可见section，coverage失败→整view回退；不把UNCOMPILED当EMPTY。

透明chunk：不能永久采用宿主某次camera排序后的index当正确新视图顺序。转换保存quad边界/中心；首版在本次capture发布generated mesh、取得AssetSnapshot之前，按当前view稳定从远到近排序并生成本次展开顶点表示，显式内容版本变化受geometry预算限制；Prepare声明所需上传，BuildTasks只使用已冻结的buffer、draw part与顺序。禁止在BuildTasks重发布geometry、临时追加上传或以缓存命中跳过透明顺序变化。原版ResortTransparencyTask不会改变顶点内容，捕获层不必把每次原版resort作为源geometry变化，但本方视图排序后的表示仍需按实际内容维护版本。

## 6. 顶点解析、拓扑和Minecraft 64字节布局

`MinecraftVertexAttribute`字段：`String m_semantic_name`、`int m_byte_offset/m_component_count/m_component_byte_count`、`boolean m_is_signed/m_is_normalized/m_is_floating_point`；从外部VertexFormatElement.name/offset/format明确转换，未知GpuFormat拒绝。`MinecraftVertexLayout`字段`int m_stride_bytes`、`List<MinecraftVertexAttribute> m_attributes`；构造验证属性范围不越stride、必要Position存在、无歧义重复semantic；`requireAttribute(String semanticName)`返回精确描述或受控失败，不猜固定offset。

`MinecraftGeometryConverter`字段final configuration，预留vertex/index/triangle scratch；方法`MeshAssetContent convert(MinecraftCapturedMeshLayer sourceLayer,List<AssetIdentifier> materials)`及内部`decodeVertex/expandTopology/rebuildNormalsAndTangents`。规则：

1. byteLength必须覆盖count*stride，index类型仅明确的16/32位，越界拒绝；原始ByteBuffer不逃逸复制点。
2. TRIANGLES逐3；QUADS按已核验宿主顺序0,1,2与2,3,0展开；TRIANGLE_STRIP奇偶翻转保持front face，TRIANGLE_FAN固定第0顶点；degenerate可显式跳过但不改其他primitive顺序。LINES/POINTS属于单独效果，不按triangle误解。
3. BLOCK无Normal时按quad/triangle叉积求法线，非平面quad按实际三角形分拆；零面积按跳过策略诊断。ENTITY已有signed normalized normal则解码并normalize。tangent由position与UV导数构造，退化UV用与normal正交的确定性备用轴；不能出现NaN。
4.保留color的4个通道、UV0、packed UV2 light与UV1 overlay。biome tint、ambient occlusion及宿主面方向烘焙亮度已经进入chunk color，不能再丢掉或二次乘同一AO。

注册独立geometry layout `MinecraftVertex64`，通用`StandardVertex48`完全保留：position float3@0、normal float3@12、textureCoordinate float2@24、tangent float4@32，packedColor u32@48（R低8/G8/B16/A24）、packedLight u32@52（原light两个16位分量）、packedOverlay u32@56（原overlay两个16位分量）、flags u32@60。flags bit0 USE_LIGHTMAP、bit1 USE_OVERLAY、bit2 HAS_BAKED_COLOR_LIGHTING、bit3 UNTRACKED_DEFORMATION，其余0。unsigned字节/半字先mask再转换，不能符号扩展污染颜色。layoutIdentifier由同一注册表稳定分配，不使用host vertex format hash。

转换最终生成05 MeshAssetContent，保留32位索引和parts；12首版vertex pulling物理实现可按正确stride64展开，不能硬写indexCount*48。展开/排序的最大byte budget提前checked；超限保留vanilla。bounds从转换后的实际position生成，不能仅用粗略section盒代替entity精细界。

## 7. 实体、方块实体和CPU geometry collector

`MinecraftCapturedDraw`字段：`MinecraftObjectKey m_object_key`、`MinecraftMaterialKey m_material_key`、`MeshAssetContent m_mesh_content`、`MatrixFourByFour m_object_to_world`、`AxisAlignedBounds m_world_bounds`、`int m_order_group`、`long m_local_order`、`boolean m_casts_shadow/m_is_deforming`；完整构造、无宿主Entity/Model引用。`MinecraftVertexConsumer`实现实际VertexConsumer，字段为预留64-byte byte buffer、当前vertex cursor/attribute mask、format policy和configuration；所有set方法写当前vertex，下一addVertex先验证上一vertex必需属性，`finish()`验证最后vertex并返回自有bytes/count。`setLineWidth`在非line converter明确拒绝，不能丢弃；外部default方法仍调用这些实现，末尾统一检查。

`MinecraftGeometryCollector`实现SubmitNodeCollector，字段：本次`MinecraftObjectKey m_object_key`、configuration/material mapper、`List<MinecraftCapturedDraw> m_draws`、`List<String> m_unsupported_features`、`long m_next_local_order`、`Map<Integer,MinecraftOrderedGeometryCollector> m_order_collectors`、临时PoseStack/VertexConsumer scratch。`order(int order)`返回绑定固定order的wrapper，不能返回同一个可变order=this而使之前返回引用被覆盖。wrapper字段仅owner与final order，所有方法转发并携order。

完整方法族取当前OrderedSubmitNodeCollector及继承Fabric接口为准，禁止只实现submitModel然后把其余当no-op。首版行为表：

| collector方法 | 实现步骤 / 不可静默忽略的条件 |
| --- | --- |
| `submitModel(model,state,pose,renderType,light,overlay,tint,sprite,... )` | copy pose；映射RenderType；按已核验ModelFeatureRenderer顺序setupAnim→renderToBuffer到本方VertexConsumer；sprite.wrap正确转换UV；立即冻结输出，不保留model/state到Native。crumbling/sheeted decal尚无对应mapper时记unsupported。共享model只在owner线程顺序使用，捕获后不改变宿主未来setupAnim调用顺序。 |
| `submitModelPart`全部重载 | 直接ModelPart.render到consumer，保留pose/normal变换、tint、sprite及overlay；不能因为接口default调用feature存储而漏拦截。 |
| `submitCustomGeometry` | 在owner线程立即调用已核验`CustomGeometryRenderer.render(PoseStack.Pose,VertexConsumer)`；回调只存在同步宿主提取期。异常、未闭合primitive或未知RenderType令coverage失败，不交Native执行。 |
| `submitItem` | 遍历提供的BakedQuad、tint和FoilType，调用外部VertexConsumer.putBakedQuad以保留26.2 packedUV解码；普通无foil可转换，foil需要独立显式overlay用途，未提供前回退。不能用旧版int[] quad格式强读新BakedQuad record。 |
| `submitBlockModel` | 遍历model parts及六向/null向quads，构造QuadInstance的color/light/overlay，调用putBakedQuad；保留tint数组和alpha语义。part materialFlags/特殊model无法映射时回退。 |
| `submitMovingBlock` | 其state仍含LevelLightEngine等宿主对象，只能在本次owner调用里通过原版block model生成流程转换，完成后复制vertex属性；不存该state进snapshot。具体ModelBlockRenderer入口须按当前jar检查后生成Invoker测试，未核验前该feature不进入supported。 |
| `submitShadow` | 原版blob shadow不能与引擎真实shadow无声明叠加；兼容模式选择明确blob converter或关闭blob并记录经配置允许的真实shadow替换，不能默认忽略。 |
| `submitNameTag/submitText` | 属世界空间text，不能当screen GUI留在host就自动覆盖正确；需要text glyph几何/纹理/透明Pass converter，未实现时当前view回退。 |
| `submitFlame/submitLeash/submitQuadParticleGroup` | 分别需要billboard/带状quad/particle实例converter；保留camera-facing变换和排序；若未实现，必填unsupported而非丢失。 |
| `submitShapeOutline/submitGizmoPrimitives/submitBreakingBlockModel` | 明确line/decal/crumbling用途；与64 triangle基线不兼容时回退。首版测试场景可关闭这些效果，但运行时必须观察required集合，不能只靠启动配置假设不存在。 |

`finish()`返回draws与coverage结果，调用后不可追加；`resetForObject(objectKey)`只在上一个对象已freeze后重用scratch。每个对象都记录最早的稳定part/order身份；材质/part结构变更时对象geometryVersion变化并使motion无效。

Entity捕获遍历`ClientLevel.entitiesForRendering()`的稳定当前线程快照。为阴影保守候选可包含camera frustum外但shadow范围内对象，不能只用LevelRenderState.entityRenderStates里已剔除的列表。对每个对象调用dispatcher.extractEntity后立即submit到collector，坐标实参遵守宿主camera-relative约定。方块实体从已发布section mesh的renderable列表与ClientLevel全局rendered集合去重，按position/type稳定排序，使用tryExtractRenderState/submit。不得在异步chunk Worker遍历live Entity/BlockEntity world。

## 8. Material映射与generated资产发布

`MinecraftMaterialKey`字段：`String m_pipeline_location`、`long m_resource_pack_generation`、`String m_texture_identifier`、`String m_sampler_policy`、`MinecraftLightingMode m_lighting_mode`、`boolean m_is_alpha_tested/m_is_transparent/m_is_culled/m_uses_lightmap/m_uses_overlay`、`int m_alpha_cutoff_code`、`long m_vertex_layout_identifier`、`String m_texture_transform_policy/m_layering_policy/m_depth_stencil_policy/m_blend_policy/m_output_target_policy`、`Map<String,String> m_shader_defines`。alphaCutoffCode是已验证阈值的准确float位表示，不是随意量化。key包含完整兼容语义，字符串只用于准备阶段；完整比较防hash碰撞，不能用RenderType.toString或pipeline.getSortKey做唯一身份。

`MinecraftMaterialMapper`字段：`Map<MinecraftMaterialKey,AssetIdentifier> m_materials`、受控`Map<String,MaterialPurpose> m_supported_pipeline_families`、texture registry、asset publisher、当前pack generation。方法`MinecraftMaterialKey describe(RenderType renderType,long resourcePackGeneration)`从RenderType.pipeline的location/ShaderDefines/depth/cull/blend等及RenderSetup的textures/useLightmap/useOverlay/textureTransform/layering/outputTarget读取；`AssetIdentifier resolveMaterial(key)`构造完整05 RenderMaterial与ShaderUsageImplementation选择；`invalidateGeneration(oldGeneration)`撤未来映射、资产lease走05正常释放。

RenderTypeAccessor读取private state；RenderSetupAccessor只读textures/transform/flags/output等；TextureBindingAccessor读取真实Identifier与sampler policy描述。**不调用RenderType.prepare()只为取texture**，它会涉及宿主dynamic transforms/GPU状态；不把GpuSampler地址带到Native，按明确已知sampler种类映射07 SamplerDescription。任意自定义supplier或ShaderDefines无法解释则拒绝该render type。

映射基线：SOLID→不透明标准用途；CUTOUT→一致alpha threshold的GBuffer+ShadowAlpha；TRANSLUCENT→Forward透明并保留顺序；emissive/eyes/glint等必须独立用途和贡献，不能把所有hasBlending=true都当同一种straight alpha。纹理路径是AssetIdentifier来源而非物理handle，同一纹理被多Material引用时回归统一canonical叶子。

`MinecraftGeneratedAssetPublisher`字段`AssetManager m_asset_manager`、`Map<AssetIdentifier,AssetLease> m_scene_owner_leases`、`Map<AssetIdentifier,Long> m_last_source_versions`；方法`AssetVersionReference publish(AssetIdentifier identifier,AssetContent content,long sourceVersion)`调用05 `publishGeneratedAsset`，仅sourceVersion变化发布，不同内容误用同版本拒绝；`AssetSnapshot snapshot(Set<AssetIdentifier> roots)`交05完整依赖闭包；`releaseAbsent(Set<AssetIdentifier> retainedIdentifiers)`关闭未来scene owner lease，不越过旧snapshot pin；`close()`同理。asset sourceVersion是本方world/pack/compile generation组合记录，不经hash截断。

发布不是直接给Native分配image。MaterialSystem随后由本次AssetSnapshot登记逻辑资源和已声明Upload请求，图的Upload Pass真实提交；NativeResourceManager才决定backing。generated路径也必须经过依赖校验、旧版本pin、热更失败保留旧版、精确资源版本release，不另建一个“动态mesh不用资产系统”的旁门。

## 9. 纹理、atlas动画与资源包reload

`MinecraftTextureSnapshot`字段：`AssetIdentifier m_identifier`、`long m_resource_pack_generation/m_content_revision`、`int m_width/m_height/m_mipmap_level_count`、`List<TextureUploadContent> m_mipmap_levels`、`boolean m_is_encoded_color/m_is_clamped/m_is_filtered`；自有RGBA字节，normal/data纹理不能使用color decode。`MinecraftSpriteFrame`字段`int m_source_index/m_duration_ticks`；`MinecraftSpriteSnapshot`字段sprite Identifier字符串、atlas rect/padding/mip数据、`List<MinecraftSpriteFrame> m_frames`、`boolean m_interpolates`、当前frame/subframe整数；source pixels全是自己的副本。

`MinecraftTextureCaptureRegistry`字段：owner map `Map<AssetIdentifier,MinecraftTextureSnapshot> m_published_textures`、候选map、`Map<String,MinecraftSpriteSnapshot> m_sprites`、`long m_pack_generation/m_next_content_revision`、`long m_reserved_pixel_bytes/m_maximum_pixel_bytes`、`boolean m_is_reload_open`。方法：

- `captureReloadable(Identifier identifier,TextureContents contents)`在apply进入时复制image和blur/clamp metadata；image可能马上由host关闭，不保存borrowed ByteBuffer。先验证dimensions/format/budget再复制。
- `captureDynamic(AssetIdentifier identifier,NativeImage image)`在upload前取得完整自有像素，setPixels换代；OverlayTexture内部DynamicTexture用明确专用asset identity登记，不凭匿名texture数字造稳定路径。
- `captureAtlas(Identifier atlasIdentifier,SpriteLoader.Preparations preparations)`要求readyForUpload正常完成，复制regions内sprite rect、contents各mip、动画frame描述，建立完整candidate atlas；同pack坐标/图像一致才发布。私有SpriteContents.byMipLevel/AnimatedTexture frames使用受限accessor，方法/字段名在测试核验，禁止跨线程借其NativeImage。
- `advanceAnimations(long hostAnimationTick)`与宿主tick边界对齐，依据frame时长及当前subframe重建dirty sprite区域；插值遵守当前素材metadata。首版发布完整一致atlas texture版本，虽复制/上传成本高但有明确预算；增量patch/backing复用作为后续需显式copy访问的优化，不能静默复写在途image。
- `beginReload/commitReload/abortReload`按整代候选处理；commit必须保证atlas新UV布局与新chunk/model内容对应。半数atlas更新而chunk仍旧UV时，不允许world takeover。
- `removeTexture(assetIdentifier)`撤future映射并关闭长期lease；旧frame descriptor仍保留原TextureAssetContent和backing。

NativeImage读取优先已核验`getPixelsABGR()`/`getPixelBytes()`，立刻复制，显式将R/G/B/A移位到引擎约定；不返回getPointer给Core或Native。透明边缘、mipmap、padding、动画帧顺序都属于内容版本。若texture仅由宿主GPU程序生成且没有CPU producer描述，首版不做未同步readback，也不借未经注册的VkImage：coverage拒绝或增加明确生成器（lightmap已有下一节实现）。

资源包reload future结束不代表所有本方generated资产已发布，也不代表异步旧chunk任务全消失。使用独立pack generation，old ticket晚到丢弃；主线程在纹理/model/mesh完整闭包就绪后才切换接管代。失败不把旧图资源销毁再尝试新图；已有在途frame用旧资产快照，随后正常退休。

## 10. 原版block/sky light与真实LightSnapshot分别处理

Minecraft的packed block/sky light是传播后的采样亮度，不是一个可枚举的真实点光源列表。不能把每个亮度非零的block自动变成带shadow的PointLight；这会重复计算光照、产生极多灯并误解遮挡。基线有三种明确模式，`MinecraftLightingMode`枚举：`COMPATIBILITY`、`COMPATIBILITY_WITH_DYNAMIC_LIGHTS`、`PHYSICAL_REPLACEMENT`。

`MinecraftLightmapSnapshot`复制当前`LightmapRenderState`的字段：`float m_block_factor/m_sky_factor/m_brightness/m_darkness_effect_scale/m_night_vision_effect_intensity/m_boss_overlay_world_darkening`，四组三分量`m_block_light_tint/m_sky_light_color/m_ambient_color/m_night_vision_color`各用11不可变数学值或长度3复制数组，`long m_content_revision`。全部finite，getter不暴露live JOML向量。来源是GameRenderState.lightmapRenderState在宿主extract完成后的快照。

`MinecraftLightmapGenerator`无跨帧可变字段，`TextureAssetContent generate(MinecraftLightmapSnapshot snapshot)`产生16×16RGBA受控自有像素。算法以本地jar的`assets/minecraft/shaders/core/lightmap.fsh`为对照：横轴block level、纵轴sky level分别取0..15；非线性亮度函数为`v/(4-3v)`；组合ambient/night-vision下界、sky与block tint贡献；再应用boss暗化、darkness及brightness调节。所有中间量finite；原shader亮度拉伸遇全黑max=0的除法必须明确定义为黑，不能产生NaN。每个256输入组合与CPU参考/原版shader读回做数值对比，不能只凭截图近似。

生成lightmap作为Asset Texture、通过Upload Pass上传，材质/Lighting用途显式声明读取。OverlayTexture同样捕获自有16×16资产，不能只保留packed overlay索引却不给shader纹理。宿主原版sky/环境lightmap与方向面亮度在COMPATIBILITY模式已经参与颜色，不再默认追加同强度太阳DirectionalLight重复加亮。

Minecraft专用GBuffer schema追加第4个颜色槽`RGBA16_FLOAT`：R=block light level，G=sky light level，B=overlay U，A=overlay V，四者均约定0..15整数值后转换float，插值规则与对应宿主shader一致；packed原始坐标在vertex阶段按明确位宽/单位解码，不能直接把0..240当0..15。chunk AO/biome tint已乘进GBuffer基色，不占该槽、也不再另乘AO。需要primitive-flat overlay的材质必须明确flat限定与pipeline接口，不能随意跨triangle混合。

`LightingMinecraft.frag`先用兼容基色/tint、lightmap与overlay恢复已声明的兼容贡献，再按配置处理真正的dynamic lights。兼容数值域与线性HDR工作域明确转换：保持已声明宿主编码下的兼容计算，随后转换到引擎线性工作域；ToneMapping compatibility路径只做所需输出编码，不再filmic二次改变原版亮度。PHYSICAL_REPLACEMENT完全切换光照模型，不能一半兼容乘光照一半物理加同一太阳却不说明。

`MinecraftDynamicLightCandidate`是11 LightSnapshot除lightIdentifier之外的同字段不可变值：lightKind、position/direction/color各三float、intensity/range/innerConeCosine/outerConeCosine、castsShadow、shadowPriority、contentVersion，另加`String m_source_key`；成员完整m_small_snake、getters按11同语义，sourceKey非空且禁止NUL，finite/范围规则一致。provider不自行分配全局light ID。

`MinecraftDynamicLightProvider`接口无字段，`String getProviderIdentifier()`、`List<MinecraftDynamicLightCandidate> captureLights(ExecutionIdentity executionIdentity,ClientLevel clientLevel)`仅owner线程同步，结果不可变；provider明确决定哪些方块/实体代表真实灯、范围、颜色、强度、shadow priority。`MinecraftLightExtractor`字段`List<MinecraftDynamicLightProvider> m_providers`、`Map<String,Long> m_stable_light_identifiers`、`long m_next_identifier=1`、configuration；`List<LightSnapshot> capture(ExecutionIdentity executionIdentity,ClientLevel clientLevel)`按providerIdentifier+NUL+sourceKey无歧义复合键分配正ID、去重、检查finite/预算并排序，providerIdentifier也禁止NUL；零灯合法。真实太阳/月亮方向来源于已提取SkyRenderState角度及明确坐标约定，不以随意世界常量代替；仅PHYSICAL模式或明确额外贡献时创建。

## 11. 不支持feature的闭合策略和后续实施任务

第一条Minecraft接管基线必须选择能完整覆盖的验证场景，并对运行时required features做检查。没有text、particle、weather等converter时，包含这些内容的view回退宿主，不可继续展示删减版世界。覆盖不是“开关说关了”，要在本帧LevelRenderState、collector和RenderType映射中观察真实需求。

扩展任务必须保持同一架构：WORLD_TEXT读取font glyph资产并生成camera-facing几何/透明Pass；PARTICLES读取QuadParticleRenderState的当前实例属性、billboard与排序；WEATHER/SKY/CLOUDS/WORLD_BORDER各提供冻结配置、几何或fullscreen Drawer及明确纹理依赖；outline/crumbling/foil是独立渲染用途或Pass。它们需要新增对应converter及像素测试才能进入supported集合。具体当前版本内部renderer签名尚未全部核验，本章不虚构方法名：实施任务第一步用本地jar输出相关FeatureRendererType、Submit record及buildGroup/prepare路径，保存描述符断言后再写hook/adapter。

不以“先保留vanilla这部分”绕过接口：如果要混合world rendering，必须新增明确外部颜色/depth交接、排序及后处理协议，通过图声明和presentation证明可组合；当前10只保证GUI overlay/FULL_FRAME fallback，不能任意把vanilla粒子与自定义world depth混合。

## 12. 失败、卸载、预算和验证矩阵

| 场景 | 必须观测的结果 |
| --- | --- |
| chunk A编译未结束，RenderSection移动到B，A结果晚到 | A的ticket代际拒绝；B不会收到A geometry；宿主编译不被本方异常破坏 |
| 两个同section build逆序完成 | 只采用最新合法且实际host发布版本；旧candidate关闭、budget归还一次 |
| publication队列满/副本预算超限 | nonblocking失败，旧snapshot稳定，当前coverage拒绝或等本方正确代；不能静默漏chunk |
| MeshData.close后继续渲染本方快照 | 本方自有bytes仍有效；无宿主ByteBuffer/NativeImage悬空引用 |
| BLOCK格式无normal、ENTITY有normal | converter分别重建/解码；斜面、反面、非平面quad、退化UV都有确定结果 |
| 同一个atlas新UV布局+旧chunk异步结果 | 不允许混代；整代ready前vanilla；旧Native帧可继续完成 |
| animated sprite插值与mip边缘 | frame/subframe和padding正确；无在途Texture覆写，截图/读回与参考一致 |
| entity ID重用、UUID变化、传送、动画拓扑变 | 稳定身份不串；无效motion使TAA初始化；previousTransformExecution与history不匹配不使用旧history |
| 生物群系tint、block light、sky light、受伤overlay | 64-byte数据完整，GBuffer第4槽与lightmap/overlay访问显式；零动态灯仍有兼容照明 |
| 自定义RenderType/foil/world text未支持 | WORLD_GRAPH决定前coverage失败，保留完整宿主world，不能只丢效果 |
| 用户退出world但Native上一帧已submit | 未来捕获停止，旧asset pins/backing/token继续到完成；无直接device destroy |
| reload失败、texture格式异常、CPU转换异常 | 候选回滚，旧published版本保留，当前宿主与本方代不一致时不接管 |

测试目录`Mod/src/test/java/BarriEww/Mod/Scene/`新增`MinecraftSectionGeometryRegistryTests`、`MinecraftGeometryConverterTests`、`MinecraftMaterialMapperTests`、`MinecraftTextureCaptureRegistryTests`、`MinecraftLightmapGeneratorTests`、`MinecraftMotionHistoryTests`、`MinecraftSceneExtractorTests`；hook反射/字节码契约在`Mod/src/test/java/BarriEww/Mod/Mixin/MinecraftSceneHookContractTests.java`，真实游戏smoke验证线程顺序、chunk卸载、resourcepack reload和world fallback。

实施顺序：签名门禁→chunk CPU copy/publication→静态纹理与generated资产→64布局与兼容lightmap→单chunk离屏→一静态entity collector→方块实体/items/动态纹理→motion/cut→覆盖拒绝路径→10的world取消与GUI-only契约→更多feature converters。每一步先有可预测像素读回再扩大coverage；性能统计记录copy bytes、publication延迟、geometry转换、atlas更新、资产发布、Prepare和Native录制，不能把宿主chunk原有异步延迟误计为Native Worker时间。

## 13. Mixin自身成员、回调与失败所有权

Mixin不是没有生命周期的配置清单；下列新增字段同样受P31约束。回调名是待实施的自有完整camelCase方法，宿主目标描述符仍按第1节固定。CallbackInfo/CallbackInfoReturnable是外部类型；这里只省略其完整包名。

| 文件 | 自有字段 / 精确操作 |
| --- | --- |
| `SectionCompileTaskMixin` | `MinecraftSectionBuildTicket m_build_ticket`；constructor TAIL `captureBuildIdentity(...)`记录ticket；`SectionCompiler.Results compileAndCapture(SectionCompiler compiler,SectionPos sectionPosition,RenderSectionRegion region,VertexSorting vertexSorting,SectionBufferBuilderPack builders)`调用原compile后复制，并在所有捕获异常路径只降级本方coverage；cancel HEAD `cancelCapture(CallbackInfo callbackInformation)`原子取消ticket。没有跨call ThreadLocal遗留。 |
| `SectionCompilerResultsMixin` | `MinecraftCapturedSectionGeometry m_captured_geometry`；实现SectionCompilationCapture set/take，take后置null；release HEAD `releaseUntransferredCapture(...)`只close仍归本Results的copy。宿主renderedLayers不改。 |
| `CompiledSectionMeshMixin` | `MinecraftCapturedSectionGeometry m_captured_geometry`；constructor RETURN从Results.take接管；实现SectionMeshCapture；close HEAD `releaseOwnedCapture(...)`幂等归还本方预算。Core generated内容已另持有自有副本/lease，不能被此close失效。 |
| `RenderSectionMixin` | `AtomicLong m_slot_generation=1`；setSectionNode/reset前`invalidatePreviousCapture(...)`递增并取消旧候选；setSectionMesh RETURN `publishAcceptedGeometry(SectionMesh newMesh,CallbackInfoReturnable<SectionMesh> callbackInformation)`提交完整publication，不能把返回的oldMesh当newMesh。 |
| `TextureAtlasMixin` | `long m_capture_generation`；upload HEAD `captureAtlasCandidate(Preparations preparations,CallbackInfo...)`复制，RETURN `publishAtlasCandidate(...)`仅标宿主apply完成；最终整包commit仍由extractor决定；close/clearTextureData撤未来owner。 |
| `ReloadableTextureMixin` | `long m_capture_content_revision`；apply HEAD `captureTextureContents(TextureContents contents,CallbackInfo...)`先复制，RETURN `acceptTextureContents(...)`发布本方候选；捕获失败标coverage，不能提前close contents。 |
| `DynamicTextureMixin` | `AssetIdentifier m_capture_identifier`可空、`long m_capture_content_revision`；由TextureManager.register或OverlayTexture专用登记绑定identity；upload HEAD复制当前getPixels；setPixels/close撤或换代。没有identity的GPU-only动态纹理不强造地址式资产ID。 |
| `TextureManagerMixin` | `long m_reload_generation`；reload HEAD开启候选，RETURN对返回CompletableFuture添加有界completion通知，所有owner mutation再调度到render线程；future异常只abort候选，不在loader线程发布资产。register/release回调维护Identifier映射，不取代host注册逻辑。 |
| `ClientLevelMixin` | 无长期GPU字段；unload/removeEntity/setSectionDirty系列回调只更新scene generation/owner需求；读live world仅宿主线程，不直接调用Native release/backing destroy。 |

Accessors只暴露必要字段的准确类型：RenderType→RenderSetup；RenderSetup→textures/useLightmap/useOverlay/textureTransform/layeringTransform/outputTarget；TextureBinding→Identifier与明确sampler来源；SpriteContents→NativeImage[]与animation metadata；SpriteAnimation→frame/subFrame及frame序列。数组/宿主对象只在复制方法的同步范围借用，不通过getter交Core长期持有。私有嵌套类型无法从Mod Java直接命名时，使用独立只读桥接接口返回规范化本方值，不能把不可访问类型写进无法编译的公开方法。

所有hook共同失败规则：Mixin目标结构不匹配→加载/契约测试失败并禁用新模式；本方capture预算或转换失败→标记coverage、保持宿主行为；宿主原方法本身抛异常→不吞其异常、不假装本方成功。不能把“保证vanilla继续”实现为catch(Throwable)后继续使用已损坏的宿主结果；仅隔离本方复制/转换步骤的可恢复失败。
