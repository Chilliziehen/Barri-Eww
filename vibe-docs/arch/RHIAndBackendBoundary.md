# RHI、Native 后端与跨语言边界

配套 PlantUML：[模块与呈现边界](diagrams/rendered/ModuleBoundaries.svg) · [统一物理层](diagrams/rendered/ResourceRealization.svg) · [全部图与源码](diagrams/README.md)。图展示目标设计，不改变实现状态。

> 状态：2026-11-05 目标设计。RHI 是统一物理资源与执行能力的边界名称，本文不宣称仓库已实现完整 RHI、FramePlan 或任务提交 API。
> 关联：[架构总览](ArchitectureOverview.md)、[GPU资源管理](GPUResourceManager.md)、[绑定与Pipeline](BindingAndPipeline.md)、[命令录制](CommandRecordingAndCaching.md)。

## 1. 层次与职责

```text
资产 / 场景 / 持久资源 / RenderGraph / 用户 helper 与 Drawer
                         │ 逻辑身份、描述、访问和工作意图
                         ▼
                 GPUResourceManager
                         │ 物理实现、驻留、lease、代际
                         ▼
             RHI 资源 / 绑定 / 命令 / 提交接口
                         │ 后端类型化句柄和操作
                         ▼
              Vulkan 后端及平台呈现适配
```

| 层 | 必须负责 | 不负责 |
| --- | --- | --- |
| RenderGraph | 当前执行的逻辑访问依赖、资源生命周期及同步需求 | 持有任意平台裸指针、替代资产加载器 |
| GPUResourceManager | 逻辑资源到GPU表示、池化/分配、代际与安全退休 | 决定场景画什么、替代Pass依赖分析 |
| RHI | 类型化物理对象、描述校验、录制与队列操作的统一契约 | 解释Material资产业务含义、推断未声明的图访问 |
| Vulkan后端 | 将RHI请求落为Vulkan对象与命令，遵循设备和同步规则 | 隐式改变shader用途、重新遍历场景 |
| Presentation适配 | 宿主窗口/设备交接、swapchain、GUI合成、acquire/present | 迫使可移植世界图依赖Minecraft内部窗口资源 |

统一物理资源层可以接纳 Material 等组合逻辑资源；RHI 看到的是该组合最终使用的 buffer、image、view、sampler、pipeline 和绑定。Material 的资产字段不会直接成为 `VkImage` 的替代物。

## 2. 物理句柄与对象类型

### 2.1 句柄语义

RHI handle 是类型化的不透明引用，至少能区分资源类型和所属设备/实现代际。它不是持久资产ID，也不是保证永不复用的跨进程地址。销毁后旧handle不能继续解析为新对象。

逻辑句柄稳定性由GPUResourceManager提供。物理backing重建时，逻辑句柄可以保持不变，但当前帧的resolved view与历史帧的resolved view引用不同backing。

不要求RHI handle必须与Vulkan原生handle具有相同位宽或布局。C ABI中使用的整数/opaque address必须由专门的versioned边界定义，不能把内部C++类型直接暴露给Java。

### 2.2 基础物理对象

| 对象 | 描述所需信息 |
| --- | --- |
| Image | extent、format、维度、mip/layer数量、采样数、usage、内存需求、所有权 |
| ImageView | 所属image、format解释、aspect、mip/layer范围和view类型 |
| Buffer | byteSize、usage、内存/映射需求、对齐及可选地址能力 |
| BufferSlice | 所属buffer、offset、size、对齐和访问范围 |
| Sampler | 过滤、寻址、比较和LOD等不可变采样状态 |
| BindingLayout / BindingSet | shader接口布局及具体资源版本组合 |
| Pipeline | shader程序、布局、固定状态及渲染附件兼容信息 |
| CommandPool / CommandBuffer | 线程/帧槽所属、队列能力、录制状态和使用token |
| CompletionToken | 后端可等待的GPU完成事实，含队列/代际或等价身份 |

Ray-Tracing加速结构、shader binding table等未来对象应沿同样的描述、访问与生命周期协议扩展。本文不等于当前Vulkan/BECS已支持这些功能；能力和ABI落地需独立验证。

### 2.3 创建描述和实际能力

创建前根据本次访问合并所需usage，检查格式、采样数、尺寸、对齐及设备能力。物理image创建后，新增其原先不支持的usage不能仅通过修改逻辑描述生效；需选择已有兼容backing或创建新代际。

RHI必须验证物理对象能够满足请求。外部导入的image尤其不能由本引擎补加usage。失败应返回不兼容信息，由Prepare决定fallback或取消，而非发出非法命令。

BuildSystem决定构建中包含哪些后端/功能实现；初始化时查询实际device limits并校验所需能力是合法性验证。该验证不等同于擅自引入一个每draw运行时切换后端的分支。

