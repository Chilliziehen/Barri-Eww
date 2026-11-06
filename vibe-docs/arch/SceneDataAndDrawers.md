# 场景数据、PassExecutionHelper 与 Drawer

配套 PlantUML：[物体、材质与 Drawer](diagrams/rendered/ObjectDrawing.svg) · [动态阴影](diagrams/rendered/DynamicShadows.svg) · [全部图与源码](diagrams/README.md)。图展示目标设计，不改变实现状态。

> 状态：2026-11-05 总体架构修订的目标设计。本文件规定职责和接口语义，不表示已有同名实现。
> `Prepare`、`BuildTasks` 是阶段名称；最终 C++/Java 方法、字段和文件命名遵守工程规约。
> 关联：[帧生命周期](FrameLifecycle.md)、[资源访问](ResourcesAndAccess.md)、[材质系统](MaterialSystem.md)、[任务调度](TaskSchedulingAndSynchronization.md)。

## 1. 模块定位

场景系统提供“有什么可以绘制”，helper 决定“这个 Pass 当前需要做什么”，Drawer 决定“如何把这些工作变成任务”。三个问题分开后，阴影、GBuffer、透明物体、全屏后处理和 Compute 可以共用执行协议，而不必共用场景遍历算法。

| 对象 | 必须负责 | 不负责 |
| --- | --- | --- |
| 场景适配层 | 从宿主提取对象、相机、光源、几何和材质引用，形成有明确生命周期的场景视图 | 让 worker 直接访问任意 Minecraft 可变对象 |
| SceneSnapshot | 为一次帧计划提供稳定的场景身份和数据视图 | 物理 GPU 资源所有权、隐式更新图依赖 |
| RenderObject | 表示可绘制对象及其几何、材质槽、变换、可见性等信息 | 持有当前帧裸 GPU 句柄、直接提交队列 |
| PassExecutionHelper | 动态准备资源需求、配置 Drawer、收集访问关系、调用任务生成入口 | 自行完成 GPU 生命周期回收、在冻结后继续修改资源列表 |
| Drawer | 根据已解析资源、视图和场景数据生成 RenderTask | 绕过任务调度器提交 GPU 工作、隐式访问未声明的图资源 |
| RenderExecutor | 可选的具体绘制编码策略，例如某种几何/材质组合的任务编码器 | 成为每个对象必备的独占线程或 GPU submit 单位 |

`Drawer` 是任务生产者的通用名字。它可以遍历对象，也可以仅生成一次 Dispatch、一次拷贝或一次全屏绘制。实现不能要求所有 Drawer 都必须接收对象数组或调用 Draw。

## 2. 场景输入及其稳定性

### 2.1 SceneSnapshot 的概念字段

| 字段 | 含义与约束 |
| --- | --- |
| sceneGeneration | 区分世界重载、场景卸载和身份空间重置 |
| frameSequence | 关联本次采样的单调帧序号，不等同于可复用 frame slot |
| objectViews | 对象视图的连续范围或可分块只读索引 |
| cameraViews | 当前相机、投影、视口和历史有效性相关数据 |
| lightViews | 光源类型、变换、阴影设置和稳定光源身份 |
| spatialQueryView | 可选的只读空间索引、剔除数据和可见性结果 |
| assetVersionView | 本帧使用的材质、Mesh 等资产版本引用 |
| lifetimeLease | 保证 worker 读取期间快照及其间接引用仍有效的所有权凭据 |

“快照”是稳定性协议，不要求每帧复制整个世界。双缓冲、不可变块、引用计数版本和增量更新均可，只要它们提供相同的读稳定性。

快照必须在宿主允许的线程和时间点采集。宿主对象只允许主线程访问时，不能通过把指针传给 worker 来宣称完成了快照。引用的数组、Mesh 数据和材质实例也必须满足稳定性，而不仅是最外层对象数组不变。

### 2.2 RenderObject 的概念字段

