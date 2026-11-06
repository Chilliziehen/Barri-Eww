# §1 代码规范

> 适用范围：**C++ 与 Java 同时适用**，除非条款显式标注仅适用一方。
> 违反本规范的代码不得合入。本规范服务于 T0[2] (长期可维护)。

---

## §1.1 命名规范

### §1.1.1 命名法总表

| 目标                     | 命名法                | 前缀   | 示例                                  |
| ------------------------ | --------------------- | ------ | ------------------------------------- |
| 文件名                   | 大驼峰 (PascalCase)   | —      | `RenderGraphCompiler.cpp`             |
| 类 / 结构体 / 接口 / 包 / 命名空间 | 大驼峰 (PascalCase) | — | `RenderGraphCompiler` / `BarriEww.Core.Rendering` |
| 实例与静态成员（含类常量） | 小写下划线 (small_snake) | `m_` | `m_device_handle` / `m_instance_count` |
| 全局变量                 | 小写下划线            | `g_`   | `g_vulkan_loader`                     |
| 局部变量                 | 小驼峰                | —      | `commandBuffer`                       |
| 函数形参 (定义 **与** 实现) | 小驼峰             | —      | `renderPassIndex`                     |
| 函数 / 方法名            | 小驼峰                | —      | `recordDrawCommand`                   |

### §1.1.2 严格规则 (※无例外※)

1. **除局部变量外，项目自有标识符禁止语义缩减 / 缩写。** 写 `context`，不写 `ctx`；写 `descriptor`，不写 `desc`；
   写 `commandBuffer`，不写 `cmdBuf` / `cb`。循环下标等惯例名 (`i`/`j`) 亦应尽量替换为
   语义名 (`passIndex` / `laneIndex`)，仅在纯数学式无语义的紧凑循环中可保留单字母。
2. **函数形参必须使用语义完整的小驼峰命名**，且**函数定义与函数实现中的形参名必须一致**
   (C++ 声明与定义、Java 接口与实现，参数名不得漂移)。
3. 2026-11-06 所有者批准 P31：新自有类型/字段/方法不再沿用旧行业缩写豁免；写
   `GraphicsResourceManager`、`RenderPassNode`、`TemporalAntiAliasingHelper` 等完整词。
   第三方 API、已发布 C symbol、固定 wire 字段与宿主注入目标按外部契约保留拼写；
   项目品牌 `BarriEww` 保留。局部变量可以用短名，但优先可读、完整的语义名。
4. 布尔量使用 `is` / `has` / `should` / `can` 前缀 (`isTrivialCall`, `hasDepthAttachment`)。

**P31 之前的历史缩写清单（不再授权新自有命名；存量兼容迁移时参考）：** `Vulkan/vk*`, `DX12`, `Metal`, `IR`, `JIT`, `SSA`, `GPU`, `CPU`,
`RDG` (Render Dependency Graph), `MVP`, `FFM`, `ASM`, `MR`, `CI`, `id` (标识符),
`Info`/`CreateInfo` (仅限镜像 Vulkan `Vk*Info` / `Vk*CreateInfo` 惯用语的类型、参数与
成员命名，2026-07-19 所有者批准)。

> `Info`/`CreateInfo` 豁免的边界：仅当命名镜像图形 API 的惯用概念时可用
> (如 `VulkanContextCreateInfo` 对应 Vulkan 的 `Vk*CreateInfo` 模式)；
> 不得作为任意 `Information` 的通用缩写 (如日志上下文不得写 `logInfo` 之类)。
> 理由：Vulkan 开发者对 `CreateInfo` 的流利度高于展开写法，强行展开反而降低可读性
> (T0[2] 的目的在于可读，而非机械展开)。

### §1.1.3 P31 迁移与语言边界

所有者在实施计划请求中明确并随后澄清：Java 沿用 25，类型/包/命名空间用 PascalCase，
成员用 `m_small_snake`，方法及参数沿用完整 camelCase。本次只更新规约与工作计划，
现有代码不在文档任务中批量改名。完整迁移任务见 [实施计划](../implementation-plan/README.md)。

