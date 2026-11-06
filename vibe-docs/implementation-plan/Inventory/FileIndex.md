# 计划文件与类型权威索引

> 本表是待实施文件清单，不表示代码已创建。路径全部为仓库根相对路径，以代码格式列出；只有权威设计章节链接可点击。旧源码全量迁移逐项见 [CurrentCode](CurrentCode.md)，本表不复制那份旧→新映射。

每条生产类型只有一个主权威；Java与Native同名镜像属于不同语言/命名空间，分别列出。Native同名头文件/实现文件在同一行配对；header-only明确只有hpp。测试工具、Shader、schema、构建配置另列。类型别名或仅作为概念的名词不凭空生成文件；wire记录表也不自动一record一类。

索引范围：生产源码 572 条 / 628 个文件，测试与检查工具 182 个文件，Shader、fixture与配置 42 个文件，现有修改/兼容入口 43 个文件。Native头/实现配对按两个文件计数；可选优化及光追也列出，但不属于基础阶段已交付能力。

## 1. 生产类型与源码

### 1.00 [00 权威设计](../CodeDesign/00Foundation.md)

| 完整计划路径 | 生产类型 / 源码单元 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/main/java/BarriEww/Core/Rendering/Foundation/AccessMode.java` | `AccessMode` | [00](../CodeDesign/00Foundation.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Core/src/main/java/BarriEww/Core/Rendering/Foundation/CancellationToken.java` | `CancellationToken` | [00](../CodeDesign/00Foundation.md) | 线程安全取消信号；只阻止未执行/未提交工作，不能冒充GPU完成 |
| `Core/src/main/java/BarriEww/Core/Rendering/Foundation/CheckedArithmetic.java` | `CheckedArithmetic` | [00](../CodeDesign/00Foundation.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Core/src/main/java/BarriEww/Core/Rendering/Foundation/CloseableLease.java` | `CloseableLease` | [00](../CodeDesign/00Foundation.md) | 执行CPU租约接口；close幂等撤销当前owner，不能替代Native在途GPU完成或销毁 |
| `Core/src/main/java/BarriEww/Core/Rendering/Foundation/CompletionToken.java` | `CompletionToken` | [00](../CodeDesign/00Foundation.md) | 真实accepted提交事实值；完成由Native tracker判定 |
| `Core/src/main/java/BarriEww/Core/Rendering/Foundation/DeviceCapabilities.java` | `DeviceCapabilities` | [00](../CodeDesign/00Foundation.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Core/src/main/java/BarriEww/Core/Rendering/Foundation/ExecutionIdentity.java` | `ExecutionIdentity` | [00](../CodeDesign/00Foundation.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Core/src/main/java/BarriEww/Core/Rendering/Foundation/FormatCapabilities.java` | `FormatCapabilities` | [00](../CodeDesign/00Foundation.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Core/src/main/java/BarriEww/Core/Rendering/Foundation/RenderingErrorCode.java` | `RenderingErrorCode` | [00](../CodeDesign/00Foundation.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Core/src/main/java/BarriEww/Core/Rendering/Foundation/RenderingFailure.java` | `RenderingFailure` | [00](../CodeDesign/00Foundation.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Core/src/main/java/BarriEww/Core/Rendering/Foundation/RenderingLimits.java` | `RenderingLimits` | [00](../CodeDesign/00Foundation.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Core/src/main/java/BarriEww/Core/Rendering/Foundation/RenderingOperationException.java` | `RenderingOperationException` | [00](../CodeDesign/00Foundation.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Core/src/main/java/BarriEww/Core/Rendering/Foundation/ResourceHandle.java` | `ResourceHandle` | [00](../CodeDesign/00Foundation.md) | 完整registry/slot/generation/kind逻辑身份；不是物理地址 |
| `Core/src/main/java/BarriEww/Core/Rendering/Foundation/ResourceKind.java` | `ResourceKind` | [00](../CodeDesign/00Foundation.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Native/include/BarriEww/Rendering/Foundation/AccessMode.hpp` | `AccessMode（header-only）` | [00](../CodeDesign/00Foundation.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Native/include/BarriEww/Rendering/Foundation/CheckedArithmetic.hpp` | `CheckedArithmetic（header-only）` | [00](../CodeDesign/00Foundation.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Native/include/BarriEww/Rendering/Foundation/CompletionToken.hpp` | `CompletionToken（header-only）` | [00](../CodeDesign/00Foundation.md) | 真实accepted提交事实值；完成由Native tracker判定 |
| `Native/include/BarriEww/Rendering/Foundation/DeviceCapabilities.hpp` | `DeviceCapabilities（header-only）` | [00](../CodeDesign/00Foundation.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Native/include/BarriEww/Rendering/Foundation/ExecutionIdentity.hpp` | `ExecutionIdentity（header-only）` | [00](../CodeDesign/00Foundation.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Native/include/BarriEww/Rendering/Foundation/ExecutionIdentityHash.hpp` | `ExecutionIdentityHash（header-only）` | [00](../CodeDesign/00Foundation.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Native/include/BarriEww/Rendering/Foundation/FormatCapabilities.hpp` | `FormatCapabilities（header-only）` | [00](../CodeDesign/00Foundation.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Native/include/BarriEww/Rendering/Foundation/RenderingErrorCode.hpp` | `RenderingErrorCode（header-only）` | [00](../CodeDesign/00Foundation.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Native/include/BarriEww/Rendering/Foundation/RenderingFailure.hpp` | `RenderingFailure（header-only）` | [00](../CodeDesign/00Foundation.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Native/include/BarriEww/Rendering/Foundation/RenderingLimits.hpp` | `RenderingLimits（header-only）` | [00](../CodeDesign/00Foundation.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Native/include/BarriEww/Rendering/Foundation/ResourceHandle.hpp` | `ResourceHandle（header-only）` | [00](../CodeDesign/00Foundation.md) | 完整registry/slot/generation/kind逻辑身份；不是物理地址 |
| `Native/include/BarriEww/Rendering/Foundation/ResourceHandleHash.hpp` | `ResourceHandleHash（header-only）` | [00](../CodeDesign/00Foundation.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Native/include/BarriEww/Rendering/Foundation/ResourceKind.hpp` | `ResourceKind（header-only）` | [00](../CodeDesign/00Foundation.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |

### 1.01 [01 权威设计](../CodeDesign/01GraphModel.md)

| 完整计划路径 | 生产类型 / 源码单元 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/main/java/BarriEww/Core/Rendering/Foundation/ImageAspect.java` | `ImageAspect` | [01](../CodeDesign/01GraphModel.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Core/src/main/java/BarriEww/Core/Rendering/Foundation/ResourceRange.java` | `ResourceRange` | [01](../CodeDesign/01GraphModel.md) | 不可变范围代数；图/资源/执行共用，无物理所有权 |
| `Core/src/main/java/BarriEww/Core/Rendering/Foundation/ResourceRangeKind.java` | `ResourceRangeKind` | [01](../CodeDesign/01GraphModel.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/AttachmentConfiguration.java` | `AttachmentConfiguration` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/AttachmentLoadPolicy.java` | `AttachmentLoadPolicy` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/FrozenGraph.java` | `FrozenGraph` | [01](../CodeDesign/01GraphModel.md) | 同一次执行冻结访问/成员/材质/Drawer/scope；借执行级owner |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/GraphDefinition.java` | `GraphDefinition` | [01](../CodeDesign/01GraphModel.md) | 长期不可变图定义；动态成员/任务在执行边界另建快照 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/GraphIdentityAllocator.java` | `GraphIdentityAllocator` | [01](../CodeDesign/01GraphModel.md) | 身份/修订单调发行；跨abort不回滚，不拥有GPU对象 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/GraphOutputDeclaration.java` | `GraphOutputDeclaration` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/GraphOutputKind.java` | `GraphOutputKind` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/GraphPreparationTransaction.java` | `GraphPreparationTransaction` | [01](../CodeDesign/01GraphModel.md) | 串行Prepare候选事务；失败丢候选、不回退已发行身份 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/GraphValidationException.java` | `GraphValidationException` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/HelperReference.java` | `HelperReference` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/InitializationAction.java` | `InitializationAction` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/PassAttachmentConfiguration.java` | `PassAttachmentConfiguration` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/PassExecutionDomain.java` | `PassExecutionDomain` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/PassOrderConstraint.java` | `PassOrderConstraint` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/PassSideEffect.java` | `PassSideEffect` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/PreparationDependency.java` | `PreparationDependency` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/PreparedPass.java` | `PreparedPass` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/PreparedRenderingScope.java` | `PreparedRenderingScope` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/RenderArea.java` | `RenderArea` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/RenderPassNode.java` | `RenderPassNode` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/RenderingDescription.java` | `RenderingDescription` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/RenderingDescriptionEditor.java` | `RenderingDescriptionEditor` | [01](../CodeDesign/01GraphModel.md) | 协调线程候选编辑器；finish/freeze后拒绝写 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/ResourceAccess.java` | `ResourceAccess` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/ResourceMember.java` | `ResourceMember` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/ResourceNode.java` | `ResourceNode` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/ResourceReference.java` | `ResourceReference` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/ResourceReferenceKind.java` | `ResourceReferenceKind` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/ResourceStorePolicy.java` | `ResourceStorePolicy` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/WriteCoverage.java` | `WriteCoverage` | [01](../CodeDesign/01GraphModel.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Native/include/BarriEww/Rendering/Foundation/ImageAspect.hpp` | `ImageAspect（header-only）` | [01](../CodeDesign/01GraphModel.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |
| `Native/include/BarriEww/Rendering/Foundation/ResourceRange.hpp` | `ResourceRange（header-only）` | [01](../CodeDesign/01GraphModel.md) | 不可变范围代数；图/资源/执行共用，无物理所有权 |
| `Native/include/BarriEww/Rendering/Foundation/ResourceRangeKind.hpp` | `ResourceRangeKind（header-only）` | [01](../CodeDesign/01GraphModel.md) | 基础不可变值/受检运算；跨模块使用，无物理GPU所有权 |

### 1.02 [02 权威设计](../CodeDesign/02GraphCompiler.md)

| 完整计划路径 | 生产类型 / 源码单元 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/FramePlan.java` | `FramePlan` | [02](../CodeDesign/02GraphCompiler.md) | 不可变逻辑执行计划；不含实际GPU完成token或可变latest |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/GraphCompilationWorkspace.java` | `GraphCompilationWorkspace` | [02](../CodeDesign/02GraphCompiler.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/HazardKind.java` | `HazardKind` | [02](../CodeDesign/02GraphCompiler.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/PassDependency.java` | `PassDependency` | [02](../CodeDesign/02GraphCompiler.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/PlannedPass.java` | `PlannedPass` | [02](../CodeDesign/02GraphCompiler.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/PlannedResourceUse.java` | `PlannedResourceUse` | [02](../CodeDesign/02GraphCompiler.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/RenderGraphCompiler.java` | `RenderGraphCompiler` | [02](../CodeDesign/02GraphCompiler.md) | 无共享mutable状态；分区、值裁剪、活图依赖与同步模板 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/ResourceLifetime.java` | `ResourceLifetime` | [02](../CodeDesign/02GraphCompiler.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/ResourcePartition.java` | `ResourcePartition` | [02](../CodeDesign/02GraphCompiler.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |
| `Core/src/main/java/BarriEww/Core/Rendering/Graph/SynchronizationRequirement.java` | `SynchronizationRequirement` | [02](../CodeDesign/02GraphCompiler.md) | 图模型/计划值或编译工作状态；协调/编译CPU阶段，无设备分配 |

### 1.03 [03 权威设计](../CodeDesign/03FrameOrchestration.md)

| 完整计划路径 | 生产类型 / 源码单元 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/FrameAdvanceResult.java` | `FrameAdvanceResult` | [03](../CodeDesign/03FrameOrchestration.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/FrameAdvanceStatus.java` | `FrameAdvanceStatus` | [03](../CodeDesign/03FrameOrchestration.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/FrameContext.java` | `FrameContext` | [03](../CodeDesign/03FrameOrchestration.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/FrameCoordinator.java` | `FrameCoordinator` | [03](../CodeDesign/03FrameOrchestration.md) | Core唯一帧阶段协调者；显式提交门、receipt/取消/owner收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/FrameExecution.java` | `FrameExecution` | [03](../CodeDesign/03FrameOrchestration.md) | 本次执行CPUowner集合；部分提交/设备丢失独立收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/FrameReservation.java` | `FrameReservation` | [03](../CodeDesign/03FrameOrchestration.md) | Scene捕获前身份和预算预留；一次消费、失败可撤销 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/FrameRuntimeGateway.java` | `FrameRuntimeGateway` | [03](../CodeDesign/03FrameOrchestration.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/FrameStage.java` | `FrameStage` | [03](../CodeDesign/03FrameOrchestration.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/GraphPreparationBaseline.java` | `GraphPreparationBaseline` | [03](../CodeDesign/03FrameOrchestration.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/NativeFrameRuntimeGateway.java` | `NativeFrameRuntimeGateway` | [03](../CodeDesign/03FrameOrchestration.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/ResolvedPassContext.java` | `ResolvedPassContext` | [03](../CodeDesign/03FrameOrchestration.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Extensions/HelperRegistration.java` | `HelperRegistration` | [03](../CodeDesign/03FrameOrchestration.md) | 受信任扩展/纯数据配置；精确schema及实现revision，不反序列化任意代码 |
| `Core/src/main/java/BarriEww/Core/Rendering/Extensions/HelperRegistrationLease.java` | `HelperRegistrationLease` | [03](../CodeDesign/03FrameOrchestration.md) | 受信任扩展/纯数据配置；精确schema及实现revision，不反序列化任意代码 |
| `Core/src/main/java/BarriEww/Core/Rendering/Extensions/PassExecutionHelper.java` | `PassExecutionHelper` | [03](../CodeDesign/03FrameOrchestration.md) | 受信任扩展/纯数据配置；精确schema及实现revision，不反序列化任意代码 |
| `Core/src/main/java/BarriEww/Core/Rendering/Extensions/PassExecutionHelperFactory.java` | `PassExecutionHelperFactory` | [03](../CodeDesign/03FrameOrchestration.md) | 受信任扩展/纯数据配置；精确schema及实现revision，不反序列化任意代码 |
| `Core/src/main/java/BarriEww/Core/Rendering/Extensions/PassExecutionHelperRegistry.java` | `PassExecutionHelperRegistry` | [03](../CodeDesign/03FrameOrchestration.md) | 精确实现版本注册；CPU活lease结束后才可卸载代码 |
| `Core/src/main/java/BarriEww/Core/Rendering/Extensions/PreparedDrawerConfiguration.java` | `PreparedDrawerConfiguration` | [03](../CodeDesign/03FrameOrchestration.md) | 受信任扩展/纯数据配置；精确schema及实现revision，不反序列化任意代码 |

### 1.04 [04 权威设计](../CodeDesign/04LogicalResources.md)

| 完整计划路径 | 生产类型 / 源码单元 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/BufferResourceDescription.java` | `BufferResourceDescription` | [04](../CodeDesign/04LogicalResources.md) | 逻辑资源/需求/只读解析值；完整代际与执行身份校验 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/CanonicalResourceReference.java` | `CanonicalResourceReference` | [04](../CodeDesign/04LogicalResources.md) | 逻辑资源/需求/只读解析值；完整代际与执行身份校验 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/CompositeResourceDescription.java` | `CompositeResourceDescription` | [04](../CodeDesign/04LogicalResources.md) | 逻辑资源/需求/只读解析值；完整代际与执行身份校验 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/FrameResourceView.java` | `FrameResourceView` | [04](../CodeDesign/04LogicalResources.md) | Native帧表的Java owner wrapper；close不销毁Native在途引用 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/ImageDimension.java` | `ImageDimension` | [04](../CodeDesign/04LogicalResources.md) | 逻辑资源/需求/只读解析值；完整代际与执行身份校验 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/ImageResourceDescription.java` | `ImageResourceDescription` | [04](../CodeDesign/04LogicalResources.md) | 逻辑资源/需求/只读解析值；完整代际与执行身份校验 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/LogicalResourceRecord.java` | `LogicalResourceRecord` | [04](../CodeDesign/04LogicalResources.md) | 逻辑资源/需求/只读解析值；完整代际与执行身份校验 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/LogicalResourceRegistry.java` | `LogicalResourceRegistry` | [04](../CodeDesign/04LogicalResources.md) | 唯一逻辑身份/版本发布者；资源描述事务与snapshot |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/LogicalResourceSnapshot.java` | `LogicalResourceSnapshot` | [04](../CodeDesign/04LogicalResources.md) | 冻结逻辑记录及初始内容合同；执行lease关闭后释放 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/ResolvedResourceReference.java` | `ResolvedResourceReference` | [04](../CodeDesign/04LogicalResources.md) | 逻辑资源/需求/只读解析值；完整代际与执行身份校验 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/ResourceDescription.java` | `ResourceDescription` | [04](../CodeDesign/04LogicalResources.md) | 逻辑资源/需求/只读解析值；完整代际与执行身份校验 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/ResourceEditTransaction.java` | `ResourceEditTransaction` | [04](../CodeDesign/04LogicalResources.md) | 逻辑资源/需求/只读解析值；完整代际与执行身份校验 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/ResourceOwnership.java` | `ResourceOwnership` | [04](../CodeDesign/04LogicalResources.md) | 逻辑资源/需求/只读解析值；完整代际与执行身份校验 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/ResourceRequestBatch.java` | `ResourceRequestBatch` | [04](../CodeDesign/04LogicalResources.md) | 逻辑资源/需求/只读解析值；完整代际与执行身份校验 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/ResourceRequestBuilder.java` | `ResourceRequestBuilder` | [04](../CodeDesign/04LogicalResources.md) | 逻辑资源/需求/只读解析值；完整代际与执行身份校验 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/ResourceRequestEntry.java` | `ResourceRequestEntry` | [04](../CodeDesign/04LogicalResources.md) | 逻辑资源/需求/只读解析值；完整代际与执行身份校验 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/ResourceUpload.java` | `ResourceUpload` | [04](../CodeDesign/04LogicalResources.md) | 逻辑资源/需求/只读解析值；完整代际与执行身份校验 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/ResourceUploadKind.java` | `ResourceUploadKind` | [04](../CodeDesign/04LogicalResources.md) | 逻辑资源/需求/只读解析值；完整代际与执行身份校验 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/ResourceUsage.java` | `ResourceUsage` | [04](../CodeDesign/04LogicalResources.md) | 逻辑资源/需求/只读解析值；完整代际与执行身份校验 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/ResourceVersionReference.java` | `ResourceVersionReference` | [04](../CodeDesign/04LogicalResources.md) | 逻辑资源/需求/只读解析值；完整代际与执行身份校验 |

### 1.05 [05 权威设计](../CodeDesign/05AssetsMaterials.md)

| 完整计划路径 | 生产类型 / 源码单元 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetContent.java` | `AssetContent` | [05](../CodeDesign/05AssetsMaterials.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetDecoder.java` | `AssetDecoder` | [05](../CodeDesign/05AssetsMaterials.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetIdentifier.java` | `AssetIdentifier` | [05](../CodeDesign/05AssetsMaterials.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetLease.java` | `AssetLease` | [05](../CodeDesign/05AssetsMaterials.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetLoadCompletion.java` | `AssetLoadCompletion` | [05](../CodeDesign/05AssetsMaterials.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetLoadState.java` | `AssetLoadState` | [05](../CodeDesign/05AssetsMaterials.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetManager.java` | `AssetManager` | [05](../CodeDesign/05AssetsMaterials.md) | CPU资产加载/依赖/版本发布；snapshot pins退出才退休旧版 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetRecord.java` | `AssetRecord` | [05](../CodeDesign/05AssetsMaterials.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetResidencyRecord.java` | `AssetResidencyRecord` | [05](../CodeDesign/05AssetsMaterials.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetResidencyState.java` | `AssetResidencyState` | [05](../CodeDesign/05AssetsMaterials.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetSnapshot.java` | `AssetSnapshot` | [05](../CodeDesign/05AssetsMaterials.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetSource.java` | `AssetSource` | [05](../CodeDesign/05AssetsMaterials.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetType.java` | `AssetType` | [05](../CodeDesign/05AssetsMaterials.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetUploadLedger.java` | `AssetUploadLedger` | [05](../CodeDesign/05AssetsMaterials.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetVersion.java` | `AssetVersion` | [05](../CodeDesign/05AssetsMaterials.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetVersionReference.java` | `AssetVersionReference` | [05](../CodeDesign/05AssetsMaterials.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/DecodedAssetCandidate.java` | `DecodedAssetCandidate` | [05](../CodeDesign/05AssetsMaterials.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/MeshAssetContent.java` | `MeshAssetContent` | [05](../CodeDesign/05AssetsMaterials.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/MeshPart.java` | `MeshPart` | [05](../CodeDesign/05AssetsMaterials.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/ShaderAssetContent.java` | `ShaderAssetContent` | [05](../CodeDesign/05AssetsMaterials.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/TextureAssetContent.java` | `TextureAssetContent` | [05](../CodeDesign/05AssetsMaterials.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/TextureUploadContent.java` | `TextureUploadContent` | [05](../CodeDesign/05AssetsMaterials.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/ExpandedMeshContent.java` | `ExpandedMeshContent` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialClassification.java` | `MaterialClassification` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialInstance.java` | `MaterialInstance` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialObjectOverrides.java` | `MaterialObjectOverrides` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialParameterDefinition.java` | `MaterialParameterDefinition` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialParameterSchema.java` | `MaterialParameterSchema` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialParameterType.java` | `MaterialParameterType` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialPreparationContext.java` | `MaterialPreparationContext` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialPurpose.java` | `MaterialPurpose` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialRenderState.java` | `MaterialRenderState` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialRepresentationRequest.java` | `MaterialRepresentationRequest` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialSelection.java` | `MaterialSelection` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialSelectionKey.java` | `MaterialSelectionKey` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialSelectionSnapshot.java` | `MaterialSelectionSnapshot` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialSnapshot.java` | `MaterialSnapshot` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialSystem.java` | `MaterialSystem` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途选择、资源展开与上传/版本retention交接 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialTextureBindingRequest.java` | `MaterialTextureBindingRequest` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialTextureChannel.java` | `MaterialTextureChannel` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/MaterialTextureReferenceKind.java` | `MaterialTextureReferenceKind` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/MeshDrawPart.java` | `MeshDrawPart` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/MeshResourceMapping.java` | `MeshResourceMapping` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/RenderMaterial.java` | `RenderMaterial` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/ResolvedMaterial.java` | `ResolvedMaterial` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/ResolvedTextureBinding.java` | `ResolvedTextureBinding` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/ShaderResourceRequirement.java` | `ShaderResourceRequirement` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/ShaderSelection.java` | `ShaderSelection` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/ShaderStageProgram.java` | `ShaderStageProgram` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |
| `Core/src/main/java/BarriEww/Core/Rendering/Materials/ShaderUsageImplementation.java` | `ShaderUsageImplementation` | [05](../CodeDesign/05AssetsMaterials.md) | 材质用途/参数/依赖冻结值；借选定AssetSnapshot，物理表示由Native管理 |

### 1.06 [06 权威设计](../CodeDesign/06PersistentHistory.md)

| 完整计划路径 | 生产类型 / 源码单元 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/main/java/BarriEww/Core/Rendering/History/HistoryContentVersion.java` | `HistoryContentVersion` | [06](../CodeDesign/06PersistentHistory.md) | history版本/预留值；manager按真实receipt与完成收拢，不独立分配Vk对象 |
| `Core/src/main/java/BarriEww/Core/Rendering/History/HistoryDependencyCoordinator.java` | `HistoryDependencyCoordinator` | [06](../CodeDesign/06PersistentHistory.md) | 未提交计划DAG及reservation→真实batch依赖转换 |
| `Core/src/main/java/BarriEww/Core/Rendering/History/HistoryGroupKey.java` | `HistoryGroupKey` | [06](../CodeDesign/06PersistentHistory.md) | history版本/预留值；manager按真实receipt与完成收拢，不独立分配Vk对象 |
| `Core/src/main/java/BarriEww/Core/Rendering/History/HistoryGroupRecord.java` | `HistoryGroupRecord` | [06](../CodeDesign/06PersistentHistory.md) | history版本/预留值；manager按真实receipt与完成收拢，不独立分配Vk对象 |
| `Core/src/main/java/BarriEww/Core/Rendering/History/HistoryGroupVersion.java` | `HistoryGroupVersion` | [06](../CodeDesign/06PersistentHistory.md) | history版本/预留值；manager按真实receipt与完成收拢，不独立分配Vk对象 |
| `Core/src/main/java/BarriEww/Core/Rendering/History/HistoryInvalidationReason.java` | `HistoryInvalidationReason` | [06](../CodeDesign/06PersistentHistory.md) | history版本/预留值；manager按真实receipt与完成收拢，不独立分配Vk对象 |
| `Core/src/main/java/BarriEww/Core/Rendering/History/HistoryLease.java` | `HistoryLease` | [06](../CodeDesign/06PersistentHistory.md) | history版本/预留值；manager按真实receipt与完成收拢，不独立分配Vk对象 |
| `Core/src/main/java/BarriEww/Core/Rendering/History/HistoryLeaseGroup.java` | `HistoryLeaseGroup` | [06](../CodeDesign/06PersistentHistory.md) | 同epoch多角色history；成组发布，未提交部分可取消 |
| `Core/src/main/java/BarriEww/Core/Rendering/History/HistoryMetadata.java` | `HistoryMetadata` | [06](../CodeDesign/06PersistentHistory.md) | history版本/预留值；manager按真实receipt与完成收拢，不独立分配Vk对象 |
| `Core/src/main/java/BarriEww/Core/Rendering/History/HistoryPlanDependency.java` | `HistoryPlanDependency` | [06](../CodeDesign/06PersistentHistory.md) | history版本/预留值；manager按真实receipt与完成收拢，不独立分配Vk对象 |
| `Core/src/main/java/BarriEww/Core/Rendering/History/HistoryProductionState.java` | `HistoryProductionState` | [06](../CodeDesign/06PersistentHistory.md) | history版本/预留值；manager按真实receipt与完成收拢，不独立分配Vk对象 |
| `Core/src/main/java/BarriEww/Core/Rendering/History/HistoryRequest.java` | `HistoryRequest` | [06](../CodeDesign/06PersistentHistory.md) | history版本/预留值；manager按真实receipt与完成收拢，不独立分配Vk对象 |
| `Core/src/main/java/BarriEww/Core/Rendering/History/HistoryReservation.java` | `HistoryReservation` | [06](../CodeDesign/06PersistentHistory.md) | history版本/预留值；manager按真实receipt与完成收拢，不独立分配Vk对象 |
| `Core/src/main/java/BarriEww/Core/Rendering/History/HistoryReservationBinding.java` | `HistoryReservationBinding` | [06](../CodeDesign/06PersistentHistory.md) | history版本/预留值；manager按真实receipt与完成收拢，不独立分配Vk对象 |
| `Core/src/main/java/BarriEww/Core/Rendering/History/HistoryReservationKind.java` | `HistoryReservationKind` | [06](../CodeDesign/06PersistentHistory.md) | history版本/预留值；manager按真实receipt与完成收拢，不独立分配Vk对象 |
| `Core/src/main/java/BarriEww/Core/Rendering/History/HistoryRole.java` | `HistoryRole` | [06](../CodeDesign/06PersistentHistory.md) | history版本/预留值；manager按真实receipt与完成收拢，不独立分配Vk对象 |
| `Core/src/main/java/BarriEww/Core/Rendering/History/HistoryStorageRecord.java` | `HistoryStorageRecord` | [06](../CodeDesign/06PersistentHistory.md) | history版本/预留值；manager按真实receipt与完成收拢，不独立分配Vk对象 |
| `Core/src/main/java/BarriEww/Core/Rendering/History/HistoryValidity.java` | `HistoryValidity` | [06](../CodeDesign/06PersistentHistory.md) | history版本/预留值；manager按真实receipt与完成收拢，不独立分配Vk对象 |
| `Core/src/main/java/BarriEww/Core/Rendering/History/PersistentResourceKey.java` | `PersistentResourceKey` | [06](../CodeDesign/06PersistentHistory.md) | history版本/预留值；manager按真实receipt与完成收拢，不独立分配Vk对象 |
| `Core/src/main/java/BarriEww/Core/Rendering/History/PersistentResourceManager.java` | `PersistentResourceManager` | [06](../CodeDesign/06PersistentHistory.md) | history业务版本、未提交读写预留及真实receipt登记 |
| `Core/src/main/java/BarriEww/Core/Rendering/History/PersistentResourceRecord.java` | `PersistentResourceRecord` | [06](../CodeDesign/06PersistentHistory.md) | history版本/预留值；manager按真实receipt与完成收拢，不独立分配Vk对象 |

### 1.07 [07 权威设计](../CodeDesign/07PhysicalResourcesBindings.md)

| 完整计划路径 | 生产类型 / 源码单元 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/main/java/BarriEww/Core/Rendering/Bindings/BindingFrequency.java` | `BindingFrequency` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 不可变绑定/Pipeline需求；不直接分配descriptor或调用driver |
| `Core/src/main/java/BarriEww/Core/Rendering/Bindings/BindingLayoutDescription.java` | `BindingLayoutDescription` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 不可变绑定/Pipeline需求；不直接分配descriptor或调用driver |
| `Core/src/main/java/BarriEww/Core/Rendering/Bindings/BindingSlotDescription.java` | `BindingSlotDescription` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 不可变绑定/Pipeline需求；不直接分配descriptor或调用driver |
| `Core/src/main/java/BarriEww/Core/Rendering/Bindings/DescriptorKind.java` | `DescriptorKind` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 不可变绑定/Pipeline需求；不直接分配descriptor或调用driver |
| `Core/src/main/java/BarriEww/Core/Rendering/Bindings/PipelineAttachmentDescription.java` | `PipelineAttachmentDescription` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 不可变绑定/Pipeline需求；不直接分配descriptor或调用driver |
| `Core/src/main/java/BarriEww/Core/Rendering/Bindings/PipelineBlendPreset.java` | `PipelineBlendPreset` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 不可变绑定/Pipeline需求；不直接分配descriptor或调用driver |
| `Core/src/main/java/BarriEww/Core/Rendering/Bindings/PipelineDescription.java` | `PipelineDescription` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 不可变绑定/Pipeline需求；不直接分配descriptor或调用driver |
| `Core/src/main/java/BarriEww/Core/Rendering/Bindings/SamplerAddressMode.java` | `SamplerAddressMode` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 不可变绑定/Pipeline需求；不直接分配descriptor或调用driver |
| `Core/src/main/java/BarriEww/Core/Rendering/Bindings/SamplerBorderColor.java` | `SamplerBorderColor` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 不可变绑定/Pipeline需求；不直接分配descriptor或调用driver |
| `Core/src/main/java/BarriEww/Core/Rendering/Bindings/SamplerDescription.java` | `SamplerDescription` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 不可变绑定/Pipeline需求；不直接分配descriptor或调用driver |
| `Core/src/main/java/BarriEww/Core/Rendering/Bindings/SamplerFilter.java` | `SamplerFilter` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 不可变绑定/Pipeline需求；不直接分配descriptor或调用driver |
| `Core/src/main/java/BarriEww/Core/Rendering/Bindings/ShaderStage.java` | `ShaderStage` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 不可变绑定/Pipeline需求；不直接分配descriptor或调用driver |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/ExternalResourceReadiness.java` | `ExternalResourceReadiness` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 逻辑资源/需求/只读解析值；完整代际与执行身份校验 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/ExternalResourceRegistration.java` | `ExternalResourceRegistration` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 逻辑资源/需求/只读解析值；完整代际与执行身份校验 |
| `Native/include/BarriEww/Rendering/Bindings/BindingAllocation.hpp`<br>`Native/src/Rendering/Bindings/BindingAllocation.cpp` | `BindingAllocation` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/BindingContext.hpp`<br>`Native/src/Rendering/Bindings/BindingContext.cpp` | `BindingContext` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/BindingFrequency.hpp` | `BindingFrequency（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/BindingLayoutBacking.hpp`<br>`Native/src/Rendering/Bindings/BindingLayoutBacking.cpp` | `BindingLayoutBacking` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/BindingLayoutCache.hpp`<br>`Native/src/Rendering/Bindings/BindingLayoutCache.cpp` | `BindingLayoutCache` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/BindingLayoutDescription.hpp` | `BindingLayoutDescription（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/BindingPlan.hpp`<br>`Native/src/Rendering/Bindings/BindingPlan.cpp` | `BindingPlan` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/BindingResource.hpp`<br>`Native/src/Rendering/Bindings/BindingResource.cpp` | `BindingResource` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/BindingSlotDescription.hpp` | `BindingSlotDescription（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/BindingView.hpp`<br>`Native/src/Rendering/Bindings/BindingView.cpp` | `BindingView` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/DescriptorKind.hpp` | `DescriptorKind（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/DescriptorPoolPage.hpp`<br>`Native/src/Rendering/Bindings/DescriptorPoolPage.cpp` | `DescriptorPoolPage` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/MaterialRenderState.hpp` | `MaterialRenderState（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/PipelineAttachmentDescription.hpp` | `PipelineAttachmentDescription（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/PipelineBacking.hpp`<br>`Native/src/Rendering/Bindings/PipelineBacking.cpp` | `PipelineBacking` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/PipelineBlendPreset.hpp` | `PipelineBlendPreset（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/PipelineCache.hpp`<br>`Native/src/Rendering/Bindings/PipelineCache.cpp` | `PipelineCache` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/PipelineDescription.hpp` | `PipelineDescription（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/PipelineLease.hpp`<br>`Native/src/Rendering/Bindings/PipelineLease.cpp` | `PipelineLease` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/SamplerAddressMode.hpp` | `SamplerAddressMode（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/SamplerBacking.hpp`<br>`Native/src/Rendering/Bindings/SamplerBacking.cpp` | `SamplerBacking` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/SamplerBorderColor.hpp` | `SamplerBorderColor（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/SamplerCache.hpp`<br>`Native/src/Rendering/Bindings/SamplerCache.cpp` | `SamplerCache` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/SamplerDescription.hpp` | `SamplerDescription（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/SamplerFilter.hpp` | `SamplerFilter（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/ShaderStage.hpp` | `ShaderStage（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Bindings/ShaderStageProgram.hpp` | `ShaderStageProgram（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Resources/BackingLease.hpp`<br>`Native/src/Rendering/Resources/BackingLease.cpp` | `BackingLease` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/BufferResourceDescription.hpp` | `BufferResourceDescription（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/ExternalResourceReadiness.hpp` | `ExternalResourceReadiness（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/ExternalResourceRegistration.hpp`<br>`Native/src/Rendering/Resources/ExternalResourceRegistration.cpp` | `ExternalResourceRegistration` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/ExternalResourceRequest.hpp` | `ExternalResourceRequest（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/FrameResourceTable.hpp`<br>`Native/src/Rendering/Resources/FrameResourceTable.cpp` | `FrameResourceTable` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 发布后不可变物理映射；frame/recording/cache/GPU租约共同保活 |
| `Native/include/BarriEww/Rendering/Resources/GraphicsResourceManager.hpp`<br>`Native/src/Rendering/Resources/GraphicsResourceManager.cpp` | `GraphicsResourceManager` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | Native唯一物理分配/映射/retention/退休owner |
| `Native/include/BarriEww/Rendering/Resources/ImageDimension.hpp` | `ImageDimension（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/ImageResourceDescription.hpp` | `ImageResourceDescription（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/NativeResolvedMaterial.hpp` | `NativeResolvedMaterial（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/PassResourceState.hpp` | `PassResourceState（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/PhysicalAllocationPool.hpp`<br>`Native/src/Rendering/Resources/PhysicalAllocationPool.cpp` | `PhysicalAllocationPool` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/PhysicalResourceState.hpp` | `PhysicalResourceState（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/PreparedResourceUpload.hpp` | `PreparedResourceUpload（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/ResolvedResourceReference.hpp` | `ResolvedResourceReference（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/ResourceBacking.hpp`<br>`Native/src/Rendering/Resources/ResourceBacking.cpp` | `ResourceBacking` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/ResourceBarrierDescription.hpp` | `ResourceBarrierDescription（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/ResourceOwnership.hpp` | `ResourceOwnership（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/ResourceRequestBatch.hpp` | `ResourceRequestBatch（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/ResourceRequestEntry.hpp` | `ResourceRequestEntry（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/ResourceStateRecord.hpp` | `ResourceStateRecord（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/ResourceStateTracker.hpp`<br>`Native/src/Rendering/Resources/ResourceStateTracker.cpp` | `ResourceStateTracker` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 提交owner串行维护真实accepted范围状态；非Realize时冻结事实 |
| `Native/include/BarriEww/Rendering/Resources/ResourceSynchronizationInstance.hpp`<br>`Native/src/Rendering/Resources/ResourceSynchronizationInstance.cpp` | `ResourceSynchronizationInstance` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/ResourceSynchronizationPlan.hpp`<br>`Native/src/Rendering/Resources/ResourceSynchronizationPlan.cpp` | `ResourceSynchronizationPlan` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/ResourceUpload.hpp` | `ResourceUpload（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/ResourceUploadPlan.hpp`<br>`Native/src/Rendering/Resources/ResourceUploadPlan.cpp` | `ResourceUploadPlan` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | Native拥有上传数据与私有staging；由显式UPLOAD任务消费 |
| `Native/include/BarriEww/Rendering/Resources/ResourceUsage.hpp` | `ResourceUsage（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/ResourceVersionReference.hpp` | `ResourceVersionReference（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/ResourceViewBacking.hpp`<br>`Native/src/Rendering/Resources/ResourceViewBacking.cpp` | `ResourceViewBacking` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |
| `Native/include/BarriEww/Rendering/Resources/RetiredResourceEntry.hpp` | `RetiredResourceEntry（header-only）` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 物理资源/同步/租约；按CPU/cache/GPU使用退出后退休 |

### 1.08 [08 权威设计](../CodeDesign/08TaskExecution.md)

| 完整计划路径 | 生产类型 / 源码单元 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/ExecutionDependency.java` | `ExecutionDependency` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/ExecutionProgress.java` | `ExecutionProgress` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/ExecutionState.java` | `ExecutionState` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/NativeExecutionTicket.java` | `NativeExecutionTicket` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/RenderTask.java` | `RenderTask` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/RenderTaskBatch.java` | `RenderTaskBatch` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/RenderTaskBuilder.java` | `RenderTaskBuilder` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/RenderTaskKind.java` | `RenderTaskKind` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/SubmissionBatchDescription.java` | `SubmissionBatchDescription` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/SubmissionReceipt.java` | `SubmissionReceipt` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/SubmissionResourceUse.java` | `SubmissionResourceUse` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/CommandRecordingAdapter.hpp`<br>`Native/src/Rendering/Execution/CommandRecordingAdapter.cpp` | `CommandRecordingAdapter` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/CompletedSubmissionInterval.hpp` | `CompletedSubmissionInterval（header-only）` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/CompletionTracker.hpp`<br>`Native/src/Rendering/Execution/CompletionTracker.cpp` | `CompletionTracker` | [08](../CodeDesign/08TaskExecution.md) | fence-backed实际提交账本；不能把CPU完成当GPU完成 |
| `Native/include/BarriEww/Rendering/Execution/ExecutionDependency.hpp` | `ExecutionDependency（header-only）` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/ExecutionProgress.hpp` | `ExecutionProgress（header-only）` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/ExecutionState.hpp` | `ExecutionState（header-only）` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/FrameRecordingResourceResolver.hpp`<br>`Native/src/Rendering/Execution/FrameRecordingResourceResolver.cpp` | `FrameRecordingResourceResolver` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/OwnedFrameExecution.hpp`<br>`Native/src/Rendering/Execution/OwnedFrameExecution.cpp` | `OwnedFrameExecution` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/PendingSubmission.hpp`<br>`Native/src/Rendering/Execution/PendingSubmission.cpp` | `PendingSubmission` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/QueuedTask.hpp` | `QueuedTask（header-only）` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/RecordedTaskResult.hpp` | `RecordedTaskResult（header-only）` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/RecordingResourceResolver.hpp` | `RecordingResourceResolver（header-only）` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/RenderTaskDescription.hpp` | `RenderTaskDescription（header-only）` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/RenderTaskKind.hpp` | `RenderTaskKind（header-only）` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/SubmissionBatchDescription.hpp` | `SubmissionBatchDescription（header-only）` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/SubmissionCompletionEntry.hpp` | `SubmissionCompletionEntry（header-only）` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/SubmissionCompletionState.hpp` | `SubmissionCompletionState（header-only）` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/SubmissionCoordinator.hpp`<br>`Native/src/Rendering/Execution/SubmissionCoordinator.cpp` | `SubmissionCoordinator` | [08](../CodeDesign/08TaskExecution.md) | 唯一queue提交owner；安全窗口提交、真实receipt与同步实例化 |
| `Native/include/BarriEww/Rendering/Execution/SubmissionReceipt.hpp` | `SubmissionReceipt（header-only）` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/SubmissionResourceUse.hpp` | `SubmissionResourceUse（header-only）` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/SubmittedBatchLease.hpp`<br>`Native/src/Rendering/Execution/SubmittedBatchLease.cpp` | `SubmittedBatchLease` | [08](../CodeDesign/08TaskExecution.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/TaskScheduler.hpp`<br>`Native/src/Rendering/Execution/TaskScheduler.cpp` | `TaskScheduler` | [08](../CodeDesign/08TaskExecution.md) | 有界Native任务队列/Worker；只录制、不提交GPU |
| `Native/include/BarriEww/Rendering/Execution/WorkerRecordingContext.hpp`<br>`Native/src/Rendering/Execution/WorkerRecordingContext.cpp` | `WorkerRecordingContext` | [08](../CodeDesign/08TaskExecution.md) | 单Worker的command pool/scratch；命令完成后归还 |

### 1.09 [09 权威设计](../CodeDesign/09ForeignFunctionProtocol.md)

| 完整计划路径 | 生产类型 / 源码单元 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/main/java/BarriEww/Core/Interoperability/NativeRenderingException.java` | `NativeRenderingException` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Core/src/main/java/BarriEww/Core/Interoperability/NativeRenderingRuntime.java` | `NativeRenderingRuntime` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 同步校验复制边界的Java owner；票据/库和关闭顺序受检 |
| `Core/src/main/java/BarriEww/Core/Interoperability/RenderingProtocol.java` | `RenderingProtocol` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Core/src/main/java/BarriEww/Core/Interoperability/RenderingProtocolOperation.java` | `RenderingProtocolOperation` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Core/src/main/java/BarriEww/Core/Interoperability/RenderingProtocolStatus.java` | `RenderingProtocolStatus` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Core/src/main/java/BarriEww/Core/Interoperability/RenderingRequestWriter.java` | `RenderingRequestWriter` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Core/src/main/java/BarriEww/Core/Interoperability/RenderingResponseReader.java` | `RenderingResponseReader` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Core/src/main/java/BarriEww/Core/Interoperability/RenderingRuntimeCreateInfo.java` | `RenderingRuntimeCreateInfo` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Native/include/BarriEww/Rendering/Interoperability/GraphOutputDeclaration.hpp` | `GraphOutputDeclaration（header-only）` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Native/include/BarriEww/Rendering/Interoperability/NativeObjectRegistry.hpp` | `NativeObjectRegistry（header-only）` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检opaque token模板；generation隔离与内部强引用 |
| `Native/include/BarriEww/Rendering/Interoperability/OwnedExecutionInput.hpp` | `OwnedExecutionInput（header-only）` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Native/include/BarriEww/Rendering/Interoperability/OwnedFrameRealizationInput.hpp` | `OwnedFrameRealizationInput（header-only）` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Native/include/BarriEww/Rendering/Interoperability/PassAttachmentDescription.hpp` | `PassAttachmentDescription（header-only）` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Native/include/BarriEww/Rendering/Interoperability/PlannedPassDescription.hpp` | `PlannedPassDescription（header-only）` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Native/include/BarriEww/Rendering/Interoperability/PlannedResourceUse.hpp` | `PlannedResourceUse（header-only）` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Native/include/BarriEww/Rendering/Interoperability/RenderingProtocol.hpp` | `RenderingProtocol（header-only）` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Native/include/BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp`<br>`Native/src/Rendering/Interoperability/RenderingRequestDecoder.cpp` | `RenderingRequestDecoder` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Native/include/BarriEww/Rendering/Interoperability/RenderingResponseEncoder.hpp`<br>`Native/src/Rendering/Interoperability/RenderingResponseEncoder.cpp` | `RenderingResponseEncoder` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Native/include/BarriEww/Rendering/Interoperability/RenderingRuntime.hpp`<br>`Native/src/Rendering/Interoperability/RenderingRuntime.cpp` | `RenderingRuntime` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | Native runtime总owner；资源、Worker、提交、呈现统一生命期 |
| `Native/include/BarriEww/Rendering/Interoperability/RenderingRuntimeBoundary.hpp`<br>`Native/src/Rendering/Interoperability/RenderingRuntimeBoundary.cpp` | `RenderingRuntimeBoundary` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Native/include/BarriEww/Rendering/Interoperability/RenderingScopeDescription.hpp` | `RenderingScopeDescription（header-only）` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Native/include/BarriEww/Rendering/Interoperability/ResourceLifetime.hpp` | `ResourceLifetime（header-only）` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Native/include/BarriEww/Rendering/Interoperability/RuntimeState.hpp` | `RuntimeState（header-only）` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Native/include/BarriEww/Rendering/Interoperability/RuntimeValidationContext.hpp` | `RuntimeValidationContext（header-only）` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Native/include/BarriEww/Rendering/Interoperability/SynchronizationRequirement.hpp` | `SynchronizationRequirement（header-only）` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |

### 1.10 [10 权威设计](../CodeDesign/10BackendPresentationMod.md)

| 完整计划路径 | 生产类型 / 源码单元 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/PresentationAlphaMode.java` | `PresentationAlphaMode` | [10](../CodeDesign/10BackendPresentationMod.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/PresentationColorEncoding.java` | `PresentationColorEncoding` | [10](../CodeDesign/10BackendPresentationMod.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/PresentationCompositionPolicy.java` | `PresentationCompositionPolicy` | [10](../CodeDesign/10BackendPresentationMod.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/PresentationConfiguration.java` | `PresentationConfiguration` | [10](../CodeDesign/10BackendPresentationMod.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/PresentationFrameToken.java` | `PresentationFrameToken` | [10](../CodeDesign/10BackendPresentationMod.md) | 一次acquire必须消费的受检owner；NOT_READY不隐式消费 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/PresentationHostContentKind.java` | `PresentationHostContentKind` | [10](../CodeDesign/10BackendPresentationMod.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/PresentationMode.java` | `PresentationMode` | [10](../CodeDesign/10BackendPresentationMod.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/PresentationOutcome.java` | `PresentationOutcome` | [10](../CodeDesign/10BackendPresentationMod.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Core/src/main/java/BarriEww/Core/Rendering/Execution/PresentationOutcomeState.java` | `PresentationOutcomeState` | [10](../CodeDesign/10BackendPresentationMod.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Mod/src/main/java/BarriEww/Mod/MainRenderTargetGeneration.java` | `MainRenderTargetGeneration` | [10](../CodeDesign/10BackendPresentationMod.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/MainRenderTargetGenerationTracker.java` | `MainRenderTargetGenerationTracker` | [10](../CodeDesign/10BackendPresentationMod.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/MinecraftRenderingBridge.java` | `MinecraftRenderingBridge` | [10](../CodeDesign/10BackendPresentationMod.md) | 宿主render线程接线；完整覆盖后才取消vanilla，失败保持回退 |
| `Mod/src/main/java/BarriEww/Mod/MinecraftSceneSnapshotAdapter.java` | `MinecraftSceneSnapshotAdapter` | [10](../CodeDesign/10BackendPresentationMod.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Mixin/GameRendererMixin.java` | `GameRendererMixin` | [10](../CodeDesign/10BackendPresentationMod.md) | 宿主钩子/只读桥；仅在既定线程同步捕获，外部目标拼写保留 |
| `Mod/src/main/java/BarriEww/Mod/Mixin/LevelRendererMixin.java` | `LevelRendererMixin` | [10](../CodeDesign/10BackendPresentationMod.md) | 宿主钩子/只读桥；仅在既定线程同步捕获，外部目标拼写保留 |
| `Mod/src/main/java/BarriEww/Mod/Mixin/MinecraftMixin.java` | `MinecraftMixin` | [10](../CodeDesign/10BackendPresentationMod.md) | 宿主钩子/只读桥；仅在既定线程同步捕获，外部目标拼写保留 |
| `Mod/src/main/java/BarriEww/Mod/Mixin/RenderTargetMixin.java` | `RenderTargetMixin` | [10](../CodeDesign/10BackendPresentationMod.md) | 宿主钩子/只读桥；仅在既定线程同步捕获，外部目标拼写保留 |
| `Mod/src/main/java/BarriEww/Mod/RenderingBridgeState.java` | `RenderingBridgeState` | [10](../CodeDesign/10BackendPresentationMod.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/WorldRenderingDecision.java` | `WorldRenderingDecision` | [10](../CodeDesign/10BackendPresentationMod.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Native/include/BarriEww/Rendering/Execution/PresentationAcquireSlot.hpp` | `PresentationAcquireSlot（header-only）` | [10](../CodeDesign/10BackendPresentationMod.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/PresentationAlphaMode.hpp` | `PresentationAlphaMode（header-only）` | [10](../CodeDesign/10BackendPresentationMod.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/PresentationColorEncoding.hpp` | `PresentationColorEncoding（header-only）` | [10](../CodeDesign/10BackendPresentationMod.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/PresentationCompositionPolicy.hpp` | `PresentationCompositionPolicy（header-only）` | [10](../CodeDesign/10BackendPresentationMod.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/PresentationConfiguration.hpp` | `PresentationConfiguration（header-only）` | [10](../CodeDesign/10BackendPresentationMod.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/PresentationFrameLease.hpp` | `PresentationFrameLease（header-only）` | [10](../CodeDesign/10BackendPresentationMod.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/PresentationFrameState.hpp` | `PresentationFrameState（header-only）` | [10](../CodeDesign/10BackendPresentationMod.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/PresentationHostContentKind.hpp` | `PresentationHostContentKind（header-only）` | [10](../CodeDesign/10BackendPresentationMod.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/PresentationImageSlot.hpp` | `PresentationImageSlot（header-only）` | [10](../CodeDesign/10BackendPresentationMod.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/PresentationMode.hpp` | `PresentationMode（header-only）` | [10](../CodeDesign/10BackendPresentationMod.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/PresentationOutcome.hpp` | `PresentationOutcome（header-only）` | [10](../CodeDesign/10BackendPresentationMod.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/PresentationOutcomeState.hpp` | `PresentationOutcomeState（header-only）` | [10](../CodeDesign/10BackendPresentationMod.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Execution/PresentationSession.hpp`<br>`Native/src/Rendering/Execution/PresentationSession.cpp` | `PresentationSession` | [10](../CodeDesign/10BackendPresentationMod.md) | swapchain/acquire/present尾段owner；与世界图共用提交协调器 |
| `Native/include/BarriEww/Rendering/Execution/PresentationSubmission.hpp` | `PresentationSubmission（header-only）` | [10](../CodeDesign/10BackendPresentationMod.md) | 执行/任务/呈现状态；接受、录制、提交与完成分层收拢 |
| `Native/include/BarriEww/Rendering/Interoperability/BackendDispatchTable.hpp`<br>`Native/src/Rendering/Interoperability/BackendDispatchTable.cpp` | `BackendDispatchTable` | [10](../CodeDesign/10BackendPresentationMod.md) | 受检跨语言边界/自有输入值；同步复制，异步不借Java地址 |
| `Native/include/BarriEww/Rendering/Interoperability/BorrowedDeviceLifetime.hpp`<br>`Native/src/Rendering/Interoperability/BorrowedDeviceLifetime.cpp` | `BorrowedDeviceLifetime` | [10](../CodeDesign/10BackendPresentationMod.md) | 借用宿主device；drain/detach完成前禁止宿主销毁 |

### 1.11 [11 权威设计](../CodeDesign/11SceneAndRenderingPasses.md)

| 完整计划路径 | 生产类型 / 源码单元 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/AxisAlignedBounds.java` | `AxisAlignedBounds` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/DrawPacket.java` | `DrawPacket` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/DrawPacketSorter.java` | `DrawPacketSorter` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/DrawerContext.java` | `DrawerContext` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/ForwardTransparencyDrawer.java` | `ForwardTransparencyDrawer` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/ForwardTransparencyDrawerConfiguration.java` | `ForwardTransparencyDrawerConfiguration` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/ForwardTransparencyPassHelper.java` | `ForwardTransparencyPassHelper` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/GeometryBufferDrawer.java` | `GeometryBufferDrawer` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/GeometryBufferDrawerConfiguration.java` | `GeometryBufferDrawerConfiguration` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/GeometryBufferPassHelper.java` | `GeometryBufferPassHelper` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/LightKind.java` | `LightKind` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/LightSnapshot.java` | `LightSnapshot` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/LightingDrawer.java` | `LightingDrawer` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/LightingDrawerConfiguration.java` | `LightingDrawerConfiguration` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/LightingPassHelper.java` | `LightingPassHelper` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/MatrixFourByFour.java` | `MatrixFourByFour` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/ReadbackDrawer.java` | `ReadbackDrawer` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/ReadbackDrawerConfiguration.java` | `ReadbackDrawerConfiguration` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/ReadbackPassHelper.java` | `ReadbackPassHelper` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/RenderDrawer.java` | `RenderDrawer` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/RenderObjectSnapshot.java` | `RenderObjectSnapshot` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/RenderingGraphConfiguration.java` | `RenderingGraphConfiguration` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/RenderingGraphFactory.java` | `RenderingGraphFactory` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/SceneSnapshot.java` | `SceneSnapshot` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/ShadowDrawer.java` | `ShadowDrawer` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/ShadowDrawerConfiguration.java` | `ShadowDrawerConfiguration` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/ShadowPassHelper.java` | `ShadowPassHelper` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/ShadowViewKey.java` | `ShadowViewKey` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/ShadowViewRequest.java` | `ShadowViewRequest` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/TemporalAntiAliasingDrawer.java` | `TemporalAntiAliasingDrawer` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/TemporalAntiAliasingDrawerConfiguration.java` | `TemporalAntiAliasingDrawerConfiguration` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/TemporalAntiAliasingPassHelper.java` | `TemporalAntiAliasingPassHelper` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/UploadDrawer.java` | `UploadDrawer` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/UploadDrawerConfiguration.java` | `UploadDrawerConfiguration` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/UploadPassHelper.java` | `UploadPassHelper` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/ViewSnapshot.java` | `ViewSnapshot` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/VisibilitySelector.java` | `VisibilitySelector` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |

### 1.12 [12 权威设计](../CodeDesign/12ShadersAndAssetFormats.md)

| 完整计划路径 | 生产类型 / 源码单元 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/demo/java/BarriEww/Core/Tools/TextureImportOptions.java` | `TextureImportOptions` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 离线纹理导入；自有文件字节与进程生命周期，无逐帧GPU调用 |
| `Core/src/demo/java/BarriEww/Core/Tools/TextureImportTool.java` | `TextureImportTool` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 离线纹理导入；自有文件字节与进程生命周期，无逐帧GPU调用 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetBlob.java` | `AssetBlob` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetDocument.java` | `AssetDocument` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/AssetDocumentReader.java` | `AssetDocumentReader` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/DirectoryAssetSource.java` | `DirectoryAssetSource` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/MaterialAssetDecoder.java` | `MaterialAssetDecoder` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/MeshAssetDecoder.java` | `MeshAssetDecoder` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/RenderingAssetContainer.java` | `RenderingAssetContainer` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/RenderingAssetContainerReader.java` | `RenderingAssetContainerReader` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/ShaderAssetDecoder.java` | `ShaderAssetDecoder` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/ShaderParameterLayoutWriter.java` | `ShaderParameterLayoutWriter` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/ShaderReflection.java` | `ShaderReflection` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/ShaderReflectionValidator.java` | `ShaderReflectionValidator` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/TextureAssetDecoder.java` | `TextureAssetDecoder` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/ToneMappingDrawer.java` | `ToneMappingDrawer` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/ToneMappingDrawerConfiguration.java` | `ToneMappingDrawerConfiguration` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/ToneMappingPassHelper.java` | `ToneMappingPassHelper` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 冻结场景/Helper/Drawer；Prepare声明、BuildTasks只生成访问子集任务 |
| `Native/include/BarriEww/Rendering/Assets/ShaderReflection.hpp` | `ShaderReflection（header-only）` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Native/include/BarriEww/Rendering/Assets/ShaderReflectionValidator.hpp`<br>`Native/src/Rendering/Assets/ShaderReflectionValidator.cpp` | `ShaderReflectionValidator` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 资产内容/加载/解析；版本发布后不可变，owner pins管理生命周期 |
| `Native/tools/ShaderAssetCompiler.cpp` | `ShaderAssetCompiler（main/自由函数源码）` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 离线Shader编译/反射工具；main及自由函数，子进程成功后原子发布产物 |
| `Native/tools/ShaderAssetCompilerOptions.hpp` | `ShaderAssetCompilerOptions` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 离线工具不可变选项；只持路径/字符串/参数，无GPU owner |

### 1.13 [13 权威设计](../CodeDesign/13OptimizationsAndRayTracing.md)

| 完整计划路径 | 生产类型 / 源码单元 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/main/java/BarriEww/Core/Rendering/Optimization/ExecutionKernelArtifact.java` | `ExecutionKernelArtifact` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化；命中/关闭均须等价，缓存/线程owner按租约与完成退出 |
| `Core/src/main/java/BarriEww/Core/Rendering/Optimization/ExecutionKernelClassLoader.java` | `ExecutionKernelClassLoader` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选Java特化代码owner；CPU调用lease退出后才丢强引用 |
| `Core/src/main/java/BarriEww/Core/Rendering/Optimization/ExecutionKernelSpecializer.java` | `ExecutionKernelSpecializer` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化；命中/关闭均须等价，缓存/线程owner按租约与完成退出 |
| `Core/src/main/java/BarriEww/Core/Rendering/Optimization/FrameContextFactory.java` | `FrameContextFactory` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化；命中/关闭均须等价，缓存/线程owner按租约与完成退出 |
| `Core/src/main/java/BarriEww/Core/Rendering/Optimization/FramePlanCache.java` | `FramePlanCache` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 纯逻辑结构缓存；每执行重新实例化资源/同步事实 |
| `Core/src/main/java/BarriEww/Core/Rendering/Optimization/FramePlanCacheEntry.java` | `FramePlanCacheEntry` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化；命中/关闭均须等价，缓存/线程owner按租约与完成退出 |
| `Core/src/main/java/BarriEww/Core/Rendering/Optimization/FramePlanCacheKey.java` | `FramePlanCacheKey` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化；命中/关闭均须等价，缓存/线程owner按租约与完成退出 |
| `Core/src/main/java/BarriEww/Core/Rendering/Optimization/FramePlanCacheLease.java` | `FramePlanCacheLease` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化；命中/关闭均须等价，缓存/线程owner按租约与完成退出 |
| `Core/src/main/java/BarriEww/Core/Rendering/Optimization/FramePlanTemplate.java` | `FramePlanTemplate` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化；命中/关闭均须等价，缓存/线程owner按租约与完成退出 |
| `Core/src/main/java/BarriEww/Core/Rendering/Optimization/MemoryAliasAssignment.java` | `MemoryAliasAssignment` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化；命中/关闭均须等价，缓存/线程owner按租约与完成退出 |
| `Core/src/main/java/BarriEww/Core/Rendering/Optimization/MemoryAliasPlanner.java` | `MemoryAliasPlanner` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化；命中/关闭均须等价，缓存/线程owner按租约与完成退出 |
| `Core/src/main/java/BarriEww/Core/Rendering/Optimization/OptimizationMetrics.java` | `OptimizationMetrics` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化；命中/关闭均须等价，缓存/线程owner按租约与完成退出 |
| `Core/src/main/java/BarriEww/Core/Rendering/Optimization/ParallelPreparationScheduler.java` | `ParallelPreparationScheduler` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化；命中/关闭均须等价，缓存/线程owner按租约与完成退出 |
| `Core/src/main/java/BarriEww/Core/Rendering/Optimization/SpecializedExecutionKernel.java` | `SpecializedExecutionKernel` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化；命中/关闭均须等价，缓存/线程owner按租约与完成退出 |
| `Core/src/main/java/BarriEww/Core/Rendering/RayTracing/AccelerationGeometry.java` | `AccelerationGeometry` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Core/src/main/java/BarriEww/Core/Rendering/RayTracing/AccelerationStructurePassHelper.java` | `AccelerationStructurePassHelper` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Core/src/main/java/BarriEww/Core/Rendering/RayTracing/RayTracingDeviceCapabilities.java` | `RayTracingDeviceCapabilities` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Core/src/main/java/BarriEww/Core/Rendering/RayTracing/RayTracingDrawer.java` | `RayTracingDrawer` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Core/src/main/java/BarriEww/Core/Rendering/RayTracing/RayTracingDrawerConfiguration.java` | `RayTracingDrawerConfiguration` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Core/src/main/java/BarriEww/Core/Rendering/RayTracing/RayTracingInstance.java` | `RayTracingInstance` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Core/src/main/java/BarriEww/Core/Rendering/RayTracing/RayTracingInstanceUploadPayload.java` | `RayTracingInstanceUploadPayload` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Core/src/main/java/BarriEww/Core/Rendering/RayTracing/RayTracingInstanceWriter.java` | `RayTracingInstanceWriter` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Core/src/main/java/BarriEww/Core/Rendering/RayTracing/RayTracingMaterialSelection.java` | `RayTracingMaterialSelection` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Core/src/main/java/BarriEww/Core/Rendering/RayTracing/RayTracingPassHelper.java` | `RayTracingPassHelper` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Core/src/main/java/BarriEww/Core/Rendering/RayTracing/RayTracingPipelineDescription.java` | `RayTracingPipelineDescription` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Core/src/main/java/BarriEww/Core/Rendering/RayTracing/RayTracingRequestWriter.java` | `RayTracingRequestWriter` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Core/src/main/java/BarriEww/Core/Rendering/RayTracing/RayTracingSceneSnapshot.java` | `RayTracingSceneSnapshot` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Core/src/main/java/BarriEww/Core/Rendering/RayTracing/RayTracingShaderGroup.java` | `RayTracingShaderGroup` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Core/src/main/java/BarriEww/Core/Rendering/RayTracing/ShaderBindingTableDescription.java` | `ShaderBindingTableDescription` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Core/src/main/java/BarriEww/Core/Rendering/RayTracing/ShaderBindingTableUploadPayload.java` | `ShaderBindingTableUploadPayload` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/AccelerationStructureDescription.java` | `AccelerationStructureDescription` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3的ResourceDescription同包实现；仅逻辑规格，实际AS大小由Native查询 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/RawUploadPayload.java` | `RawUploadPayload` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 逻辑资源/需求/只读解析值；完整代际与执行身份校验 |
| `Core/src/main/java/BarriEww/Core/Rendering/Resources/UploadPayload.java` | `UploadPayload` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 逻辑资源/需求/只读解析值；完整代际与执行身份校验 |
| `Native/include/BarriEww/Rendering/Bindings/AccelerationStructureBindingView.hpp` | `AccelerationStructureBindingView（header-only）` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 绑定/Pipeline描述或租约；已发布集合不原位改，物理引用按真实使用退休 |
| `Native/include/BarriEww/Rendering/Optimization/BindlessDescriptorTable.hpp`<br>`Native/src/Rendering/Optimization/BindlessDescriptorTable.cpp` | `BindlessDescriptorTable` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选descriptor索引表；旧GPU可达槽完成前不覆写 |
| `Native/include/BarriEww/Rendering/Optimization/BindlessSlotLease.hpp` | `BindlessSlotLease（header-only）` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化；命中/关闭均须等价，缓存/线程owner按租约与完成退出 |
| `Native/include/BarriEww/Rendering/Optimization/CacheMissReason.hpp` | `CacheMissReason（header-only）` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化；命中/关闭均须等价，缓存/线程owner按租约与完成退出 |
| `Native/include/BarriEww/Rendering/Optimization/CommandLease.hpp` | `CommandLease（header-only）` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化；命中/关闭均须等价，缓存/线程owner按租约与完成退出 |
| `Native/include/BarriEww/Rendering/Optimization/LocalCommandCache.hpp`<br>`Native/src/Rendering/Optimization/LocalCommandCache.cpp` | `LocalCommandCache` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 局部executor命令缓存；捕获lease和pending token结束才退休 |
| `Native/include/BarriEww/Rendering/Optimization/LocalCommandCacheEntry.hpp` | `LocalCommandCacheEntry（header-only）` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化；命中/关闭均须等价，缓存/线程owner按租约与完成退出 |
| `Native/include/BarriEww/Rendering/Optimization/LocalCommandCacheKey.hpp` | `LocalCommandCacheKey（header-only）` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化；命中/关闭均须等价，缓存/线程owner按租约与完成退出 |
| `Native/include/BarriEww/Rendering/Optimization/MemoryAliasAllocator.hpp`<br>`Native/src/Rendering/Optimization/MemoryAliasAllocator.cpp` | `MemoryAliasAllocator` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选物理memory group owner；所有成员使用结束才free |
| `Native/include/BarriEww/Rendering/RayTracing/AccelerationGeometry.hpp` | `AccelerationGeometry（header-only）` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Native/include/BarriEww/Rendering/RayTracing/AccelerationStructureBacking.hpp`<br>`Native/src/Rendering/RayTracing/AccelerationStructureBacking.cpp` | `AccelerationStructureBacking` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选Native加速结构owner；先销毁结构再释放storage lease |
| `Native/include/BarriEww/Rendering/RayTracing/AccelerationStructureBuildPlan.hpp` | `AccelerationStructureBuildPlan（header-only）` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Native/include/BarriEww/Rendering/RayTracing/AccelerationStructureBuilder.hpp`<br>`Native/src/Rendering/RayTracing/AccelerationStructureBuilder.cpp` | `AccelerationStructureBuilder` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Native/include/BarriEww/Rendering/RayTracing/BuildRequirements.hpp` | `BuildRequirements（header-only）` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Native/include/BarriEww/Rendering/RayTracing/RayTracingCommandRecorder.hpp`<br>`Native/src/Rendering/RayTracing/RayTracingCommandRecorder.cpp` | `RayTracingCommandRecorder` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Native/include/BarriEww/Rendering/RayTracing/RayTracingDeviceCapabilities.hpp` | `RayTracingDeviceCapabilities（header-only）` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Native/include/BarriEww/Rendering/RayTracing/RayTracingInstance.hpp` | `RayTracingInstance（header-only）` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Native/include/BarriEww/Rendering/RayTracing/RayTracingPipelineBacking.hpp`<br>`Native/src/Rendering/RayTracing/RayTracingPipelineBacking.cpp` | `RayTracingPipelineBacking` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Native/include/BarriEww/Rendering/RayTracing/RayTracingPipelineCache.hpp`<br>`Native/src/Rendering/RayTracing/RayTracingPipelineCache.cpp` | `RayTracingPipelineCache` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Native/include/BarriEww/Rendering/RayTracing/RayTracingPipelineDescription.hpp` | `RayTracingPipelineDescription（header-only）` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Native/include/BarriEww/Rendering/RayTracing/RayTracingRequestDecoder.hpp`<br>`Native/src/Rendering/RayTracing/RayTracingRequestDecoder.cpp` | `RayTracingRequestDecoder` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Native/include/BarriEww/Rendering/RayTracing/RayTracingShaderGroup.hpp` | `RayTracingShaderGroup（header-only）` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Native/include/BarriEww/Rendering/RayTracing/ShaderBindingTableBuilder.hpp`<br>`Native/src/Rendering/RayTracing/ShaderBindingTableBuilder.cpp` | `ShaderBindingTableBuilder` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Native/include/BarriEww/Rendering/RayTracing/ShaderBindingTableDescription.hpp` | `ShaderBindingTableDescription（header-only）` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Native/include/BarriEww/Rendering/RayTracing/ShaderBindingTablePlan.hpp`<br>`Native/src/Rendering/RayTracing/ShaderBindingTablePlan.cpp` | `ShaderBindingTablePlan` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |
| `Native/include/BarriEww/Rendering/Resources/AccelerationStructureDescription.hpp` | `AccelerationStructureDescription（header-only）` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选0.3光追值/计划/执行；能力、producer和完整GPU租约验证 |

### 1.14 [14 权威设计](../CodeDesign/14EditorAndDiagnostics.md)

| 完整计划路径 | 生产类型 / 源码单元 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/main/java/BarriEww/Core/Rendering/Diagnostics/BoundedDiagnosticBuffer.java` | `BoundedDiagnosticBuffer` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有界诊断/计时复制值；不持GPU对象，真实提交完成后发布GPU数据 |
| `Core/src/main/java/BarriEww/Core/Rendering/Diagnostics/DependencyInspection.java` | `DependencyInspection` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有界诊断/计时复制值；不持GPU对象，真实提交完成后发布GPU数据 |
| `Core/src/main/java/BarriEww/Core/Rendering/Diagnostics/FrameInspectionWriter.java` | `FrameInspectionWriter` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有界诊断/计时复制值；不持GPU对象，真实提交完成后发布GPU数据 |
| `Core/src/main/java/BarriEww/Core/Rendering/Diagnostics/FrameTimingSnapshot.java` | `FrameTimingSnapshot` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有界诊断/计时复制值；不持GPU对象，真实提交完成后发布GPU数据 |
| `Core/src/main/java/BarriEww/Core/Rendering/Diagnostics/GraphInspectionSnapshot.java` | `GraphInspectionSnapshot` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 只复制轻量诊断值；不持FrameResourceView或Material租约 |
| `Core/src/main/java/BarriEww/Core/Rendering/Diagnostics/PassInspection.java` | `PassInspection` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有界诊断/计时复制值；不持GPU对象，真实提交完成后发布GPU数据 |
| `Core/src/main/java/BarriEww/Core/Rendering/Diagnostics/RenderingDiagnosticEvent.java` | `RenderingDiagnosticEvent` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有界诊断/计时复制值；不持GPU对象，真实提交完成后发布GPU数据 |
| `Core/src/main/java/BarriEww/Core/Rendering/Diagnostics/RenderingDiagnosticKind.java` | `RenderingDiagnosticKind` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有界诊断/计时复制值；不持GPU对象，真实提交完成后发布GPU数据 |
| `Core/src/main/java/BarriEww/Core/Rendering/Diagnostics/RenderingDiagnosticSink.java` | `RenderingDiagnosticSink` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有界诊断/计时复制值；不持GPU对象，真实提交完成后发布GPU数据 |
| `Core/src/main/java/BarriEww/Core/Rendering/Diagnostics/RenderingReplayManifest.java` | `RenderingReplayManifest` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有界诊断/计时复制值；不持GPU对象，真实提交完成后发布GPU数据 |
| `Core/src/main/java/BarriEww/Core/Rendering/Diagnostics/ResourceInspection.java` | `ResourceInspection` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有界诊断/计时复制值；不持GPU对象，真实提交完成后发布GPU数据 |
| `Core/src/main/java/BarriEww/Core/Rendering/Diagnostics/RetirementInspection.java` | `RetirementInspection` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有界诊断/计时复制值；不持GPU对象，真实提交完成后发布GPU数据 |
| `Core/src/main/java/BarriEww/Core/Rendering/Diagnostics/SubmissionInspection.java` | `SubmissionInspection` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有界诊断/计时复制值；不持GPU对象，真实提交完成后发布GPU数据 |
| `Core/src/main/java/BarriEww/Core/Rendering/Extensions/ConfigurationProperty.java` | `ConfigurationProperty` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 受信任扩展/纯数据配置；精确schema及实现revision，不反序列化任意代码 |
| `Core/src/main/java/BarriEww/Core/Rendering/Extensions/ConfigurationValueKind.java` | `ConfigurationValueKind` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 受信任扩展/纯数据配置；精确schema及实现revision，不反序列化任意代码 |
| `Core/src/main/java/BarriEww/Core/Rendering/Extensions/ExtensionCatalog.java` | `ExtensionCatalog` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 受信任扩展/纯数据配置；精确schema及实现revision，不反序列化任意代码 |
| `Core/src/main/java/BarriEww/Core/Rendering/Extensions/ExtensionThreadModel.java` | `ExtensionThreadModel` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 受信任扩展/纯数据配置；精确schema及实现revision，不反序列化任意代码 |
| `Core/src/main/java/BarriEww/Core/Rendering/Extensions/ExtensionTypeMetadata.java` | `ExtensionTypeMetadata` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 受信任扩展/纯数据配置；精确schema及实现revision，不反序列化任意代码 |
| `Core/src/main/java/BarriEww/Core/Rendering/Extensions/GraphDefinitionLoader.java` | `GraphDefinitionLoader` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 受控metadata加载和ID映射；未来执行边界发布新定义 |
| `Core/src/main/java/BarriEww/Core/Rendering/Extensions/GraphDocument.java` | `GraphDocument` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 纯数据持久文档；文档key不等于runtime身份 |
| `Core/src/main/java/BarriEww/Core/Rendering/Extensions/GraphDocumentMigrator.java` | `GraphDocumentMigrator` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 受信任扩展/纯数据配置；精确schema及实现revision，不反序列化任意代码 |
| `Core/src/main/java/BarriEww/Core/Rendering/Extensions/GraphDocumentReader.java` | `GraphDocumentReader` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 受信任扩展/纯数据配置；精确schema及实现revision，不反序列化任意代码 |
| `Core/src/main/java/BarriEww/Core/Rendering/Extensions/GraphDocumentWriter.java` | `GraphDocumentWriter` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 受信任扩展/纯数据配置；精确schema及实现revision，不反序列化任意代码 |
| `Core/src/main/java/BarriEww/Core/Rendering/Parameters/ParameterEvaluationContext.java` | `ParameterEvaluationContext` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有限数值表达式/程序；加载期验证，每执行独立scratch，无资源副作用 |
| `Core/src/main/java/BarriEww/Core/Rendering/Parameters/ParameterExpression.java` | `ParameterExpression` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有限数值表达式/程序；加载期验证，每执行独立scratch，无资源副作用 |
| `Core/src/main/java/BarriEww/Core/Rendering/Parameters/ParameterExpressionKind.java` | `ParameterExpressionKind` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有限数值表达式/程序；加载期验证，每执行独立scratch，无资源副作用 |
| `Core/src/main/java/BarriEww/Core/Rendering/Parameters/ParameterInstruction.java` | `ParameterInstruction` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有限数值表达式/程序；加载期验证，每执行独立scratch，无资源副作用 |
| `Core/src/main/java/BarriEww/Core/Rendering/Parameters/ParameterProgram.java` | `ParameterProgram` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有限数值表达式/程序；加载期验证，每执行独立scratch，无资源副作用 |
| `Core/src/main/java/BarriEww/Core/Rendering/Parameters/ParameterProgramCompiler.java` | `ParameterProgramCompiler` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有限数值表达式/程序；加载期验证，每执行独立scratch，无资源副作用 |
| `Core/src/main/java/BarriEww/Core/Rendering/Parameters/ParameterProgramEvaluator.java` | `ParameterProgramEvaluator` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 无共享scratch的有限数值解释器；候选参数成功后发布 |
| `Core/src/main/java/BarriEww/Core/Rendering/Parameters/ParameterProgramLimits.java` | `ParameterProgramLimits` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有限数值表达式/程序；加载期验证，每执行独立scratch，无资源副作用 |
| `Core/src/main/java/BarriEww/Core/Rendering/Parameters/ParameterValueType.java` | `ParameterValueType` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有限数值表达式/程序；加载期验证，每执行独立scratch，无资源副作用 |
| `Editor/src/Main/DocumentFileService.ts` | `DocumentFileService` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor文档/界面生命周期；纯数据桥接，无Native资源分配权 |
| `Editor/src/Main/EditorApplication.ts` | `EditorApplication` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor文档/界面生命周期；纯数据桥接，无Native资源分配权 |
| `Editor/src/Main/Main.ts` | `Main` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor文档/界面生命周期；纯数据桥接，无Native资源分配权 |
| `Editor/src/Main/Preload.ts` | `Preload` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor文档/界面生命周期；纯数据桥接，无Native资源分配权 |
| `Editor/src/Renderer/DiagnosticsPanel.ts` | `DiagnosticsPanel` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor文档/界面生命周期；纯数据桥接，无Native资源分配权 |
| `Editor/src/Renderer/EditorCommand.ts` | `EditorCommand` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor文档/界面生命周期；纯数据桥接，无Native资源分配权 |
| `Editor/src/Renderer/EditorStore.ts` | `EditorStore` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor文档/界面生命周期；纯数据桥接，无Native资源分配权 |
| `Editor/src/Renderer/GraphCanvas.ts` | `GraphCanvas` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor文档/界面生命周期；纯数据桥接，无Native资源分配权 |
| `Editor/src/Renderer/GraphLayout.ts` | `GraphLayout` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor文档/界面生命周期；纯数据桥接，无Native资源分配权 |
| `Editor/src/Renderer/InspectorDocument.ts` | `InspectorDocument` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor文档/界面生命周期；纯数据桥接，无Native资源分配权 |
| `Editor/src/Renderer/Main.ts` | `Main` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor文档/界面生命周期；纯数据桥接，无Native资源分配权 |
| `Editor/src/Renderer/NodeRectangle.ts` | `NodeRectangle` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor文档/界面生命周期；纯数据桥接，无Native资源分配权 |
| `Editor/src/Renderer/PropertyPanel.ts` | `PropertyPanel` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor文档/界面生命周期；纯数据桥接，无Native资源分配权 |
| `Editor/src/Renderer/ResourceAccessPanel.ts` | `ResourceAccessPanel` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor文档/界面生命周期；纯数据桥接，无Native资源分配权 |
| `Editor/src/Shared/EditorBridge.ts` | `EditorBridge` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor文档/界面生命周期；纯数据桥接，无Native资源分配权 |
| `Editor/src/Shared/ExtensionMetadata.ts` | `ExtensionMetadata` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor文档/界面生命周期；纯数据桥接，无Native资源分配权 |
| `Editor/src/Shared/GraphDocument.ts` | `GraphDocument` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor文档/界面生命周期；纯数据桥接，无Native资源分配权 |
| `Native/include/BarriEww/Rendering/Diagnostics/DiagnosticEvent.hpp` | `DiagnosticEvent（header-only）` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有界诊断/计时复制值；不持GPU对象，真实提交完成后发布GPU数据 |
| `Native/include/BarriEww/Rendering/Diagnostics/DiagnosticRingBuffer.hpp`<br>`Native/src/Rendering/Diagnostics/DiagnosticRingBuffer.cpp` | `DiagnosticRingBuffer` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有界诊断/计时复制值；不持GPU对象，真实提交完成后发布GPU数据 |
| `Native/include/BarriEww/Rendering/Diagnostics/FrameTimingAccumulator.hpp`<br>`Native/src/Rendering/Diagnostics/FrameTimingAccumulator.cpp` | `FrameTimingAccumulator` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有界诊断/计时复制值；不持GPU对象，真实提交完成后发布GPU数据 |
| `Native/include/BarriEww/Rendering/Diagnostics/GraphicsProcessorTimingCollector.hpp`<br>`Native/src/Rendering/Diagnostics/GraphicsProcessorTimingCollector.cpp` | `GraphicsProcessorTimingCollector` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有界诊断/计时复制值；不持GPU对象，真实提交完成后发布GPU数据 |
| `Native/include/BarriEww/Rendering/Diagnostics/GraphicsProcessorTimingRange.hpp` | `GraphicsProcessorTimingRange（header-only）` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有界诊断/计时复制值；不持GPU对象，真实提交完成后发布GPU数据 |
| `Native/include/BarriEww/Rendering/Diagnostics/WorkerDiagnosticBuffer.hpp`<br>`Native/src/Rendering/Diagnostics/WorkerDiagnosticBuffer.cpp` | `WorkerDiagnosticBuffer` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 有界诊断/计时复制值；不持GPU对象，真实提交完成后发布GPU数据 |

### 1.15 [15 权威设计](../CodeDesign/15BuildMigrationAndTests.md)

| 完整计划路径 | 生产类型 / 源码单元 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/demo/java/BarriEww/Core/Demo/DynamicWorldDemo.java` | `DynamicWorldDemo` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 可见动态场景演示；持有graph/assets/scene/runtime并按依赖逆序关闭 |

### 1.16 [16 权威设计](../CodeDesign/16MinecraftSceneExtraction.md)

| 完整计划路径 | 生产类型 / 源码单元 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Mod/src/main/java/BarriEww/Mod/MinecraftSceneExtractor.java` | `MinecraftSceneExtractor` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft26.2捕获事务；CPU快照/生成资产/覆盖验收，无设备分配权 |
| `Mod/src/main/java/BarriEww/Mod/Mixin/ClientLevelMixin.java` | `ClientLevelMixin` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主钩子/只读桥；仅在既定线程同步捕获，外部目标拼写保留 |
| `Mod/src/main/java/BarriEww/Mod/Mixin/CompiledSectionMeshMixin.java` | `CompiledSectionMeshMixin` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主钩子/只读桥；仅在既定线程同步捕获，外部目标拼写保留 |
| `Mod/src/main/java/BarriEww/Mod/Mixin/DynamicTextureMixin.java` | `DynamicTextureMixin` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主钩子/只读桥；仅在既定线程同步捕获，外部目标拼写保留 |
| `Mod/src/main/java/BarriEww/Mod/Mixin/LevelExtractorAccessor.java` | `LevelExtractorAccessor` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主钩子/只读桥；仅在既定线程同步捕获，外部目标拼写保留 |
| `Mod/src/main/java/BarriEww/Mod/Mixin/ReloadableTextureMixin.java` | `ReloadableTextureMixin` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主钩子/只读桥；仅在既定线程同步捕获，外部目标拼写保留 |
| `Mod/src/main/java/BarriEww/Mod/Mixin/RenderSectionMixin.java` | `RenderSectionMixin` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主钩子/只读桥；仅在既定线程同步捕获，外部目标拼写保留 |
| `Mod/src/main/java/BarriEww/Mod/Mixin/RenderSetupAccessor.java` | `RenderSetupAccessor` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主钩子/只读桥；仅在既定线程同步捕获，外部目标拼写保留 |
| `Mod/src/main/java/BarriEww/Mod/Mixin/RenderTypeAccessor.java` | `RenderTypeAccessor` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主钩子/只读桥；仅在既定线程同步捕获，外部目标拼写保留 |
| `Mod/src/main/java/BarriEww/Mod/Mixin/SectionCompileTaskMixin.java` | `SectionCompileTaskMixin` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主钩子/只读桥；仅在既定线程同步捕获，外部目标拼写保留 |
| `Mod/src/main/java/BarriEww/Mod/Mixin/SectionCompilerResultsMixin.java` | `SectionCompilerResultsMixin` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主钩子/只读桥；仅在既定线程同步捕获，外部目标拼写保留 |
| `Mod/src/main/java/BarriEww/Mod/Mixin/SpriteAnimationAccessor.java` | `SpriteAnimationAccessor` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主钩子/只读桥；仅在既定线程同步捕获，外部目标拼写保留 |
| `Mod/src/main/java/BarriEww/Mod/Mixin/SpriteContentsAccessor.java` | `SpriteContentsAccessor` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主钩子/只读桥；仅在既定线程同步捕获，外部目标拼写保留 |
| `Mod/src/main/java/BarriEww/Mod/Mixin/TextureAtlasMixin.java` | `TextureAtlasMixin` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主钩子/只读桥；仅在既定线程同步捕获，外部目标拼写保留 |
| `Mod/src/main/java/BarriEww/Mod/Mixin/TextureBindingAccessor.java` | `TextureBindingAccessor` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主钩子/只读桥；仅在既定线程同步捕获，外部目标拼写保留 |
| `Mod/src/main/java/BarriEww/Mod/Mixin/TextureManagerMixin.java` | `TextureManagerMixin` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主钩子/只读桥；仅在既定线程同步捕获，外部目标拼写保留 |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftCapturedDraw.java` | `MinecraftCapturedDraw` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftCapturedMeshLayer.java` | `MinecraftCapturedMeshLayer` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftCapturedSectionGeometry.java` | `MinecraftCapturedSectionGeometry` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftDynamicLightCandidate.java` | `MinecraftDynamicLightCandidate` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftDynamicLightProvider.java` | `MinecraftDynamicLightProvider` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftFeatureKind.java` | `MinecraftFeatureKind` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftGeneratedAssetPublisher.java` | `MinecraftGeneratedAssetPublisher` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftGeometryCollector.java` | `MinecraftGeometryCollector` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftGeometryConverter.java` | `MinecraftGeometryConverter` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftLightExtractor.java` | `MinecraftLightExtractor` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftLightingMode.java` | `MinecraftLightingMode` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftLightmapGenerator.java` | `MinecraftLightmapGenerator` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftLightmapSnapshot.java` | `MinecraftLightmapSnapshot` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftMaterialKey.java` | `MinecraftMaterialKey` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftMaterialMapper.java` | `MinecraftMaterialMapper` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftMotionEntry.java` | `MinecraftMotionEntry` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftMotionHistory.java` | `MinecraftMotionHistory` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftObjectCategory.java` | `MinecraftObjectCategory` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftObjectIdentityRegistry.java` | `MinecraftObjectIdentityRegistry` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftObjectKey.java` | `MinecraftObjectKey` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftOrderedGeometryCollector.java` | `MinecraftOrderedGeometryCollector` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftSceneCoverage.java` | `MinecraftSceneCoverage` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftSceneExtractionConfiguration.java` | `MinecraftSceneExtractionConfiguration` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftSceneExtractionOutcome.java` | `MinecraftSceneExtractionOutcome` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftSectionBuildTicket.java` | `MinecraftSectionBuildTicket` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftSectionGeometryRegistry.java` | `MinecraftSectionGeometryRegistry` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftSectionKey.java` | `MinecraftSectionKey` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftSectionPublication.java` | `MinecraftSectionPublication` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftSpriteFrame.java` | `MinecraftSpriteFrame` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftSpriteSnapshot.java` | `MinecraftSpriteSnapshot` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftTextureCaptureRegistry.java` | `MinecraftTextureCaptureRegistry` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftTextureSnapshot.java` | `MinecraftTextureSnapshot` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftVertexAttribute.java` | `MinecraftVertexAttribute` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftVertexConsumer.java` | `MinecraftVertexConsumer` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/MinecraftVertexLayout.java` | `MinecraftVertexLayout` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/SectionCompilationCapture.java` | `SectionCompilationCapture` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |
| `Mod/src/main/java/BarriEww/Mod/Scene/SectionMeshCapture.java` | `SectionMeshCapture` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | Minecraft场景/宿主适配；CPU自有副本、代际检查，禁止借宿主指针给Worker |

## 2. 测试与检查工具

### 2.00 [00 权威设计](../CodeDesign/00Foundation.md)

| 完整计划路径 | 类型 / 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/test/java/BarriEww/Core/Rendering/Foundation/AccessModeTests.java` | `AccessModeTests` | [00](../CodeDesign/00Foundation.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Core/src/test/java/BarriEww/Core/Rendering/Foundation/CancellationTokenTests.java` | `CancellationTokenTests` | [00](../CodeDesign/00Foundation.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Core/src/test/java/BarriEww/Core/Rendering/Foundation/CheckedArithmeticTests.java` | `CheckedArithmeticTests` | [00](../CodeDesign/00Foundation.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Core/src/test/java/BarriEww/Core/Rendering/Foundation/CompletionTokenTests.java` | `CompletionTokenTests` | [00](../CodeDesign/00Foundation.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Core/src/test/java/BarriEww/Core/Rendering/Foundation/DeviceCapabilitiesTests.java` | `DeviceCapabilitiesTests` | [00](../CodeDesign/00Foundation.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Core/src/test/java/BarriEww/Core/Rendering/Foundation/ExecutionIdentityTests.java` | `ExecutionIdentityTests` | [00](../CodeDesign/00Foundation.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Core/src/test/java/BarriEww/Core/Rendering/Foundation/FormatCapabilitiesTests.java` | `FormatCapabilitiesTests` | [00](../CodeDesign/00Foundation.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Core/src/test/java/BarriEww/Core/Rendering/Foundation/RenderingErrorCodeTests.java` | `RenderingErrorCodeTests` | [00](../CodeDesign/00Foundation.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Core/src/test/java/BarriEww/Core/Rendering/Foundation/RenderingFailureTests.java` | `RenderingFailureTests` | [00](../CodeDesign/00Foundation.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Core/src/test/java/BarriEww/Core/Rendering/Foundation/RenderingLimitsTests.java` | `RenderingLimitsTests` | [00](../CodeDesign/00Foundation.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Core/src/test/java/BarriEww/Core/Rendering/Foundation/RenderingOperationExceptionTests.java` | `RenderingOperationExceptionTests` | [00](../CodeDesign/00Foundation.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Core/src/test/java/BarriEww/Core/Rendering/Foundation/ResourceHandleTests.java` | `ResourceHandleTests` | [00](../CodeDesign/00Foundation.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Core/src/test/java/BarriEww/Core/Rendering/Foundation/ResourceKindTests.java` | `ResourceKindTests` | [00](../CodeDesign/00Foundation.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Native/tests/Rendering/FoundationTests.cpp` | `FoundationTests` | [00](../CodeDesign/00Foundation.md) | 跨平台纯值/边界测试；不需Vulkan设备 |

### 2.01 [01 权威设计](../CodeDesign/01GraphModel.md)

| 完整计划路径 | 类型 / 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/test/java/BarriEww/Core/Rendering/Foundation/ResourceRangeTests.java` | `ResourceRangeTests` | [01](../CodeDesign/01GraphModel.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Graph/AttachmentConfigurationTests.java` | `AttachmentConfigurationTests` | [01](../CodeDesign/01GraphModel.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Graph/FrozenGraphTests.java` | `FrozenGraphTests` | [01](../CodeDesign/01GraphModel.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Graph/GraphDefinitionTests.java` | `GraphDefinitionTests` | [01](../CodeDesign/01GraphModel.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Graph/GraphIdentityAllocatorTests.java` | `GraphIdentityAllocatorTests` | [01](../CodeDesign/01GraphModel.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Graph/GraphPreparationTransactionTests.java` | `GraphPreparationTransactionTests` | [01](../CodeDesign/01GraphModel.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Graph/PreparedRenderingScopeTests.java` | `PreparedRenderingScopeTests` | [01](../CodeDesign/01GraphModel.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Graph/RenderingDescriptionEditorTests.java` | `RenderingDescriptionEditorTests` | [01](../CodeDesign/01GraphModel.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Graph/ResourceNodeTests.java` | `ResourceNodeTests` | [01](../CodeDesign/01GraphModel.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Graph/ResourceReferenceTests.java` | `ResourceReferenceTests` | [01](../CodeDesign/01GraphModel.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |

### 2.02 [02 权威设计](../CodeDesign/02GraphCompiler.md)

| 完整计划路径 | 类型 / 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/test/java/BarriEww/Core/Rendering/Graph/DeterministicSchedulingTests.java` | `DeterministicSchedulingTests` | [02](../CodeDesign/02GraphCompiler.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Graph/FramePlanAccessTests.java` | `FramePlanAccessTests` | [02](../CodeDesign/02GraphCompiler.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Graph/LiveDependencyRebuildTests.java` | `LiveDependencyRebuildTests` | [02](../CodeDesign/02GraphCompiler.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Graph/PassCullingTests.java` | `PassCullingTests` | [02](../CodeDesign/02GraphCompiler.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Graph/RenderGraphCompilerTests.java` | `RenderGraphCompilerTests` | [02](../CodeDesign/02GraphCompiler.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Graph/ResourceAccessNormalizationTests.java` | `ResourceAccessNormalizationTests` | [02](../CodeDesign/02GraphCompiler.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Graph/ResourcePartitionTests.java` | `ResourcePartitionTests` | [02](../CodeDesign/02GraphCompiler.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Graph/SynchronizationPlanTests.java` | `SynchronizationPlanTests` | [02](../CodeDesign/02GraphCompiler.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Graph/ValueDependencyTests.java` | `ValueDependencyTests` | [02](../CodeDesign/02GraphCompiler.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |

### 2.03 [03 权威设计](../CodeDesign/03FrameOrchestration.md)

| 完整计划路径 | 类型 / 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/test/java/BarriEww/Core/Rendering/Execution/FrameCancellationTests.java` | `FrameCancellationTests` | [03](../CodeDesign/03FrameOrchestration.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Execution/FrameContextTests.java` | `FrameContextTests` | [03](../CodeDesign/03FrameOrchestration.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Execution/FrameCoordinatorTests.java` | `FrameCoordinatorTests` | [03](../CodeDesign/03FrameOrchestration.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Execution/FrameDeviceLossTests.java` | `FrameDeviceLossTests` | [03](../CodeDesign/03FrameOrchestration.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Execution/FramePublicationFailureTests.java` | `FramePublicationFailureTests` | [03](../CodeDesign/03FrameOrchestration.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Execution/FrameReceiptTests.java` | `FrameReceiptTests` | [03](../CodeDesign/03FrameOrchestration.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Execution/FrameReservationTests.java` | `FrameReservationTests` | [03](../CodeDesign/03FrameOrchestration.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Execution/FrameSubmissionGateTests.java` | `FrameSubmissionGateTests` | [03](../CodeDesign/03FrameOrchestration.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Execution/GraphResourceRetirementTests.java` | `GraphResourceRetirementTests` | [03](../CodeDesign/03FrameOrchestration.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Execution/LogicalOwnerReleaseTests.java` | `LogicalOwnerReleaseTests` | [03](../CodeDesign/03FrameOrchestration.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Execution/PreparationOrderingTests.java` | `PreparationOrderingTests` | [03](../CodeDesign/03FrameOrchestration.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Extensions/PassExecutionHelperRegistryTests.java` | `PassExecutionHelperRegistryTests` | [03](../CodeDesign/03FrameOrchestration.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |

### 2.04 [04 权威设计](../CodeDesign/04LogicalResources.md)

| 完整计划路径 | 类型 / 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/test/java/BarriEww/Core/Rendering/Resources/FrameResourceViewTests.java` | `FrameResourceViewTests` | [04](../CodeDesign/04LogicalResources.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Resources/LogicalResourceRegistryTests.java` | `LogicalResourceRegistryTests` | [04](../CodeDesign/04LogicalResources.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Resources/LogicalResourceSnapshotTests.java` | `LogicalResourceSnapshotTests` | [04](../CodeDesign/04LogicalResources.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Resources/ResourceDescriptionTests.java` | `ResourceDescriptionTests` | [04](../CodeDesign/04LogicalResources.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Resources/ResourceRequestBatchTests.java` | `ResourceRequestBatchTests` | [04](../CodeDesign/04LogicalResources.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |

### 2.05 [05 权威设计](../CodeDesign/05AssetsMaterials.md)

| 完整计划路径 | 类型 / 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/test/java/BarriEww/Core/Rendering/Assets/AssetDependencyTests.java` | `AssetDependencyTests` | [05](../CodeDesign/05AssetsMaterials.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Assets/AssetManagerTests.java` | `AssetManagerTests` | [05](../CodeDesign/05AssetsMaterials.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Assets/AssetSnapshotTests.java` | `AssetSnapshotTests` | [05](../CodeDesign/05AssetsMaterials.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Materials/MaterialRepresentationTests.java` | `MaterialRepresentationTests` | [05](../CodeDesign/05AssetsMaterials.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Materials/MaterialSelectionTests.java` | `MaterialSelectionTests` | [05](../CodeDesign/05AssetsMaterials.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Materials/MaterialSystemTests.java` | `MaterialSystemTests` | [05](../CodeDesign/05AssetsMaterials.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |

### 2.06 [06 权威设计](../CodeDesign/06PersistentHistory.md)

| 完整计划路径 | 类型 / 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/test/java/BarriEww/Core/Rendering/History/HistoryDependencyCoordinatorTests.java` | `HistoryDependencyCoordinatorTests` | [06](../CodeDesign/06PersistentHistory.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/History/HistoryFailureTests.java` | `HistoryFailureTests` | [06](../CodeDesign/06PersistentHistory.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/History/HistorySubmissionTests.java` | `HistorySubmissionTests` | [06](../CodeDesign/06PersistentHistory.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/History/PersistentResourceManagerTests.java` | `PersistentResourceManagerTests` | [06](../CodeDesign/06PersistentHistory.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |

### 2.07 [07 权威设计](../CodeDesign/07PhysicalResourcesBindings.md)

| 完整计划路径 | 类型 / 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/test/java/BarriEww/Core/Rendering/Bindings/BindingDescriptionTests.java` | `BindingDescriptionTests` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Bindings/PipelineDescriptionTests.java` | `PipelineDescriptionTests` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Native/tests/Rendering/Bindings/BindingContextTests.cpp` | `BindingContextTests` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 真实/受控driver资源、绑定、失败与退休验证 |
| `Native/tests/Rendering/Bindings/BindingLifetimeTests.cpp` | `BindingLifetimeTests` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 真实/受控driver资源、绑定、失败与退休验证 |
| `Native/tests/Rendering/Bindings/PipelineCacheTests.cpp` | `PipelineCacheTests` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 真实/受控driver资源、绑定、失败与退休验证 |
| `Native/tests/Rendering/Resources/ExternalResourceLeaseTests.cpp` | `ExternalResourceLeaseTests` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 真实/受控driver资源、绑定、失败与退休验证 |
| `Native/tests/Rendering/Resources/FrameResourceTableTests.cpp` | `FrameResourceTableTests` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 真实/受控driver资源、绑定、失败与退休验证 |
| `Native/tests/Rendering/Resources/GraphicsResourceManagerTests.cpp` | `GraphicsResourceManagerTests` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 真实/受控driver资源、绑定、失败与退休验证 |
| `Native/tests/Rendering/Resources/PhysicalResourceFailureTests.cpp` | `PhysicalResourceFailureTests` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 真实/受控driver资源、绑定、失败与退休验证 |
| `Native/tests/Rendering/Resources/ResourceStateTrackerTests.cpp` | `ResourceStateTrackerTests` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 真实/受控driver资源、绑定、失败与退休验证 |
| `Native/tests/Rendering/Resources/ResourceUploadTests.cpp` | `ResourceUploadTests` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 真实/受控driver资源、绑定、失败与退休验证 |

### 2.08 [08 权威设计](../CodeDesign/08TaskExecution.md)

| 完整计划路径 | 类型 / 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/test/java/BarriEww/Core/Rendering/Execution/ExecutionProgressTests.java` | `ExecutionProgressTests` | [08](../CodeDesign/08TaskExecution.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Core/src/test/java/BarriEww/Core/Rendering/Execution/RenderTaskBuilderTests.java` | `RenderTaskBuilderTests` | [08](../CodeDesign/08TaskExecution.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Core/src/test/java/BarriEww/Core/Rendering/Execution/SubmissionReceiptTests.java` | `SubmissionReceiptTests` | [08](../CodeDesign/08TaskExecution.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Native/tests/Rendering/Execution/CommandRecordingAdapterTests.cpp` | `CommandRecordingAdapterTests` | [08](../CodeDesign/08TaskExecution.md) | 并行录制、提交receipt、完成及取消故障注入 |
| `Native/tests/Rendering/Execution/CompletionTrackerTests.cpp` | `CompletionTrackerTests` | [08](../CodeDesign/08TaskExecution.md) | 并行录制、提交receipt、完成及取消故障注入 |
| `Native/tests/Rendering/Execution/SubmissionCoordinatorTests.cpp` | `SubmissionCoordinatorTests` | [08](../CodeDesign/08TaskExecution.md) | 并行录制、提交receipt、完成及取消故障注入 |
| `Native/tests/Rendering/Execution/TaskSchedulerTests.cpp` | `TaskSchedulerTests` | [08](../CodeDesign/08TaskExecution.md) | 并行录制、提交receipt、完成及取消故障注入 |
| `Native/tests/Rendering/Execution/WorkerRecordingContextTests.cpp` | `WorkerRecordingContextTests` | [08](../CodeDesign/08TaskExecution.md) | 并行录制、提交receipt、完成及取消故障注入 |

### 2.09 [09 权威设计](../CodeDesign/09ForeignFunctionProtocol.md)

| 完整计划路径 | 类型 / 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/test/java/BarriEww/Core/Interoperability/NativeRenderingReadbackTests.java` | `NativeRenderingReadbackTests` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Core/src/test/java/BarriEww/Core/Interoperability/NativeRenderingRuntimeTests.java` | `NativeRenderingRuntimeTests` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Core/src/test/java/BarriEww/Core/Interoperability/RenderingProtocolGoldenGenerator.java` | `RenderingProtocolGoldenGenerator` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 显式目标目录生成新协议fixture；不覆盖旧BECS/Version1，独立偏移断言验产物 |
| `Core/src/test/java/BarriEww/Core/Interoperability/RenderingProtocolGoldenTests.java` | `RenderingProtocolGoldenTests` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Core/src/test/java/BarriEww/Core/Interoperability/RenderingRequestWriterTests.java` | `RenderingRequestWriterTests` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Core/src/test/java/BarriEww/Core/Interoperability/RenderingResponseReaderTests.java` | `RenderingResponseReaderTests` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Native/tests/Rendering/Interoperability/NativeObjectRegistryTests.cpp` | `NativeObjectRegistryTests` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Native/tests/Rendering/Interoperability/RenderingReadbackTests.cpp` | `RenderingReadbackTests` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Native/tests/Rendering/Interoperability/RenderingRequestDecoderTests.cpp` | `RenderingRequestDecoderTests` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Native/tests/Rendering/Interoperability/RenderingResponseEncoderTests.cpp` | `RenderingResponseEncoderTests` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Native/tests/Rendering/Interoperability/RenderingRuntimeBoundaryTests.cpp` | `RenderingRuntimeBoundaryTests` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Native/tests/Rendering/Interoperability/RenderingRuntimeTests.cpp` | `RenderingRuntimeTests` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |

### 2.10 [10 权威设计](../CodeDesign/10BackendPresentationMod.md)

| 完整计划路径 | 类型 / 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/test/java/BarriEww/Core/Rendering/Execution/PresentationConfigurationTests.java` | `PresentationConfigurationTests` | [10](../CodeDesign/10BackendPresentationMod.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Core/src/test/java/BarriEww/Core/Rendering/Execution/PresentationFrameTokenTests.java` | `PresentationFrameTokenTests` | [10](../CodeDesign/10BackendPresentationMod.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Core/src/test/java/BarriEww/Core/Rendering/Execution/PresentationOutcomeTests.java` | `PresentationOutcomeTests` | [10](../CodeDesign/10BackendPresentationMod.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Mod/src/test/java/BarriEww/Mod/MainRenderTargetGenerationTrackerTests.java` | `MainRenderTargetGenerationTrackerTests` | [10](../CodeDesign/10BackendPresentationMod.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Mod/src/test/java/BarriEww/Mod/MinecraftRenderingBridgeTests.java` | `MinecraftRenderingBridgeTests` | [10](../CodeDesign/10BackendPresentationMod.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Mod/src/test/java/BarriEww/Mod/MinecraftSceneSnapshotAdapterTests.java` | `MinecraftSceneSnapshotAdapterTests` | [10](../CodeDesign/10BackendPresentationMod.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Mod/src/test/java/BarriEww/Mod/Mixin/WorldRenderingTakeoverHookTests.java` | `WorldRenderingTakeoverHookTests` | [10](../CodeDesign/10BackendPresentationMod.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Native/tests/Rendering/Execution/PresentationSemaphoreLifetimeTests.cpp` | `PresentationSemaphoreLifetimeTests` | [10](../CodeDesign/10BackendPresentationMod.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Native/tests/Rendering/Execution/PresentationSessionTests.cpp` | `PresentationSessionTests` | [10](../CodeDesign/10BackendPresentationMod.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Native/tests/Rendering/Execution/WorldOutputPresentationTests.cpp` | `WorldOutputPresentationTests` | [10](../CodeDesign/10BackendPresentationMod.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Native/tests/Rendering/Interoperability/BackendDispatchTableTests.cpp` | `BackendDispatchTableTests` | [10](../CodeDesign/10BackendPresentationMod.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |
| `Native/tests/Rendering/Interoperability/BorrowedDeviceLifetimeTests.cpp` | `BorrowedDeviceLifetimeTests` | [10](../CodeDesign/10BackendPresentationMod.md) | 测试；独立期望、边界与失败注入，fixture在用例结束明确释放 |

### 2.11 [11 权威设计](../CodeDesign/11SceneAndRenderingPasses.md)

| 完整计划路径 | 类型 / 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/test/java/BarriEww/Core/Rendering/Scene/AxisAlignedBoundsTests.java` | `AxisAlignedBoundsTests` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Scene/DrawPacketSorterTests.java` | `DrawPacketSorterTests` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Scene/DrawPacketTests.java` | `DrawPacketTests` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Scene/LightSnapshotTests.java` | `LightSnapshotTests` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Scene/MatrixFourByFourTests.java` | `MatrixFourByFourTests` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Scene/RenderObjectSnapshotTests.java` | `RenderObjectSnapshotTests` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Scene/RenderingGraphConfigurationTests.java` | `RenderingGraphConfigurationTests` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Scene/RenderingScenarioTests.java` | `RenderingScenarioTests` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Scene/SceneSnapshotTests.java` | `SceneSnapshotTests` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Scene/ShadowViewKeyTests.java` | `ShadowViewKeyTests` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Scene/ShadowViewRequestTests.java` | `ShadowViewRequestTests` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Scene/ViewSnapshotTests.java` | `ViewSnapshotTests` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Scene/VisibilitySelectorTests.java` | `VisibilitySelectorTests` | [11](../CodeDesign/11SceneAndRenderingPasses.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |

### 2.13 [13 权威设计](../CodeDesign/13OptimizationsAndRayTracing.md)

| 完整计划路径 | 类型 / 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/test/java/BarriEww/Core/Rendering/Optimization/ExecutionKernelArtifactTests.java` | `ExecutionKernelArtifactTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的结构/预算/租约/关闭等价测试；实现优化时同批交付 |
| `Core/src/test/java/BarriEww/Core/Rendering/Optimization/ExecutionKernelClassLoaderTests.java` | `ExecutionKernelClassLoaderTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的结构/预算/租约/关闭等价测试；实现优化时同批交付 |
| `Core/src/test/java/BarriEww/Core/Rendering/Optimization/ExecutionKernelSpecializerTests.java` | `ExecutionKernelSpecializerTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的结构/预算/租约/关闭等价测试；实现优化时同批交付 |
| `Core/src/test/java/BarriEww/Core/Rendering/Optimization/FrameContextFactoryTests.java` | `FrameContextFactoryTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的结构/预算/租约/关闭等价测试；实现优化时同批交付 |
| `Core/src/test/java/BarriEww/Core/Rendering/Optimization/FramePlanCacheEntryTests.java` | `FramePlanCacheEntryTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的结构/预算/租约/关闭等价测试；实现优化时同批交付 |
| `Core/src/test/java/BarriEww/Core/Rendering/Optimization/FramePlanCacheKeyTests.java` | `FramePlanCacheKeyTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的结构/预算/租约/关闭等价测试；实现优化时同批交付 |
| `Core/src/test/java/BarriEww/Core/Rendering/Optimization/FramePlanCacheLeaseTests.java` | `FramePlanCacheLeaseTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的结构/预算/租约/关闭等价测试；实现优化时同批交付 |
| `Core/src/test/java/BarriEww/Core/Rendering/Optimization/FramePlanCacheTests.java` | `FramePlanCacheTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的结构/预算/租约/关闭等价测试；实现优化时同批交付 |
| `Core/src/test/java/BarriEww/Core/Rendering/Optimization/FramePlanTemplateTests.java` | `FramePlanTemplateTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的结构/预算/租约/关闭等价测试；实现优化时同批交付 |
| `Core/src/test/java/BarriEww/Core/Rendering/Optimization/MemoryAliasAssignmentTests.java` | `MemoryAliasAssignmentTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的结构/预算/租约/关闭等价测试；实现优化时同批交付 |
| `Core/src/test/java/BarriEww/Core/Rendering/Optimization/MemoryAliasPlannerTests.java` | `MemoryAliasPlannerTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的结构/预算/租约/关闭等价测试；实现优化时同批交付 |
| `Core/src/test/java/BarriEww/Core/Rendering/Optimization/OptimizationEquivalenceTests.java` | `OptimizationEquivalenceTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的结构/预算/租约/关闭等价测试；实现优化时同批交付 |
| `Core/src/test/java/BarriEww/Core/Rendering/Optimization/OptimizationMetricsTests.java` | `OptimizationMetricsTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的结构/预算/租约/关闭等价测试；实现优化时同批交付 |
| `Core/src/test/java/BarriEww/Core/Rendering/Optimization/ParallelPreparationSchedulerTests.java` | `ParallelPreparationSchedulerTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的结构/预算/租约/关闭等价测试；实现优化时同批交付 |
| `Core/src/test/java/BarriEww/Core/Rendering/Optimization/SpecializedExecutionKernelTests.java` | `SpecializedExecutionKernelTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的结构/预算/租约/关闭等价测试；实现优化时同批交付 |
| `Native/tests/Rendering/Optimization/BindlessDescriptorTableTests.cpp` | `BindlessDescriptorTableTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的能力/失效/在途租约/退休测试；关闭优化仍正确 |
| `Native/tests/Rendering/Optimization/BindlessSlotLeaseTests.cpp` | `BindlessSlotLeaseTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的能力/失效/在途租约/退休测试；关闭优化仍正确 |
| `Native/tests/Rendering/Optimization/CacheMissReasonTests.cpp` | `CacheMissReasonTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的能力/失效/在途租约/退休测试；关闭优化仍正确 |
| `Native/tests/Rendering/Optimization/CommandLeaseTests.cpp` | `CommandLeaseTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的能力/失效/在途租约/退休测试；关闭优化仍正确 |
| `Native/tests/Rendering/Optimization/LocalCommandCacheEntryTests.cpp` | `LocalCommandCacheEntryTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的能力/失效/在途租约/退休测试；关闭优化仍正确 |
| `Native/tests/Rendering/Optimization/LocalCommandCacheKeyTests.cpp` | `LocalCommandCacheKeyTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的能力/失效/在途租约/退休测试；关闭优化仍正确 |
| `Native/tests/Rendering/Optimization/LocalCommandCacheTests.cpp` | `LocalCommandCacheTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的能力/失效/在途租约/退休测试；关闭优化仍正确 |
| `Native/tests/Rendering/Optimization/MemoryAliasAllocatorTests.cpp` | `MemoryAliasAllocatorTests` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选优化的能力/失效/在途租约/退休测试；关闭优化仍正确 |

### 2.14 [14 权威设计](../CodeDesign/14EditorAndDiagnostics.md)

| 完整计划路径 | 类型 / 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Editor/scripts/VerifyPackagedApplication.mjs` | `VerifyPackagedApplication` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 打包产物自动检查入口；退出前收拢窗口/文件句柄 |
| `Editor/src/Main/Tests/DocumentFileService.test.ts` | `DocumentFileService.test` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor纯数据/状态/文件/IPC边界测试；失败保留原文档和可重试状态 |
| `Editor/src/Main/Tests/EditorBridge.test.ts` | `EditorBridge.test` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor纯数据/状态/文件/IPC边界测试；失败保留原文档和可重试状态 |
| `Editor/src/Renderer/Tests/EditorStore.test.ts` | `EditorStore.test` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor纯数据/状态/文件/IPC边界测试；失败保留原文档和可重试状态 |
| `Editor/src/Renderer/Tests/GraphLayout.test.ts` | `GraphLayout.test` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor纯数据/状态/文件/IPC边界测试；失败保留原文档和可重试状态 |
| `Editor/src/Renderer/Tests/InspectorDocument.test.ts` | `InspectorDocument.test` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor纯数据/状态/文件/IPC边界测试；失败保留原文档和可重试状态 |
| `Editor/src/Renderer/Tests/PropertyPanel.test.ts` | `PropertyPanel.test` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor纯数据/状态/文件/IPC边界测试；失败保留原文档和可重试状态 |
| `Editor/src/Shared/Tests/ExtensionMetadata.test.ts` | `ExtensionMetadata.test` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor纯数据/状态/文件/IPC边界测试；失败保留原文档和可重试状态 |
| `Editor/src/Shared/Tests/GraphDocument.test.ts` | `GraphDocument.test` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor纯数据/状态/文件/IPC边界测试；失败保留原文档和可重试状态 |

### 2.15 [15 权威设计](../CodeDesign/15BuildMigrationAndTests.md)

| 完整计划路径 | 类型 / 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/scripts/VerifyNaming.py` | `VerifyNaming` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 命名/环境验证工具；只读检查，失败非零退出，不修改生产资源 |
| `Core/scripts/VerifyRenderingEnvironment.py` | `VerifyRenderingEnvironment` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 命名/环境验证工具；只读检查，失败非零退出，不修改生产资源 |
| `Core/src/namingCheck/java/BarriEww/Core/Tools/NamingConventionVerifier.java` | `NamingConventionVerifier` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 命名/环境验证工具；只读检查，失败非零退出，不修改生产资源 |
| `Core/src/renderingIntegrationTest/java/BarriEww/Core/Rendering/DynamicFrameIntegrationTests.java` | `DynamicFrameIntegrationTests` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 真实Java→Native动态图集成；按完成/失败/设备隔离关闭owner |
| `Core/src/renderingIntegrationTest/java/BarriEww/Core/Rendering/RenderingFailureIntegrationTests.java` | `RenderingFailureIntegrationTests` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 真实Java→Native动态图集成；按完成/失败/设备隔离关闭owner |
| `Core/src/test/java/BarriEww/Core/Rendering/TestSupport/ControlledFrameRuntimeGateway.java` | `ControlledFrameRuntimeGateway` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/TestSupport/DeterministicSceneFactory.java` | `DeterministicSceneFactory` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/TestSupport/GraphDependencyOracle.java` | `GraphDependencyOracle` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/TestSupport/LogicalDeviceFixture.java` | `LogicalDeviceFixture` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/TestSupport/ResourceLifetimeOracle.java` | `ResourceLifetimeOracle` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Native/scripts/VerifyNaming.py` | `VerifyNaming` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 命名/环境验证工具；只读检查，失败非零退出，不修改生产资源 |
| `Native/tests/Rendering/RecordingDriverFake.cpp` | `RecordingDriverFake` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 测试driver；显式失败点、完成控制与调用账本，不能进入生产包 |
| `Native/tests/Rendering/RecordingDriverFake.hpp` | `RecordingDriverFake` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 测试driver；显式失败点、完成控制与调用账本，不能进入生产包 |
| `Native/tests/Rendering/RequiredCapabilities.cpp` | `RequiredCapabilities` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 硬件profile门禁；required能力缺失FAIL，optional才允许SKIP |
| `Native/tests/Rendering/ResourceDeviceFake.cpp` | `ResourceDeviceFake` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 测试driver；显式失败点、完成控制与调用账本，不能进入生产包 |
| `Native/tests/Rendering/ResourceDeviceFake.hpp` | `ResourceDeviceFake` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 测试driver；显式失败点、完成控制与调用账本，不能进入生产包 |
| `Native/tests/Rendering/SubmissionDriverFake.cpp` | `SubmissionDriverFake` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 测试driver；显式失败点、完成控制与调用账本，不能进入生产包 |
| `Native/tests/Rendering/SubmissionDriverFake.hpp` | `SubmissionDriverFake` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 测试driver；显式失败点、完成控制与调用账本，不能进入生产包 |
| `Native/tools/RenderingCapabilityProbe.cpp` | `RenderingCapabilityProbe` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 真实创建设备并报告已启用能力；无presentation窗口 |

### 2.16 [16 权威设计](../CodeDesign/16MinecraftSceneExtraction.md)

| 完整计划路径 | 类型 / 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Mod/src/test/java/BarriEww/Mod/Mixin/MinecraftSceneHookContractTests.java` | `MinecraftSceneHookContractTests` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 核验Minecraft26.2方法描述符/调用位置；失败禁用接管 |
| `Mod/src/test/java/BarriEww/Mod/Scene/MinecraftGeometryConverterTests.java` | `MinecraftGeometryConverterTests` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主CPU捕获、代际/发布/资产和覆盖拒绝验证 |
| `Mod/src/test/java/BarriEww/Mod/Scene/MinecraftLightmapGeneratorTests.java` | `MinecraftLightmapGeneratorTests` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主CPU捕获、代际/发布/资产和覆盖拒绝验证 |
| `Mod/src/test/java/BarriEww/Mod/Scene/MinecraftMaterialMapperTests.java` | `MinecraftMaterialMapperTests` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主CPU捕获、代际/发布/资产和覆盖拒绝验证 |
| `Mod/src/test/java/BarriEww/Mod/Scene/MinecraftMotionHistoryTests.java` | `MinecraftMotionHistoryTests` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主CPU捕获、代际/发布/资产和覆盖拒绝验证 |
| `Mod/src/test/java/BarriEww/Mod/Scene/MinecraftSceneExtractorTests.java` | `MinecraftSceneExtractorTests` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主CPU捕获、代际/发布/资产和覆盖拒绝验证 |
| `Mod/src/test/java/BarriEww/Mod/Scene/MinecraftSectionGeometryRegistryTests.java` | `MinecraftSectionGeometryRegistryTests` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主CPU捕获、代际/发布/资产和覆盖拒绝验证 |
| `Mod/src/test/java/BarriEww/Mod/Scene/MinecraftTextureCaptureRegistryTests.java` | `MinecraftTextureCaptureRegistryTests` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 宿主CPU捕获、代际/发布/资产和覆盖拒绝验证 |

### 2.任务卡 [任务卡 权威设计](../Execution/GraphTaskCards.md)

| 完整计划路径 | 类型 / 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/src/test/java/BarriEww/Core/Rendering/Extensions/GraphDefinitionLoaderTests.java` | `GraphDefinitionLoaderTests` | [Graph任务卡](../Execution/GraphTaskCards.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Extensions/GraphDocumentTests.java` | `GraphDocumentTests` | [Graph任务卡](../Execution/GraphTaskCards.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Graph/GraphResourceContractTests.java` | `GraphResourceContractTests` | [Graph任务卡](../Execution/GraphTaskCards.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Scene/ClearGraphIntegrationTests.java` | `ClearGraphIntegrationTests` | [Graph任务卡](../Execution/GraphTaskCards.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Scene/UploadPassTests.java` | `UploadPassTests` | [Graph任务卡](../Execution/GraphTaskCards.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Core/src/test/java/BarriEww/Core/Rendering/Scene/UploadTaskIntegrationTests.java` | `UploadTaskIntegrationTests` | [Graph任务卡](../Execution/GraphTaskCards.md) | 测试；独立输入与失败注入，不拥有生产GPU对象 |
| `Native/tests/Rendering/Execution/ClearGraphIntegrationTests.cpp` | `ClearGraphIntegrationTests` | [Graph任务卡](../Execution/GraphTaskCards.md) | 新动态通路清色/回读；不得借旧Version1冒充通过 |

## 3. Shader、数据格式与构建配置

### 3.09 [09 权威设计](../CodeDesign/09ForeignFunctionProtocol.md)

| 完整计划路径 | 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `TestData/RenderingProtocol/FrameEnqueueRequestVersionOne.bin` | `FrameEnqueueRequestVersionOne` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 跨Java/Native共享固定字节fixture；仅假registry固定身份，不含真实设备地址 |
| `TestData/RenderingProtocol/FrameRealizationRequestVersionOne.bin` | `FrameRealizationRequestVersionOne` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 跨Java/Native共享固定字节fixture；仅假registry固定身份，不含真实设备地址 |
| `TestData/RenderingProtocol/PartialSubmissionResponseVersionOne.bin` | `PartialSubmissionResponseVersionOne` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 跨Java/Native共享固定字节fixture；仅假registry固定身份，不含真实设备地址 |
| `TestData/RenderingProtocol/ReadbackResponseVersionOne.bin` | `ReadbackResponseVersionOne` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 跨Java/Native共享固定字节fixture；仅假registry固定身份，不含真实设备地址 |
| `TestData/RenderingProtocol/RuntimeCreateRequestVersionOne.bin` | `RuntimeCreateRequestVersionOne` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 跨Java/Native共享固定字节fixture；仅假registry固定身份，不含真实设备地址 |

### 3.12 [12 权威设计](../CodeDesign/12ShadersAndAssetFormats.md)

| 完整计划路径 | 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Native/shaders/Rendering/DeferredLighting.frag` | `DeferredLighting` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | Shader源码/共享布局；编译产物绑定资产版本，Worker不编译源码 |
| `Native/shaders/Rendering/ForwardTransparency.frag` | `ForwardTransparency` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | Shader源码/共享布局；编译产物绑定资产版本，Worker不编译源码 |
| `Native/shaders/Rendering/FullscreenTriangle.vert` | `FullscreenTriangle` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | Shader源码/共享布局；编译产物绑定资产版本，Worker不编译源码 |
| `Native/shaders/Rendering/GeometryBuffer.frag` | `GeometryBuffer` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | Shader源码/共享布局；编译产物绑定资产版本，Worker不编译源码 |
| `Native/shaders/Rendering/HistoryInitialize.comp` | `HistoryInitialize` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | Shader源码/共享布局；编译产物绑定资产版本，Worker不编译源码 |
| `Native/shaders/Rendering/MinecraftVertexPull.vert` | `MinecraftVertexPull` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | Minecraft顶点格式读取；受检64字节几何布局、lightmap/overlay，编译产物进入资产版本 |
| `Native/shaders/Rendering/ObjectVertex.vert` | `ObjectVertex` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | Shader源码/共享布局；编译产物绑定资产版本，Worker不编译源码 |
| `Native/shaders/Rendering/PresentationComposite.frag` | `PresentationComposite` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | Shader源码/共享布局；编译产物绑定资产版本，Worker不编译源码 |
| `Native/shaders/Rendering/RenderingBindings.glsl` | `RenderingBindings` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | Shader源码/共享布局；编译产物绑定资产版本，Worker不编译源码 |
| `Native/shaders/Rendering/ShadowAlpha.frag` | `ShadowAlpha` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | Shader源码/共享布局；编译产物绑定资产版本，Worker不编译源码 |
| `Native/shaders/Rendering/ShadowDepth.vert` | `ShadowDepth` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | Shader源码/共享布局；编译产物绑定资产版本，Worker不编译源码 |
| `Native/shaders/Rendering/TemporalAntiAliasing.comp` | `TemporalAntiAliasing` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | Shader源码/共享布局；编译产物绑定资产版本，Worker不编译源码 |
| `Native/shaders/Rendering/ToneMapping.frag` | `ToneMapping` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | Shader源码/共享布局；编译产物绑定资产版本，Worker不编译源码 |

### 3.13 [13 权威设计](../CodeDesign/13OptimizationsAndRayTracing.md)

| 完整计划路径 | 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Native/shaders/Rendering/Environment.rmiss` | `Environment` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选光追Shader；须独立0.3能力与硬件验收，不属于首版必需路径 |
| `Native/shaders/Rendering/MaterialAlpha.rahit` | `MaterialAlpha` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选光追Shader；须独立0.3能力与硬件验收，不属于首版必需路径 |
| `Native/shaders/Rendering/MaterialClosestHit.rchit` | `MaterialClosestHit` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选光追Shader；须独立0.3能力与硬件验收，不属于首版必需路径 |
| `Native/shaders/Rendering/Reflections.rgen` | `Reflections` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 可选光追Shader；须独立0.3能力与硬件验收，不属于首版必需路径 |
| `TestData/CommandStream/BuildAndTrace.Version0.3.becs` | `BuildAndTrace.Version0.3` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 0.3光追命令golden；只有独立能力开启才可消费 |
| `TestData/RenderingProtocol/RayTracingRequest.Version1.bin` | `RayTracingRequest.Version1` | [13](../CodeDesign/13OptimizationsAndRayTracing.md) | 0.3光追请求golden；保留旧格式黄金文件 |

### 3.14 [14 权威设计](../CodeDesign/14EditorAndDiagnostics.md)

| 完整计划路径 | 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Editor/electron-builder.yml` | `electron-builder` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 新增Editor构建/入口配置；外部工具固定文件名按兼容规则保留 |
| `Editor/index.html` | `index` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 新增Editor构建/入口配置；外部工具固定文件名按兼容规则保留 |
| `Editor/package-lock.json` | `package-lock` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 新增Editor构建/入口配置；外部工具固定文件名按兼容规则保留 |
| `Editor/package.json` | `package` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 新增Editor构建/入口配置；外部工具固定文件名按兼容规则保留 |
| `Editor/src/Renderer/Styles.css` | `Styles` | [14](../CodeDesign/14EditorAndDiagnostics.md) | Editor文档/界面生命周期；纯数据桥接，无Native资源分配权 |
| `Editor/tsconfig.Main.json` | `tsconfig.Main` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 新增Editor构建/入口配置；外部工具固定文件名按兼容规则保留 |
| `Editor/tsconfig.json` | `tsconfig` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 新增Editor构建/入口配置；外部工具固定文件名按兼容规则保留 |
| `Editor/vite.config.ts` | `vite.config` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 新增Editor构建/入口配置；外部工具固定文件名按兼容规则保留 |
| `Editor/vitest.config.ts` | `vitest.config` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 新增Editor构建/入口配置；外部工具固定文件名按兼容规则保留 |
| `TestData/GraphDocuments/DynamicDeferred.Version1.json` | `DynamicDeferred.Version1` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 图文档/schema测试输入；持久key映射运行身份，不保存runtime handles |
| `TestData/GraphDocuments/EmptyScene.Version1.json` | `EmptyScene.Version1` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 图文档/schema测试输入；持久key映射运行身份，不保存runtime handles |
| `TestData/GraphDocuments/InvalidCycle.Version1.json` | `InvalidCycle.Version1` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 图文档/schema测试输入；持久key映射运行身份，不保存runtime handles |
| `TestData/Schemas/GraphDocument.Version1.schema.json` | `GraphDocument.Version1.schema` | [14](../CodeDesign/14EditorAndDiagnostics.md) | 图文档/schema测试输入；持久key映射运行身份，不保存runtime handles |

### 3.15 [15 权威设计](../CodeDesign/15BuildMigrationAndTests.md)

| 完整计划路径 | 内容 | 权威 | 主要变更与生命周期归属 |
| --- | --- | --- | --- |
| `Core/gradle.lockfile` | `gradle` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 依赖锁定/工具构建配置；由CI验证，不自动发布产物 |
| `Core/gradle/verification-metadata.xml` | `verification-metadata` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 依赖锁定/工具构建配置；由CI验证，不自动发布产物 |
| `Editor/.node-version` | `.node-version` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 依赖锁定/工具构建配置；由CI验证，不自动发布产物 |
| `Native/tools/CMakeLists.txt` | `CMakeLists` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 依赖锁定/工具构建配置；由CI验证，不自动发布产物 |
| `TestData/Rendering/ScenarioManifest.Version1.json` | `ScenarioManifest.Version1` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 确定性场景seed/extent/profile/输出要求；禁止自动接受当前输出 |

## 4. 既有文件修改入口

除下表外，全部既有Java/Native类型、测试及注册点的迁移路径以[CurrentCode](CurrentCode.md)为准；保留旧C导出、ABI字节和黄金文件语义。这里列出跨模块必须同步修改的具体入口。

| 既有路径 | 权威 | 必须同步的变化 |
| --- | --- | --- |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamBufferHandleTableWriter.java` | [04](../CodeDesign/04LogicalResources.md) | 迁包并保留旧固定表；新logical→本帧slot映射由新边界完成 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamImageHandleTableWriter.java` | [04](../CodeDesign/04LogicalResources.md) | 迁包并保留旧固定表；不把module slot当长期逻辑身份 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamImageViewHandleTableWriter.java` | [04](../CodeDesign/04LogicalResources.md) | 迁包；view范围使用统一规范化值，既有wire字段不变 |
| `Native/include/BarriEww/Vulkan/VulkanBufferTable.hpp` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 旧owning表保持兼容；新物理层不借const_cast注入借用资源 |
| `Native/include/BarriEww/Vulkan/VulkanImageTable.hpp` | [07](../CodeDesign/07PhysicalResourcesBindings.md) | 旧owning表保持兼容；新FrameResourceTable持受检租约和范围 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamModuleWriter.java` | [08](../CodeDesign/08TaskExecution.md) | 迁包并保留静态module兼容；新协议输入不复用旧module作为每帧身份 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamWriter.java` | [08](../CodeDesign/08TaskExecution.md) | 迁至Core/src/main/java/BarriEww/Core/CommandStream/CommandStreamWriter.java；保留旧黄金，扩展新动态任务命令验证 |
| `Native/include/BarriEww/Vulkan/CommandBufferRecorder.hpp` | [08](../CodeDesign/08TaskExecution.md) | 增加受检resolver与Worker scratch入口；保留旧record适配 |
| `Native/include/BarriEww/Vulkan/CommandBufferRecordingInputs.hpp` | [08](../CodeDesign/08TaskExecution.md) | 明确legacy输入与新冻结资源解析的边界；不暴露owning表给动态句柄注入 |
| `Native/src/Vulkan/CommandBufferRecorder.cpp` | [08](../CodeDesign/08TaskExecution.md) | 复用旧opcode语义，接入本帧resolver、scratch及实际启用的core/KHR dispatch |
| `Native/tests/CommandBufferRecorderTests.cpp` | [08](../CodeDesign/08TaskExecution.md) | 旧opcode/Recorder黄金回归，新增resolver接线不能改变既有语义 |
| `vibe-docs/spec/CommandStreamFormat.md` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 候选0.2/可选0.3正式登记后才改实现；旧编号不重分配 |
| `vibe-docs/spec/FfmBinding.md` | [09](../CodeDesign/09ForeignFunctionProtocol.md) | 新增符号/普通downcall/输入复制/受检owner契约 |
| `Core/src/main/java/barrieww/core/interoperability/NativePresentationRuntime.java` | [10](../CodeDesign/10BackendPresentationMod.md) | 迁至Core/src/main/java/BarriEww/Core/Interoperability/NativePresentationRuntime.java；旧Version1生命周期保持兼容，新runtime独立实现 |
| `Mod/src/main/java/barrieww/mod/BarriEwwClientInitializer.java` | [10](../CodeDesign/10BackendPresentationMod.md) | 迁至BarriEww/Mod并接入唯一模式选择、平台能力检查与桥接初始化 |
| `Mod/src/main/java/barrieww/mod/MinecraftClearTakeoverReadiness.java` | [10](../CodeDesign/10BackendPresentationMod.md) | 迁包；保留clear readiness语义，host-copy/composite另检exact extent |
| `Mod/src/main/java/barrieww/mod/MinecraftVulkanBootstrapHandles.java` | [10](../CodeDesign/10BackendPresentationMod.md) | 迁包；验证借用设备/队列句柄与实际启用能力、generation |
| `Mod/src/main/java/barrieww/mod/PresentationTakeoverCoordinator.java` | [10](../CodeDesign/10BackendPresentationMod.md) | 迁包；统一legacy/new模式决策，避免重复取消宿主或双swapchain owner |
| `Mod/src/main/java/barrieww/mod/mixin/VulkanBackendMixin.java` | [10](../CodeDesign/10BackendPresentationMod.md) | 迁至BarriEww/Mod/Mixin；内部设备创建前协商feature，外层RETURN发布能力 |
| `Mod/src/main/java/barrieww/mod/mixin/VulkanDeviceMixin.java` | [10](../CodeDesign/10BackendPresentationMod.md) | 迁包；host销毁前完成早期drain，close hook最终断言，不假定HEAD清标志就是安全 |
| `Mod/src/main/java/barrieww/mod/mixin/VulkanGpuSurfaceMixin.java` | [10](../CodeDesign/10BackendPresentationMod.md) | 迁包；acquire/present/close接单一新bridge及受检queue窗口，失败消费open frame |
| `Native/src/Vulkan/VulkanFrameLoop.cpp` | [10](../CodeDesign/10BackendPresentationMod.md) | 保留legacy回归并修复submit失败后的fence状态；新runtime只用一个completion authority |
| `Native/src/Vulkan/VulkanPresentationRuntime.cpp` | [10](../CodeDesign/10BackendPresentationMod.md) | 旧Version1 ABI与新session隔离；共享合法创建逻辑，修正失败/关闭事实 |
| `Native/tests/VulkanFrameLoopFailureTests.cpp` | [10](../CodeDesign/10BackendPresentationMod.md) | 保留legacy失败回归，新增submit失败/fence状态检查；不混用新runtime完成凭据 |
| `Core/src/main/java/barrieww/core/commandstream/CommandStreamImageFormat.java` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 迁包；按批准后的协议版本增加R32_FLOAT，旧format编号/语义不重分配 |
| `Native/include/BarriEww/CommandStream/CommandStreamImageFormat.hpp` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 和Java中立format同步演化；不把协议值直接cast成VkFormat |
| `TestData/Shaders/FullscreenTriangle.vert` | [12](../CodeDesign/12ShadersAndAssetFormats.md) | 保留旧fixture输入，新的Rendering Shader独立目录；不手工覆盖旧SPIR-V黄金 |
| `.github/workflows/ci.yml` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 命名/schema/golden、真实GPU profile、Java/Native/Editor门禁 |
| `Core/build.gradle.kts` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 包/mainClass/source sets、命名检查、新集成测试、依赖锁与覆盖率 |
| `Mod/build.gradle.kts` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 新Core/Mod类型打包、平台/架构Native资源与测试 |
| `Mod/src/main/java/barrieww/mod/NativeLibraryExtractor.java` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 迁包；库路径按真实OS/arch产物选择，Mac支持须有实际bundle与测试 |
| `Mod/src/main/resources/fabric.mod.json` | [15](../CodeDesign/15BuildMigrationAndTests.md) | PascalCase入口类，保持Fabric mod id与资源语义 |
| `Native/CMakeLists.txt` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 显式新增生产cpp/工具/Shader依赖；保留已有构建选项 |
| `Native/tests/CMakeLists.txt` | [15](../CodeDesign/15BuildMigrationAndTests.md) | Catch2目标、硬件profile与新测试cpp注册 |
| `README.md` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 构建运行入口与真实实现状态 |
| `TestData/Shaders/FullscreenTriangle.vert.spv` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 保留旧二进制回归；新增编译产物须有compiler/参数/源与产物hash |
| `build.bat` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 与Unix入口同语义的Windows构建/测试分支 |
| `build.sh` | [15](../CodeDesign/15BuildMigrationAndTests.md) | Darwin dylib与架构匹配；Core/Native/Mod/Editor总入口 |
| `vibe-docs/arch/README.md` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 目标架构与已完成模块状态分开 |
| `vibe-docs/spec/BuildSystem.md` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 新增真实构建选项须先登记，动态帧输入不是编译开关 |
| `vibe-docs/spec/CHANGELOG.md` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 逐实现批次记录规范变更与兼容策略 |
| `vibe-docs/spec/ProposedExtensions.md` | [15](../CodeDesign/15BuildMigrationAndTests.md) | 新格式/接口能力按候选→批准路径登记 |
| `Mod/src/main/resources/barrieww.mixins.json` | [16](../CodeDesign/16MinecraftSceneExtraction.md) | 既有Mixin迁名与10/16新增钩子注册，核对真实描述符 |

## 5. 索引边界与补全规则

- 文件名来自CodeDesign的显式清单、所在节的确定目录或明确“同名测试”规则；泛称“更多测试”没有被擅自变成生产类型。各类字段/方法仍以链接权威为准。
- 00基础值、11场景状态/算法及13优化的按类型测试规则属于实施要求；本索引列明能由现有契约唯一解析的文件，具体跨效果测试继续归对应集成任务。
- Shader编译产物由构建生成；没有为仅声明目录的 `TestData/Rendering/CompiledShaders/` 虚构任意SPIR-V文件名。新增fixture时必须同时更新场景manifest和本索引。
- 实施时若新增支持类型，先在其权威CodeDesign补齐字段/签名/生命周期，再追加完整路径；不能在索引中先发明近义类型填空。

同名核验：新Java生产类型在各自完整包下没有重复文件；新Native头文件没有重复basename。Java/Native的ResourceHandle、ResourceRange、MaterialRenderState、PresentationConfiguration等是各自明确的值投影，不能以同名推断内存布局或共享owner。Editor的 `Main/Main.ts` 与 `Renderer/Main.ts` 为独立ES module入口，跨语言的GraphDocument、ShaderReflection、ExternalResourceRegistration也分别按本表完整路径定位。

已排除未定义或撤销的支持名：WorldGraphOutput只是输出名称；RecordingContext复用WorkerRecordingContext；SamplerLease复用SamplerBacking的受控引用；GraphicsPipelineDescription复用PipelineDescription；光追地址区使用外部VkStridedDeviceAddressRegionKHR；没有另建Native Helper/Drawer/SceneSnapshot或GameRenderStateAccessor。
