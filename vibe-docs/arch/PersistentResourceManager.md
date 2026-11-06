# 持久运行时资源与历史管理

配套 PlantUML：[TAA 跨帧历史](diagrams/rendered/HistoryLifecycle.svg) · [全部图与源码](diagrams/README.md)。图展示目标设计，不改变实现状态。

> 状态：2026-11-05 总体架构设计。TAA、缓存阴影和跨帧资源的接口属于目标设计，未宣称当前实现存在。
> 关联：[物理资源管理](GPUResourceManager.md)、[帧生命周期](FrameLifecycle.md)、[资源访问](ResourcesAndAccess.md)。

## 1. 为什么单独管理持久资源

持久资源是跨多次图执行保留身份或内容的运行时资源，例如 TAA History、曝光历史、缓存阴影、反射历史和某些
长期 GPU 表。它们具有业务有效性：一张纹理虽然物理上仍然存在，但在相机切换后可能已经不能作为当前 TAA 历史。

`PersistentResourceManager` 管理作用域、保留期限、内容版本、有效性、历史选择与读写轮换。
`GPUResourceManager` 管理逻辑句柄到物理对象、驻留、在途引用与回收。两者共享底层分配机制，不各自实现一套纹理池。
RenderGraph 每次执行导入需要的逻辑资源，声明本次读写并生成同步；不能因为资源持久存在就跳过依赖声明。

非职责：不加载 Material 资产、不理解每个 shader 的像素运算、不替图排序所有 Pass，也不要求整图预录命令。
算法特有的历史有效性规则由资源 owner/helper 提供，该模块保存并执行这些规则。

## 2. 作用域与键

持久记录应以稳定作用域定位，例如 `(worldIdentity, cameraIdentity, viewIdentity, effectIdentity, resourceRole)`。
作用域防止两个相机、两只眼睛、两个世界或两个不同的后处理实例错误共享历史。不能仅以纹理显示名称或 frame slot 作键。

| 概念字段 | 含义 |
| --- | --- |
| `persistentResourceKey` | owner 与语义角色的稳定键 |
| `logicalHandles` | 一个或多个存储实例的逻辑资源句柄 |
| `description` | 格式、尺寸、层数、用途等需求 |
| `historyGeneration` | 业务历史失效与重新开始的代际 |
| `validRegion` / `validContent` | 哪些内容已由有效 producer 定义 |
| `producedFrameIdentity` | 该版本来自哪次实际渲染，不等于 CPU 调用次数 |
| `producerCompletion` | 尚未完成的 GPU 写入依赖 |
| `readerCompletions` | 仍可能读取该版本的在途使用 |
| `readReservations` / `writeReservation` | 已被准备中计划取得但尚未提交的读租约/写预留 |
| `metadata` | 前帧矩阵、jitter、曝光、分辨率或算法参数等配套信息 |
| `retentionPolicy` | 世界/相机存活、空闲保留、显式失效等策略 |

纹理内容与 metadata 必须属于同一历史版本。不能读取第 N 帧颜色，却配上第 N+1 帧的 view-projection matrix。
metadata 若位于 GPU buffer，该 buffer 也要进入资源访问与生命周期分析。

## 3. TAA 的读取与写入模型

一次 TAA 执行包含当前颜色、深度/运动信息、一个有效历史版本和一个待写目标。历史读版本与写目标默认分离，
不允许通过普通采样和附件写入对同一重叠子资源进行未定义反馈。确需原地算法时，必须有后端支持的明确访问与同步契约。

“上一帧”指算法选择的最近有效渲染历史，不必是最近一次 CPU 帧尝试或最近一次 present 成功。
被取消的帧、跳过该相机的帧、TAA Pass 被裁剪的帧都不能仅靠递增 frame counter 生成有效历史。
是否允许读取 GPU 尚未完成的上一历史由同步计划决定：可以安排等待 producer 后再读取，不必提前在 CPU 阻塞。

## 4. Acquire、提交与发布

概念协议如下，名称不构成现有 API：

1. `acquireHistory(historyKey, frameRequirements)`：取得兼容的历史读版本、元数据和 validity，立即登记读租约，并原子地预留待写版本；读写预留必须共同参与冲突检查。
2. helper 在 Prepare 导入读版本与写目标，声明本帧读写；无效历史走显式初始化路径。
3. 图把历史 producer 完成依赖接到读任务；写目标必须同时接入其前序 writer 和全部 reader 的依赖，覆盖跨帧 WAW 与 WAR。即使前次写结果无人读取，也不能省略前序 writer。
4. 物理层解析 backing，BuildTasks 使用冻结结果。
5. `commitHistoryProduction(historyLease, submissionToken)`：只有实际包含该写入的 GPU 工作成功提交后，登记候选 producer。读操作也只有成功提交后，才将对应读预留转成 reader completion 记录；多批次提交分别登记实际使用。
6. 后续执行可选择该已提交候选，并等待其 producer；GPU 完成后更新完成事实。
7. `cancelHistoryProduction(historyLease)`：释放未提交的读写预留，不推进可用历史；已经提交的部分仍以 completion 记录保活。

选择覆盖目标时，不能只检查 readerCompletions：另一个尚在 Prepare/录制中的计划可能已经取得该版本的读租约。
遇到未提交预留，必须选择其他存储、推迟覆盖，或通过有向无环的计划级依赖协调提交；不能先覆盖再等待未来 reader。
尚未成功提交的计划不能提供可直接等待的 GPU token。依赖计划取消时须撤销/重规划相关依赖，不能留下永远不会 signal 的等待。

