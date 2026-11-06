# 工作计划—代码设计：基础身份、限制、能力与失败

> 对应 [共享契约](../SharedContracts.md)。下述文件均为新增设计，不在本轮创建实现。设计原因见 [迁移与基础设计思路](../DesignRationale/05MigrationAndFoundation.md)。Java 25，不使用 record、预览语言特性或垃圾回收作为 GPU 退休信号。

## 1. 文件边界与通用实现规则

Java 根路径 `Core/src/main/java/BarriEww/Core/Rendering/Foundation/`，包 `BarriEww.Core.Rendering.Foundation`。本章每个标题中的类型一个同名 `.java` 文件；测试在对应 `src/test/java` 路径。Native 需要的镜像值对象放 `Native/include/BarriEww/Rendering/Foundation/`，命名空间 `BarriEww::Rendering::Foundation`；只在跨语言解析后构造，不能直接 `memcpy` Java 对象布局。

所有不可变值对象构造完成后才能发布；字段全 `private final`，数组/集合防御复制或接管明确的冻结 owner。getter 不分配，不做注册表查询，不悄悄返回 latest。相等性使用全部身份字段，不能只比较 slot 或物理地址。hashCode 仅供进程内容器使用，不作序列化 identity 或缓存正确性的唯一判据。

值对象首次可用处创建，执行内用紧凑索引/平铺数组传递，不为每条 draw 构造一套包装对象。构造与校验允许分配；已冻结后的 Worker 内层禁止懒加载和无界分配。所有上限检查使用减法/checked arithmetic，避免先溢出再比较。

## 2. ResourceHandle.java

`public final class ResourceHandle`；逻辑身份的唯一基础值类型。无设备资源所有权，无 close；registry 销毁/槽位换代之后值仍可存在，但任何解析必须失败。

| 字段 | 类型、初值与验证 | 生命周期 / 唯一写者 / 职责 |
| --- | --- | --- |
| `m_registry_identifier` | `long`，构造实参，必须 >0 | 构造写；registry 全生命期恒定，阻止不同世界/测试 registry 的同 slot 混用 |
| `m_slot_index` | `int`，实参，>=0 且受 registry 容量限制 | 构造写；索引本身可在销毁后复用，必须和 generation 配套 |
| `m_slot_generation` | `long`，实参，>0 | 构造写；标识逻辑槽位这次生命期，不随 resize 改变 |
| `m_resource_kind` | `ResourceKind`，非空 | 构造写；不允许把 Material 句柄当 Image 句柄解析 |

方法逐项：

- `ResourceHandle(long registryIdentifier, int slotIndex, long slotGeneration, ResourceKind resourceKind)`：先检查标量域与非空，再赋值；构造无 registry 副作用，失败抛 `IllegalArgumentException`/`NullPointerException`，不占用 slot。
- `long getRegistryIdentifier()` → registry 字段；`int getSlotIndex()` → slot；`long getSlotGeneration()` → generation；`ResourceKind getResourceKind()` → kind。任意线程可读；返回不等于证明句柄仍有效。
- `boolean equals(Object other)`：相同引用快捷返回；类型不匹配 false；逐字段比较，O(1)，不调用外部 registry。
- `int hashCode()`：混合全部字段，O(1)，不持久化该值；不要用 `Objects.hash` 的变参装箱实现热调用。
- `String toString()`：用于慢路径诊断，格式包含 registry/slot/generation/kind；不在每次 draw 调用。

构造示例（完整算法，Java 25）：

```java
public ResourceHandle(long registryIdentifier, int slotIndex,
                      long slotGeneration, ResourceKind resourceKind) {
    if (registryIdentifier <= 0 || slotIndex < 0 || slotGeneration <= 0) {
        throw new IllegalArgumentException("Invalid logical resource identity");
    }
    m_registry_identifier = registryIdentifier;
    m_slot_index = slotIndex;
    m_slot_generation = slotGeneration;
    m_resource_kind = java.util.Objects.requireNonNull(resourceKind);
}
```

