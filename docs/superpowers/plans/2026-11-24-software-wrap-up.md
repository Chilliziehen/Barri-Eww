# 动态渲染架构：软件侧收尾清单（2026-11-24）

> 适用范围：`feature/rendering-naming-baseline` 分支上 0.2 协议与 Vulkan 后端的软件实现。
> 本文件只记录**已完成并验证**的内容、**未验证**的硬件项，以及下一步入口；不改变 CodeDesign 的权威性。

## 1. 协议面（0.2）

### 1.1 请求侧记录（双侧实现 + golden）

| 区段 | 内容 |
| --- | --- |
| 1–2 | `RuntimeCreate128`、`RuntimeLimits128` |
| 10–17 | `PLANNED_PASSES`、`PLANNED_RESOURCE_USES`、`SYNCHRONIZATION_REQUIREMENTS`、`GRAPH_OUTPUTS`、`RESOURCE_LIFETIMES`、`IDENTIFIERS`、`PASS_ATTACHMENTS`、`RENDERING_SCOPES` |
| 20–25 | `RESOURCE_REQUESTS`、`IMAGE/BUFFER_DESCRIPTIONS`、`RESOURCE_RANGES`、`COMPLETION_TOKENS`、`RESOURCE_UPLOADS` |
| 26–33 | `MATERIAL_REQUESTS`、`MATERIAL_TEXTURES`、`SAMPLERS`、`BINDING_LAYOUTS`、`LAYOUT_BINDINGS`、`PIPELINES`、`SHADER_BLOBS`、`DATA_BYTES` |
| 40–49 | `RENDER_TASKS`、`SUBMISSION_BATCHES`、`EXECUTION_DEPENDENCIES`、`USE_INDICES`、`COMMAND_STREAMS`、`COMMAND_BYTES`、`RESOURCE_SLOTS`、`BINDING_SLOTS`、`PIPELINE_SLOTS` |
| 64 | `READBACK_REQUEST` |

Java 侧：`RenderingProtocolRecordLayout`（stride/偏移）、`RenderingProtocolCode`（显式码值）、
`RenderingProtocolRecords`（全部写入器）、`RenderingProtocolSection`（section 码表）。
Native 侧：`RenderingProtocol.hpp` + 各 wire 镜像头 + `RenderingRequestDecoder`（按区段解码与跨表校验）。

### 1.2 响应侧记录

`RenderingResponseEncoder`（Native）与 `RenderingResponseReader`（Java）覆盖：响应头（`BERO`/96）、
`ExecutionProgress64`、`FailureContext64` + `DETAIL_TEXT`、`DeviceCapabilities128`、`FormatCapabilities32`、
`SubmissionReceipt96`、`SubmittedResourceUse96`、`ResolvedResource112`、`ResolvedMaterial48`、
`PresentationOutcome32`、读回 `DATA_BYTES`。

### 1.3 共享 golden（`TestData/RenderingProtocol/`）

| 文件 | 大小 | 覆盖 |
| --- | --- | --- |
| `FrameRealizationRequestVersionOne.bin` | 2576（20 section） | 10–17、20–25、26–33 |
| `RuntimeCreateRequestVersionOne.bin` | 1120（2 section） | 1–2 |
| `RuntimeCreateResponseVersionOne.bin` | 400 | 头 + detail + 108/109 |
| `ExecutionFailureResponseVersionOne.bin` | 352 | 头 + progress/failure/detail |
| `PartialSubmissionResponseVersionOne.bin` | 696 | progress + receipt/use 分页 |
| `FrameEnqueueRequestVersionOne.bin` | 1208（9 section） | 40–49 + 两个 blob 表 |
| `ReadbackResponseVersionOne.bin` | 296 | progress + DATA_BYTES + detail |

Java 逐字节比对写入器输出；Native 解码同一文件并断言原始偏移。

## 2. Native 运行时

- **token**：`NativeObjectRegistry`（slot+generation、owner runtime、release 只消费一次、
  collect 递增 generation、quarantine 永不复用、容量耗尽拒绝）。
