# Presentation 接缝：GraphOutput → swapchain（2026-11-26）

本轮把"回读字节"换成"真正上屏"所需的三层接缝做完并验证，最后一段（宿主 mixin 接线）因为缺少
设备能力来源而明确留待下一步。

## 1. 已实现

### Native

| 位置 | 变化 |
|---|---|
| `VulkanPresentationRuntime.hpp/.cpp` | 新增 `AcquiredImage` 值（image/index/width/height/format）与 `acquiredImage()`；新增 `presentAcquiredImageFromLayout(sourceLayout)` —— 录制 `sourceLayout → PRESENT_SRC_KHR` 的 barrier 后 submit+present；保存 `m_extent` |
| 同上 | **同步模型改动**：`beginFrame` 改用 fence 完成 acquire（`vkAcquireNextImageKHR(..., VK_NULL_HANDLE, m_acquireFence, ...)`）并 CPU 等待该 fence，然后 reset；`submitAndPresentFrame` 不再等待 `imageAvailable` 信号量（该信号量已删除），只在提交时 signal `renderFinished`，present 等待它 |
| `NativePresentationRuntimeBoundary.hpp/.cpp` | 新增 `NativePresentationAcquiredImageVersion1`（32 字节）与 `barriEwwAcquiredPresentationImageVersion1`、`barriEwwSubmitAndPresentRenderedFrameVersion1`（sourceLayout 走白名单校验） |

为什么必须改成 fence 获取：外部渲染器（引擎）在自己的 submit 里写这张图，而该 submit 不可能等待
呈现运行时的二进制信号量（语义上无法把"已 wait 过"的信号量再 wait 一次）。用 fence 在
`beginFrame` 内完成 CPU 等待后，"图像已被呈现引擎释放"成为调用前的既成事实，后续任意队列提交都可
安全写入；呈现侧仍用信号量保证 `vkQueuePresentKHR` 不早于渲染完成。代价是每帧一次 CPU 等待
（原本 `vkWaitForFences` 等待 slot fence 已经在做阻塞等待，因此没有新增同步点数量）。

### Core

| 位置 | 变化 |
|---|---|
| `NativePresentationRuntime` | 新增 `acquiredImage()`、`submitAndPresentRenderedFrame(int sourceLayoutValue)` 与两个 symbol 名常量；构造期解析并复用一块 32 字节输出段 |
| `PresentationAcquiredImage`（新） | 不可变值：handle/index/width/height/formatValue + `isPresent()`；含值语义 |
| `RenderingGraphFactory.createPresentationGraph` | 只声明一个 `PRESENTATION` 输出的宿主目标图；与 `createHostColorGraph` 共享私有 `createHostTargetGraph` |
| `HostColorFrame` | 新增 `OutputMode{READBACK,PRESENTATION}` 与 `preparePresentation(...)`：PRESENTATION 模式只申请 `COLOR_ATTACHMENT`（无 `TRANSFER_SOURCE`）、输出种类为 PRESENTATION、`ReadbackDeclaration` 为 null，执行返回空字节 |
| `CommandStreamImageFormat.fromRawImageFormatValue` | 中性格式码 → 枚举（中性码与线格式值一致：1 RGBA8、2 BGRA8） |
| `RenderingDeviceCapabilities.toDeviceCapabilities` | 把 create 响应里的能力记录转成编译器使用的 `DeviceCapabilities`；特性位沿用 Native `RuntimeCreate` 掩码（1 dynamicRendering、2 synchronization2、4 BDA、8 descriptorIndexing、16 timeline、32 rayTracing） |

### Mod

| 位置 | 变化 |
|---|---|
| `PresentationRuntime` | 新增 `acquiredImage()`、`submitAndPresentRenderedFrame(int)` |
| `CorePresentationRuntime` | 两个纯委托 |
| `PresentationTakeoverCoordinator` | 新增 `acquiredFrameImage()`（无健康打开帧时返回 null）、`markFrameRendered()`、`hasRenderedFrame()`、`presentRenderedFrame(sourceLayout)`；`m_is_frame_rendered` 在 configure/beginFrame/present/close/致命失败处全部复位 |
| `RenderingRuntimeHost` | 导入改为**按图像句柄记账**：`importHostImage(handle, format, w, h, layout)`，同句柄同 extent 复用 token，换图/改变尺寸取新 token；`importHostColorTexture` 委托它。这是 swapchain 轮转多张图所必需 |

## 2. 输出布局契约

