# 实现差距、迁移与验证计划

配套 PlantUML：[全部图与源码](diagrams/README.md)。图展示目标设计，不改变实现状态。

> 本轮范围严格为文档。这里记录未来实施顺序，所有阶段都不是本次已完成的功能声明。

2026-11-06补充：[详细实施计划](../implementation-plan/README.md)已将下述阶段展开为文件/类型/字段/方法、算法、失败回滚、任务卡与测试矩阵；真实源码盘点见 [CurrentCode](../implementation-plan/Inventory/CurrentCode.md)。这里继续作为架构级迁移说明，具体候选接口以实施计划为准。

## 1. 当前已有基础

仓库已有 BECS 容器/表/命令读写与校验、Native `CommandBufferRecorder`、Vulkan pipeline/resource 材质化基础、FFM 校验和 presentation 边界、standalone demo 以及 Mod 呈现接管。具体支持范围以 [根 README](../../README.md) 和 [§9](../spec/CommandStreamFormat.md) 为准。

现有“材质化/materialization”表示将命令模块中的资源描述实现为设备对象，不等于本设计中的 BERenderMaterial 材质资产系统。

本次尚未实现：完整 RenderGraph 编译器、自定义 Prepare/BuildTasks 协议、统一逻辑资源 registry、Material 资产系统、跨帧 history 管理器、通用任务调度/动态图 FFM 协议。当前 Native 模块加载器不能仅凭文档描述就自动接收 FramePlan 或 MaterialHandle。

2026-11-06 核对现有呈现代码：可见 clear 路径逐帧 `recordClearCommandBuffer`，当前
`VulkanPresentationRuntime::submitAndPresentFrame` 接受单个 `VkCommandBuffer`；多 primary
序列、GraphOutput 查询和 host-image 合成矩阵是已批准方向/后续接口，不能当成全部已经提供。
当前 swapchain 创建仍使用空 `oldSwapchain`，teardown 存在 queue-idle 等待；细粒度 generation
退休是后续目标。实现文件中的旧 ADR-0003 注释应随对应代码改造同步修订，本轮不修改实现文件。

## 2. 旧设计修订矩阵

| 原条款 | 本次处理 | 保留内容 |
| --- | --- | --- |
| T0 图必须在 JIT 编译期完全解算、运行时无图遍历 | 按输入最早可用阶段划分，允许每帧准备/分析 | 静态特化、FFM 符号预解析、录制内层性能约束 |
| ADR-0001 GPU-driven 是唯一每帧形态 | CPU Drawer 与 GPU-driven 并存，命令按需生成 | BECS 批量跨界与后端中立 |
| ADR-0003 bake/load 强制预录、只 submit | 整体执行约束被 ADR-0007 替代 | 局部命令缓存作为可选优化 |
| BECS 只能加载期消费、每帧不读字节 | 动态批量流允许，新增内容独立验证/冻结 | 现有 wire layout、版本、opcode 与安全校验 |
| Runtime 只允许旧微内核白名单 | 增加帧计划、资源解析、任务调度与动态录制 | 提交/完成/借用对象归属仍明确 |
| Native/FFM 录制自动视为 critical | 按是否有界、阻塞、分配等实际语义判断 | 稳定符号提前解析和既有 non-critical API |
| ADR-0004/0006 presentation 预录矩阵 | 保留为特定呈现路径的设计与已固化 ABI 契约；区别于当前逐帧 clear 录制 | GraphOutput 与宿主/swapchain 分离 |
| ADR-0005 TA DSL 只做参数 | 与引擎 helper/Drawer 扩展分离 | 不擅自扩大受限 DSL；P25/P26 继续待裁决 |
| GraphOutput 由 RDG 创建拥有 | 图决定逻辑使用期限，经统一资源层物理分配 | presentation 不能无契约接管图资源所有权 |

旧 ADR 历史描述按状态标记阅读；已发布 ABI 不能因架构变更原位改义。原 superpowers 呈现计划仍是各自增量的历史/局部计划，不再作为世界图必须预录的全局依据。

## 3. 文档中的决策等级