测试：同 slot 不同 registry/generation/kind 不相等；拒绝0/负数；hash 与 equality 一致；已删除句柄值不改变但 Registry 解析返回 STALE_HANDLE；resize 不更换逻辑 generation。

Native `ResourceHandle.hpp` 明确四个字段为 `uint64_t/uint32_t/uint64_t/ResourceKind`（字段名同 Java）；提供 `isValid()`、`operator==`、专用 hash functor `ResourceHandleHash.hpp::operator()`。C++ 自然 padding 不属于 wire。wire slot 检查不超过 Java `Integer.MAX_VALUE`，其他 unsigned 值不超过 `Long.MAX_VALUE`；不能把负 Java long 当合法超大无符号身份。

## 3. ResourceKind.java / ResourceKind.hpp

枚举 IMAGE、BUFFER、MATERIAL、MESH。Java 每项含 `private final int m_protocol_code`，构造仅 enum 初始化时写。`getProtocolCode()` 返回显式映射；`fromProtocolCode(int protocolCode)` 使用完整 switch，未知值返回受控错误，不按数组下标取 enum。计划初值 IMAGE=1、BUFFER=2、MATERIAL=3、MESH=4，仅用于新协议；不是重分配旧 BECS section/kind 数值。

Shader 资产不是图内可读写叶子，Sampler/Pipeline/Descriptor 是对象生命周期；加速结构在光追阶段增加独立可跟踪 kind，届时版本/能力同时升级，不把它伪装为普通 Image。枚举实例与类装载同寿命，无 close。

## 4. ExecutionIdentity.java / ExecutionIdentity.hpp

| 字段 | 类型与初始条件 | 职责与有效期 |
| --- | --- | --- |
| `m_graph_identifier` | `long >0` | 图的稳定身份，不能用 JSON hash 代替唯一实例身份 |
| `m_definition_revision` | `long >0` | 此次选择的图定义版本 |
| `m_execution_sequence` | `long >0` | runtime 内不回绕的本次执行序号，重规划候选使用新序号 |
| `m_view_identifier` | `long >=0` | 摄像机/视图身份；0 只允许声明为无视图的离屏工作 |

构造方法验证域；四个 `getGraphIdentifier/getDefinitionRevision/getExecutionSequence/getViewIdentifier`；`equals/hashCode/toString` 同 ResourceHandle 的规则。它不拥有 FramePlan，不包含 frame slot、swapchain image 或 history slot。执行退休后可保留在诊断记录中。新 execution 创建失败不退回已发出的序号，避免旧异步回执命中新候选。

Native 镜像四个 `uint64_t`，反序列化检查 Java 正数域；无需 atomic，因为发布后不可变。

## 5. CompletionToken.java / CompletionToken.hpp

| 字段 | 类型与条件 | 语义 |
| --- | --- | --- |
| `m_device_generation` | `long >0` | 对应那次设备生命期；设备丢失后不能等待“新设备同值 token” |
| `m_queue_identifier` | `int >=0` | 本 runtime 受控队列编号，不能直接当 queue family index |
| `m_submission_sequence` | `long >0` | 该队列成功接受提交的序号；已预留但未接受的编号不得构造成业务 token |

构造并不能凭空授权用户制造有效 token；公开值可用于测试/解码，`CompletionTracker` 仍验证来源及已接受范围。提供三个只读 `get...()`、`equals/hashCode/toString`。

`boolean isSameQueue(CompletionToken other)` 同时检查 device generation 与 queue id。`long compareWithinQueue(CompletionToken other)`：不同域抛 `IllegalArgumentException`；相同域使用 `Long.compare`，不能相减避免溢出。不同 queue 的两个 token 不存在天然大小关系；资源退休保存各 queue 最大实际使用序号。

