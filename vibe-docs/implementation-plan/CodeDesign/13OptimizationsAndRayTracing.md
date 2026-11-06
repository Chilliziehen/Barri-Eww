# 工作计划—代码设计：缓存、并行、别名、特化与光追

> 所有优化在动态基线验收之后实施。其“关闭”是正确运行方式，不是错误回退。每项单独记录收益、额外内存、命中条件与失效原因；任何缓存命中不免除本次状态/同步实例化。设计思路见04与执行思路03。

## 1. 文件与实施分组

Java根 `Core/src/main/java/BarriEww/Core/Rendering/Optimization/`：`FramePlanCache.java`、`FramePlanCacheKey.java`、`FramePlanCacheEntry.java`、`MemoryAliasPlanner.java`、`MemoryAliasAssignment.java`、`ParallelPreparationScheduler.java`、`SpecializedExecutionKernel.java`、`ExecutionKernelSpecializer.java`、`ExecutionKernelClassLoader.java`、`ExecutionKernelArtifact.java`、`OptimizationMetrics.java`。

Native根 `Native/include/BarriEww/Rendering/Optimization/`与`Native/src/Rendering/Optimization/`：`LocalCommandCache`、`LocalCommandCacheKey`、`LocalCommandCacheEntry`、`BindlessDescriptorTable`、`BindlessSlotLease`、`MemoryAliasAllocator`，LocalCommandCache/BindlessDescriptorTable/MemoryAliasAllocator有独立.hpp/.cpp；Key/Entry/BindlessSlotLease/CommandLease是header-only值或短RAII包装，方法inline。跨队列扩展修改08的SubmissionCoordinator/CompletionTracker/ResourceStateTracker，不创建第二个提交管理器。

RayTracing独立放 `Core/.../Rendering/RayTracing/` 和 `Native/{include/BarriEww,src}/Rendering/RayTracing/`，类型详见第7节。所有新类型与成员使用完整词，不在类名使用BLAS/TLAS/SBT等缩写。

## 2. FramePlanCache

`FramePlanCacheKey` final字段：`long m_definition_revision`、`byte[] m_canonical_access_digest`、`byte[] m_resource_description_digest`、`byte[] m_attachment_digest`、`byte[] m_output_effect_digest`、`byte[] m_capability_digest`、`long m_extension_revision`、`long m_compiler_revision`。完整构造clone所有digest，固定32bytes；getter返回clone或受控readonly。key包含**影响分析结构**的数据，不包含physical handle、frameSlot或每次token。hash只是桶索引，命中还比较canonical输入完整字节或无碰撞的结构相等，不能仅以SHA前64位判正确。

`FramePlanCacheEntry`字段final key、`byte[] m_canonical_structural_input`（完整canonical结构字节，防御复制，不pin整个SceneSnapshot/资产像素）、`FramePlanTemplate m_structural_plan`（不含执行特有事实）、`long m_estimated_byte_size`；可变 `long m_last_access_sequence`、`int m_active_lease_count`，协调线程写。新增 `FramePlanTemplate.java`：字段passes/resources/dependencyEdges/lifetimes/synchronizationTemplates/outputDeclarations全部immutable；不存executionIdentity、实际token和FrameResourceView。`instantiate(ExecutionIdentity)`创建当前FramePlan，外部状态等待仍在realize/submit接续。

`FramePlanCache`字段final maximumEntryCount/maximumByteCount，mutable LinkedHashMap key→entry（访问顺序）、usedByteCount/hitCount/missCount/evictionCount；协调线程独占。方法：

- `Optional<FramePlanCacheLease> find(FramePlanCacheKey,FrozenGraph)`：先key桶后full structural equality，true增加lease和命中计数；缺失不分配昂贵计划；effect/queue/config/范围任何变化不匹配。
- `void insert(key,graph,template,long byteSize)`：完整candidate构造和预算检查后发布；先驱逐没有活lease的最旧entry，容量仍不足则不缓存，不影响基线执行。
- 包内 `void release(FramePlanCacheEntry)`：checked减lease，最后lease释放允许下次驱逐；不触发GPU对象释放，因为该缓存不应持GPU对象。
- `void invalidateExtension(long extensionRevision)`：标记不再供新执行，活entry等lease退出；`close()`停止命中、检查活lease，释放纯CPU数据。

新增 `FramePlanCacheLease.java`：final owner/entry、boolean m_is_closed=false；包内构造先增加entry lease，`getTemplate()`关闭后失败，`close()`owner线程幂等，调用owner.release(entry)一次。find返回独立lease而不是同一个template引用，防止两个使用者共用对象时重复归还无法分辨。

测试：只参数数值变命中，集合/附件/用途变失效；physical generation变仍可分析命中但绑定更新；同结构不同external layout必须产生不同当前barrier；hash强制碰撞不误命中；空图/副作用/跨队列等价。

## 3. LocalCommandCache

