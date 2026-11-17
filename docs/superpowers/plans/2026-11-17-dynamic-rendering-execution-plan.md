# 动态渲染架构执行工作计划（文档忠诚 · 架构忠诚 · 阶段门禁 · 端口性硬指标）

> 制定日期：2026-11-17。基线分支：`feature/rendering-naming-baseline`（HEAD `2907c58`）。
> 本文件是执行期的工作计划与工作规范；不定义任何字段、签名、协议或算法——那些只能来自下方权威链。
>
> **与既有计划的关系**：`2026-11-15-dynamic-rendering-work-plan.md` 保留了阶段编号、卡片清单、V 编号分配与历史看板；
> 本文件在其之上补齐**端口性缺陷实测清单**、**循环协议的可执行化**、**测试反模式禁令**与**当前精确基线**。
> 两者冲突时以本文件为准；每完成一张卡，同批回写 2026-11-15 文件 §8 看板，禁止两份看板说法不一。

---

## 0. 权威链与冲突裁决（自上而下，不可越级）

| 级 | 来源 | 用途 |
| --- | --- | --- |
| T0 | `vibe-docs/spec.md`、`vibe-docs/spec/*.md`（含 §1T、§1.1 命名、§2 注释、§3 构建开关、§3.6 ABI 交接、§4 测试、§5 Git、§6 FFM、§7 错误、§8 生成物） | 最高裁决 |
| T1 | `vibe-docs/adr/ADR-0007-DynamicFramePlanningAndUnifiedResources.md` | 架构决策 |
| T2 | `vibe-docs/arch/`（16 篇契约 + `diagrams/`） | 模块边界、所有权、提交权威、同步模型 |
| T3 | `vibe-docs/implementation-plan/`：`SharedContracts.md`（跨模块唯一命名）、`CodeDesign/`（00–16）、`DesignRationale/`、`Execution/`（`AgentProcedure.md`、四份任务卡、`WorkBreakdown.md`、`ValidationPlan.md`）、`Inventory/`（`CurrentCode.md`、`FileIndex.md`） | 类型/字段/方法/算法/生命周期/卡片范围 |
| T4 | 本文件 + `2026-11-15-dynamic-rendering-work-plan.md` | 组织、门禁、进度 |

**裁决规则（P-A 文档忠诚的具体化）：**

1. 类型名、字段名、方法签名、参数顺序、枚举项与 wire 值、状态机边、失败路径、释放责任，全部照抄 T3；出现“名字差不多”的自造类型即视为违规（例：不得自建 `ResourceManager` 替代 `LogicalResourceRegistry`）。
2. 字段表写语义列表（如 `width/height`）时，必须展开为独立成员 `m_width`/`m_height` 与准确类型访问器，不得把斜杠当一个字段名。
3. 伪代码里的便利函数不是既有 API。缺接口 → 回到 T3 对应章节补定义，或按 `vibe-docs/spec/ProposedExtensions.md` 的“提案→批准→台账”流程补齐；**禁止**先写空壳再补语义。
4. 发现 T3 内部矛盾（两卡描述同一类型但签名不同）→ 记录可复现反例、给出修订提案、指定 Integrator 改权威文档与全部调用方；不得靠隐式全局状态补洞。
5. 每轮接卡前必须重读该卡的 `CodeDesign` 章节与相关 `arch/` 篇；不得以“我记得”替代引用。

**架构忠诚（P-B）的可检查判据：**

| 判据 | 反例（立即拒绝） |
| --- | --- |
| Core 只做 Prepare/冻结/图编译/物理解析/任务生成 | Core 声称某次 GPU 提交成功 |
| Native 独占设备对象与实际提交权威 | 两条队列锁分别提交同一队列 |
| Worker 只录制，不回调 Java、不读 Java `MemorySegment` | 异步任务持有 Java 内存段 |
| 冻结后图只允许缩小访问 | 冻结后新增 pass/附件 |
| 描述符保活实际 backing | 描述符指向已退休槽位 |
| 提交成功事实先记账再对外可见 | 先报成功后记账 |
| 无图不可见的 GPU 工作 | 隐式上传/隐式清屏回退 |

