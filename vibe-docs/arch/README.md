# 总体渲染架构设计

> 状态：所有者批准的目标架构，2026-11-05。对应决策：[ADR-0007](../adr/ADR-0007-DynamicFramePlanningAndUnifiedResources.md)。
> 本次只落地设计，不表示下列模块已经实现。当前实现、迁移顺序及未定接口见 [MigrationAndValidation](MigrationAndValidation.md)。

## 1. 阅读入口与文档效力

本目录完整记录动态 RenderGraph、自定义 helper/Drawer、资产与材质、持久资源、统一逻辑到物理资源解析、任务录制与提交的架构契约。RenderGraph 与 RDG 在本目录指同一套资源依赖图系统。

工程约束以 [spec 总纲](../spec.md) 和细分规约为准；本次架构变更由 ADR-0007 及台账 P30 登记。旧 ADR 中明确被替代的执行限制不再生效。旧 presentation Version 1 ABI、命令流编码和已批准的宿主所有权边界继续有效。本目录的示意字段和接口不是新的二进制 ABI，也不是已发布的 Java/C++ SDK。

推荐先读总体设计、帧生命周期、资源访问，再按模块阅读。不能只读取某个示例中的伪代码就跳过其所有权与同步约束。

具体落地规格见 [实施工作计划](../implementation-plan/README.md)：按当前 Java 25 工程给出代码设计、逐模块设计思路、完整文件索引、分派任务卡与验证矩阵。类型/包采用所有者澄清的PascalCase、成员m_small_snake。实施计划中的新增协议是独立候选版本，现有ABI继续保持，不表示实现已经完成。

配套的 [PlantUML 架构图集](diagrams/README.md) 提供 16 张结构、时序、状态和场景图，均已本地编译为 SVG 与 PNG。可用浏览器打开 [图集预览](diagrams/Review.html)，或直接查看 [总体架构图](diagrams/rendered/ArchitectureOverview.svg)、[资源模型图](diagrams/rendered/ResourceModel.svg) 和 [完整帧时序图](diagrams/rendered/FrameLifecycle.svg)。图为本目录设计的可视化表达，不改变现有实现状态或 ABI。

## 2. 文档目录

| 文档 | 负责回答的问题 |
| --- | --- |
| [ArchitectureOverview](ArchitectureOverview.md) | 为什么这样分层，各模块如何合作，哪些约束已经裁决 |
| [FrameLifecycle](FrameLifecycle.md) | Prepare、冻结、图分析、物理解析、BuildTasks、录制与提交的完整时序 |
| [RenderGraph](RenderGraph.md) | 节点定义、图编译、读写依赖、裁剪、生命周期与计划缓存 |
| [ResourcesAndAccess](ResourcesAndAccess.md) | 逻辑句柄、资源集合、访问范围、dirty、导入与图内外边界 |
| [GPUResourceManager](GPUResourceManager.md) | 逻辑对象到 GPU 表示、物理池化、映射快照与安全退休 |
| [AssetSystem](AssetSystem.md) | 资产身份、依赖、加载、热更新及卸载 |
| [MaterialSystem](MaterialSystem.md) | BERenderMaterial、实例覆盖、Shader Pass 选择与资源依赖展开 |
| [PersistentResourceManager](PersistentResourceManager.md) | TAA/history、跨帧读写、有效性与尺寸变化 |
| [BindingAndPipeline](BindingAndPipeline.md) | Descriptor、bindless、参数上传与 Pipeline 缓存 |
| [SceneDataAndDrawers](SceneDataAndDrawers.md) | 场景快照、物体筛选、批次与用户自定义 Drawer |
| [TaskSchedulingAndSynchronization](TaskSchedulingAndSynchronization.md) | RenderTask、Worker、CPU 依赖、GPU 同步与提交 |
| [CommandRecordingAndCaching](CommandRecordingAndCaching.md) | 动态录制、BECS 和执行器局部命令缓存 |
| [RHIAndBackendBoundary](RHIAndBackendBoundary.md) | Core/Native/Mod 分工、RHI、FFM 与呈现交接 |
| [ExtensionContracts](ExtensionContracts.md) | 用户扩展点、资源声明义务、失败策略与受控能力 |
| [RenderingScenarios](RenderingScenarios.md) | 阴影、GBuffer、Lighting、TAA、光追及动态变化端到端示例 |
| [MigrationAndValidation](MigrationAndValidation.md) | 与现有代码的差距、旧决策修订矩阵、落地顺序和验收标准 |