Java 新值对象使用显式不可变类：record 的隐式字段/访问器不能同时符合这两套命名，
存量 record 在迁移时保留访问器与值语义。C++ aggregate 的公开字段同样使用 `m_`。
仅大小写变化的包路径在 macOS/Windows 上两步重命名；反射、Mixin 注册、入口类名同步迁移。
不能把包改名扩散为 Fabric mod id、系统属性、资源路径、外部 ABI 或黄金文件的改义。
历史文档中的架构概念名和旧代码引用不自动成为新 SDK 名；实现采用计划中的全称映射。

---

## §1.2 "一个文件一个类"

- **类 / 结构体 / 接口的定义与实现，按"一个文件一个类"拆分。**
  - Java：一个 `.java` 文件恰含一个顶层类型 (语言强约束)，文件名 == 类名。
  - C++：一个类的声明 (`.hpp`) 与实现 (`.cpp`) 各自独立成对文件，文件名 == 类名。
- **C++ 例外 (仅限非类逻辑)：** 自由函数 (free functions) 允许在单文件内实现多个，
  但文件仍须**按功能划分**并以功能命名 (如 `BarrierUtils.cpp` 汇集 barrier 相关自由函数)，
  不得成为杂物堆 (`Utils.cpp` / `Common.cpp` 之类无功能边界的命名禁止)。
- 嵌套类 / 局部私有 helper 类不受"顶层一文件一类"约束，但应保持在其宿主功能文件内。

---

## §1.3 关键算法注释要求 (与 §2 联动)

关键算法 (访问规范化、RAW/WAR/WAW 依赖、生命周期/退休、任务分区、缓存失效，
以及实际采用时的 SSA 化、内存别名和 IR→ASM 特化等)
**必须在其实现处注释中：**

1. 详细标注**算法原理**；
2. 给出**语义完整的伪代码** (伪代码中的标识符同样禁止缩写)。

具体格式见 [`CommentConvention.md`](CommentConvention.md) §2.4。

列举 SSA/JIT 不代表必须先实现它们。P30 允许固定声明顺序的多写者分析、手写 helper/Drawer
及无命令缓存基线，算法注释应描述当前实际采用的方案和正确性前提。

---

## §1.4 C++ 附加约束 (服务 T0[1] 性能 / T0[2] 可维护)

- 资源管理走 RAII，禁止裸 `new` / `delete` (Vulkan 句柄用封装的 RAII wrapper 或显式
  ownership 类型)；所有权语义用类型表达 (`std::unique_ptr` / 自定义 owner 类型)。
- `const` 正确性：不修改状态的成员函数标 `const`，只读参数传 `const &`。
- 平台/功能实现的编入与剔除走编译期宏 (见 §3)；设备能力验证与当前帧资源/任务状态在
  对应运行阶段处理，不得把动态场景误写成构建期常量。
- 头文件不放重量级实现 (除模板 / `constexpr` / `inline` 必要者)，避免编译期膨胀。

## §1.5 Java 附加约束

- Panama/FFM 相关：`Arena`、`MemorySegment`、downcall `MethodHandle` 的所有权与生命周期
  必须显式，且在注释中用 `@warning MemoryOwnership` 标注 (见 §2.3)。
- 录制内层（生成代码或手写 Drawer/Worker 路径）禁止装箱、反射及捕获产生堆对象的 lambda。
  Prepare/图分析使用有预算的工作存储，不把这条内层约束误解释为禁止当前帧分析或任务遍历。
- 生成字节码的 ASM 模板代码，其"生成什么"与"如何生成"应分离并各自注释。

## §1.6 动态阶段与资源视图的代码边界

- 图定义、候选编辑、冻结 FramePlan 与 FrameResourceView 必须用清楚的类型/接口边界表达，
  不把一个全局可变资源列表同时交给 Prepare 和 Worker。
- 逻辑句柄解析、材质 GPU 表示与资源租约由统一入口提供，避免以裸物理地址作为长期资产身份。
- helper/Drawer 可在阶段或批次边界分发；不强制每个物体一次虚调用，也不强制一物体一任务。
- GPU 对象的 RAII 析构撤销逻辑保留后，实际释放仍须服从完成跟踪；CPU 对象离开作用域
  不能成为提前销毁 image/buffer/descriptor 的理由。
- 设计文档中的 `Prepare()` / `BuildTasks()` 是阶段名，源代码方法按小驼峰落地；本节不新增 ABI。
