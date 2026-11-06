# RenderGraph、Pass 定义与帧计划编译

配套 PlantUML：[Pass 与资源模型](diagrams/rendered/ResourceModel.svg) · [流程与依赖](diagrams/rendered/RenderingPipeline.svg) · [全部图与源码](diagrams/README.md)。图展示目标设计，不改变实现状态。

> 目标架构。资源字段含义见 [ResourcesAndAccess](ResourcesAndAccess.md)，运行顺序见 [FrameLifecycle](FrameLifecycle.md)。

## 1. 责任边界

RenderGraph 定义本次场景的资源数据流，负责验证、顺序、无用工作裁剪、资源生命周期、队列及同步计划。它不决定每个物体如何画，不拥有 Material 资产内容，不在图编译阶段强制生成可跨帧复用的 GPU 命令。

图编译可以在当前帧运行，因为光源、资源成员和访问可能动态变化。静态图特化和 FramePlan 缓存仍允许；基线执行不得依赖缓存命中。

## 2. 定义模型

以下为语言无关示意，不是源代码布局或 ABI：

```text
GraphDefinition
  definitionIdentifier, definitionVersion
  passNodes: ordered collection<RDGPassNode>
  resourceNodes: collection<ResourceNode>
  explicitOrderConstraints
  exportedResources, capabilityRequirements

RDGPassNode
  passIdentifier, name
  renderingDescription: RenderingDescription
  executionDomain, sideEffectPolicy

RenderingDescription
  readResources: list<ResourceAccess>
  writeResources: list<ResourceAccess>
  executionHelper: PassExecutionHelper
  attachmentConfiguration, queuePreference
```

读列表与写列表同级。`ReadWrite` 是对同一资源及重叠范围同时声明读与写，规范化时合并其访问效果；可以提供便捷 API，但不能产生两个不同逻辑资源身份。

attachmentConfiguration 描述颜色/深度角色、slot、load/store、clear、范围等。访问列表说明依赖，附件配置说明绘制作用域，两者必须一致。将资源列入 writeResources 不会自动决定 MRT slot 或深度比较方式。

executionDomain 表示 Graphics/Compute/Transfer 等语义需求；queuePreference 是调度倾向。实际队列来自所选设备构建变体和能力。一个逻辑 Pass 不等于 Vulkan render pass，也不必等于一个 command buffer 或一次 submit。

## 3. 定义图与执行图

GraphDefinition 持久保存用户配置，可含“所有阴影结果”这样的符号集合。Prepare 生成当前执行的 PreparedPass 数据及资源成员，Freeze 将其转换成可分析的执行图。

一条逻辑 Shadow Pass 可以对应多个阴影视图 Drawer。只要资源访问和内部顺序可由该节点保守表达，就不必为每个光源创建 Graph Pass。若用户需要不同视图独立异步调度，可在 Prepare 阶段显式展开为多个执行节点；新增节点仍需稳定身份、合法访问和无环依赖。

第一版不要求任意图变换、自动分裂每个 draw 或完全增量编译。支持固定定义顺序、动态资源集合和每帧重新分析即可覆盖当前核心需求。

## 4. 编译输入与输出

输入必须包括冻结的节点、成员与访问，显式顺序，导入/持久资源入口状态与同步交接，输出根与侧效果，能力约束，以及影响任务/附件兼容性的配置。物理地址还未要求可用。

FramePlan 至少包含：

| 字段组 | 内容 |
| --- | --- |
| 身份 | graph/definition/execution 版本、输入访问签名 |
| 存活工作 | 未裁剪 Pass、顺序与执行域 |
| 资源 | canonical 叶子身份、范围、描述和 ownership policy |
| 依赖 | GPU 数据边、显式排序边及外部等待 |
| 生命周期 | 首次/最后使用、并发使用关系、持久/导入例外 |
| 物理需求 | 分配规格、可复用候选、禁止别名条件 |
| 同步 | usage 状态迁移、队列转移、跨帧及跨队列等待 |
| 执行契约 | 允许的访问、任务工作组、附件初始化与收尾 |
| 输出 | GraphOutput 或离屏导出资源的最终状态与生产者 |

FramePlan 不包含强制预录命令矩阵。之后的资源解析结果与命令结果独立存储，避免把不同失效原因绑成一个缓存。

## 5. 编译步骤

