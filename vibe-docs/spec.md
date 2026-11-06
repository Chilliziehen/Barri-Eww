# Barri-Eww 工程规约 (SPEC)

> 本文件是工程规约的**索引与总纲**。它固化项目关键指标 (T0) 与总体约束，
> 各细分领域的详细规约拆分到 `vibe-docs/spec/` 下的独立文档，便于长期维护。
>
> 项目设计意图 / 架构判断见 [`arch/README.md`](arch/README.md) 与
> [ADR-0007](adr/ADR-0007-DynamicFramePlanningAndUnifiedResources.md)。
> 本文件只关心**如何做 (how)**，不重复**做什么 / 为什么 (what / why)**。

---

## 规约状态与修改流程

- 本规约是长期 vibe coding 项目的契约。**已固化条款 (T0 及 §1–§5) 的任何修改
  必须先与项目所有者讨论并以其意见为准。**
- AI/协作者**有权直接提出规约扩充建议**，扩充建议统一进入
  [`spec/ProposedExtensions.md`](spec/ProposedExtensions.md)，标记为 `PROPOSED`，
  经所有者确认后方可提升为正式条款并迁入对应细分文档。
- 规约变更走正常的 git 流程 (见 §5)，分支/commit summary 使用 `docs/spec-*`。

---

## T0. 项目关键指标 (最高优先级，一切设计决策的仲裁标准)

> 当任意设计取舍与下列指标冲突时，以下列指标为准；三条指标之间冲突时，
> 按 **`[1] 性能 > [3] 兼容性 > [2] 可维护性`** 的顺序仲裁 (已确认)。

### T0[1] 性能敏感 —— 按输入最早可用阶段特化

**输入在编译期已经完备的工作必须尽早编译或特化；依赖当前帧输入的工作，在当前帧最早可正确确定的阶段完成。**

2026-11-05 所有者批准 P30 / ADR-0007：图编译、帧准备、GPU 命令录制是不同阶段。
允许 `Prepare → Freeze → 图分析 → 物理资源解析 → BuildTasks → Worker 录制 → 提交`。
不得再把“整图加载期预录、运行时无图遍历/调度”作为 RenderGraph 的架构前提。

- C++ 侧：对构建时已知的输入优先 `constexpr` / `consteval` / 模板特化 / `if constexpr`；
  后端及功能实现的编入/剔除走编译期宏注入 (见 §3)，不留运行时 dead branch。
  当前设备能力校验、资源驻留、光源数量、尺寸和任务状态是动态输入，允许在相应阶段处理。
- Java 侧：稳定图模板、类型与布局尽早特化；Panama downcall handle 在绑定创建/代码生成期
  解析并持有，不在逐帧或逐命令路径查找符号。动态资源集合、当前访问关系和任务数量可在
  本帧确定，允许有预算的图分析、逻辑资源解析和批次调度，不要求预枚举所有场景组合。
- Prepare/图分析/资源解析与 Worker 命令录制内层分开度量。准备阶段允许必要的受控分配，
  优先使用池、arena 和增量更新；录制内层不得依赖堆分配、装箱、反射、锁竞争、异常控制流，
  虚分派须被内联或在批次/阶段边界完成。自定义 helper/Drawer 不意味着逐 draw 强制虚调用。
- 资源与绑定缓存、图计划缓存、执行器局部命令缓存分别失效。命令预录由具体 Drawer/执行器
  按兼容性选择，必须存在无缓存的正确执行路径。BECS 可用于动态批量命令运输，新内容必须
  重新建立校验与不可变生命周期契约，不能沿用旧字节的校验资格。

### T0[2] 长期可维护 —— 严格规范原则

**所有代码必须严格遵守 §1 (代码规范) 与 §2 (注释规范)，无例外。**

- 语义完整优先于书写便利：**禁止任何缩写与语义缩减** (见 §1)。
- "一个文件一个类"：类/结构体的定义与实现按此拆分 (见 §1)。
- 关键算法必须在注释中标注原理并给出语义完整的伪代码 (见 §2)。

### T0[3] 高兼容性 —— 多变体构建原则

