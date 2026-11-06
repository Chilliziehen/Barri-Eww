# §8 生成产物与 ClassLoader 约定

> 适用范围：`Core/` 中 JIT codegen 产出的字节码、其加载隔离，以及受控扩展机制；
> `Mod/` 负责游戏侧产物装载、生命周期及场景/设备交接适配，复用 Core 的生成与绑定能力。
> 服务 T0[1] (性能) 与 T0[2] (可维护)，
> 并保障与 MC/其他 mod 的类空间隔离。
> 本节约束实际采用代码生成的路径；[ADR-0007](../adr/ADR-0007-DynamicFramePlanningAndUnifiedResources.md)
> 允许手写 helper/Drawer 和每帧动态计划，不要求每次执行都生成新类或预录整图。
> 完整 IR/codegen、产物 ClassLoader 及 helper/Drawer 扩展加载仍为目标能力；已有手写
> BECS/FFM 与 clear runtime 不代表这些产物已生成，也不代表加载期预录矩阵已经实现。

---

## §8.1 生成类命名约定

- 生成的实现 `CompiledRenderPipeline` 接口的类，命名须**唯一且可追溯**：

  ```
  barrieww.generated.CompiledRenderPipeline$<graphHash>
  ```

  - `<graphHash>` 保持为图定义 (规范化 JSON) 的稳定哈希。编译器版本、扩展实现版本、
    shader 接口及构建能力等影响生成产物的输入必须进入独立产物兼容性校验；不能仅凭图
    JSON 相同就复用不兼容代码。不得借此改变 BECS 既有 `graphHash` 字段的编码语义。
    相同类名可以在不同产物 ClassLoader 中对应不同兼容版本；同一 loader 不重复定义
    同名类。动态 FramePlan、命令字节、物理 backing 或绑定 generation 另行标识，不
    编入 graphHash 来冒充图定义变化，也不能继承同图旧批次的校验结论。
  - 命名空间固定 `barrieww.generated`，禁止与 MC/其他 mod 包名冲突。
- 生成产物可特化静态布局、调用点与命令编码。初始化建立长期元数据/绑定，不要求在
  `init()` 建齐所有 GPU 资源。原 `recordLaneN()` 是静态 lane 写侧示例，不限制动态任务数量。
- `Prepare` / `BuildTasks` 是架构阶段接口：Prepare 可根据当前场景改变逻辑资源需求；
  BuildTasks 使用已经冻结并解析的资源生成任务。实际接口命名遵守 §1，签名待实现增量
  固化。生成代码与手写扩展都必须遵守相同阶段契约。
- FramePlan、FrameResourceView、命令缓存和已编译代码是不同生命周期的对象。JIT 产物
  可跨帧复用，帧资源映射变化不等于重新生成字节码；复用字节码也不等于复用 GPU 命令。
- 生成类/方法命名同样遵守 §1 (语义完整、禁缩写)；生成器代码中拼接的名字集中定义为常量。

## §8.2 ClassLoader 隔离策略

- **每个编译产物用独立 `ClassLoader` 加载**，与 MC 主类加载器、其他 mod 类加载器隔离，
  防止类空间污染与内存泄漏。
- 卸载/重载管线时，先停止产生新计划，等待仍执行的 helper/Drawer/Worker 回调结束，并
  退休相关 GPU 工作与资源引用；随后释放 Arena 与 ClassLoader 引用。ClassLoader 及其类
  须可被 GC 回收，不得被静态引用永久钉住。不得以 Java GC 完成替代 GPU 完成 (对齐 §6.3)。
- 生成类对 Panama handle 的常量引用 (见 §6.1) 的生命周期不得超过其 ClassLoader。
- lookup Arena 与 native library owner 必须覆盖所有仍可能发生的调用；停止加载新代码
  不等于旧 Worker 已结束。生成代码仍被调用时不可先关闭绑定资源，GPU 尚在使用的
  backing 也不能因 ClassLoader 已无新请求而提前释放。类是否被 GC 回收不作为 GPU 完成信号。

