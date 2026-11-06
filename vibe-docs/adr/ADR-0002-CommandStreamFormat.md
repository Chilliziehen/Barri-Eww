# ADR-0002: 命令流 IR 格式 (BECS — Barri-Eww Command Stream)

- **状态**: Accepted；物理编码与版本策略保持有效。D1/D2/D5 中仅 bake/load 生成消费的
  假设于 2026-11-05 被 [ADR-0007](ADR-0007-DynamicFramePlanningAndUnifiedResources.md) 部分取代。
- **整理日期**: 2026-11-06；编码目录与当前实现范围在下文分开说明。
- **决策者**: 项目所有者 (Chilliziehen)、Claude
- **关系**: 落实 [ADR-0001](ADR-0001-RdgRuntimeArchitecture.md) 决策 2 (命令流 IR 边界)；
  Follow-up "定义命令流 opcode 格式" 的答卷。
- **相关规约**: §6 (FFM ABI 集中承载)、§8 (产物校验/受控扩展)、T0[1]/[3]。
- **语义基准**: **Vulkan 1.3 core** (所有者指定)。参考文档为本地
  `D:\Repositories\ComputerGraphics\documents\vkspec\Vulkan-Doc` (统一版 spec，
  checkout 为 1.4.347 / 2026-03-20，完整含 1.3 core 定义；引用章节以文件名标注)。

---

## Context

ADR-0001 确定批量命令运输边界：Core 将命令写入 `MemorySegment`，Native 录制为
GPU 命令缓冲，跨界粒度为 lane/任务批次。本 ADR 定义**编码、容器布局、opcode 空间
与校验/版本策略**；静态模块和动态生成段均须遵守该边界，不再以“每图只交付一次”
定义生命周期。字段规范以 [§9](../spec/CommandStreamFormat.md) 为准。

原 2026-07 的 MC 26.2 接入记录使用 Vulkan 1.2 + dynamic rendering + push descriptors
作为宿主能力背景；实际 device 所需 features/limits 仍必须逐项检查。
以 1.3 core 为语义基准恰与其对齐 —— 1.3 将 dynamic rendering
(`chapters/renderpass.adoc`) 与 synchronization2 (`chapters/synchronization.adoc`)
收编为 core。使用 Vulkan 1.2+扩展设备时，只有已启用相应功能、存在合法入口与
等价同步语义的操作才可映射；否则拒绝不受支持的路径，不以版本号宣称全部等价可用。
push descriptors 在 1.3 仍为 `VK_KHR_push_descriptor` (1.4 才 core，
`chapters/descriptorsets.adoc`)；该操作分配在 Vulkan 专属区段，目录分配不等于当前 recorder
已实现它。

## Decision

### D1. 物理编码：小端、8 字节对齐、定长字段

- **固定小端 (little-endian)**。所有目标平台 (x86_64 / AArch64 的
  Windows/Linux/macOS) 均为 LE，两侧零字节序转换；Java 侧 `VarHandle` 显式指定
  `ByteOrder.LITTLE_ENDIAN`。
- **一切字段自然对齐；每条命令总长为 8 的倍数**。理由：Java aligned `VarHandle`
  访问要求自然对齐 (未对齐访问慢或非法)；C++ 侧可直接 `reinterpret` 读取。
- **无变长整数、无内嵌指针**。各 opcode 的字段偏移固定；静态命令段可以生成常量偏移
  写入代码，动态任务可以逐批生成相同编码。固定字段布局不意味着整帧命令数量固定。

### D2. 双层结构：模块容器 + lane 命令流

**BECS 模块** = 节区容器。既有 load API 消费不可变 bake 产物；目标架构也允许动态批次
生成并校验后交付 Native。动态交付的生命周期与 ABI 另行固化，本 ADR 不增加字段或入口：

| 节区 | 内容 |
| ---- | ---- |
| `SectionDirectory` | 节区 id → offset/size 目录 |
| `HandleTables` | 分类型槽表：pipeline / buffer / image / imageView / sampler |
| `BarrierBatchTable` | 针对对应不可变计划解算的屏障批 (物理化为 `VkDependencyInfo` 模板；sync2 语义) |
| `RenderingTemplateTable` | dynamic rendering 的 attachment/loadOp/storeOp/clear 描述，录制前解析为对应模板 |
| `PushDescriptorTemplateTable` | 原设计的 push descriptor 模板类别，具体可用编码以 §9 已固化内容为准 |
| `LaneStream[N]` | 每 lane 一段命令流 (格式见 D3)；字节独立不代表 GPU 资源独立，跨 lane 同步仍由计划显式声明 |

**槽位间接 (slot indirection)：流内不出现任何原始句柄/指针**，只有 `u32` 槽位号，
指向类型化槽表。理由：
1. 流为可验证数据，可以校验结构、引用和语义范围；自定义代码/opaque 扩展仍属独立
   信任域，数据格式校验不等于对任意扩展实现提供安全沙箱；
