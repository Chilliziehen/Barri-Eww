# 总工作分解、依赖与阶段完成门

> 本计划覆盖后续代码工作，不表示这些任务已完成。不要用文件创建数推算完成率；按每卡的行为、失败路径和验证结果验收。编号是分派单位，多个紧耦合卡可由同一agent连续实施。

## 1. 任务卡文件与编号

| 卡片文件 | 编号 | 范围 |
| --- | --- | --- |
| [GraphTaskCards](GraphTaskCards.md) | F01、G01–G12 | Foundation基础值类型、图、Prepare/Freeze、编译、协调、扩展、图文档、最小闭环 |
| [ResourceTaskCards](ResourceTaskCards.md) | R01–R12 | registry、资产/材质、物理backing/descriptor、实际同步、history和压力 |
| [RuntimeAndIntegrationTaskCards](RuntimeAndIntegrationTaskCards.md) | X01–X14、S01–S10 | wire/Worker/提交/FFM/presentation/Mod，以及Shader与参考场景 |
| [ToolsAndOptimizationTaskCards](ToolsAndOptimizationTaskCards.md) | B01–B04、E01–E05、O01–O10 | 构建/平台/CI、Editor/参数表达式、缓存/并行/别名/特化/RT |

共68张任务卡。F01（Foundation基础值类型）为2026-11-15所有者批准新增：G01与R01此前都假设“基础任务已交付”，但原67张卡无人承担`00Foundation` §2–§13，该缺口会让M0/M1无法收口。G12与X08是同一最小端到端里程碑的Core和Native视角，实际验收复用同一测试，不重复创造两套执行器。G03接R01/R02、G10接R06/X03，接口共同评审后才可独立编码。

## 2. 推荐阶段

| 阶段 | 任务集合 | 入场条件 | 阶段产物与退出门 |
| --- | --- | --- | --- |
| M0 基线保护 | B01、B03 | 读现状/共享合同，保存当前测试与ABI证据 | Java25/PascalCase/m_规范迁移完成，旧golden/ABI/Mixin回归，Mac架构识别正确 |
| M1 纯逻辑模型 | F01、G01、R01/R02、G02/G03/G09 | M0完成 | Foundation身份/错误/限制值类型可测；generation/事务/canonical范围/多scope/注册版本可测，无driver依赖 |

| M2 图与执行状态 | G04/G05/G06/G07/G08、R03/R04的CPU部分 | M1合同稳定 | 完整Freeze/compile/cull/初始化/生命周期；fake gateway控制取消与错误，不能有stub |
| M3 物理与跨语言 | R07/R08/R09、X01–X07、B02 | M2能产生真实FramePlan | 所有权/实际state/普通binding/深复制/录制/显式submit/receipt/completion闭环，保留V1 |
| M4 第一条真实动态图 | R06、G10/G12、X08、S03最小值 | M3稳定 | clear→copy→READBACK真实Java→GPU，动态成员及resize，取消/部分提交可验 |
| M5 资产与多材质画面 | R03–R06完善、S01–S06、R10/R11、S07–S10 | M4与Shader反射可用 | 多shader同pass、动态shadow、lighting、成组TAA、透明保序、ToneMapping |
| M6 呈现与Minecraft | X09–X13 | M5输出合同与M3提交协调稳定 | 真实宿主安全窗口、scene提取、lightmap/tint、资源包reload、关闭重建；支持范围明确 |
| M7 工具与证据 | X14、B04、R12、G11、E01–E05 | 可在M2后并行纯文档/Editor模型，GPU统计等M4 | 有界dump/replay/metrics、Editor往返/可见编辑、CI required profiles |
| M8 独立优化 | O01–O07 | M5正确基线和可测指标 | 每项开/关等价、预算/退休完整，单项有收益证据 |
| M9 光追 | O08/O09 | M5/M8相关前置与实际硬件 | 0.3完整资源/descriptor/AS/SBT/trace/组合，fallback明确 |
| M10 联合交付 | O10与所有已启用能力 | 对应功能验收全部通过 | 长时动态压力、可复现构建、文档状态和真实能力一致 |

阶段按功能依赖组织，不要求等所有Editor工作完成才实现Shader，也不要求RT硬件可用才验收基础架构。某项未实现/未验收保持明确未完成状态，不能因被归为“可选”而从计划删除。

## 3. 必须遵守的依赖边

