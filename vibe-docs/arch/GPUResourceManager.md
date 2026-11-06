# 统一逻辑资源与物理资源管理

配套 PlantUML：[统一映射与安全退休](diagrams/rendered/ResourceRealization.svg) · [全部图与源码](diagrams/README.md)。图展示目标设计，不改变实现状态。

> 状态：2026-11-05 总体架构设计；描述目标契约，不表示接口或实现已经存在。
> 本文中的类型、字段和操作名是设计模型，不定义 Java/C++ 内存布局、BECS 节区或 FFM ABI。
> 关联：[资源访问](ResourcesAndAccess.md)、[帧生命周期](FrameLifecycle.md)、[绑定与管线](BindingAndPipeline.md)。

## 1. 模块目标与边界

`GPUResourceManager` 是资产系统、持久资源管理器和 RenderGraph 共用的逻辑资源到 GPU 表示的解析层。
它统一管理逻辑身份、资源描述、物理 backing、驻留状态、当前执行的解析结果以及安全退休。

职责：

1. 登记 Texture、Buffer、Material 等类型化逻辑对象，并校验句柄代际。
2. 提供资源描述和组合依赖查询，使图在物理分配前即可分析访问与生命周期。
3. 接收 FramePlan 的资源需求和生命周期，创建、复用、导入或替换 RHI 资源。
4. 生成本次执行不可变的 `FrameResourceView`，供绑定系统、Drawer 和 Worker 使用。
5. 保持旧执行所引用的 backing、view、descriptor 依赖存活，按 GPU 完成事实回收。
6. 统计驻留、池化、在途及退休资源，报告资源预算与失败原因。

非职责：不加载材质文件、不决定哪些物体可见、不替用户选择阴影算法、不推断未知 shader 的隐藏资源访问、
不单独决定 Pass 顺序，也不负责 TAA 历史在业务上的有效性。相应决策来自资产、场景、图和持久资源系统。
该模块是统一机制，不意味着必须实现为一个全局锁保护的单体类；注册表、分配器和退休队列可以是内部组件。

## 2. 四类身份必须区分

| 身份 | 语义 | 何时变化 |
| --- | --- | --- |
| 资产标识 | 文件、包或运行时资产的长期身份 | 资产被替换为另一份资产时 |
| 逻辑资源句柄 | 类型化资源身份与句柄槽位代际 | 删除后复用槽位时必须改变代际 |
| 内容/描述版本 | 同一逻辑对象的内容、规格或依赖版本 | 参数编辑、热更新、resize、依赖变化时 |
| 物理绑定版本 | 某逻辑资源当前对应哪份 RHI backing/view/range | 重建、迁移、扩容或改变物理区间时 |

逻辑句柄稳定不代表物理句柄稳定；物理句柄数值相同也不能证明资源仍是同一代对象。
句柄的具体位宽、序列化形式和溢出处理不在本文固化；实现必须校验类型与代际，避免旧句柄指向复用槽位。
图可拥有局部索引，但局部索引必须映射回统一逻辑身份，不能把同一资源的多次导入当成互不相关的对象。
资产标识允许进入持久化文档；进程内逻辑句柄、RHI 句柄和 descriptor index 不得作为跨进程资产身份。

## 3. 注册记录

| 概念字段 | 内容与用途 |
| --- | --- |
| `logicalHandle` | 类型化身份与句柄代际 |
| `resourceKind` | Image、Buffer 或 Material 等组合类型 |
| `description` | 尺寸、格式、用途、容量、内存属性等；组合对象保存表示描述 |
| `descriptionVersion` | 用于检测规格变化，不表示 GPU 已完成 |
| `contentVersion` | CPU 侧内容修订，用于上传或缓存失效 |
| `dependencyHandles` | Material 等组合对象引用的逻辑叶子资源 |
| `ownershipPolicy` | 外部借用、资产驻留、持久运行时、图内临时等 |
| `residencyState` | 未驻留、准备中、可安排使用、失败、退休中等 |
| `backingVersions` | 当前及仍被在途执行引用的物理版本 |
| `debugIdentity` | 资产名、节点名、创建来源，供错误定位 |

生命周期策略与内存类别独立。例如 GPU-local 纹理既可能是资产，也可能是临时 GBuffer。
资源描述必须包含实现正确性要求；名称等纯调试字段不应单独阻止物理对象复用。
描述相同只意味着可能复用，不意味着可在重叠生命周期里共享一个可写物理对象。

## 4. 类型化解析与组合映射

