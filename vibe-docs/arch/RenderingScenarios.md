# 典型渲染场景与动态变化全过程

配套 PlantUML：[总体渲染流程](diagrams/rendered/RenderingPipeline.svg) · [动态阴影](diagrams/rendered/DynamicShadows.svg) · [物体绘制](diagrams/rendered/ObjectDrawing.svg) · [动态变化](diagrams/rendered/ResourceChanges.svg) · [全部图与源码](diagrams/README.md)。图展示目标设计，不改变实现状态。

> 示例说明已批准契约如何组合，不表示这些渲染效果已实现。使用 [FrameLifecycle](FrameLifecycle.md) 的阶段与 [ResourcesAndAccess](ResourcesAndAccess.md) 的资源语义。

## 1. 通用场景流程

```text
Shadow preparation / rendering -> Shadow results + metadata
Depth / GBuffer                -> Depth, normals, material channels, velocity
Lighting                       -> HDR color
Optional ray tracing           -> Additional lighting / reflections
TAA / temporal reconstruction  -> Resolved color + next history
GraphOutput                    -> Presentation composition / final blit
```

这是一种图配置，不是引擎强制的唯一顺序。无阴影依赖的 GBuffer 可以与 Shadow 独立安排；ray-tracing 效果的输入/输出决定实际位置；透明和 forward-only 材质按自己的访问另设 Pass。

## 2. 动态光源与阴影

### 2.1 Prepare

Shadow helper 从 SceneSnapshot 取得符合投影策略的光源。不是每个光源都必须投影；点光可能有多个面，方向光可能有多个 cascade。因此先产生 ShadowViewRequest，而不是简单按光源数量直接分配相同数量 image。

每个请求包含稳定 light/view key、变换、裁剪参数、分辨率请求、更新/缓存策略、目标资源选择及 viewport/layer。helper 可以选择每光源一组资源、array、atlas 或混合方案。

ResourceNode 保存叶子逻辑句柄集合与元数据映射。Shadow Pass 声明相应深度写；Lighting Pass 声明读取同一集合和 metadata buffer。metadata 的内容上传也要有合法 producer 或外部上传交接。

为每个视图或工作组配置 ShadowDrawer，传入逻辑目标和相机参数。资源还未物理分配。

### 2.2 Resolve 与 BuildTasks

图编译后，物理层复用/分配 image、view、metadata buffer 与绑定。FrameResourceView 中的纹理集合和索引表属于同一版本。

ShadowDrawer 使用已解析目标和冻结场景，筛选阴影投射者、选择 ShadowCaster 材质实现并生成绘制任务。alpha-tested 物体的 albedo/opacity 读取必须在 Prepare 候选材质集合中可见；不能认为所有 shadow 都只读位置顶点。

同一个 atlas 可以由一个 attachment scope 清理一次，再以不同 viewport 绘制多个视图；若局部更新缓存，clear 必须覆盖正确区域，不能用整个 atlas clear 擦掉保留内容。并行任务的命令由统一 scope/顺序组织。

### 2.3 从三张资源变为五张

1. 新场景需求修改 ResourceNode 候选成员，更新 revision。
2. 稳定成员 key 保留原映射，新增成员请求新资源；元数据一起重建。
3. Freeze 展开 Shadow 写与 Lighting 读的五个资源。
4. 重算依赖和生命周期；已有规格匹配的物理对象可复用。
5. 新快照交给任务；旧帧仍使用三张资源的旧快照。
6. 被移除的物理对象等待旧帧 GPU 使用完成后归还。

如果使用固定尺寸 atlas，增加视图可能仅改 viewport/metadata，叶子 image 数量不变。超过预算的策略可以是降低分辨率、减少投影灯或拒绝当前请求；必须由用户策略明确，不能悄悄产生越界 region。

### 2.4 零光源与缓存

无有效请求时，在 Prepare 选择默认有效阴影资源或无阴影 lighting variant，更新读写声明。静态阴影可由 PersistentResourceManager 保留内容和 producer 记录，按光源/投射者/材质变化失效。资源集合 dirty 与阴影内容 dirty 是不同条件。

## 3. GBuffer 与不同 Material

GBuffer helper 根据视图尺寸、输出格式、MSAA 和启用通道请求附件，声明颜色/深度/velocity 写入，并将它们交给 GBufferDrawer。

Drawer 选择当前视图参与 deferred 的物体，获取每个 BERenderMaterial 的 GBuffer shader 实现，按兼容 Pipeline/Material/Geometry 组织批次。不同 Material 可在同一个 GBuffer Pass 使用不同 Shader，只要输出布局和 Pass 契约兼容。

物体没有 GBuffer 实现时，策略必须明确：走 forward-only、使用预先定义的 fallback，或诊断拒绝；不能任意使用一个只输出单色的 Shader 写入不匹配的 MRT。

每物体 transform 和实例覆盖进入 per-object 数据，多个物体可共享 Material 参数和纹理。空场景仍执行必要的 clear，确保 Lighting 不读取未初始化附件。resize 后重新解析 image/view/附件兼容 Pipeline 与相关缓存。

## 4. Lighting 与材质引用图产物

Lighting 可以是 FullscreenDrawer 或 ComputeDrawer，不必遍历物体。读取 GBuffer、Depth、Shadow 集合和灯光数据，写 HDR Color。读取 shadow 的物理描述符索引来自本帧映射，而不是永久保存在资产中。

