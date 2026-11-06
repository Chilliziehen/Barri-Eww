# ADR-0006: Native-owned Minecraft presentation

- **状态**: Accepted (2026-07-31，所有者逐项裁决 D1–D6、D8–D10)；
  D3/D4 的图侧静态预录与一次性查询假设于 2026-11-05 被
  [ADR-0007](ADR-0007-DynamicFramePlanningAndUnifiedResources.md) 部分取代，详见对应修订。
  - **D2 接管点**：D9 第 1 步的实现细节已定案为仅注入 `VulkanGpuSurface` 后端；
    保留外层 `GpuSurface` 状态机自然满足两个 `isAcquired()` 门控与 blit 后 present 前置条件。
  - **D7 GUI alpha**：`待实测`，由 D9 第 3 步给出答案；**D8.4 的混合公式在其定案前不完备**，
    实现时不得自行假定。
  - 除上述待实测项及 ADR-0007 明确修订的范围外，本 ADR 条款保持已批准状态。
- **整理日期**: 2026-11-06。D9.1 是已记录的清色接管验收；D9 后续合成/世界图步骤及
  多 primary 动态接入仍是目标，不得从 Accepted 状态推断已全部实现。
- **决策者**: 项目所有者 (Chilliziehen)、Claude
- **关系**: 把 ADR-0004 的 Native-owned presentation 模型延伸到 Minecraft 宿主，
  **不引入第二种 presentation 模式**。图侧执行遵守 ADR-0007；宿主纹理按 D5.2 借用，
  不依赖 P22 BECS ImportedImageBinding。与 ADR-0005(场景数据/DSL)正交。

---

## Context

ADR-0004 已固化 standalone 形态：宿主(Java/GLFW)拥有 window/instance/surface/device/
queues，Native 拥有 swapchain、image views、per-frame 同步与 generation。

Minecraft 26.2 的现实是 `com.mojang.blaze3d.vulkan.VulkanGpuSurface` 自行持有 surface、
swapchain、swapchain images、acquire/present semaphores 与 present queue。本项目要求
一个 surface 的呈现由单一 owner 协调，不能让宿主和 Native 各自独立驱动 swapchain；
由同一 owner 按后端规则创建 replacement 并退休旧 generation 不属于双重接管。

曾评估的替代方案 **Minecraft-hosted presentation**(Blaze3D 保留 swapchain，Barri-Eww
只替换世界渲染)已被否决。否决理由**不是**"避免图像跨 API 回传 Java"——两种方案都不
存在图像回传，跨边界的只有句柄，内容全程驻留显存。真实理由是：

1. 单一 presentation 模型，ADR-0004 的运行时直接适用，不必长期维护双宿主模式；
2. 完整掌握 present，为 HDR/PQ、frame pacing、frame generation、latency marker 预留空间，
   具体功能及接口仍须各自设计和验证；
3. 我方掌握最终提交与呈现，宿主 GUI 的数据就绪仍受其提交时机约束，接入时点见 D6。

需要明确记录的是：**Native 完全接管并不能消除跨边界的图像共享，只是把方向反转**。
Minecraft-hosted 是我方写入 MC 拥有的图；Native-owned 是 MC 的 GUI 图交由我方合成。
两者都需要明确借用所有权与同步；本路径的具体机制按 D5.2，不使用 P22 的 BECS 导入记录。

### 实测依据(2026-07-26 反编译 MC 26.2)

帧执行流：

```text
Minecraft.runTick()
├─ windowSurface.acquireNextTexture()                        Minecraft.java:1245
├─ gameRenderer.extract(deltaTracker, advanceGameTime)       Minecraft.java:1277
├─ gameRenderer.render(deltaTracker, advanceGameTime)        Minecraft.java:1283
│   ├─ LevelRenderer.render(...)
│   └─ 手 / HUD / GUI ────────────────────→ mainRenderTarget
├─ colorTexture = gameRenderer.mainRenderTarget().getColorTextureView()
│                                                            Minecraft.java:1289
├─ windowSurface.blitFromTexture(encoder, colorTexture)      Minecraft.java:1294
└─ windowSurface.present()                                   VulkanGpuSurface.java:404
```

六项历史版本事实（源码位置属于上述反编译版本）：

1. **acquire 先于 render**(`Minecraft.java:1245`)。`imageIndex` 在图执行前已知，
   允许 presentation 按 imageIndex 选择局部预录命令；这不证明世界图命令可预录，也不禁止
   本帧世界图任务生成与录制。
2. **`mainRenderTarget` 句柄按 generation 稳定**：`GameRenderer` 的
   `private final RenderTarget mainRenderTarget`，构造期 `new MainTarget(w, h)`
   (`GameRenderer.java:163`)，此后仅 `resize()`(`GameRenderer.java:296`)。
   每帧变化的是内容而非句柄。
3. **Minecraft 每帧 clear 该 target**，使用 `guiRenderState.clearColorOverride`
   (`GameRenderer.java:407`)。
4. **`VulkanCommandEncoder` 暴露可注入接缝**：`waitSemaphore` / `execute(VkCommandBuffer)`
   / `signalSemaphore` / `submit`(`VulkanCommandEncoder.java:155/164/173/198`)。
   Minecraft 自身的 blit 正是经此路径提交(`VulkanGpuSurface.java:398-400`)。
