# §7 错误处理与日志规约

> 适用范围：全模块 (C++ / Java / TypeScript)。服务 T0[1] (性能) 与 T0[2] (可维护)。
> 与 §6 (FFM 边界) 联动。

---

## §7.1 错误处理

### §7.1.1 C++ (`Native/`)

- **热路径 (command 录制) 不使用异常**：以状态码 / `std::expected<T, ErrorCode>` 表达失败。
- 初始化、加载、资源创建等受控边界可以使用异常，但**异常绝不得穿越 FFM 边界** (见 §6.4)。
  P30 中资源解析可能逐帧发生，不能把“资源创建”视为仅启动一次；预期的未就绪、预算不足、
  重规划和取消应以结果状态表达，不以反复抛异常实现调度。
- 错误码集中定义为强类型 `enum class`，语义完整命名，禁止裸整型/魔数。
- 不吞错：所有失败要么被处理，要么向上传播并保留上下文。

### §7.1.2 Java (`Core/` / `Mod/`)

- **录制内层（生成或手写路径）不抛异常**，不做异常控制流。
- 静态图加载/校验、编译入口和 init 的失败可以转为受检异常，携带节点身份、资源版本和原因。
  动态 Prepare/图分析/Resolve 的预期结果采用显式状态；错误图或扩展失败在协调边界统一处理，
  不能因为图分析现在逐帧运行就把所有正常分支变成异常。
- 自定义异常继承合适基类并语义完整命名 (如 `GraphValidationException`)。
- Native 返回的错误码在 `Core/` 慢路径转译为对应 Java 受检异常 (见 §6.4)；异常须保留
  原生错误类别及该类别适用的 byte offset、lane offset、slot、command index 或 backend
  result 等完整上下文。`Mod/` 只传播或呈现 Core 异常，不重复定义 FFM 错误映射。

现有 Version 1 API 已固定的错误映射保持兼容；新增动态任务 API 才按其明确版本定义结果。
不能为容纳新阶段而原位改变已有返回码，或通过 Java exception 穿过 upcall/downcall。

### §7.1.3 TypeScript (`Editor/`)

- `throw` 只能抛 `Error` 及其子类；自定义错误继承 `Error` 并设 `name`。
- 禁止浮空 Promise；异步失败必须被 `await`+`try/catch` 或 `.catch` 处理。
- `catch` 变量类型为 `unknown` (见 §1T.0)，使用前必须收窄。

### §7.1.4 动态帧失败的所有权语义

- **冻结/提交前失败**：撤销未发布请求，停止新任务，等待已经运行的 CPU 工作结束；只归还
  没有 GPU 使用的候选资源，不改写上一份仍被引用的映射。
- **部分提交后失败**：保存成功提交及其使用集合，按真实 completion 退休；不能把整帧按
  未执行处理。提交失败不得发布永远不会 signal 的等待 token。
- **历史/资产发布失败**：完整版本原子发布，失败不推进 history producer，不混合新 Shader
  与旧绑定布局；未提交租约取消，已提交租约继续保活。
- **device lost**：旧设备代际失效，按后端 teardown 规则隔离；不能以未完成 fence 正常回收的
  假设继续执行。具体恢复策略按后端实现规格确定。
- **presentation 已接管/acquire**：世界图失败仍须遵守现行 clear/完成帧/受控回退协议，
  不得假设宿主原 swapchain 路径可以随时恢复。
- 失败诊断关联 execution、Pass、Drawer、任务、逻辑资源、物理 generation 与提交状态；
  定义 dirty 或 CPU JobFence 不替代 GPU 完成事实。

---

## §7.2 日志规约

### §7.2.1 编译期开关 (※本项目强制※)

**日志系统是否开启，必须在编译选项中指定；C++ 侧用宏保证编译期开关。**

- 主开关 **`BARRIEWW_LOGGING`** (默认 ON)：关闭时所有日志宏**编译期展开为 no-op**，
  最终二进制不含任何日志代码/字符串 (服务 T0[1])。
- 热路径日志开关 **`BARRIEWW_CRITICAL_HOTPATH_LOG`** (默认 OFF)：
  - T0[1] 要求热路径 (command 录制) **默认禁止日志 I/O**。
  - **此开关允许在排障时开启热路径日志 I/O**；关闭时热路径日志宏编译为 no-op。
  - 依赖 `BARRIEWW_LOGGING=ON` (见 [BuildSystem §3.3](BuildSystem.md))。
- 两开关登记于 [BuildSystem §3.3](BuildSystem.md) 编译期开关注册表。

### §7.2.2 日志宏使用范式 (C++)

```cpp
/** Logging outside the recording inner loop. */
BARRIEWW_LOG_INFO("Vulkan device created: {}", deviceName);

/** Recording-path logging is compiled out by default. */
BARRIEWW_HOTPATH_LOG_TRACE("Recorded draw on lane {}", laneIndex);
```

```cpp
#if BARRIEWW_CRITICAL_HOTPATH_LOG
    #define BARRIEWW_HOTPATH_LOG_TRACE(/* format, args... */) /* real I/O */
#else
    #define BARRIEWW_HOTPATH_LOG_TRACE(/* format, args... */) ((void)0)  // no-op
#endif
```

### §7.2.3 通用日志规则

- 统一日志层级：`TRACE < DEBUG < INFO < WARN < ERROR < FATAL`，语义一致跨模块。
- 统一日志格式 (时间戳、层级、模块标签、消息)。
- **热路径默认禁止日志 I/O** (仅 `BARRIEWW_CRITICAL_HOTPATH_LOG` 开启时例外)。
- 日志不得吞掉错误上下文；ERROR/FATAL 须包含定位所需信息。
- Java 侧热路径同样禁止日志 I/O；日志集中在慢路径。
- 动态准备、图分析和录制分别计时；Worker 只写预分配结果/指标槽，由协调边界汇总诊断。
  图定义 hash、执行标识、物理代际与 completion token 不混为同一个“frame id”。
- TypeScript 侧使用统一 logger 抽象，禁止裸 `console.log` 散落 (lint 强制)。