Native `CompletionToken` 是值，不拥有 VkFence/VkSemaphore。句柄与 fence 循环归 `CompletionTracker`。不能因为 Java wrapper 回收、fence 被 reset、frame slot 复用而改变已发 token 的完成事实。设备丢失按状态返回，不永远等待普通完成。

测试：跨设备同序号不相等；跨队列 compare 拒绝；未接受 token 查询拒绝；大序号比较无溢出；相同队列已完成序号的历史查询在 fence 复用后仍为完成。

## 6. RenderingErrorCode.java / RenderingErrorCode.hpp

枚举值见 SharedContracts 的完整列表，每项显式 `m_protocol_code`、`m_is_retryable_before_submission`。从1起稳定分配新协议错误码；SUCCESS 是传输层状态0，不作为失败对象的 error code。CANCELLED 与 DEVICE_LOST 不能归一成 INTERNAL_FAILURE。

NOT_READY明确追加为code18，m_is_retryable_before_submission=false；它只表示readCompletedOutput等非阻塞读取尚无完成结果，调用方等真实进度后可再次读取，不能据此重新Prepare或重复submit。09传输status NOT_READY与本错误码是不同字段，显式映射而非数值强转。

`getProtocolCode()`、`isRetryableBeforeSubmission()`、`fromProtocolCode(int)`。是否允许重规划还依赖预算、阶段和资源副作用；retryable=true 不是无界重试许可。DOMAIN 特有的 `m_detail` 不能驱动控制流，使用枚举和结构化数据。

建议 retryable：BUDGET_EXCEEDED/ALLOCATION_FAILED/PIPELINE_FAILED 在具备已声明 fallback 时才由调用者选择；STALE_HANDLE、INVALID_RANGE、UNDECLARED_ACCESS、DEPENDENCY_CYCLE 是设计/输入错误，不在 Worker 静默重试。

## 7. RenderingFailure.java 与 RenderingOperationException.java

`RenderingFailure` 字段精确见 SharedContracts；`m_operation_name` 不能为空白，`m_detail` 可为空串，`m_cause` 可空；passIdentifier >=0。实例无可变字段，故可以通过完成队列发布给 coordinator。Throwable 仅留 Java 慢路径，Native 返回结构化 status/detail bytes 后由 Java 构造包装异常。

方法：构造校验；`getErrorCode/getExecutionIdentity/getPassIdentifier/getResourceHandle/getOperationName/getDetail/getCause` 逐字段返回；`String formatDiagnostic()` 输出带身份链的有界文本，截断超长输入字符串，不输出 Native 内存内容或不受控 Shader blob；不实现将失败按 message equality 合并的逻辑。

`RenderingOperationException extends Exception`：唯一字段 `private final RenderingFailure m_failure`，构造 `RenderingOperationException(RenderingFailure failure)` 用 failure 的格式化信息与 cause 初始化父类；`getFailure()` 返回原实例。不复写 stack trace 为成功状态。图侧可定义 `GraphValidationException` 这一有意义子类；不得为每种 enum 再造一个无附加语义异常类。

Native 对应 `RenderingFailure.hpp` 不持 Java Throwable，保存 errorCode、execution identity（presence bit）、pass id、resource handle（presence bit）、固定容量 operation/detail 或 interned诊断索引。通过 `std::expected<Value, RenderingFailure>` 传播。跨 `extern "C"` 捕获 `std::bad_alloc` 与所有其他异常并归一成已定义状态，不让 C++ 异常穿界。

## 8. RenderingLimits.java

此类型由用户配置经构造校验后归 runtime 持有，执行开始时捕获同一对象；热更新 limits 产生新对象，仅影响未来执行。默认值是开发基线，不是硬件上限或性能承诺。