5. **Minecraft 全程将纹理保持在 `VK_IMAGE_LAYOUT_GENERAL`**：创建时即
   `UNDEFINED(0) → GENERAL(1)`(`VulkanGpuTexture.java:47/62-63`)且此后不再转换；
   `blitFromTexture` 对源纹理**不发任何 barrier**，直接以
   `srcImageLayout = 1 (GENERAL)` 调用 `vkCmdBlitImage`(`VulkanGpuSurface.java:366`)。
   Minecraft 以「一律 GENERAL」换取免除布局跟踪。
6. **main render target 的 color texture 含 `SAMPLED` usage**：`MainTarget` 以
   `usage = 15` 创建(`MainTarget.java:79`)，按 `VulkanConst.textureUsageToVk` 展开为
   `TRANSFER_DST | TRANSFER_SRC | SAMPLED | COLOR_ATTACHMENT`。因此合成可直接采样该纹理，
   无需先行拷贝。

## Decision

### D1. Presentation 所有权：Native 完全接管 `已裁决`

- 已成功接管的 surface generation 中，Minecraft 不再创建或驱动 swapchain；未接管及
  已安全交还的 generation 仍由宿主处理，符合 D2/D10 的 readiness 与回退协议。
- **Native 拥有**：swapchain 与 image views、acquire/present、per-frame 同步对象、
  frame slot、presentation generation 与 recreation。
- **Minecraft 保留**：`VkInstance`、physical device、`VkDevice`、queues、`VkSurfaceKHR`
  ——与 ADR-0004 中 Java bootstrap 的角色同构。
- 不引入第二种 presentation 模式；ADR-0004 的所有权矩阵在 Minecraft 宿主下按上述映射
  继续有效。

### D2. D9 第 1 步接管点 `已裁决(实现细节)`

D9 第 1 步严格在 `VulkanGpuSurface` 后端层注入，不取消外层 `GpuSurface`、
`Minecraft.renderFrame` 或 `LevelRenderer`，也不注入 `VulkanCommandEncoder`：

| 接管点 | 后端位置 | D9 第 1 步动作 |
| ------ | -------- | -------------- |
| swapchain 创建 | `VulkanGpuSurface.configure` | generation readiness 完整且 Native 已呈现 priming 帧后，取消本次后端 configure |
| acquire | `VulkanGpuSurface.acquireNextTexture` | Native `beginFrame` 后取消后端 acquire |
| blit | `VulkanGpuSurface.blitFromTexture` | taken-over generation 中取消为空操作 |
| present | `VulkanGpuSurface.present` | Native 清色并 present 后取消后端 present |
| teardown | `VulkanGpuSurface.close` | 在 vanilla teardown 前对 Native coordinator 做唯一一次 close；checked failure 记录一次 ERROR 后继续 vanilla close |

外层 `GpuSurface` 先调用后端、再更新自身状态：configure 后保存 configuration，acquire 后置
`hasImageAcquired=true` / `hasBlittedTexture=false`，空 blit 后置 `hasBlittedTexture=true`，present
后清除 acquired。因此两个 `isAcquired()` 门控和「必须先 blit 才能 present」前置条件自然成立；
实现不得伪造 `GpuSurface` 私有 wrapper 状态，也不得伪造 `VulkanGpuSurface.currentImageIndex`。
接管期间 vanilla swapchain 保持为 0。

configure 取消属于 generation 决策，且只发生在 coordinator 已创建、acquire、清色并实际
present 一个 Native priming 帧之后。readiness 不完整或安全关闭旧 generation 后 replacement
失败时，本次不取消，允许 vanilla 创建 swapchain；旧 generation 关闭失败、Native 所有权不确定
时继续取消，避免同一 surface 上出现双 swapchain。

一旦任一安全 `false` 返回允许 vanilla 在该 surface 上创建 swapchain，coordinator 永久关闭该
surface 的后续 takeover 尝试；未来 `configure` 不再创建 Native runtime。§6.7.1 固定 destroy
返回后 opaque address 永久失效，且当前 Native boundary 在形成 operation result 前执行 `delete`；
因此 returned failure 与 invocation Throwable 均不得重试同一 address。Core 在唯一一次 destroy
attempt 后无条件标记 closed 并关闭 library Arena，coordinator 丢弃 runtime reference。Mixin 对
checked failure 只记录一次完整 ERROR 并继续 vanilla teardown；Mod 无法安全延长 Minecraft-owned
device/surface/queue 的生命周期，重复 close callback 不再调用 coordinator 或重复记录日志。

MC26.2 的 resize 顺序已实测并由字节码确认：`Minecraft.runTick` 先以新 window extent 调用后端
`configure`，`GameRenderer.render` 随后才把 `mainRenderTarget` resize 到新 extent，且该 resize
之后没有第二次后端 configure。D9 第 1 步不导入或读取宿主纹理，因此此阶段只校验 view/texture
非空、color aspect、`COPY_SRC | TEXTURE_BINDING` usage、正数二维单 layer 与有效 mip 等静态属性；
Native runtime 始终使用本次 `GpuSurface.Configuration` 的新 extent。D9 第 2 步起一旦导入并合成
宿主纹理，必须在 target resize/generation 通知之后对 imported generation 强制执行 exact extent
校验；本阶段澄清不修改 D8.2 的合成契约。

### D3. RDG 与 presentation 的职责边界 `已裁决`

**采用单一交接点：图产出 output image，presentation 侧持有其余一切。**

