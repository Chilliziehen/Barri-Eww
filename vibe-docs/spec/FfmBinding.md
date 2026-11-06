# §6 Panama / FFM 绑定层规约

> 适用范围：`Core/` 中一切经 Java Panama (FFM API, JEP 454) 调用 `Native/` 的代码，
> 及 IR 中对 native 调用的标注；`Mod/` 负责加载 Core 产物、宿主生命周期及场景/设备交接
> 适配，复用 Core 的绑定与错误处理，不另造 FFM 编译器或物理资源所有权系统。
> 这是 Java↔Native 边界，**项目风险最高处**。服务 T0[1] (性能) 与 T0[2] (可维护)。
> 本规约与 §2.3 (`@note ThreadSafety` / `@warning MemoryOwnership`) 互为落地。

---

## §6.1 downcall handle 的解析与常量嵌入 (服务 T0[1])

### §6.1.1 生成热路径

- 生成热路径的 downcall `MethodHandle` 在相应代码生成/绑定创建阶段解析完成，先于该调用点
  发布执行。它不随每帧 FramePlan 编译或资源换代重新解析，也不要求全部动态场景在初始
  图加载时已经确定。
- 解析结果**以常量方式嵌入生成字节码**：通过 `invokedynamic` + 常量 bootstrap
  (`ConstantBootstraps` / `condy`) 绑定，**保证调用点单态 (monomorphic)**，便于
  HotSpot C2 内联。
- 执行期热路径**禁止**出现 native symbol / downcall handle 查表、反射、`Linker` 二次解析。
  本条不禁止 Prepare 中的逻辑资源查找或从已冻结 FrameResourceView 解析资源句柄。
- 生成代码对 native 函数的每个调用点，其 `FunctionDescriptor` 在编译期确定并作为常量。

### §6.1.2 手写 binding 创建期与复用

在手写 binding 中（包括动态帧任务提交所需的未来入口），允许在 binding 实例创建时解析一次
native symbol 并创建一次 `MethodHandle`，随后以该实例的不可变成员保存。每次业务调用中
禁止重复 symbol lookup、`Linker` 解析或 `FunctionDescriptor` 构造；handle 不得放入全局
static cache，且生命周期不得超过持有 lookup 的有界 `Arena`。

## §6.2 non-critical / critical 标注 (编译期显式区分，强制)

每个 native 调用**必须在 IR 或手写 binding 声明处显式标注**其调用属性；codegen/binding
据此在构造 handle 时选择固定的 `Linker.Option`：

| 类别         | 判据                                   | JDK 25 处理                                        | 示例                                  |
| ------------ | -------------------------------------- | -------------------------------------------------- | ------------------------------------- |
| critical     | 经证明执行有界、短时、非阻塞、无分配且不涉及 driver 同步 | `Linker.Option.critical(boolean allowHeapAccess)` | 已证明满足判据的固定标量查询 |
| non-critical | 会阻塞、涉及 driver 同步、分配或长耗时 | **省略** `Linker.Option.critical(...)`             | module validation, `vkQueueSubmit`    |

- **误标 non-critical 为 critical 会导致 JVM 安全点/GC 交互异常**，属严重缺陷。
- IR 节点定义处必须携带该属性字段；codegen 不得对未标注的 native 调用生成代码。
- 手写 binding 须在类型/方法文档中固定分类，不得因调用参数在运行时切换。
- 该属性是**编译期或 binding 创建期决定**，禁止业务调用时判断。
- P19 的 module-validation 调用会遍历不定长模块、排序并分配临时容器，固定为
  **non-critical**，不得传 `Linker.Option.critical(...)`。

## §6.3 跨边界内存所有权矩阵 (强制，落地 §2.3 @warning MemoryOwnership)

每个跨边界传递内存的接口，必须在文档注释中用 `@warning MemoryOwnership` 明确下表信息：

| 场景                              | 分配方 | 释放方 | Arena 归属 / 生命周期约束                     |
| --------------------------------- | ------ | ------ | -------------------------------------------- |
| Java 同步借用 `MemorySegment` 给 Native | Java   | Java   | 调用侧 `Arena` 覆盖整次调用；返回后 Native 不保留引用 |
| Native 返回指针给 Java            | Native | Native | Java 侧仅借用；不得 `free`；生命周期由 Native 侧对象界定 |
| 长期编译产物关联资源 | 明确的资源 owner | 对应 owner 的退休路径 | pipeline 关闭停止新工作；引用它的 CPU/GPU 工作完成后才释放 |
| 每帧批次/资源视图 | 帧 owner / 分配器 | 帧退休路径 | native 若异步保留内容，须有显式 lease；调用返回不等于允许复用 |

