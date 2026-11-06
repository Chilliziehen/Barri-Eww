# ADR-0001: RDG 运行时架构 —— 阶段划分、命令流 IR、GPU-Driven

- **状态**: Partially superseded (2026-11-05)；阶段划分、强制 GPU-driven 与整图预录假设由
  [ADR-0007](ADR-0007-DynamicFramePlanningAndUnifiedResources.md) 取代；批量命令流边界与后端隔离继续有效。
- **整理日期**: 2026-11-06；本文的 Decision 为修订后的现行职责，历史理由另列。
- **决策者**: 项目所有者 (Chilliziehen)、Claude
- **关系**: 记录早期以 JIT 特化驱动 Native 的架构决定；现行总体设计见
  [ArchitectureOverview](../arch/ArchitectureOverview.md)。本 ADR 确立批量命令流取代逐条 FFM 调用。
- **相关规约**: §6 [FfmBinding](../spec/FfmBinding.md)、§7、§8、T0[1]/[2]/[3]。

> ADR 记录一次性的架构决策及其理由。若后续推翻/修订，新增 ADR 并在此标注 Superseded-by。

---

## Context

本 ADR 最初解决图定义、代码生成、GPU 命令录制与 Java↔Native 调用粒度的分工。
现行架构保持可序列化图定义与批量 FFM，允许 JIT 特化静态部分，并为动态场景增加
Prepare、FramePlan、统一物理资源解析和 BuildTasks。下文职责说明为目标架构，不代表
当前仓库已经实现完整图编译器或 GPUResourceManager。

## Decision

### 1. 按输入就绪阶段划分职责（2026-11-05 修订）

| 阶段 | 职责 | 热路径 | 落点 |
| ---- | ---- | ------ | ---- |
| 静态编译 | 图定义校验、已知结构特化、参数布局、FFM 调用点绑定 | 不在 Worker 录制路径 | **Core / Java** |
| 帧计划 | Prepare 后展开当前资源访问、裁剪、依赖/生命周期/同步分析、任务分区 | 每帧或相关变化后 | **Core** |
| 任务生成与录制 | BuildTasks → Drawer → RenderTask；Worker 将批量命令落为 RHI 命令 | **是** | **Core / Native，见 2** |
| 提交/同步 | queue submit、fence、semaphore、swapchain | 阻塞 | **C++** |
| 物理实现 | 统一 GPUResourceManager 解析逻辑资源、池化/创建 RHI 资源及绑定、延迟回收 | 准备/解析及退休阶段 | **Native RHI 实现，Core 持逻辑引用** |

静态特化仍保留在 Core。图编译不等于 GPU 命令录制；动态输入只有在本帧 Prepare 后才齐备，
允许此时生成 FramePlan。第一版不强制资源 SSA 或一次性全图编译。

### 2. 录制经"命令流 IR"边界，而非逐条 FFM downcall

- Core 的命令写侧将**紧凑命令流**写入有明确所有权与容量的 `MemorySegment`。稳定段
  可以由 JIT 特化，动态段可以由本帧任务批次产生；不要求每个 lane 对应一个固定生成方法。
  逐命令编码使用预留存储，避免装箱和临时堆对象。
- 按 lane/任务批次把已冻结、已校验的命令段交给 Native，由录制器生成命令缓冲。
  downcall 是否 `critical` 按 §6.2 判断；可能分配、阻塞或处理无界命令的录制调用固定使用
  non-critical，不能因批量化而自动标 critical。
- **FFM 跨界按 lane/任务批次数量组织，避免按单条 GPU 命令跨界。**

命令流 IR 是**版本化的 Java↔C++ ABI**（集中承载 §6）。Native 录制器消费已确定的扁平工作，
不在单条命令处理期间重新解释图定义。图计划可每帧变化，命令流也可逐批重新生成。资源槽表
在进入录制前解析为稳定数组。opcode **后端中立**，允许明确的后端专属区段。

### 3. Drawer 自主选择绘制策略（2026-11-05 修订）

- GPU culling、bindless、indirect 是可用策略；普通 descriptor 和 CPU 对象筛选/批量任务同样合法。
- helper 在 Prepare 决定工作与资源，Drawer 在 BuildTasks 根据冻结输入生成任务；Shader 在 GPU
  执行，Worker 负责 CPU 准备与命令录制。
- 命令预录制/复用属于 Drawer 或具体执行器的**可选局部缓存**。是否采用取决于命令稳定性、
  资源代际与测量结果，不能由图层强制，也不保证任意场景每帧 FFM 为 O(1)。
- Java 可以成为当前帧任务/命令数据生产者；Native 负责 RHI 实现、录制、提交与同步。

**历史决策说明**：2026-07-19 曾优先要求 GPU-driven、静态拓扑一次录制、Java 仅产出参数，
理由是减少 CPU 录制与跨界成本。该整体约束在动态光源、材质和资源集合场景下过强，已由
ADR-0007 解除；其技术手段保留为具体执行器可选择的优化。

## Consequences

- 当前后端采用 dynamic rendering；经典 render pass/subpass 合并实现不能直接照搬到
  这条路径。资源依赖、barrier、别名与任务分区仍可参考成熟渲染图实现。
- bindless 路径仍须检查所需 descriptor indexing features/limits；不能仅凭 API 版本
  假定所有子特性可用，普通 descriptor 路径遵守同一资源声明契约。
- Native **不拥有窗口系统**（MC 拥有 surface）；Native **接收** Vulkan device/queue
  (依赖注入，借用所有权) —— 见 Integration。
- 新增需维护的产物：命令流 opcode 格式 (定义 + 版本化)。

## Minecraft 接入与参考范围

- **VulkanMod** (`ref/VulkanMod`，Java+LWJGL)：通过 Blaze3D mixin 以 Vulkan 取代 GL。
  其 `VRenderSystem` 是 **Blaze3D 状态/uniform 面**——矩阵 (modelView/proj/MVP/texture)、
  管线状态 (depth/cull/topology/colorMask)、fog、光方向、screen/texture size——全部存于
  **mapped buffer**。这正是我们的数据接口需暴露的每帧数据清单，且印证 mapped-`MemorySegment`
  方案的参考之一，不能据此认定当前后端已实现全部数据接入。**Blaze3D** 的抽象仅作
  接入参考；版本相关适配集中在 Mod。
- **已决 device 所有权**：standalone 由 Java bootstrap 创建 device/surface/queues，
  Minecraft-hosted 由 Minecraft 保留这些对象，Native 均借用；Native 拥有呈现 runtime 与
  swapchain。详见 [ADR-0004](ADR-0004-JavaVulkanPresentationRuntime.md) 和
  [ADR-0006](ADR-0006-NativeOwnedMinecraftPresentation.md)，不再保留共享或自建的开放选择。

## 后续实施与不变边界

- 命令流格式已进入 ADR-0002 与 §9；device/bootstrap/presentation 所有权已由 ADR-0004/0006 裁决。
- 动态帧计划与任务提交按 ADR-0007 迁移，具体 ABI 仍需后续版本化设计。
- AssetSystem/PersistentResourceManager 决定逻辑所有权和保留期限，GPUResourceManager
  统一建立 RHI 表示；BERenderMaterial 是参数、共享纹理与绑定组成的组合，不直接等于
  一个 Image。图编译须看到需要追踪的叶子资源访问，详细契约见 [资源管理](../arch/GPUResourceManager.md)。
- CPU 任务完成、GPU 完成与资源退休分别跟踪；不得因批次录制完成而复用仍在 GPU 使用
  的参数、Descriptor 或物理对象。
