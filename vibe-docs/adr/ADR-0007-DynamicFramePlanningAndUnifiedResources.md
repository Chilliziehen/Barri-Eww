# ADR-0007: 动态帧计划、可自定义执行与统一资源架构

- **状态**：Accepted（2026-11-05，项目所有者在本次架构讨论中批准并要求落地设计文档）。
- **决策者**：项目所有者；Codex 整理。
- **范围**：目标架构与规约修订；本轮不修改实现，不改变已发布 ABI 的字段、版本和编码。
- **详细设计**：[arch/README](../arch/README.md)。
- **规约台账**：[P30](../spec/ProposedExtensions.md)；对应修改见 [CHANGELOG](../spec/CHANGELOG.md)。

## Context

旧 ADR-0003 将图、命令序列与运行时强绑定：图在 JIT 阶段消失，命令在 bake/load 期预录，运行时只更新参数并选择提交预录命令。它无法自然表达当前帧变化的光源/阴影视图、资源集合、Material 依赖和用户定义的任务生成。

所有者明确指出：命令预录不应是 RenderGraph 层的强制约束，可以属于某个 Drawer/执行器对具体绘制的局部优化。随后确认了 RenderingDescription 中资源与执行策略平级、Prepare/BuildTasks 分阶段、Material 资产化、持久 history 管理，以及统一逻辑到物理资源解析。

## Decision

### D1. 图定义与运行时计划分离

GraphDefinition 描述流程与可变需求；每次执行由 helper 生成候选访问，冻结后分析为 FramePlan。允许每帧重建/编译，允许按完整条件缓存已知部分，不要求预枚举所有动态拓扑。

T0[1] 改为按输入最早可用阶段特化。静态布局、FFM 符号和稳定代码尽早确定；只有当前帧才知道的输入，在 Prepare/图分析/资源解析中处理。录制内层的性能约束保持，不把所有帧准备工作等同于不可分配的逐 draw 内层。

### D2. RenderingDescription 组合资源与执行策略

RDGPassNode 持 RenderingDescription，后者并列持 readResources、writeResources 与 PassExecutionHelper。访问使用逻辑句柄，支持单资源、View/range 和集合。ReadWrite 规范化为同一身份/范围上的两种效果；不强制完整资源 SSA。

ResourceNode 可以维护 dirty 与逻辑资源集合；dirty 引发影响范围分析，不能只重绑 Descriptor 而漏掉依赖、生命期或附件兼容性变化。

### D3. Prepare 与 BuildTasks

helper.Prepare 根据场景请求资源并配置 Drawer；所有相关声明完成后冻结，执行图分析和物理解析；helper.BuildTasks 将稳定资源与场景视图交给 Drawer 产生 RenderTask。

用户可定义 helper 和 Drawer；Drawer 可遍历 RenderObjects，也可生成全屏、Compute、Copy 或可支持的其他任务。任务不强制逐物体，Worker 处理 CPU 工作与命令录制，统一提交系统处理 GPU 依赖。

冻结后新增图可见访问必须重规划或留待下一次执行。CPU Barrier、GPU Barrier 与资源退休是三种不同机制。

### D4. 资产、持久资源和统一物理层

Material 是资产，BERenderMaterial 由参数、Shader 用途、纹理通道及渲染设置构成。AssetSystem 管理身份/依赖/内容版本；PersistentResourceManager 管理 TAA 等跨帧逻辑期限和有效性。

GPUResourceManager 统一管理逻辑对象到 RHI GPU 表示。Texture/Buffer 可映射到 Image/Buffer 或区间，Material 映射到参数 BufferSlice、共享纹理引用和绑定组成的 ResolvedMaterial。物理分配、驻留与安全回收保持单一权威。

FrameResourceView 在本次执行期间稳定。逻辑资源 resize 可以换 physical generation；旧帧继续持有旧版本，直到 CPU/GPU 使用完成。外部资源 borrowed ownership 不因统一 registry 而转为引擎所有。

### D5. 图资源范围以依赖为准

凡需要图追踪状态、依赖或生命期的资源必须可见。Material 引用图内纹理时展开到规范叶子身份；同一纹理被多个 Material/View 引用不得失去 alias 关系。

外部只读资产可通过统一已就绪资源域接入，但上传完成、状态与租约必须由明确系统保证。Bindless 不免除资源访问契约。

### D6. 录制与缓存

解除整个图必须预录、BECS 仅加载期消费、运行时不允许图分析/调度/绑定解析的限制。可动态生成批量 BECS，并在 Native 录制；每份新内容需重新验证与冻结，既有 wire ABI 不改变。

局部命令缓存由 Drawer/执行器选择，必须覆盖资源 generation、Pipeline、Descriptor、附件与作用域等兼容条件，并有无缓存正确路径。复用图计划、Descriptor 或命令不能免除本次 GPU 同步。

### D7. 保留的边界

1. Core/Native/Mod/Editor 顶层模块和版本化 FFM 原则保留。
2. presentation 独立管理 swapchain/宿主 GUI，世界图经 GraphOutput 交接；ADR-0006 仍有效的职责不变。
3. presentation Version 1 预录矩阵可以作为局部实现保留，不对世界图施加全局限制。动态任务接口需要后续明确规格。
4. ADR-0005 参数 DSL 的能力约束与受信任引擎 helper/Drawer 扩展不同；P25/P26 不自动批准。
5. GPU-driven、JIT、内存池和预录命令都是可保留优化，不能作为支持动态场景的前置条件。

## Supersession

| 文档 | 被替代的部分 | 保留的部分 |
| --- | --- | --- |
| ADR-0001 | 一次图编译涵盖所有动态决定、Java 只产参数、预录优先的全局要求 | 批量命令运输与后端职责方向 |
| ADR-0002 | bake/load 是 BECS 唯一生命周期、仅旧字节一次校验即可覆盖动态写入的解释 | 编码、版本、槽表与既有 opcode |
| ADR-0003 | D1/D2/D3 的强制预录、运行时消失和微内核唯一白名单 | 保留原动机与替代映射，原始全文可查 git 历史；局部优化思路可参考 |
| ADR-0004 | presentation 性能路径被推广为整个世界图的限制 | 既有局部呈现协议与 Version 1 行为 |
| ADR-0005 | 执行期仅写参数/选预录的全局分级 | 已批准参数数据源和 DSL 范围 |
| ADR-0006 | 世界图必须预录的假定、图编译等于物理录制 | 宿主所有权、GraphOutput、呈现与 fallback 规则 |

## Consequences

增加的明确模块包括帧计划、资产/材质、持久资源、统一 GPU 资源解析和任务调度。动态性引入 CPU 准备成本，通过分阶段度量、缓存与批次优化，而不是假设命令永远不变。

用户扩展能力提高，同时必须满足完整访问声明、稳定快照和统一生命周期契约。实现应从保守正确路径开始；新 ABI、资产格式、扩展注册和 RT 后端另行细化。

本次交付为 arch 详细设计、旧冲突文档修订、总纲和台账更新；不宣称完成上述新模块。
