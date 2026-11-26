# Phase 3 · 宿主张量纹理导入接缝设计（2026-11-25）

> 范围：把 Minecraft 主颜色纹理以 `VkImage` 导入渲染运行时，作为 `BORROWED` 资源参与图执行。
> 本文只给设计，不含实现。

## 1. 已确认的取用方式（读码结论）

| 事实 | 依据 |
| --- | --- |
| 不需要 mixin/accessor | `VulkanGpuTexture.vkImage()` 与 `VulkanGpuTextureView.vkImageView()` 都是 **public** 方法；`GpuTextureView.texture()` 返回 `GpuTexture`，向下转型即可取 `vkImage()` |
| 纹理元数据齐全 | `GpuTexture`/`GpuTextureView` 提供 `getFormat()`（`GpuFormat`）、`getWidth(0)`、`getHeight(0)`、`getMipLevels()`、`getDepthOrLayers()`、`usage()`、`isClosed()` |
| 就绪判定已存在 | `MinecraftClearTakeoverReadiness.isReady(texture, view)` 已校验：颜色 aspect、extent>0、单 mip 单层、baseMip=0、usage 含 `COPY_SRC|TEXTURE_BINDING` |
| 渲染目标入口 | `GameRenderer.mainRenderTarget()` → `getColorTextureView()` / `getColorTexture()`；`RenderTarget.width/height` 可直接读 |
| **布局不可查询** | `GpuTexture`、`RenderTarget`、`VulkanGpuTexture` 都没有 `VkImageLayout` 访问器——Minecraft 不对外暴露当前布局 |
| 可映射的格式 | 我方 `ImageDescription` 只有 7 个格式；宿主主目标通常是 `RGBA8_UNORM`（→ `R8G8B8A8_UNORM=1`）或 HDR 的 `RGBA16_FLOAT`（→ `R16G16B16A16_FLOAT=3`），其余（SNORM/UINT/SINT/RGB8…）必须拒绝 |

**结论**：布局必须由调用方声明，且调用方只能在"自己知道纹理处于哪个布局"的时机导入——这决定了接缝 API 与接线点。

## 2. 接缝设计

### 2.1 Mod 侧捕获类型

```java
public final class MinecraftHostColorTexture {
    static Optional<MinecraftHostColorTexture> tryCapture(GameRenderer gameRenderer,
                                                          int declaredLayout);
    long vkImageHandle();     // VulkanGpuTexture.vkImage()
    int neutralFormatCode();  // GpuFormat → 1 / 3，其它返回 0
    int width();
    int height();
    int declaredLayout();     // 调用方声明，原样传给 Native
}
```

`tryCapture` 的拒绝条件（返回 `Optional.empty()`，只记录一次原因）：
1. `MinecraftClearTakeoverReadiness.isGameRendererColorTextureReady` 为 false；
2. `texture` 不是 `VulkanGpuTexture`（例如后端切到 OpenGL）；
3. `GpuFormat` 不在可映射集合（`RGBA8_UNORM` / `RGBA16_FLOAT`）；
4. 声明的布局不是 `COLOR_ATTACHMENT_OPTIMAL` / `SHADER_READ_ONLY_OPTIMAL` / `TRANSFER_SRC_OPTIMAL` / `GENERAL` 之一——
   其它布局对"读内容"没有意义，导入后必然被误用。

### 2.2 宿主侧导入调用

`RenderingRuntimeTransport` 增加一个方法（生产实现转 `NativeRenderingProtocolBinding.importExternalImage`）：

```java
void importExternalImage(long registrationToken, long imageHandle, int neutralFormat,
                         int width, int height, int initialLayout)
        throws RenderingOperationException;
```

`RenderingRuntimeHost.importHostColorTexture(MinecraftHostColorTexture texture)`：
- 未 open / 已 disabled → 直接返回 false（不重试）；
- 用**单调递增的 token**（从 9001 起）注册，避免与已注册 token 冲突（Native 对重复 token 返回 `INVALID_ARGUMENT`）；
- 记录 `(textureIdentity, extent, format, token)`，供后续图定义引用；
- 失败：记录一次、标记该纹理不可用，不影响其他路径。

