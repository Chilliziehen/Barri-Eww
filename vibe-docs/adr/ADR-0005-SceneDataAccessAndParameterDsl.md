# ADR-0005: Minecraft 场景数据接入与 TA 参数 DSL

- **状态**: Accepted；原全局执行限制与 D3/D5.2 的适用范围于 2026-11-05 经
  [ADR-0007](ADR-0007-DynamicFramePlanningAndUnifiedResources.md) 修订。TA DSL 的 A 类范围及未批准的 ABI 不因本次修订扩大。
- **整理日期**: 2026-11-06；本 ADR 是参数 DSL 的设计边界，能力清单 P25 与参数 ABI P26
  仍待独立固化，未实现的编译前端不因本文变成现有能力。
- **决策者**: 项目所有者 (Chilliziehen)、Claude
- **关系**: 规定「场景数据 → TA 参数 DSL」链路。引擎级 helper/Drawer 的动态执行遵守
  ADR-0007；TA DSL 与受控引擎扩展是不同接口。Presentation 所有权已由 ADR-0006 裁决。

---

## Context

TA 在 Editor 中编写渲染管线时需要访问场景数据(世界时间、相机位置、太阳角度等)，
并对其做运算；也需要访问**我们无法预先枚举**的第三方模组数据(如风力/风向)。

### Minecraft 26.2 现状(2026-07-26 反编译实测)

以下是当时反编译版本的环境属性记录，更新 Minecraft 版本时须重新核验；它不是
当前引擎已经完成相应数据适配或支持任意版本的声明：

- `BuiltInRegistries.ENVIRONMENT_ATTRIBUTE`：原版注册 48 个属性，命名空间分
  `visual/*`(雾色、雾距、天空色、太阳角、月相、星角、星亮度、云高、环境光色…)、
  `gameplay/*`、`audio/*`。
- `EnvironmentAttribute<Value>`：携带 `AttributeType<Value>`、默认值、取值范围，
  以及 `syncable` / `positional` / `spatiallyInterpolated` 标志。
- `BuiltInRegistries.ATTRIBUTE_TYPE`：值类型本身也是注册表(BOOLEAN、FLOAT、
  ANGLE_DEGREES、RGB_COLOR、ARGB_COLOR、INTEGER、MOON_PHASE…)，Codec 驱动，
  因此属性值可由数据包定义。
- `EnvironmentAttributeProbe`：每 tick 对玩家周围生物群系做高斯加权采样得到空间
  混合值，`getValue(attribute, partialTicks)` 再做 partial-tick 插值；渲染侧经
  `camera.attributeProbe()` 获得。
- `WeatherAttributes`：天气不是独立注册表，而是以 `EnvironmentAttributeMap`
  modifier 层(`BLEND_TO_GRAY` / `ALPHA_BLEND` 等)覆写基础属性。

**关键推论**：层叠、生物群系混合与时间插值全部由原版解决，最终值只需一次
`probe.getValue()` 调用即可获得。遵循该注册机制的第三方模组，其数据可被我们
枚举注册表自动发现，无需逐模组硬编码。

### 风险

若允许 TA 在每个 pass 写不受限脚本，会失去 DSL 的有界计算、资源访问和副作用约束。
这些限制针对 TA 脚本，不禁止可信引擎扩展在 Prepare/BuildTasks 中运行自定义逻辑；
扩展仍须遵守资源声明、线程与任务生命周期契约。

## Decision

### D1. 数据源分级：MVP 只做 Tier 1（注册表自动发现）

- **Tier 1**：装载期枚举 `ENVIRONMENT_ATTRIBUTE` 与 `ATTRIBUTE_TYPE`，导出机器可读的
  **能力清单**(属性 id、值类型、默认值、取值范围、是否空间插值、是否同步)，Editor
  以此作为数据调色板。清单另含我方内建源(相机矩阵、帧计数、视口尺寸、partial tick、
  渲染分辨率)。
- 遵循原版注册机制的第三方模组数据**自动出现在清单中**；我方不维护模组白名单。
- 环境属性取值经 `EnvironmentAttributeProbe`，不自行复现层叠/插值逻辑；相机矩阵、
  帧号等内建源走各自的明确适配入口，不能把所有场景数据都假定为环境属性。
- Tier 2(非注册表数据源)推迟，见 D5。

### D2. TA 脚本语言：自研受限 DSL

采用自研受限 DSL，由 Core 规划中的 ASM 后端在**烘焙期**编译为直线字节码；该后端尚未实现，不能把此决策当作现有能力。

- **理由(所有者裁决)**：控制权。通用嵌入式语言无法在结构上保证热路径零分配、零装箱、
  零反射，也无法阻止 TA 破坏游戏程序。
- DSL 表达力上限：仅声明过的具名输入、值类型(float/vec2-4/mat4/int/bool)、纯表达式与
  语句、无堆对象、无无界循环、除声明数据源外无宿主 API 访问。
- DSL 的目标是通过受限语法与生成代码在构造上保证求值零分配；该性质需要实现与测试
  证明。它不将 Prepare 的资源请求或整个帧计划阶段误标为零分配。
- 已评估并否决的替代方案：LuaJ 等解释器(不满足本受限 DSL 的性能与控制边界)；GraalVM
  polyglot(体量与预热开销，确定性不足)；Janino / Java 子集(烘焙期编译可行、性能可
  接受，但表达力过宽，防呆能力不足以满足本条的控制权诉求)。

### D3. TA 逻辑时间域：MVP 只做 A 类（参数计算）

