# 资产管理系统

配套 PlantUML：[资产与材质](diagrams/rendered/MaterialAssets.svg) · [物理驻留与退休](diagrams/rendered/ResourceRealization.svg) · [全部图与源码](diagrams/README.md)。图展示目标设计，不改变实现状态。

> 状态：2026-11-05 总体架构设计，尚非实现说明或序列化格式规范。
> 关联：[材质](MaterialSystem.md)、[物理资源管理](GPUResourceManager.md)、[场景与 Drawer](SceneDataAndDrawers.md)。

## 1. 资产的定义

资产是具有可引用身份、内容版本和依赖关系的长期逻辑对象。Material、Shader、Texture、Mesh 均可作为资产。
资产既可以来自文件或资源包，也可以由运行时工具创建；“资产”不等于“一份磁盘文件”，也不等于“已驻留 GPU”。
TAA History、某个相机的临时 GBuffer、当前帧阴影请求列表通常是运行时资源，分别由持久资源管理器和图/场景系统管理。
运行时产生的资源可以被材质引用，但不会因此自动变为需要保存到资产库的文件。

## 2. 模块职责与非职责

职责包括资产身份登记、类型化引用、加载/解码、依赖追踪、CPU 内容缓存、共享与实例关系、内容热更新、卸载意图、
缺失资源诊断，以及向 GPUResourceManager 提供实现 GPU 表示所需的描述和数据。

非职责包括 Pass 调度、GPU barrier 生成、descriptor pool 分配、TAA 历史选择、逐物体可见性判断和命令缓存。
资产系统不直接销毁正在使用的 RHI 资源；“卸载资产”是停止未来引用及请求释放驻留，实际 GPU 回收由统一层处理。
资产系统不能因文件已经读完就声称纹理可以被 GPU 采样；CPU Ready 与 GPU Ready 是两条不同状态链。

## 3. 资产记录与引用

| 概念字段 | 职责 |
| --- | --- |
| `assetIdentifier` | 稳定身份，供文件、图、编辑器和场景引用 |
| `assetType` | Material、Shader、Texture、Mesh 等类型 |
| `sourceLocation` | 包、文件、内存生成器等来源，和身份分离 |
| `contentVersion` | 当前已发布内容版本 |
| `dependencyIdentifiers` | 本版本明确依赖的其他资产 |
| `loadState` | CPU 内容加载状态 |
| `logicalResourceHandle` | 统一资源层中的类型化逻辑表示，可延迟建立 |
| `retainedReferences` | 场景、编辑器、依赖资产等引用；具体计数机制由实现选择 |
| `diagnosticInformation` | 加载错误、版本来源、资源包覆盖来源等 |

路径或显示名称可以变化，资产身份不应随显示名称意外改变。相同源内容是否按内容 hash 去重由后续资产格式决定，
但不能只因名称相同就合并两个语义不同的资产。缺失引用必须可诊断，不让无效句柄静默指向默认槽位。
本轮不固化资产标识编码、文件扩展名、包格式、依赖清单二进制布局或导入工具命令。

资产引用有三种不同用途：

- 持久引用：场景/材质文件中存资产标识，不存内存地址或 descriptor index。
- 运行时引用：类型化 AssetHandle/MaterialHandle，带存活校验。
- 帧引用：本帧选中的内容版本及其 GPU 表示，固定到 FrameResourceView，防止热更新中途改变绘制。

共享同一资产身份意味着默认共享内容；对象级独立修改通过实例或覆盖数据实现，不暗中修改全局共享资产。

## 4. 加载与发布状态机

CPU 内容状态的语义为：

```text
Unrequested → Requested → Loading → Decoded → Published
                         ↘ Failed
Published → Reloading → Published(new content version)
Published → ReleaseRequested → Unreferenced
```

加载可去重：多个请求同时读取同一版本，加入同一个加载作业并独立持有引用。取消某一个请求不应取消其他调用者
仍需要的共享作业。解码产物先在后台构造，验证类型、依赖与格式后，在受控发布点替换当前内容版本。

GPU 驻留状态由 GPUResourceManager 维护，例如未驻留、上传已安排、等待 producer、可使用、待退休。
资产层可以查询并展示该状态，但不能用一个 `isLoaded` 布尔值混淆加载、上传和 GPU 完成。

Prepare 读取资产的一致版本视图，决定请求真实资源、使用已声明 fallback，或跳过明确允许缺失的工作。
BuildTasks/Worker 不执行同步文件读取和解码，不在发现缺失资产后偷偷引入新的图依赖。

## 5. 依赖图与发布原子性

Material 依赖 shader、纹理与采样设置；Mesh 可以依赖材质槽位信息；shader variant 依赖源代码、包含文件和编译配置。
资产依赖图用于加载和失效传播，不等于 RenderGraph 的 GPU 读写依赖图。

依赖发布必须遵守：

1. 解析所有必需引用并验证类型。可选依赖需要声明默认值或 fallback，不能凭空省略。
2. 检测不允许的循环依赖。若某类资源支持延迟引用，必须给出独立的可终止解析规则；第一版可直接拒绝循环。
3. 构造完整候选版本，包括参数 schema、shader 接口与纹理槽位。
4. 候选通过验证后统一发布；失败保留上一完整版本并记录错误。
5. 发布更新在未来帧可见；已冻结帧继续持有旧版本。