违反任一条 → 该卡回 `IN_PROGRESS`，不得进入测试门。

---

## 1. 当前基线（2026-11-17 实测，非推算）

| 项 | 事实 | 证据 |
| --- | --- | --- |
| 分支 | `feature/rendering-naming-baseline`，200 提交，工作区干净（仅 3 个未跟踪文件：`CODELY.md`、`.codely-cli/`、`draft.cpp`） | `git status`、`git log --oneline` |
| P0（B01、B03） | VERIFIED：命名迁移、Darwin `.dylib`、arm64 分类器、Mod 资源映射、命名检查器 | 2026-11-15 文件 §8 |
| P1（F01） | VERIFIED：Java 14 类型 + Native 13 头镜像 | 同上 |
| P2 | IN_PROGRESS | 见 §1.1 |
| Java 渲染层 | `Core/src/main/java/BarriEww/Core/Rendering` 共 **106** 个类型：Foundation 18、Resources 13、Graph 25、Extensions 6、Assets 18、Materials 14、Bindings 12 | `find` 实测 |
| Native 渲染层 | 仅 `Native/include/BarriEww/Rendering/Foundation` 13 个头（F01 镜像），无图/资源/材质镜像 | 目录实测 |
| 测试基线 | Core 216 项（`60ae1fb`）、Mod 86 项、Native 四变体、命名检查 0 违规、JaCoCo ≥90% | 提交正文 + ctest 摘要 |

### 1.1 P2 剩余（严格按依赖顺序，一张卡一提交）

1. `MaterialInstance`（参数值与 schema 绑定、sha 级不可变性）
2. `MaterialObjectOverrides`（按 leaf 的覆盖、覆盖范围⊆实例参数域）
3. `MaterialSnapshot`（实例 + 覆盖的冻结视图，引用冻结后只缩小）
4. `MaterialSelection` → `MaterialSelectionSnapshot`（选择结果与冻结快照，落在 `CodeDesign/05AssetsMaterials.md`）
5. G02 收口：`PreparedPass`、`FrozenGraph`、多 scope（`CodeDesign/02GraphCompiler.md`、`arch/RenderGraph.md`）
6. 然后才进 P3：G04 → G05 → G06（同一 agent 连续）、G07、G08

`MeshAssetContent` 依赖 `Scene.AxisAlignedBounds`，随 P6 的 S03 场景值类一起做，**不提前造占位**。

---

## 2. 六项硬性要求 → 可检查落地规则

| 要求 | 落地规则 | 检查方式 |
| --- | --- | --- |
| R-1 文档绝对忠诚 | §0 裁决规则 1–5；每卡开工先写“文件清单 + 将调用的确切 public 签名” | 提交正文附引用章节；review 比对签名 |
| R-2 架构完全忠诚 | §0 架构判据表 | 每卡交付声明所有权/线程/失效/释放 |
| R-3 分阶段 + 单测门 | §3 阶段表；单卡实现次序固定；阶段末全量回归 + V 编号 | 阶段未过门保持 `IN_PROGRESS` |
| R-4 循环直到全部完成 | §6 循环协议；只在真实阻塞时停 | 每轮产出卡号/证据/下一卡 |
| R-5 代码质量 | §4 质量规范（命名/注释/错误/FFM/无占位/覆盖率） | 命名检查器 + 编译警告 + JaCoCo + review |
| R-6 端口性与可复现 | §5 规范 R1–R14 + 实测缺陷清单 + 风险清单 | §7 换机验收清单 |

---

## 3. 阶段计划（P0–P12，卡片来自 `WorkBreakdown` M0–M10）