| 逻辑输入 | 解析结果 | 必须保留的信息 |
| --- | --- | --- |
| TextureHandle | `ResolvedImage` | RHI Image、View、格式、范围、backing 版本 |
| BufferHandle | `ResolvedBuffer` | RHI Buffer、字节偏移、长度、backing 版本 |
| MaterialHandle | `ResolvedMaterial` | 参数区间、解析后的纹理绑定、shader/布局身份、版本 |
| ResourceNode 的集合 | 有序解析列表及稳定成员映射 | 成员逻辑身份、子资源范围、业务索引映射 |

Material 不对应一张“材质纹理”。它的 GPU 表示是参数 BufferSlice、纹理/采样器引用和绑定信息的组合，
详见 [MaterialSystem](MaterialSystem.md)。Pipeline 与 shader 对象通过相应缓存取得，不伪装为普通 image/buffer。

两个 Material 引用同一 TextureHandle 时，解析必须保留共享关系。多个 Image View 指向同一个 Image 时，
它们共享资源身份而具有不同 subresource range。多个 BufferSlice 指向同一个 Buffer 时，必须保留父资源与字节范围。
图的冲突判断使用这些关系；第一版允许保守地将局部访问扩大为整资源访问，但不允许漏掉重叠访问。

“图分析中的逻辑资源版本”“RHI 对象版本”“底层内存 allocation”也是不同概念。两个不同资源对象可能在
不重叠的生命周期里使用同一内存区域；别名复用必须来自图的生命周期计划和后端能力校验，不能仅凭描述 hash。

## 5. 与 FramePlan 的阶段协议

| 阶段 | 输入 | 输出与约束 |
| --- | --- | --- |
| 登记/编辑 | 资产或 helper 提交的逻辑描述 | 可变注册记录；未承诺分配物理对象 |
| Prepare | 当前帧需求、材质依赖、集合变化 | 逻辑描述快照、可追踪的叶子访问、资源可用性信息 |
| 图分析 | 已冻结访问、外部导入状态 | 生命周期、使用范围、队列关系、物理实现需求 |
| Realize | FramePlan 与分配预算 | backing/view/range、绑定所需信息、上传依赖 |
| PublishResourceView | 完整可执行计划与解析结果 | 只读 FrameResourceView；尚未完成的 GPU producer 以依赖表示 |
| BuildTasks/录制 | FrameResourceView | 稳定解析结果；禁止 worker 改写全局映射 |
| 提交/完成 | 使用集合、完成凭据 | 在途引用登记、退休队列推进 |

这里的 Realize/PublishResourceView 是设计阶段名；图访问声明的 Freeze 已在图分析前完成，物理解析后发布的是另一份只读映射，不能再次修改访问声明。资源可安排使用不等于 CPU 等待所有上传完成；尚未完成的上传可以由
图内 transfer pass 或外部 completion token 连接到消费者。没有可验证依赖的资源不能发布为可读。

图内上传、清理和初始化需求以及相关资源访问必须在 Prepare 中声明并随访问一起冻结。图分析只能落实已冻结的初始化策略或上传需求，不能引入新的未声明访问。Realize 若发现原计划未声明的 GPU 工作、
资源依赖或不兼容降级，必须在发布任务前返回重规划结果，不能偷偷追加会影响图正确性的命令。
物理池命中不会取消必要的清理、内容初始化和布局转换；旧资源中的数据不具有默认有效性。

概念操作如下，均不是已经存在的公共 API：

| 操作 | 语义 |
| --- | --- |
| `describe(logicalHandle)` | 查询逻辑类型、规格及版本，不触发隐藏 GPU 分配 |
| `enumerateDependencies(logicalHandle, usage)` | 展开当前用途下的组合资源依赖 |
| `realize(framePlan)` | 为存活需求建立物理实现，返回可提交视图或结构化失败 |
| `resolve(logicalHandle, frameResourceView)` | 只从指定执行快照解析，绝不读取“最新全局版本” |
| `retainForSubmission(resourceUses, completionToken)` | 将录制阶段的资源引用移交给在途提交 |
| `retireCompleted(completionState)` | 回收已不被 CPU 计划或 GPU 工作引用的对象 |

## 6. 变化处理

### 6.1 同一资源更新内容

材质参数改变、顶点更新或纹理上传可以保留逻辑身份与物理对象。更新目标区域若仍被 GPU 读取，必须使用
空闲分帧区间、新 backing，或显式等待/排序后再覆盖。`contentVersion` 用于说明要更新什么，不提供内存同步。
仅内容变化通常不需要改变图拓扑，但新增上传或读写角色会影响访问计划。

### 6.2 尺寸、格式、容量变化

先生成新的描述版本，再根据帧需求申请匹配 backing；成功后将新 backing 发布到新 FrameResourceView。
旧视图继续引用旧 backing。失败时保持旧视图有效，但旧对象不兼容新需求时不能假装更新成功，必须取消该计划或
使用提前声明的兼容降级。Image 的格式/采样数变化还会使相应 attachment view、pipeline 或命令缓存失效。