2. 后端中立 (T0[3])：同一槽位在 Vulkan 解析为 `VkPipeline`，未来 DX12 解析为
   `ID3D12PipelineState`；
3. 录制时以稠密数组索引取得物理句柄；槽表必须在该批次录制前解析并冻结，不能边录制边改。

### D3. Lane 流格式

**流头 (32 字节)：**

| 偏移 | 字段 | 类型 |
| ---- | ---- | ---- |
| 0  | magicBytes = "BECS" | `u8[4]` |
| 4  | versionMajor | `u16` |
| 6  | versionMinor | `u16` |
| 8  | laneIndex | `u32` |
| 12 | commandCount | `u32` |
| 16 | totalByteSize | `u64` |
| 24 | graphHash (§8 产物命名一致) | `u64` |

**命令头 (8 字节) + 定长载荷：**

| 偏移 | 字段 | 类型 | 说明 |
| ---- | ---- | ---- | ---- |
| 0 | opcode | `u16` | 见 D4 区段划分 |
| 2 | commandFlags | `u16` | 保留，当前恒 0 |
| 4 | byteSize | `u32` | 含命令头，8 的倍数 ⇒ 支持工具按步长遍历 |

载荷字段布局按 opcode 固定。附录 A 记录已分配的设计目录，不表示各项已经实现或都已在
§9 固化载荷。以下保留原设计示例，当前 reader/writer 的可用集合以 §9 及实现验证为准：

```
Draw (0x0010), byteSize = 24:
  +8  vertexCount   u32        DrawIndexedIndirectCount (0x0014), byteSize = 40:
  +12 instanceCount u32          +8  argumentBufferSlot u32
  +16 firstVertex   u32          +12 countBufferSlot    u32
  +20 firstInstance u32          +16 argumentOffset     u64
                                 +24 countOffset        u64
                                 +32 maxDrawCount       u32
                                 +36 strideBytes        u32
```

### D4. opcode 空间区段化 (T0[3])

| 区段 | 归属 |
| ---- | ---- |
| `0x0000–0x0FFF` | 核心中立区段；启用的后端必须实现所声明支持的能力，未实现命令明确拒绝 |
| `0x1000–0x1FFF` | Vulkan 专属 |
| `0x2000–0x2FFF` | DX12 专属 (占位) |
| `0x3000–0x3FFF` | Metal 专属 (占位) |
| `0xF000–0xFFFF` | 受控扩展 opaque 节点 callout (§8.3；DLSS 类用例) |

### D5. 校验与信任策略 (对齐 §8.4)

- **交付/加载阶段**：每份新的不可变流都必须通过完整结构校验，包括 magic/版本、opcode
  区段、槽位边界、byteSize 链式一致，以及引用资源/布局兼容性；原不可变 bake 模块可一次校验
  后复用。动态流不能借用另一帧或旧内容的校验结论。
- **录制阶段**：Release 允许省略对已验证、不再变化内容的重复结构检查。字节或绑定 generation
  改变必须使相关验证结论失效并重建；调试逐命令检查不能替代交付阶段的必要校验。
- 排障用的回放期逐命令校验，留待编译期开关 **`BARRIEWW_STREAM_VALIDATION`**
  (默认 OFF)；**实现前须先登记 §3.3** (本 ADR 不预登记，遵守"先登记后使用")。

### D6. 版本策略

- `versionMajor` 破坏性变更；`versionMinor` 仅追加 opcode/节区。
- 消费侧只接受**精确匹配的 major**；mismatch 在交付校验阶段失败。既有 load 路径按
  §6/§7 转译状态；未来动态路径也必须在录制前拒绝，不能因处于每帧路径就跳过检查。
- 头部 `graphHash` 继续关联 §8 对应的静态图定义与生成产物。动态帧内容、资源物理 generation
  和校验结论另外由运行时 owner/计划身份管理，不得把稳定的 `graphHash` 当成动态字节未变的
  证明，也不得挪用该 ABI 字段编码未声明的新语义。

## 附录 A: 已分配 opcode 设计目录（不是实现清单）

本表保留原编号与候选语义。§9 尚未固化的载荷、Backend 尚未实现的命令均不可调用；
特别是完整 Material/Descriptor、indexed/count 绘制与 opaque 扩展不能由本表推定已可用。

核心区段 (对应 Vulkan 1.3 入口按 `chapters/*.adoc` 标注)：