| 阶段 | 卡片 | 状态 | 退出条件（摘要） |
| --- | --- | --- | --- |
| P0 | B01, B03 | VERIFIED | 命名 0 违规；四变体构建；7 C 符号与 7 golden 字节不变 |
| P1 | F01 | VERIFIED | 值类型 + 溢出/无回绕测试；两语命名 0 违规 |
| P2 | R01, R02, G01, G02, G03, G09 | IN_PROGRESS | §1.1 全部完成；V001–V005、V014、V015、V020 纯状态部分通过 |
| P3 | G04–G08 | NOT_STARTED | G04→G06 联跑 + ≥90% 覆盖；G07/G08 fake gateway 状态机完备；V006–V013、V016–V019 |
| P4 | R07–R09, X01–X03, B02 | NOT_STARTED | 每 operation golden；Arena 立即关闭用例；旧 7 符号与 BEC 字节不变；V028–V031、V053–V055、V064 |
| P5 | X04–X07 | NOT_STARTED | 录制不 submit；先记账后可见；部分提交只推进已接受批次；device lost 隔离；V032–V035、V056–V063 |
| P6 | R06, G10, G12, X08, S03 | NOT_STARTED | 连续两次动态执行像素 readback 确定；resize 旧 backing 延后退休；V017、V041–V043、V063 |
| P7 | R03–R06, R10, R11, S01, S02, S04–S10 | NOT_STARTED | V021–V027、V036–V040、V044–V052、V065–V070；shader 反射与参数 byte-exact |
| P8 | X09–X13 | NOT_STARTED | V071–V077；26.2 精确 descriptor + Mixin 命中证据；无安全窗口证明则 feature 关闭 |
| P9 | G11, X14, R12, B04, E01–E05 | NOT_STARTED | 图文档往返（>2^53 标识、未知 schema 拒绝）；Editor 全流程；CI required profile 缺失即红 |
| P10 | O01–O07 | NOT_STARTED | 逐项开关 + 开/关等价 + 预算/退休完整 |
| P11 | O08, O09 | NOT_STARTED | 硬件不支持则保持 disabled 并登记未验收项 |
| P12 | O10 | NOT_STARTED | 长时动态压力、可复现构建、文档一致性审计 |

**单卡实现次序（固定，不得调换以求先编译）：**

```text
值类型与校验 → 候选状态 → 核心算法 → 失败回滚 → 发布/释放 → 调用方接线 → 测试
```

**阶段门（五个门全过才算阶段完成）：**

1. 单元测试门：本阶段全部卡的单测通过，0 意外 skip。
2. 故障注入门：构造失败、取消、部分提交、设备丢失、重复 close、宿主失效。
3. 集成门：本阶段 V 编号通过；跨语言卡必须真实 FFM/GPU，不接受 mock。
4. 变体门：Native `BARRIEWW_BACKEND_VULKAN` ON/OFF × `THREADED_RECORDING` ON/OFF 四变体 ctest。
5. 端口性门：§7 清单本轮相关项全过。

---

## 4. 代码质量规范（照搬 spec，不新增解释）