一个 `PRESENTATION` 输出在帧执行完成后停在 **`VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL`**：
当前唯一的生产者是带渲染作用域、`loadOp=CLEAR` 的 clear producer，录制器把附件转到
`COLOR_ATTACHMENT_OPTIMAL` 并记入 `VulkanImageStateCache`。宿主据此在
`submitAndPresentRenderedFrame` 里传 `COLOR_ATTACHMENT_OPTIMAL`（Vulkan 枚举值 2）。
若将来出现 `vulkanCmdClearColorImage` 直清路径或计算写回路，该契约必须在同一处更新并补真机用例。

导入 swapchain 图像时 `initialLayout` 传 `UNDEFINED`：acquire 之后内容未定义，这与既有
`recordClearCommandBuffer` 的做法一致。

## 3. 验证

- Native：`ctest`（排除两个改动前就存在的退出期 SIGSEGV 用例）245/245；新增 2 个用例覆盖
  acquired image 报告（含无打开帧时全零）与 rendered-present（布局白名单、未开帧拒绝、一次
  submit + 一次 present）。
- Core：`test` + `nativeIntegrationTest` + `verifyNaming`(0 违规) + `jacoco`(行覆盖 0.9012)。
- Mod：`test` + `jacoco`(行覆盖 0.9084)。
- 重新构建 `Native/build-root-debug-threaded-on-macos-aarch64/ffm/libBarriEwwNativeFfm.dylib`
  并同步到 `build/native-baseline/ffm/`，`nm` 可见 21 个 `barriEww*` 导出。

## 4. 未完成（阻塞点）

宿主 mixin 还没接上，因此本轮到目前为止**没有真实像素变化**。<br>
原因：准备一帧需要 `DeviceCapabilities`，而 Mod 侧没有来源——`RenderingRuntimeTransport`
没有暴露能力查询，原生 create 响应里的能力段要等 `attachVulkanDevice` 之后才存在（create 时
`hasDeviceCapabilities()` 为 false）。

下一步（建议顺序）：

1. 让 `attachVulkanDevice`（或新的独立查询）响应携带能力段；`NativeRenderingRuntimeTransport`
   在 attach 后读取并保存 `RenderingDeviceCapabilities`。
2. `RenderingRuntimeTransport`/`RenderingRuntimeHost` 暴露 `deviceCapabilities()`，
   用 `toDeviceCapabilities()` 得到编译器输入。
3. 把"取图 → 导入 → 准备呈现帧 → 执行 → markFrameRendered"放进一个非 mixin 的可测类，
   mixin 只在 `blitFromTexture` 里调用它、在 `present()` 里按
   `coordinator.hasRenderedFrame()` 选择 `presentRenderedFrame(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)`
   或旧的 clear 路径。
4. 真机跑一次，确认清屏颜色来自引擎而不是呈现运行时内置常量。

## 5. 已知遗留（与本轮无关但需记录）

- `ctest` 中 `Realize runs the attached upload executor before reporting success` 与
  `Upload executor receives the plan, entries and payload` 在**改动前**就在进程退出期
  SIGSEGV（已用 `git stash` 对照确认），断言本身全通过；单独处理。
- Core 行覆盖率余量约 13 行，主因是 `NativePresentationRuntime` 既有的错误分支。

## 6. 最后一公里已接线（同日第二轮）

### 6.1 关键坑：create 请求带的是占位句柄

第一版把能力查询放在 `attachVulkanDevice` 里、用 `runtime->getCreate()` 的句柄，结果真机
**SIGSEGV**：`vkGetPhysicalDeviceProperties` 拿到的是 create 夹具里的 `0x2`。真机句柄只从
attach 参数进来。

修法：`VulkanDeviceCapabilityProvider::queryPhysicalDevice(VkPhysicalDevice, deviceGeneration)`
（物理设备级查询不需要 instance 分发），`query(RuntimeCreate)` 保留为"句柄齐全时"的入口并委托它；
`attachVulkanDevice` 用 **attach 参数**的物理设备查询。查询失败（夹具句柄）不阻断 attach，只是
不上报能力，既有假句柄测试因此仍然成立。

真机输出：`attach capabilities: generation=7 maxImage2D=32768 maxColorAttachments=8 featureMask=0x5f`
（0x5f = dynamicRendering|sync2|BDA|descriptorIndexing|timeline|dynamicRenderingExtension，无 rayTracing）。

### 6.2 能力如何到编译器

| 层 | 变化 |
|---|---|
| `RenderingRuntime` | 新增 `retainDeviceCapabilities(DeviceCapabilityFacts)`（重复保留抛 `logic_error`） |
| `RenderingRuntimeBoundary::attachVulkanDevice` | attach 成功后查询并保留能力；响应带 `DeviceCapabilities128` + `FormatCapabilities32` 段 |
| `RenderingRuntimeTransport` | 新增 `getDeviceCapabilities()` |
| `NativeRenderingRuntimeTransport` | attach 后解码响应；`readDeviceCapabilities(RenderingResponseView)` 为包内可见纯函数（缺失/畸形段返回 null） |
| `RenderingRuntimeHost` | `open()` 用 `toDeviceCapabilities()` 转换并保存；`getDeviceCapabilities()` |
| `RenderingDeviceCapabilities` / `RenderingFormatCapabilities` | 构造函数改为 public（宿主侧构造能力快照的需要） |

