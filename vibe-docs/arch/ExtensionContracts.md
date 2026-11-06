# 用户扩展接口与契约

配套 PlantUML：[用户扩展契约](diagrams/rendered/ExtensionContracts.svg) · [全部图与源码](diagrams/README.md)。图展示目标设计，不改变实现状态。

> 本文定义扩展语义，不冻结插件 ABI、语言桥接或 wire format。设计概念与代码方法命名的差别见 [README](README.md)。

## 1. 自定义范围

用户可定义 PassExecutionHelper、Drawer、场景筛选/排序/批次策略、资产类型处理器，以及显式的外部算法节点。用户不必为每种材质新建 Graph Pass，也不必实现同一套全局逐物体循环。

用户控制“做什么、使用哪些逻辑资源、如何生成工作”；引擎控制资源身份解析、租约、全局依赖、GPU 状态交接和提交。扩展不能取得一个裸队列后进行图不可见的任意提交。

受信任的引擎扩展和 TA 参数 DSL 是不同通道。ADR-0005 规定的参数 DSL 能力、禁用逐 draw TA 脚本等约束不因本文自动扩大；helper/Drawer 的动态组织能力不受“参数 DSL 只算数值”所限制。

## 2. 扩展注册元数据

每个扩展类型至少说明：稳定类型标识、接口版本、配置 schema 版本、支持的任务域、能力要求、线程模型、资源效果规则、失败策略、可缓存条件与诊断名称。

GraphDefinition 序列化类型标识和纯数据配置，不序列化 Java lambda、C++ 地址或任意可执行字节。加载时由已注册工厂解析；未知类型/版本明确报错，或使用用户事先配置的替代类型。

配置迁移必须版本化，不能让同一份图配置在新 helper 中悄悄改变访问含义。扩展卸载需等所有引用它的 FramePlan、Drawer 实例和任务结束。

## 3. PassExecutionHelper 接口语义

| 操作 | 输入 | 输出与约束 |
| --- | --- | --- |
| DescribeConfiguration | 配置 schema / 设备能力 | 类型、用途、预算和可编辑属性，不执行 GPU 工作 |
| Prepare | FrameContext、RenderingDescriptionEditor | 当前逻辑资源需求、访问与 Drawer 配置 |
| BuildTasks | PreparedPass、ResolvedPassContext、TaskBuilder | 本 Pass 的任务/工作组；不能新增图可见访问 |
| ReleaseExecutionState | 本次未提交或已完成状态 | 释放 CPU 临时状态；不直接销毁仍在途的物理资源 |

接口名称是设计意图。第一版可以只公开 Prepare/BuildTasks 两个核心入口，将其他操作放在实例生命周期中。

Helper 的定义实例可以跨帧复用，但每帧可变数据必须隔离在 PreparedPass 中。默认 Prepare 串行；声明并行安全后才能并行调用。共享 ResourceNode 的编辑需要唯一提供者或显式合并规则。

## 4. RenderingDescriptionEditor

编辑入口提供请求/移除逻辑资源成员、更新描述、声明读写范围、配置附件、绑定 Drawer、声明外部效果与显式顺序等操作。一次编辑是候选事务：成功时发布修订，失败时保留上个有效定义或按策略取消本次执行。

编辑器自动追踪 revision/dirty，避免直接暴露可以任意修改的容器引用。允许调用者显式 MarkDirty 作为补充，但不能让正确性依赖用户每次手动记得设置 bool。

用户可以持有逻辑 handle，不可持有下一帧自动失效的裸物理指针。集合位置必须通过本次 metadata 映射，长期对象引用用稳定 member key。

## 5. Drawer 接口语义

Drawer 输入包含：工作描述（如阴影视图）、冻结场景视图、已解析资源、已匹配的材料实现/Shader 用途，以及 TaskBuilder。

Drawer 允许：遍历对象、剔除、排序、分批、选择已满足依赖声明的 shader variant、生成 indirect/compute/copy 工作、使用局部命令缓存。它也可以只产生一个全屏任务，不要求存在 RenderObject。

Drawer 不允许：替换 FrameResourceView、改变本次资源集合、读取尚未声明的图内纹理、修改其他任务的材质快照、重置共享 command pool、释放底层 image/buffer、跳过提交协调器直接 submit。

BuildTasks 时进一步缩小物体集合是合法的。扩大候选材质依赖或新增图内资源读取必须回到 Prepare；不能只“补一个 Descriptor”就视为安全。

## 6. 扩展的资源效果

1. 通常效果由 ResourceAccess 显式列出。
2. Material 辅助函数按当前 shader 用途展开纹理和参数资源，保留共享 leaf 身份。
3. Bindless 动态索引可用保守可达集合；整堆声明是否可接受由内存/同步预算决定，不视为天然无依赖。
4. 外部只读资产域必须具备上传完成、状态和租约契约。
5. 外部 SDK 节点必须说明输入输出、范围、队列和状态变化；无法描述的内部状态需要显式 opaque 边界与同步，不能假装完全无副作用。
6. 回读、history 发布、设备外部效果必须标记为不能任意裁剪的可见效果。

## 7. 线程与预算

默认扩展实例不可被同帧/跨帧并发写入。并行任务使用执行局部上下文；不可把 host 游戏对象指针交给 Worker 并假设游戏线程不会更新它。

扩展应声明或估计资源/任务需求，框架提供预分配 arena、批次构建和背压接口。录制内层不能依赖无界堆分配、反射查找、文件 I/O 或异常控制流。准备阶段可以执行有预算的结构更新，但资产磁盘加载通常异步调度，不能因一张贴图阻塞所有录制线程。

用户定义扩展并不意味着每个 draw 必须一次不可内联的虚调用。可在阶段边界选择 Drawer，再批量执行其专门化逻辑。

## 8. 失败行为

扩展返回带上下文的结果而不是把异常穿过 FFM。准备或代码生成边界可以捕获插件异常并转换为诊断；Worker/Native 边界用既有状态规则 containment。

可配置策略包括取消图、使用事先声明的默认资源、禁用非必需效果或重新准备降低规格。策略不能使必要输出变成未初始化纹理；重新准备应有次数限制，不能无限重试。

已提交工作失败或设备丢失由统一提交/设备管理处理。扩展只能释放自己的 CPU 状态，不能假定“报错就是 GPU 没读过资源”。

## 9. 调试与可观测性

诊断记录 graph/execution/pass/helper/drawer/task 标识，逻辑资源来源、Material 引用链、物理 generation、变化原因和提交 token。图可视化应显示集合展开、裁剪理由、读写边及 FrameResourceView 版本。

可检查：任务访问是否属于声明子集、scope 是否越界、快照是否跨执行误用、租约是否过早释放、渲染 scope 是否重复 clear，以及命令缓存 key 是否覆盖相关 generation。Release 的校验削减以可信不可变输入为前提，不能靠禁用校验掩盖设计错误。

## 10. 接口演进与验证

第一版用受信任的内建 helper/Drawer 验证协议，随后开放注册接口。第三方二进制插件 ABI、Java/Native 回调机制、编辑器配置 schema、脚本沙箱与远程资产格式分别评审，不把它们混入当前 BECS 字段。

扩展一致性测试至少包含：空 Drawer、按对象批次 Drawer、全屏 Compute、非法资源访问、重复编辑集合、冻结后 mutation、异常 containment、卸载时在途任务、局部缓存失效与 fallback 输出有效性。