1. **命名（§1.1、P31）**：类型/文件/包/命名空间 PascalCase 完整词；成员（含 `static final`）`m_small_snake`；方法/形参完整 camelCase 且声明与实现一致；全局 `g_small_snake`；枚举项 `UPPER_SNAKE_CASE` 且 wire 显式编码，不用 ordinal；一个顶层类型一个同名文件；**不新增 `record`**。
2. **注释（§2）**：仅 `/** */`，英文；跨语言边界首行 `@note ThreadSafety`、`@warning MemoryOwnership`；`@param` 带类型；解释为什么/所有权/生命周期，不复述代码；不通过注释与用户对话。
3. **错误与日志（§7）**：Java 控制层抛 `RenderingOperationException`；Native 用 `std::expected`/结构化 status；跨 `extern "C"` 捕获全部异常并归一；慢路径详细诊断，热路径不分配、不做日志 I/O（受 `BARRIEWW_CRITICAL_HOTPATH_LOG` 约束）。
4. **FFM（§6、09）**：符号在绑定创建期解析校验；只用 Java 25 正式 API（`Arena`/`MemorySegment`/`Linker`），不用预览特性；异步只引用 Native 自有副本。
5. **生成物（§8）**：图 JSON、shader manifest、golden 可重建且字节确定；测试不静默覆写 committed fixture；生成器/解码器/校验器/测试同批修改。
6. **开关（§3.2/§3.3）**：任何编译期开关先登记；不新增未登记宏；不用运行时 flag 代替编译期裁剪。
7. **零占位**：禁止生产分支 `UnsupportedOperationException`、永远 `true/null/0` 的默认实现、空 `catch`、只建类不接线。
8. **覆盖率**：Java/C++ ≥90%，TS ≥70%；不为达标写无意义访问器测试。
9. **所有权先答六问**：谁拥有、初值、谁写、谁读、是否跨线程、何时失效、最后谁释放。答不上来 → 回 T3，禁止用 `static` 缓存或 `ConcurrentHashMap` 掩盖。
10. **Git（§5、§2.7）**：一卡一分支/一提交，前缀 `feature|fix|refactor|test|chore|docs/<work>`；功能只合入 `dev`，`master` 只从 `dev` 来；**不直接改 `dev/archreform`、`docs/*` 设计分支**；提交正文六字段（改动点/影响范围/相关文件/改动思路/功能性变化/非功能性变化）；未授权不推送。

---

## 5. 端口性与可复现规范（P-E 的完整化）

**目标：全新克隆、任意机器、任意 OS、路径含空格、大小写敏感/不敏感、离线，都能从零构建并通过同一套测试。**

| 编号 | 规则 | 检查 |
| --- | --- | --- |
| R1 路径锚定 | 脚本/构建配置以自身目录为锚；仓库文件不出现绝对路径。唯一例外：spec §3.6 的 `barriewwNativeLibraryPath` 必须绝对文件路径，且不得扩散到其他 property | `rg -n "/Users/\|/home/\|[A-Za-z]:\\\\"`；从任意 cwd 调用 `build.sh` |
| R2 不引用本地文件 | 不假设 home 下 SDK/缓存/素材/截图/反编译输出为构建输入；测试数据经构建系统推导 | 全新克隆 + 空缓存构建 |
| R3 依赖用成熟库 + 双锚定 | 路径/JSON/压缩/图像/SPIR-V 反射/哈希一律用成熟库；**依赖必须 commit SHA + 校验和双锚定**，thirdparty 只在模块目录内（`Native/thirdparty/` 或 FetchContent 到构建目录）；根目录不得新增构建系统 | 依赖清单 + `URL_HASH` + license 记录 |
| R4 跨 OS 构建 | `build.sh`/`build.bat` 同构 CLI；Darwin `.dylib` 且区分 arm64/x86_64；不把 arm64 当 x64；Windows 不落到 x64 兜底 | 三平台脚本分支 + 含空格路径 |
| R5 工具链可复现 | Java 25、Gradle 9.6.1、CMake 4.4、C++23、Catch2 3.5.4、JUnit 5.11.4、Mockito 5.18.0、Node 26.13.0/npm 11.20.0；shader 编译器 manifest 记录版本/参数/include 摘要 | 版本清单比对 |
| R6 能力诚实 | 按实际 enabled capability 判定，不按机型/OS 猜；不支持明确拒绝并保留 CPU/mock 与独立 demo 路径；不建第二设备绕过宿主借用边界 | capability probe 报告 + 拒绝路径测试 |
| R7 不依赖本机时序 | 并发用 latch/受控 scheduler，不用 `sleep` 猜时序；随机固定 seed；枚举与依赖输出稳定排序；除规定位级断言外不做跨平台浮点比较 | 重复运行 |
| R8 构建目录可抛弃 | 任意 build 目录可删可重建；`git clean -xdf` 后一键构建通过 | 清理后全量构建 |
| R9 离线可重放 | 依赖获取支持“锁定存档 + 校验和”离线路径（预取 cache）；不能只在有网时可用 | 断网/离线 cache 构建 |
| R10 只读源码目录 | 构建不写源码树；committed fixture 只由独立更新命令产生 | 只读挂载/权限测试 |
| R11 行结束符与可执行位 | 必须提交 `.gitattributes`：`* text=auto eol=lf`、`*.sh text eol=lf`、`*.bat text eol=crlf`、`*.becs binary`、`*.png binary`、`gradlew text eol=lf`；shell 脚本保留 exec 位 | `git check-attr`；Windows 检出后跑 golden |
| R12 文件名与大小写 | 不制造仅大小写不同的路径；Java 包迁移用“原路径→临时名→目标名”两步 rename；不在大小写不敏感 FS 上产生重复包 | `git ls-files` 扫描 |
| R13 Windows 路径长度与保留名 | 深层 `BarriEww.Core.Rendering.*` 包路径 + 长 build 目录可能超 260；测试/脚本避免 `CON`/`AUX` 等保留名；CI 记录是否启用 long path | Windows 构建日志 |
| R14 依赖获取不绑单点 | Gradle wrapper 不得只指向单一镜像：保留 `distributionSha256Sum`，并在文档记录官方源回退；FetchContent 提供 `FETCHCONTENT_SOURCE_DIR_*` 离线注入路径 | 断网 + 指定本地源码目录构建 |