### 2.3 接线时机（关键）

布局是声明出来的，所以必须选一个"声明为真"的时机：

| 候选点 | 纹理当时布局 | 可用性 |
| --- | --- | --- |
| surface 构造 TAIL | 尚未首次渲染，通常是 `UNDEFINED` | 只能声明 `UNDEFINED`；导入后只能作为**写目标**（clear 覆盖），不能 load 内容 |
| `acquireNextTexture` HEAD | 上一帧 `present` 后，Minecraft 尚未开始新一帧渲染 | 布局同样不可靠（可能仍是上一帧的 attachment 布局） |
| **`blitFromTexture` HEAD（推荐）** | Minecraft 刚把主目标渲染完并作为 copy 源使用 → `COLOR_ATTACHMENT_OPTIMAL` 或 `TRANSFER_SRC_OPTIMAL` | 声明的布局与真实布局一致的概率最高；且此刻"接管画面"语义正确 |
| `present` HEAD | 我方录制刚结束，布局由我方决定 | 只有在我方自己写过该纹理时才知道，首次导入不适用 |

**首版决定**：在 `blitFromTexture` HEAD 捕获并以 `COLOR_ATTACHMENT_OPTIMAL` 导入；若当帧 `isReady` 为 false（MC 正在 resize 或重建目标），跳过本帧并在下一帧重试捕获（token 递增）。
**重建规则**：纹理身份（`GpuTexture` 引用）或 extent 变化 → 视为新纹理，重新捕获并分配新 token；旧 token 不撤销（Native 侧保留其登记，直到运行时销毁），文档写明这是首版的已知浪费。

### 2.4 失败与降级

- 任何一步失败都只记录一次并继续原版渲染；不重试同一 (纹理, extent) 组合。
- 运行时未 attach 设备时，导入返回 `OPERATION_FAILED`；host 记录后不再尝试，直到下一个 surface 生命周期。
- 后端不是 Vulkan（`GpuDeviceBackend` 不是 `VulkanDevice`）时整条路径不激活（与现有 `MinecraftVulkanBootstrapHandles` 一致）。

## 3. 测试计划

| 层 | 用例 |
| --- | --- |
| `MinecraftHostColorTextureTests`（Mod，mockito） | 就绪 false → empty；非 `VulkanGpuTexture` → empty；`RGBA8_UNORM` → 1、`RGBA16_FLOAT` → 3、`RGBA8_SNORM` → 0；非法声明布局 → empty；正常捕获返回 vkImage/尺寸/布局 |
| `RenderingRuntimeHostTests`（假 transport） | 未 open 时导入返回 false；transport 抛错 → 记录且返回 false、host 不进入 disabled；token 单调递增 |
| 设备路径（Native/真机） | 已由 `BarriEwwClearGraphIntegrationTests` 覆盖"宿主句柄导入 + 纯 LOAD 帧"；Phase 3 之后补一条"导入 MC 纹理 + clear 覆盖 + 回读"的真机用例（需要宿主纹理，留在宿主联调） |

## 4. 明确不做的事

- 不查询布局（Minecraft 不提供），不猜测；布局由调用方声明并被 Native 原样使用。
- 不转移所有权：导入的 `VkImage` 由 Minecraft 销毁，native 侧只借用。
- 不在导入时读取内容（readback 是图里的显式 pass，不是导入副作用）。
- 不自动重导入：重建由宿主按 §2.3 的规则显式发起。

## 5. 实施记录（2026-11-25，commit 5aed061）

- 已实现本文 §2 的接缝：`MinecraftHostColorTexture`（GameRenderer 与 texture/view 两个入口）、
  `RenderingRuntimeTransport.importExternalImage`、`RenderingRuntimeHost.importHostColorTexture`
  （按纹理身份 + extent 去重、token 从 9001 单调递增、失败只记录），并在
  `VulkanGpuSurfaceMixin.blitFromTexture` HEAD 以 `COLOR_ATTACHMENT_OPTIMAL` 捕获导入。