- `Arena` 生命周期必须显式且可推理：优先 `Arena.ofConfined` (单线程) 或有界作用域，
  避免 `Arena.global` 泄漏。跨线程共享须用 `Arena.ofShared` 并在注释标明。
- **禁止将短生命周期 Arena 关联的 `MemorySegment`/`MethodHandle` 逃逸到更长生命周期。**
- 动态录制不改变此约束：同步复制的命令字节在复制返回后可归还；Native 仍要读取的异步
  任务数据必须保留至 CPU 消费完成；被 GPU 直接读取的 buffer/映射内容保留至对应 GPU 完成。
  两种完成点须分别注明，不得用“录制任务结束”代替 GPU 退休。
- 命令字节、槽表与资源映射从校验发布到 Native 消费完成保持不可变。输入 lease 在任务
  进入异步队列前取得；只有提交成功才把相应资源使用移交 GPU completion 记录。取消或
  部分提交失败必须分别释放未提交 CPU 引用和保留已提交 GPU 引用，不能关闭整帧 Arena
  来代替区分实际消费者。
- P19 module validation 是同步借用：Java 拥有 module 与 status segment；Native 仅在调用期间
  读取/写入，不保留 pointer/view。lookup Arena 由 binding 实例拥有，status Arena 每次调用
  单独创建并在返回后关闭。

## §6.4 异常与错误跨边界 (对齐 §7)

- **禁止 Java 异常穿越 FFM 边界**；upcall (若有) 内部必须捕获所有异常并转为错误码/状态。
- **Native 以错误码 / 状态返回**表达结果。现有 API 已固化的 Java 异常映射保持兼容；
  静态加载/初始化等失败可在 Java 慢路径转译为受检异常。未来动态 Prepare/Resolve/任务
  API 的预期未就绪、预算不足、重规划或取消使用显式状态，不能每帧全部转成异常 (见 §7)。
- Native C ABI wrapper 必须捕获全部 C++ 异常并转为固定的 internal-failure 状态。
- 热路径的 native 调用不做异常控制流。

## §6.5 线程安全标注 (落地 §2.3 @note ThreadSafety)

- 每个 Panama 调用点/包装方法的注释**首行**必须标出所调 Native 侧的并发安全性
  (是否可并发录制、是否需外部同步)，与 `Native/` 侧对应函数的 `@note ThreadSafety` 一致。
- 多线程指令录制 (见 `THREADED_RECORDING`) 的 lane/任务批次归属、命令池与 descriptor 池
  隔离、输入快照生命周期必须在两侧注释对齐。Prepare/BuildTasks 与 Worker 并行录制的设计
  见 [TaskSchedulingAndSynchronization](../arch/TaskSchedulingAndSynchronization.md)。

## §6.6 P19 CommandStream module validation Version 1 ABI

P19 只建立 BECM container 与内嵌 BECS lane 的真实 FFM 校验边界，不包含 resource-table
schema validation、Vulkan materialization、command-buffer recording、opaque native owner、
`CompiledRenderPipeline` 或 ClassLoader。接口名必须使用 validation 语义，不得宣称完整 load。

Native shared library target 固定为 `BarriEwwNativeFfm`，P19 增量的唯一 Version 1 entry point 为：

```cpp
enum class NativeCommandStreamModuleValidationOperationResult : std::uint32_t {
    Success = 0,
    InvalidArgument = 1,
    ValidationFailure = 2,
    InternalFailure = 3,
};

struct NativeCommandStreamModuleValidationStatus {
    std::uint32_t moduleValidationErrorCode;      // offset 0
    std::uint32_t laneStreamValidationErrorCode; // offset 4
    std::uint64_t moduleByteOffset;               // offset 8
    std::uint64_t laneStreamByteOffset;           // offset 16
}; // sizeof == 24, alignof == 8

extern "C" NativeCommandStreamModuleValidationOperationResult
barriEwwValidateCommandStreamModuleVersion1(
    const void* moduleBytes,
    std::uint64_t moduleByteSize,
    NativeCommandStreamModuleValidationStatus* validationStatus) noexcept;
```