### 5.1 已实测的端口性缺陷（纳入对应卡，不是假设）

| 编号 | 缺陷 | 证据 | 处置卡 |
| --- | --- | --- | --- |
| D-1 | Gradle wrapper 只指向腾讯镜像，且缺 `distributionSha256Sum`，换网/离线/供应链校验均不可验证 | `Core/gradle/wrapper/gradle-wrapper.properties`（无 sha，`mirrors.cloud.tencent.com`） | B04（P9），已在 P0 记录 |
| D-2 | 仓库无 `.gitattributes`：`TestData/*.becs` 在 Windows `autocrlf` 检出后可能被改写，直接破坏 7 份字节级 golden | 仓库根无该文件；golden 走 `BARRIEWW_TEST_DATA_DIRECTORY` | B04，且必须先于任何 Windows 验证 |
| D-3 | Catch2 用 `GIT_TAG v3.5.4`（可变 tag）而非 commit SHA，无 `URL_HASH`，违反 R3 双锚定 | `Native/tests/CMakeLists.txt` | B04 |
| D-4 | 测试数据目录以配置期绝对路径注入编译定义，源码树移动后指向失效 | `BARRIEWW_TEST_DATA_DIRECTORY="${CMAKE_CURRENT_SOURCE_DIR}/../../TestData"` | R12（P9），本阶段记录 |
| D-5 | Editor 无 `package.json`，CI job 永久跳过（绿灯不代表验证） | `Editor/` 目录实测 | E01（P9） |
| D-6 | `Core check`/`jacocoTestCoverageVerification` 依赖 `nativeIntegrationTest`，缺 `-PbarriewwNativeLibraryPath` 直接失败；该路径按 §3.6 必须绝对 | `Core/build.gradle.kts`、`Mod/build.gradle.kts:71–194` | 已在 P0 记录，写入 §7 步骤 |
| D-7 | Native 构建目录落在模块内且命名含 host（`Native/build-root-<config>-threaded-<on|off>`），两份并行变体易互相污染 | `build.sh`、`.gitignore` | B04 |
| D-8 | GPU 用例缺 driver 时无条件 SKIP，SKIP 会被当成通过 | `CurrentCode.md` §5.3 | B04 后把 required profile 变红 |

### 5.2 其它可预见问题（写入工作规范，遇到即按此处理）