- **owned 输入**：`OwnedFrameRealizationInput` / `OwnedExecutionInput`（解码后深复制 blob 并把 span
  重定向到自有存储）。
- **生命周期**：`RuntimeState`、`RenderingRuntime`（owner 线程、drain、close 幂等、
  `beginLibraryShutdown` 守卫）、`RenderingRuntimeBoundary`（create/realize/enqueue/poll/submit/cancel/
  release/releaseFrameResources/drain/destroy）。
- **资源**：`ResourceDriver` 接缝、`VulkanResourceManager`（逐条分配、失败整表回滚、帧表析构销毁 backing）、
  帧表保留 `RenderingMaterialSections` + DATA_BYTES。
- **Vulkan 实现**：`VkDeviceBufferAllocator`、`VkDeviceImageAllocator`、`VulkanResourceDriver`
  （逐级清理）、`VulkanDeviceCapabilityProvider`（借句柄查询、异常转错误）、`VulkanCommandPool` +
  `VkDeviceCommandBackend`、`VkDeviceUploadBackend` + `VulkanUploadRecorder` + `VulkanUploadExecutor`、
  `VulkanDescriptorAllocator` + `VkDeviceDescriptorBackend`、`VulkanPipelineAllocator` +
  `VkDevicePipelineBackend`、`VulkanBatchCommandRecorder`、`VulkanExecutionBackend` +
  `VulkanExecutionBackendFactory` + `VulkanRuntimeBinder` + `VulkanDeviceRuntimeBinding`（真实句柄组合 +
  `RuntimeBackendAttachment` 适配器）、`VkDeviceCommandSink`。
- **0.2 命令流**：`RenderingCommandLayout`（0x0005/0x0009/0x0044）、`RenderingCommandStreamParser`、
  `RenderingCommandDispatcher`（Clear 完整派发；Push/Bind 在缺 layout/descriptor 时明确失败）、
  `VulkanSlotResolver`（资源槽解析；绑定/管线槽从物化表解析）。

## 2.1 Java ↔ Native FFM

- Native：`Native/src/Interoperability/NativeRenderingRuntimeBoundary.cpp` 导出十个
  `barriEww*Rendering*Version1` 符号（编译进 `BarriEwwNativeFfm`）。
- Java：`NativeRenderingProtocolBinding` 一次解析全部符号，请求/响应段由调用方持有，
  `close()` 幂等；`nativeIntegrationTest` 用 golden create 请求完成真实 FFM 创建与销毁。

## 3. 已验证门禁（2026-11-24）

| 门禁 | 结果 |
| --- | --- |
| `./Core/gradlew -p Core test` | 通过 |
| `./Core/gradlew -p Core verifyNaming` | 0 违规 |
| `./Core/gradlew -p Core jacocoTestCoverageVerification -PbarriewwNativeLibraryPath=<abs>` | 通过（≥90% 行覆盖） |
| `Native/build/tests/BarriEwwNativeTests` | 210 用例 / 6966 断言 |
| `BarriEwwNativeRuntimeShutdownTests` | 11 断言 |
| `python3 Native/scripts/VerifyNaming.py` | 0 违规 |
| `nativeIntegrationTest -PbarriewwNativeLibraryPath=<abs dylib>` | 通过（含 0.2 FFM 创建/销毁） |
| `Native/build/tests/BarriEwwVulkanDeviceProbe`（真机） | 退出码 0：create/realize/clear 全通 |

## 4. 硬件证据（2026-11-24 更新）

本机 Apple M5 Max（MoltenVK，Vulkan API 1.4.363）上已跑通：

1. `Native/tests/VulkanDeviceProbeMain.cpp`（目标 `BarriEwwVulkanDeviceProbe`）：
   `vkCreateInstance`（带 `VK_KHR_portability_enumeration`）→ `vkCreateDevice` 成功。**注意**：探测早期无条件请求
   `VK_KHR_portability_subset`，该扩展并不在本机枚举列表里，导致 `VK_ERROR_EXTENSION_NOT_PRESENT`；现在改为先枚举、
   仅当被声明时才请求。