Key字段：executorImplementationRevision、commandSchemaRevision、pipelineIdentifier及generation、bindingPlanIdentifier及generation、geometryBackingIdentifiers/versions、attachmentViewIdentifiers/versions、renderingScopeSignature、embeddedParameterDigest、viewport/scissor、deviceGeneration、commandPoolGeneration、orderCompatibilityDomain。全部完整 `m_...`，构造immutable。buffer内容可更新只有在命令没有嵌入相关值且更新同步正确时才不使key失效；buffer地址/offset变必须失效。

Entry字段：`LocalCommandCacheKey m_key`、`VkCommandBuffer m_command_buffer`、`shared_ptr<WorkerRecordingContext> m_context_owner`、`vector<BackingLease> m_resource_leases`、binding/pipeline leases、`vector<CompletionToken> m_pending_completions`、`bool m_is_accepting_new_users=true`、`uint32_t m_active_recording_users=0`。Cache字段uint32_t m_maximum_entry_count、uint64_t m_maximum_byte_count、unordered_map<LocalCommandCacheKey,shared_ptr<LocalCommandCacheEntry>> m_entries、vector<shared_ptr<LocalCommandCacheEntry>> m_retiring_entries、thread::id m_owner_thread、uint64_t m_cache_hit_count/m_cache_miss_count/m_eviction_count=0；统计通过14的诊断值导出，不引用Java OptimizationMetrics类。全部owner线程写，key相等比较覆盖全部字段。

方法 `acquire(key, executionIdentity)->expected<CommandLease,CacheMissReason>`（新增 `CommandLease.hpp` 值owner包装，字段entry+executionIdentity，一次close/release），先key匹配再后端复用合法性检查。初版禁SIMULTANEOUS_USE；同一cached buffer尚pending时不得再次submit，选择动态录制或每frame slot独立cacheentry。不能因为命中就reset正在使用的command pool。

`publish(key,recordedResult)`仅record成功、引用集合已冻结、scope可复用且所有lease完整时；cache失败时仍可按普通结果提交。`recordSubmittedUse(commandLease,token)`成功submit后挂token，并委托manager记录捕获资源；`invalidate(reason)`拒绝新lease但不销毁；`collectRetired(completionTracker)`所有CPU/cache users退出且pending token完成才free/reset；`close`同drain协议。驱逐不通过裸VkCommandBuffer地址向旧结果回写失效状态。

至少测试：开/关缓存画面等价；命中但跨帧RAW/WAR仍正确；descriptor/viewport/attachment/geometry变化各自失效；同buffer pending拒绝复用；device lost隔离；pool generation重置后旧entry永不命中。整图预录矩阵不属于该缓存键。

O02必须同时修改08 TaskScheduler的context拥有方式：基线vector<unique_ptr<WorkerRecordingContext>>在启用局部缓存实现时改为vector<shared_ptr<WorkerRecordingContext>>，create入口同改；不是从unique_ptr借用裸指针构造第二个shared_ptr。WorkerRecordingContext新增uint32_t m_cache_pin_count=0及owner线程`retainCachedCommands/releaseCachedCommands`，entry发布前retain，安全退休后release；reset/close要求无录制用户、无pending GPU、cache pin为0。关闭顺序先禁止新缓存lease→retire/等完成→清缓存引用→停止TaskScheduler/关闭context池。context真正Vk对象销毁在其owner执行明确close，shared_ptr最后析构只清CPU壳或断言已close，不在任意线程直接VkDestroy。此修改属于O02，基础动态路径仍用08原始独占拥有实现。

## 4. BindlessDescriptorTable 与并行 Prepare

Bindless表字段Native：layout/device generation、page generation、VkDescriptorPool/Set、capacity、freeSlots、slotGeneration数组、slotBackingLeases数组、各slot lastUse、pendingRetire列表。`allocateSlot(ResourceViewBacking,std::shared_ptr<SamplerBacking>)->BindlessSlotLease`先确认descriptor indexing及所需flags实际开启，分配槽并保活；`BindlessSlotLease`字段tableGeneration/slotIndex/slotGeneration/backingLease，getter不暴露永久asset identity。

`releaseSlot`只撤销未来引用，实际slot不得在旧shader仍可索引时覆写；`recordSubmittedReachableSet`登记shader保守可达slot集合，dynamic indexing不能省访问；`collectRetired`完成后generation++再free；溢出隔离。首版无需update-after-bind，按frame只读table分页更易正确；启用update-after-bind也不允许修改仍可能被GPU读取的同slot内容。

`ParallelPreparationScheduler`字段：ExecutorService m_executor、RenderingLimits、不可变extension metadata、每execution独立dependency state、taskgroup。`prepare(GraphDefinition,FrameContextFactory)`仅当helper声明线程安全、resource provider写集不冲突且CPU准备依赖可拓扑调度时并行；默认所有未知扩展串行。每helper使用私有DescriptionEditor，不共享mutable list；结果由协调线程按稳定pass顺序合并/提交，不按完成先后决定resource member顺序。

