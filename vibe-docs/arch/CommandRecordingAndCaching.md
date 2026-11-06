# 命令生成、BECS 运输与局部缓存

配套 PlantUML：[独立缓存与失效](diagrams/rendered/CommandCaching.svg) · [全部图与源码](diagrams/README.md)。图展示目标设计，不改变实现状态。

> 状态：2026-11-05 目标架构。解除 RenderGraph 级强制预录制约束，不改变现有 BECS 字节格式或 FFM Version 1。
> 关联：[RenderGraph](RenderGraph.md)、[帧生命周期](FrameLifecycle.md)、[任务调度](TaskSchedulingAndSynchronization.md)、[迁移与验证](MigrationAndValidation.md)。

## 1. 核心决策

RenderGraph 规定工作与资源之间的依赖，不要求所有工作在加载期录成可永久复用的 GPU 命令。当前帧可以依据场景重新生成任务、命令流和 command buffer。

命令缓存是 Drawer、RenderExecutor 或后端录制器可以采用的局部优化。只有能够证明命令及其引用环境仍合法时才复用，缓存未命中时正常重新生成/录制。动态录制是架构支持的执行方式，不需要先穷举所有变体，也不是只能用于 UI 的最后手段。

保留的性能原则是：已知且稳定的信息尽早解析、预计算或特化；只有当前帧才知道的信息在当前帧处理。不能把运行时光源、对象集合或资源 residency 假定为 bake 时已知。

## 2. 必须区分的四种产物

| 产物 | 输入 | 输出 | 有效期与职责 |
| --- | --- | --- | --- |
| 静态图/类型编译结果 | 图模板、节点类型、固定接口、shader 布局 | 校验后的模板、代码生成产物、解析好的调用入口 | 直到模板/实现/能力契约变化 |
| FramePlan | Prepare 后冻结的访问关系、资源描述、动态工作需求 | 依赖、生命周期、资源实现需求、队列与同步计划 | 绑定本次执行的输入和计划代际 |
| RenderTask / BECS 等命令表达 | FrameResourceView、场景快照、Drawer 选择 | 具体绘制、dispatch、copy、barrier 等批量命令 | 绑定引用表、输入内存及其版本 |
| RHI command buffer | 合法命令表达、实际资源与录制环境 | 可供某种队列提交的后端命令 | 受 command pool、资源、绑定及GPU使用状态共同约束 |

“图编译完成”不意味着 GPU command buffer 已录制。“命令流字节相同”不意味着其引用的物理对象相同。“逻辑资源句柄相同”也不保证旧命令仍可执行。

FramePlan 本身可缓存，但这是图分析结果的缓存，与 command buffer 缓存分开计量和失效。资源映射变化可能只使绑定失效；资源读写关系变化则会使相关分析结果失效。

## 3. 常规动态录制路径

```text
Prepare 全部相关 Pass
    -> 冻结需求与访问
    -> FramePlan 分析
    -> 物理解析与绑定
    -> Drawer 生成任务
    -> worker 编码命令表达 / 录制 RHI command buffer
    -> 统一提交
```

Java 侧可以把一批任务编码为连续的 BECS 命令流，通过批量 FFM 交给 Native 录制。Native 实现的 Drawer/编码器也可以在受控内部接口上直接使用录制能力。最终扩展 ABI 和具体分工由相应实现增量定义，本架构不创建新的 native callback 约定。

FFM 调用次数应随录制批次/工作组增长，而非强制逐 draw 调用；不再承诺任意动态场景每帧总调用数恒为 O(1)。命令流仍保持扁平、已决策的操作序列，图依赖与场景选择不交给 opcode 解释器反向推断。

动态任务描述和命令流应使用预留的帧存储、批量写入和worker本地暂存。允许动态工作不意味着允许每个对象都触发 heap allocation、符号查询、反射或争用全局锁。

## 4. BECS 的兼容边界

### 4.1 已有规范保持不变

BECS/BECM 的流头、命令头、opcode、table、槽位编码、字节序与版本规则以 [CommandStreamFormat](../spec/CommandStreamFormat.md) 为准。本文不扩大当前解析器支持的 opcode，也不把新的 FramePlan、Task 或资源句柄直接塞入旧 reserved 字段。

