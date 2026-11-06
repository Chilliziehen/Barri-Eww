# 资源绑定、Descriptor 与 Pipeline

配套 PlantUML：[绑定与 Pipeline](diagrams/rendered/BindingsAndPipelines.svg) · [全部图与源码](diagrams/README.md)。图展示目标设计，不改变实现状态。

> 状态：2026-11-05 总体架构设计；描述后端中立契约与 Vulkan 落点，不增加既有 opcode、FFM symbol 或 ABI 字段。
> 关联：[材质](MaterialSystem.md)、[物理资源管理](GPUResourceManager.md)、[任务同步](TaskSchedulingAndSynchronization.md)、[命令缓存](CommandRecordingAndCaching.md)。

## 1. 职责边界

绑定系统把 shader 接口、Material/Pass/Object 数据和 FrameResourceView 组合成可录制的资源绑定。
Pipeline 系统根据 shader 与渲染配置取得兼容的 pipeline。它们复用昂贵对象并处理失效，不决定场景筛选或图依赖。

DescriptorPool 只承担底层 descriptor 存储的分配/复用，是绑定系统的设施。它不管理资产身份、材质参数语义、
纹理上传、图拓扑或“该物体应该用哪个 shader”。上传 image/buffer 内容、更新 descriptor、绑定 descriptor、执行
draw/dispatch 是不同动作，不应混写为“向 descriptorPool 上传贴图并运行 shader”。Worker 录制命令，shader 由 GPU 执行。

后端中立层表达资源种类、频率域、访问用途与绑定布局；Vulkan 适配层决定使用 descriptor set、push descriptor
或选定能力配置下的 bindless 表。逻辑设计不要求全部资源都通过同一种绑定机制。

## 2. 接口来源与兼容校验

Shader 的编译结果/反射元数据提供以下信息：资源槽位、资源类型、数组长度或允许范围、shader stage、参数布局、
push constant 需求、输入输出接口以及可选/必需绑定。Material 提供值与资源引用，Pass 提供相机/光照/附件等
帧上下文，RenderObject 提供 per-object 数据。

绑定计划必须在录制前验证：

- 纹理维度、采样/存储类型、采样器与数组访问范围匹配。
- buffer 区间满足用途、大小和后端对齐要求；offset 不是任意字节地址。
- 当前 shader 用途的必需资源全部可解析，optional 通道的 fallback 已声明。
- shader 输出接口与 attachment 格式、数量、采样数及 GBuffer 编码契约兼容。
- Material 的接口版本与 shader/layout 版本一致。

静态反射与布局解析应在 shader 编译/加载阶段完成；帧准备只做动态值、实际资源与版本的匹配。逐 draw 不按
字符串反射 shader、不临时查找 FFM symbol、不现场读取材质文件。

## 3. 数据频率域

| 频率域 | 典型数据 | 组织原则 |
| --- | --- | --- |
| 全局/设备 | 固定采样器、公共只读表 | 可共享，但设备代际变化必须失效 |
| 帧/视图 | 相机、光照表、曝光等 | 与执行/视图身份匹配 |
| Pass | 阴影矩阵、GBuffer 输入、TAA 历史等 | 来自冻结的 Pass 资源与参数视图 |
| Material | 标量参数、纹理通道、feature 数据 | 按材质版本共享或缓存 |
| Object/Instance | 变换、实例标识、几何区间 | 紧凑批次数据或独立区间 |

频率域是减少重复绑定的工具，不要求在第一版固定为某组 descriptor set 编号。具体布局和绑定编号属于 shader
接口版本，不能让用户 helper 任意改变已编译 shader 的布局。动态 offset、push constants、索引表等选择由后端
支持和测量决定；无论采用何种机制，资源访问依赖都不因间接化而消失。

## 4. 普通 descriptor 绑定路径

1. 从 FrameResourceView 取得物理 ImageView、BufferRange、Sampler 以及绑定版本。
2. 用布局身份和具体 descriptor 内容构造 BindingKey。
3. 查找仍有效的缓存；命中时复用，不为每个 RenderTask 重建 descriptor。
4. 未命中时从兼容 pool/分配区取得存储，写入 descriptor 内容，并登记资源保活关系。
5. 产生稳定 BindingView，任务只引用该视图。
6. 录制阶段绑定 BindingView 与必要动态偏移，再发出 draw/dispatch。

