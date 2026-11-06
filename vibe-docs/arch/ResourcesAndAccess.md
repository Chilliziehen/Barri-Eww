# 逻辑资源、集合与访问声明

配套 PlantUML：[逻辑访问模型](diagrams/rendered/ResourceModel.svg) · [变化与失效](diagrams/rendered/ResourceChanges.svg) · [全部图与源码](diagrams/README.md)。图展示目标设计，不改变实现状态。

> 本文是图、材质和统一物理层共享的资源契约。配合 [GPUResourceManager](GPUResourceManager.md) 和 [MaterialSystem](MaterialSystem.md)。

## 1. 逻辑句柄与物理句柄

逻辑句柄是类型化身份，概念上包含 registry/namespace、slot 和 generation。具体位宽待实现规格确定，本次不规定 wire format。generation 防止删除后槽位复用使旧 handle 指向新对象；物理 backing generation 与这个身份 generation 不同。

资源 resize、驻留迁移或重新分配可以保留逻辑身份，更新物理 generation。销毁逻辑资源并重用 registry slot 必须使旧逻辑句柄失效。句柄不能通过名字相同就被视为同一资源。

叶子资源包括 Image、Buffer；View 是叶子身份和子资源范围的派生引用。Material、Mesh、集合可以是组合逻辑对象，其 GPU 表示展开为叶子资源。统一 registry 允许不同类别，但解析必须类型检查。

## 2. ResourceNode

```text
ResourceNode
  nodeIdentifier
  resourceKind: single | collection
  definition / resourceDescriptions
  logicalMembers: list<LogicalResourceHandle>
  memberMetadata
  updateState
  ownershipPolicy
  providerIdentifier
```

`logicalMembers` 是所有者提出的 List<Resource> 在逻辑层的表达；不存正在运行帧的裸 RHI 对象。`memberMetadata` 可以描述 light/view 到集合成员、atlas rect、array layer 的映射。位置索引不是长期身份，删除中间光源后不能让旧索引自动指向其他光源。

定义态 ResourceNode 可以跨帧保持；Freeze 生成本次成员视图。集合增减、规格变化都通过编辑入口记录。共同引用这个集合的 Pass 在同一执行中获得一致成员快照。

`providerIdentifier` 指定谁有权更新集合。其他 helper 可以读集合或提出需求；不允许多个 helper 无协调地替换同一 mutable list。

## 3. ResourceAccess

| 字段 | 含义 |
| --- | --- |
| resourceReference | 逻辑叶子、View 或可展开集合引用 |
| accessMode | Read、Write、ReadWrite；与所属列表一致 |
| usage | Sampled、ColorAttachment、DepthAttachment、Storage、Vertex、Index、Indirect、Transfer 等 |
| scope | 整体、集合成员选择、image aspect/mip/layer、buffer offset/size |
| executionStages | 需要时描述 Shader/transfer 等阶段；可由 usage 和 Pass 推导 |
| initializationPolicy | 必须已有内容、clear、完整覆盖、允许的 fallback |
| externalContract | imported 状态/owner/就绪与退出状态等关联 |

第一版可以保守地使用整个资源或整个集合范围，但必须知道这种选择减少并行度；不能宣称实现了尚未追踪的细粒度同步。范围单位必须明确，buffer 以 byte 描述，image 以子资源范围描述，atlas rect 不能天然当成独立 image layout 状态。

附件 load/store、clear 值及 MRT 槽位由 RenderingDescription 的附件配置表达，访问声明与其进行一致性校验。ReadWrite 只是效果描述，实际操作是否合法仍依后端用途规则验证。

## 4. 集合访问与展开

支持两类选择：读取整个集合；按稳定成员 key 或明确范围选择子集。Freeze 后将它们展开为 canonical 叶子访问。

```text
ShadowResults
  light:A/view:0 -> Image X, layer 0
  light:A/view:1 -> Image X, layer 1
  light:B/view:0 -> Image Y
```

Shadow Pass 对这些范围写，Lighting Pass 对同一资源读。若多个请求映射到同一 atlas image，不要伪装成互不相干的 image。可以以一个保守 atlas 写入作用域组织多个 Drawer；将区域并行细化需独立验证附件操作和后端同步。

集合排序可以为稳定分配或批处理调整，但 key 到 index 的元数据必须与纹理绑定在同一快照发布。不能只替换纹理数组而保留上一帧 shader 索引表。

## 5. 哪些资源进入图

所有需要图决定依赖、状态或生命期的资源都必须可见，不以文件来源或是否材质纹理来区分。