| 风险 | 表现 | 处理规则 |
| --- | --- | --- |
| 路径含空格 | shell 未加引号、CMake `-D` 被拆、Gradle property 截断 | 一律 `"${...}"`；`-D` 用数组传递；测试固定跑一次含空格路径 |
| 大小写不敏感 FS | 重命名后 git 只记删除不记新增，或出现两个“同名”包 | 两步 rename；`git ls-files` 校验 |
| CRLF 污染 wire/golden | 字节比较失败且平台相关 | R11；golden 读取用二进制流 |
| JDK 25 缺席 | `languageVersion = 25` 无 toolchain 可解析 | 文档锁定 JDK 来源；不开启隐式 toolchain 下载跑 CI |
| Vulkan SDK/驱动缺失 | 配置期失败或运行期崩溃 | R6：配置期明确报错，运行期拒绝并给 CPU/mock 路径 |
| MSVC 与 C++23 | `/utf-8` 已加；`std::expected`、指定初始化器等支持差异 | Native 四变体在 Windows 记录编译器版本；不引入编译器专属扩展（`CMAKE_CXX_EXTENSIONS OFF`） |
| 测试挂死 | 循环逼近 `Long.MAX_VALUE` 制造耗尽会把测试 JVM 挂死（本项目已触发过两次 5 分钟超时） | 为被测类型加包内可见“起始值”构造直接造临界态；禁止用循环逼近极值 |
| 批量成员改名 | 文本级替换命中同名 Vulkan/std 成员（`layerCount`、`clearValue`、`buffer`、`image`、`baseMipLevel`），逐轮修复产生 `m_m_` 前缀叠加 | 先 Clang AST JSON 取声明清单精确改声明，再按编译器 `file:line:col` 逐站点修访问 |
| ~~反编译~~ 产物入仓 | 反编译源码被提交或作为编译输入 | §8 边界；输出只落 `build/`/临时目录 |
| 单点网络镜像 | 换区域后依赖拉取失败 | R9/R14 离线注入路径 |
| 只读源码树 | 构建写回源码目录导致 CI 失败 | R10；产物只进 build 目录 |
| 时区/locale | 时间戳、数字格式、排序不稳定 | 输出统一 UTC + `Locale.ROOT` + 稳定排序 |
| 符号可见性 | `CXX_VISIBILITY_PRESET hidden` 下漏导出 | 每次改动 7 个 `extern "C"` 符号后跑 `nm` 核对 |

---

## 6. 循环执行协议（agent 连续工作直到全部完成）

### 6.1 单轮算法

```text
LOOP
  1. 读 §3 阶段表与 WorkBreakdown 依赖，取编号最小、blockedBy 为空、前置 VERIFIED 的卡
  2. 若无可行卡：
       存在 NOT_STARTED/BLOCKED → 输出阻塞清单（卡号、缺什么、谁能解除），继续执行不受影响的其他卡
       全部 VERIFIED → 进入 6.3 最终审计
  3. 认领：状态 IN_PROGRESS，记分支；读 §0 规定的全部文档
  4. 写文件清单 + 将调用的确切 public 签名 + 六问（owner/线程/失效/释放）
  5. 实现：值类型与校验 → 候选状态 → 核心算法 → 失败回滚 → 发布/释放 → 调用方接线
  6. 测试：纯状态 → 负例/故障注入 → 真实边界（FFM/GPU/宿主）
  7. 质量门：§4 自查 + §3 阶段门 + 相关端口性项
  8. 更新看板与 Inventory，写四项交付事实（改动文件与职责 / 关键实现与生命周期 / 验证命令与真实 profile 含 skip 数 / 尚未完成项），按六字段提交
  9. 状态置 VERIFIED；回到 1
```

### 6.2 阻塞规则