如果某个 forward Material 需要反射图 R，Prepare 的材质依赖展开把 MainPass 对 R 的读取加入图；ReflectionPass 对 R 的写建立正确依赖。Material 自身属于资产，R 属于图或 persistent owner，这两种所有权不妨碍统一解析。

透明物体按输出要求排序，任务的执行顺序不能依赖哪个 Worker 先完成。对颜色 attachment 的 blending 读写语义应在访问与附件配置中正确表达。

## 5. TAA 与历史资源

### 5.1 请求

TAA helper 按 view/camera identity 向 PersistentResourceManager 请求历史。输入包含当前颜色、深度、运动向量、当前/前次投影信息、尺寸和历史失效原因。

请求返回明确的 read history version、待写目标和有效标志；不简单把 frameSlotIndex 的奇偶作为前一帧。多帧在途时，待写目标不得与尚有 reader 的存储冲突。

### 5.2 图声明与任务

声明读取当前输入和有效 history，写 resolved color 与 next history。第一次启用、camera cut、resize 或兼容性变化时，Prepare 选择已声明的初始化路径，不能继续采样旧的不匹配历史。

TAA Drawer 通常只生成一次 Dispatch 或全屏 Draw。若复用同一物理对象读写，必须证明算法和后端合法；基线使用不同读写目标。

### 5.3 跨帧发布

成功提交 next history 的写入后，登记 producer completion。后续帧可以选择等待该 pending history，或者按策略选择较旧但有效的版本；必须把真正使用的内容帧信息传给算法。失败或取消的帧不能被标为“已生成上一帧历史”。

Present 失败但 TAA GPU 工作已经成功提交时，历史内容是否可用于下一帧由帧时间与视图策略决定，不能因 present 失败直接释放正在写入的 texture。

## 6. 资产加载与热更新

物体从 Material A 切到 B：在新的场景/材质快照中记录 B；Prepare 展开 B 的必要访问，Resolve 请求其参数和纹理实现，BuildTasks 使用 B 的解析视图。已经录制 A 的旧帧继续持有 A 的版本。

若 B 的贴图尚未就绪，使用预先定义的 fallback 或取消/延迟该效果。上传在图内时显式声明 upload 工作；图外上传时交接 completion、状态和租约。不能在 Worker 临时加载文件并直接替换共享 descriptor。

Shader 热更新同时改变资源布局时，需重建材质绑定/相关 Pipeline，并更新访问声明。编译失败时保留上一份完整可用版本或使用错误材质，不能发布半套新 shader 与旧 descriptor layout。

## 7. Compute 生成绘制参数

Prepare 声明 Compute culling 写 indirect buffer（以及需要时的 count buffer），draw Pass 以 Indirect usage 读取；位置/可见性数据按真实阶段读取。图为 Compute 写到 indirect 读取建立 GPU 依赖。

参数值由 GPU 生成，并不要求 CPU 获知实际 draw 数量。Draw 的命令缓存可复用与否取决于 buffer generation、offset、Pipeline 等条件，而不是是否知道计数。

该例允许 GPU-driven 优化，与 CPU Drawer 遍历路径并存；不把所有场景强制转换成唯一的 bindless/indirect 实现。具体 opcode 支持仍以现有 §9 和后续版本扩展为准。

## 8. 可选 Ray-Tracing

Helper 声明几何/实例输入、加速结构 build/update 依赖、trace 的读取与输出写入；Drawer 生成 build/trace 工作。加速结构等后端对象需要类型化逻辑表示及 RHI 扩展，不能冒充普通 Image。

本架构允许该任务域，不意味着当前 RHI/BECS 已支持对应 opcode。设备无能力时按显式配置禁用或选择替代图，不允许静默执行不同结果。具体加速结构生命周期、shader binding table 和 ABI 另作实现规格。

## 9. GraphOutput 与最终呈现

当前世界图交付每帧槽的 GraphOutput、格式/尺寸和最终状态；物理分配由 GPUResourceManager 执行，逻辑使用期限仍归图。Presentation 将其与宿主 GUI 合成并呈现，遵守 ADR-0006 的 ownership 和状态协议。

世界图重新录制不要求 presentation 重建全部固定命令；但若 presentation 缓存直接引用已换代的 output image/view，必须失效并建立兼容的新绑定。旧 Version 1 路径的能力不能因架构文档改变而被假定自动扩展。

## 10. 集成验收场景

| 场景 | 应观察到的行为 |
| --- | --- |
| 光源 0→多→0 | 默认资源与集合成员变化合法，无旧索引残留 |
| Material 参数连续变化 | 内容更新，图结构/Descriptor 可保持不变 |
| Material 开始读图内反射纹理 | 新依赖出现，生产 Pass 不被错误裁剪 |
| GBuffer resize，多帧在途 | 新帧用新规格，旧帧纹理安全保留 |
| TAA camera cut | history 失效并走初始化，无未定义读取 |
| 异步 Compute 产出 indirect | GPU 等待正确，不依赖 CPU task 完成代替同步 |
| 某个 Worker 失败 | 未提交帧取消，必要 presentation 输出仍处理 |
| 命令缓存开/关 | 输出等价，只有 CPU 录制成本不同 |