| 类型 | 所有权 | 图中的表达 |
| --- | --- | --- |
| 临时 GBuffer/HDR/深度 | 图的逻辑使用期限，物理层分配 | 创建/读写/最终使用 |
| history/持久阴影 | PersistentResourceManager | 每次导入使用租约及跨帧依赖 |
| 本帧 compute 生成顶点/间接参数 | 对应逻辑 owner | Producer 写、draw 的 Vertex/Indirect 读 |
| Material 引用本帧反射纹理 | 纹理资源 owner | 展开为所属 Pass 对纹理的读取 |
| 已就绪且只读的资产贴图/mesh | AssetSystem 与物理层 | 可通过统一外部只读资源域表达，或逐一导入 |
| 图内上传的资产 | AssetSystem 与物理层 | 上传写与消费读必须可见 |
| CPU Material/Shader 配置对象 | AssetSystem | 非 GPU 数据流叶子；展开相关资源 |
| Pipeline/Sampler/Descriptor 对象 | 后端缓存 | 绑定与对象生命期管理，不伪装成有内容读写的 image |
| Swapchain/宿主 GUI | 当前 presentation | 当前 ADR-0006 世界图外，由 GraphOutput 交接 |

图外只读域必须保证上传已完成或等待被接入、入口状态合法、执行期间不被覆盖、物理对象保持存活。若资源状态由图独占追踪，就必须登记其使用，不能同时让它完全不可见。

Bindless 只改变 shader 寻址方式，不消除依赖。无法列出精确索引时，可以声明保守的可达集合；集合内有图写入资源仍须建立依赖。不能以“shader 自己选择”绕过访问声明。

## 6. imported 资源交接

导入记录包括逻辑身份、物理借用关系、描述与 usage、范围、入口状态、所属队列/外部 producer completion、允许访问、期望出口状态及释放回调/租约规则。

同一外部对象被多个路径导入时必须规范化成共同资源身份，或者登记 alias/view 关系。内部可以保留每图局部 handle，但必须能反查 canonical identity。导入不同 handle 并不意味着不存在 hazard。

Borrowed Image 的内存释放由宿主 owner 决定，物理层仅释放自己创建的 View/绑定等派生对象，并在宿主销毁前完成 detach。没有有效同步交接时应拒绝消费，不能猜测“看起来上一帧已完成”。

## 7. dirty 与更新签名

用户入口可以只有一个 `MarkDirty()`。内部可通过修订计数与签名比较区分影响；本目录不强制每个用户维护多套 bool。

| 变化 | 需要更新的计划 |
| --- | --- |
| 参数数值 | 数据上传和内容版本；布局相同可保持绑定 |
| 集合成员或访问范围 | 规范化访问、依赖、生命期 |
| 资源规格 | 分配需求、附件兼容性、可能的 Pipeline |
| 物理句柄/BufferSlice 移动 | FrameResourceView、Descriptor、引用句柄的命令缓存 |
| Shader/layout | 材质 GPU 表示、Pipeline/Descriptor，可能资源访问 |
| 外部当前状态/完成 token | 本次同步与提交接入 |

dirty 不表示内容已经初始化，不表示 GPU 已完成，不表示需要重画的全部条件。一个成员不变的动态阴影图仍可每帧绘制；一个刚创建而没有 producer 的干净纹理也仍不可读取。

编辑作用域记录修改，提交成功后产生新 revision；Freeze 捕获并确认处理到该 revision。后来的更新继续 pending。Worker 不清共享 dirty，也不遍历可变定义列表。

## 8. 内容、身份与物理版本

至少在语义上区分：逻辑身份 generation、定义/成员 revision、内容或资产版本、物理 backing generation、执行快照标识、GPU completion token。它们不一定分别占一套整数，但不能在逻辑上用一个“frame number”替代所有概念。

允许逻辑身份不变而换物理 backing；允许内容变化而 backing 不变；允许同一内容版本被多个帧只读；允许 Material 的不同版本在在途帧同时存活。物理复用需保证所有活跃 CPU/GPU 租约已满足条件。

## 9. 状态错误与验证

- 逻辑句柄 generation/type 不匹配：在 Freeze/Resolve 报错，不能把无效 handle 转成默认槽位。
- 集合成员为空：由资源契约决定默认纹理、禁用 Pass 或合法零工作，不能无条件视为成功写入。
- 两个写提供者争用同一集合：拒绝或要求显式合并策略。
- 范围越界/对齐不匹配：解析前拒绝。
- 访问已退休物理版本：拒绝新租约，保留已有在途租约直到完成。
- 任务真实访问超过冻结集合：诊断构建中校验；可信 Release 路径也不能依赖这种未定义行为正确运行。

验证要覆盖集合增减、同资源多 View、不同 Material 共享纹理、buffer 部分重叠、bindless 保守集合、外部上传交接以及 generation 复用。
