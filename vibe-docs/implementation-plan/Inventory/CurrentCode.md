# 当前源码清单与实施起点

> 只读盘点日期：2026-11-06。这里记录实际文件，未运行实现测试；存在设计、opcode 或构建开关不等于对应功能已实现。命名迁移目标以 [SharedContracts](../SharedContracts.md) 为准，Java 保持 25。

## 1. 范围与计数

| 范围 | 文件数 | 实施含义 |
| --- | ---: | --- |
| Core main Java | 44 | 命令流写侧 31、跨语言绑定 13 |
| Core demo Java | 2 | 可见清色 demo 与借用设备启动 |
| Core test / demoTest | 16 / 2 | 单元、真实同步校验、presentation 绑定与生命周期 |
| Mod main / test Java | 17 / 11 | 薄宿主适配、presentation 接管与测试 |
| Java 总计 | 92 | 全部当前使用小写项目包，均须迁移目录/package/import |
| Native 公共头文件 | 95 | CommandStream 65、Vulkan 27、Interoperability 2、BuildConfiguration 1 |
| Native 实现 cpp | 24 | 全部关联旧 namespace |
| Native 测试 cpp / hpp | 34 / 3 | namespace、字段、反射等回归同步迁移 |
| Editor 源码 | 0 | 只有 `.gitkeep`；没有 package.json、测试或覆盖率配置 |

下表中的“目标”在 2026-11-15 已由 B01 落地：Java 包/目录、record 显式类化、成员 m_small_snake、`Op`→`Operation` 与 Native namespace/成员迁移均已合入 `feature/rendering-naming-baseline`，两侧命名检查器（`Core/scripts/VerifyNaming.py`、`Native/scripts/VerifyNaming.py`）当前报告 0 违规；表中路径保留为迁移映射记录。

## 2. Java 每文件清单

### Core/src/main/java（44 文件）