| 字段 | 语义 |
| --- | --- |
| objectIdentifier / generation | 稳定对象身份与槽位复用校验 |
| geometryHandle | Mesh 或程序化几何资产的逻辑句柄 |
| geometryRange | submesh、索引区间、顶点区间等绘制选择 |
| materialSlots | 每个几何部分所用的 Material 或 MaterialInstance 逻辑句柄 |
| currentTransform / previousTransform | 当前与上一有效采样的变换；缺失历史时显式无效 |
| bounds | 当前剔除用包围信息，需覆盖动画、位移或保守扩张 |
| visibilityFlags / renderLayers | 对象参与相机、阴影和其他用途的声明 |
| instanceOverrides | 对象独有参数的稳定视图，不回写共享材质 |
| deformationInputs | 骨骼、蒙皮、形变等输入及相关资源引用 |

一个对象可以在多个 Pass 中使用不同 shader 实现：例如同一 Material 的 Shadow、Depth、GBuffer 和 Forward 实现。某个用途缺失时采用跳过、明确 fallback 或错误策略；策略由 helper/材质契约声明，不能偷偷用不兼容 shader 绘制。

## 3. helper 的两阶段协议

### 3.1 Prepare

输入是当前帧的场景快照、Pass 配置、能力信息、持久资源查询接口和本 Pass 的资源编辑接口。输出是更新后的 RenderingDescription、Drawer 配置、工作分组及准备阶段所需的诊断。

允许的工作：

1. 根据当前光源数、视口和效果开关决定资源数量与描述。
2. 请求逻辑资源、修改集合成员、声明读写用途和子资源范围。
3. 选择对象候选集、材质用途、shadow view 或其他工作组。
4. 查询资产可用性，选取已声明的 fallback，收集所选 shader 需要追踪的资源访问。
5. 配置 Drawer 及其稳定输入。Drawer 实例可复用，当前帧配置应与历史帧隔离。
6. 将发生变化的需求提交给描述编辑接口，由引擎标脏或比较签名。

不允许的工作：

- 向 GPU 提交命令或销毁仍可能被历史帧使用的 backing。
- 把暂存的资源列表作为可变引用交给已经开始的 worker。
- 依赖尚未获得的物理句柄来决定是否声明该资源本身。
- 在未声明外部副作用的情况下，通过 helper 的副作用阻止 Pass 被裁剪。

资源需求优先基于逻辑描述作出。实际资源分配在图分析后发生，避免给会被裁剪的工作提前分配 GPU 对象。

### 3.2 依赖收集的完整性

材质依赖可能来自资源槽位、关键字选中的 shader 实现、对象覆盖、几何形变或 GPU 间接参数。Prepare 必须将需要图追踪的实际访问收集到 RenderingDescription。

精确可见列表昂贵或只能稍后得到时，可以声明保守超集，再在 BuildTasks 中缩小对象集合。缩小集合不影响已有依赖的正确性；扩大到含新资源的对象集合则不能直接执行。此时必须在任务发布前重新准备和编译本次计划，或延迟到后续帧。

使用 bindless 表、GPU culling 或 GPU 生成绘制时，也需要声明可能被访问的资源集合/驻留集合及参数缓冲。descriptor index 本身不替代资源访问声明。

### 3.3 BuildTasks

输入是只读的 FramePlan、FrameResourceView、PreparedPassData 和 SceneSnapshot。输出是本 Pass 的 RenderTask 集合或批次。

设计级接口：

```text
Prepare(frameContext, descriptionEditor) -> PreparedPassData
BuildTasks(passExecutionContext, preparedPassData, taskBuilder) -> TaskBuildResult
```

`PassExecutionContext` 至少包含 Pass 身份、帧/计划身份、只读资源解析视图、允许的工作类型及任务输出接口。它不提供随意改变全局资源表或直接提交队列的能力。