| 归属 | 内容 |
| ---- | ---- |
| **RDG / 世界图执行侧** | 声明图内资源、计算本帧依赖/同步并组织任务；**逻辑拥有 output image**(每帧槽一张)，通过统一 GPUResourceManager 分配、解析与退休物理资源 |
| **Presentation runtime(宿主特定)** | swapchain 与 image views、宿主 GUI 纹理导入、合成 pipeline 及其固定 barrier 集合、acquire/present、fence/semaphore、frame slot、generation、recreation |

交接契约固化于 **§9.17 GraphOutputTable**：format/extent/final layout/帧槽多重性。
swapchain image 与宿主 GUI 纹理**不进入 BECS**。

#### 论证订正

本 ADR 初稿曾以「barrier 必须编译期计算，故这两个资源必须进 RDG 体系」为决定性理由。
**该论证不成立，特此订正**：presentation 的 barrier 是封闭集合(swapchain image 只有
`UNDEFINED`/`PRESENT_SRC` → 写入布局 → `PRESENT_SRC`；宿主 GUI 纹理只有「宿主写完 → 我方读」)，
其转换策略可以预定义，但本帧选择的物理对象、入口状态、宿主交接与等待条件仍须正确
实例化。T0 不要求这些未知输入在加载时猜定；世界图与固定呈现尾段按各自职责分析同步。

#### 真实理由：图的可移植性

选择单一交接点的决定性理由是**图必须能在 standalone、Minecraft 宿主与离屏测试中原样执行**。
若 swapchain image 与宿主 GUI 纹理进入图的资源模型，世界图即与 Minecraft 强耦合：离屏 GPU
测试须伪造宿主纹理，或图按宿主分叉。本项目的正确性建立在 GPU 级测试之上，该代价将长期偿付。

次要理由：presentation 的 barrier 集合封闭，手写一次、验证一次即可长期稳定；RDG 编译器
不必处理 swapchain image 的多重性展开；复用 ADR-0004 的 ownership 和帧循环基础。
这不表示宿主纹理合成、多命令序列和细粒度 generation 退休已经全部实现。

已评估并否决的替代方案：**全进 RDG**(swapchain image 与 GUI 纹理作为 imported resource
进图、合成为图的尾段)——牺牲图的可移植性，且迫使纯离屏模块也携带 presentation 尾段。

#### 零拷贝取舍

图直接写 swapchain 在部分管线中可以省去最终一次读写；带后处理也不必然排除最后一个
Pass 直接输出。当前项目仍选择 GraphOutput 交接，以保持世界图可移植并集中处理宿主 GUI。
这是已批准的产品取舍，不依赖“后处理一定不能直接写 swapchain”的绝对化前提。性能若
成为实际瓶颈，再独立评估接口变更，不据此悄悄增加第二条呈现路径。

#### 可能的演进方向（非承诺）

若 presentation 侧的合成逻辑将来复杂到需要美术可控(见 D8)，一种可选形态是把 presentation
段本身表达为**第二张图**(世界图保持可移植，宿主特定的合成图导入 GUI 纹理与 swapchain image，
两者由同一 RDG 编译器编译)。**此为备选方向，非既定演进路径**——presentation 图化的需求是否
真实出现尚不确定，不得据此提前引入图组合机制。

### D4. 图提交契约与 presentation 局部预录矩阵 `已裁决，2026-11-05 修订`

#### D4.1 图工作交接：primary 提交序列（已批准目标）

世界图对 presentation 交付 primary 序列，与 presentation primary 按计划顺序提交。
此边界不要求 secondary + `vkCmdExecuteCommands` 交接；Worker 内部若使用 secondary，
须先在图侧完成合法的作用域/继承配置并汇入可提交 primary。示意如下：

```text
graphPrimary[frameSlot][lane]          本次图执行的冻结命令，可新录制或复用，与 imageIndex 无关
presentationPrimary[frameSlot][imageIndex]

vkQueueSubmit(queue, { graphPrimary[frameSlot][*], presentationPrimary[frameSlot][imageIndex] })
```

理由：

1. **现有实现已产出 primary**。`CommandBufferRecorder` 的 begin 路径不设
   `VkCommandBufferInheritanceInfo` 亦不设 `RENDER_PASS_CONTINUE`，测试夹具按
   `VK_COMMAND_BUFFER_LEVEL_PRIMARY` 分配；原 2026-07-26 决策记录为 61 个用例、3000+ 断言。
   改用 secondary 需改动 recorder begin 路径与全部夹具，并重新验证 dynamic rendering 在
   secondary 中的行为。
2. **排序机制与 D6 同源**：同批内命令缓冲具有明确 submission order，presentation primary
   起始的 barrier 覆盖同队列更早的相关命令并建立依赖；顺序本身不等于 GPU 工作全部串行
   完成。无需 `vkCmdExecuteCommands`，亦无 inheritance info。
3. **所有权更清晰**：图拥有自己的 primary，presentation 拥有自己的 primary，提交仅为数组
   拼接；任一方都不录制对方的命令。

实施需要让内部提交接口接受命令序列，例如 `std::span<const VkCommandBuffer>`。
当前代码仍是单个 `VkCommandBuffer` 参数，本段不是已完成修改的记录。内部 C++ 接口
可以随实现演进，跨 FFM 的现有 Version 1 symbol/布局必须保持原语义，新增动态批次
owner 与生命周期需独立版本化。