**必须提供多种构建变体，以适配不同平台、不同功能配置的需要。**

- 平台与功能实现是否编入产品，通过构建系统的编译期开关表达 (见 §3)。运行时必须校验
  真实设备的 features/limits，且可以在已编入能力内根据场景选择策略；这不等于动态启用
  未编入的后端。每帧资源/材质/任务变化不属于需要预枚举的构建变体。
- 所有编译期开关集中登记，禁止散落式新增 (见 §3 的开关注册表)。

---

## 模块拓扑

项目分为四个顶层模块，各自持有独立构建系统，**根目录不放置任何构建系统** (见 §3)：

| 模块       | 语言              | 构建系统  | 职责                                                                 |
| ---------- | ----------------- | --------- | -------------------------------------------------------------------- |
| `Native/`  | C++23             | CMake 4.4 | RHI/物理资源、绑定与命令录制、BECS 消费、GPU 提交/完成与呈现 |
| `Core/`    | Java (SE 25)      | Gradle    | 图定义/帧计划与可选 JIT 特化、helper/Drawer 协调、逻辑资产/材质、BECS 写侧及 FFM |
| `Mod/`     | Java (SE 25)      | Gradle    | Fabric 薄适配层：装载 Core/Native、接入宿主场景/设备与生命周期，不承担图编译或物理分配 |
| `Editor/`  | TypeScript (Node.js/Electron) | npm + electron-builder | 可视化 RenderGraph 编辑器 (产出图 JSON)；非 MVP 范围 |

> Core 与 Mod 的边界 (2026-07-19 所有者裁决)：一切编译/代码生成/FFM 逻辑属 `Core/`；
> `Mod/` 负责游戏侧装载、场景/设备适配与生命周期挂接，保持最薄，便于跟随 MC 版本演进 (对齐
> "不追内部实现类" 的非目标约束)。

上述表为目标职责，尚未全部实现；本轮只修改文档。统一资源层跨 Core 逻辑接口与 Native
物理实现，物理分配和销毁保持单一权威。资产系统、持久资源管理器及图分别提供逻辑所有权
和使用期限，详见 [架构总览](arch/ArchitectureOverview.md)。旧 Version 1 ABI、命令编码和
ADR-0006 的 GraphOutput/presentation 边界仍有效，架构更新不原位改变二进制协议。

根目录仅提供 [`build.sh`](../build.sh) / [`build.bat`](../build.bat) 作为跨模块构建入口 (见 §3)。

---

## §1–§9 / §1T 细分规约索引

| 编号 | 领域         | 文档                                                          |
| ---- | ------------ | ------------------------------------------------------------- |
| §1   | 代码规范 (C++/Java) | [`spec/CodingConvention.md`](spec/CodingConvention.md)  |
| §1T  | 代码规范 (TypeScript/Electron) | [`spec/CodingConventionTs.md`](spec/CodingConventionTs.md) |
| §2   | 注释规范     | [`spec/CommentConvention.md`](spec/CommentConvention.md)     |
| §3   | 构建系统     | [`spec/BuildSystem.md`](spec/BuildSystem.md)                 |
| §4   | 软件测试     | [`spec/Testing.md`](spec/Testing.md)                         |
| §5   | 版本管理     | [`spec/VersionControl.md`](spec/VersionControl.md)           |
| §6   | Panama/FFM 绑定层 | [`spec/FfmBinding.md`](spec/FfmBinding.md)              |
| §7   | 错误处理与日志 | [`spec/ErrorHandlingAndLogging.md`](spec/ErrorHandlingAndLogging.md) |
| §8   | 生成产物与 ClassLoader | [`spec/GeneratedArtifacts.md`](spec/GeneratedArtifacts.md) |
| §9   | BECS 命令流格式 | [`spec/CommandStreamFormat.md`](spec/CommandStreamFormat.md) |
| —    | 扩充建议     | [`spec/ProposedExtensions.md`](spec/ProposedExtensions.md)   |
| —    | 规约变更记录 | [`spec/CHANGELOG.md`](spec/CHANGELOG.md)                     |