- **已批准架构**：本目录职责分解、阶段顺序、逻辑句柄/物理组合映射、跨帧安全和自定义执行契约。
- **推荐第一版基线**：串行 Prepare、整帧冻结、保守范围、每帧编译、无同帧内存别名、无命令缓存正确路径、录制完成后统一提交。可以优化，但不能破坏契约。
- **设计级示意**：本arch目录的字段/方法用于解释语义；implementation-plan已给出具体Java/C++签名、字段与生命周期，按其权威章节实施。
- **已编写、待实施登记的候选规格**：implementation-plan给出了新FFM/API、资源wire、扩展注册、Editor schema、资产格式、RT增量和history预算。对应任务实施时登记版本并通过双侧golden与真实边界验证；候选文档不能原位改变旧ABI。

用户批准总体架构不等于批准任意 ABI 不兼容修改，也不等于已实现所有未来能力。

## 4. 建议迁移顺序

### 阶段 A：身份、访问与纯 CPU 计划

定义逻辑资源类型、View/range、ResourceNode、RenderingDescription 和冻结模型。用纯 CPU 图测试证明依赖、空工作、dirty 与多写者规则。现有 Vulkan 路径继续运行，不急于替换所有 loader。

完成条件：所有案例可输出稳定 FramePlan；缓存关闭正确；无隐藏物理句柄依赖。

### 阶段 B：物理 registry 与帧映射

在现有 resource materialization 基础上建立统一物理分配/租约接口，支持 owned/borrowed/transient/persistent 语义、generation、FrameResourceView、创建失败回滚和 GPU 完成退休。

完成条件：多帧 resize、共享 View、borrowed detach 和部分创建失败没有提前释放；对象计数可验证。

### 阶段 C：helper、Drawer 和任务

先用内建 clear/copy/简单物体 Drawer 验证 Prepare→BuildTasks；加入按批次任务、Worker 私有录制上下文和依赖提交。新的跨语言接口先走规格/版本/双侧测试，不复用 reserved field 偷传数据。

完成条件：同一图支持不同任务数和资源集合；故障可取消未提交工作；CPU 完成与 GPU 完成分开。

### 阶段 D：资产、材质与 history

建立最小 Texture/Shader/Material/Mesh 资产依赖，Material 实例与 per-object 参数，Descriptor/Pipeline 缓存，视图级 history 管理和跨帧同步。

完成条件：材质更换/热更新不会撕裂当前帧，history 正确处理首帧、resize、camera cut 和丢帧，共享资产不会重复分配。

### 阶段 E：完整场景与呈现接入

用动态阴影、GBuffer、Lighting、TAA 场景验证资源图与用户 Drawer，再按现行 GraphOutput 协议接入 presentation。Mod 保持生命周期与场景适配，不在游戏 hook 中内嵌完整编译器。

完成条件：资源数量动态变化、多材质、多视图和接管后的 fallback 均可验证，现有 clear/standalone 路径不回归。

### 阶段 F：有数据支持的优化

评估 FramePlan 缓存、JIT 特化、bindless/indirect、并行 Prepare、局部命令缓存和安全内存别名。每个优化必须有关闭后的正确基线、失效条件、性能计数和等价性测试。

不把整图预录重新引入为通过验收的前提。

## 5. 模块验收矩阵

| 范围 | 必须验证 |
| --- | --- |
| Resource registry | 无效 generation、类型不匹配、双重导入、View 共享身份、部分区间重叠 |
| 图编译 | RAW/WAR/WAW、循环、未初始化读、输出裁剪、副作用、空集合 |
| 冻结协议 | Prepare 后集合一致、冻结后 mutation 隔离、材质/场景版本匹配 |
| 分配与退休 | 同规格复用、尺寸换代、多帧在途、CPU/GPU 双租约、borrowed 禁止释放 |
| Material | 参数更新、贴图变更、Shader layout 变化、实例覆盖、图内依赖展开 |
| Persistent | 实际 producer history、读写重叠防护、初始化、resize/cut、取消/提交失败 |
| 绑定缓存 | 物理 generation、offset、layout 失效，不修改在途 descriptor |
| 任务 | 批次/排序、队列背压、取消、Worker 失败、pool 线程隔离 |
| GPU 同步 | 多队列读写、外部上传、资源所有权转移、真实 completion retirement |
| 命令缓存 | key 完整、无缓存等价、在途复用限制、scope/attachment 兼容性 |
| BECS/FFM | 新内容验证、冻结内存、边界生命周期、ABI 版本和异常 containment |
| 呈现 | GraphOutput generation、acquire 后取消、host resize detach、局部缓存失效 |

Native/Core/Mod 的实现测试继续服从 §4 和现有覆盖率门槛。文档变更本身只需结构/链接/冲突检查，不声称运行了实现验收矩阵。

## 6. 性能与调试度量

