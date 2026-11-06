# §4 软件测试

> 服务 T0[2] (可维护)。测试是合入的硬门槛。

---

## §4.1 单元测试 (强制)

- **所有 C++ / Java / TypeScript 功能实现必须编写单元测试。** 无单元测试的功能实现不得合入。
- 单元测试与被测功能同变体可构建、可运行。
- 关键算法 (访问规范化、读写依赖、资源解析/退休、任务调度、历史选择与缓存失效) 须有
  针对边界条件的用例；实际引入 SSA、内存别名或 IR→ASM 优化时补充对应验证，不把这些
  可选技术当成动态图的实施前置条件。

**测试框架 (已确认)：**

| 语言 | 框架        | 所属模块          |
| ---- | ----------- | ----------------- |
| C++        | **Catch2**  | `Native/`          |
| Java       | **JUnit 5** | `Core/` / `Mod/`   |
| TypeScript | **Vitest**  | `Editor/`           |

## §4.2 回归与集成测试 (强制于新 feature)

- **每次新 feature 生成，必须执行回归测试与集成测试。**
- 集成测试须覆盖实际交付的跨语言路径，而非仅单侧 mock。P30 的目标链是图/场景/资产输入
  → Prepare/冻结/FramePlan → 物理资源解析 → BuildTasks/批量命令 → Panama → Native
  录制/提交/GPU 完成；既有模块按其已实现范围验证，不宣称整个链已经存在。
- JIT/生成代码路径实现后，另覆盖 IR → ASM → classload → 同一执行协议；手写 helper/Drawer
  不以存在 ASM 生成器为测试前提，优化路径须与无缓存/无特化基线验证语义等价。

### §4.2.1 BECS staged integration gate（分阶段替换）

在完整动态帧执行链或生成代码路径尚未实现并纳入测试的阶段，
**仅扩展既有 BECS resource table 的 feature** 可以暂以以下 staged integration gate
满足本节的跨语言验证要求：

1. Core JUnit writer test 必须生成 byte-exact 的 committed shared golden；
2. Native Catch2 test 必须读取同一 fixture、验证、解码并断言完整 schema fields；
3. 涉及 native materialization 的 feature 必须有 headless Vulkan integration coverage；
4. Java 与 Native 完整 unit/regression suite 及 Native `THREADED_RECORDING` on/off
   构建变体必须通过。

P19 landing 时须完成该 gate 的第一阶段替换：同一 Core JUnit 场景先 byte-exact 生成
committed module，再把**同一 Java-owned native `MemorySegment`** 经真实 Panama downcall
交给 Native module/lane validator，并精确断言成功或受检异常上下文。显式选择该 FFM
integration task 时，缺 library/symbol 必须 FAIL，不得 SKIP。该阶段只证明 §6.6 validation
boundary，不宣称 resource materialization 或 GPU execution 已跨 FFM。

当资源解析、动态任务边界或完整 Native loader feature 落地时，必须增加对应真实跨语言执行
测试；IR/compiler/generated ClassLoader 落地时再覆盖生成代码分支。P19 不得为尚未存在的
接口创建占位实现，也不能替代动态执行正确性的验证。现有 headless Vulkan tests 在本地缺 driver/required feature
时可 SKIP；CI 负责提供已验证的软件 Vulkan 环境，环境缺失不得作为通过。

该条只是一项可验证的分阶段门禁，不放宽最终的 Java-to-Native end-to-end 要求。

### §4.2.2 动态架构的增量验收（P30）

以下用例随对应功能实现进入门禁，不表示当前代码已经提供这些功能，也不要求文档变更
构造占位实现。详细矩阵见 [MigrationAndValidation](../arch/MigrationAndValidation.md)。

| 实现范围 | 必须覆盖的行为 |
| --- | --- |
| 图/访问声明 | 资源集合增减、Material/View 共享身份、RAW/WAR/WAW、未初始化读、空输出与副作用裁剪 |
| 资源解析 | 同逻辑身份换物理代际、旧帧租约、创建失败回滚、borrowed 资源所有权 |
| Prepare/BuildTasks | 冻结后访问不能扩大、场景/材质版本稳定、任务数变化及批次排序 |
| history | 首帧/resize/cut 初始化、未提交读写预留、已提交 producer/readers、取消后不发布假历史 |
| Worker/提交 | CPU 完成与 GPU 完成分离、线程私有池、背压、未提交取消与部分提交失败 |
| 动态 BECS/FFM | 新内容独立验证和冻结、符号预解析、arena 覆盖消费期、旧 ABI 兼容 |
| 局部缓存 | 缓存关闭正确、资源/绑定/Pipeline/scope 换代失效、不省略本次 GPU 同步 |
| 呈现衔接 | 明确当前局部 ABI 的能力、GraphOutput 代际交接、acquire 后失败仍履行帧协议 |

不得把“没有逐帧命令录制”作为动态图通过验收的必要条件。性能比较分别统计准备、图分析、
物理解析、任务生成、录制和 GPU 时间；正确性不能由缓存命中率代替。

## §4.3 CI 门禁 (强制于向 dev / master 的 MR)

- **所有向 `dev` / `master` 的 MR 必须经过 CI，CI 使用 GitHub Actions。**
- CI 未通过的 MR 不得合并。
- CI 至少运行：两侧构建 (多变体)、单元测试、回归测试、集成测试。

---

## §4.4 CI 构建矩阵 (已确认基线)

MVP 阶段 Native CI 使用分层矩阵（P29）：

| 操作系统 | Native backend | `THREADED_RECORDING` | 运行门禁 |
| -------- | -------------- | -------------------- | -------- |
| Linux | `BARRIEWW_BACKEND_VULKAN=ON` | `ON` / `OFF` | build + Catch2 + lavapipe Vulkan integration |
| Windows | `BARRIEWW_BACKEND_VULKAN=OFF` | `ON` / `OFF` | backend-neutral build + Catch2 |

固定规则：

1. Linux 缺失 lavapipe、required Vulkan capability 或 headless execution 环境时必须 FAIL，
   不得 SKIP 后伪装通过。
2. Windows cell 只证明 backend-neutral C++/FFM build compatibility，不宣称 Windows Vulkan
   backend 或 GPU execution 已通过 CI。
3. Windows Vulkan compatibility 是显式 coverage gap；在取得可靠、可复现的 Windows Vulkan
   SDK + software ICD 分发和安装方案后，须先修订本矩阵再启用，不得静默改变。
4. C++ coverage gate 由 Linux Vulkan `THREADED_RECORDING=ON` cell 执行并保持 §4.5 的 90%。

## §4.5 覆盖率门槛 (已确认，CI 硬门禁)

| 语言              | 最低行覆盖率 |
| ----------------- | ------------ |
| C++ (`Native/`)   | **≥ 90%**    |
| Java (`Core/` / `Mod/`) | **≥ 90%**    |
| TypeScript (`Editor/`) | **≥ 70%** |

- 覆盖率由 CI 采集 (C++: gcovr/llvm-cov；Java: JaCoCo；TS: Vitest coverage)，
  低于阈值即阻断合并。
- 阈值按模块整体计；不得以关闭关键路径测试的方式凑数。

## §4.6 纯文档变更验证

仅修改设计/规约时，检查相对链接、代码围栏、冲突条款、目标与实现状态区分、台账和差异范围。
涉及 ABI 文档时核对字段/编码/示例保持现有协议，除非相应 ABI 修订已经单独批准。
纯文档不需要新增占位单元测试；没有运行构建或 GPU 测试时应如实说明，不以文档检查冒充实现验收。