图的 primary 与 `imageIndex` 无关，因此世界渲染命令不随 swapchain image 数量(2–4)复制；
只有 presentation primary 按 `imageIndex` 展开。图的 lane/批次数可以随 FramePlan 变化，
上例的二维索引是归属示意，不保证命令数组在整个 graph generation 中恒定。实际提交使用
本次执行冻结的序列；跨队列工作还须由提交系统显式安排 semaphore 与 ownership transfer，
本节的同一 graphics queue 拼接示例不能替代这些同步。

#### D4.2 presentation primary 的固定构成

```text
timestamp begin
barrier hostGuiTexture → 合成读取布局        // 兼作与宿主提交的同步点（D6）
barrier graphOutput    → 合成读取布局
<composite graphics pass> → swapchainImage[imageIndex]
barrier swapchainImage → PRESENT_SRC
timestamp end
```

#### D4.3 世界图交接查询面（目标接口）

**静态模块适配**：对于已物理化且输出稳定的模块，适配器可以在装载期查询输出与命令，
为后续提交提供稳定视图。它描述静态路径可采用的接入方式，不表示当前 clear runtime
已经实现完整 loaded-module owner 或下面所有访问器。

**动态图目标接口（ADR-0007）**：世界图在 BuildTasks/录制完成后提供本次提交的不可变
命令序列、output 物理 generation、final layout 和完成依赖。presentation 每帧接受该描述，
不重走图遍历，不把本次动态命令数组当作装载期常量。输出 generation 未变时仍复用 sampled
view、descriptor 与局部 presentation 缓存；变化时先重建并安全退休旧绑定。

下面访问器是静态 owner 的设计示意；动态 FramePlan 必须提供对应执行身份与稳定租约，
不能将新动态列表直接写入旧 owner 的缓存或修改既有 Version 1 FFM 布局。

采用普通 C++ 访问器（`std::span` 传递命令缓冲序列），不做定长 POD ABI 记录——该接口位于
Native 内部两个子系统之间，既不跨 FFM 也不跨版本边界：

```text
frameSlotCount()                       // = §9.17 outputCount
commandBuffers(frameSlot) -> std::span<const VkCommandBuffer>
outputImage(frameSlot)    -> VkImage
outputFinalLayout()       -> VkImageLayout      // §9.17 header
outputFormat() / outputExtent()
```

依赖方向严格单向：presentation 知晓模块的输出契约，**模块不知晓 presentation 存在**——
模块内不含 swapchain、宿主类型与合成逻辑。

#### D4.4 output 的 sampled view 由 presentation 构造

§9.17 只暴露 image slot。图为渲染进 output 自有 color-attachment view；合成所需的 sampled
view 由 presentation 自行创建并拥有，缓存身份必须包含 output 物理 generation，不能只
包含 swapchain generation。图输出重建或宿主换代时，使相关 view/Descriptor/命令缓存
失效，等待所有使用完成再退休；避免让世界图声明只供宿主尾段使用的 view。

#### D4.5 合成为图形 pass；presentation 不受 §9.8 约束

`vkCmdBlitImage` 无法进行 alpha 混合，而世界在下、宿主 GUI 在上必须混合，故合成必须是
一次全屏图形 pass（采样两张图像并 blend）。

本合成方案经 descriptor set 采样图像，buffer device address 不替代 sampled-image
绑定。**合成管线
不在图内**（D3 的直接后果），属 presentation 侧手写实现，不经 BECS，因此**不受 §9.8
「v0.1 管线布局仅 push constants、资源经 device address 到达着色器」的约束**，可自由使用
descriptor set。为支持合成而向 BECS ABI 增加 descriptor table 是不必要的。

### D5. 宿主纹理导入契约 `已裁决`

#### D5.1 导入范围：仅 color texture

只导入 `gameRenderer.mainRenderTarget()` 的 **color texture**，不导入 depth texture。
合成为 2D alpha 混合，不需要宿主深度。

#### D5.2 不走 P22；这是 presentation 侧的借用句柄

**订正初稿**：初稿称「以 P22 ImportedImageBinding 导入，按 importIdentifier 绑定」。
该表述与 D3 冲突并已废止——P22 是 **BECS** 的 imported entry 机制(`importIdentifier`
位于 BECS image table)，而 D3 已裁决宿主 GUI 纹理**不进入 BECS**。

三类资源的归属如下，presentation 路径**完全不依赖 P22**：

| 资源 | 归属 | 进入 BECS |
| ---- | ---- | --------- |
| graph output image | RDG 逻辑拥有，统一物理层创建/管理；现行 image table 内的 **created** 条目 | 是（§9.17） |
| swapchain images | presentation 拥有 | 否 |
| 宿主 GUI 纹理 | presentation **借用** | 否 |

宿主 GUI 纹理仅是 presentation 侧持有的一个借用 `VkImage` 句柄，其校验契约为 presentation
内部实现，无 `importIdentifier`、无 BECS binding record。P22 仍为将来的**图级**导入
（例如图需采样 Minecraft 方块图集）所需，但**不是本路径的前置依赖**。

#### D5.3 布局策略：保持 GENERAL，只发内存 barrier

依 Context 事实 5，宿主纹理恒为 `VK_IMAGE_LAYOUT_GENERAL`。我方**不做布局转换**，
只发内存 barrier（`srcAccess = MEMORY_WRITE` → `dstAccess = SHADER_READ`），
采样时仍以 GENERAL 为布局。

决定性理由是**宿主对该纹理的其他用途同样假定 GENERAL**，不止 blit：