| 当前文件 | 迁移目标 | 额外注意 |
| --- | --- | --- |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamAttachmentLoadOp.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamAttachmentLoadOperation.java` | Op 扩为 Operation；数值编码不变 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamAttachmentStoreOp.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamAttachmentStoreOperation.java` | Op 扩为 Operation；数值编码不变 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamBarrierBatchTableWriter.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamBarrierBatchTableWriter.java` | record 转显式不可变类：GlobalBarrierDescription, BufferBarrierDescription, ImageBarrierDescription, PendingBatch |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamBufferHandleTableWriter.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamBufferHandleTableWriter.java` | record 转显式不可变类：PendingBufferEntry |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamBufferMemoryKind.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamBufferMemoryKind.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamBufferUsage.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamBufferUsage.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamCompareOperation.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamCompareOperation.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamCullMode.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamCullMode.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamFormat.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamFormat.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamFrontFace.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamFrontFace.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamGraphicsPipelineTableWriter.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamGraphicsPipelineTableWriter.java` | record 转显式不可变类：DepthState, PendingPipeline |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamImageAspect.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamImageAspect.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamImageFormat.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamImageFormat.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamImageHandleTableWriter.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamImageHandleTableWriter.java` | record 转显式不可变类：PendingImageEntry |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamImageKind.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamImageKind.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamImageLayout.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamImageLayout.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamImageUsage.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamImageUsage.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamImageViewHandleTableWriter.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamImageViewHandleTableWriter.java` | record 转显式不可变类：PendingImageViewEntry |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamImageViewKind.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamImageViewKind.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamMemoryAccess.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamMemoryAccess.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamModuleFormat.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamModuleFormat.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamModuleSectionType.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamModuleSectionType.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamModuleWriter.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamModuleWriter.java` | record 转显式不可变类：PendingSection |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamOpcode.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamOpcode.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamPipelineHandleTableWriter.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamPipelineHandleTableWriter.java` | record 转显式不可变类：PendingPipelineEntry |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamPipelineKind.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamPipelineKind.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamPipelineStage.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamPipelineStage.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamPrimitiveTopology.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamPrimitiveTopology.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamRenderingTemplateTableWriter.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamRenderingTemplateTableWriter.java` | record 转显式不可变类：AttachmentDescription, PendingTemplate |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamShaderModuleTableWriter.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamShaderModuleTableWriter.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamWriter.java` | `Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamWriter.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/interoperability/CommandStreamModuleValidationError.java` | `Core/src/main/java/BarriEww/Core/Interoperability/CommandStreamModuleValidationError.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/interoperability/CommandStreamModuleValidationException.java` | `Core/src/main/java/BarriEww/Core/Interoperability/CommandStreamModuleValidationException.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/interoperability/CommandStreamValidationError.java` | `Core/src/main/java/BarriEww/Core/Interoperability/CommandStreamValidationError.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/interoperability/NativeCommandStreamModuleInvocationException.java` | `Core/src/main/java/BarriEww/Core/Interoperability/NativeCommandStreamModuleInvocationException.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/interoperability/NativeCommandStreamModuleValidator.java` | `Core/src/main/java/BarriEww/Core/Interoperability/NativeCommandStreamModuleValidator.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/interoperability/NativeLibraryLoadingException.java` | `Core/src/main/java/BarriEww/Core/Interoperability/NativeLibraryLoadingException.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/interoperability/NativePresentationRuntime.java` | `Core/src/main/java/BarriEww/Core/Interoperability/NativePresentationRuntime.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/interoperability/NativePresentationRuntimeException.java` | `Core/src/main/java/BarriEww/Core/Interoperability/NativePresentationRuntimeException.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/main/java/barrieww/core/interoperability/PresentationBeginFrame.java` | `Core/src/main/java/BarriEww/Core/Interoperability/PresentationBeginFrame.java` | record 转显式不可变类：PresentationBeginFrame |
| `Core/src/main/java/barrieww/core/interoperability/PresentationBootstrapHandles.java` | `Core/src/main/java/BarriEww/Core/Interoperability/PresentationBootstrapHandles.java` | record 转显式不可变类：PresentationBootstrapHandles |
| `Core/src/main/java/barrieww/core/interoperability/PresentationClearFrame.java` | `Core/src/main/java/BarriEww/Core/Interoperability/PresentationClearFrame.java` | record 转显式不可变类：PresentationClearFrame |
| `Core/src/main/java/barrieww/core/interoperability/PresentationFrameMetrics.java` | `Core/src/main/java/BarriEww/Core/Interoperability/PresentationFrameMetrics.java` | record 转显式不可变类：PresentationFrameMetrics |
| `Core/src/main/java/barrieww/core/interoperability/PresentationFrameStatus.java` | `Core/src/main/java/BarriEww/Core/Interoperability/PresentationFrameStatus.java` | 迁移 package/import、成员与自有方法；保留行为 |

### Core/src/demo/java（2 文件）

| 当前文件 | 迁移目标 | 额外注意 |
| --- | --- | --- |
| `Core/src/demo/java/barrieww/core/demo/VisibleClearDemo.java` | `Core/src/demo/java/BarriEww/Core/Demo/VisibleClearDemo.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/demo/java/barrieww/core/demo/VulkanBootstrap.java` | `Core/src/demo/java/BarriEww/Core/Demo/VulkanBootstrap.java` | 迁移 package/import、成员与自有方法；保留行为 |

### Core/src/test/java（16 文件）

| 当前文件 | 迁移目标 | 额外注意 |
| --- | --- | --- |
| `Core/src/test/java/barrieww/core/commandstream/CommandStreamBarrierBatchTableWriterTests.java` | `Core/src/test/java/BarriEww/Core/CommandStream/CommandStreamBarrierBatchTableWriterTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/test/java/barrieww/core/commandstream/CommandStreamBufferHandleTableWriterTests.java` | `Core/src/test/java/BarriEww/Core/CommandStream/CommandStreamBufferHandleTableWriterTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/test/java/barrieww/core/commandstream/CommandStreamGraphicsPipelineTableWriterTests.java` | `Core/src/test/java/BarriEww/Core/CommandStream/CommandStreamGraphicsPipelineTableWriterTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/test/java/barrieww/core/commandstream/CommandStreamImageHandleTableWriterTests.java` | `Core/src/test/java/BarriEww/Core/CommandStream/CommandStreamImageHandleTableWriterTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/test/java/barrieww/core/commandstream/CommandStreamImageViewHandleTableWriterTests.java` | `Core/src/test/java/BarriEww/Core/CommandStream/CommandStreamImageViewHandleTableWriterTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/test/java/barrieww/core/commandstream/CommandStreamModuleWriterTests.java` | `Core/src/test/java/BarriEww/Core/CommandStream/CommandStreamModuleWriterTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/test/java/barrieww/core/commandstream/CommandStreamPipelineHandleTableWriterTests.java` | `Core/src/test/java/BarriEww/Core/CommandStream/CommandStreamPipelineHandleTableWriterTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/test/java/barrieww/core/commandstream/CommandStreamRenderingTemplateTableWriterTests.java` | `Core/src/test/java/BarriEww/Core/CommandStream/CommandStreamRenderingTemplateTableWriterTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/test/java/barrieww/core/commandstream/CommandStreamShaderModuleTableWriterTests.java` | `Core/src/test/java/BarriEww/Core/CommandStream/CommandStreamShaderModuleTableWriterTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/test/java/barrieww/core/commandstream/CommandStreamWriterTests.java` | `Core/src/test/java/BarriEww/Core/CommandStream/CommandStreamWriterTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/test/java/barrieww/core/commandstream/FirstTriangleModuleGoldenTests.java` | `Core/src/test/java/BarriEww/Core/CommandStream/FirstTriangleModuleGoldenTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/test/java/barrieww/core/commandstream/FirstTriangleModuleNativeIntegrationTests.java` | `Core/src/test/java/BarriEww/Core/CommandStream/FirstTriangleModuleNativeIntegrationTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/test/java/barrieww/core/interoperability/NativeCommandStreamModuleValidatorIntegrationTests.java` | `Core/src/test/java/BarriEww/Core/Interoperability/NativeCommandStreamModuleValidatorIntegrationTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/test/java/barrieww/core/interoperability/NativeCommandStreamModuleValidatorTests.java` | `Core/src/test/java/BarriEww/Core/Interoperability/NativeCommandStreamModuleValidatorTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/test/java/barrieww/core/interoperability/PresentationRuntimeBindingTests.java` | `Core/src/test/java/BarriEww/Core/Interoperability/PresentationRuntimeBindingTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/test/java/barrieww/core/interoperability/PresentationRuntimeUnitTests.java` | `Core/src/test/java/BarriEww/Core/Interoperability/PresentationRuntimeUnitTests.java` | 迁移 package/import、成员与自有方法；保留行为 |

### Core/src/demoTest/java（2 文件）

| 当前文件 | 迁移目标 | 额外注意 |
| --- | --- | --- |
| `Core/src/demoTest/java/barrieww/core/demo/VisibleClearDemoLifecycleTests.java` | `Core/src/demoTest/java/BarriEww/Core/Demo/VisibleClearDemoLifecycleTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Core/src/demoTest/java/barrieww/core/interoperability/NativePresentationRuntimeIntegrationTests.java` | `Core/src/demoTest/java/BarriEww/Core/Interoperability/NativePresentationRuntimeIntegrationTests.java` | 迁移 package/import、成员与自有方法；保留行为 |

### Mod/src/main/java（17 文件）

| 当前文件 | 迁移目标 | 额外注意 |
| --- | --- | --- |
| `Mod/src/main/java/barrieww/mod/BarriEwwClientInitializer.java` | `Mod/src/main/java/BarriEww/Mod/BarriEwwClientInitializer.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Mod/src/main/java/barrieww/mod/CorePresentationRuntime.java` | `Mod/src/main/java/BarriEww/Mod/CorePresentationRuntime.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Mod/src/main/java/barrieww/mod/CorePresentationRuntimeFactory.java` | `Mod/src/main/java/BarriEww/Mod/CorePresentationRuntimeFactory.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Mod/src/main/java/barrieww/mod/MinecraftClearTakeoverReadiness.java` | `Mod/src/main/java/BarriEww/Mod/MinecraftClearTakeoverReadiness.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Mod/src/main/java/barrieww/mod/MinecraftVulkanBootstrapHandles.java` | `Mod/src/main/java/BarriEww/Mod/MinecraftVulkanBootstrapHandles.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Mod/src/main/java/barrieww/mod/NativeLibraryExtractor.java` | `Mod/src/main/java/BarriEww/Mod/NativeLibraryExtractor.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Mod/src/main/java/barrieww/mod/PresentationBootstrapHandlesValidation.java` | `Mod/src/main/java/BarriEww/Mod/PresentationBootstrapHandlesValidation.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Mod/src/main/java/barrieww/mod/PresentationGenerationInputs.java` | `Mod/src/main/java/BarriEww/Mod/PresentationGenerationInputs.java` | record 转显式不可变类：PresentationGenerationInputs |
| `Mod/src/main/java/barrieww/mod/PresentationRuntime.java` | `Mod/src/main/java/BarriEww/Mod/PresentationRuntime.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Mod/src/main/java/barrieww/mod/PresentationRuntimeFactory.java` | `Mod/src/main/java/BarriEww/Mod/PresentationRuntimeFactory.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Mod/src/main/java/barrieww/mod/PresentationTakeoverCoordinator.java` | `Mod/src/main/java/BarriEww/Mod/PresentationTakeoverCoordinator.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Mod/src/main/java/barrieww/mod/VulkanDeviceCapabilityState.java` | `Mod/src/main/java/BarriEww/Mod/VulkanDeviceCapabilityState.java` | record 转显式不可变类：DeviceCapability |
| `Mod/src/main/java/barrieww/mod/VulkanDeviceFeatureNegotiation.java` | `Mod/src/main/java/BarriEww/Mod/VulkanDeviceFeatureNegotiation.java` | record 转显式不可变类：DeviceFeatureNegotiation |
| `Mod/src/main/java/barrieww/mod/mixin/GpuDeviceAccessor.java` | `Mod/src/main/java/BarriEww/Mod/Mixin/GpuDeviceAccessor.java` | 保留外部注入目标，迁移自有字段/方法 |
| `Mod/src/main/java/barrieww/mod/mixin/VulkanBackendMixin.java` | `Mod/src/main/java/BarriEww/Mod/Mixin/VulkanBackendMixin.java` | 保留外部注入目标，迁移自有字段/方法 |
| `Mod/src/main/java/barrieww/mod/mixin/VulkanDeviceMixin.java` | `Mod/src/main/java/BarriEww/Mod/Mixin/VulkanDeviceMixin.java` | 保留外部注入目标，迁移自有字段/方法 |
| `Mod/src/main/java/barrieww/mod/mixin/VulkanGpuSurfaceMixin.java` | `Mod/src/main/java/BarriEww/Mod/Mixin/VulkanGpuSurfaceMixin.java` | 保留外部注入目标，迁移自有字段/方法 |

### Mod/src/test/java（11 文件）

| 当前文件 | 迁移目标 | 额外注意 |
| --- | --- | --- |
| `Mod/src/test/java/barrieww/mod/BarriEwwClientInitializerTests.java` | `Mod/src/test/java/BarriEww/Mod/BarriEwwClientInitializerTests.java` | 含反射名称，逐项更新字符串 |
| `Mod/src/test/java/barrieww/mod/MinecraftClearTakeoverReadinessTests.java` | `Mod/src/test/java/BarriEww/Mod/MinecraftClearTakeoverReadinessTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Mod/src/test/java/barrieww/mod/MinecraftVulkanBootstrapExtractionTests.java` | `Mod/src/test/java/BarriEww/Mod/MinecraftVulkanBootstrapExtractionTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Mod/src/test/java/barrieww/mod/MinecraftVulkanBootstrapHandlesTests.java` | `Mod/src/test/java/BarriEww/Mod/MinecraftVulkanBootstrapHandlesTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Mod/src/test/java/barrieww/mod/NativeLibraryExtractorTests.java` | `Mod/src/test/java/BarriEww/Mod/NativeLibraryExtractorTests.java` | 含反射名称，逐项更新字符串 |
| `Mod/src/test/java/barrieww/mod/PresentationTakeoverCoordinatorTests.java` | `Mod/src/test/java/BarriEww/Mod/PresentationTakeoverCoordinatorTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Mod/src/test/java/barrieww/mod/VulkanDeviceCapabilityStateTests.java` | `Mod/src/test/java/BarriEww/Mod/VulkanDeviceCapabilityStateTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Mod/src/test/java/barrieww/mod/VulkanDeviceFeatureNegotiationTests.java` | `Mod/src/test/java/BarriEww/Mod/VulkanDeviceFeatureNegotiationTests.java` | 迁移 package/import、成员与自有方法；保留行为 |
| `Mod/src/test/java/barrieww/mod/mixin/VulkanBackendMixinTests.java` | `Mod/src/test/java/BarriEww/Mod/Mixin/VulkanBackendMixinTests.java` | 含反射名称，逐项更新字符串 |
| `Mod/src/test/java/barrieww/mod/mixin/VulkanDeviceMixinTests.java` | `Mod/src/test/java/BarriEww/Mod/Mixin/VulkanDeviceMixinTests.java` | 含反射名称，逐项更新字符串 |
| `Mod/src/test/java/barrieww/mod/mixin/VulkanGpuSurfaceMixinTests.java` | `Mod/src/test/java/BarriEww/Mod/Mixin/VulkanGpuSurfaceMixinTests.java` | 含反射名称，逐项更新字符串 |

## 3. Native 每文件清单

所有公共头文件当前包含 `namespace barrieww`。统一迁移为 `BarriEww`，同步源文件、测试、限定类型名和注释；目录 `Native/include/BarriEww` 本身已符合 PascalCase。表中所有类型的实例/静态字段均按新字段规范审查，不能只搜索已有 `m_`：公开 aggregate 当前有大量无前缀字段。

| 当前公共头文件 | 迁移处理 |
| --- | --- |
| `Native/include/BarriEww/BuildConfiguration.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamAttachmentLoadOp.hpp` | 类型/文件 Op → Operation；序列化值保持 |
| `Native/include/BarriEww/CommandStream/CommandStreamAttachmentStoreOp.hpp` | 类型/文件 Op → Operation；序列化值保持 |
| `Native/include/BarriEww/CommandStream/CommandStreamBarrierBatchRecord.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamBarrierBatchTableValidationError.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamBarrierBatchTableValidationFailure.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamBarrierBatchTableValidator.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamBarrierBatchTableView.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamBufferBarrierRecord.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamBufferHandleTableEntry.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamBufferHandleTableValidator.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamBufferHandleTableView.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamBufferMemoryKind.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamBufferUsage.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamCompareOperation.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamCullMode.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamDisassembler.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamFrontFace.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamGlobalBarrierRecord.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamGraphicsPipelineRecord.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamGraphicsPipelineTableValidationError.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamGraphicsPipelineTableValidationFailure.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamGraphicsPipelineTableValidator.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamGraphicsPipelineTableView.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamHandleTableValidationError.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamHandleTableValidationFailure.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamHeader.hpp` | 编码重点：字段改名但字节偏移、大小、magic/version 保持 |
| `Native/include/BarriEww/CommandStream/CommandStreamImageAspect.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamImageBarrierRecord.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamImageFormat.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamImageHandleTableEntry.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamImageHandleTableValidator.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamImageHandleTableView.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamImageKind.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamImageLayout.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamImageUsage.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamImageViewHandleTableEntry.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamImageViewHandleTableValidator.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamImageViewHandleTableView.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamImageViewKind.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamModuleHeader.hpp` | 编码重点：字段改名但字节偏移、大小、magic/version 保持 |
| `Native/include/BarriEww/CommandStream/CommandStreamModuleSectionEntry.hpp` | 编码重点：字段改名但字节偏移、大小、magic/version 保持 |
| `Native/include/BarriEww/CommandStream/CommandStreamModuleSectionType.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamModuleValidationError.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamModuleValidationFailure.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamModuleValidator.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamModuleView.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamOpcode.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamPipelineHandleTableEntry.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamPipelineHandleTableValidator.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamPipelineHandleTableView.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamPipelineKind.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamPrimitiveTopology.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamRenderingAttachmentRecord.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamRenderingTemplateRecord.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamRenderingTemplateTableValidationError.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamRenderingTemplateTableValidationFailure.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamRenderingTemplateTableValidator.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamRenderingTemplateTableView.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamShaderModuleTableEntry.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamShaderModuleTableValidator.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamShaderModuleTableView.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamValidationError.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamValidationFailure.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamValidator.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/CommandStream/CommandStreamView.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Interoperability/NativeCommandStreamModuleValidationBoundary.hpp` | 兼容重点：extern C symbol、sizeof/alignof/offsetof、枚举值保持；只迁移源级名称 |
| `Native/include/BarriEww/Interoperability/NativePresentationRuntimeBoundary.hpp` | 兼容重点：extern C symbol、sizeof/alignof/offsetof、枚举值保持；只迁移源级名称 |
| `Native/include/BarriEww/Vulkan/CommandBufferRecorder.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/CommandBufferRecordingError.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/CommandBufferRecordingFailure.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/CommandBufferRecordingInputs.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanBufferTable.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanBufferTableCreationError.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanBufferTableCreationFailure.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanContext.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanContextCreateInfo.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanFormatMapping.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanFrameLoop.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanFrameLoopError.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanFrameLoopFailure.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanGraphicsPipelineTable.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanGraphicsPipelineTableCreationError.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanGraphicsPipelineTableCreationFailure.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanImageTable.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanImageTableCreationError.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanImageTableCreationFailure.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanImageViewTable.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanImageViewTableCreationError.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanImageViewTableCreationFailure.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanPipelineTable.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanPipelineTableCreationError.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanPipelineTableCreationFailure.hpp` | namespace 与成员迁移；同步声明、定义、测试 |
| `Native/include/BarriEww/Vulkan/VulkanPresentationRuntime.hpp` | 嵌套值类型与所有状态字段迁移；单 command buffer Version1 行为保留 |
| `Native/include/BarriEww/Vulkan/VulkanQueueFamilyIndices.hpp` | namespace 与成员迁移；同步声明、定义、测试 |

### Native/src / *.cpp（24 文件）

- `Native/src/BuildConfiguration.cpp`
- `Native/src/CommandStream/CommandStreamBarrierBatchTableValidator.cpp`
- `Native/src/CommandStream/CommandStreamBufferHandleTableValidator.cpp`
- `Native/src/CommandStream/CommandStreamDisassembler.cpp`
- `Native/src/CommandStream/CommandStreamGraphicsPipelineTableValidator.cpp`
- `Native/src/CommandStream/CommandStreamImageHandleTableValidator.cpp`
- `Native/src/CommandStream/CommandStreamImageViewHandleTableValidator.cpp`
- `Native/src/CommandStream/CommandStreamModuleValidator.cpp`
- `Native/src/CommandStream/CommandStreamPipelineHandleTableValidator.cpp`
- `Native/src/CommandStream/CommandStreamRenderingTemplateTableValidator.cpp`
- `Native/src/CommandStream/CommandStreamShaderModuleTableValidator.cpp`
- `Native/src/CommandStream/CommandStreamValidator.cpp`
- `Native/src/Interoperability/NativeCommandStreamModuleValidationBoundary.cpp`
- `Native/src/Interoperability/NativeCommandStreamModuleValidationOperation.cpp`
- `Native/src/Interoperability/NativePresentationRuntimeBoundary.cpp`
- `Native/src/Vulkan/CommandBufferRecorder.cpp`
- `Native/src/Vulkan/VulkanBufferTable.cpp`
- `Native/src/Vulkan/VulkanContext.cpp`
- `Native/src/Vulkan/VulkanFrameLoop.cpp`
- `Native/src/Vulkan/VulkanGraphicsPipelineTable.cpp`
- `Native/src/Vulkan/VulkanImageTable.cpp`
- `Native/src/Vulkan/VulkanImageViewTable.cpp`
- `Native/src/Vulkan/VulkanPipelineTable.cpp`
- `Native/src/Vulkan/VulkanPresentationRuntime.cpp`

### Native/tests / *.cpp（34 文件）

- `Native/tests/BuildConfigurationTests.cpp`
- `Native/tests/CommandBufferRecorderTests.cpp`
- `Native/tests/CommandStreamBarrierBatchTableValidatorTests.cpp`
- `Native/tests/CommandStreamBufferHandleTableValidatorTests.cpp`
- `Native/tests/CommandStreamDisassemblerTests.cpp`
- `Native/tests/CommandStreamGoldenTests.cpp`
- `Native/tests/CommandStreamGraphicsPipelineTableValidatorTests.cpp`
- `Native/tests/CommandStreamImageFormatTests.cpp`
- `Native/tests/CommandStreamImageHandleTableValidatorTests.cpp`
- `Native/tests/CommandStreamImageViewHandleTableValidatorTests.cpp`
- `Native/tests/CommandStreamModuleValidatorTests.cpp`
- `Native/tests/CommandStreamPipelineAndShaderTableValidatorTests.cpp`
- `Native/tests/CommandStreamRenderingTemplateTableValidatorTests.cpp`
- `Native/tests/CommandStreamValidatorTests.cpp`
- `Native/tests/ComputeDispatchTests.cpp`
- `Native/tests/DynamicRenderingTests.cpp`
- `Native/tests/GpuDrivenDrawTests.cpp`
- `Native/tests/GraphicsModuleExecutionTests.cpp`
- `Native/tests/GraphicsPipelineExecutionTests.cpp`
- `Native/tests/GraphicsVertexPullingTests.cpp`
- `Native/tests/ImageExecutionTests.cpp`
- `Native/tests/IndirectDispatchTests.cpp`
- `Native/tests/NativeCommandStreamModuleValidationBoundaryTests.cpp`
- `Native/tests/NativeCommandStreamModuleValidationOperationTests.cpp`
- `Native/tests/NativePresentationRuntimeBoundaryTests.cpp`
- `Native/tests/VulkanContextTests.cpp`
- `Native/tests/VulkanFormatMappingTests.cpp`
- `Native/tests/VulkanFrameLoopFailureTests.cpp`
- `Native/tests/VulkanFrameLoopTests.cpp`
- `Native/tests/VulkanImageTableFailureTests.cpp`
- `Native/tests/VulkanImageTableTests.cpp`
- `Native/tests/VulkanImageViewTableTests.cpp`
- `Native/tests/VulkanPipelineTableFailureTests.cpp`
- `Native/tests/VulkanPipelineTableTests.cpp`

### Native/tests / *.hpp（3 文件）

- `Native/tests/TestCommandStreamBuilder.hpp`
- `Native/tests/TestCommandStreamModuleBuilder.hpp`
- `Native/tests/TestVulkanDeviceHarness.hpp`

## 4. 命名迁移的原子修改点

1. Java 的 package、源码目录、import/static import、完整类型名、测试目录与测试反射字符串同批修改。类加载入口不依赖编译器检查，必须另测。
2. `Core/build.gradle.kts` 的 `runVisibleDemo.mainClass` 从 `barrieww.core.demo.VisibleClearDemo` 改为 `BarriEww.Core.Demo.VisibleClearDemo`。
3. `Mod/src/main/resources/fabric.mod.json` 的 client entrypoint 改为 `BarriEww.Mod.BarriEwwClientInitializer`。Fabric mod id `barrieww` 是外部标识，保留。
4. `Mod/src/main/resources/barrieww.mixins.json` 的 package 改为 `BarriEww.Mod.Mixin`；自有类型若改名同步 client 列表。资源文件名与 fabric 的 mixins 引用保持一致，无需为包迁移改文件名。
5. Mixin 自有 `barrieww$m_*`、`barrieww$...` 标识按新的完整字段/方法命名迁移，保持 `@Unique`；相应测试反射名称同批改。`@Shadow` aliases `device/surface/swapchainSuboptimal/vkDevice`、`@Accessor("backend")`、Mojang class descriptor 和注入 method target 属外部契约，不能文本替换。
6. `Native/CMakeLists.txt` 与 `Native/tests/CMakeLists.txt` 显式列出源文件：类/文件拆分后同步注册，不依靠目录扫描隐藏遗漏。
7. Native Namespace 改名与 C++ 字段改名不改变任何 `extern "C"` symbol。必须保留：`barriEwwValidateCommandStreamModuleVersion1`、`barriEwwCreatePresentationRuntimeVersion1`、`barriEwwDestroyPresentationRuntimeVersion1`、`barriEwwBeginPresentationFrameVersion1`、`barriEwwSubmitPresentationFrameVersion1`、`barriEwwSubmitAndPresentClearFrameVersion1`、`barriEwwPresentClearFrameVersion1`。
8. Java layout 的 `withName(...)` 与 `groupElement(...)` 若改逻辑标签，须成对修改与验证实际 offset；不能因源字段改名改变 24-byte validation、72-byte create、32-byte create result、112-byte metrics、40-byte begin、8-byte submit 的既有布局。
9. Core 有 17、Mod 有 3 个实际 record 声明（不统计注释）。转为显式不可变类，保留构造顺序、具名访问器、equals/hashCode/toString；数组与集合明确防御复制。不要把 component 改为蛇形后意外生成违反 camelCase 的方法。
10. Gradle group、系统属性 `barrieww.*`、jar 名、Native 库名、`barrieww/native/...` 打包路径与 Java 包是不同接口；没有另行要求时保持既有外部拼写。新类型使用 SharedContracts 的完整词，不追加隐式行业缩写豁免。

迁移测试必须包括：旧 Version1 C symbol 真实 lookup；全部 shared golden byte-exact；Fabric/Mixin JSON 类名可加载；反射 hook 测试；Core/Mod compile/test/demoClasses；Native ON/OFF 编译。纯命名迁移不混入渲染功能修改。

## 5. 已有构建、测试与 CI

### 5.1 工具链事实

- Core toolchain 已是 Java 25；Mod toolchain 与 `options.release` 已是 25；Fabric java >=25；Mixin JAVA_25；CI JDK25。没有 Java 版本升级/降级任务。
- Core、Mod wrapper 使用 Gradle 9.6.1；Native CMake 4.4/C++23；Catch2 v3.5.4；JUnit 5.11.4；Mod Mockito 5.18.0。
- 当前源文件中可数到 100 个 Catch2 TEST_CASE 声明、Core test 62 个测试注解、demoTest 4 个、Mod test 86 个。它们是静态盘点数量，不是本轮成功运行数量；参数化测试实际执行数可能不同。

### 5.2 精确入口

| 入口 | 实际范围与条件 |
| --- | --- |
| Native `cmake -S Native -B <build>` / `cmake --build <build>` / `ctest --test-dir <build> --output-on-failure` | Catch2 注册的真实测试；构建变体按 Native 选项 |
| `./Core/gradlew -p Core test` | JUnit；排除 nativeIntegration tag |
| Core `nativeIntegrationTest -PbarriewwNativeLibraryPath=<absolute>` | 真正同步 FFM module/lane validation；缺 library/symbol 失败 |
| Core `demoTest -PbarriewwNativeLibraryPath=<absolute>` | presentation 绑定/生命周期；要求 Vulkan-enabled library，不能使用 backend-neutral library |
| Core `jacocoTestReport jacocoTestCoverageVerification` | 依赖 test/nativeIntegrationTest，合并可选 demoTest.exec；90% |
| Core `runVisibleDemo -PbarriewwNativeLibraryPath=<absolute>` | GLFW 可见清色，要求显示环境；不是完整 world graph |
| Mod `check jacocoTestReport jacocoTestCoverageVerification` | JUnit、mock runtime/mixin 与90%覆盖率 |
| Mod `remapJar` | 需精确 Core jar 与 Native library 两个 Gradle property；当前 MC26.2 无混淆 |
| Mod `runClient` | Loom + Vulkan graphicsBackend，需相应游戏运行环境 |
| 根 `build.sh` / `build.bat` | 固定模块拓扑；all 包含尚未建立的 Editor，不能解释为“只编译现有模块” |

Native executable：`BarriEwwNativeTests`、`BarriEwwNativeFfmBoundaryTests`；Vulkan 开启时另有 `BarriEwwVulkanFrameLoopFailureTests`、`BarriEwwVulkanImageTableFailureTests`、`BarriEwwVulkanPipelineTableFailureTests`、`BarriEwwNativePresentationRuntimeTests`。

### 5.3 CI 当前事实与缺口

`.github/workflows/ci.yml`：Linux Vulkan ON、Windows Vulkan OFF，各跑 THREADED_RECORDING ON/OFF；矩阵中运行 Core FFM，Linux 另跑 demoTest。另有 Linux Native coverage、Core unit、Mod build/test/package、Editor readiness job。

Linux 安装 lavapipe、检查 manifest、执行 `vulkaninfo --summary`。但是多个 GPU 测试仍无条件 SKIP 缺 driver/dynamicRendering/bufferDeviceAddress，例如 GraphicsModuleExecutionTests、GpuDrivenDrawTests；尚未看到 CI 将这些 SKIP 升级失败的完整门禁。实施计划必须补 required capability 验证/禁止跳过结果核查，不能写成已经严格保证 P29。

Windows Vulkan execution、macOS GPU CI、真实 Minecraft 可见世界图验收仍是覆盖缺口。Editor job 因 package.json 不存在而跳过；绿灯不代表 Editor 验证完成。

## 6. Shared golden 与 Shader

| 文件 | 类别 |
| --- | --- |
| `TestData/CommandStream/BufferTableAndTwoLaneModule.becs` | BECS shared golden |
| `TestData/CommandStream/FirstTriangleModule.becs` | BECS shared golden |
| `TestData/CommandStream/GraphicsPipelineTable.becs` | BECS shared golden |
| `TestData/CommandStream/ImageAndImageViewModule.becs` | BECS shared golden |
| `TestData/CommandStream/ImageViewHandleTable.becs` | BECS shared golden |
| `TestData/CommandStream/RenderingTemplateTable.becs` | BECS shared golden |
| `TestData/CommandStream/TwoCommandLaneStream.becs` | BECS shared golden |
| `TestData/Shaders/FullscreenTriangle.vert` | Shader 源码 |
| `TestData/Shaders/FullscreenTriangle.vert.spv` | 已提交 SPIR-V |
| `TestData/Shaders/SolidGreen.frag` | Shader 源码 |
| `TestData/Shaders/SolidGreen.frag.spv` | 已提交 SPIR-V |
| `TestData/Shaders/VertexPullByDeviceAddress.vert` | Shader 源码 |
| `TestData/Shaders/VertexPullByDeviceAddress.vert.spv` | 已提交 SPIR-V |
| `TestData/Shaders/WriteDispatchArguments.comp` | Shader 源码 |
| `TestData/Shaders/WriteDispatchArguments.comp.spv` | 已提交 SPIR-V |
| `TestData/Shaders/WriteDrawArguments.comp` | Shader 源码 |
| `TestData/Shaders/WriteDrawArguments.comp.spv` | 已提交 SPIR-V |
| `TestData/Shaders/WritePatternByDeviceAddress.comp` | Shader 源码 |
| `TestData/Shaders/WritePatternByDeviceAddress.comp.spv` | 已提交 SPIR-V |

共 7 个 `.becs`、6 份 Shader 源码及6份对应 `.spv`。源码注释提供 glslc 生成命令；未见自动重编、编译器固定版本或源码/SPIR-V一致性门禁。WriteDispatchArguments、WritePatternByDeviceAddress 使用 Vulkan1.2 target，其他相关例子使用 Vulkan1.3。命名迁移保持 golden 字节，新增效果创建独立 fixture，不覆盖旧 ABI 回归证据。

### 6.1 实测基线（2026-11-15，P0 第 1 步）

以下为本机实际运行结果，用于命名迁移前后对比；数字来自测试报告 XML 与 ctest 摘要，不是静态注解计数。

| 入口 | 结果 | 备注 |
| --- | --- | --- |
| `./Core/gradlew -p Core cleanTest test` | 56 tests，0 failure，0 skip，14 个报告文件 | 与 §5.1 的 62 个注解计数不同属正常（参数化/嵌套） |
| Core `nativeIntegrationTest` | 6 tests，0 failure | 使用 `build/native-baseline/ffm/libBarriEwwNativeFfm.dylib` |
| Core `demoTest` | 4 tests，0 failure | 同库；macOS arm64 上 MoltenVK 可用 |
| `./Mod/gradlew -p Mod check` | BUILD SUCCESSFUL（含 jacoco 90% 门） | `cleanTest test` 为 86 tests，0 failure |
| Native `BARRIEWW_BACKEND_VULKAN=ON, THREADED_RECORDING=ON` | ctest 100/100 通过 | 4.25 s |
| Native `VULKAN=ON, THREADED=OFF` | ctest 100/100 通过 | 4.31 s |
| Native `VULKAN=OFF, THREADED=ON` | ctest 44/44 通过 | 0.26 s |
| Native `VULKAN=OFF, THREADED=OFF` | ctest 44/44 通过 | 0.26 s |

机器 profile：macOS / arm64，OpenJDK 25.0.5，CMake 4.4.5，Ninja 1.13.2，AppleClang 21，Vulkan SDK 1.4.363.1（glslc/vulkaninfo 可用）。

未覆盖项：Windows Vulkan 执行、macOS GPU 专用 CI、真实 Minecraft 可见世界图；ctest 统计不区分用例内部 Catch2 SKIP。上述缺口按 B04 处理，不能据此声明 P29 已满足。

## 7. 已有能力与待实现能力

| 已有可复用构件 | 仍需实现的体系 |
| --- | --- |
| Core BECS writers / Native validators / 固定 golden | GraphDefinition、ResourceAccess、Prepare/Freeze、FramePlan 与真实图编译器 |
| Vulkan tables、同步 CommandBufferRecorder | 统一逻辑 registry、独立物理 backing、代际、租约、FrameResourceView |
| Compute/indirect/dynamic rendering/vertex pulling/GPU-driven 测试 | SceneSnapshot、用户 Helper/Drawer、动态图任务生成与 Native Workers |
| Version1 module validation 与 clear presentation FFM | 新动态请求协议、copy ownership、ticket、receipt、completion 与取消 |
| Mod 借用设备与 clear presentation 接管 | 世界图替换、GraphOutput、GUI composition、共享提交与安全宿主 detach |
| Shader module / push-constant-only pipeline 构建 | Material descriptor、Pipeline缓存、资产加载、持久history、完整TAA/GBuffer/Shadow |

当前 Native presentation 的 public submit 只接受一个 command buffer；没有完整动态批量接口。Imported image/buffer table entry 只形成未绑定 placeholder，没有已实现的外部图像绑定。Graphics pipeline 目前单采样、无 blending、无 descriptor layout；array/cube image view 也不能根据设计文档假定已支持。

`BARRIEWW_GPU_FRAME_METRICS` 已登记，但源码未发现 query pool/timestamp采集操作；只存在构建选项和结果字段不能算 GPU 分段计时完成。尚无完整资产管理、Material、history、资源退休、JIT生成器、timeline跨队列或RT实现。

Mac 现状必须独立列入计划：Core demo 的 LWJGL native classifier 仅选 natives-macos，未区分 arm64；Mod Native 打包/解包目前只支持 Windows/Linux x86_64；build.sh Native 库默认 .so、只特殊处理 Windows，没有 Darwin .dylib 选择。这些不是 Java25 问题。

## 8. 本清单的更新规则

每个实施任务完成后更新对应“已实现/待实现”项及文件映射，保留测试证据链接。新增接口必须在代码设计文件中先有完整契约；不要把类创建、枚举登记、实验截图或仍会 SKIP 的测试当作能力完成。编译器/帧协调详细计划见 [01GraphModel](../CodeDesign/01GraphModel.md)、[02GraphCompiler](../CodeDesign/02GraphCompiler.md)、[03FrameOrchestration](../CodeDesign/03FrameOrchestration.md)。