原有静态 module load、materialization 和录制路径可以继续使用。未来动态流提交、增量 table 更新、batch retirement token 等需要新的跨边界契约时，应新增并验证相应版本化 API；不能把当前 load 函数文档改名后假定它已成为每帧任务入口。

逻辑资源句柄与 BECS 槽位不同：前者属于引擎逻辑资源身份，后者属于某个命令表达及其引用表。编码层负责把当前 FrameResourceView 映射到相应槽位；槽位只能在其 table/version 所限定的范围内使用。

### 4.2 校验不随“曾经加载过”自动继承

校验建立的信任绑定到具体字节、表内容、版本和引用边界。已经校验一次的静态流可以在字节及引用约束不变时被信任；新生成或被修改的动态流是新的输入。

第一版可采用每批完整校验后冻结的保守方式。以后可优化为：

- 已校验不可变命令模板，加具有固定 schema 和范围约束的动态参数区。
- 受控 writer 在构造时保证布局，并在发布点完成必要的边界及资源引用校验。
- 只重验确实发生变化的部分，同时保留完整的不可变性与版本证明。

这些是可选优化，必须有证据证明等价。不能以 Release 模式“零检查”为由，直接信任上次校验后被任意改写的新命令字节。

校验通过后至 Native 消费结束期间，字节与引用表不可并发修改。Native 若异步保留 Java MemorySegment，必须显式约定所有权和完成回执，不能沿用现有同步借用接口的生命周期假设。

## 5. 局部缓存的类型

| 缓存层次 | 可以保存 | 主要失效原因 |
| --- | --- | --- |
| DrawPacket 模板 | 固定绘制结构、shader用途、参数布局 | 几何绘制范围、shader接口或对象用途变化 |
| 命令流模板 | 固定opcode与明确可更新的参数槽 | 布局、槽表结构、命令数量或ABI变化 |
| 绑定缓存 | 某资源版本组合对应的 descriptor/bindless 绑定 | 图像view、buffer范围、sampler、layout或代际变化 |
| Pipeline缓存 | shader与固定渲染状态对应的pipeline | shader版本、附件格式、采样数、状态或设备变化 |
| RHI命令缓存 | 完整且满足复用条件的command buffer | 被捕获的物理句柄、参数、范围、录制上下文或对象寿命变化 |

这些缓存可以独立命中。pipeline 命中不意味着 command buffer 必须命中；命令缓存未命中也不意味着重新创建全部资源。

## 6. 缓存有效性与 key

每个命令缓存条目至少保存有效性凭据，具体 key 由编码策略声明，不能只用 RenderObject ID 或 Pass 名称。

| 维度 | 需要考虑的信息 |
| --- | --- |
| 实现 | Drawer/RenderExecutor 实现版本、编码schema、后端及能力变体 |
| shader/pipeline | shader版本、选中用途/variant、pipeline layout、固定状态 |
| rendering scope | 附件格式、采样数、view mask、load/store、render area；直接捕获的附件/view身份 |
| 几何 | 顶点/索引buffer代际、地址或offset、draw范围、拓扑、indirect参数位置 |
| 资源绑定 | descriptor或bindless槽位版本、image view、sampler、buffer slice、动态offset |
| 命令内嵌参数 | push constants、viewport/scissor、直接draw数量等实际录入值 |
| 顺序 | 工作组/排序位置变化是否影响可插入性，透明工作尤需明确 |
| command buffer环境 | pool/device代际、primary/secondary类型、inheritance及录制/复用标志 |
| 生命周期 | 所有被捕获对象的lease，最后GPU使用token及可再次提交状态 |

绑定了稳定buffer地址、通过indirect读取动态数据的命令，不一定因buffer内容变化而失效；但数据更新必须满足同步和在途帧隔离。直接录入命令的参数发生变化则需要重录或使用事先明确的合法间接化方式。

不允许通过任意修改已录 command buffer 字节来“修补命令”。后端不提供可移植的此类能力。重新编码高层命令模板与重新录制对应 GPU 命令，是受支持的更新方式。

## 7. 缓存状态机与所有权

```text
Absent -> Building -> Ready -> InUse
Ready/InUse -> Invalidated -> Retiring -> Released
InUse -> Ready 仅在该录制对象允许再次复用且使用约束满足时成立
```