### 6.3 宿主接线

- 新增 `Mod/SwapchainPresentationFrame`（非 mixin、可单测）：取图 → 导入（`UNDEFINED` 布局）→
  `HostColorFrame.preparePresentation` → `executeHostColorFrame`；任一步不可用返回 false。
  无设备能力或未知中性格式时**直接放弃**，不猜数值。
- `VulkanGpuSurfaceMixin`：`blitFromTexture` 在 takeover 时调用它并在成功时 `markFrameRendered()`；
  `present()` 按 `hasRenderedFrame()` 选 `presentRenderedFrame(COLOR_ATTACHMENT_OPTIMAL)` 或旧 clear 路径。
  同时把执行序列号放进 `@Unique long` 字段。
- `RenderingRuntimeHost.executeHostColorFrame` 改为**缓存一个帧传输**：每帧新建会每帧重新解析
  native 库（`SymbolLookup.libraryLookup` 在首次使用时打开），开销不可接受；`close()` 释放它并
  吞掉关闭失败。

### 6.4 验证状态

- Native `ctest` 245/245；`BarriEwwClearGraphIntegrationTests` 真机三帧各 256/256 texel，
  并打印出 attach 上报的能力；Core `test`+`nativeIntegrationTest`+`verifyNaming`(0)+jacoco 0.9012；
  Mod `test`+jacoco 0.9017、`assemble` 通过。
- **未验证**：游戏内真实像素。Minecraft 未启动，mixin 只在决策层被单测覆盖；上屏结果需要一次
  实机运行确认（观感：清屏色应为引擎的 (0.05,0.10,0.20)，而不是呈现运行时内置的 (0.08,0.72,0.93)）。
- 覆盖率余量：Mod 约 1.5 行、Core 约 13 行——下一轮任何 Mod 改动都必须同时补测试。

## 7. 真实客户端运行（同日第三轮）

### 7.1 修复：运行时原生库选择器缺 macOS/arm64

第一次 `runClient` 的日志：

```
(Barri-Eww) Barri-Eww Native library is unavailable for operating system 'Mac OS X'
            and architecture 'aarch64'; presentation remains unchanged
```

原因：`BarriEwwClientInitializer.resolveNativeLibraryResource` 只认 `amd64/x86_64` 与
windows/linux，既没有 macOS 分支也没有 arm64；而 `Mod/build.gradle.kts` 的构建期选择器两者都支持。
也就是说**打包进去的库从来没被运行时选中过**，in-game 路径此前一次都没跑过。

修复：运行时映射改为与构建期逐项一致（windows/linux/macos × x86_64/aarch64）；"unsupported" 用例
改用真正不支持的组合（`FreeBSD`/`riscv64`）。修复后同一处日志变为：

```
(Barri-Eww) Barri-Eww Native library is ready at /var/folders/.../libBarriEwwNativeFfm.dylib
```

### 7.2 新阻塞：attach 期的 Vulkan 调用被 loader 拒绝

原生库加载后，客户端在 surface 构造（create → attach）阶段 SIGABRT：

```
(Vulkan Loader) ERROR: vkGetPhysicalDeviceMemoryProperties: Invalid physicalDevice
                         [VUID-vkGetPhysicalDeviceMemoryProperties-physicalDevice-parameter]
```

定位：`vkGetPhysicalDeviceMemoryProperties` 只由 `VkDeviceBufferAllocator`/`VkDeviceImageAllocator`/
`VkDeviceUploadBackend` 调用，而这些是 `VulkanDeviceRuntimeBinding` 的**按值成员**，在
`attachVulkanDevice` 内 `VulkanDeviceRuntimeBinding::create(...)` 构造时就会执行——**早于**本轮新增的
能力查询，也早于任何帧。所以这是"第一次真正在 in-game 跑 attach"暴露的既有缺陷，不是本轮新增代码
引入的。

最可能的成因：我们库的 rpath 指向 Vulkan SDK 的 loader，而 Minecraft（LWJGL）加载的是它自己找到的
那一份（本机另有 `/opt/homebrew/lib/libvulkan.1.dylib`，版本 1.4.363.0）；两份 loader 是**不同
image**，句柄域不通用——宿主 loader 造的 `VkPhysicalDevice` 到了我们这份 loader 的 trampoline 里
就是 Invalid。