## §8.3 受控扩展机制 (Controlled Extension)

按 [ExtensionContracts](../arch/ExtensionContracts.md) 定义的受控扩展，开发者可以实现
PassExecutionHelper、Drawer 等接口。Java jar 是已批准设计中的一种扩展分发方式，并非
声明完整插件加载器已落地；新增 Native 插件或
跨语言 callback ABI 需专项定义。**图 JSON 仅引用扩展类型 ID 与可校验配置**，由 loader resolve。

- **信任边界**：图 JSON 可以做结构、类型与声明范围校验；它引用的自定义代码仍是独立
  信任域。ClassLoader 提供命名/生命周期隔离，不是安全沙箱；纯 JSON 也不能证明任意扩展
  在运行时正确声明资源。扩展加载、权限、资源访问和错误隔离必须显式成文。
- **节点类型 ID → 实现**的 resolve 契约：
  - 图 JSON 只含节点类型 ID (字符串)，不含代码/闭包 (对齐"图是纯数据"架构判断)。
  - loader 依 ID 在已注册扩展中解析实现；**未注册 ID 必须校验期报错** (对齐 §7 慢路径异常)。
  - 扩展 jar 用独立 ClassLoader 加载，与生成产物、MC、彼此隔离。
- opaque native 节点 (如 DLSS 等厂商 SDK 集成) 是受控扩展的一类具体用例，
  其 native 调用同样遵守 §6 (FFM) 的 trivial/critical 与内存所有权约定。

## §8.4 校验与安全

- 加载生成产物/扩展前，校验静态图定义、类型引用与接口兼容性；Prepare 后还须校验实际
  资源集合、依赖、范围与资源可用性。装载期通过不能覆盖尚未产生的动态帧计划。
- 每份新命令流内容与资源绑定在交付录制前校验并冻结；失效的内容验证结论不能跨 generation
  复用。实现可以消除重复检查，但必须保留可审计的信任边界。
- 字节码兼容、FramePlan 有效、FrameResourceView 稳定与命令可重用分别验证。图模板通过
  校验不证明本帧新增材质纹理已声明；物理解析成功不证明上传已完成；同一 shader 不证明
  附件格式和绑定布局兼容。代码生成不能消除这些动态输入的验证责任。
- 生成字节码在 classload 前应通过 JVM 校验器 (不生成会被 verifier 拒绝的字节码)。

## §8.5 产物与执行实例的交接

| 层次 | 固定/发布内容 | 可复用条件 |
| --- | --- | --- |
| 生成代码/静态模板 | 类型、稳定接口、提前解析的调用点和编码逻辑 | 图定义与完整产物兼容性匹配 |
| 冻结声明与 FramePlan | 当前访问、资源需求、调度及逻辑同步计划 | 计划相关输入匹配；外部状态/等待逐次实例化 |
| FrameResourceView | 本次逻辑资源到物理版本的只读映射、租约与就绪依赖 | 指定执行仍有效，相关 owner/lease 存活 |
| 命令交付 | 不可变 BECS 字节、槽表和对应绑定 owner | 这份内容与引用边界已验证 |
| 局部 GPU 命令缓存 | 已录制命令与捕获对象 | 实现声明的完整缓存键及后端复用条件满足 |

以上不是新的产物文件清单或序列化 ABI。运行时可以复用代码而重建计划，复用计划而更新
物理绑定，复用资源和 Pipeline 而重新录制命令。各层必须保留独立身份与失效范围，不把
它们隐式绑定为“加载一次便永久有效”的单个对象。只有已知且可证明稳定的输入才缓存；
无缓存路径必须符合相同的阶段、所有权和访问契约。

> P19 边界：首个 FFM 增量只建立手写的 Core module-validation binding，不创建占位的
> `CompiledRenderPipeline`、ASM 生成器或产物 ClassLoader。上述接口与隔离策略在相应
> IR/codegen feature 落地时整体实现和验证，不得由校验边界预先猜测其生命周期 API。
