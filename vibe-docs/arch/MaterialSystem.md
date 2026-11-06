# 材质系统与 BERenderMaterial

配套 PlantUML：[材质与复合表示](diagrams/rendered/MaterialAssets.svg) · [多物体与 Shader](diagrams/rendered/ObjectDrawing.svg) · [全部图与源码](diagrams/README.md)。图展示目标设计，不改变实现状态。

> 状态：2026-11-05 总体架构设计，定义语义和职责，不代表类、shader 格式或材质文件格式已实现。
> 关联：[资产](AssetSystem.md)、[资源访问](ResourcesAndAccess.md)、[物理解析](GPUResourceManager.md)、[绑定](BindingAndPipeline.md)。

## 1. 材质在总体架构中的位置

`BERenderMaterial` 是资产，用于描述对象如何着色及其需要的数据。RenderObject 持有 MaterialHandle 或实例引用，
PassExecutionHelper 根据当前 Pass 与场景选择 Drawer，Drawer 选择匹配的 shader 实现、构造最终绘制工作。
RenderGraph 分析资源访问，不负责逐个解释材质颜色、选择光照模型或切换 Vulkan pipeline。

材质系统负责参数、纹理通道、shader 用途、渲染状态、共享/覆盖、版本与 GPU 表示需求。它不决定所有物体的
绘制顺序、不为每个物体建立独立 RenderGraph，也不自行分配 VkDescriptorPool 或直接提交 GPU 命令。
同一个 Pass 可以包含多个 Material、shader variant 和 pipeline，只要它们满足该 Pass 的附件、输出与访问契约。

## 2. 资产描述

| 概念字段 | 说明 |
| --- | --- |
| `materialIdentifier` | 资产系统中的稳定身份 |
| `shaderReference` | Shader 资产及用途入口引用 |
| `parameterSchema` | 参数名称、类型、默认值、范围与 GPU 布局接口身份 |
| `parameterValues` | 标量、向量、矩阵等实际值 |
| `textureChannels` | 通道语义、资源引用、view 范围、sampler 需求 |
| `featureValues` | 影响 shader variant 或动态分支的配置，二者需区分 |
| `renderStateOverrides` | 被该 shader/Pass 允许的深度、混合、剔除等覆盖 |
| `supportedPassUsages` | Shadow、Depth、GBuffer、Forward 等支持情况 |
| `renderClassification` | 不透明、alpha-test、透明等绘制分类 |
| `contentVersion` / `interfaceVersion` | 内容更新与接口布局更新的独立判据 |

字段是设计模型，不规定一定使用字典、对象反射或特定二进制格式。可静态确定的参数偏移与 shader 布局在相应
编译/加载阶段确定；逐 draw 使用已经解析的稠密表示，避免按字符串查找属性。

材质参数影响范围要明确。例如 cutoff 数值改变主要影响参数内容，透明模式改变可能同时影响 pipeline、排序、
参与 Pass 和资源访问。不能把所有属性都视为只更新一块 uniform 的无结构变化。

## 3. 纹理通道的三种引用

| 引用方式 | 例子 | 解析时机 |
| --- | --- | --- |
| 资产纹理引用 | BaseColor、Normal、Roughness | Prepare 取得资产版本和驻留需求 |
| 运行时逻辑资源引用 | 动态视频纹理、程序生成纹理 | Prepare 查询逻辑资源与 producer 依赖 |
| 帧语义槽位 | SceneColor、ReflectionColor、ShadowCollection | helper 在当前 Pass 环境中注入 |

长寿命 Material 不保存上一帧的局部图索引、RHI 原始句柄或 descriptor index。帧语义槽位的 schema 可以长期存在，
槽位指向的具体逻辑资源由本次执行决定。缺少必需槽位时 Prepare 失败；可选槽位必须有明确默认资源和访问语义。

每个通道至少说明纹理维度、采样/存储用途、需要的 view 范围、sampler 要求，以及是否允许缺省。
ReadWrite storage image 与普通 sampled texture 不能仅因都叫“贴图”而共享错误的绑定和同步声明。
动态资源数组需要给出本次执行可访问集合或保守覆盖范围；shader 从 bindless heap 取索引不会使依赖自动可见。

## 4. 共享材质、实例与 per-object 数据