### 7.3 假设被推翻，真因是"宿主根本没有 loader"

按"两份 loader"假说做了一次对照：把库的 loader 依赖改成 `/opt/homebrew/lib/libvulkan.1.dylib`
（`install_name_tool -change`，只作用于 `/tmp` 里的副本，不动仓库），客户端行为**完全不变**，
同样的 `Invalid physicalDevice`。

改用直接取证：启动客户端并轮询进程的动态库，它只加载了 LWJGL 解压出的那一份 ICD：

```
/private/var/folders/.../lwjgl_liuchenwenjun/3.4.1-snapshot/arm64/libMoltenVK.dylib
```

**进程里没有 `libvulkan.1.dylib`**。也就是说 Minecraft/LWJGL 直接调用 MoltenVK（ICD 级），
而我们的库链接 Khronos loader——两者句柄域天然不通用，与 rpath 指向哪一份 loader 无关。

结论（已排除的与待办的分开写）：

- 已排除：Homebrew loader 与 SDK loader 的路径差异；`VK_KHR_portability_subset` 之类设备创建问题。
- 真因：**调用链选错了实现**。宿主用 MoltenVK，我们用 loader。
- 因此修复必须让 Native 侧不再自带实现选择，而是**绑定宿主已加载的实现**。曾尝试最小改动
  （把 `BarriEwwNative` 的 `Vulkan::Vulkan` 改为 PRIVATE + FFM 库加
  `-undefined dynamic_lookup`），但静态库的 PRIVATE 依赖仍以 `$<LINK_ONLY:...>` 传给最终链接，
  dylib 仍带 `@rpath/libvulkan.1.dylib`；要真正剥离就得把 Vulkan 从静态库里拿掉、逐个测试目标
  自行链接，爆炸半径过大，已回退（`Native/CMakeLists.txt` 与基线一致）。

待办（按侵入性排序）：

1. **运行时 dispatch 注入**：库内不直接引用 `vk*` 全局符号，改为启动时
   `dlsym(RTLD_DEFAULT, "vkGetInstanceProcAddr")`（宿主以 RTLD_GLOBAL dlopen 时可见），
   取不到再退回 `vn` 系统 loader；所有调用经该表的 `vkGetInstanceProcAddr(hostInstance, ...)`。
   与"借用宿主设备"的原则一致，是正确方向，但要改动 Native 侧所有 Vulkan 调用点。
2. **macOS 特化**：链接 MoltenVK（`$VULKAN_SDK/lib/libMoltenVK.dylib`）以便与宿主同实现。
   代价是引入第二份 MoltenVK 状态，只适合作权宜手段。

未验证：修复后能否在游戏里看到引擎清屏色。

### 7.4 已实施：库不再自带 Vulkan 实现（macOS）

按方向 1 做了一个不需要触碰任何调用点的变体：**让共享库不决定实现**，把选择权交给最终链接。

- `Native/CMakeLists.txt`：`BarriEwwNative` 不再 `target_link_libraries(... Vulkan::Vulkan)`
  （原先即使是 PRIVATE，静态库仍会以 `$<LINK_ONLY:...>` 把依赖传给最终链接），只保留
  `target_include_directories(PUBLIC ${Vulkan_INCLUDE_DIRS})`。
- FFM 目标：macOS 加 `LINKER:-undefined,dynamic_lookup`，符号在**加载期**由 dyld 从全局作用域
  绑定——即绑定到宿主已经 dlopen 的那份 MoltenVK；非 Apple 平台仍显式链接 `Vulkan::Vulkan`
  （那些宿主用 loader）。
- `Native/tests/CMakeLists.txt`：三个普通客户端（`BarriEwwNativeTests`、
  `BarriEwwNativeFfmBoundaryTests`、`BarriEwwNativeRuntimeShutdownTests`）在自己这一层链接
  Vulkan。四个自带假 `vk*` 实现的 failure 测试目标不受影响。

验证：`otool -L` 后 FFM 库只剩 libc++/libSystem；Native 245/245 与
`BarriEwwClearGraphIntegrationTests`（三帧各 256/256 texel、attach 能力上报）不变；Mod `assemble`
与 jacoco 不变。

### 7.5 又前进一段：崩溃点从 attach 推到第一帧提交

用新库再跑客户端：`attach` 与呈现运行时创建都通过（`Rendering runtime opened with token`），
崩溃落在**第一次提交帧**：

```
libMoltenVK.dylib  (9 帧内部)
BarriEww::VkDeviceCommandBackend::submit(VkCommandBuffer_T*, VkQueue_T*, VkFence_T*)
BarriEww::VulkanExecutionBackend::submit
BarriEww::Rendering::Interoperability::ExecutionCoordinator::submitReady
barriEwwSubmitReadyRenderingExecutionVersion1
```