## 3. 资源所有权

### 3.1 Owned、Borrowed与View

| 对象来源 | 创建/销毁责任 | 引擎必须保证 |
| --- | --- | --- |
| 引擎创建的image/buffer | GPUResourceManager经RHI创建并按所有权销毁 | 引用计数/lease、GPU完成和池化条件满足后回收 |
| 外部借用的image/buffer | 原所有者负责底层销毁 | 借用期限内不越界使用，宿主销毁前释放相关view/descriptor/命令引用 |
| 为借用资源创建的view/绑定 | 本引擎负责自己创建的对象 | view寿命被底层资源借用期限约束 |
| 子分配BufferSlice | buffer owner负责底层，分配器负责区间 | 区间复用不早于最后CPU/GPU使用完成 |

“图导入”和“物理借用”不是同义词。图导入一个TAA image时，图不拥有它，但它仍可能由本引擎的持久资源系统拥有；宿主GUI image则是整个引擎都不拥有的借用对象。

资源池保留对象只表示可复用，不表示可以忽略GPU完成。重新利用同一内存区间给另一个逻辑资源时，也要满足图生命周期、实际提交顺序和后端别名约束。

### 3.2 导入契约

导入接口至少需要：外部身份/代际、实际描述、所有权、当前可接续的状态与队列归属、readiness token或等价同步约定、使用结束后的状态要求，以及释放/换代通知方式。

仅传一个非零handle不足以证明资源可用。若外部上传或渲染尚未完成，图必须等待外部生产者；本帧使用后如宿主仍要继续访问，也要履行输出状态与同步交接。

同一外部物理对象导入为多个逻辑别名时，必须注册共同的底层身份及范围，使图分析看到重叠访问。不能通过创建两个handle绕过资源冲突检测。

## 4. 状态跟踪与屏障落地

### 4.1 语义层与后端层

ResourceAccess表达采样读、storage读写、颜色/深度附件、传输、间接参数、顶点/索引等用途及范围。FramePlan据此确定执行依赖和资源状态需求；RHI/Vulkan后端将它们变为具体stage/access/layout和必要的queue-family操作。

后端不能仅凭Write/Read两个布尔值正确生成全部状态转换，因此用途、范围和队列信息是访问契约的一部分。相同逻辑资源的不同view必须归一到实际底层子资源；无精细跟踪能力时可保守扩大范围，但不能缩小实际访问。

### 4.2 状态推进时机

录制命令只形成计划，不代表GPU状态已经改变。后端需要区分：

- 已知的外部输入状态；
- 当前提交链预期达到的状态及其readiness token；
- 已经完成的GPU工作所确认的可回收状态。

未提交的FramePlan被取消时，不得把其尾部布局写成后续计划的事实。只有提交被接受后，后续计划才可通过相应等待关系接续它的预期输出。提交失败、外部换代或device loss需要使对应状态记录失效。

### 4.3 跨队列与跨帧

不同队列间依赖必须由GPU可见的同步表示，必要时进行所有权转移。FrameResourceView稳定并不保证其内容已经就绪；它需要同时提供或关联生产者readiness。

资源销毁与内存复用依赖最后使用的全部completion token。frameSlot可复用、Java方法返回、worker录制结束都不是通用的GPU完成证明。

## 5. Core、Native、Mod、Editor的落点

| 模块 | 新架构目标职责 |
| --- | --- |
| Core | 图模板与FramePlan分析、开发者扩展编排、逻辑资源/资产的上层契约、BECS写侧、FFM绑定；可对稳定部分进行代码生成 |
| Native | RHI/Vulkan物理对象、原生分配/驻留、绑定与pipeline实现、命令录制、任务执行设施、提交/同步/退休、presentation |
| Mod | 宿主生命周期接入、场景提取适配、宿主借用资源及呈现交接；复用Core而不另造图编译器 |
| Editor | 图及节点配置、资产引用和扩展类型选择；产出可校验的数据而非随意执行的闭包 |

逻辑GPUResourceManager可以跨Core/Native分为一套协调后的前后端：Core持有逻辑描述与计划身份，Native持有物理owner和完成事实。不能各自维护彼此不一致的资源身份/代际，并寄望裸handle相等来修正。

具体任务编码由Java还是Native执行，需按扩展实现、数据位置和FFM成本设计。允许高层Java helper生成批量工作，不意味着每个Native worker必须反向upcall任意Java对象。扩展语言、注册接口和异步任务ABI在实现增量中定案。

## 6. FFM运输与内存生命周期

### 6.1 原则