| 字段（均 `private final`） | 类型 / 默认 | 消费者与溢出策略 |
| --- | --- | --- |
| `m_maximum_pass_count` | int / 512 | Compiler；超限拒绝，不截断图 |
| `m_maximum_resource_count` | int / 65536 | registry/FramePlan；容量预估使用 checked multiply |
| `m_maximum_resource_access_count` | int / 262144 | 规范化/访问表；集合展开后检查，不仅检查原始声明；getter `getMaximumResourceAccessCount()` |
| `m_maximum_resource_partition_count` | int / 65536 | buffer端点分区及image aspect/mip/layer分区笛卡尔积；getter `getMaximumResourcePartitionCount()`；超限返回BUDGET_EXCEEDED，不能把partial覆盖当全部初始化 |
| `m_maximum_task_count` | int / 16384 | TaskBuilder；无界对象数必须分批或受控失败 |
| `m_maximum_upload_byte_count` | long / 268435456 | Upload staging；每执行上限，超限时推迟非必需流式资源 |
| `m_maximum_command_byte_count` | long / 67108864 | Java writer + Native copy；拒绝长度溢出与重叠 |
| `m_maximum_in_flight_execution_count` | int / 3 | FrameCoordinator/Native runtime；不是 history 图片固定数量 |
| `m_maximum_replan_attempt_count` | int / 2 | Prepare/Realize fallback；超过即显式取消 |
| `m_maximum_history_version_count` | int / 8 | history 选择新存储或推迟；不得覆盖未提交 reader |
| `m_maximum_asset_dependency_depth` | int / 128 | loader cycle/depth diagnostics；显式栈防 Java stack overflow |
| `m_maximum_retired_byte_count` | long / 536870912 | backing退休压力；先drain/降预算，不能提前free |

构造参数逐项全称 camelCase，验证正数；byte 限制 <= Long.MAX_VALUE，计数乘结构大小不超过 native/Java目标最大分配；inFlight<=historyVersionCount 不作为绝对条件，因为可串行复用历史，但默认保证有余量。每字段对应 `getMaximumPassCount` 等只读方法，不能通过 map 查魔法字符串。

`RenderingLimits createDevelopmentDefaults()` 是静态工厂，无 mutable singleton。`RenderingLimits withInFlightExecutionCount(int count)` 如需提供，复制所有其他字段并走完整构造，不原地改旧配置。其他 with 方法不预先泛滥创建，确有配置入口时按相同规则增加。

测试逐边界：0、负数、最大合法值、展开后超限、乘法溢出、计数合法但byte预算不够、提高限制不改变旧执行。

## 9. FormatCapabilities.java 与 DeviceCapabilities.java

两个类型都是 Native 实际启用能力查询的不可变 Java 表示；不能用物理设备“支持”代替逻辑设备“已经启用”。由 runtime 创建成功时返回，device generation 换代时旧对象失效用于新执行。

`FormatCapabilities` 字段：`int m_format_code`（中立格式码）、`long m_supported_usage_bits`（真实 tiling/usage能力）、`int m_supported_sample_count_bits`、`boolean m_is_filterable`、`boolean m_is_comparison_sampled`。构造无GPU调用；位集合未认识位拒绝。方法 `getFormatCode/getSupportedUsageBits/getSupportedSampleCountBits/isFilterable/isComparisonSampled`；`supports(long requiredUsageBits, int sampleCount)` 只做位包含检查，未知/非单bit sampleCount返回false；最终 imageCreate仍须具体能力验证。

`DeviceCapabilities` 字段：