说明"库绑定宿主实现"这一步是对的（不再有 Invalid physicalDevice、不再有 surface 不属于本实现），
剩下的问题在提交参数或同步对象上，属于下一层集成缺陷，需要单独排查（怀疑点：命令缓冲/围栏的
创建与提交队列归属，以及 MoltenVK 对 `vkQueueSubmit` 旧入口的要求）。

结论：**仍未看到游戏内像素**，但阻塞点已经从"实现选错"推进到"提交阶段的具体参数"。





### 7.6 提交崩溃的根因与修复（同日第四轮）

在游戏进程里用"文件开关二分录制内容"逐步缩小（每次只改 `/tmp/barrieww-diag-stage`，不重启 Gradle）：

| 录制内容 | 结果 |
| --- | --- |
| 空命令缓冲（不录任何命令） | `vkQueueSubmit result=0`，连续多帧正常 |
| 只做布局转换（UNDEFINED → COLOR_ATTACHMENT_OPTIMAL），不 begin/end rendering | 正常 |
| 完整（转换 + `vkCmdBeginRendering`/`vkCmdEndRendering`），录制后立刻销毁附件视图 | **SIGSEGV**，`si_addr=0x28`、`SEGV_ACCERR` |
| 同上，但**保留附件视图不销毁** | `result=0`，客户端持续运行 |

结论：`VulkanBatchCommandRecorder::recordBatch` 在录制结束后立即 `destroyImageView` 销毁为作用域
创建的附件视图，而命令缓冲此时**还没提交**。MoltenVK 把一部分编码工作推迟到提交时执行，提交路径
再去解引用已销毁的视图，读到空指针成员的 +0x28 就崩了。设备测试用自建实例+loader 跑不出这个问题，
所以一直没暴露。

两处修复（都已提交门禁）：

1. **附件视图生命周期**：`VulkanBatchCommandRecorder` 新增 `m_retained_attachment_views`，录制把视图
   所有权收进自己，**析构时**才销毁（执行后端按帧创建，所以边界是"该帧执行结束"）。两个既有用例
   相应改成"作用域内录制、离开作用域后断言销毁"。
2. **swapchain 用法位**：呈现交换链原先只申请 `VK_IMAGE_USAGE_TRANSFER_DST_BIT`，而引擎的呈现输出是
   以**颜色附件**写入的。现在要求并申请 `TRANSFER_DST | COLOR_ATTACHMENT`，能力检查也要求两者；新增
   "surface 缺少 color-attachment 用法"的拒绝用例。

验证：Native 245/245；`BarriEwwClearGraphIntegrationTests` 三帧仍各 256/256 texel；Core
`test`+`nativeIntegrationTest`+`verifyNaming`(0)+jacoco；Mod `test`+jacoco 全部通过。
客户端用修复版跑到主菜单并持续运行，不再崩溃。

**仍未验证**：游戏内实际像素。`screencapture`/agent-desktop 截图都被系统权限拒绝
（Screen Recording / Accessibility 未授权），需要人工授权后截一张图确认清屏色是引擎的
(0.05, 0.10, 0.20) 而不是呈现运行时内置的 (0.08, 0.72, 0.93)。

### 7.7 真正的最后一公里：帧表/票泄漏（同日第五轮）

修完视图生命周期后客户端不崩了，但屏幕仍是"接管色"而不是引擎色。继续用日志/截图二分：

1. 把 fallback 清屏改成纯蓝 → 屏幕**变蓝**：说明 `vkQueuePresentKHR` 能上屏，问题不在呈现。
2. 把引擎清屏改成纯红 → 屏幕仍是蓝：说明引擎那一帧没被呈现。
3. 打开诊断后看到真正的错误：`realizeRenderingFrame: registry capacity is exhausted`。

根因：`RenderingFrameExecutor.execute` 每帧 `realize`（发布帧表）与 `enqueue`（发号票），却**从不释放**
——`RenderingFrameTransport` 没有释放能力。几百帧后运行时的表/票注册表耗尽，此后每帧 realize 失败，
协调器回退到内置清屏，"接管色"就一直留在屏幕上。

修复：

- `RenderingFrameTransport` 新增 `releaseExecution(token)`、`releaseFrameResources(token)`；
  `NativeRenderingFrameTransport` 走既有 FFM 释放入口。
- `RenderingFrameExecutor.execute` 在 `finally` 里按"票 → 帧表"顺序释放，帧失败也释放；释放失败只吞掉，
  不覆盖本帧自身的结论。
- 用例：执行器测试断言成功与失败两条路径都释放；`PresentationFrameNativeTests` 用真实 Native 断言
  "未知 token 触发边界自身的 releaseExecution/releaseFrameResources 拒绝"（证明调用真的到达边界）。