分别记录 Prepare、Freeze/Compile、Resolve、BuildTasks、CPU recording、submit、GPU 各 Pass、等待和回收时间。计数包括任务数、批次大小、资源池命中、Descriptor/Pipeline/命令缓存命中与失效原因、驻留字节、在途退休字节和图裁剪数量。

报告不能把 GPU 时间与 CPU 录制完成混为一谈，也不能仅以每帧 FFM 次数证明整个系统开销。编译型日志开关与现行 completed-frame metrics 保留；新增指标需要单独版本化记录。

## 7. 实际实现前仍需明确的细节

1. GPUResourceManager 跨 Core/Native 的 handle registry 和租约 ABI。
2. 帧任务包与动态 BECS 模块之间的具体装配格式。
3. 用户 helper/Drawer 注册、生命周期与代码生成接口版本。
4. 资产包格式、异步加载器和 Shader 编译服务。
5. 设备能力具体映射、内存预算与后端同步细节。
6. 精细子资源追踪、alias allocator 与缓存策略的第一版支持范围。

这些是已明确记录的实现规格工作，不影响总体职责和帧协议成立；在落地相应模块时解决，不以猜测填入现有固定 ABI。

## 8. 旧文档同步清单（2026-11-06）

本表记录对项目自有旧文档正文的复核范围，避免只在新设计入口声明优先级，而遗漏原实施约束。

| 旧文档 | 对齐内容 |
| --- | --- |
| [README](../../README.md) | 动态目标架构、当前能力、呈现增量与总体迁移的区别 |
| [CLAUDE](../../CLAUDE.md)、[spec-guard](../../.claude/skills/spec-guard/SKILL.md) | 指引与示例采用现行 T0/P30，不再用旧白名单触发重复确认 |
| [spec 总纲](../spec.md) | 最早输入阶段、构建能力与动态状态、Core/Native/Mod 职责 |
| [CodingConvention](../spec/CodingConvention.md)、[CodingConventionTs](../spec/CodingConventionTs.md) | 动态阶段边界、资源租约、可选 SSA/JIT、编辑器校验范围 |
| [CommentConvention](../spec/CommentConvention.md) | Worker/pool 并发、CPU 与 GPU 借用期限、逻辑与物理身份 |
| [BuildSystem](../spec/BuildSystem.md) | 编入能力与每帧策略区分，构建接口和既有开关保持兼容 |
| [Testing](../spec/Testing.md) | 实际动态链验收、按实现增量启用，生成代码分支另测，纯文档检查 |
| [ErrorHandlingAndLogging](../spec/ErrorHandlingAndLogging.md) | 动态预期状态、取消/部分提交失败、历史发布和阶段指标 |
| [FfmBinding](../spec/FfmBinding.md) | 符号提前解析、异步租约、既有协议与未实现入口区分 |
| [GeneratedArtifacts](../spec/GeneratedArtifacts.md) | 代码/图计划/物理映射/命令缓存独立有效期与 ClassLoader 保活 |
| [CommandStreamFormat](../spec/CommandStreamFormat.md) | 计划/资源/模板的确定阶段、每份交付验证、graphHash/槽位/代际区分 |
| [ProposedExtensions](../spec/ProposedExtensions.md)、[CHANGELOG](../spec/CHANGELOG.md) | P30 的覆盖范围和续订记录，P25/P26 保持原状态 |
| ADR-0001 / ADR-0002 | 动态帧职责与 BECS 批量边界，保留编码和版本约定 |
| ADR-0003 | 删除当前正文中的失效禁令全文，保留替代映射和历史动机 |
| ADR-0004 / ADR-0006 | 局部呈现设计、当前 clear 实现、未来图提交/查询的状态区别 |
| ADR-0005 | 受限 TA DSL 与用户 helper/Drawer 分开，未实现 ASM 不写成既有能力 |
| `docs/superpowers/specs/` 的两份呈现设计 | 正文、范围与验收对齐局部呈现，不施加世界图全局录制限制 |
| `docs/superpowers/plans/` 的两份呈现计划 | 任务和代码示例按局部增量解释，修订核实过的过期实现信息 |
| [VersionControl](../spec/VersionControl.md) | 已复核，无架构冲突；分支、MR 与 CI 流程不变 |

历史 CHANGELOG 保留当时的决策事实，由新的日期条目说明替代；不重写过去的批准记录。
源文件中的旧架构注释在后续实现改造时同步，本轮只更新 Markdown。