2. 真实分配：`VkDeviceBufferAllocator`/`VkDeviceImageAllocator` 经 `VulkanResourceDriver` 创建并销毁 buffer 与 D32 图像。
3. 真实 runtime 接线：`VulkanDeviceRuntimeBinding`（真实 `VkPhysicalDevice`/`VkDevice`/`VkQueue` + 五个设备后端）经新增的
   `RenderingRuntime::installBackendAttachment` 钩子在 create 时挂到 runtime；用 golden create/realize 请求跑通
   boundary create → realize（真实分配 2 个 backing + 真实上传执行）→ `releaseRenderingFrameResources` → drain → destroy。
   `VulkanDeviceRuntimeBinding` 已是 `RuntimeBackendAttachment` 的适配器（`attachWithContext`），宿主只需持有它并安装钩子。
4. 真实 clear：`RenderingCommandDispatcher` 的 `ClearDepthStencilImage` 经 `VkDeviceCommandSink` 在真实 D32 图像上执行
   （barrier → clear → barrier → `vkCmdCopyImageToBuffer`），读回 4096/4096 个 texel = 1.0。
5. `cmdCopyBufferToImage` 的 `bufferRowLength` 已按 texel 单位换算（新增 `texelByteSize` 参数）；
   行距不是 texel 整数倍的请求由 `buildUploadPlan` 明确拒绝，不再静默按紧密排列处理。

## 5. 仍未验证（硬件相关，必须显式声明）

1. 真实 GPU 上的 `isComplete`（fence 查询）时序、上传后的布局假设（`TRANSFER_DST → GENERAL`）、
   descriptor/pipeline 兼容性（绑定+管线物化→真实录制）均未在驱动层验证——目前真机只覆盖 clear 与 upload 两条。
2. G10/G12 的完整动态图（clear→copy→readback 的协议请求、Java 图接线、readback 响应回填）未实现/未运行；
   现有 golden 里没有含 clear 命令或图像上传的 enqueue/realize 夹具。
3. `bufferImageHeight` 仍写 0（紧密堆叠）；当 `image_pitch_bytes > row_pitch_bytes * height` 时 Vulkan 无法表达，
   目前只校验 `>=`，未收紧为相等。

## 6. 已知取舍（软件面）

- 管线写入器只接受图形管线：`PipelineDescription` 必带附件，计算管线需要独立描述类型。
- realize 一致性校验**不**校验“计划 use 的 usage ⊆ 描述 usage”：共享夹具中 `SAMPLED|UNIFORM`
  与图像描述不一致，加规则前需先修夹具。
- 图像上传的 `case` 只覆盖单 mip/单 layer（协议初版限制），多 mip/layer 需拆条目。

## 7. 下一步入口

1. G10/G12：先补两份真机夹具（多一个含 BUFFER_IMAGE_COPY + D32 深度的 realize 请求、一个含 clear 命令的 enqueue 请求），
   再按任务卡接 Java 图（`RenderingGraphFactory.createClearGraph`）与 `ClearGraphIntegrationTests`。
2. readback 响应面（image→host-visible buffer + DATA_BYTES 回填）目前只有解码/编码，boundary 尚未消费；G12 验收需要它。
3. 之后是 X09–X13 的呈现与 Minecraft 宿主接线。

## 8. 已知阻塞（2026-11-25）

- **`ClearPassHelper.buildTasks` 暂不可接入**：0.2 路径尚未实现真正的动态渲染（image view +
  `vkCmdBeginRendering/EndRendering`）。带 scope 的 GRAPHICS 任务需要一条可解析的非空命令流，
  而空流、未知操作码都会被拒绝；同时 `vkCmdClearDepthStencilImage` 在渲染实例内非法。因此 clear
  pass 目前由批次录制器按 `loadOp=CLEAR` 直接清屏（`vkCmdClearColorImage`/`vkCmdClearDepthStencilImage`），
  真机已能读回正确像素；等动态渲染落地后再把 helper 的 buildTasks 接上。
- `AssetResourcePreparer`（G05）已实现但没有生产调用方；`FramePipeline` 提供了资产准备回调位，
  接线需要宿主提供 `AssetSnapshot` 与 upload producer 标识。