| 字段 | 类型 / 初值来源 | 责任 |
| --- | --- | --- |
| `m_device_generation` | long >0 / Native | 与所有 resource/completion tokens匹配 |
| `m_graphics_queue_identifier` | int / Native注册表 | 默认统一提交队列 |
| `m_graphics_queue_operation_bits` | long /实际queue flags映射 | graphics/compute/transfer真实能力；不假定graphics必含compute |
| `m_maximum_image_dimension` | int /设备limits | 基线2D资源上限；3D独立详细规格按资源模块校验 |
| `m_maximum_color_attachment_count` | int | GBuffer布局合法性 |
| `m_maximum_storage_buffer_range` | long | 参数/对象存储缓冲范围 |
| `m_uniform_buffer_offset_alignment` | long，正2幂 | Uniform slice对齐；storage对齐另字段 |
| `m_storage_buffer_offset_alignment` | long，正2幂 | Storage slice对齐 |
| `m_is_dynamic_rendering_enabled` | boolean | 首条graphics基线必须true，否则拒绝运行 |
| `m_is_synchronization_two_enabled` | boolean | false走被验证的legacy barrier映射，不截断高位 |
| `m_is_buffer_device_address_enabled` | boolean | vertex pulling/既有push地址路径能力门 |
| `m_is_descriptor_indexing_enabled` | boolean | 普通descriptor不依赖此项 |
| `m_is_timeline_semaphore_enabled` | boolean | 初版fence-backed completion不要求 |
| `m_is_ray_tracing_enabled` | boolean | 各关联特性均启用才true；false使用显式关闭RT分支 |
| `m_format_capabilities` | `Map<Integer,FormatCapabilities>` /防御复制 | 查询具体格式；只在准备/编译使用，Worker用预解析表 |

方法完整集：构造；每标量 `get...` / 每boolean `is...`（与字段去掉m_后语义一致）；`FormatCapabilities requireFormat(int formatCode) throws RenderingOperationException` 未登记格式报UNSUPPORTED_CAPABILITY；`void requireQueueOperations(long requiredOperationBits)` 检查集合包含；`void requireSameDevice(long deviceGeneration)` 拒绝混代；`Map<Integer,FormatCapabilities> getFormatCapabilities()` 返回不可变快照，无live map。

禁止仅用扩展名字符串判断feature已经开启。Mod真实enabled feature传递与Native核验由后端章节负责，主渲染图只消费本对象。多队列扩展增加显式QueueCapabilities列表，不复用queueIdentifier来存queueFamilyIndex。

## 10. CancellationToken.java

单字段 `private final AtomicBoolean m_is_cancellation_requested = new AtomicBoolean(false)`；构造实例归一次Execution。`requestCancellation()` 调用 `compareAndSet(false,true)` 返回是否第一次请求；`isCancellationRequested()` 调用 acquire可见的get；无reset方法。任务在可中断边界检查，不能在Vulkan begin/end之间任意丢弃已暴露为成功的结果。

作用仅为停止尚未执行的CPU工作和阻止后续submit。已提交GPU工作继续受completion与租约保护；不能把token触发当成driver已取消。测试重复取消幂等、任务开始前取消、排队后取消、录制中取消、提交后取消、close等待每已接受任务报告终态。

## 11. CheckedArithmetic.java

无实例字段，私有无参构造；集中checked大小计算，避免每模块另写不同alignUp。

| 方法 | 实现与失败语义 |
| --- | --- |
| `long addByteCounts(long leftByteCount, long rightByteCount)` | 先拒绝负数，再 `Math.addExact`；上溢转边界校验错误 |
| `long multiplyByteCount(long elementCount, long elementByteSize)` | 非负，Math.multiplyExact；不先cast到int |
| `long alignByteOffset(long byteOffset, long byteAlignment)` | alignment>0且2幂；checkedAdd(offset,alignment-1)后mask；验证结果>=offset |
| `void requireContainedRange(long capacityByteCount, long byteOffset, long byteCount)` | 检查0<=offset<=capacity，0<=count<=capacity-offset；禁止offset+count先溢出 |
| `int requireIntegerCount(long count)` | 0<=count<=Integer.MAX_VALUE再cast；不得截断 |

Native对应 `CheckedArithmetic.hpp` 为同名自由函数集合，使用 `std::expected<uint64_t,RenderingFailure>`；禁止无检查 `size_t` 转 `uint32_t`。测试两个边界加数、0长度、2幂与非2幂对齐、接近Long.MAX_VALUE、不同size_t平台长度拒绝。