复用01 `Graph.PreparationDependency`（不得在Optimization重复定义），新增 `FrameContextFactory.java`接口（createForPass(long passIdentifier)->FrameContext），字段/构造/getters不可变；不同于GPU read/write边。发生一个失败：停止发布尚未开始任务、requestCancellation、join所有已接受任务、回收候选及identity ledger；不能只取消Future就认为回调已停止。预算/取消/unknown exception测试与串行Prepare结果对照。

## 5. 内存别名

`MemoryAliasAssignment` final字段resourceHandle、allocationGroupIdentifier、byteOffset、byteSize、alignment、firstUsePassIdentifier、lastCompletionDomain、previousOccupantHandle（可空）。描述共享物理存储，不能让两个独立resource identity不经图分析偷偷指同一memory。

`MemoryAliasPlanner.plan(FramePlan,DeviceCapabilities)->List<MemoryAliasAssignment>`：只选TRANSIENT、无external/history/cache pin、兼容memory type/usage/creationflags、内容可以重新初始化的资源。基于DAG happens-before检查old全部使用结束→new首次使用，而非线性topologicalIndex不重叠；无法证明就不别名。先按需求字节降序，寻找已完全先行且满足alignment的group，检查group最大size，生成显式alias boundary同步。复杂度首版O(R²*(reachability lookup))；预算内建立bitset transitive reachability，否则回退不别名。

`MemoryAliasAllocator`字段device/generation、group allocation owners、offset map、active lease map、retirement queue；`realizeAssignments`在创建所有资源前完整验证兼容，VkImage必要alias create flags；Image/buffer绑定同memory时ownership为group，单resource析构不free共享memory；`releaseGroup`必须所有成员CPU/GPUlease结束。使用后内容是否有效由图初始化规则判定，不能继承前occupant残像。

测试并行compute重叠、不同queue无HB、first-read未初始化、不同alignment/memory type、depth/color别名、一次创建失败整grouprollback、资源别名计划关闭等价。内存节省需扣除grouppadding与退休峰值。

## 6. 运行时特化（不预录整图）

Java25可使用正式的 [Class-File API](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/classfile/ClassFile.html) 生成稳定调用模板。此处选择该API，避免新增ASM库；如后续坚持ASM，单独记录实现替换，不改变本节产物/生命周期协议。

`SpecializedExecutionKernel`接口无字段：`PreparedPass prepare(FrameContext,RenderingDescriptionEditor) throws RenderingOperationException`、`void buildTasks(PreparedPass,ResolvedPassContext,RenderTaskBuilder) throws RenderingOperationException`、`long getImplementationRevision()`；只特化稳定类型、layout和调用点，不把资源数量、物理句柄、当前材质状态变成永久常量。

`ExecutionKernelArtifact`字段final definitionDigest/extensionVersionDigest/interfaceVersion/generatedClassName/classBytes/requiredCapabilities，mutable activeExecutionLeaseCount/acceptingNewExecutions（owner协调线程）。`ExecutionKernelClassLoader extends ClassLoader`字段artifact、closed标志；`defineKernel(byte[])`先ClassFile.verify/结构白名单、类名包匹配、无意外静态全局引用，再defineClass；`closeForNewExecutions()`只停止新引用，不强制卸载正在回调的class；最后lease退出时丢所有强引用交GC，GC不是GPU完成。

`ExecutionKernelSpecializer`字段模板工厂注册表、boundedartifactcache、compilerRevision、parentLoader。`specialize(GraphDefinition,ExtensionTypeMetadata)->ExecutionKernelArtifact`：生成只委托已注册安全helper类型的代码，稳定参数编码offset内联、动态count仍从Frozen/Prepared读；验证class bytes、实例化、与解释路径在小场景比对后发布；失败回退手写helper，不发布半成品。

生成代码具体方法体模板：prepare先调用目标helper.prepare；buildTasks校验PreparedPass实现version后按已注册Drawer类型分派，传同一FrameResourceView；不在常量池存本帧MemorySegment、Vk handle、globallatest。数字常量仅是schema offset/固定descriptor slot/type ID的已验证版本。生成产物key覆盖compiler/extension/schema，不仅graph JSON hash。实际JVM机器码由JVM管理，本系统不做未经约定的本地可执行内存管理。

测试：生成类校验失败、未知扩展、同图不同extensionrevision、ClassLoader卸载时在途任务、库Arena关闭顺序、无特化输出/任务效果等价、JIT编译冷启动成本分别计量。不能把每帧生成新类作为动态资源解决方案。

## 7. RayTracing 全链候选设计