BuildTasks 可以遍历、排序、分组并使用已准备的数据。它不能为当前计划新增隐藏的读写依赖、改变附件格式或解析到“最新的”另一代资源。若发现准备数据失效，应返回明确状态；不要让各 worker 竞相重新分配资源。

## 4. Drawer 的契约

### 4.1 Drawer 配置

| 字段 | 说明 |
| --- | --- |
| drawerTypeIdentifier | 注册实现的稳定类型身份，图数据只保存类型和配置 |
| passIdentifier / workGroupIdentifier | 工作所属 Pass 与可调度分组 |
| resourceBindings | 从本 Pass 已声明资源中选择的逻辑槽位或解析视图 |
| sceneSelection | 候选对象范围或可用查询视图，可为空 |
| renderingView | 相机/光源视图、viewport/scissor 和剔除参数 |
| materialPurpose | 本次需要的 shader 用途，例如 Shadow 或 GBuffer |
| orderingPolicy | 不透明可排序、透明保序、显式自定义顺序等 |
| taskGranularityPolicy | 按批次、对象区间、几何成本或固定工作组划分 |
| localCachePolicy | 是否尝试局部命令缓存，以及有效性凭据 |

资源绑定的来源只能是本次计划允许的解析结果。配置中可保留稳定逻辑句柄，但任务必须绑定当前计划的物理版本，并持有足够的生命周期引用。

### 4.2 任务产生方式

建议先产生轻量 DrawPacket 或等价数据，再合并为 RenderTask。DrawPacket 表示一次绘制意图；RenderTask 表示一个可调度的 CPU 工作单元；command buffer 和 queue submit 又是不同粒度。

一个 RenderTask 可以包含许多物体；一个物体也可能因材质槽、阴影面或几何分块产生多个绘制包。不得把“一对象、一线程任务、一 command buffer、一 submit”锁死为同一件事。

排序与批处理需保留语义：

- 不透明对象可按 pipeline/material/geometry 等状态优化，具体策略由 Drawer 决定。
- 透明对象的深度顺序由相应视图决定，任务完成顺序不能覆盖绘制顺序。
- 相同 shader 不代表材质完全等价；实例参数、裁剪条件和渲染状态参与兼容性判断。
- 同一 Material 的多个对象可共享参数及纹理绑定，对象覆盖保持独立。
- GPU-driven Drawer 可以只生成 culling Dispatch 和 indirect draw，但仍声明中间 buffer 的写读关系。

### 4.3 RenderExecutor 的可选地位

原讨论中的 RenderExecutor 可以作为 Drawer 内部的绘制策略：根据对象几何和材质用途编码绘制包，或复用某类对象的稳定命令片段。它不是图节点必须包含的额外层级。

实现可以让 Drawer 自己完成编码，也可以委托多个 RenderExecutor。局部预录缓存放在这个可证明稳定的范围，规则见 [命令录制与缓存](CommandRecordingAndCaching.md)。

## 5. 具体时序

### 5.1 阴影

1. Prepare 从光源快照生成 ShadowView：聚光灯通常一个视图，点光源可为六个面，方向光可为多个级联；不把“光源数量”当成“纹理数量”。
2. 为这些视图请求独立图像、array layer 或 atlas 区域，并建立 `lightIdentifier -> shadowView -> resource/range` 元数据。
3. 每个视图或一组兼容视图配置一个 Drawer，声明写入深度附件；必要的 alpha-test 材质纹理访问一并收集。
4. 图完成分析与物理解析。Drawer 获得确定的附件、viewport 和材质视图。
5. Drawer 使用光源视锥筛选场景投影物，产生批次任务。共享的场景空间索引可避免为每个光源完整扫描全部对象。
6. worker 完成 CPU 编码/录制，提交计划保证 Lighting 在相应阴影写入之后读取。

空光源列表的策略必须确定：跳过阴影生产并绑定已准备的默认资源，或保留有明确定义内容的空输出。不得把上一帧纹理偶然残留当作本帧有效结果。