## 3. 固定的总体决策

1. `RDGPassNode.RenderingDescription` 并列持有 `readResources`、`writeResources` 与 `PassExecutionHelper`，资源与执行策略在定义上平级。
2. `ResourceAccess` 引用逻辑句柄。资源可以是单个叶子资源、视图或可展开集合；不在图定义中保存裸 RHI/Vulkan 指针。
3. helper 每帧 `Prepare()` 决定资源需求与 Drawer 配置；所有相关声明冻结后编译当前帧计划，再解析物理资源；`BuildTasks()` 使用稳定结果产生任务。
4. 用户自定义 Drawer 可以遍历 RenderObjects，也可以直接生成 Compute、Copy、全屏或 Ray-Tracing 工作；不强制一物体一任务。
5. Worker 执行 CPU 工作及命令录制；GPU 执行 Shader。任务完成不等于 GPU 完成。
6. Material 是资产。它的 GPU 表示是参数、纹理引用及绑定的组合，统一资源层支持一对多及共享映射。
7. 持久资源管理器管理跨帧逻辑使用期限；统一物理层负责真实分配、驻留、映射和安全退休。
8. RenderGraph 编译不等于 GPU 命令录制。允许每帧图分析和动态录制；预录制只是 Drawer/执行器局部可选缓存。
9. dirty 是更新提示，不是 GPU fence，不是内容有效性，也不是“本帧是否绘制”的开关。
10. 自定义执行不得隐藏需要图追踪的资源访问；同一底层逻辑资源必须具有可识别的共同身份。

## 4. 术语速查

| 术语 | 定义 |
| --- | --- |
| GraphDefinition | 用户配置的持久图定义，可包含动态资源集合与 helper 类型引用 |
| FramePlan | 某次执行冻结后的访问、调度、生命周期与资源实现计划 |
| FrameResourceView | 与一次执行匹配的只读物理资源解析视图 |
| FrameContext | 本次执行的场景、视图、时间、设备能力和资源请求入口 |
| ResourceNode | 图中的逻辑资源定义或集合定义，并记录更新状态 |
| ResourceAccess | 单个 Pass 对资源身份、范围和用途的访问声明 |
| RenderingDescription | 一个 Pass 的资源声明与执行策略组合 |
| PassExecutionHelper | 根据当前帧组织资源需求、Drawer 及任务生成的用户扩展 |
| Drawer | 根据输入数据和已解析资源生成 RenderTask 的用户扩展 |
| RenderExecutor | 早期讨论中的具体执行器；本架构中由 Drawer 及其局部录制器承担，不强制新增一层 |
| RenderTask | 有帧、Pass、资源租约、顺序和完成状态的 CPU 执行工作 |
| PhysicalBacking | 逻辑资源当前绑定的 RHI 资源、内存区间或组合表示 |
| Publication | 将准备成功的资源或计划版本发布给后续执行 |
| Retirement | 逻辑淘汰后等待所有 CPU/GPU 使用结束，再回收物理对象 |

文中 `Prepare()` / `BuildTasks()` 是讨论级阶段名称；落地方法拼写、前缀、注释按 §1/§2。`RHI` 表示 Rendering Hardware Interface，`BERenderMaterial` 沿用所有者指定概念名；源代码命名落地前按命名规约登记必要的专名豁免，不因文档示意扩大豁免范围。