- `NOT_STARTED → IN_PROGRESS → IMPLEMENTED_UNVERIFIED → VERIFIED`；失败回 `IN_PROGRESS`；确缺输入/环境置 `BLOCKED` 并写解除条件与负责人。
- `BLOCKED` **不得**让项目停下：继续做不受影响的卡；同一阻塞连续三轮无进展才升级。
- 禁止把一张卡拆成“先建类、后接线”两张来提前标完成；禁止用 TODO 列表代替未完成路径。
- 同文件并行改动必须先指定 Integrator；合并后重跑跨边界合同测试，不能只解文本冲突。

### 6.3 终止条件与最终审计

只有全部卡 `VERIFIED` 才终止，并执行：

1. 全量回归：Native 四变体 `ctest`；Core `test`/`nativeIntegrationTest`/`demoTest`/`renderingIntegrationTest`；Mod `check`/`remapJar`；Editor `typecheck`/`test`/`build`/`package`。
2. 契约审计：旧 7 symbol、旧 `.becs` 字节、既有 presentation ABI 未变；新增协议已登记。
3. 清理审计：CPU 线程/租约/backing 归零，无永久增长。
4. 端口性审计：§7 全过（换机/换 OS/含空格/离线/只读/大小写/CRLF）。
5. 文档一致性：`README`、`arch/` 实现状态、`Inventory` 与代码一致；未验收能力显式列出，不删行。
6. 输出仍未完成项清单及原因——**不得**为“全部完成”删除验收项。

---

## 7. 验证命令与换机验收清单

| 层 | 命令 | 断言 |
| --- | --- | --- |
| Native 纯状态 | `cmake -S Native -B build/<variant> && cmake --build build/<variant> && ctest --test-dir build/<variant> --output-on-failure` | 变体目录独立；0 意外 skip |
| Core 单元 | `./Core/gradlew -p Core test` | 排除 integration tag |
| Core 旧 FFM | `./Core/gradlew -p Core nativeIntegrationTest -PbarriewwNativeLibraryPath=<绝对库路径>` | 缺库/缺符号必须失败 |
| Core 呈现 | `./Core/gradlew -p Core demoTest -PbarriewwNativeLibraryPath=<...>` | 需 Vulkan-enabled 库 |
| 覆盖率 | `./Core/gradlew -p Core jacocoTestReport jacocoTestCoverageVerification -PbarriewwNativeLibraryPath=<...>` | ≥90%，不排除 Rendering 包 |
| Mod | `./Mod/gradlew -p Mod check`、`remapJar -PbarriewwCoreLibraryPath=<...> -PbarriewwNativeLibraryPath=<...>` | hook 与打包 property 校验 |
| 动态闭环 | 新 `renderingIntegrationTest`（P4 建立） | Java→Native→GPU→readback 像素/ledger |
| 命名/端口性 | `python Core/scripts/VerifyNaming.py`、`python Native/scripts/VerifyNaming.py`、`python Core/scripts/VerifyRenderingEnvironment.py` | 0 违规；报告区分“文件存在/符号可解析/能力可用” |

**换机清单（每阶段末 + 最终交付各一次）：**

- [ ] 全新克隆、无残留 `build/`、空 Gradle/CMake 缓存：`./build.sh --module all --tests on` 成功。
- [ ] 至少另一 OS（Linux + Windows；macOS 覆盖 arm64 与 x86_64）。
- [ ] 仓库路径含空格：构建、测试、脚本调用全成功。
- [ ] 从非仓库 cwd 调用 `build.sh`/`build.bat`：行为一致。
- [ ] 大小写敏感 FS：包迁移记录正确、无重复大小写包。
- [ ] 离线（锁定依赖本地 cache + `FETCHCONTENT_SOURCE_DIR_*`）：构建通过。
- [ ] 源码树只读：构建不写源码目录。
- [ ] `rg` 扫描无绝对路径、无 `file://`、无 `~/`、无盘符路径。
- [ ] 三平台 native 库命名（`.dll`/`.so`/`.dylib`）与 Mod 打包条目一致。
- [ ] Windows 检出后 `.becs` golden 字节未变（R11 生效）。