| 层次 | 适合保存 | 修改影响 |
| --- | --- | --- |
| BERenderMaterial 资产 | shader、默认参数、纹理通道、默认状态 | 所有引用该版本的未来使用 |
| MaterialInstance | 对共享资产的参数/纹理/允许状态覆盖 | 该实例的未来使用 |
| RenderObject 数据 | 变换、对象标识、实例颜色、几何范围等 | 当前对象/实例 |

覆盖解析采用确定的优先级：shader/schema 默认值 → Material 值 → MaterialInstance 覆盖 → 明确允许的
per-object 覆盖。Pass 全局数据（相机、光照表）使用独立频率域，不能因同名属性被材质意外覆盖。
冲突字段和不允许的覆盖需要在 Prepare 校验，不依赖绑定顺序的偶然结果。

实例化可以共享参数模板和纹理引用，不要求深拷贝资产或 GPU Image。对象每帧变化的 transform 不应迫使共享
Material 版本每帧变化。反过来，用户明确修改共享 Material 时，应正确通知所有依赖它的未来帧。

## 5. Pass 与 shader 实现匹配

Drawer 根据 Pass 用途、Material 支持情况、几何布局、质量配置、附件格式和设备能力选择实现。
例如同一 Material 的 Shadow 实现可以只执行顶点变换和 alpha-test，GBuffer 实现输出材质属性，Forward 实现执行光照。
它们可以共享数据，也可以只需要不同的通道子集；资源声明应基于实际所选用途，或保守覆盖所有可能访问。

不支持某个用途时有三种明确结果：

1. 按该 Pass 的规则跳过对象，例如不投射阴影的对象。
2. 使用已声明且兼容的 fallback 实现。
3. 视为配置错误并取消依赖它的工作。

不得在 Worker 才发现 shader 无此 Pass，再临时创建不在计划里的纹理或改写读写列表。
多个对象使用不同 shader 不影响它们共用一个 GBuffer Pass，但每个 shader 都必须满足输出附件数量、格式兼容性、
数据编码与后续 Lighting Pass 的解释契约。只绑定同一组 images 并不足以证明不同 shader 可以互换。

## 6. 从 Material 到本帧 GPU 表示

处理顺序如下：

1. 从资产快照取得 Material/Shader 内容版本，并合并实例与对象允许的覆盖。
2. 根据 Pass 用途选择 shader 实现、variant 与绑定接口，取得实际需要的资源集合。
3. 解析帧语义槽位，将需要图追踪的资源加入 `RenderingDescription` 的逻辑访问列表。
4. 图分析生命周期和依赖，统一资源层建立参数存储与纹理驻留。
5. 绑定系统建立可复用或本帧专用的绑定表示。
6. 生成只读 `ResolvedMaterial`，由 Drawer/RenderTask 引用。

`ResolvedMaterial` 的概念内容包括：Material 内容版本、所选 shader/接口版本、参数 BufferSlice、解析后的纹理
与 sampler、绑定布局身份及绑定版本，以及需要时的 pipeline 请求结果。它是组合视图，不是另一份资产文件。

参数 buffer 可以按材质、分帧 slab 或其他布局组织，实际算法在实现阶段选择；必须保留 parent buffer、offset、size、
版本和在途使用信息。参数更新涉及的上传、host-write 可见性或 copy 工作由同步系统表达，不能因为数据很小而省略。

## 7. 图依赖展开

Material 的资产依赖和图资源访问是两层关系。资产依赖回答“加载这份材质需要哪些内容”，图访问回答“这个 Pass
执行所选实现时，会读写哪些 GPU 数据”。例如 Material 可以包含一张只被 Forward 使用的纹理，Shadow 用途未必需要它。

若主场景 Material 读取 ReflectionPass 的输出，主场景 Pass 必须声明对该输出逻辑 TextureHandle 的读取。
即使多个 Material 通过不同槽位引用该纹理，图也必须归并到相同规范身份。允许提供 `ReadMaterialResources`
这样的高级声明，但其结果必须展开为可分析的叶子资源访问，不能留下一个隐藏真实读写的 MaterialHandle。

外部已驻留且只读的资产纹理可以由资源系统承担状态/完成/保活责任，不要求用户手写每张贴图的图节点；
该优化必须有明确外部契约。图是唯一状态跟踪者的实现，则仍需自动登记这些资源，详见 [ResourcesAndAccess](ResourcesAndAccess.md)。

## 8. 更新与失效矩阵