```java
postChain.process(this.mainRenderTarget, this.resourcePool);   // GameRenderer.java:234 / :431
Screenshot.takeScreenshot(this.mainRenderTarget, ...);         // GameRenderer.java:473
```

后处理链与截图都会读取它。若我方将其转为 `SHADER_READ_ONLY_OPTIMAL` 而未转回，这些路径
即进入未定义行为，且症状（截图花屏、后处理异常）与渲染主线索无关，极难定位。保持 GENERAL
使之**构造上安全**，而非依赖「记得转回」的约定。D10 的延迟回退路径同样受益。

GENERAL 与只读优化布局的性能差异取决于设备，合成成本应实测；保留 GENERAL 的
主要依据是宿主资源状态契约，不以“开销必然可忽略”代替验证。

**禁止**以 `VK_IMAGE_LAYOUT_UNDEFINED` 作为 `oldLayout`——那将丢弃图像内容，GUI 随之消失。

#### D5.4 Generation 触发：hook `resize()` + 句柄比对兜底

- **主路径（D9 第 2 步接入时实现）**：Mod 侧 mixin 钩住宿主 target resize，通知
  presentation 换代；具体 HEAD/TAIL 与 detach 顺序见下文。当前第 1 步不导入宿主纹理。
- **兜底**：generation 校验时比对 `VkImage` 句柄（指针比较，开销可忽略），防止宿主在
  未钩住的路径上重建纹理。
- 换代时重建导入绑定、sampled view 与依赖其句柄的 presentation 局部预录命令缓冲；沿用 ADR-0004 D3 的
  old-swapchain 与 generation 退休策略，不依赖全局 `vkDeviceWaitIdle`。
- 引用宿主图像的局部缓存须同时满足 generation 稳定、借用期限和在途使用约束，
  不能只因裸句柄数值未变就认定旧缓存仍有效。
- `GameRenderer.resize()` HEAD 必须经 additive FFM detach 先退休所有引用旧宿主 image 的
  view/descriptor/预录命令；若此时已 acquire，保留同一 Native swapchain runtime 与 open frame
  并使该帧走 clear 输出。detach 失败则取消完整 resize，禁止宿主销毁仍被借用的 image。
  `RenderTarget.resize()` TAIL 发布新 generation 并请求 configure。禁止进入「已接管但无
  runtime」状态，以维持 D10.3 每帧有输出不变式。
- 若宿主改用池化/轮换图像，应先重新确定身份、借用与同步契约，再按实际代际更新
  绑定和录制。有限集合可选局部矩阵缓存，不能把预枚举当作唯一正确处理方式。

#### D5.5 已知限制：手部遮挡不正确

取消 `LevelRenderer.render` 后，Minecraft 的深度缓冲内不含世界深度，而**手部**由
Minecraft 以深度测试绘入 main render target。缺少世界深度时手部将无条件绘出；合成为
「宿主 GUI + 手 覆盖于世界之上」，因此**手部恒在最前**。

绝大多数情形下观感正确（手本就贴近相机），但**玩家嵌入方块、手部本应被遮挡时会穿模**。

该项**不阻塞 MVP**，在此记录以免日后被反复当作缺陷排查。将来修正的两条路径：将我方深度
提供给 Minecraft 的手部渲染，或将手部一并纳入我方渲染。

### D6. 提交边界：独立提交 `已裁决`

**Barri-Eww 自行 `vkQueueSubmit`，完全不注入 Minecraft 的 `VulkanCommandEncoder`。**
这一 ownership 和接管方向保持有效；动态任务、队列依赖和合成所需接口仍按增量实现，
不承诺现有 runtime 无需任何适配。

#### 决定性依据：Minecraft 的提交与呈现只隔一行

```java
RenderSystem.getDevice().createCommandEncoder().submit();   // Minecraft.java:1308
if (this.windowSurface.isAcquired()) {
    this.windowSurface.present();                            // Minecraft.java:1310  ← 接管点
}
```

Minecraft 每帧只有这一次 `submit()`(`blitFromTexture` 在 `:1294` 仅录入 submissionBuilder，
不提交)。我方在 `present()` 接管点提交时，Minecraft 的全部 GUI 工作已提交完毕。

在确认宿主 GUI 与我方合成由**同一 graphics queue** 按上述顺序提交的前提下，宿主到
合成的交接不需新增跨队列 semaphore。Vulkan 的 submission order 语义规定 pipeline barrier
的第一同步域覆盖同一队列上提交顺序更早的所有命令，因此我方 primary 起始处的一次 barrier
(src = `COLOR_ATTACHMENT_OUTPUT | TRANSFER`，srcAccess = `MEMORY_WRITE`)即与 Minecraft
的 GUI 写入建立执行与内存依赖。该 access 契约与 D5.3 一致；stage mask 仍限制实际执行依赖范围。

#### 接管点与呈现阶段对应

| Minecraft 方法 | Barri-Eww 动作 |
| -------------- | -------------- |
| `acquireNextTexture()` | `beginFrame(width, height)` — 等 frame-slot fence + 以我方 semaphore acquire |
| `blitFromTexture(...)` | 空实现 |
| `present()` | `submitAndPresentFrame(primary[frameSlot][imageIndex])` |

上表是阶段映射，当前清色接管走 `submitAndPresentClearFrame`。宿主合成和多 primary
提交仍需要新的内部适配；复用的是 ownership、frame-slot fence 和完成跟踪原则，不能
据此认定单命令入口已经支持整个目标序列。

#### 前提条件