### 5.2 GBuffer

1. Prepare 根据视口、格式和采样配置请求颜色附件、法线/材质附件、深度等资源。
2. 选择参与该用途的对象及材质实现，形成候选集和资源访问超集。
3. GBufferDrawer 获取固定附件与相机视图，按选定策略剔除、排序、分批。
4. 对每个批次生成任务；同一 Pass 可绑定不同材质的 shader/pipeline，但输出接口需与 GBuffer 附件契约兼容。
5. 没有对象时也要满足声明的 clear/load 和输出有效性，不能简单取消本应初始化附件的工作。

### 5.3 TAA、拷贝和 Ray-Tracing

TAA Drawer 读取当前颜色、深度、运动和有效历史，生成少量绘制或 Compute 任务，无需遍历 RenderObject。拷贝 Drawer 接收源目标及范围；Ray-Tracing Drawer 接收加速结构、shader 参数和输出。光追能力与 ABI 属独立实现增量，当前设计仅保留其任务语义入口。

## 6. 线程与扩展实现

Prepare 的资源编辑默认由帧协调线程串行提交。可以并行计算候选集或预算，但合并资源需求时必须确定顺序并检测冲突。不能让多个 helper 同时无锁修改同一个 ResourceNode 集合。

BuildTasks 可以并行执行于互不共享可变配置的 Drawer，或由 Drawer 产生并行子任务。实现需声明自身是否可重入；有可变缓存的 Drawer 应使用每帧/每 worker 存储或明确同步。

helper 和 Drawer 属于受控开发者扩展接口。最终 Java/native 实现接入与二进制插件 ABI 另行设计；本架构不要求把 Java 对象回调逐个带进 Native worker。TA 参数 DSL 的表达力限制仍由 ADR-0005 管理，不因引入开发者 Drawer 接口而自动扩大。

## 7. 错误、取消和降级

| 情况 | 处理 |
| --- | --- |
| 资源或材质尚未就绪 | Prepare 选择明确 fallback、跳过可选工作或令本次准备失败 |
| 材质用途缺失 | 按用途策略跳过/替代/报错，并保留对象及资产身份 |
| 资源访问在冻结后新增 | 拒绝当前任务发布；重建未提交计划或延迟变更 |
| 对象在宿主被删除 | 已有快照继续有效；下一快照移除对象，不直接撤销在途引用 |
| Drawer 产生越界几何范围 | 任务构建校验失败，不提交未定义绘制 |
| 图重载或取消帧 | 停止生产新任务，等待已接受 CPU 任务终止，再按提交状态回收 |
| 用户扩展抛出异常 | 在扩展边界收敛为错误；不得穿越 FFM 或让 worker 完成状态悬空 |

一个失败 Drawer 的输出若会被后续 Pass 读取，不能只删去该 Drawer 而保留未经初始化的输出。需取消依赖链、提供合法默认输出或取消本帧；策略在 Prepare 和错误契约中声明。

## 8. 验证与实现检查项

- 增删光源、改变级联数、关闭所有阴影时，Drawer 数量和资源访问保持一致。
- 两个 Material 引用同一张图内纹理时，正确产生同一底层逻辑资源的读依赖。
- BuildTasks 使用旧快照期间更新或删除对象，不出现悬空引用或混用材质代际。
- 透明任务以随机顺序完成，最终绘制顺序保持不变。
- 无对象的 GBuffer 仍满足附件初始化契约。
- 全屏、Compute 和 Copy Drawer 不依赖虚构的 RenderObject。
- Prepare 声明保守集合，BuildTasks 缩小集合可执行；扩大至未声明资源被拒绝。
- 未就绪资产的 fallback 在依赖分析之前选定，任务构建不偷偷改变资源来源。
- 重载用户实现时，旧计划持有的实现/模块引用直到 CPU/GPU 使用结束才退休。

以上为后续实现验收项，本次文档修订不增加这些接口或测试代码。