**真机像素证据**：修复后同一客户端连续 **4226 帧成功、0 失败**，把 `SwapchainPresentationFrame` 的清屏
改成纯红后，游戏窗口整屏呈现**纯红**（截图 `/tmp/screen-game5.png` 时段）——即引擎的 `PRESENTATION`
输出真的上屏了；此前同一位置显示的是呈现运行时内置的青色。正式配色 `(0.05, 0.10, 0.20)` 已恢复。

附带发现（记录，未处理）：把同一张交换链图像以 **READBACK** 模式再跑一帧（诊断探针）会让之后每帧
realize 都返回 `INVALID_ARGUMENT in responseReader: response magic is not BERO`；去掉探针即恢复。
在把"回读 + 呈现"混用之前需要单独排查 `VulkanFrameOutputReader` 对交换链图像的处理。

### 7.8 回读遗留：交换链缺 TRANSFER_SRC

§7.7 记的现象（同一张交换链图像再跑一帧 READBACK，之后每帧 realize 都报
`response magic is not BERO`）的成因是用法位：`VulkanFrameOutputReader::readImage` 走
`vkCmdCopyImageToBuffer`，需要 `VK_IMAGE_USAGE_TRANSFER_SRC_BIT`，而交换链只申请了
`TRANSFER_DST | COLOR_ATTACHMENT`。

修复：`VulkanPresentationRuntime::create` 在 `supportedUsageFlags` 允许时把 `TRANSFER_SRC` 加进
`imageUsage`；不支持该用法的 surface 仍可创建（只是回读/合成不可用），必需要求仍是
`TRANSFER_DST | COLOR_ATTACHMENT`。单测补两条：请求里必须带 `TRANSFER_SRC`，以及"surface 不支持
TRANSFER_SRC 时仍能创建且不请求它"。

**未验证**：真机复跑。两次尝试都卡在窗口创建阶段（屏幕锁定期间 macOS 不允许客户端出画面，
日志无帧、无 hs_err），因此这条只有规格与单测支撑，等屏幕可用时需要再跑一次确认。

### 7.9 方案 A 第一层：COPY_IMAGE 可用（同日第六轮）

GUI 回贴需要图像间拷贝，而 `COPY_IMAGE (0x0041)` 此前只有操作码常量。本轮落地协议与 Native 侧：

- **Core**：`CommandStreamWriter.appendCopyImage(...)`，固定 64 字节载荷——
  `+0 srcSlot / +4 dstSlot / +8 srcLayout / +12 dstLayout / +16 aspect / +20 srcMip /
  +24 srcBaseLayer / +28 dstMip / +32 dstBaseLayer / +36 layerCount / +40 width /
  +44 height / +48 depth / +52 reserved`（相对命令起点，头 8 字节）。
- **Native**：`RenderingCommandLayout` 增同名字段与 `m_opcode_copy_image`；解析器按固定长度校验；
  `RenderingCommandDispatcher::dispatchCopyImage` 校验两个槽都是图像、布局已分配、mip/layer/范围
  不越界，然后调用 sink。
- **sink**：`RenderingCommandSink::cmdCopyImage` + `VkDeviceCommandSink` 实现——源
  `声明布局 → TRANSFER_SRC`、目标 `UNDEFINED → TRANSFER_DST`，`vkCmdCopyImage`，再把两侧恢复到
  各自声明布局（目标回到 `COLOR_ATTACHMENT_OPTIMAL`，与既有呈现契约一致）。

测试：Core golden 逐字节断言；Native 分发器两条用例（正常转发 + slot 越界 / 未知布局 / mip 越界 /
零 extent 四类拒绝）；三个测试假 sink 补齐实现。Native 248/248，Core 0.9003。

**下一层（未做）**：

1. `Scene/CopyDrawer`：按 `ResourceRequestBatch` 条目顺序取两个槽位下标（`appendCopyImage` 的槽即
   `resource_slots` 的顺序），为 pass 追加一条带命令流的 `COPY` 任务。
2. `RenderingGraphFactory.createCompositeGraph`：源图读、目标图写（COPY 域、无附件），
   `PRESENTATION` 输出在目标图上。
3. Mod：`SwapchainPresentationFrame` 从"清屏"改为"导入 MC 主颜色纹理（`COLOR_ATTACHMENT` 布局）→
   拷贝进交换链 → present"。注意 MC 主颜色纹理尺寸与交换链不同，需要 BLIT（缩放）或在同一尺寸下
   裁切；先按"尺寸一致才拷贝、否则退回清屏"起步，尺寸对齐再上 `BLIT_IMAGE`。