同队列交接必须验证 queue 身份与 CPU 提交的外部同步；借用同一 device 不自动证明
选择了同一 queue。实际命令涉及的 producer stage/access 必须被 barrier 覆盖，不能把
上述当前宿主路径的 mask 无条件推广到任意扩展或 SDK 工作。

Swapchain acquire/present 仍使用自己的 semaphore。世界图若含异步 Compute/Transfer，
提交系统还必须接入其完成等待和必要的 ownership transfer。本节的同队列 GUI 交接规则
不免除这些同步。也必须验证我方采样结束到宿主下一次覆盖同一图像的反向 WAR 关系；
资源借用期限和 GENERAL 布局本身不能替代执行依赖。

#### 已评估并否决：方案 α（注入 Minecraft 的 encoder）

初稿曾建议首版采用 α(`encoder.waitSemaphore` / `execute(ourPrimary)` / `signalSemaphore`，
我方 present)。**该建议被推翻**，否决理由：

1. **`VulkanCommandEncoder` 无 `signalFence` API**(仅 `waitSemaphore` / `execute` /
   `signalSemaphore` / `submit`)。走 α 则我方 frame-slot fence 必须迁移为 timeline semaphore，
   导致 presentation runtime 出现 standalone(fence)与 Minecraft(timeline)两套同步路径——
   正是 D3 已否决的双模式问题。
2. **继承 Minecraft 的节流**：`submit()` 内含
   `awaitSubmitCompletion(currentSubmitIndex - 2)` 主机等待，Minecraft 自身已做 2 帧深流控；
   叠加我方 frame slot 形成双重节流，且提交时机受宿主控制。
3. α 的唯一优点(「Minecraft 的 blit 本就是该形状」)不成立：**β 完全不触碰 Minecraft 的
   encoder，耦合更少而非更多**。

保留此记录，以免日后重新提出「注入宿主 encoder 更省事」。

### D7. GUI alpha 与 clear 策略 `待实测`

取消 `LevelRenderer.render` 后，`mainRenderTarget` 仅含手/HUD/GUI，而 Minecraft 每帧以
`guiRenderState.clearColorOverride` clear 该 target(`GameRenderer.java:407`)。若 clear 为
不透明色，合成时我方世界将被完全遮蔽。

候选方案：(a) 将 GUI 重定向至我方持有的 render target；(b) 修改 `clearColorOverride`
使其 clear 为透明。**该项不得以推理定案，必须在原型阶段实测确认。**

### D8. 合成规则 `已裁决`

#### D8.1 结构固定，不对 TA 开放

MVP 阶段合成为**一次全屏图形 pass**：采样 graph output 与宿主 GUI 纹理，写入
swapchain image；世界在下、宿主 GUI 在上。该 pass 为 presentation 侧手写实现，不对 TA
开放，亦不进入图。

推迟开放**不承诺任何实现机制**——是否、以及以何种形式开放，待 HDR/色彩空间或 frame
generation 产生真实需求时另行裁决（参见 D3「可能的演进方向（非承诺）」）。

#### D8.2 输入约束：三者 extent 必须相等

graph output、宿主 GUI 纹理与 swapchain image 的 extent 必须**完全相等**，装载期校验；
不等则 readiness 关闭（D10）。**MVP 不做缩放**。

该约束不构成实际限制：宿主 main render target 按窗口尺寸创建（`GameRenderer.java:163`
及 `:296` 的 resize），swapchain 亦然，graph output 由我方控制。渲染缩放/超分作为后续
特性，届时再引入合成期缩放。

#### D8.3 MVP 不做色彩空间转换

合成 pass 只做混合，不做 tone mapping、不做色彩空间变换。graph output 与 swapchain 的
格式必须兼容，装载期校验。HDR 落地时本条重写，届时由真实需求驱动。

#### D8.4 混合公式依赖 D7

本条仅固定合成的**结构**。具体 blend factor 取决于宿主 GUI 纹理的 alpha 语义，
须待 D7 实测后填入。**D8 在 D7 定案前不完备**，实现时不得自行假定混合公式。

### D9. 四步验证路径 `已裁决`

**每一步只改变一个变量**，各步独立可回退：

| 步 | 改变什么 | 判据 | 验证内容 |
| -- | -------- | ---- | -------- |
| 1 | 接管 present，清为纯色 | 出现纯色、不崩溃、resize 与 alt-tab 正常 | 接管机制、`isAcquired()` 门控(D2)、generation 换代、teardown |
| 2 | 导入宿主纹理并合成（世界仍由 Minecraft 渲染） | **画面与原版一致** | 导入契约(D5)、GENERAL 布局策略、跨提交同步(D6) |
| 3 | 取消世界渲染，宿主 GUI 合成于**纯色**背景之上 | 纯色背景 + GUI 正常显示 | **D7 的 alpha 语义在此单独暴露** |
| 4 | 纯色背景替换为 graph output | 世界渲染正确 | 交接契约(§9.17)、图执行 |

第 2 步的「与原版一致」判据把「接管 + 导入 + 同步」与「我方图的渲染正确性」完全解耦，
是本 ADR 首选的正确性判据。

第 3 步为必需：第 2 步中宿主 main render target 含完整世界因而完全不透明，合成退化为
拷贝，**不触发 alpha 问题**。若省略第 3 步，D7 的 alpha 语义与图自身的正确性将在第 4 步
同时引入而相互混淆。第 3 步的成本仅为把第 2 步的世界来源换成 clear。