缓存拥有录制结果与被捕获资源的引用，提交系统登记实际使用 token。失效使条目不能服务新请求，但不立即销毁仍在 GPU 使用的资源。相同逻辑对象可以同时存在新旧两个缓存代际。

command buffer 的 reset、重新录制和释放不得发生在不允许的 pending 状态。若希望同一条目供多个在途帧使用，必须满足后端并发提交规则，并保证命令捕获的绑定与数据在这些帧间合法；第一版可使用每帧槽独立条目以简化证明。

缓存要有容量预算与回收策略。只看最近使用帧不能证明可销毁，驱逐仍需等待实际completion token。缓存统计至少区分 lookup、hit、miss、rebuild、eviction 和失效原因，避免高失效率缓存反而增加CPU成本。

## 8. 与 dirty 的关系

ResourceNode dirty 是需求解析入口，不能直接等价为“所有命令缓存失效”，也不能仅触发 descriptor 分配而忽略图依赖。

示例：

1. 阴影请求从3个增加到5个：访问列表/工作组改变，重新分析相关图计划；原3个独立视图的局部命令是否复用由其key判断。
2. atlas 物理图像不变但分配区域改变：资源依赖可能不变，viewport、shadow metadata与命令内嵌值可能变化。
3. 材质粗糙度写入稳定的本帧buffer区间：通常只更新数据，descriptor/pipeline不变；如果offset嵌入命令且帧槽不同，缓存必须区分。
4. 纹理扩容导致物理view变化：逻辑句柄稳定，绑定缓存和捕获旧view的命令失效；旧帧引用仍要保留。
5. shader热更新：接口不兼容时重建布局与pipeline，并重新准备受影响访问；不能只重录命令继续用旧layout。

## 9. Presentation 局部预录继续成立

ADR-0006 的世界图输出与 presentation 单一交接点保持有效。固定的呈现尾段可以按 `(frameSlot, swapchainImageIndex)` 缓存 primary，世界图提供当前有效的工作命令与output image交接信息。

世界图新增动态任务不要求 presentation 同时变成可编程图；presentation 使用预录矩阵也不要求世界图命令全部预录。若尾段捕获的output view、宿主图像或其他引用换代，只使相关尾段缓存重建并按GPU完成退休。

现有 Version 1 presentation 接口的固定语义仍以专项规约为准。新的动态世界任务如何进入已有submit路径，需要后续实现明确接入，本文不把计划描述当成已存在的函数能力。

## 10. FFM 与性能约束

- native symbol、MethodHandle和FunctionDescriptor在binding创建或代码生成阶段固定，动态任务数量不能成为逐帧symbol lookup的理由。
- 可能遍历可变长命令、分配、调用driver或等待的录制批量调用，不能仅因频繁就标记critical。按[FFM规约](../spec/FfmBinding.md)证明并固定调用属性。
- pipeline创建、shader编译、资源扩容等准备工作从逐draw录制循环分离；首次未命中需有显式等待、fallback或延迟策略。
- 动态路径也使用批量编码、稳定布局、frame arena与预留容量；统计性能时分别测Prepare、图分析、任务构建、编码、native录制、提交和GPU执行。
- 不以“缓存命中率应当很高”代替测量。复杂场景逐帧变化较大时，完整动态录制可以是更合适的默认方式。

## 11. 验证清单

- 禁用所有命令缓存后，动态阴影与GBuffer正确运行，证明缓存不是正确性前提。
- shader、材质纹理、物理backing、view、附件格式、viewport和对象顺序分别变化时，失效范围符合捕获语义。
- 仅buffer内容合法更新时，证明允许命中的缓存仍读取到正确帧数据。
- 缓存被驱逐但仍在GPU使用，资源直到真实完成后才销毁。
- 新生成的命令流不能继承不相关旧流的校验状态；校验后篡改被阻止或重新校验。
- 多worker共用只读模板但各自输出动态流，不发生字节、槽表或arena竞态。
- cache miss不会触发逐对象native symbol查找或非法critical调用。
- presentation尾段缓存命中与世界图动态录制可以独立变化。
- 现有BECS黄金字节、Version 1 ABI和静态module路径保持原有行为；新增接口另行版本化验证。