Key 至少覆盖 layout、物理对象/版本、view 范围、buffer offset/size、sampler 和 descriptor 实际编码中影响语义的
状态。例如 Vulkan image descriptor 的 layout 必须与计划执行时的 image 状态一致。不能只用 MaterialHandle
作为全部绑定缓存键，因为同一材质的帧语义纹理、物理 backing 或参数区间可能变化。

descriptor 内容未变时可以共享；它引用的资源仍必须由 frame/提交或缓存保活。缓存可以持强引用，也可以采用
带代际验证的弱记录，但命中返回之前必须完成可靠保活，不允许先返回失效 view 后再检查。

## 5. Bindless 路径

Bindless 表提供可由 shader 索引的资源集合。逻辑 TextureHandle 与 descriptor index 分离：逻辑句柄是稳定身份，
descriptor index 是某个表/布局/代际内的物理绑定位置。索引与对应的表必须作为同一执行视图使用。

分配、替换与回收规则：

1. 为可访问资源申请槽位，写入 descriptor，建立逻辑身份到本次绑定索引的映射。
2. 把索引或索引表写入 Material/Object 数据时，同时固定表代际和资源版本。
3. 表槽位更新若可能被在途 shader 使用，采用新的槽位/表版本，或使用后端明确支持并满足限制的更新机制。
4. 旧索引被所有在途工作和命令缓存释放后才可回收。不能因为 CPU 当前 Material 不再引用就立即复用索引。

Bindless 不是无限容量承诺。表满时可以扩容到新代际、延迟回收、采用预先支持的降级或返回容量错误。扩容可能
影响 layout/pipeline/descriptor 表，需要按实际接口版本重建，不能静默改变 shader 可寻址范围。

GPU 通过动态索引访问哪些资源仍需可推理。Prepare 可以声明本次可达集合；不能精确确定时使用保守集合和相应
生命周期约束。仅声明“读 bindless heap”不足以保护本帧被别的 Pass 写入的纹理内容。

## 6. Descriptor 生命周期与并行

同一 descriptor set、pool 或更新表的并发使用需要遵守后端外部同步要求。设计允许每 Worker/录制上下文使用
独立分配区，并在帧准备或合并阶段维护共享缓存；不要求逐 draw 竞争全局池锁。具体分片与合并算法由实现决定。

普通 descriptor 在已录制/已提交命令引用期间不能被任意覆写。pool reset 只能在该 pool 的所有使用完成后进行，
或采用明确隔离的子池生命周期。frames-in-flight 仅提供组织边界，真正回收仍由 GPU 完成凭据决定。
push descriptor 省去部分持久 set 管理，但被写入命令的资源引用仍须保活，也仍可能使命令缓存失效。

## 7. Pipeline 描述与缓存

PipelineKey 应表达全部会影响 pipeline 兼容性的静态配置，典型包括：

- shader 程序、入口、编译配置及版本。
- pipeline layout / 绑定接口身份。
- 顶点输入或 vertex pulling 接口、拓扑、光栅化、深度模板、混合配置。
- 附件格式、数量、采样数，以及后端要求的渲染兼容信息。
- 选用的静态/动态状态集合、设备及后端能力配置。

每个后端可有不同的实际 Key 字段，但不能省略影响兼容性的状态。viewport/scissor 等如果声明为动态状态，
变化通常只影响命令；如果烘焙为静态状态，则进入 key。动态状态的值也影响命令缓存是否可复用。

Pipeline 请求发生在 Prepare/资源实现阶段或已知变体的预热阶段。创建可以异步，但在任务发布前需要可用结果，
或选择兼容且已声明的 fallback/跳过策略。Worker 不应在逐对象路径触发不可预测的重型 pipeline 编译。
shader variant 可以按实际需求构建与缓存；不要求提前枚举所有动态场景组合。