### 6.3 集合增减

ResourceNode 的集合更改发生在 Prepare。以稳定成员标识匹配可复用成员，重建本帧索引映射；索引位置不是
长期资源身份。删除成员只撤销未来需求，不立即销毁仍被历史帧引用的对象。空集合应有明确的空工作/默认资源语义。

### 6.4 导入外部资源

导入记录至少包含资源身份、所有者、规格、用途、初始状态、外部 producer 完成条件、约定最终状态及借用期限。
统一管理器不销毁外部 image/buffer；它可以拥有为借用资源创建的 view 或 descriptor，并在外部 owner 销毁前退休。
重复导入同一外部对象必须识别规范身份或显式说明别名。仅比较原始句柄数值不足以区分外部重建后的代际。
世界图与 presentation 的既有 GraphOutput 交接边界保持有效，详见 [RHIAndBackendBoundary](RHIAndBackendBoundary.md)。

## 7. 生命周期、复用与回收

物理版本可表示为：`Allocated → Preparing → Usable → InFlight → Retiring → Pooled/Destroyed`。
这些是语义状态；多个提交可以同时引用同一只读版本，不能以单一“最近帧号”错误覆盖仍在使用它的队列。

生命周期必须覆盖：

1. BuildTasks 与 worker 仍持有解析视图的 CPU 时间。
2. 已录制、尚未提交的命令引用资源的时间。
3. 所有已提交 GPU 队列引用该资源的时间。
4. 可重用命令缓存、descriptor cache 等持有显式保活引用的时间。

CPU 引用清零不等于 GPU 完成。回收依据必须是完成的 fence/timeline/submission token，而不是“过去了 N 帧”。
多队列资源要等待所有相关使用完成，或等待一个已证明覆盖全部使用的合并完成凭据。
从退休集合返回池仅允许在复用不覆盖在途内容的情况下进行。pool reset、descriptor pool reset、arena reset
同样受这些完成条件约束。

记录已完成但提交被取消时，应释放未提交引用；已提交部分则保留到其完成。不能因整帧失败而统一释放所有资源。
设备丢失走单独的设备代际失效和 teardown 路径，不继续将旧句柄作为可执行资源复用。

## 8. 线程模型与预算

资产 I/O 与解码可异步，发布进入帧准备的内容版本必须原子且完整。Prepare 的编辑使用受控 editor 或事务，
不让多个 helper 直接并发改共享列表。不同资源可并行实现，后台创建是否允许取决于后端线程契约。
Worker 的 resolve 路径读取稳定表或局部缓存，不在逐 draw 路径获取资源注册表全局锁、不执行文件 I/O。

预算至少分别统计资产驻留、持久资源、图临时峰值、待退休旧版本和上传 staging。预算超限时可逐出无引用资产、
清理空闲池、申请声明过的质量降级或返回失败；不能逐出正在录制/在途使用的 backing。
分配器算法、池的桶策略、上限和驱逐策略是后续实现选择，必须通过实际峰值与失败行为验证，不在本轮伪造默认数值。

## 9. 错误与诊断

失败应带逻辑句柄、类型/代际、资产或节点来源、请求描述、涉及 Pass 和执行标识。区分失效句柄、规格不支持、
预算不足、外部状态缺失、依赖未声明、资源尚未准备好和设备错误。跨语言边界遵守既有结构化状态与异常封闭规约。
多资源实现采用事务式发布：创建部分对象不意味着 FrameResourceView 可用；失败时回收未发布部分，并保留已发布
旧版本及所有已提交引用。不能留下“材质 descriptor 已更新但参数 buffer 仍属旧布局”的半更新组合。

## 10. 验证清单

- 同一 Texture 被两个 Material 引用时，图能识别共同读写依赖，驻留不重复。
- 逻辑句柄槽位复用后，旧代际解析失败；resize 保留逻辑身份而更新物理版本。
- 两帧在飞时替换 image，旧帧仍解析旧 image，新帧解析新 image，旧对象按真实完成回收。
- 重叠 BufferSlice/View 被视为有冲突，不重叠范围在支持精细追踪时可以独立处理。
- 资源池命中仍遵守初始化与状态转换，跨队列与别名复用有正确同步。
- 组合实现中途失败、提交前取消、部分提交失败，不泄漏、不提前释放、不发布半有效视图。
- 借用资源的销毁只由外部 owner 执行，内部 view/descriptor 在约定期限内退休。
- 渲染压力下采集分配次数、复用率、在途/退休内存峰值和 resolve 成本；不把设计文档当成已达成的性能结论。