三个时间域必须在创作模型中显式区分，Editor 不得提供跨域的通用脚本框：

| 时间域 | 内容 | 允许开销 |
| ------ | ---- | -------- |
| 烘焙期 | 静态图定义 + 参数 DSL → 生成代码 | 有界编译预算，不进入逐帧录制内层 |
| 装载期 | 校验 DSL 产物、**一次性解析数据源**和固定参数布局 | 一次性，可重入 |
| 每帧参数求值 | 读取声明输入、写本帧参数快照，交给 Prepare/BuildTasks 使用 | DSL 求值零分配、零反射、零解释 |

上表只定义 TA DSL 的时间域；帧计划、资源解析与绘制任务生成按 ADR-0007 执行，
不受原“只写参数并选择预录命令”的整体限制。

- **A 类 参数计算**：每帧执行，读取声明过的数据源，写入 frame-slot 参数块的固定偏移。
  **MVP 范围**。
- **B 类 图结构决策**：推迟，见 D5。
- **C 类 逐 draw / 逐物体 TA 脚本**：本受限 DSL 不开放。引擎级自定义 Drawer 可以
  遍历 RenderObjects、筛选材质并产生 RenderTask，也可以选择 GPU culling/indirect。
  原“Java 侧永久禁止逐物体逻辑”的全局表述已失效，不得用于拒绝合规 helper/Drawer。

### D4. 参数块布局编译期固定

Editor 声明参数块 schema，编译器分配偏移，DSL 求值代码写入当前帧的参数块。固定的是
此 schema 内的字段布局，不是永不变化的物理 buffer 地址；重载 schema 时生成兼容的新
产物与存储版本。参数求值内层不重新推导字段布局，FrameResourceView 可以在录制前
解析本帧 BufferSlice。P26 仍需独立定义具体 ABI，不能从本段猜测 wire offset。

### D5. 明确推迟项（记录，不实现）

以下两项**已明确推迟出 MVP，但不是放弃**，记录于此以免后续被当作未考虑过的缺口。

#### D5.1 Tier 2 外部声明数据源

用于不走原版注册表的模组数据(例如仅暴露静态方法的老式模组)。

设计草案：TA 在 Editor 声明 `{类名, 成员名, 签名, 语义类型}`；**装载期解析一次**，
生成字节码中为直接调用(如 `INVOKESTATIC`)，执行期零反射。源缺失时在装载期决议为
声明的默认值并记入 failure context——**不得产生每帧分支**。

落地前需先解决：类型安全校验、缺失降级策略、ClassLoader 可见性规则、第三方 API 的
线程安全契约(须假定非线程安全)。

#### D5.2 B 类 图结构决策

例如「下雨时启用雨幕 pass」。这是架构演进中**明确要做的方向**。

**TA DSL 的 B 类能力仍未批准**。原先仅允许全变体预烤或装载期重编的两条路线已不再
限制引擎架构；用户自定义 helper 已获准在每帧 Prepare 中决定资源集合、Drawer 和参与工作。

将来若把此能力开放到受限 DSL，需要另行定义有界表达、资源声明、冻结时机与失败语义，
并处理计划失效和 generation 退休；不能把可信 helper 的能力自动等同于 TA 脚本权限。

在 D5.2 落地前，TA 可用已批准 A 类参数驱动预先配置的混合，也可以使用已注册 helper
提供的声明式配置。helper 内部按 Prepare 协议做动态工作不等于开放通用图结构脚本。

### D6. 线程约束

`EnvironmentAttributeProbe` 挂在相机上，环境属性取值按宿主契约在客户端/渲染线程完成。
先将输入提取到一次执行稳定的 SceneSnapshot/参数视图，再由 helper 和 Drawer 消费；
Worker 不直接访问可变 Minecraft 对象。其他内建源同样登记各自的线程和生命周期约束。

## Consequences

- 目标 Editor 的数据调色板由宿主注册表导出，而非我方手写枚举所有属性；Editor 必须接受
  **能力清单**作为输入。该清单是一种新的产出物，其命名与格式需按 §8 登记。
- 能力清单需要一条导出链路：`Mod` 枚举注册表 → `Core` 序列化 → Editor 消费。
  `Mod` 只做枚举与转发，不含类型语义(§ 模块边界)。
- DSL 是 Core 中的新编译前端(文法、类型检查、ASM 后端)，适用 §4 覆盖率门槛。
- 原版属性值类型需映射进 DSL 类型系统；打包类型(如 `RGB_COLOR` 在线上是 int、语义是
  颜色)的映射必须显式，不得隐式当作整数运算。
- 图引用缺失的 Tier 1 属性时，在加载对应数据源/编译产物的阶段以具名属性缺失失败，
  不静默替换数据。宿主注册表或上下文换代需使对应绑定失效并重新校验，旧快照仍由其
  执行租约保护。
- 反编译所得 MC 源码仅作本地参考，置于已被 gitignore 的 `ref/`；任何 MC 源码不得进入
  版本库或被再分发。

## Open

以下问题不属于本 ADR 的裁决范围，留待后续提案：

- 能力清单的序列化格式与版本策略(随 Editor 一并设计)。
- DSL 文法细节与内建函数集合。
- Tier 1 属性在 MC 版本升级中被移除时，是否需要与 D5.1 一致的降级策略。

Presentation 所有权不属于 Open，已由 ADR-0006 裁决。本次未批准 P25/P26 的具体格式，
也未将 B/C 类能力扩展到受限 TA DSL。