1. F01 的 Foundation 身份/错误/限制值类型先于 G01 范围值与 R01 registry；不能由下游各自定义不同ResourceHandle。
2. canonical范围与初始化规则先于compiler；不能在后端发现冲突再补图边。
3. asset CPU snapshot可先实现，但GPU ready只能在X05真实receipt之后；测试用fake接受事实时标清是mock。
4. descriptor/pipeline需要Shader接口反射；物理创建可先用已验证最小fixture，完整材质集成依赖S02。
5. request schema和Native ownership先于async enqueue；Worker先于submit；receipt与Native物理lastUse在同一个不可失败接受点推进。
6. history manager的纯状态可并行实现，真正成组发布验收依赖X05/X06；present结果不是producer事实。
7. 参考图中的Upload CPU Prepare最后执行，GPU copy在消费者之前；这不是任务实施依赖的环。
8. 多阴影scope是G02基线合同，不推迟到“优化”；同scope多primary续接则不在第一条基线。
9. readback和presentation都需要明确输出/最后使用，不能只实现一个“给我image handle”的getter。
10. 任何局部命令缓存需要完整lease和pending使用跟踪；缓存不能先于正确动态录制作为唯一执行路径。

## 4. 允许的并行分派与共享文件

| 并行工作 | 唯一写入归属与合并顺序 |
| --- | --- |
| G02图值与R01 registry | SharedContracts由一个集成人维护；Foundation.ResourceRange归G01/G02，不能两边各写 |
| G04–G06编译算法 | 同一个RenderGraphCompiler文件，推荐同agent/同工作区连续完整实现；分支实验不合stub |
| G08协调器与X07 Native gateway | 协议签名先确定，协调器用真实接口fake；gateway后补生产adapter，不改第二套状态机 |
| R07物理与X05提交 | Native GraphicsResourceManager只一位owner；提交接收账本接口共同审查；严禁两套queue锁 |
| S01资产解码与S02 Shader工具 | 容器schema与digest接口先冻结；各自文件隔离，shared golden联合验收 |
| S04/GBuffer与S05/Shadow | 共用material/scene/parameter布局由S03持有；scope值归G02；Shader编译注册列表由集成人更新 |
| Editor与Core文档loader | 共用schema/golden，不共用runtime handle；schema版本变化两侧一并提交 |
| Mac平台与业务渲染 | 平台只改classifier/库路径/报告，不能改变Native资源ownership绕过不支持设备 |

多人实现时分配不重叠文件；需同文件修改先明确一位集成人。合并不能只解决文本冲突，必须重新跑跨边界合同测试。不要把每个小卡开独立branch后长期各自改SharedContracts而不对齐。

## 5. 不允许隐去的配套工作

- 每新增public类型同时写规范注释、owner/thread/失败语义；getter不暗查全局latest。
- 每新增资源格式/usage/descriptor kind同时改Core枚举、Native映射、capability、wire、golden、负例。
- 每新增command同时改writer、catalog、validator、decoder、recorder、schema与真实执行；只分配opcode不等于实现。
- 每新增实现.cpp在CMake登记，每新source set在Gradle/CI登记，每新shader/include在生成manifest登记。
- 每新增跨帧保留对象必须有接收/关闭/取消/设备丢失/退休路径；GPU对象不依靠Java GC释放。
- 每新增缓存必须有完整key、budget、miss原因、驱逐及在途lease；每新增线程必须有停止/唤醒/join。
- 每新增图输出必须有类型/范围/最后usage与消费者lease；每新增外部import必须有ownership/state/completion合同。
- 每修改宿主hook须以本地目标jar精确descriptor与Mixin命中测试验证，不能按旧Minecraft版本印象编写。

## 6. 完成记录与估算方式

执行时为每张卡追加状态：NOT_STARTED / IN_PROGRESS / IMPLEMENTED_UNVERIFIED / VERIFIED / BLOCKED。记录责任人、分支/提交、实际文件、测试命令与结果、能力profile、已知限制、下一依赖。BLOCKED只表示该卡确实缺输入/环境，不把整个项目所有可并行工作停住。

不预先给伪精确工时。先完成M0/M1，用真实编译/审查/集成成本校准后估后续卡；较高风险是M3实际状态与提交、M6宿主提取/queue窗口、M9硬件RT。任何临时降范围必须明确哪些任务仍未完成及用户可见行为，不能更改验收标准使其自动变绿。

交付某卡的报告使用：[改动文件与职责]、[关键实现/生命周期]、[验证及实际profile]、[尚未完成项]四项事实。无需逐行复述代码，但必须能定位到函数及证明其失败路径。文档设计与实现发现不一致时联动更新本目录及arch/spec，不在代码旁另藏一个相互冲突的设计。