### 7.10 方案 A 第二层：GUI 回贴接线（同日第七轮）

- **Scene**：`CopyDrawer`（把整幅拷贝表达为一条 COPY 任务，命令流 96 字节）与 `CopyPassHelper`
  （prepare 只做身份校验；buildTasks 发一个批次 + 一条 COPY 任务）。命令流里的槽位下标就是
  `ResourceRequestBatch.getEntries()` 的顺序。
- **Graph**：`RenderingGraphFactory.createCompositeGraph`——一个 `COMPUTE` 域 pass（图里没有 COPY 域），
  读源图（`TRANSFER_SOURCE`）、写目标图（`TRANSFER_DESTINATION`），`PRESENTATION` 输出在目标图。
  读访问的 `WriteCoverage` 必须是 `NO_DEFINED_CONTENT`（否则 `ResourceAccess` 直接拒绝）。
- **Core 帧**：`HostCompositeFrame`（两张 BORROWED 图、各自注册 token；无回读）。
- **Mod**：`SwapchainPresentationFrame` 优先组合——源纹理格式码与范围都要与取得的交换链图一致，
  否则退回原来的清屏帧；抓取逻辑移到 `captureSourceTexture`（可从 mixin 里移出来做单测）。
  `RenderingRuntimeHost.executeCompositeFrame` 复用同一个缓存的帧传输。
- **格式对齐**：交换链选择顺序改为 RGBA 优先（`R8G8B8A8_SRGB` → `R8G8B8A8_UNORM` →
  `B8G8R8A8_SRGB`），因为整幅拷贝只有字节序一致才不串色，而 Minecraft 主颜色纹理是 RGBA8。

门禁：Native 248/248（格式断言改为中性码 1）；Core `HostCompositeFrameTests` 通过；Mod jacoco 通过。

**未做/限制**：跨尺寸仍需 `BLIT_IMAGE (0x0042)`；交换链是 `*_SRGB` 而宿主纹理是 UNORM，
拷贝后颜色空间有轻微偏差（先按可用验收，后续再用 blit/转换修正）。

### 7.11 真机验证：本机 surface 只给 BGRA8，整幅拷贝会串色

带诊断跑客户端，决策输入是：

```
DIAG source=true code=1 extent=1708x960 image=1708x960 code=2
```

即宿主主颜色纹理是 **RGBA8（中性码 1）**，而本机 surface 选出的交换链是 **BGRA8（中性码 2）**
（把选择顺序改成 RGBA 优先后仍是 2，说明 surface 只提供 BGRA 系列）。整幅 `vkCmdCopyImage`
按字节搬运，会把 R/B 对调，所以 `canComposite` 判定不成立、按设计回退到清屏帧——窗口显示引擎清屏色
（深蓝 `(0.05,0.10,0.20)`），与代码行为一致。

结论：**整幅拷贝只能在两侧字节序一致时使用**。要让 BGRA 表面正确显示宿主画面，必须在采样阶段完成
通道重排，也就是回到"全屏采样管线"（方案 B）：

- 需要 0.2 的材质/管线链路：全屏三角形 + 采样源纹理 + 输出到交换链（`TRANSFER_DST`/颜色附件）。
- 现有 `materializeBindings`/`materializePipelines` 已能把 BINDING_SLOTS 与管线槽物化，
  缺的是 Core 侧的材质选择与全屏绘制命令（`DRAW` 已实现）。
- 或者给 `BLIT_IMAGE (0x0042)` 补实现并用 `VkImageView` 的 component swizzle——但 present 读的是
  图像本身而不是 view，通道重排只能发生在写入时，所以仍要经过采样。

因此 GUI 回贴的下一个可交付增量是"全屏采样绘制"，而不是继续在 COPY 上加功能；COPY 通路本身
（协议 + 分发 + 布局转换）已经可用并为同格式表面准备好。

### 7.12 绘制命令接通（同日第八轮）

全屏采样绘制的前置条件补齐：`SET_VIEWPORT (0x0006)`、`SET_SCISSOR (0x0007)`、`DRAW (0x0010)`、
`BIND_GRAPHICS_PIPELINE (0x0001)` 此前只有 Core 写侧，Native 分发器一律报"未知操作码"。

- 布局常量与解析器长度校验补齐；
- `RenderingCommandSink` 增 `cmdSetViewport/cmdSetScissor/cmdDraw/cmdBindGraphicsPipeline`，
  `VkDeviceCommandSink` 直连 `vkCmd*`；
- 分发器：视口/裁剪校验正尺寸，绘制校验至少 1 个顶点；
  管线绑定显式返回 "needs the materialized pipeline table"——dispatcher 不持有管线表，
  管线由批次录制器物化后预先绑定，静默沿用已绑定管线比报错更危险；