#### D9.1 2026-07-31 owner-approved step 1 empirical record

本记录是 Windows 真实窗口的**经验验收**，不是 CI 自动化结果。Native clear 输入为线性
`(0.08, 0.72, 0.93)`；按标准分段 raw-linear → sRGB 转换并量化到 8-bit 后，预期像素为
`RGB(80, 221, 247)`。owner-approved 验收记录如下：

| 状态 | client extent | samples | mean RGB | expected match |
| ---- | ------------- | ------- | -------- | -------------- |
| 初始 | `854x480` | 11,360 | `(80, 221, 247)` | 100% |
| resize 1 | `1100x700` | 21,528 | `(80, 221, 247)` | 100% |
| resize 2 | `760x520` | 11,049 | `(80, 221, 247)` | 100% |
| minimize 5 s / restore | `760x520` | 11,049 | `(80, 221, 247)` | 100% |
| focus away / back | `760x520` | 11,049 | `(80, 221, 247)` | 100% |

验收过程按 Minecraft PID 关联真实 HWND，启用 per-monitor-v2 DPI awareness，以
`PrintWindow(PW_RENDERFULLCONTENT)` 获取窗口位图，再用 `GetClientRect` 与
`ClientToScreen` 精确裁出 client；依次执行两个 client resize、最小化 5 秒后恢复、聚焦到
真实 `cmd.exe` HWND 后再聚焦回 Minecraft，最后正常关闭窗口并检查 `latest.log`。日志中无
Mixin/Vulkan/presentation runtime 错误，且
`Presentation takeover closed before Minecraft Vulkan surface teardown` 恰好出现一次。

2026-07-31 Release/Vulkan/threaded-on 复验截图 SHA-256（截图本身为未跟踪验收产物，不提交）：

| 截图 | SHA-256 |
| ---- | ------- |
| `task6-quality-initial-854x480.png` | `7fa843a8b51a8e93eef868c82c9eb7d92891d9c3e6078e5541c1b94448746f39` |
| `task6-quality-resize-1100x700.png` | `9bd04ec5b4ca78c626282114e306b2d93494211012fb99d234db49ee8b48c6d4` |
| `task6-quality-resize-760x520.png` | `d053f5db3eade8188d181013d41cec40d79327ca86084b9f714a1a8a7ab03437` |
| `task6-quality-restore-after-minimize.png` | `d053f5db3eade8188d181013d41cec40d79327ca86084b9f714a1a8a7ab03437` |
| `task6-quality-restore-after-focus.png` | `d053f5db3eade8188d181013d41cec40d79327ca86084b9f714a1a8a7ab03437` |

Release FFM 的 durable command/provenance record 如下。构建目录为
`C:\Users\30367\AppData\Local\Temp\opencode\barri-eww-task6-release-20260731-quality`，
不使用仓库内 build directory：

```text
cmake -S D:\Repositories\ComputerGraphics\Barri-Eww\Native -B C:\Users\30367\AppData\Local\Temp\opencode\barri-eww-task6-release-20260731-quality -DCMAKE_BUILD_TYPE=Release -DBARRIEWW_BACKEND_VULKAN=ON -DTHREADED_RECORDING=ON -DBARRIEWW_BUILD_TESTS=ON -DBARRIEWW_ENABLE_COVERAGE=OFF
cmake --build C:\Users\30367\AppData\Local\Temp\opencode\barri-eww-task6-release-20260731-quality --config Release --target BarriEwwNativeFfm
```

产物
`C:\Users\30367\AppData\Local\Temp\opencode\barri-eww-task6-release-20260731-quality\ffm\BarriEwwNativeFfm.dll`
的 SHA-256 为
`4c004611198aecdbb058e345e2629b0a4c514dc4032e53d211533fb6aaa838e0`。
可见复验使用的完整运行语义为：

```text
Mod\gradlew.bat runClient -PbarriewwCoreLibraryPath="D:\Repositories\ComputerGraphics\Barri-Eww\Core\build\libs\BarriEwwCore-0.1.0.jar" -PbarriewwNativeLibraryPath="C:\Users\30367\AppData\Local\Temp\opencode\barri-eww-task6-release-20260731-quality\ffm\BarriEwwNativeFfm.dll" -PbarriewwConfiguration=release -PbarriewwBackend=vulkan -PbarriewwThreadedRecording=on --no-daemon
```

`latest.log` 记录的打包后提取路径为
`C:\Users\30367\AppData\Local\Temp\barrieww-native\60328\4c004611198aecdbb058e345e2629b0a4c514dc4032e53d211533fb6aaa838e0\BarriEwwNativeFfm.dll`，
证明提取目录使用与打包 DLL 相同的 hash
`4c004611198aecdbb058e345e2629b0a4c514dc4032e53d211533fb6aaa838e0`。最终
`latest.log` SHA-256 为
`7e15aae5dd1d1a49d5be1928b476c865953b67edbfb26421bc115c594a9401b5`，上述
close-before-surface INFO 行计数为 `1`。本段跟踪文本是 durable command/provenance record；
DLL、截图与运行日志按设计保持未跟踪。

CI 自动化只覆盖 coordinator terminal 状态、Mixin 的 configure 镜像、close 调用次数与
INFO/ERROR 互斥、测试和覆盖率门禁；它不宣称自动验证 OS 窗口生命周期或屏幕像素。

### D10. Readiness 与回退 `已裁决`

#### D10.1 两层结构，回退能力不同