“提交成功”允许建立待完成依赖，不等于内容已经可被无等待读取。如果后端报告设备丢失或提交执行不可恢复失败，
相关历史代际必须失效，不能继续承诺候选内容有效。
present 失败与历史 GPU 写入失败需要分开：若图工作确已提交，按 token 管理其资源；是否将该结果作为算法历史由
owner 明确决定，不能因 present 返回值简单地提前销毁它。

## 5. 帧槽与历史槽不是同一个概念

frame slot 用于复用 CPU scratch、command pool、同步对象等；history slot 保存有算法意义的时序数据。
两者数目可以不同，不能以 `frameSlot % 2` 作为完整的读写选择与同步方案。

以三个 CPU 帧在飞、两个历史存储 H0/H1 为例：

```text
Frame A: read H0, write H1
Frame B: read H1, write H0
Frame C: read H0, write H1
```

这个映射只有在以下关系成立时才正确：B 读取 H1 等待 A 的写；B 写 H0 等待仍在读取旧 H0 的工作；
C 写 H1 等待所有读取旧 H1 的工作。相同队列中的提交顺序也需要正确的内存依赖，多队列时还需显式跨队列连接。
仅“轮换了两个索引”不提供这些保证。

实现可以选择等待并复用有限历史存储，或在预算内增加存储降低依赖阻塞。选择哪一种属于策略，但正确性条件不变：
一个写目标在被覆盖之前，旧内容的所有 reader 必须完成或在 GPU 执行顺序上已被排到覆盖之前。
每个候选历史都带 producer 与 reader 使用记录，资源层按这些事实退休 backing。

## 6. 历史有效性与初始化

常见失效原因包括相机切换/切镜、世界切换、视图数量改变、分辨率或 format 改变、算法配置不兼容、device 重建、
输入缺失以及历史 producer 未实际执行。算法也可根据运动、曝光或 jitter 变化选择部分失效，具体阈值由算法文档定义。

| 事件 | 默认安全处理 |
| --- | --- |
| 首次使用 | history 无效；使用当前帧生成初始化输出 |
| 相机切镜/世界切换 | 增加 historyGeneration，停止读取旧历史 |
| 尺寸变化 | 新规格资源；默认重新初始化 |
| shader/算法历史格式变化 | 新代际，重新初始化 |
| 某帧取消或 Pass 未执行 | 不提交新的历史 producer |
| resize 可兼容重采样 | 仅在显式声明迁移 Pass 后保留历史 |

默认初始化可以是 clear、当前帧拷贝或算法专用首帧 shader，由 helper 明确声明；池里存在旧像素不意味着历史有效。
部分区域写入需要记录有效范围或保证未覆盖区域有定义；不能只用一个全局 valid 布尔值掩盖未初始化区域。
Graph culling 必须知道历史写入是未来帧会消费的持久输出；否则当前帧无读取者时可能错误裁剪生产 Pass。

## 7. resize 与代际切换

新规格请求先建立候选记录并取得逻辑资源需求，物理实现成功后才向未来帧发布。旧 historyGeneration 的物理资源
由已提交帧保活，直到 GPU 完成后再回收。稳定 persistent key 可以指向新的代际，已经冻结的 FrameResourceView
仍指向旧版本。

resize 失败时，不得把尺寸不兼容的旧历史当成新历史。可以禁用历史累积或走预先声明的降级路径；若目标输出自身
无法满足要求，则取消计划并报告分配失败。旧记录可继续保留以便诊断或恢复，不影响旧提交的合法性。

## 8. 缓存阴影与其他持久资源

缓存阴影需要保存光源/阴影视图身份、atlas 区域分配、缓存内容有效性与更新条件。光源移动、投影改变、影响的
静态物体改变、atlas 区域重新分配都可能使内容失效；这与资源尺寸是否改变是两回事。

每帧需要重画的请求由 helper 决定，持久管理器提供已有效区域与待更新区域。若只更新 atlas 部分区域，必须正确
描述保留/覆盖语义，不能用整图丢弃旧内容的操作破坏其他有效缓存。图可保守按整 atlas 同步，细粒度区域优化后续实现。
曝光历史和长期 GPU 表遵循同样的版本、有效性和 producer/reader 契约，无需为每种效果新建独立物理分配器。

## 9. 线程、失败与回收

同一个 history key 的 acquire/commit/cancel 必须串行化或事务化，防止两个 helper 同时预留同一写目标。
不同相机的独立 key 可以并行处理。Worker 只读本帧 history lease 和解析结果，不决定全局“上一帧是谁”。
同一个相机需要多次渲染时，必须以明确的 view/execution 身份区分，或按 owner 定义的提交顺序维护历史链。

owner 销毁、相机释放和世界退出会撤销未来需求，并把记录置为退休；CPU lease、已录制命令、GPU reader/producer
仍存在时不能销毁资源。持久资源空闲清理策略不得把等待 GPU 的记录当成可立即驱逐。
帧准备失败撤销未发布预留；部分提交失败按实际 token 保留已提交部分，不能整体回滚其 GPU 事实。

## 10. 验证清单

- 首帧、切镜、世界更换、resize、device 重建时不读取无效历史。
- 多相机、多视图、同相机多次执行的历史身份与 metadata 不串用。
- 多帧在飞及多队列下，历史 read-after-write、write-after-read、write-after-write 均有有效顺序。
- 被裁剪、跳过、取消的写入不推进历史；历史生产者不会因只被未来帧消费而意外裁剪。
- 任务已提交但 present 失败时不提前释放资源，算法历史政策可重复验证。
- 共享 atlas 局部更新保留其他区域；重新分区触发内容失效而不是只更新 descriptor。
- 预算压力下等待/扩容/降级均不覆盖在途 reader；记录真实 stall、历史存储峰值和退休延迟。
