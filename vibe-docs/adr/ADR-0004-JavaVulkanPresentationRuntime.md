# ADR-0004: Java-owned Vulkan bootstrap 与 Native presentation runtime

- **状态**: Accepted；D4 的全局执行限制于 2026-11-05 部分被
  [ADR-0007](ADR-0007-DynamicFramePlanningAndUnifiedResources.md) 取代。Bootstrap、presentation 所有权及现行 Version 1 ABI 保持有效。
- **决策者**: 项目所有者 (Chilliziehen)、Claude
- **整理日期**: 2026-11-06。下文分别标明现有实现、已批准目标和需要追加的接口。
- **关系**: 闭合 ADR-0001 的 device bring-up 问题，规定 standalone presentation 所有权；
  Minecraft 接入见 ADR-0006，动态世界图执行见 ADR-0007。

---

## Context

原决定制定时，Compute、dynamic-rendering graphics 和非索引 DrawIndirect 已通过
Native/offscreen 验证，目标是补上 Java 可视 runtime 与 presentation 生命周期。

截至本次文档核对，仓库已有 [VisibleClearDemo](../../Core/src/demo/java/barrieww/core/demo/VisibleClearDemo.java)
及 Native swapchain/clear 路径。clear 每帧录制 acquired image 对应的命令；当前
`VulkanPresentationRuntime::submitAndPresentFrame` 接收单个 primary 或空句柄。三类 BECS
场景的完整 Java 可视集成、多 primary 序列、宿主图像合成和动态 FramePlan 提交不能当作
这条 clear 路径已经提供的能力。

Native 不承担 window system；Java 与 Native 之间继续批量传递工作，避免逐条 Vulkan command
跨界。原先“一切 BECS 仅加载期消费”的限制已撤销。

## Decision

### D1. Demo 与 bootstrap 归属

- Standalone Demo 位于 `Core` 独立 `demo` source set，不增加顶层模块，不放入 `Mod`。
- Java 使用 LWJGL GLFW，拥有 window/event callbacks、`VkInstance`、`VkSurfaceKHR`、
  physical-device selection、`VkDevice` 和 queues。
- Native 只借用上述 bootstrap handles；拥有 swapchain/views、command pools/buffers、
  semaphores/fences、query pools、materialized modules 与 frame generations。
- Native 不链接 GLFW，不创建/销毁 Java-owned handles。
- teardown：停止 Java frame loop → Native graph/runtime destroy/drain → Java device → surface
  → instance → GLFW window/terminate。

### D2. Standalone surface/swapchain policy

以下是 standalone 基线。宿主图像合成须另遵守 ADR-0006 和 §6.7.4 的 requested format、
UNORM 与 exact extent 契约，不把 standalone 的 SRGB 优先级强套到宿主合成。

- present mode 配置期查询：优先 MAILBOX，回退 Vulkan 强制支持的 FIFO；基线禁用 IMMEDIATE。
- surface format：优先 `B8G8R8A8_SRGB + SRGB_NONLINEAR`，再
  `R8G8B8A8_SRGB + SRGB_NONLINEAR`，最后采用 surface 首个支持项并记录实际值。
- frames-in-flight 固定 2；image count 取 `minImageCount + 1`，受非零 `maxImageCount` 限制。
- 优先同一个 graphics+present queue family；分族时首版使用 `VK_SHARING_MODE_CONCURRENT`
  和固定 family indices，避免首版引入 ownership-transfer 状态机。实际 sharing mode 进入指标。
- Pure Compute 可视路径要求 surface 支持 `VK_IMAGE_USAGE_TRANSFER_DST_BIT`；不假设 swapchain
  支持 STORAGE，不支持 transfer destination 时明确初始化失败。

### D3. Frame 与 recreation semantics（已批准目标）

- Java GLFW callback 维护 framebuffer extent 和单调 resize generation，并在 beginFrame 提供。
- extent 任一维为 0 返回 `SurfaceUnavailable`；Java `glfwWaitEvents()`，禁止 busy loop。
- acquire/present `VK_ERROR_OUT_OF_DATE_KHR` 返回 `RecreateRequired`；`VK_SUBOPTIMAL_KHR`
  允许当前 frame 完成并要求后续 recreation。
- Native 创建 replacement 时传 oldSwapchain，仅等待引用旧 generation 的 frame/image fences；
  steady state 和常规 recreation 不调用 `vkDeviceWaitIdle`。
- 新 swapchain/views/bindings/primary buffers 全部成功后原子发布新 generation，再退休旧 generation。