| 变化 | 必须考虑的更新 |
| --- | --- |
| 普通参数值 | 参数内容、上传计划；依赖数值的局部命令缓存 |
| TextureHandle 改变 | 资源访问集合、驻留需求、descriptor/绑定版本 |
| 同一纹理物理重建 | view、descriptor、依赖物理句柄的命令缓存 |
| Shader 接口变化 | 参数布局迁移/重验证、descriptor layout、pipeline、任务缓存 |
| 编译期 feature 改变 | shader variant 与相应接口/依赖 |
| 不透明改透明 | 绘制列表、排序、深度/混合状态、参与 Pass |
| Frame semantic 变化 | 本帧资源访问及绑定，不永久修改资产引用 |

用户可使用简单编辑事务；材质系统内部比较内容、接口、依赖与渲染分类，产生相应失效通知。dirty 不是 GPU barrier，
也不表示整个 Material 对应的所有资源都必须重新分配。材质参数更新通常不会要求重建与它无关的 graph resources。

## 9. 多线程、热更新与缓存

材质编辑发生在控制侧或资产更新作业，发布完整版本。Prepare 取得不可变版本；BuildTasks 和 Worker 共享读取，
不能从可变资产对象临时取“最新 shader”与旧参数混用。旧版本在已录制和在途工作结束前保活。
并行 Drawer 可以使用不同的局部 scratch 来合并覆盖，避免修改共享 Material。可缓存用途解析、参数布局与资源依赖展开，
缓存键至少覆盖 Material/Shader 版本、用途和影响依赖的配置。

descriptor 缓存、pipeline 缓存与命令缓存分别拥有自己的兼容键。Material 内容未变化并不能保证命令缓存有效：
其使用的 render target、物理 view、frame slot、viewport 或几何资源都可能变化。详细规则见
[BindingAndPipeline](BindingAndPipeline.md) 与 [CommandRecordingAndCaching](CommandRecordingAndCaching.md)。

### 9.1 概念接口

| 操作 | 输入 | 输出与边界 |
| --- | --- | --- |
| `editMaterial(materialHandle)` | 资产/实例句柄 | 可提交的编辑事务，不立即改写在途快照 |
| `selectMaterialUsage(materialSnapshot, passUsage)` | 稳定材质版本、当前用途 | 所选实现或明确的 skip/fallback/error |
| `describeMaterialResources(materialUsage, semanticBindings)` | 用途、帧语义映射 | 逻辑叶子访问、参数需求、接口身份 |
| `resolveMaterial(materialUsage, frameResourceView)` | 已验证用途与本次资源视图 | 只读 ResolvedMaterial，不再增加图依赖 |
| `releaseMaterialInstance(materialInstanceHandle)` | 实例身份 | 撤销未来保留，在途版本交由资源层退休 |

这些是模块契约示意，不预先承诺类的方法签名或跨语言位置。接口输出应支持重复使用和批量处理，不能要求每个
RenderObject 都创建一份堆分配的 ResolvedMaterial；同一用途/版本/语义映射的解析结果可以在本帧共享。

## 10. 失败与降级

参数类型错误、缺失必需通道、shader 用途不匹配、输出 schema 不兼容、编译失败、纹理未就绪和分配失败都在任务
发布前处理。错误包含 Material 身份、版本、Pass、shader 用途和具体通道。热更新失败保留上一完整版本；若当前
Pass 已改变到旧版本不兼容，则不能强行沿用。fallback 也是普通声明资源与实现，需要符合相同的访问和生命周期规则。

设备能力降级可能改变 shader、资源格式和依赖，应在 Prepare/编译阶段确定并进入 FramePlan，不在 worker 的
逐 draw 路径以未知设备探测改变结构。平台/能力构建边界仍遵守工程规约。

## 11. 端到端例子与验收

例子：玻璃 Material 的 ReflectionColor 使用帧语义槽位。helper 在 Prepare 将槽位绑定到当前反射输出，
透明 Drawer 报告其读取并保留透明排序。图生成 Reflection 写到透明 Pass 读的依赖。资源层分配反射 image，
绑定系统生成材质 descriptor，Drawer 产出任务；若下一帧反射分辨率改变，则更新 backing/绑定，前一帧仍持有旧版本。

验收包括：共享材质编辑与实例覆盖；同一 shader 的不同用途访问；alpha-test 阴影需要 BaseColor alpha；
未声明反射读被拒绝；shader 热更新布局变更；多帧在飞时材质纹理更换；fallback 与 GBuffer schema 匹配；
bindless 数组访问集合完整；并行 Drawer 不互相污染属性；参数更新不导致无关 Image 重建。