## 12. CloseableLease.java

接口，无字段：`boolean isOpen()`、`void close()`（覆盖AutoCloseable，不throw checked）、`ExecutionIdentity getExecutionIdentity()`（可由非执行级lease的具体契约定义不可用，优先别让资产lease实现本接口）。本接口仅用于执行级CPU持有者，不能替代资产引用或GPU完成。

具体 FrameResourceView/执行快照lease实现 `close` 时消费本方引用一次；底层可产生结构化异步诊断，但不得第二次decrement。构造后关闭前可被规定线程访问；是否跨线程须由实现字段表明确。没有 `finalize`。Cleaner仅可在诊断构建报告泄漏或提交安全的延迟释放请求，不能直接调用driver破坏线程/设备生命周期。

## 13. AccessMode与Native值镜像

新增 `Core/src/main/java/BarriEww/Core/Rendering/Foundation/AccessMode.java`、`Native/include/BarriEww/Rendering/Foundation/AccessMode.hpp`。Java enum为READ(1)、WRITE(2)、READ_WRITE(3)，字段private final int m_protocol_code，构造仅enum内部；`getProtocolCode()`返回显式值，`includesRead()`为READ或READ_WRITE，`includesWrite()`为WRITE或READ_WRITE；`fromProtocolCode(int protocolCode)`switch1/2/3，其余IllegalArgumentException，不用ordinal。Native同3值、`includesRead/accessModeFromProtocolCode`等函数完整camelCase，unknown返回受检失败。不可变、无资源所有权、任意线程读；各使用点可显式switch，不能按数值大小猜包含关系。

Native基础镜像头文件完整清单：ResourceHandle.hpp、ResourceHandleHash.hpp、ResourceKind.hpp、ExecutionIdentity.hpp、ExecutionIdentityHash.hpp、CompletionToken.hpp、RenderingErrorCode.hpp、RenderingFailure.hpp、RenderingLimits.hpp、FormatCapabilities.hpp、DeviceCapabilities.hpp、CheckedArithmetic.hpp、AccessMode.hpp；01范围另有ResourceRange.hpp、ResourceRangeKind.hpp、ImageAspect.hpp。所有值字段与Java语义一致，宽度遵循09（C++不能默认size_t等于wire宽度），复杂方法按本章算法实现，纯值构造/getters/hash/checked算术可inline；如超出短方法则增加同名.cpp并注册。Native不镜像Java Throwable/Thread/AutoCloseable/CancellationToken，已有Execution取消状态归08。

Native新增 `Foundation/ExecutionIdentityHash.hpp`：无成员，`std::size_t operator()(const ExecutionIdentity& executionIdentity) const noexcept`混合graphIdentifier、definitionRevision、executionSequence、viewIdentifier四个完整字段；和ResourceHandleHash同样只作进程内容器桶索引，unordered_map相等比较仍比较全部字段。测试同executionSequence不同graph/view不会被当相同key、强制hash碰撞仍正确。不能只hash序列然后用hash值充当identity。`Foundation/RenderingLimits.hpp`镜像Java12项限制语义；09 RuntimeCreateInfo额外的receipt/descriptor/barrier容量属于Native创建配置，不在这里另造重复Java限制集。

## 14. 公共测试与实现次序

先实现 ResourceKind/Handle、ExecutionIdentity、CompletionToken、error、checked arithmetic，再实现limits/capabilities/取消。测试文件按生产类型命名 `ResourceHandleTests.java` 等；Native值对象用 `Native/tests/Rendering/FoundationTests.cpp`（纯值的强相关测试聚合，不把生产类型合并）。

完成门：所有构造非法值案例、无回绕identity、线程可见性、跨语言数值上限一致、无record隐式命名、无平台指针泄漏、getter不分配native内存。语义接口通过后，后续模块才可引用；不能先给所有方法返回0等占位。