**订正初稿**：初稿称「任一条件不满足则不接管，保持 Minecraft 原生路径」，该表述假定了
一种不存在的运行期回退。**阻止 Minecraft 创建 swapchain 发生在 `configure()`，是
generation 级的一次性决定**；一旦阻止，Minecraft 便无 swapchain 可用，「运行中回退原版
present」在物理上不可能。

两件事必须分层判定，其回退能力截然不同：

| 层 | 判定时机 | 回退能力 |
| -- | -------- | -------- |
| **presentation 接管** | generation 级（swapchain 创建/重建时） | 决定**之前**可放弃接管；接管**之后不可**运行期回退 |
| **世界替换**（取消 `LevelRenderer.render`） | 每帧 | **随时可回退**——不取消即恢复原版世界渲染 |

该分解使两者的风险等级不再绑定：世界替换廉价可逆，presentation 接管是一次性承诺。

#### D10.2 presentation 接管的 readiness（generation 级）

readiness 按 D9 验证阶段递进。当前 D9 第 1 步全部满足方可接管，任一不满足则**不阻止**
Minecraft 创建 swapchain，游戏以原版路径运行：

- 宿主图形后端为 Vulkan；
- 设备能力协商成功（D2 的扩展/特性追加）；
- 借用的 instance/device/surface/queue handles 完整且 queue/family 约束成立；
- Native presentation runtime 创建成功；
- 宿主 color texture/view 的静态属性通过：非空、color aspect、`COPY_SRC` 与
  `TEXTURE_BINDING` usage、正数二维单 layer 与有效 mip；D9 第 1 步不导入/读取该纹理，
  因而不把尚未 resize 的旧 host extent 与本次 configure extent 比较；
- 图若参与呈现，其所需资源/绑定通过校验且交接契约兼容；静态模块检查 module owner，
  动态路径还需检查本次 FramePlan/FrameResourceView，不能只看长期模块“健康”标记。

D9 第 2 步起导入/合成宿主 GUI 纹理时，readiness 必须在 Minecraft 完成
`mainRenderTarget.resize` 或发出等价 generation 通知后，按 D5 与 D8.2 强制校验 imported texture
与目标 generation 的 exact extent。该后续门禁不得前移为 D9 第 1 步的无读取依赖。

#### D10.3 接管后的失败处理（无原版回退）

已接管则**只能在我方路径内处理**：

- `RecreateRequired` / `SurfaceUnavailable` → 换代重建，跳过本帧；
- 不可恢复失败 → 记入 failure context，本帧呈现黑帧或上一帧内容，并置位
  **延迟回退**标志：下一个 generation（如 resize）不再接管，由 Minecraft 自建 swapchain 恢复原版路径。

宿主 main target 的预期 generation replacement 不等同于不可恢复失败：按 D5.4 在销毁旧
image 前只 detach imported-host resources，保留 clear-capable Native runtime；该帧 clear 并
present，同时请求 configure。由此 replacement 慢路径同样满足下述每帧输出不变式。

**正常可呈现帧的不变式：接管后必须完成世界输出、宿主合成或明确 clear 路径。**
SurfaceUnavailable/OutOfDate 允许按状态机跳帧；device loss 等无法提交的错误进入停机/
重建处理，不能为满足措辞伪造成功 present。尤其不能遗失已 acquire 帧、等待从未提交的
reset fence，或在设备已失效时无限等待输出。

#### D10.4 世界替换的 readiness（每帧级）

仅当 presentation 已接管、合成路径可用、资源 generation 当前、相机与帧参数可用，
且本帧世界替换所需计划/资源准备达到接管门槛时，才取消 `LevelRenderer.render`。门槛
之前失败则保留宿主世界渲染并经我方合成；取消后才发生录制/提交失败时，不能假定原版
世界渲染能倒退重跑，必须走 D10.3 的可用输出或故障路径。世界替换按帧选择，本身不置位
presentation 延迟回退。

## Consequences

- Minecraft 宿主与 standalone 复用 Native presentation 基础、frame-slot 同步和指标契约；
  generation 退休优化、宿主合成和动态工作接入尚须按各自阶段实现，不视为已全部复用完毕。
- **不依赖 P22 ImportedImageBinding**：初稿曾将其列为前置依赖，该判断依 D5.2 已废止——
  presentation 路径涉及的三类资源均不经 BECS imported entry。P22 仍为将来的图级导入所需。
- `Mod/` 需承载对 `VulkanGpuSurface` / `Minecraft` / `LevelRenderer` 的 mixin；
  这些 Minecraft 内部类型不得出现在 `Core`/`Native` 的 ABI 中。
- 接管 present 与 `LevelRenderer.render` 会影响注入这些阶段的其他模组；renderer
  替换类模组之间应显式互斥，不为兼容性引入宿主逐 draw API 翻译。此兼容策略不禁止
  本项目 Drawer 遍历对象或构建本帧任务。
- Minecraft 版本升级时，四个接管点与 `mainRenderTarget` 生命周期需重新核验；
  适配层集中在 `Mod/`，Core/Native 通过中立 ABI 隔离。

## Open

- **D7 GUI alpha**：由 D9 第 3 步实测定案；在此之前 D8.4 的混合公式不完备。
- D8 合成规则是否、何时对 TA 开放——**无既定计划**，待真实需求出现时另行裁决。
- 与 ADR-0005 能力清单的协同：presentation 相关参数(输出分辨率、色彩空间)是否进入
  数据源清单。
