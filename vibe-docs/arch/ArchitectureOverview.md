# 总体架构与模块职责

配套 PlantUML：[总体架构](diagrams/rendered/ArchitectureOverview.svg) · [模块边界](diagrams/rendered/ModuleBoundaries.svg) · [全部图与源码](diagrams/README.md)。图展示目标设计，不改变实现状态。

> 目标设计，2026-11-05；已批准架构不等于已实现 API。导航见 [README](README.md)。

## 1. 设计目标

项目向渲染开发者提供自定义大渲染流程、资源组织、物体筛选和任务生成的能力。图描述 Shadow、GBuffer、Lighting、可选 Ray-Tracing、TAA、输出等资源数据流；不把场景画法固定在一个全局硬编码循环中。

动态图的输入包括光源数量、阴影视图、物体可见性、材质资源、屏幕尺寸、历史有效性与资源驻留状态。这些输入直到当前帧才具备时，允许当前帧作决策。已知的类型、Shader 布局、FFM 符号、稳定模板仍尽早编译或缓存。性能目标是减少无效工作，不是要求世界的每一帧拥有相同命令序列。

核心能力：

- 图结构和资源访问可分析、可诊断，自定义执行不会绕过资源契约。
- 资源定义与执行策略组合，用户可以独立替换 helper、Drawer 或资产。
- 资源所有权、物理实现、调度和绑定分层，跨帧生命周期清晰。
- 保留 BECS、JIT、批量 FFM、GPU-driven 优化，并允许动态 CPU 任务路径。
- 第一版用可验证的保守计划建立正确性，再优化增量编译、别名和局部缓存。

## 2. 总体模块图

```mermaid
flowchart TD
    Graph[GraphDefinition / RenderingDescription] --> Prepare[PassExecutionHelper.Prepare]
    Assets[AssetSystem / Material] --> Prepare
    Scene[SceneSnapshot / View] --> Prepare
    History[PersistentResourceManager] --> Prepare
    Prepare --> Access[冻结逻辑资源与访问]
    Access --> Compiler[RenderGraphCompiler / FramePlan]
    Compiler --> Resources[GPUResourceManager]
    Resources --> View[FrameResourceView / ResolvedMaterial]
    View --> Tasks[Helper.BuildTasks / Drawer / RenderTask]
    Scene --> Tasks
    Tasks --> Workers[Worker / CommandRecorder]
    Workers --> Submit[Submission / Completion]
    Submit --> Backend[RHI / GPU]
    Backend --> Retirement[完成跟踪 / Retirement]
    Retirement --> Resources
```

Material 引用和历史请求先转成逻辑依赖，物理绑定在图分析后实现。上图箭头是准备或数据依赖，不表示每个模块独占一条 OS 线程。

## 3. 模块责任和禁止混入的职责

| 模块 | 拥有的决策 | 不负责 |
| --- | --- | --- |
| GraphDefinition | Pass、ResourceNode、连接、默认策略、扩展类型引用 | 实时物体遍历、裸设备句柄 |
| RDGPassNode / RenderingDescription | 本 Pass 的读写声明和 helper 组合 | 物理资源提前分配 |
| PassExecutionHelper | 当前帧资源需求、Drawer 数量、配置与映射 | 任意销毁在途资源、绕过图添加访问 |
| Drawer | 场景选择、Shader Pass 选择、排序/批次、工作生成 | 自行更改已冻结依赖、GPU 队列任意提交 |
| SceneSnapshot | 有效期内稳定的物体、几何、材质引用和视图数据 | 决定所有 Pass 的具体画法 |
| RenderGraphCompiler | 规范化访问、验证、依赖、裁剪、生命周期、队列与同步计划 | 绑定某个物体的材质语义 |
| AssetSystem | 资产身份、加载、依赖、热更新和逻辑引用 | 将每个资产强制常驻 GPU |
| MaterialSystem | 材质属性、实例、Shader 用途及资源依赖 | Graph Pass 排序或 GPU 提交 |
| PersistentResourceManager | history 身份、有效性、跨帧版本及使用期限 | 单独建立另一套 RHI 内存分配器 |
| GPUResourceManager | 统一逻辑身份到物理表示、池化、租约和退休 | 猜测未声明的 Shader 访问 |
| Binding / Pipeline | 解析绑定布局、缓存 Descriptor 与 Pipeline | 材质资产所有权、场景遍历 |
| TaskScheduler / Worker | 工作队列、CPU 依赖、背压和并行录制 | 把 CPU 完成当成 GPU 完成 |
| Submission / Completion | 有序队列提交、GPU 完成标记、失败分区 | 运行用户场景选择脚本 |
| RHI | 设备对象、资源/命令/同步的后端抽象 | 游戏逻辑、资产路径查找 |
| Presentation | acquire/present、宿主交接和呈现资源 | 默认改写世界图的资产或物体列表 |