实现前置：完整动态资源/描述符/跨帧/普通渲染已通过。启用条件必须检查实际开启的buffer device address、acceleration structure、ray tracing pipeline及其依赖，不能仅看扩展支持名。[Khronos光追指南](https://docs.vulkan.org/guide/latest/extensions/ray_tracing.html)区分加速结构构建与trace pipeline，计划也分别建producer。

Java新增类型：`AccelerationStructureDescription`（implements ResourceDescription）、`AccelerationGeometry`、`RayTracingInstance`、`RayTracingSceneSnapshot`、`AccelerationStructurePassHelper`、`RayTracingPassHelper`、`RayTracingDrawerConfiguration`、`RayTracingDrawer`、`ShaderBindingTableDescription`。Native镜像值头仅包含AccelerationStructureDescription、AccelerationGeometry、RayTracingInstance、ShaderBindingTableDescription、RayTracingPipelineDescription、RayTracingShaderGroup、RayTracingDeviceCapabilities，不创建Native Helper/Drawer/SceneSnapshot镜像。Native行为类为 `AccelerationStructureBacking`、`AccelerationStructureBuilder`、`RayTracingPipelineBacking`、`RayTracingPipelineCache`、`ShaderBindingTableBuilder`、`RayTracingCommandRecorder`。

扩展ResourceKind加入ACCELERATION_STRUCTURE、新ResourceUsage ACCELERATION_BUILD_INPUT/ACCELERATION_BUILD_WRITE/ACCELERATION_READ/SHADER_BINDING_TABLE_READ；ShaderStage增加RAY_GENERATION/MISS/CLOSEST_HIT/ANY_HIT/INTERSECTION/CALLABLE。分别版本化registry解码、访问映射、资源请求、pipeline与命令，不把AS仅登记成普通buffer而遗漏对象读写与其父存储生命期。

| 类型 | 精确字段与生命周期 |
| --- | --- |
| AccelerationGeometry | vertex/index canonical reference、vertexCount/indexCount/stride/format、isOpaque、contentVersion；immutable，持logical引用，由mesh资产版本保活 |
| AccelerationStructureDescription | structureLevel(BOTTOM/TOP)、maximumPrimitiveCount、buildPreference、isUpdateAllowed、ownership、usage；immutable，size由Native查询，不估算固定bytes |
| RayTracingInstance | stableObjectIdentifier、bottomLevelHandle、transform(3×4 float)、mask(8bit)、customIndex(24bit)、shaderRecordOffset(24bit)、flags；每执行冻结，检查宽度不能截断 |
| RayTracingSceneSnapshot | executionIdentity、geometry list、instance list、materialSelectionSnapshot、contentRevision；只读，不保留宿主实体 |
| AccelerationStructureBacking | VkAccelerationStructureKHR、BackingLease storage、deviceAddress、description、buildGeneration、lastBuildToken、lastUses、isContentValid；Native owner创建/退休，句柄销毁先于storage释放 |
| AccelerationStructureBuilder | device dispatch、scratch allocator、buildDescription scratch、budget；owner线程准备，Worker只读具体buildplan |
| ShaderBindingTableDescription | pipelineIdentifier/generation、rayGenerationGroup、missGroups、hitGroups、callableGroups、recordInlineBytes；immutable，group必须存在且stage匹配 |
| RayTracingPipelineBacking | VkPipeline、layoutLease、stageModule digest、groupDescriptions、maxRecursionDepth、generation、lastUses；命中条件完整，不复用graphics pipeline |
| ShaderBindingTableBuilder | handleSize/handleAlignment/baseAlignment/maxStride、uploadAllocator；初始化来自device property，不能硬编码32/64 |
| RayTracingDrawerConfiguration | sceneSnapshot、topLevelHandle、output handle、input color/depth/normal handles、shaderBindingTable request、width/height/depth=1；Prepare冻结 |

以上字段均加 `m_` small_snake，Java/c++值类构造验证、每字段完整getters，不省略字段寿命。Builder方法：

- `queryBuildRequirements(description,geometry)->BuildRequirements`（新增值类型，accelerationByteSize/buildScratchByteSize/updateScratchByteSize/alignment）调用vkGetAccelerationStructureBuildSizesKHR并验证limits。
- `prepareBuild`选择新backing或合法refit；顶点数量/topology/格式与创建flag不兼容必须rebuild；scratch必须独占本次并发build范围，已提交build前不可复用。
- `recordBuild(commandBuffer,buildPlan)`只消费已验证buffer地址/范围，record vkCmdBuildAccelerationStructuresKHR；build写→trace读需显式barrier，跨queue还需semaphore和ownership。
- `commitBuild(receipt)`真实接受后登记producer；GPU完成前内容可安排依赖消费但不能无等待读取；失败不把new generation标有效。
- `createPipeline(description)`先模块、组、layout，再vkCreateRayTracingPipelinesKHR，失败反序rollback；recursion与stack需求对照device limits。
- `buildShaderBindingTable(description)`取得group handles；recordStride=alignUp(handleSize+inlineBytes,handleAlignment)，每region start alignUp(baseAlignment)，rayGeneration region size=stride；单recordStride必须<=maxShaderGroupStride；各region size及总长度分别checked并受目标buffer/上传预算限制；拷贝到已声明上传buffer，trace依赖上传producer；保存pipeline generation防止热更后旧handle仍用。
- `recordTrace(commandBuffer,validatedTask)`绑定pipeline/descriptor/SBT regions，维度limits检验后vkCmdTraceRaysKHR；GPU使用所有material/geometry/AS/SBT/storage的保守可达集合。

命令格式使用独立0.3候选，具体payload与请求表见第9节。Graph执行域使用COMPUTE表示无attachment的可编程工作，Native仍要求当前queue支持对应build/trace命令；不凭空添加未定义的RAY_TRACING域。RenderTaskKind保留RAY_TRACING且必须在0.3能力协商成功后才接受。

Shader新增 `Native/shaders/Rendering/Reflections.rgen`、`Environment.rmiss`、`MaterialClosestHit.rchit`、`MaterialAlpha.rahit`。ray generation从GBuffer重建起点/方向并避自相交epsilon；miss返回声明环境；closestHit读取已声明vertex/material集合计算基础反射；anyHit透明遮罩按与GBuffer相同alpha规则ignoreIntersection。输出写独立HDR纹理，再由显式组合Pass进入TAA；不得对同color非法read/write feedback。降噪初版使用可关闭的时空filter，若未实现不宣称无噪声效果。

验收：一个triangle hit/miss readback；更新transform只重建/更新top层；mesh topology变化bottom rebuild；scratch并发隔离；SBT alignment各设备合法；shader hotreload失效；AS部分提交失败；不存在RT能力时整个效果在Prepare前关闭并重新声明资源，不发unsupported命令；仅CPU模拟不算RT硬件验收。

## 8. 指标与禁止的优化捷径

`OptimizationMetrics`字段long hit/miss/invalidations/evictions/liveByteCount/retiredByteCount/generatedClassCount、各失效原因枚举计数数组；owner阶段汇总，Worker使用私有计数器后合并，禁止逐draw共享atomic热点。方法`recordHit/recordMiss/recordInvalidation/recordMemorySnapshot/snapshot/resetForNewWindow`有明确采样窗口，snapshot是不可变统计值。不是每帧reset lifetime峰值，不能只展示命中率不展示成本。

所有优化任务以正确基线对照：计划效果、图输出、实际资源访问、取消与退休均等价。可选择更保守同步，但不可缺依赖；可多保留资源，但必须有预算与最终回收；不可用“只在Release关闭验证”掩盖越界、未声明shader访问或尚未提交的token等待。

## 9. 光追协议逐字节候选与实现步骤

本节是独立未来BECS0.3和runtime envelope minor扩展的候选，不改变09的0.2基线。实现任务必须先登记新值、同时更新Java writer/Native validator/decoder/recorder与golden，能力响应只有全部通过才宣告。所有整数小端、区间与padding沿09；禁止使用Java地址/VkDeviceAddress作请求字段。

新增runtime sections：`RAY_TRACING_GEOMETRIES=256` stride128、`ACCELERATION_STRUCTURE_REQUESTS=257` stride176、`RAY_TRACING_SHADER_GROUPS=258` stride32、`SHADER_BINDING_TABLE_REQUESTS=259` stride160。对应Java `RayTracingRequestWriter.java`、Native `RayTracingRequestDecoder.hpp/.cpp`，由主request writer/decoder按已协商minor调用；未知required section拒绝。旧minor不能忽略这些section后继续执行任务。

| 记录 | 字段与offset（记录起点） |
| --- | --- |
| Geometry128 | vertexHandle32@0、indexHandle32@32（全0表示无索引），vertexByteOffset u64@64、indexByteOffset u64@72、vertexCount u32@80、indexCount u32@84、vertexStrideBytes u32@88、positionFormat u32@92、indexType u32@96（NONE/UINT16/UINT32显式编码）、geometryFlags u32@100（bit0 OPAQUE，其余0）、maximumPrimitiveCount u32@104、reserved @108..127=0 |
| AccelerationStructureRequest176 | targetHandle32@0、sourceHandle32@32（无source全0），instanceBufferHandle32@64（BOTTOM全0），sourceDescriptionRevision u64@96、sourceContentVersion u64@104、instanceByteOffset u64@112、level u32@120（BOTTOM1/TOP2）、buildMode u32@124（BUILD1/UPDATE2）、firstGeometry/count u32@128/132、firstInstance/count u32@136/140、buildFlags u32@144（bit0 ALLOW_UPDATE、bit1 PREFER_FAST_TRACE、bit2 PREFER_FAST_BUILD，后两互斥）、maximumPrimitiveCount u32@148、reserved@152..175=0 |
| ShaderGroup32 | pipelineRequestIdentifier u64@0、groupIndex u32@8、groupType u32@12（GENERAL1/TRIANGLES_HIT2/PROCEDURAL_HIT3）、generalStageIndex u32@16、closestHitStageIndex u32@20、anyHitStageIndex u32@24、intersectionStageIndex u32@28；未使用stage=0xFFFFFFFF，合法组合逐项验证 |
| ShaderBindingTableRequest160 | requestIdentifier u64@0、pipelineRequestIdentifier u64@8、firstRayGenerationGroup/count u32@16/20（count=1）、firstMiss/count u32@24/28、firstHit/count u32@32/36、firstCallable/count u32@40/44、inlineDataBlobOffset u64@48、inlineDataByteCount u32@56、recordInlineStride u32@60、targetBufferHandle32@64、targetBufferRange40@96、uploadIdentifier u64@136、uploadPassIdentifier u64@144、reserved u64@152=0。group索引数组引用09 IDENTIFIERS，inlineData引用已声明上传bytes段；每record固定同inline stride，首版0 |

Geometry的positionFormat限定实际支持格式，vertexByteOffset指向position首元素；checked计算最后一次访问范围，index最大值由资产验证并Native按buffer范围/声明保护。源AS精确version必须存在于本次frame选定版本表，不能按sourceHandle查全局latest；UPDATE允许source==target logical handle但物理读取/写入仍必须满足版本与同步。首版实现BUILD，UPDATE capability单独置false，随后专项实现refit再置true，不能把UPDATE默默变BUILD却保留旧content宣称。

TOP的instance buffer不是用户直接提供任意device address数组。新增 `RayTracingInstanceWriter.java` 写纯逻辑Instance96：bottomHandle32@0、transform float[12]@32..79、customIndex u32@80、mask u32@84、shaderRecordOffset u32@88、flags u32@92。新增section `RAY_TRACING_INSTANCES=260` stride96；TOP请求的instanceBufferHandle指图中已声明的实例上传buffer，instanceByteOffset指其目标偏移，firstInstance/count引用本section；TOP的geometry字段为0，BOTTOM的instance字段为0。Native用已解析bottom backing地址构造真正VkAccelerationStructureInstanceKHR。0.3 ResourceUpload新增明确payload kind `RAY_TRACING_INSTANCE_REFERENCES=1`（RAW_BYTES=0），使用独立UploadPayload记录32bytes：uploadIdentifier u64@0、kind u32@8、firstInstance/count u32@12/16、reserved@20..31=0，新增section261；与09上传记录的ID精确匹配，该上传不使用RAW_BYTES，byte count等于instanceCount*64（Vulkan实例结构尺寸，由static_assert校验）。所有bottom引用在Freeze已声明，Native只替换地址，不增加资源效果；仍由图中的UPLOAD producer录制copy，Realize不提交。

BuildPlan由realize生成：`AccelerationStructureBuildPlan.hpp` fields target/source backing lease、geometry backing leases、instance buffer lease、scratch lease及offset/size、mode、driver build structs（指针指向plan自有稳定数组）、resourceUseIndices、required producer tokens。`AccelerationStructureBuildPlan` move后必须修正内部driver pointers或采用地址稳定owner，不让std::vector移动使vk结构悬空。每plan只有本execution消费；scratch租约从录制到GPU完成，CPU录制结束不释放。

新增命令，偏移相对command起点，沿原8-byte header：

| opcode候选 | byteSize及payload | 校验/执行 |
| --- | --- | --- |
| BuildAccelerationStructure `0x0080` | 16；buildPlanSlot u32@8、reserved u32@12=0 | slot来自当前frame AS plans，target/source/geometry/scratch uses与task冻结访问一致，调用recordBuild；不能在命令里修改geometryCount或地址 |
| TraceRays `0x0081` | 32；shaderBindingTableSlot u32@8、width/height/depth u32@12/16/20、reserved u64@24=0 | SBT属于已绑定RT pipeline generation，维度乘积checked且<=device limit；按Native计划四region执行vkCmdTraceRaysKHR |
| BindRayTracingPipeline `0x0082` | 16；pipelineSlot u32@8、reserved u32@12=0 | pipeline kind必须RT，绑定VK_PIPELINE_BIND_POINT_RAY_TRACING_KHR |

0.3下BindResourceBindings的bindPoint新增3=RAY_TRACING，0.2遇3仍拒绝。PushConstants stageMask新增明确RT stage位，不能复用graphics bit。ShaderBindingTablePlan（Native新.hpp/.cpp）字段 backingLease、pipelineLease、四个`VkStridedDeviceAddressRegionKHR`、uploadProducer、generation；region值来自设备对齐属性和自有buffer地址。0组region必须address/stride/size全0；raygen size=stride，其他size是stride整数倍；所有region在buffer内且deviceAddress+offset无溢出。Byte payload没有SBT地址，因该地址随backing变化。

Java writer `writeGeometry/writeAccelerationStructureRequest/writeShaderGroup/writeShaderBindingTableRequest/writeInstance`每方法接受不可变类型+MemorySegment+offset，检查全部域、预先算长度、写reserved0，不分配GPU。Native decoder `decodeGeometries/decodeAccelerationRequests/decodeShaderGroups/decodeShaderBindingTables/decodeInstances`先一次验证全部跨section引用，再构造owned输入；失败不提交。Recorder新方法 `recordBuild/recordBindPipeline/recordTrace`仅处理已验证plan，所有device函数指针在runtime创建解析，缺symbol不进Worker。

黄金文件新增 `TestData/RenderingProtocol/RayTracingRequest.Version1.bin`、`TestData/CommandStream/BuildAndTrace.Version0.3.becs`；Java写同字节，Native验证同字节；损坏source version/group stage/instance bit宽/stride/range/未知opcode均拒绝。硬件用一triangle hit/miss和可控transform readback；只通过golden不启用runtime RT capability。

## 10. 优化支持类型的完整约束

`Native/Rendering/Optimization/CacheMissReason.hpp`枚举：NOT_FOUND、INPUT_CHANGED、RESOURCE_GENERATION_CHANGED、PENDING_EXECUTION、BUDGET_EXCEEDED、DEVICE_CHANGED、EXTENSION_CHANGED；只诊断，无分配。`FrameContextFactory.createForPass`仅由ParallelPreparationScheduler调用、返回执行私有context，factory字段execution owner/immutable services；不在worker生成新execution identity。`Native/Rendering/RayTracing/BuildRequirements.hpp`不可变uint64_t accelerationByteSize/buildScratchByteSize/updateScratchByteSize/alignment，正数/2幂align验证，完整getters，Native查询产物不跨帧默认复用。

`MemoryAliasPlanner`字段final maximumCandidateCount/maximumReachabilityBytes；构造正预算；plan使用局部scratch，所有结果不可变。`FramePlanTemplate`不能直接保存FrozenGraph（含Scene/Material大对象）；只保存compiler需要的结构数组，`matches(FrozenGraph)`逐结构比较而非对象identity，`instantiate`重建本execution标识、当前资源引用及外部同步入口。缓存entry的canonical结构字节不pin完整FrozenGraph。

`ExecutionKernelArtifact`完整方法getGeneratedClassName/getRequiredCapabilities/getClassBytes（clone）、retainExecution/releaseExecution（owner线程checked）、retire（拒新lease）；`ExecutionKernelClassLoader.defineKernel`只定义当前artifact的完整类名一次，重复调用返回同class或明确拒绝，不能悄悄定义不同bytes；`ExecutionKernelSpecializer.close`停止新生成、retire所有artifacts、等CPU调用lease结束后释放loader引用。无需等GPU才能卸载已经全部复制到Native的Java代码，但CPU构建未join前不可卸载。

新增优化测试文件按类型同名Tests，跨优化组合集中`OptimizationEquivalenceTests`：plan cache+local cache+bindless+alias任意启停组合的真实访问/输出/退休等价。每个优化独立capability/status，未实现路径明确UNSUPPORTED；性能指标不决定正确性放行。

## 11. 光追资源、Descriptor与生成上传补充合同

0.3新增`Foundation.ResourceRangeKind.WHOLE_OBJECT=3`及工厂`ResourceRange.wholeObject()`。仅用于ACCELERATION_STRUCTURE，其他range字段全0；whole-object与同canonical AS的whole-object恒相交、包含、相等，不能切成byte/image子范围。`AccelerationStructureDescription.getWholeRange()`返回它。compiler分区器按对象产生单一分区，AS build写→trace读按正常RAW边，update为source读+target写；未知kind不能落入BUFFER分支。09的40byte range布局不变，kind3其余36bytes必须0，仅0.3接受。AS父存储buffer由Native lease管理，但几何/instance依赖在Core显式声明，不能只靠对象保活替代内容同步。

新增`DescriptorKind.ACCELERATION_STRUCTURE`，跨语言code在0.3表登记7（09基线1..6保持不变）；`BindingResource`接受AS canonical reference+wholeObject，拒绝image view/sampler。Native `AccelerationStructureBindingView.hpp` final backingLease/descriptorGeneration，`BindingContext.writeAccelerationStructure`在更新descriptor候选时构造`VkWriteDescriptorSetAccelerationStructureKHR`并把pNext数组存入本次更新scratch，vkUpdateDescriptorSets返回前不释放。BindingPlan保活AS及其storage；pending set不能覆写，普通descriptor生命周期与其他资源相同。descriptor stage mask覆盖实际ray stages，AS必须build依赖已声明。

新增Java `RayTracingPipelineDescription.java`、`RayTracingShaderGroup.java`、`RayTracingMaterialSelection.java`、`RayTracingDeviceCapabilities.java`。前者final stagePrograms/interfaceDescription/groups/maximumRecursionDepth/implementationRevision，完整构造验证group引用和stage组合；组值字段kind/general/closestHit/anyHit/intersection index，unused=-1；selection字段普通MaterialSelection（资产参数与texture依赖）、hitGroupIdentifier、pipelineDescription，所有引用冻结。`MaterialSystem.selectRayTracing(snapshot,overrides,preparationContext,pipelineDescription,hitGroupIdentifier)`验证材质参数schema与hit组兼容后返回selection，不让普通PipelineDescription接收ray stage。requestBuilder.addRayTracingPipeline和addRayTracingMaterial仅0.3 capability开启；Native对应独立PipelineCache key/kind，不和graphics/compute缓存混用。

`RayTracingDeviceCapabilities`是DeviceCapabilities的可空扩展值，字段handleSize/handleAlignment/baseAlignment/maximumGroupStride/maximumRecursionDepth/maximumDispatchInvocationCount/maximumPrimitiveCount/maximumInstanceCount，真实启用设备查询后构造，所有getter只读；进入create响应独立versioned section262，8个u64共64bytes，missing表示disabled。Java Prepare用它计算SBT各region的offset/stride/总byte count并创建逻辑buffer；Native重新计算并校验一致，不能Java猜32bytes固定handle。

SBT请求的targetBufferHandle/range必须是该execution已冻结TRANSIENT或PERSISTENT buffer，包含TRANSFER_DESTINATION和SHADER_BINDING_TABLE_READ。Prepare分配正uploadIdentifier，Upload Pass声明写，Trace Pass声明读；SBT生成是已声明上传payload的一种，Realize只生成并复制到Native staging，GPU copy仍由UPLOAD task提交。pipeline创建失败则候选SBT/staging整体撤销，无隐式提交。

0.3将ResourceUpload的源数据封装为显式`UploadPayload`（新增接口，位于Core Rendering/Resources）；`RawUploadPayload`（同Resources包）字段byte[] m_bytes并防御复制；`RayTracingInstanceUploadPayload`（Core Rendering/RayTracing包）字段List<RayTracingInstance> m_instances；`ShaderBindingTableUploadPayload`（同RayTracing包）字段long m_request_identifier/m_expected_byte_count（Prepare由device属性计算，>0）；均有getPayloadKind、getExpectedByteCount及类型化getter，不能通过空byte[]猜含义。Raw维持0.2编码。section261的32byte生成payload最终定义：uploadIdentifier u64@0、kind u32@8（INSTANCE_REFERENCES1、SHADER_BINDING_TABLE2）、firstInstance/count u32@12/16、reserved u32@20=0、shaderBindingTableRequestIdentifier u64@24；instance模式最后字段0，SBT模式first/count0。原09 ResourceUpload的source byte slice在生成模式必须offset/size0，目标range/declaredPassIdentifier仍完整有效；实际生成大小以payload.expectedByteCount和目标range校验。

SBT热更：pipeline generation变必须新SBT内容版本，即使buffer尺寸相同；旧FrameResourceTable仍保留旧pipeline/SBT组合。UPLOAD receipt只在driver接受后标新内容producer。不得先把新descriptor指向未提交的SBT再希望history等待解决；producer关系属于同一FramePlan。

0.3明确新增数值：ResourceKind.ACCELERATION_STRUCTURE=5；DescriptorKind.ACCELERATION_STRUCTURE=7；stageMask RAY_GENERATION=8/MISS=16/CLOSEST_HIT=32/ANY_HIT=64/INTERSECTION=128/CALLABLE=256；usageMask ACCELERATION_BUILD_INPUT=16384、ACCELERATION_BUILD_WRITE=32768、ACCELERATION_READ=65536、SHADER_BINDING_TABLE_READ=131072（8192已由基础HOST_READ使用）。这些是中立协议值，映射真实Vulkan flags，不能拿值直接cast。新增usage的队列/stage/access映射与whole-object初始化规则进入02/07测试。

RT不挤09 Pipeline160的graphics字段或reserved。新增section263 `RAY_TRACING_PIPELINES` stride64：pipelineIdentifier u64@0、layoutIndex u32@8、firstStage/count u32@12/16、firstGroup/count u32@20/24、maximumRecursionDepth u32@28、flags u32@32=0、reserved@36..63=0。section264 `RAY_TRACING_STAGES` stride24：stageMask u32@0（恰单bit）、shaderBlobIndex u32@4、entryPointStringOffset u64@8、entryPointByteCount u32@16、reserved u32@20=0；UTF8切片复用09字符串section，必须合法非空无NUL，blob经SPIR-V反射核对entry/stage。原Pipeline160只接受GRAPHICS/COMPUTE；FrameResourceTable的pipeline slot可以指向独立RT backing且携带kind，BindRayTracingPipeline才可消费。

ResourceRequest中的AS description使用section265 `ACCELERATION_STRUCTURE_DESCRIPTIONS` stride48：targetHandle32@0、level u32@32、creationFlags u32@36、maximumPrimitiveCount u64@40；creationFlags同build flags受控位，不能在同逻辑descriptionRevision不变时改变它们。实际storage字节数由Native query，Core仅拥有capacity声明与whole-object范围。描述、build请求、graph access、descriptor引用四者必须使用同一handle kind和本execution选定版本。

AS描述精确落点：Core `Rendering/Resources/AccelerationStructureDescription.java`，与当前sealed ResourceDescription同包，并在0.3实施任务中扩展permits；当前无module-info，不允许把实现放RayTracing跨包继承sealed接口。Native镜像 `Rendering/Resources/AccelerationStructureDescription.hpp`，其余RT行为/值仍归RayTracing。getWholeRange返回wholeObject，ownership/usage/level/maximumPrimitiveCount/buildFlags构造一次验证，各getter只读；描述不含实际Vk存储size。规则来源：[Java25 sealed接口限制](https://docs.oracle.com/javase/specs/jls/se25/html/jls-9.html#jls-9.1.4)。SBT stride/size界限按[设备属性定义](https://docs.vulkan.org/refpages/latest/refpages/source/VkPhysicalDeviceRayTracingPipelinePropertiesKHR.html)分别验证。