- 三个测试假 sink 补齐实现；新增两条用例（正常转发 + 零尺寸/零顶点拒绝、管线绑定的显式失败）。

同时删除 `Scene/CopyPassHelper`：组合帧走 `HostCompositeFrame` 直接建任务的路径，它没有任何引用，
保留只会变成只为覆盖率高存在的死代码。

门禁：Native 250/250、Core 0.9002（`test`/`nativeIntegrationTest`/`verifyNaming` 全绿）、Mod jacoco 通过。

**剩余（顺序明确）**：

1. 材质/管线：Core 侧给出全屏三角形的材质选择与 `DRAW` 任务；Native 侧把
   `materializePipelines` 物化的管线在任务命令前绑定（补 `BindGraphicsPipeline` 的真实解析）。
2. 描述符：源纹理作为采样输入绑定到该管线。
3. Mod：呈现帧从"拷贝"改为"全屏采样绘制"，在写入时完成 RGBA→BGRA 的通道重排。
4. 硬件层面先补一个 COPY 探针（`VkDeviceCommandSink::cmdCopyImage` 直接调用 + 读回比对），
   把"COPY 在真机上的字节正确性"与"交换链格式限制"分开证明。

### 7.13 COPY 真机证明 + 管线绑定接通（同日第九轮）

- **硬件探针**：`BarriEwwVulkanDeviceProbe` 新增 copy probe——清一张 RGBA8 后经生产 sink 的
  `cmdCopyImage` 拷进第二张图，再用 `FrameOutputReader` 读回：**1024/1024 texel 精确匹配**
  (64,128,191,255)。这把"COPY 在硬件上正确"与"交换链只给 BGRA"两件事彻底分开。
- **管线绑定**：上一版把 `BindGraphicsPipeline` 的槽当资源槽并直接报错。现在分发器接收该批次的
  `pipeline_slots`（`SlotSelection` 列表），用 `VulkanSlotResolver::resolvePipeline` 解析后真正
  绑定；批次录制器把 enqueue 的 `pipeline_slots` 传进来。用例改为"批次里没有管线槽 → 明确报错"
  与"有槽但未物化 → 解析失败且不绑定"。

门禁：Native 250/250、Core 0.9002、Mod jacoco 通过。

**下一步（继续做，不再确认）**：Core 侧全屏材质——`ShaderModuleTable`/`GraphicsPipelineTable`
的构造、材质选择落到 pipeline+binding 槽，然后 `DRAW` 任务在同一作用域内绑定管线与采样纹理；
最后把 Mod 的呈现帧从拷贝换成采样绘制，在写入时完成 RGBA→BGRA 重排。

### 7.14 相位划分与现状（全屏材质第一段）

按约定拆两段：**第一段**做 shader/管线槽的构造与物化并单测覆盖；**第二段**接线整帧 + 真机验证。

第一段盘点结果（重要，避免下一轮重新摸索）：

- **Native 侧已就绪**：`RenderingRequestDecoder` 能解 `binding_slots`/`pipeline_slots`/`shader_blobs`/
  `pipelines` 等段；`VulkanBatchCommandRecorder::materializeBindings/materializePipelines` 会按
  `SlotSelection` 物化描述符集与管线并登记到 `VulkanSlotObjects`；分发器的
  `BindGraphicsPipeline` 现在按批次管线槽解析并真正绑定（§7.13）。
- **Core 侧缺口**：`RenderingFrameRequestEncoder` 目前只写 resource/use/task/stream 等段，
  **完全不写** `binding_slots`、`pipeline_slots`、`shader_blobs`、`pipelines`、`layout_bindings`
  这些材质相关段。也就是说 Native 的物化能力至今没有 Core 生产者。
- 线上格式：`SlotSelection` 16 字节（`selectionIdentifier u64` + `planIdentifier u64`），
  与 `RenderingProtocol::m_slot_selection_stride` 一致。

第一段的下一步（按依赖顺序）：

1. Core：`SlotSelection` 值类型 + `RenderingFrameRequestEncoder.writeSlotSelectionSection(...)`，
   在 `writeEnqueue` 里写 `binding_slots`/`pipeline_slots`（签名增加两个列表参数，调用点：
   `RenderingFrameExecutor`、`ClearGraphProtocolFixtures`、若干测试）。
2. Core：shader 模块与图形管线描述的构造（`CommandStreamShaderModuleTableWriter` /
   `CommandStreamGraphicsPipelineTableWriter` 已存在），落成 realize 的 `materials` 段。
3. 单测：编码后的 enqueue 能被真实 Native 解码器接受（沿用"预期业务失败"这一廉价证明手法），
   并断言物化数量。