---

## 8. Minecraft 源码反编译边界（允许）

1. **允许**：为确认目标版本 26.2 的类/方法 descriptor、字段名、Mixin 注入点、渲染类型支持面，获取并反编译目标 jar。
2. **工具固定**：Vineflower 或 Fabric Loom `genSources` 的精确版本写入 `Mod/tools/` 脚本与文档；记录目标 jar SHA-256 与映射表版本。
3. **产物不入库**：反编译输出只落 `build/` 或 gitignore 的临时目录，不提交、不作为编译输入、不打包。
4. **只提交结论**：命中类名、方法签名、行号范围、注入点证据写进 `CodeDesign/16MinecraftSceneExtraction.md` 与测试断言；不复制第三方源码片段。
5. **验收**：X10/X11/X12 hook 必须由“目标 jar 精确 descriptor + Mixin 命中测试”证明，不按旧版本印象或社区记忆编写。

---

## 9. 反模式禁令（测试与实现）

- 用 SKIP、mock 或“画面大致正常”代替真实边界验收；GPU 用例缺 driver 就是未验收，写进证据。
- 用循环逼近极值制造耗尽状态（挂死测试 JVM）；改用包内可见的临界起始值构造。
- 用 `sleep` 猜并发时序；用无 seed 随机。
- 复制生产算法当 expected oracle。
- 为通过断言删除/放宽既有验收项，或把 integration 测试标成 optional。
- 静默覆写 committed fixture。
- 整仓字符串替换 `barrieww`（会破坏 mod id、系统属性、库名、打包路径）。
- 未登记的 opcode / 资源格式 / descriptor kind / CMake option。

---

## 10. 状态看板（每轮回写）

| 阶段 | 卡片 | 状态 | 分支/提交 | 证据 | 阻塞 |
| --- | --- | --- | --- | --- | --- |
| P0 | B01, B03 | VERIFIED | `feature/rendering-naming-baseline` | Core 56、Mod 86、nativeIntegrationTest 6、demoTest 4；Native 四变体 100/100、44/44；命名 0 违规 | — |
| P1 | F01 | VERIFIED | 同上（`ceeea98`、`0d02303`） | Java 14 类型 + 59 测试；Native 13 头 + 12 用例 | — |
| P2 | R01, R02, G01, G02, G03, G09 | IN_PROGRESS | 同上（`20981c0`、`60ae1fb`） | Core 216 项、命名 0 违规、覆盖率 ≥90% | §1.1 六步 |
| P3–P12 | 见 §3 | NOT_STARTED | | | |

---

## 11. 完成定义

- **卡级**：契约（字段/方法/阶段/所有权）按 `CodeDesign` 落地；成功/失败/取消/关闭四类路径有测试；无占位；文档与 Inventory 同步；四项交付事实齐全。
- **阶段级**：阶段内全部卡 VERIFIED；该阶段 V 编号通过；变体门 + 端口性清单通过。
- **项目级**：§6.3 审计全过；启用能力均有真实边界证据；未验收项显式列出；旧 ABI 与 golden 全部保留；换机可复现构建。

---

## 12. 立即执行的下一步

1. 在新分支 `feature/rendering-materials-instance`（从 `feature/rendering-naming-baseline` 起）实现 **`MaterialInstance`**：先读 `CodeDesign/05AssetsMaterials.md` 与 `arch/MaterialSystem.md`，落参数值与 schema 绑定、不可变性与负例测试，过 `./Core/gradlew -p Core test` 与命名检查后提交。
2. 同分支或紧随其后的分支完成 `MaterialObjectOverrides` → `MaterialSnapshot`，每卡一提交一并回写看板。
3. 之后 `MaterialSelection` → `MaterialSelectionSnapshot` → G02 收口（`PreparedPass`/`FrozenGraph`/多 scope），再进 P3 的 G04–G06 连续实施。