固定语义：

1. `validationStatus` 非空时，边界在执行其他工作前将全部字段清零；成功时保持全零。
2. `ValidationFailure` 原样承载 `CommandStreamModuleValidationError` 与可选的嵌套
   `CommandStreamValidationError` 稳定数值；`LaneStreamInvalid` 同时携带 module-relative
   lane-section offset 与 lane-relative nested offset。
3. 空 pointer、无法表示为 host `std::size_t` 的长度返回 `InvalidArgument`；意外 C++ 异常
   返回 `InternalFailure`。任何异常均不得穿越 ABI。
4. ABI 仅使用固定宽度标量与 pointer；`std::expected`/`std::span`/`std::optional`/class
   不得跨边界。布局须由 `sizeof`/`alignof`/`offsetof`/standard-layout/trivially-copyable
   compile-time assertions 钉死。
5. Version 1 symbol/layout 一经发布不得原位 breaking 修改；不兼容版本增加新 Version symbol。
6. Java binding 接受明确的 absolute library `Path`，不使用全局 symbol cache、
   `System.loadLibrary` 搜索或 Mod 资源解压。对应生产打包规则留待 Mod feature 固化。

## §6.7 Presentation execution Version 1 ABI（P21/P23）

本节记录**已批准的 Version 1 规格与目标契约**，不表示所有列举的 symbol 都已导出。
其中 loaded module owner 与 presentation 局部预录设计不构成对动态世界图的限制；
ADR-0007 并不赋予已发布 symbol 接受 FramePlan/RenderTask 的新语义。动态提交入口、
owner、批次容量与异步 lease 须另行定义版本化接口并验证。

实现状态（2026-11-06，代码核对）：

| 范围 | 当前状态 |
| --- | --- |
| 创建/销毁 runtime、begin、单 command-buffer submit、clear/present、前次完成帧 metrics | 已有 Native/Core 边界；实际 symbol 以 `NativePresentationRuntimeBoundary.hpp` 为准 |
| `submitAndPresentFrame` | 当前接收单个 `VkCommandBuffer`；未实现多 primary span 提交 |
| clear 路径 | 每帧调用 `recordClearCommandBuffer`，reset 后以 `ONE_TIME_SUBMIT` 录制；不是已实现的局部预录矩阵 |
| 完整 loaded module owner FFM、映射参数查询、GraphOutput 查询、独立 recreate 等列举能力 | 完整边界尚未全部落地；已有底层组件不等于已有对应 FFM symbol |
| 世界图/presentation 多 primary 组合、局部预录矩阵、P28 host-image 合成与 detach | 已批准设计，尚未完整实现；不得作为当前 clear 路径行为描述 |

核对入口：[Native 边界](../../Native/include/BarriEww/Interoperability/NativePresentationRuntimeBoundary.hpp)、
[呈现运行时](../../Native/src/Vulkan/VulkanPresentationRuntime.cpp)、
[Core binding](../../Core/src/main/java/barrieww/core/interoperability/NativePresentationRuntime.java)。
后续落地须保持已导出 Version 1 接口原义；尚未实现的设计能力也不能借名称相同悄悄扩展旧 record。

### §6.7.1 Ownership 与 symbol 集合

Java 创建并拥有 Vulkan bootstrap handles；Native presentation runtime 只借用它们。已批准的
完整设计由 Native 经 versioned C ABI 管理 swapchain/frame/module resources；module owner
部分仍须按上述实现状态落地。目标操作集合为：

- create/destroy presentation runtime；
- load/destroy one BECS module owner；
- begin frame；
- submit and present frame；
- recreate swapchain；
- query mapped frame-slot region；
- copy completed-frame metrics/failure context。

最终 C symbol 必须带 `Version1` 后缀且使用完整单词；不得暴露 C++ class、`std::*`、Vulkan
struct 或 Java object identity。Native owner 以 opaque address 返回，由 Java final
`AutoCloseable` 独占；destroy 返回后 address 永久失效。Java device/surface/queue 生命周期必须
覆盖 runtime；module backing segment 生命周期必须覆盖 loaded owner，且先 destroy Native owner
再关闭 Java Arena。

所有 create/load/begin/submit/present/recreate/destroy 都是 non-critical downcall；只允许经证明
满足 §6.2 全部判据的 scalar query 使用 `Linker.Option.critical(false)`。每个 handle 与
`FunctionDescriptor` 在 binding 创建期解析一次，不得进入 frame path。