- 与 §2.1 的差异：捕获入口由 `Minecraft.getInstance()` 改为显式接收 `GameRenderer`（便于单测），
  mixin 负责解析 `Minecraft.getInstance().gameRenderer`。
- 门禁：Mod `build`（jacoco 0.9045）通过；Core `test`/`verifyNaming`/`jacoco` 绿。
- 尚未做：把导入的 token 真正写进一张图（需要图定义 + 帧执行驱动）；因此 Mod 侧的
  `RenderingFrameTransport` 实现与 `host.executeFrame` 仍暂缓，等这条链有真帧可跑时一起接入。

## 6. 宿主帧定义与像素比对（2026-11-25）

- `RenderingGraphFactory.createHostColorGraph(...)`：只有颜色槽 0（无深度），`AttachmentLoadPolicy.CLEAR`
  + `FULL_RANGE`，输出一个 `READBACK/HOST_READ`（与图片同叶）。
- `Interoperability/HostColorFrame.prepare(...)`：建 BORROWED 图片描述（`COLOR_ATTACHMENT|TRANSFER_SOURCE`）、
  注册表、定义、prepare/freeze/compile、`ResourceRequestEntry(..., externalRegistrationIdentifier = token)`、
  scope-only 批次、回读窗口；`execute(RenderingFrameExecutor)` 返回回读字节。
- `HostColorFrame.countMatchingTexels/matchesClearColor`：按 8 位四舍五入比较 RGBA，逐 texel 精确匹配，
  不接受容差。
- 测试：`HostColorFrameTests` 覆盖"借用 + 清屏 + 回读输出 + 单 graphics pass + 零任务批次"、
  执行返回字节、缺 token 拒绝、像素比对（含单通道差 1、空/奇数长度、null）。
- **未接线的最后一段**：FFM 帧传输实现（`RenderingFrameTransport` 的 `NativeRenderingProtocolBinding`
  版本）与 Mod 的每帧调用。它是纯设备路径：没有真实设备时只能走到"未挂设备 → OPERATION_FAILED"
  的失败分支。当前 Core 覆盖率余量 23 行、Mod 约 4 行，塞入约 120 行不可覆盖代码会直接破 90% 门禁，
  因此按既定原则（不以 SKIP/豁免代替）暂缓；设备侧的证据目前由
  `Native/tests/Rendering/Execution/ClearGraphIntegrationTests.cpp` 提供（导入宿主图像 + 纯 LOAD 帧 →
  256/256 texel 匹配）。

## 7. 最后一段已接（2026-11-25，commit 75d9f6a）

按"方案 1：先腾覆盖率预算"完成：

- 腾预算的真实测试：`RenderingProtocolCodeTests`（全部枚举→线值映射、单 bit 用量、null 拒绝）、
  `UploadPassHelperContractTests`（prepare 发布/拒绝、buildTasks 分块、无候选不建批次）、
  `MaterialTextureChannelTests`（三种引用种类、值语义、拒绝组合）。Core 可用余量从 23 行升到 84 行。
- Core 新增 `NativeRenderingFrameTransport`：自带 FFM 绑定，实现四个帧操作并自行解码响应；
  `RenderingFrameTransport` 改为 `extends AutoCloseable` 且 `close()` 不抛受检异常。
- Mod：`RenderingRuntimeTransport.createFrameTransport(runtimeToken)` 与
  `RenderingRuntimeHost.executeHostColorFrame(HostColorFrame)`。
- 测试：Core 的 `nativeIntegration` 覆盖四个帧操作在真实边界上的失败路径；Mod 用假帧传输覆盖
  字节返回与未 open 拒绝。
- 现状：Java 侧从"导入 token"到"执行帧并拿回读字节"已经全通；**真机上仍由 Native 的设备测试
  提供像素证据**（导入宿主图像 + 纯 LOAD → 256/256 texel），Java 的帧路径在真机上需要宿主
  在游戏内触发（attach 只可能由真实设备完成）。
