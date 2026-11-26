# Mod 侧渲染宿主接线方案（2026-11-25）

> 目标：让 Minecraft 宿主（Mod）把**真实 Vulkan 句柄**交给渲染运行时，并把每帧的图执行接到 0.2 边界上。
> 本文只覆盖接入方案与阶段拆分；不改变 CodeDesign 的权威性。

## 1. 已确认的宿主约束（读码结论）

| 约束 | 证据 |
| --- | --- |
| 渲染线程独占 | `PresentationTakeoverCoordinator` 类注释：render-thread-confined；`configure/beginFrame/presentFrame/close` 全在 `VulkanGpuSurface` 的 backend 方法里调用 |
| surface 构造后句柄才可取 | `VulkanGpuSurfaceMixin.barrieww$probeBorrowedBootstrapHandles` 在 `<init>(VulkanDevice;J)` 的 TAIL 调用 `MinecraftVulkanBootstrapHandles.extractBorrowedHandles` |
| 句柄可能不可用 | 仅当 `RenderSystem.getDevice()` 与 surface 的 `VulkanDevice` 是同一实例时才返回句柄，否则 `Optional.empty()` |
| 原生库路径 | `BarriEwwClientInitializer.nativeLibraryPath()` 在同一 TAIL 已可用；`CorePresentationRuntimeFactory` 用的就是它 |
| 关闭顺序 | `VulkanGpuSurface.close()` HEAD 关闭协调器；`VulkanDeviceMixin.close()` HEAD 清能力状态——**两者都早于 Minecraft 真正销毁 VkDevice** |
| 失败策略 | 协调器模式：失败即 `m_is_takeover_permanently_disabled = true`、记日志、**绝不向 Minecraft 抛异常**；destroy 失败后保持终态拦截，避免二次 swapchain |
| 可复用的句柄集合 | `PresentationBootstrapHandles`：instance / physical / logical / surface / graphicsQueue / presentQueue / 两个 family index |

## 2. 现有缺口

1. **没有生产版 create 请求构建器**：`RenderingRuntimeCreateInfo` + `RenderingProtocolRecords` + `RenderingRequestWriter` 只有 `RenderingProtocolGoldenGenerator` 在用（fixture 工具）。
2. **没有生产版帧宿主**：realize/enqueue 的编码与响应解析目前只存在于测试（`RenderingFrameRequestEncoder` 是生产类，但"写请求→调 binding→读响应"的胶水在测试里）。
3. **没有宿主资源导入调用点**：`barriEwwImportExternalImageVersion1` 已导出，Mod 未调用；Minecraft 颜色纹理的 `VkImage` 与布局尚未接出来。

## 3. 分阶段方案

### Phase 1 · Surface 生命周期接入（先做这一阶段）

**Core 新增** `Interoperability/RenderingRuntimeRequestWriter`
- 输入：`PresentationBootstrapHandles`、`RenderingLimits`、`deviceGeneration`、`hostOwnerGeneration`、enabled capability mask、`Arena`。
- 输出：`byte[]` create 请求（复用 `RenderingProtocolRecords.writeRuntimeCreate/writeRuntimeLimits` + `RenderingRequestWriter`）。
- 校验：句柄非零、limits 一致（`m_foundation_limits` 与 create 的三项额度必须相同，Native 与 Core 都这么要求）。
- 测试：与 `RenderingProtocolGoldenGenerator.buildRuntimeCreateRequest()` 对比结构（段集合/元素数），并断言非法句柄抛 `IllegalArgumentException`。

**Mod 新增** `RenderingRuntimeHost`（渲染线程独占，`AutoCloseable`）
- 构造：`nativeLibraryPath`、bootstap 句柄、`RenderingLimits`、`Logger`、注入的 `RenderingRuntimeCalls`（便于无原生单测）。
- `open()`：`binding.open` → 写请求 → `create` → 读 runtimeToken → `attachVulkanDevice(token, physical, logical, graphicsQueue, graphicsFamily)`；任一步失败 → `m_is_disabled = true` + 日志，返回 false。
- `close()`：`drain` → `destroy` → `binding.close()`；**幂等**；destroy 失败仅记录（地址已被消费，不重试）。
- 失败语义对齐协调器：打开失败后不再重试（避免反复创建），除非 surface 重建（新实例）。

**Mod 接线点**（`VulkanGpuSurfaceMixin`）
- `<init>` TAIL：在协调器之后创建 `RenderingRuntimeHost`（同线程、句柄已取到）。
- `close()` HEAD：先 `m_rendering_runtime_host.close()` 再关协调器（顺序无关，但都要在 Minecraft 销毁设备前完成）。
- `VulkanDeviceMixin.close()` HEAD：兜底调用一个进程级登记表里的 host 关闭（幂等），防止 surface 未关就销毁设备。

**Mod 测试** `RenderingRuntimeHostTests`（假 `RenderingRuntimeCalls`）
- 正常路径：create→attach 顺序、token 发布；
- create 失败 → 禁用、不 attach、不 destroy；
- attach 失败 → 仍 destroy（设备链可能已部分挂载）；
- `close()` 两次只 destroy 一次；
- 句柄缺失（`Optional.empty()`）→ 直接禁用且不建立 binding。