### §6.7.2 Frame status

正常 frame 状态是值而非异常：`Success`、`SurfaceUnavailable`、`RecreateRequired`、
`Suboptimal`。初始化、materialization、recording 与不可恢复 Vulkan failure 使用 operation
result + stable error + raw VkResult，并在 Java 慢路径转受检异常。Native 必须 containment
全部 C++ 异常；Java exception 不穿越 upcall/downcall。

### §6.7.3 FrameMetricsVersion1（P23）

固定 record 至少包含：`frameSequence`、`swapchainGeneration`、`frameSlotIndex`、`imageIndex`、
`validFlags`、`fenceWaitNanoseconds`、`acquireNanoseconds`、`nativeSubmitCallNanoseconds`、
`presentCallNanoseconds`、`totalCpuFrameIntervalNanoseconds`、`computeGpuNanoseconds`、
`graphicsGpuNanoseconds`、`finalTransferGpuNanoseconds`、`totalSubmittedGpuNanoseconds`、
present result/mode 与 sharing mode。所有字段使用固定宽度；完整 offset/sizeof 在 ABI header
实现前追加到 §6.7 表并由双侧 compile-time/layout assertions 钉死。

metrics 表示**已完成 frame**：`beginFrame` 在复用一个 slot 时返回该 slot 上一次 frame 的记录，
并保留原 `frameSequence`；无效 GPU query 由 validFlags 表达，不返回虚假 0 duration。Java 自行
测 `JavaParameterWriteNanoseconds` 并按 frameSequence 合并。

### §6.7.4 Host-image presentation additive Version 1 ABI（P28）

ADR-0006 D9 第 2 步以 additive Version 1 ABI 导入并采样宿主 color image。该路径属于
presentation interoperability，不进入 BECS、P22 或图模块。

本小节的 record、symbol 与行为是**已批准但尚待实现的 P28 规格**。当前 clear runtime
不导入宿主图像，不提供这里的 create/detach/host-image-submit 能力。下列固定布局与规则
保留为实现依据；不能根据文档里出现函数声明就认定二进制已经导出该函数。

presentation 中立 format 固定为：

| 值 | `PresentationImageFormat` |
| -- | ------------------------- |
| 1 | `R8G8B8A8Unorm` |
| 2 | `B8G8R8A8Unorm` |

新增 `NativeHostImagePresentationRuntimeCreateInfoVersion1`，布局固定为：

| offset | 字段 | 类型 |
| ------ | ---- | ---- |
| 0 | `instanceHandle` | `uint64` |
| 8 | `physicalDeviceHandle` | `uint64` |
| 16 | `logicalDeviceHandle` | `uint64` |
| 24 | `surfaceHandle` | `uint64` |
| 32 | `graphicsQueueHandle` | `uint64` |
| 40 | `presentQueueHandle` | `uint64` |
| 48 | `graphicsQueueFamilyIndex` | `uint32` |
| 52 | `presentQueueFamilyIndex` | `uint32` |
| 56 | `framebufferWidth` | `uint32` |
| 60 | `framebufferHeight` | `uint32` |
| 64 | `framesInFlightCount` | `uint32` |
| 68 | `reservedFlags`（必须为 0） | `uint32` |
| 72 | `hostImageHandle` | `uint64` |
| 80 | `hostImageFormatValue` | `uint32` |
| 84 | `requestedSurfaceFormatValue` | `uint32` |
| 88 | `hostImageWidth` | `uint32` |
| 92 | `hostImageHeight` | `uint32` |

该 record 固定 `sizeof == 96`、`alignof == 8`，必须以 Native compile-time assertions 与
Core layout tests 双侧钉死。detach output record 固定为：

| offset | `NativePresentationDetachHostImageResourcesResultVersion1` 字段 | 类型 |
| ------ | -------------------------------------------------------------- | ---- |
| 0 | `vulkanResult` | `int32` |
| 4 | `reserved` | `uint32` |

该 output 固定 `sizeof == 8`、`alignof == 4`；boundary 在其他工作前清零，成功保持全零，
driver wait failure 保留 raw `VkResult`。新增三个完整命名的 C symbols：