Pipeline 缓存状态可表示为 `Missing → Building → Ready/Failed → Retiring`。失败记录包含 shader、接口和
附件配置；热更新生成新 key，旧 pipeline 在在途命令与局部命令缓存释放后回收。磁盘 pipeline cache 是否支持、
格式及失效策略由后端实现阶段定义，不在本轮建立跨驱动兼容承诺。

### 7.1 概念接口

| 操作 | 输入与输出 | 允许阶段 |
| --- | --- | --- |
| `describeBindingLayout(shaderUsage)` | shader 用途到已验证布局描述 | shader 加载/用途准备 |
| `requestPipeline(pipelineDescription)` | 完整兼容配置到 Ready/Building/Failed 结果 | Prepare/预热/资源实现 |
| `resolveBindings(bindingDescription, frameResourceView)` | 按稳定资源映射产生 BindingView | 资源实现后、任务发布前；或满足下述约束的 Worker 本地路径 |
| `recordBindings(bindingView, recordingContext)` | 录制使用已有绑定的命令 | Worker 录制 |
| `retireBindings(completionState)` | 回收可释放缓存、槽位与 pool 区域 | 完成处理 |

上述名字仅表达契约。资源访问 Freeze 发生在图分析前；物理解析后固定 BindingPlan 中的布局、资源身份、范围与版本。
默认在任务发布前产生共享 BindingView。若采用 Worker 局部 descriptor 分配，Worker 只能依据已验证且容量/同步受控的
BindingPlan 物化新的 task-local BindingView，不改变资源集合或已有绑定，不回写 FrameResourceView。新绑定纳入同一
录制/提交保活协议。`recordBindings` 不负责首次重型布局推断和 pipeline 编译。

## 8. 与 dirty 和命令缓存的关系

| 改动 | Binding | Pipeline | 已录制命令 |
| --- | --- | --- | --- |
| 参数内容更新且区间不变 | 可能不变 | 通常不变 | 取决于数据被引用还是内联 |
| 参数 BufferSlice 改变 | 更新区间或动态偏移 | 布局不变时通常不变 | 内嵌偏移/绑定改变时失效 |
| Texture backing/view 改变 | 更新 | 接口不变时通常不变 | 引用了旧绑定时需失效或保留旧版本 |
| shader 接口改变 | 更新 layout/绑定 | 更新 | 失效 |
| RenderTarget format/sample 改变 | 附件绑定更新 | 更新兼容项 | 失效 |
| 只改变物体集合 | 按新对象解析 | 可复用 | 绘制范围变化需要重新生成相关命令 |

该矩阵说明缓存必须局部判断，不能把 graph dirty、material dirty 和 command cache valid 合并为一个布尔量。
用户可继续使用简单编辑标记，内部根据版本与兼容键决定工作。任意缓存未命中都允许正常重新绑定和录制；图层
不要求预录成功，也不把每帧录制视为架构失败。

## 9. 错误与诊断

区分参数布局错误、descriptor 类型错误、数组越界、外部资源状态缺失、pool 容量不足、pipeline 不兼容和设备错误。
在发布任务前返回结构化失败或采用已声明 fallback。错误附带 Pass、Material、shader 用途、资源通道和执行版本。
Debug 验证可以检查任务声明与实际绑定一致性；Release 的省检路径必须建立在已验证的冻结视图上，不能信任任意
用户代码提交的裸 RHI 句柄。opaque 后端扩展另走受控扩展契约。

## 10. 验证清单

- 同一材质重复绘制命中绑定缓存；不同帧语义纹理不会误命中旧绑定。
- shader/布局/附件格式变化正确失效 pipeline 与命令缓存。
- descriptor slot、pool reset、热更新 backing 在多帧在飞时不提前复用。
- BufferSlice 对齐、范围与动态 offset 校验准确，越界在任务发布前失败。
- bindless 动态访问集合与图依赖一致，索引表/descriptor 表代际不混用。
- 多 Worker 同时录制不竞争共享可变 descriptor 状态，不改变已经发布的 BindingView。
- pool 容量不足、异步 pipeline 失败、热更新与取消路径不泄漏对象、不发布半有效绑定。
- 性能记录分别覆盖 descriptor 分配/更新/缓存命中、pipeline 编译、worker 录制；不以缓存命中率猜测整体帧收益。