**验收**
- 启动日志出现 runtimeToken 与 attach 成功；
- 关闭日志顺序为 destroy → Minecraft 销毁设备；
- 全程不崩溃；失败路径只有一条日志与禁用标志。

### Phase 2 · 每帧帧宿主

**Core 新增** `Interoperability/NativeRenderingFrameHost`
- 把 `FramePipeline` 产出的 `FramePlan` + `RenderTaskBatch` + `ResourceRequestBatch` 编码成 realize/enqueue（复用 `RenderingFrameRequestEncoder`），调 binding，解析响应（frameTableToken、ticketToken、receipts、readback 字节）。
- 测试里的胶水迁入生产并复用（`ClearGraphRequestEncodingTests` 变成对它的调用）。

**Mod**：每帧在 `acquireNextTexture`/`present` 的既有钩子里驱动 host（先只做"clear→readback 校验"，不接管呈现）。
失败：录制/提交失败 → 保留真实 receipt、禁用后续帧、记录原因（不伪造成功）。

### Phase 3 · Minecraft 纹理导入与呈现

- 用 `MinecraftClearTakeoverReadiness.isMinecraftColorTextureReady()` 指向的宿主颜色纹理，取其 `VkImage` 与当前布局；
- 调 `barriEwwImportExternalImageVersion1`（token 由宿主分配），图里以 `BORROWED` 引用；
- readback 像素与宿主纹理比对；presentation 交给 X09–X13 的呈现卡片，不在本方案内。

## 4. 风险与决策点

| 项 | 决策 |
| --- | --- |
| VkDevice 与 surface 不同实例 | 直接禁用（不猜句柄）；日志说明原因 |
| surface 未关就销毁设备 | `VulkanDeviceMixin.close()` HEAD 兜底关闭，幂等 |
| 每帧失败 | 保留 receipt、禁用接管、单条错误日志；不重试同一 runtime |
| deviceGeneration / hostOwnerGeneration | 首版固定 1（设备只创建一次）；重建设备即新 host |
| 限额 | `RenderingLimits.createDevelopmentDefaults()`，后续按 settings 配置 |
| 线程 | 所有调用都在 Minecraft 渲染线程；host 构造时记录 owner 线程并断言 |

## 5. 第一阶段的完成定义

- Core 的 create 请求构建器有单测，且与 golden 结构一致；
- `RenderingRuntimeHost` 有 5 个假实现单测覆盖上述路径；
- `VulkanGpuSurfaceMixin` / `VulkanDeviceMixin` 各一处接线，日志可验证；
- `Mod` 构建与既有测试全绿；不改变现有 presentation 接管行为。

## 6. 实施记录

- **2026-11-25 Phase 1 完成**：
  - Core：`RenderingRuntimeRequestWriter`（生产版 create 请求，commit 22398eb）。
  - Mod：`RenderingRuntimeTransport` / `NativeRenderingRuntimeTransport` / `RenderingRuntimeHost` /
    `RenderingRuntimeHostFactory` / `RenderingRuntimeHostRegistry`；`VulkanGpuSurfaceMixin` 与
    `VulkanDeviceMixin` 已接线（commit bdc0bb7）。
  - 门禁：Mod `build` 通过（jacoco 0.9042）；Core `test`/`verifyNaming`/`jar` 绿。
  - 已知边界：transport 的 attach 成功路径只能在真机由宿主触发（Java 侧无法创建设备）；测试覆盖
    了 create/drain/destroy 与 attach 的失败报告。mixin 内逻辑已尽量搬进工厂以便单测。
- **下一步（Phase 2）**：Core `NativeRenderingFrameHost`（plan/batches → realize/enqueue → 解析响应）
  与 Mod 每帧驱动；之后再接 Minecraft 纹理导入（Phase 3）。

- **2026-11-25 Phase 2（Core 侧完成）**：`RenderingFrameTransport`（帧操作接缝）、`FrameProgress`
  （poll 快照，保留 native 状态码并集中解释）、`FrameExecutionOutcome`、`RenderingFrameExecutor`
  （编码 realize → realize → 编码 enqueue → enqueue → submitReady → 有界 poll → 返回回读字节；
  终态失败、poll 预算耗尽、plan/batch 身份不一致都明确报错）。`RenderingFrameExecutorTests` 用假
  transport 覆盖成功、终态失败、预算耗尽、realize 失败与身份不一致，并断言 enqueue 头里带上了
  真实的 frameTableToken。
- **暂缓**：Mod 侧的 `RenderingFrameTransport` 实现与 `host.executeFrame`。它们只有在有真实帧可执行
  （设备 + 目标纹理）时才可能被覆盖，提前接入会让 Mod 覆盖率从 0.90 掉到 0.82，因此等 Phase 3
  的纹理导入完成后随设备路径一起接入并测试。