- 使用固定宽度标量、明确布局、版本化记录和opaque owner，不跨边界传C++容器、Java对象或未声明生命周期的指针。
- BECS作为批量命令运输的一种既有表达继续有效，格式以§9为准；新增动态计划不隐式修改已有字节布局。
- native symbol与MethodHandle提前解析，当前帧资源变化通过数据/owner版本表达，不触发重新链接符号。
- 分配、driver调用、可变长遍历或等待的入口按non-critical处理；只有满足FFM规约证明条件的入口才可标critical。
- 异常在边界内收敛为明确状态，不能穿越Java↔Native边界。

### 6.2 同步借用与异步持有

| 运输方式 | 必须约定的生命周期 |
| --- | --- |
| Native在调用内读完全部字节 | 调用期间Java段有效；返回后Native不留pointer/view |
| Native返回前复制到自有内存 | 复制完成后Java输入可释放；Native副本按任务/帧生命周期释放 |
| Native异步引用Java段 | 必须有明确持有者、跨线程Arena策略和CPU消费完成回执；不能沿用同步接口 |
| GPU使用该段对应的上传内存 | 还需GPU完成/区间退休协议，CPU消费回执不够 |

现有P19校验接口是同步借用，不承担后三种语义。未来任务提交若需要异步持有，必须定义独立接口和测试。

### 6.3 ABI演进

已有Version 1 symbol、布局与含义不原位breaking修改。未来FramePlan提交、动态引用表和任务完成回执可能需要新版本或新symbol，本次文档不提前分配opcode/section编号或复用reserved字段。

现有实现中没有的功能，要在迁移文档中标为目标能力，不能因设计图出现一个模块就宣布接口可用。

## 7. Presentation边界保持独立

ADR-0006规定世界图产出output image；presentation持有swapchain、宿主GUI图像导入、合成与acquire/present。该边界继续成立。

统一资源层可以为presentation提供内部物理对象管理，但这不自动把swapchain与宿主GUI加入世界图的RenderingDescription或BECS资源表。

GraphOutput交接包含本帧对应的output资源、描述、最终状态和完成/提交关系；已固化编码形式以§9.17为准。
世界图与presentation的primary拼接是已批准设计，当前Native提交入口仍是单个command buffer，
批量拼接与动态图交接须后续实现。动态世界命令不取消合法同步需求，也不能据本设计直接调用不存在的接口。

固定presentation尾段可以缓存预录矩阵，这是特定路径的设计策略；当前clear路径仍逐帧录制。
输出或宿主资源代际变化时，使捕获其句柄的尾段失效，并按换代/借用契约退休。
不能因为presentation能预录，就要求所有世界图命令也必须预录。

standalone、Minecraft宿主与离屏测试可以采用不同presentation适配，但消费相同的世界图输出契约。未来是否把呈现做成第二张图属于独立决策。

## 8. 错误模型与停机

| 错误类别 | 处理层与要求 |
| --- | --- |
| 描述/用途/格式不兼容 | 准备/解析阶段返回语义错误，带逻辑句柄和实际能力 |
| 物理分配失败 | 资源管理器回滚本次未发布分配；不破坏历史帧映射 |
| pipeline/绑定不兼容 | 停止相关任务发布或使用预先声明的fallback |
| 录制失败 | 不发布半成品command buffer；保留可诊断的task/pass上下文 |
| submit失败 | 区分已接受与未接受提交，按后端状态处理，不伪造completion |
| device loss | 停止新工作，失效该device代际；按后端允许的清理路径处理，不等待永远不会满足的普通帧完成条件 |
| 外部资源提前换代 | 拒绝新引用，执行宿主交接/取消流程，不能继续使用旧借用handle |

正常停机顺序：停止生产新计划，取消/完成CPU任务，停止新submit，等待或按设备状态处理在途GPU工作，销毁命令/绑定/view与owned资源，解除borrowed引用，销毁runtime，最后由原所有者销毁device/surface等借用基础对象。

## 9. 验证清单

- 同一逻辑资源换物理backing后，旧帧继续读取旧代际，新帧读新代际。
- 不同view和BufferSlice指向同一底层资源时，重叠范围被识别。
- 外部资源描述与请求usage不兼容时，在录制前拒绝。
- 只录制但未提交的状态转换不污染后续资源状态。
- 跨队列上传后采样、跨帧history读取具有正确GPU等待与状态交接。
- 借用资源不会被引擎销毁，依赖它的view/descriptor在宿主销毁前退出使用。
- 新任务运输的Arena生命周期覆盖CPU异步消费，上传区间覆盖GPU消费。
- Version 1 ABI与既有BECS格式保持二进制兼容，动态功能不冒充旧接口既有能力。
- 离屏世界图测试不需要伪造Minecraft GUI或swapchain资源。
- device loss、取消、资源换代和正常退出分别有不会死锁/越权释放的清理路径。