| opcode | 名称 | 载荷摘要 | Vulkan 1.3 对应 |
| ------ | ---- | -------- | --------------- |
| 0x0001 | BindGraphicsPipeline | pipelineSlot | `vkCmdBindPipeline` (pipelines.adoc) |
| 0x0002 | BindComputePipeline | pipelineSlot | 同上 (COMPUTE) |
| 0x0003 | BindVertexBuffers | firstBinding, bindingCount, N×{bufferSlot, bindOffset} | `vkCmdBindVertexBuffers` (fxvertex.adoc) |
| 0x0004 | BindIndexBuffer | bufferSlot, indexType, bufferOffset | `vkCmdBindIndexBuffer` (fxvertex.adoc) |
| 0x0005 | PushConstants | shaderStageMask, byteOffset, byteCount, 内联数据 | `vkCmdPushConstants` (descriptorsets.adoc) |
| 0x0006 | SetViewport / 0x0007 SetScissor | 视口/裁剪矩形内联 | `vkCmdSetViewport/Scissor` (fragops.adoc) |
| 0x0010 | Draw | 见 D3 示例 | `vkCmdDraw` (drawing.adoc) |
| 0x0011 | DrawIndexed | indexCount, instanceCount, firstIndex, vertexOffset, firstInstance | `vkCmdDrawIndexed` |
| 0x0012/13 | DrawIndirect / DrawIndexedIndirect | bufferSlot, bufferOffset, drawCount, strideBytes | `vkCmdDraw*Indirect` |
| 0x0014 | DrawIndexedIndirectCount | 见 D3 示例 (**GPU-driven 基石**) | `vkCmdDrawIndexedIndirectCount` (drawing.adoc, 1.2+ core) |
| 0x0020 | Dispatch | groupCountX/Y/Z | `vkCmdDispatch` (dispatch.adoc) |
| 0x0021 | DispatchIndirect | bufferSlot, bufferOffset | `vkCmdDispatchIndirect` |
| 0x0030 | BeginRendering | renderingTemplateSlot | `vkCmdBeginRendering` (renderpass.adoc, 1.3 core) |
| 0x0031 | EndRendering | — | `vkCmdEndRendering` |
| 0x0032 | ExecuteBarrierBatch | barrierBatchSlot | `vkCmdPipelineBarrier2` (synchronization.adoc, sync2 语义) |
| 0x0040 | CopyBuffer | srcBufferSlot, dstBufferSlot, srcOffset, dstOffset, byteCount | `vkCmdCopyBuffer` (copies.adoc) |
| 0x0041/42 | CopyImage / BlitImage | src/dst imageSlot + 单 region 内联 (多 region = 重复命令) | `vkCmdCopyImage` / `vkCmdBlitImage` |
| 0x0043/44 | ClearColorImage / ClearDepthStencilImage | imageSlot, clearValue, subresourceRange 内联 | `vkCmdClear*Image` (clears.adoc) |
| 0x0045 | ResolveImage | src/dst imageSlot + region | `vkCmdResolveImage` (copies.adoc) |
| 0x0046/47 | CopyBufferToImage / CopyImageToBuffer | bufferSlot, imageSlot, region | `vkCmdCopy*` |

Vulkan 区段：

| opcode | 名称 | 说明 |
| ------ | ---- | ---- |
| 0x1000 | PushDescriptorSet | pushDescriptorTemplateSlot；`vkCmdPushDescriptorSetKHR` (MC 26.2 强制扩展；1.4 core) |
| 0x1001/02 | DebugLabelBegin / DebugLabelEnd | 内联 UTF-8；调试构建生成静态或动态命令段时可输出，Release 构建不生成 |

受控扩展区段：

| opcode | 名称 | 说明 |
| ------ | ---- | ---- |
| 0xF000 | InvokeOpaqueExtensionNode | extensionNodeTypeSlot + 定长参数块；信任边界见 §8.3 |

## Consequences

- **测试性大幅提升 (§4)**：C++ 回放器可用手工构造的 BECS 流独立测试 (Catch2，
  无需 JVM)；Java 写侧对 golden 字节转储断言 (JUnit)；同一份 golden 文件做跨语言
  一致性测试。集成测试的"跨语言链路"因此可分层定位故障。
- opcode/section 的兼容追加遵守 minor 策略；修改已有语义或布局须按破坏性变更处理，
  不能因新架构需要而重用已发布编号或 reserved 字段。
- 反汇编器 (BECS → 可读文本) 是廉价的排障工具，列为后续项。
- 运行时条件可以在 Prepare 中决定工作并产生对应任务/扁平命令流，也可以选择缓存段。
  BECS 本身不因动态帧计划而自动增加控制流 opcode；结构选择发生在交付该段之前。

## Follow-ups

- 编码已迁入规范性 [§9](../spec/CommandStreamFormat.md)；未实现的目录项仍按 §9 分阶段落地。
- 实现回放期校验前：登记 `BARRIEWW_STREAM_VALIDATION` 入 §3.3。
- BECS 反汇编工具 (test/tooling 分支)。
- device/bootstrap 与 presentation 所有权已由 ADR-0004/0006 裁决。
- 动态任务提交的 versioned C ABI、完整 Material 绑定编码仍须专项设计；本次不改变现行 v0.1。