同一 Material 的 shader 与参数布局不得各自独立切换，导致新 shader 读取旧参数布局。组合内容采用版本快照，
涉及的 GPU 表示由统一层按同一快照解析，详见 [MaterialSystem](MaterialSystem.md)。

## 6. 热更新与失效传播

| 改动 | 资产层行为 | 下游影响 |
| --- | --- | --- |
| Material 标量值变化 | 发布新参数版本 | 更新参数区间；不必重编译整个图 |
| Texture 像素变化 | 发布新内容或上传请求 | 更新内容/驻留；需要 GPU 写入依赖 |
| Texture 尺寸/格式变化 | 发布新描述版本 | 替换 backing/view，刷新相关绑定 |
| Material 更换 shader | 重新验证参数与槽位 | variant、pipeline、绑定布局、任务缓存可能失效 |
| Material 渲染类别变化 | 发布新的用途配置 | 重新筛选绘制列表与图资源访问 |
| Shader 源码变化 | 重新编译、反射、验证 | 仅对相关材质和绘制实现传播失效 |

用户可以只收到“资产变化”的通知，内部根据内容、依赖与接口签名确定影响范围。不能把所有热更新都当成
“重新上传纹理”，也不能让 shader 布局变化继续使用旧 descriptor layout。
历史资源是否失效由其 owner 判定，例如材质改变通常不要求全局 TAA 重建，但特定算法可以声明历史失效条件。

## 7. GPU 实现请求与上传

资产系统提供资源规格、CPU 内容、子资源覆盖范围和内容版本，统一层选择物理分配并安排上传所需的 staging。
上传可表示为图内任务，或由资源系统独立完成后通过 completion token 导入帧计划。
两条路径都必须交接初始/最终状态和可用时机；“异步上传已发起”不能等价于“消费者可无等待读取”。

准备阶段应提前知道哪些资源需要上传及其访问；若资源实现发现新的上传依赖，必须在任务发布前补充/重建计划。
静态只读资产可以不逐一出现在用户编写的图上，但资源系统必须保证驻留、状态及在途存活，并向统一同步机制
登记所需信息。图内生产后被材质使用的纹理一定要进入图访问分析。

## 8. 共享、实例与卸载

Material 资产用于共享参数、纹理槽位和 shader 配置；MaterialInstance 用于覆盖；RenderObject 上的 per-object
数据保存变换、对象颜色等频繁差异。实例关系不意味着必须复制所有 GPU 纹理，覆盖未改变的资源继续共享。
不同对象是否合批由 Drawer/执行器根据最终 shader、pipeline、材质绑定和对象数据决定，资产层不直接提交绘制。

卸载分为两步：撤销资产系统或调用方的长期保留，再请求 GPU 层释放不再需要的驻留。旧帧、descriptor 缓存、
命令缓存仍持有的版本必须保留。父资产释放不能强制释放其他资产仍引用的依赖。CPU 解码数据与 GPU 驻留可以
采用不同缓存寿命，不能因为 CPU 数据丢弃就误销毁 GPU 中仍可用的图像。

资源包卸载、插件卸载、世界退出和设备重建有不同影响范围。插件类型仍被任务或帧快照使用时，代码与数据都要
保活；设备重建可使 GPU 表示失效而保留 CPU 资产，重新驻留不用假装资产身份已变化。

## 9. 概念接口与线程契约

| 操作 | 阶段/线程 | 结果 |
| --- | --- | --- |
| `requestAsset(assetIdentifier, assetType)` | 控制线程可发起，加载作业异步 | 类型化请求与状态 |
| `publishAssetVersion(candidateVersion)` | 受控发布点 | 新完整版本或失败 |
| `acquireAssetSnapshot(frameContext)` | 帧准备 | 本帧稳定资产视图 |
| `requestResidency(assetHandle, requiredUsage)` | Prepare | 逻辑 GPU 需求与可用性依赖 |
| `releaseAsset(assetHandle)` | owner 生命周期结束 | 释放意图，不承诺立即释放 GPU |

这些操作不是既有公共 API。发布时需短期同步，Worker 使用不可变视图；逐 draw 路径不遍历完整资产依赖图。
可以在 Prepare 对同一 Material 多次使用去重，并缓存已验证接口。缓存键必须包含内容/布局/用途版本，避免复用过期结果。

## 10. 失败政策与可验证行为

必需资产缺失时取消依赖它的计划或采用预先声明的 fallback；可选贴图的默认纹理应是明确资源，拥有已知状态和
生命周期。fallback Material 必须支持所需 Pass 与附件接口，否则不能仅靠“粉色材质”掩盖不兼容。
加载失败应区分源不存在、解码失败、依赖循环、类型不匹配、shader 编译失败与 GPU 驻留失败。后台错误进入状态
通道，由控制路径报告，不穿越 FFM，不使用异常控制 Worker 热路径。

验收至少覆盖：重复加载合并；取消单个共享请求；循环/缺失依赖；原子热更新；共享材质与实例互不串改；纹理被
多个 Material 引用时正确保活；运行中卸载资源包；异步上传尚未完成；失败 fallback；设备代际切换；旧帧在飞时
替换 shader/texture。性能验证关注后台工作量、Prepare 依赖展开去重率与可控峰值，不要求强制预录任何整图命令。