## 4. Java / Native / Mod / Editor 落点

现有模块边界保留，不在本次创建新顶层构建模块。

- **Core**：图定义及编译、帧准备协调、用户 helper/Drawer 的宿主接口、逻辑资产/材质描述、BECS 写侧与 FFM 绑定。允许生成代码优化稳定路径；不要求所有运行时行为均在生成代码中。
- **Native**：物理 RHI 实现、分配及生命周期执行、descriptor/pipeline 后端、命令录制、GPU 提交和呈现。统一资源层是跨语言逻辑接口；设备对象及真实释放归 Native，不能两侧各自成为物理资源真相源。
- **Mod**：将 Minecraft 生命周期、场景与设备接入 Core/Native。保持薄适配，游戏对象转快照的版本适配放在接入边界，不让图编译器依赖任意游戏内部类。
- **Editor**：编辑 GraphDefinition、资源需求、材质和 helper 类型引用；展示访问及诊断。图 JSON 是数据，不直接携带可任意执行的二进制代码。

以上为责任方向，不固化新 FFM record 或线程入口。新资源、任务提交 ABI 需要独立细化、版本化和双侧校验；详见 [RHIAndBackendBoundary](RHIAndBackendBoundary.md)。

## 5. 三种身份与三种生命周期

资产身份回答“它是什么”；逻辑 GPU 资源身份回答“图与绑定访问的是哪个资源”；物理 generation 回答“本次执行用的是哪份设备对象”。同一个 Material 可引用多个逻辑资源，两个 Material 可共享一个 Texture。

资产卸载请求不等于立即释放 GPU 内存。Graph 临时资源逻辑死亡不等于 GPU 已完成。persistent history 被失效不等于存储可覆盖。所有物理复用/释放必须同时满足租约和 GPU 完成条件；借用资源还要遵守宿主交接协议。

## 6. 扩展与统一保证

用户决定 helper 如何请求资源、怎样划分 Drawer、怎样筛选物体和生成任务。引擎提供可声明的逻辑资源、按帧稳定解析、结构化任务、完成跟踪和统一诊断。

扩展可改变当前帧需求，但不能在 Worker 执行途中修改正在被消费的资源列表。扩展若要求特殊队列或外部 SDK，应在 Prepare 声明完整资源效果与能力要求，不能通过隐藏提交使图状态失真。

图的可见资源范围可以保守：初版按整个集合/整个资源访问。未声明访问不是优化，属于契约错误。图外静态只读资产必须由资源层保证状态、上传完成和存活；若图是唯一状态跟踪器，就必须登记或导入这些读取。

## 7. 缓存边界

可独立缓存：图静态分析、材质布局、Pipeline、Descriptor、场景可见性，以及满足前提的局部命令。图计划缓存命中不代表命令缓存命中；命令缓存命中也不免除跨帧同步。

同样，命令流字节只是当前命令的运输表示；复用同一结构可减少生成成本，但新字节不能继承旧字节的校验资格。第一版允许每次重建 FramePlan、动态录制，池化资源及工作内存；性能优化需独立度量。

## 8. 既有呈现边界

世界图最终输出 GraphOutput。当前 Minecraft/standalone presentation 继续拥有 swapchain、宿主 GUI 交接及固定合成尾段，参见 [ADR-0006](../adr/ADR-0006-NativeOwnedMinecraftPresentation.md)。从总体算法看“最后 blit back buffer”仍存在，但当前产品边界由 presentation 完成，不强制让世界图拥有 swapchain。

通用图框架未来可以支持导入呈现资源；这项能力不自动推翻现行宿主集成协议。presentation 的预录矩阵是局部执行策略，可以保留，不能反向禁止世界图动态生成命令。

## 9. 架构验收不变式

1. GraphDefinition 不依赖运行时裸物理地址。
2. 所有需要图追踪的访问在编译前可见，Material/View 不隐藏共享身份。
3. BuildTasks 看到的资源映射、材质内容和场景输入属于兼容的一次执行快照。
4. 任务依赖、GPU 内存依赖、资源生命周期分别有明确表达。
5. 每次提交可追溯到 FramePlan、Pass、Drawer、任务和物理 generation。
6. 冻结后的变化在新计划中生效；失败的候选计划不污染已发布版本。
7. 存在无命令缓存的正确执行路径；缓存关闭不改变输出语义。
8. 本次文档不声称上述模块已在当前代码中实现。