上述 replacement/细粒度退休是目标策略。当前 clear runtime 创建时 `oldSwapchain` 为
`VK_NULL_HANDLE`，销毁路径仍执行 queue idle 等待；现有代码不等于已完成本节所有优化。
动态资源层落地时应按实际 GPU 引用完善退休协议，并保留现有安全关闭和错误处理行为。

### D4. 图命令交接与局部 presentation 缓存

现行设计采用图 primary 序列与 presentation primary 的有序交接。对于同一 graphics queue，
图命令在前、presentation 在后，通过明确的 barrier 建立内存依赖；submission order 本身
不保证不同命令缓冲中的 GPU 工作已串行完成。跨队列工作须先接入相应 GPU 等待与所有权转移。

- 世界图交付本次执行冻结的命令序列、output 物理 generation、final state 和完成依赖。
  序列可由本帧录制，也可来自合法局部缓存；presentation 不遍历世界图。
- 固定 presentation 尾段在其引用稳定时可以按 `(frameSlot, imageIndex)` 缓存。该策略
  只约束对应尾段，与世界图是否重录独立；当前 clear 实现仍逐帧录制清色命令。
- 输出物理 generation 变化时，先更新捕获该对象的 view、Descriptor 与命令缓存，
  再消费新输出。旧版本保留到实际引用它的 GPU 工作完成。
- FFM symbol / MethodHandle 提前解析。动态任务数量不引入逐帧重新链接，也不意味着
  任意批量录制都可标为 critical。
- 当前 C++ 单命令入口与已发布 Version 1 FFM 保持原语义。多 primary 与动态世界图
  的提交描述需要实现增量与接口验证，不得把新列表写进旧 owner 或复用 reserved 字段。

**历史差异**：原 2026-07-23 方案使用 secondary + `vkCmdExecuteCommands`；2026-07-26
由 ADR-0006 改为多个 primary 的交接方案，避免为既有 primary recorder 引入 inheritance
协议。2026-11-05 又解除整图预录和运行时禁图逻辑的限制。上述历史方案不再与现行条款
并列；未来内部 Worker 是否使用 secondary，须满足局部 RHI 作用域契约，最终交接仍为
presentation 接受的 primary 提交序列。

### D5. 可视集成里程碑与当前进度

1. **已有基础实现**：Java bootstrap + Native swapchain/visible clear；Minecraft 接管清色的
   Windows 经验验收另见 ADR-0006 D9.1。
2. **后续可视模块集成**：Pure Compute 写 frame-slot storage buffer，presentation copy 到 swapchain。
3. Ordinary Graphics：dynamic rendering + direct Draw 到稳定 offscreen image，再 copy 到 swapchain。
4. GPU-driven：compute 写一个 `VkDrawIndirectCommand`，barrier 后执行
   `DrawIndirect(drawCount=1, stride=16)`；CPU 不读回或修补参数。

Compute/Graphics/DrawIndirect 的 Native 离屏能力与这三种 Java 可视集成是不同验收项，
不能相互替代。单次非索引 DrawIndirect 是既有 GPU-driven 基线；indexed/count-buffer
属于后续 additive 增量。以上场景即使选择静态模块，也不限制新 Drawer 动态构建任务。

### D6. Performance metrics（目标指标契约）

- CPU 分段计时常驻，仅使用 monotonic clock 和 fixed record：fence wait、acquire、Java parameter
  write、Native submit、present call、total frame interval。
- GPU timestamp 由注册后的 `BARRIEWW_GPU_FRAME_METRICS` 编译期开关控制：production 默认
  OFF，Release Demo 默认 ON；关闭后 query/timestamp code 不进入产物。
- `beginFrame` 返回该 slot 上一次完成 frame 的 metrics，必须携带原 frameSequence 和
  swapchainGeneration；禁止把未完成 frame 称为当前 FPS。
- Java 报告 warmup/sample count、resolution、device/driver、present/sharing mode、frames in
  flight，以及 FPS、median/p95/p99。present blocking 与 GPU work 分开报告。

## Consequences

- Imported-image binding、presentation FFM/status、metrics 与 transfer payload 的既有
  规范见 §6/§9；已规范化不等于所有接口都已实现。动态提交新增字段或 symbol 必须独立
  版本化，C++ class/std types 不跨 ABI。
- LWJGL 依赖只进入 Core demo configuration，不污染 Core API。
- Linux CI 优先 Xvfb+lavapipe WSI smoke；仍保留 injected swapchain state-machine 和 offscreen
  GPU oracles，visible Windows/Linux 运行作为 milestone acceptance。
- 若后续测量证明 split-family EXCLUSIVE 更优，再通过 ADR 修改 queue ownership policy；不在
  首版同时维护两套同步路径。