```cpp
NativePresentationRuntimeOperationResult
barriEwwCreateHostImagePresentationRuntimeVersion1(
    const NativeHostImagePresentationRuntimeCreateInfoVersion1* createInfo,
    NativePresentationRuntimeCreateResultVersion1* createResult) noexcept;

NativePresentationRuntimeOperationResult
barriEwwDetachHostImagePresentationResourcesVersion1(
    std::uint64_t runtimeAddress,
    NativePresentationDetachHostImageResourcesResultVersion1* detachResult) noexcept;

NativePresentationRuntimeOperationResult
barriEwwSubmitAndPresentHostImageFrameVersion1(
    std::uint64_t runtimeAddress,
    NativePresentationSubmitFrameResultVersion1* submitResult) noexcept;
```

固定语义：

1. 旧 `NativePresentationRuntimeCreateInfoVersion1`、旧 symbol 与 status record 原样保留；
   禁止复用旧 `reservedFlags` 传递 host-image 数据。
2. Native 借用 host `VkImage`，不拥有 image 或 memory；Native 只拥有为 sampled presentation
   创建的 view、descriptor、pipeline 与 command buffers，且必须在宿主销毁 image 前退休。
3. `hostImageHandle` 非零；host、framebuffer 与实际 swapchain extent 必须 exact match；format
   必须为上述中立 UNORM 值。
4. `requestedSurfaceFormatValue` 必须由 surface 以 `SRGB_NONLINEAR` color space 实际支持；
   不允许静默替换为 SRGB format，也不在 shader 内做色彩空间抵消。
5. detach 幂等；等待仍可能引用 host resources 的已提交 frame-slot fences 后销毁 host
   command matrix、pipeline、descriptor、sampler 与 sampled view，但保留 swapchain、frame sync、
   open acquired frame 与 clear path。frame open 时禁止等待刚 reset 且尚未 submit 的当前 slot fence；
   wait failure 通过 detach output 返回 raw `VkResult`，且不得销毁 ownership 仍不确定的资源。
6. create、detach 与 submit 涉及分配、driver synchronization 或 queue operation，FFM downcall固定
   non-critical；binding 构造期解析一次 handle，frame path 不做 symbol lookup。
7. submit 要求已有 open frame 且 host resources 仍 attached，并以该 frame 的固定 slot/image
   index 选择该 presentation 路径的局部预录 command；这一 Version 1 约束不要求世界图预录；
   operation/result/exception containment 与既有 presentation Version 1 规则一致。
8. 旧 clear/standalone create binding 不得为普通 runtime 强制解析新增 host-image symbols；
   只有 host-image factory 在构造对应 binding 时解析并固定持有新增 create/detach/submit handles。
   因此旧 Core → 新 Native 与新 Core clear path → 旧 Native 均保持可用。


## §6.8 动态帧计划的边界要求（设计契约，尚无新增 ABI）

1. Core 的逻辑 Material/Texture/Buffer 句柄不是 native address。跨界表示必须使用固定宽度、
   带 owner/generation 校验的类型化标识；不得传 Java 对象地址或把资产标识强转为 RHI 句柄。
2. Prepare 的资源与访问变化先被归入不可变 FramePlan，再解析为 FrameResourceView；Native
   收到工作时必须能确定其对应计划/物理 generation，不得按可变的“最新资源表”临时猜测。
3. 资源分配、批量录制、潜在阻塞的任务消费和提交均不能仅因高频就标 critical。需要遍历
   不定长批次的边界默认为 non-critical，任何例外须有上述有界证明。
4. 失败状态须区分未提交工作与已经提交的 work；已经提交的引用不得按失败回滚直接释放。
5. 动态路径继续使用批量边界。不得通过本次架构修订增加未版本化 symbol、复用旧 reserved
   字段或扩大既有 record。现有 ABI、测试数据与兼容性承诺保持不变。
6. 稳定的 FrameResourceView 表示映射已经确定，不表示 GPU 上传或 producer 已完成；外部
   readiness、跨队列等待与资源状态交接必须由提交契约携带。CPU 任务完成回执和 GPU
   completion 不能共用含义不明的一个“完成”状态。
7. 动态资源版本与 `graphHash` 分开管理；相同图定义可以产生不同命令及资源代际。旧
   Version 1 loaded owner 保持其既有内容/绑定生命周期，不能原位变成可任意重绑的全局
   registry。新动态 owner 的建立、取消、保活、提交和退休须在实现前完整定义并测试。