1. **规范化**：展开 ResourceNode 集合、Material 中需要追踪的资源和 View，保留范围并合并重复访问。
2. **校验**：句柄有效性、类型/用途/格式/容量、附件与访问一致性、输入是否初始化、队列能力。
3. **建立依赖**：处理读写 hazard 与显式顺序，构建有向图。
4. **识别输出和副作用**：GraphOutput、persistent 写入、readback、外部 SDK 等为可见效果根。
5. **裁剪**：移除没有可见效果且没有存活消费者的 Pass；不把写外部资源当成可随意消除的临时写。
6. **调度**：在合法依赖下形成确定顺序，允许无依赖工作并行。保留透明绘制等节点内顺序约束。
7. **生命周期与复用**：确定存活区间及异步重叠；将描述/使用需求交给统一物理层。
8. **同步计划**：为状态变化、读写 hazard、跨队列与外部资源交接生成中立同步描述。
9. **输出计划与诊断**：冻结结果，记录裁剪/依赖理由及不可缓存输入。

错误必须能指出 Pass、Resource、范围和来源 Material/View。不要到驱动层只剩一个裸句柄才报告“布局不匹配”。

## 6. 多写者与顺序基线

第一版使用定义/展开后的稳定顺序消歧，不强制资源 SSA 化。用户显式依赖与该顺序冲突时报告环或不一致，不悄悄选择另一份数据。

对某个资源的重叠范围，概念算法是：

```text
lastWriter = none
readersSinceLastWrite = empty
for each surviving access in deterministic pass order:
    if access reads:
        depend on lastWriter, or require initialized external input
    if access writes:
        depend on lastWriter
        depend on readersSinceLastWrite
        lastWriter = currentPass
        clear readersSinceLastWrite
    else if access reads:
        append currentPass to readersSinceLastWrite
```

实际实现需排除同一 Pass 自边、合并 ReadWrite、按范围追踪，并处理被裁剪节点。读写边分别覆盖 RAW、WAR、WAW；不是只有“写后读”才需要顺序。部分写不能被当成整个资源已初始化。

同一 Pass 内有多个有序阶段的资源 hazard，必须由可分析的子阶段表达，或拆分 Pass。单个 ReadWrite 标签不能证明同一 attachment 同时采样合法，也不能代替具体 API 的 feedback loop 能力与同步规则。

## 7. 资源初始化、附件和空工作

新建资源默认内容未定义。读之前必须有覆盖对应范围的写入、clear、导入有效内容或明确 fallback。首次 attachment 的 Load 只有存在有效内容才合法；store discard 后的后续读取不合法。

零个 RenderObject 不等于 Pass 可直接不执行。如果 GBuffer 被后续读取，clear 仍可能必须执行。helper 在 Prepare 提供输出有效性规则；任务执行层保证一次正确的 clear/store，不因并行 Drawer 重复清空附件。

动态场景中没有阴影请求时，可在 Freeze 前返回默认有效纹理或声明无阴影分支，并相应修改消费者依赖。

## 8. 生命周期、物理复用与别名

图内 transient 资源从首次有效使用到最后依赖完成存活。图顺序中的“最后 Pass”不足以证明异步 compute 已完成；复用必须以 happens-before 关系为依据。

普通池复用与内存别名是不同优化。第一版可关闭同帧别名，仍保证正确。若启用，描述、usage、alignment、memory type、队列并发关系及初始内容规则必须满足后端要求；图/物理层共同知道别名，不能在后端偷偷把并发资源映射到同一存储。

Persistent、imported 资源的跨帧生命期由外部 owner 与物理层协作。图只获得本次使用租约，不能因本图最后一次读就销毁外部资源。

## 9. dirty 与计划缓存

缓存键至少区分定义版本、展开成员/访问范围、资源描述、附件配置、能力/队列要求、输出与侧效果策略。外部资源当前状态和等待 token 可以是每次提交的新输入，不因静态计划复用而省略。

复用逻辑计划时，必须重新实例化导入资源入口 layout、queue ownership 和跨帧 RAW/WAR/WAW 关系，再映射到当前物理对象。不能直接沿用旧 BarrierBatch，也不能仅替换一个等待 token 就认为所有入口状态相同。

材质常量数值变了但访问及布局不变，不必改变图计划。资源集合增减通常需要重新规范化访问与生命期。物理句柄换代而逻辑描述/访问不变，可以复用逻辑分析，但需要重新解析绑定并失效有关命令缓存。

不以 dirty 单独判断缓存有效，也不要求第一版实现完整的差分编译。可用“所有变化都重新编译计划，分配器仍复用物理对象”的正确基线。

## 10. 验证项目

- 读未初始化资源、Load 无初值、discard 后读取必须拒绝。
- 同一纹理通过 Material/View 引用时，依赖正确合并。
- RAW/WAR/WAW、不同范围与 ReadWrite 不产生漏边或自环。
- ResourceNode 增减后消费者访问与生命周期同步更新。
- async compute 尚未完成的资源不得提前复用。
- 带副作用的 Pass、history 写入不因没有普通输出消费者被错误裁剪。
- 改变物理 generation 时图计划可复用，但旧绑定不能泄露到新任务。
- 无缓存基线与优化路径产生等价的资源效果和画面。
