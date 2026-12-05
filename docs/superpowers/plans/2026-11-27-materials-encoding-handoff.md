# 交接：材质落盘（第一段第 2 步）

> 目的：把 shader 模块与图形管线描述真正写进 0.2 的 realize 请求，让 Native 已有的物化能力
> （`materializeBindings` / `materializePipelines`）第一次有 Core 生产者。
> 前置：`dbd2da3` 已完成 `binding_slots` / `pipeline_slots` 两段的生产，Native 侧解码、物化、
> 绑定全部就绪（见 §5）。

---

## 1. 现状（不要重复做）

| 项 | 状态 |
|---|---|
| Core 写 `binding_slots` / `pipeline_slots` | **已完成**（`RenderingFrameRequestEncoder.writeSlotSelectionSection`，`SlotSelection` 16 字节） |
| Native 解码上述两段 | 已完成（`RenderingRequestDecoder`，两段都是可选的） |
| Native 物化描述符集/管线 | 已完成（`VulkanBatchCommandRecorder::materializeBindings/materializePipelines`） |
| Native 按批次管线槽绑定 | 已完成（`dispatchBindGraphicsPipeline` → `VulkanSlotResolver::resolvePipeline`） |
| **Core 写 materials / shader_blobs / pipelines / layout_bindings** | **未做，本步的目标** |

`RenderingFrameRequestEncoder` 目前写到的最靠后的段是 `readback_request`；`materials` 系列段
一个都没写。

---

## 2. 要生产的段与步长（以 Native 的协议常量为准）

| 段 | Core 常量 | Native 步长 | 备注 |
|---|---|---|---|
| material requests | `RenderingProtocolSection.m_material_requests` | 128 | 一次材质请求一行 |
| material textures | `m_material_textures` | 96 | 纹理绑定请求 |
| samplers | `m_samplers` | 64 | |
| binding layouts | `m_binding_layouts` | 32 | 描述符集布局 |
| layout bindings | `m_layout_bindings` | 32 | 每个 set 内的 binding 行 |
| pipelines | `m_pipelines` | 160 | 图形管线描述 |
| shader blobs 目录 | `m_shader_blobs` | 32 | 目录项；blob 本体在 `m_table_module_bytes` |
| table module bytes | `m_table_module_bytes` (49) | 1 | 变长字节区 |

段常量在 `Core/.../Interoperability/RenderingProtocolSection.java`：材质系列是 26–32（`material_requests`=26、
`material_textures`=27、`samplers`=28、`binding_layouts`=29、`layout_bindings`=30、`pipelines`=31、
`shader_blobs`=32；`data_bytes`=33），
`binding_slots`=47、`pipeline_slots`=48、`table_module_bytes`=49。

**顺序约束**：`RenderingRequestWriter.beginSection` 按段号递增写；材质段（26–32）必须在
`render_tasks`(40) 之前、并且**写在 realize 请求里**（Native 在 realize 时
`FrameResourceTable::retainMaterialSections`，enqueue 只读回它们）。

---

## 3. 现成设施（优先复用，不要重造）

| 类 | 关键 API | 用途 |
|---|---|---|
| `CommandStreamShaderModuleTableWriter` | `addShaderBlob(MemorySegment) -> int`、`requiredByteSize()`、`writeTo(MemorySegment)` | SPIR-V blob 表；生成的字节即 `table_module_bytes` |
| `CommandStreamGraphicsPipelineTableWriter` | 嵌套 `DepthState` 等值类型、`writeTo(MemorySegment)` | `pipelines` 段 |
| `CommandStreamPipelineHandleTableWriter` | `writeTo(MemorySegment)` | 管线句柄表（如需单独一份） |
| `CommandStreamImageViewHandleTableWriter` | `writeTo(MemorySegment)` | 图像视图句柄表 |
| `CommandStreamRenderingTemplateTableWriter` | `writeTo(MemorySegment)` | 渲染模板（本步不需要） |

`CommandStreamShaderModuleTableWriter` 的两条硬约束（直接抄自它的文档）：

1. 每个 blob 必须是 **4 字节对齐、长度 ≥ 最小 SPIR-V 尺寸**，否则构造期抛
   `IllegalArgumentException`；
2. `addShaderBlob` **只是登记不拷贝**——调用方必须保证每段 `MemorySegment` 活到 `writeTo`
   返回；实践上就是把 SPIR-V 放进本次请求的 Arena 里再登记。

材质侧的 Core 值类型在 `Core/.../Rendering/Materials/`：`RenderMaterial`、`ShaderSelection`、
`ShaderStageProgram`、`MaterialSelectionSnapshot`、`ResolvedMaterial`、`ResolvedTextureBinding`、
`MaterialTextureBindingRequest`、`MaterialRenderState`、`MaterialParameterSchema` 等，足以表达
一个全屏采样材质。

---

## 4. 坑（按踩到概率排序）

### 4.1 `pipeline_slots` 的槽索引指向**批次的管线槽**，不是资源槽

`RenderingCommandDispatcher::dispatchBindGraphicsPipeline` 里：

```cpp
if (slotIndex >= m_pipeline_slots.size()) {
    return std::unexpected("pipeline bind names a slot outside the batch's pipeline slots");
}
const auto pipeline = m_slot_resolver.resolvePipeline(m_pipeline_slots[slotIndex]);
```

`m_pipeline_slots` 来自 enqueue 的 `pipeline_slots` 段（`SlotSelection` 列表），**不是**
`resource_slots`。所以：

- 命令流里 `BIND_GRAPHICS_PIPELINE` 的槽值 = 该批次 `pipelineSlots` 列表里的**下标**；
- 下标顺序必须与 Core 写 `pipeline_slots` 时的 `List<SlotSelection>` 顺序一致，否则会绑到
  另一条管线（不会报错，只会画错——比报错难查）。

### 4.2 `SlotSelection` 两条身份都必须为正

Native 解码时逐行校验 `selection.isValid()`（两者都非零），否则整份请求被拒为
`invalid_argument`。Core 的 `SlotSelection` 构造器已经在 Java 侧拦了同类错误。

### 4.3 物化需要"管线 ↔ 描述符集布局"配对

`materializePipelines` 要按 `SlotSelection` 找到管线描述**和**它引用的 set 布局；只写 `pipelines`
而缺 `binding_layouts` / `layout_bindings` 时，物化会在录制阶段报错。建议：
先只写"一个 binding layout + 一个 layout binding（采样纹理）+ 一个 pipeline（引用它）"这一最小
闭环，跑通再扩展。

### 4.4 段序与"realize / enqueue"归属

- 材质段属于 **realize**；
- `pipeline_slots` / `binding_slots` 属于 **enqueue**；
- 两者都依赖 `SlotSelection`，但**不要**把材质段写进 enqueue（Native 不会读）。

### 4.5 覆盖率余量极小

- Core 行覆盖长期在 **0.9002–0.9005**，新增生产代码必须**同时**补测试，否则门禁直接红；
- Mod 余量更小（~0.90），任何 Mod 改动都要配测试；
- 已踩过的教训：写完功能再补测试经常差 1–2 行，最后靠"删死代码 / 把逻辑搬出 mixin"救回来。

---

## 5. 验证配方（沿用既有两种廉价手法）

### 5.1 真实解码器接受（不需要 GPU）

把编好的 realize 请求送进真实 Native：

```java
int status = binding.realizeRenderingFrame(runtimeToken, request, response);
// 期望：status != success，且 detail 是业务失败而不是解码失败
```

约定：detail 形如 `no resource driver is attached to this runtime`（无设备时）或
`no execution backend factory is attached`（enqueue 时）就说明**全部段都解码通过**；
出现 `invalid_argument` + 段名/字段描述则说明字节有问题。参考
`PresentationFrameNativeTests.enqueueWithSlotSelectionsIsDecodedBeforeTheFrameTableIsChecked`。

### 5.2 真机物化数量（需要 GPU）

`BarriEwwVulkanDeviceProbe` / `BarriEwwClearGraphIntegrationTests` 已有 create→realize→enqueue→
submit→poll→readback 的骨架；补一条"材质段进来后 `materializePipelines` 计数为 1"的断言，
就能把"写了"和"物化了"分开证明。copy probe（`cmdCopyImage` 1024/1024）是同类证据的样板。

---

## 6. 建议的最小闭环（一次提交）

1. `MaterialsEncodingFixtures`（测试/夹具层）：构造一份最小材质——一个 SPIR-V blob（全屏三角形
   顶点 + 采样片元）、一个 binding layout（一个采样纹理 binding）、一个 pipeline（引用它）；
2. `RenderingFrameRequestEncoder.writeMaterialSections(writer, fixture)`：按 26–32 段序写
   `material_requests` / `material_textures` / `samplers` / `binding_layouts` / `layout_bindings` /
   `pipelines` / `shader_blobs` + `table_module_bytes`；
3. `realizeRenderingFrame` 送真实 Native，断言"业务失败而非解码失败"；
4. 真机再断言 `materializePipelines` 产出 1 条管线；
5. 门禁：Core `test`+`nativeIntegrationTest`+`verifyNaming`+jacoco，Native `ctest`（排除两条既有的
   退出期 SIGSEGV 用例：`-E "Upload executor receives|Realize runs the attached upload"`）。

---

## 7. 相关提交（便于回溯）

| 提交 | 内容 |
|---|---|
| `cbe5722` | COPY_IMAGE 写侧/解析/分发 |
| `a016add` | 视口/裁剪/绘制/管线绑定接进产品路径 |
| `0c9642c` | 设备探针证明 `cmdCopyImage` 字节正确（1024/1024） |
| `5924af4` | 管线绑定改按批次 `pipeline_slots` 解析 |
| `dbd2da3` | Core 生产 `binding_slots` / `pipeline_slots` |

---

## 8. 已核对的记录字段偏移（从 `RenderingProtocol.hpp` 抄下，写编码器时直接用）

### 8.1 `material_request`（步长 128）

| 偏移 | 字段 |
|---|---|
| 0 | selectionIdentifier u64 |
| 8 | parameterHandle（32 字节） |
| 40 | parameterRange（40 字节） |
| 80 | shaderVersion u64 |
| 88 | interfaceVersion u64 |
| 96 | firstTextureIndex u32 |
| 100 | textureCount u32 |
| 104 | bindingLayoutIndex u32 |
| 108 | pipelineIndex u32 |
| 112 | reserved（16 字节必须为 0） |

### 8.2 `material_texture`（步长 96）

| 偏移 | 字段 |
|---|---|
| 0 | channelCode u64 |
| 8 | resourceHandle（32 字节） |
| 40 | resourceRange（40 字节） |
| 80 | samplerIndex u32 |
| 84 | layoutBindingIndex u32 |
| 88 | viewKind u32 |
| 92 | elementIndex u32 |

### 8.3 `sampler`（步长 64）

0 minFilter、4 magFilter、8 mipmapMode、12 addressU、16 addressV、20 addressW、
24 compareEnabled、28 compareOperation、32 minimumLevel、36 maximumLevel、40 levelBias、
44 maximumAnisotropy、48 anisotropyEnabled、52 borderColor、56 reserved（8 字节须为 0）。

### 8.4 `binding_layout`（步长 32）

0 identifier u64、8 interfaceVersion u64、16 firstBindingIndex u32、20 bindingCount u32、
24 pushConstantSize u32、28 pushConstantStageMask u32。

### 8.5 `layout_binding`（步长 32）

0 set、4 binding、8 descriptorKind、12 descriptorCount、16 stageMask、20 frequency、
24 flags、28 reserved（须为 0）。

### 8.6 `pipeline`（步长 160）

0 identifier u64、8 shaderVersion u64、16 layoutIndex u32、20 kind u32、
24 vertexBlobIndex、28 fragmentBlobIndex、32 computeBlobIndex、36 topology、40 cullMode、
44 frontFace、48 depthTest、52 depthWrite、56 depthCompare、60 sampleCount、64 colorCount、
68 depthFormat、72 stencilFormat、76 dynamicStateMask、80..111 colorFormats（8×u32）、
112..143 blendModes（8×u32）、144 vertexInterface、148 reserved（12 字节须为 0）。

### 8.7 `shader_blob`（步长 32）

0 blobOffset u64（相对 `table_module_bytes` 的段内偏移）、8 byteCount u64，其余保留。

---

## 9. 最小闭环的进度

- 已提交 `3a8b606`：`FullscreenTriangleUv.vert.spv`（全屏三角形 + UV）与
  `SampledSwapChannels.frag.spv`（set0/binding0 采样，写出时交换 R/B），源码与 SPIR-V 同仓，
  均过 `spirv-val`。
- 尚未做：`RenderingFrameRequestEncoder.writeMaterialSections(...)` 与 `MaterialsEncodingFixtures`。
  写这两个时按 §8 的偏移填字段，并注意 §4 的四个坑。

---

## 10. 编码材质请求时踩到的结构约束（重要，改计划）

`material_request` 的 `parameterHandle`（偏移 8，32 字节）**不能全零**：

```cpp
// RenderingRequestDecoder.cpp decodeResourceHandle(...)
if (!isPositiveLong(registryIdentifier) || !isPositiveLong(slotGeneration)
    || !isNonNegativeInt(slotIndex)) {
    return std::unexpected("resource handle identity is outside its domain");
}
```

也就是说**每条材质请求都必须引用一个真实的参数资源**（registry/slot/generation 都要合法），
`parameterRange` 同样要过 `decodeResourceRange` 的校验。

因此最小闭环需要补一件东西：**一个参数缓冲**（哪怕只有几个字节），与两张图像一起作为
BORROWED 资源声明并按 handle+range 填进 `material_request`。

同时已经把两份 SPIR-V 作为 Core 资源落地（供后续 Mod 复用，不必从 TestData 读）：

- `BarriEww/Core/Shaders/FullscreenTriangleUv.vert.spv`
- `BarriEww/Core/Shaders/SampledSwapChannels.frag.spv`
- 加载器：`Rendering/Interoperability/BuiltinCompositeShaders`（`vertexModule()` / `fragmentModule()`，
  缺失或为空时抛 `IllegalStateException`）

---

## 11. 着色器字节到底放哪个请求（开口问题，写编码器前必须先定）

已确认的事实：

- `decodeMaterialSections(...)` 处理 **26–32 七个段**（material_requests / material_textures /
  samplers / binding_layouts / layout_bindings / pipelines / shader_blobs）。`shader_blob` 记录是
  32 字节：`+0 blobOffset u64`、`+8 byteCount u64`、`+16 contentVersion u64`、`+24 stageMask u32`。
- 但 **`table_module_bytes`(49) 出现在 enqueue 的解码路径里且是必需段**：
  `findPayload(request, m_section_table_module_bytes, 1u)` 的结果一旦缺失直接报错。
- 段号顺序约束仍在：`beginSection` 只能递增，所以 `table_module_bytes`(49) 必须在
  `binding_slots`(47)/`pipeline_slots`(48) 之后写。

由此产生的两种可能，必须二选一（不要凭感觉写）：

1. **blob 本体在 enqueue 的 `table_module_bytes`**：realize 只带目录（offset/count/stage），
   enqueue 带字节；那么 `blobOffset` 是相对 enqueue 那段区间，realize 的目录必须与 enqueue 的
   字节一一对应，跨请求校验。
2. **blob 本体在 realize 的 `data_bytes`(33)**，而 enqueue 的 `table_module_bytes` 是另一份用途
   （例如命令流模块表，见 `m_table_module_bytes` 在 0.1 模块校验里的用法）。

建议先做一件事再写编码：在 Native 侧给 `FrameResourceTable::retainMaterialSections` 的调用点
（`RenderingRuntimeBoundary::realizeRenderingFrame`）打一条临时日志，把
`m_material_data_bytes.size()` 与 `m_shader_blobs` 的 offset/count 打出来；或者在
`materializePipelines` 里断言 blob 区间不越界。**跑通一次真实的 realize 就能定性**，
这比在 Core 侧猜更快。

**另**：`material_request` 的 `textureCount` 为 0 在结构上合法，但采样管线真正运行时需要
`material_textures` 里的一条采样绑定（sampler + layoutBinding 索引）。因此编码器第一版可以
先写 `textureCount=0` 打通"解码接受"，第二版再补纹理那一行。

---

## 12. §11 的开口问题已定：主体在 realize 的 `data_bytes`，而且边界之前根本没接材质

代码路径定案（不需要临时日志）：

- `OwnedFrameRealizationInput::copyFrom` **已经**解码材质段（`decodeMaterialSections`），并持有
  `m_materials` 与 `m_material_data_bytes`，同时把 `m_materials.m_data_bytes` 重绑到这份自有字节上。
- `shader_blob.blobOffset` 相对的就是这份 `data_bytes`（realize 的 33 段），**不是** enqueue 的
  `table_module_bytes`。enqueue 的 `table_module_bytes` 是另一条（0.1 模块表）用途，仍是必需段。
- **真正的缺口**：`RenderingRuntimeBoundary::realizeRenderingFrame` 之前调的是
  `resourceManager->realize(ownedInput->m_resources)`——材质根本没挂到帧表，所以
  `materializeBindings` 必然报 "frame table retained no material sections"。

已修复（同一提交）：有材质请求时改调带材质的重载
`realize(resources, std::make_shared<const RenderingMaterialSections>(m_materials), 自有字节)`；
没有材质段时保持原样——**"空材质表"与"从未声明材质"必须区分**，否则录制器会走进错误分支。

Native 250/250 仍全绿。

### 由此确定的编码器写法

1. 七个材质段写在 **realize**：26 material_requests、27 material_textures、28 samplers、
   29 binding_layouts、30 layout_bindings、31 pipelines、32 shader_blobs；
2. **blob 本体写 realize 的 `data_bytes`(33)**，`shader_blob.blobOffset` 相对 33 段起点；
3. enqueue 仍需写 `table_module_bytes`(49)（可为空内容的合法段），但与本材质无关；
4. `material_request.parameterHandle/parameterRange` 必须指向真实资源（参数缓冲），
   且每个资源用自己的 slot/generation。

---

## 13. 钩子已接、材质段已在正确位置，剩余最后一道校验

- `RenderingFrameRequestEncoder` 新增 `MaterialSectionWriter` 钩子（`writeMaterialSections` +
  `moduleBytes()` 默认空），`writeRealize` 在**资源段之后、`data_bytes` 之前**调用它；
  材质模块字节由编码器写在 `data_bytes` **最前面**（上传内容与输出名依次后移），
  这样 `shader_blob.blobOffset` 相对 `data_bytes` 成立。
- 夹具改为只写 26–32 五段（不再自己写 33），并实现 `moduleBytes()`。

逐条踩过的解码校验（都已在夹具里修正，供后人省时间）：

| 校验报错 | 真实规则 |
|---|---|
| `buffer range bytes are outside their domain` | BUFFER_BYTES 范围：kind=1（不是 2）、镜像坐标全 0、`byteOffset`@+24、`byteLength`@+32 且 >0 |
| `layout binding carries an empty array or stage mask` | 阶段位是**线上码**：1 顶点 / 2 片元 / 4 计算（不是 Vulkan 的 0x10） |
| `pipeline uses an unknown state code` | 状态码 1-based：topology 1–5、cull 1–4、front 1–2、depthCompare **1–8**（0 非法） |
| `pipeline carries an invalid identity or attachment table` | graphics 管线：vertexBlob 必须有效、**computeBlob 必须为哨兵 0xFFFFFFFF**、`vertexInterface` 必须是 1（vertex pulling）、每个用到的色格式都要有合法 blend 预设（0=disabled 也算合法预设） |
| `shader blob carries an invalid offset, size or stage` | blob 的 stage 同样是**线上码**：1 顶点 / 2 片元 |

**当前最后一个未通过的校验**：`shader blob bytes leave the data section`。
blob 目录写的是 offset=0 / vertexLen，size 分别是两段长度，理论上正好落在编码器写在
`data_bytes` 最前面的两段模块里；下一步要打印 `data_bytes` 实际长度与 blob 总长对比
（怀疑点：编码器在 `outputs` 存在时是否仍把模块写在最前，或 realize 的 `data_bytes`
被另一处先行写入）。相应 nativeIntegration 用例暂未合入，避免留下失败用例。

---

## 14. 材质段已被真实 Native 解码器接受（本轮完成）

`nativeIntegrationTest` 新用例 `realizeWithMaterialSectionsIsDecodedBeforeTheDeviceIsNeeded` 通过：
带完整材质段（26–32 + 编码器写入的 data_bytes）的 realize 请求送进真实 Native，返回
**`no resource driver is attached to this runtime`** —— 全部段解码与一致性校验通过，只在需要设备端
资源驱动器处失败。

最后三道校验的真实原因（比 §13 更后面，同样值得记）：

| 报错 | 真实规则 |
|---|---|
| `shader blob bytes leave the data section` | 传钩子时**必须传夹具实例本身**，不能传 `fixtures::writeMaterialSections` 方法引用——方法引用会让接口默认的 `moduleBytes()`（空列表）生效，blob 偏移就指向空段 |
| `a material parameter names a resource that was never requested` | 材质参数引用的**参数缓冲必须出现在 `ResourceRequestBatch` 的条目里**（BORROWED + 自己的注册 token） |
| 同上（改完后仍报） | `material_request.parameterHandle` 的 `kind` 码必须是 **2 = BUFFER**；写成 1（图像）会被解成另一个资源，永远匹配不上请求 |

门禁：Core `test`+`nativeIntegrationTest`+`verifyNaming`(0)+jacoco **0.9013** 通过。

**注意**：本用例为了验证解码，在测试里手工构造了"两张图像 + 一个参数缓冲"的请求批次；
`HostCompositeFrame` 本身还没有声明参数缓冲——那属于第二段的接线工作。

---

## 15. 接线的确切改动清单（第二段开工前照此执行）

三处必须同时改，缺一处就会在运行时失败或白跑：

1. **`RenderingFrameExecutor.execute` 增加可选的材质钩子**
   （`RenderingFrameRequestEncoder.MaterialSectionWriter materialSectionWriter`）。
   现有 `execute(plan, requestBatch, taskBatch, readback)` 保留并委托新重载传 `null`；
   新重载把钩子透传给 `writeRealize`。**不传方法引用**（见 §14 第一条坑）。

2. **`HostCompositeFrame` 增加参数缓冲**
   - 第三个 BORROWED 缓冲资源（`BufferResourceDescription`，`ResourceUsage.UNIFORM`，
     `m_parameter_byte_size` 字节）；
   - 自己的注册 token（构造参数多一个 `parameterRegistrationToken`）；
   - 请求批次条目顺序固定为 `[源图, 目标图, 参数缓冲]`，因为命令流的图像槽位就是按这个顺序；
   - `execute(...)` 里把 `MaterialsEncodingFixtures.builtin()` 作为钩子传给执行器。

3. **Mod 侧**：`RenderingRuntimeHost` 需要为参数缓冲申请一个注册 token
   （`importHostImage` 只处理图像，要补一个缓冲导入入口或让宿主提供一个常驻 4 字节缓冲），
   `SwapchainPresentationFrame` 把它传给 `HostCompositeFrame.prepare`。

验证顺序：

- Core 单测：`HostCompositeFrame.prepare` 后批次有 3 条，任务仍是 1 条 COPY；
- 真实解码器：realize 返回 `no resource driver is attached`（不含任何段/身份错误）；
- 真机：`materializePipelines` 产出 1 条管线（在 `VulkanBatchCommandRecorder` 或探针里断言）。

---

## 16. §15 第 3 步的真实阻塞：Mod 造不出缓冲句柄

前两步已落地（`RenderingFrameExecutor` 钩子、`HostCompositeFrame` 第三个 BORROWED 缓冲 +
条目顺序 `[源图, 目标图, 参数缓冲]`，旧 `prepare` 重载保留）。第 3 步卡在一个结构问题上：

- `material_request.parameterHandle` 必须指向**已请求的资源**，而 BORROWED 资源需要**宿主提供的真实
  Vulkan 句柄 + 注册 token**；
- Mod 侧没有任何分配 Vulkan 缓冲的路径（它只能借 Minecraft 已有的对象），
  `RenderingRuntimeHost` 目前也只有 `importHostImage`（图像），没有缓冲导入入口；
- 即便补一个 `importExternalBuffer`，Mod 也拿不出一个 4 字节的宿主缓冲句柄。

因此第 3 步有两种可选形态，必须二选一：

1. **引擎自持（推荐）**：把参数缓冲声明成 `PERSISTENT`（引擎分配、按描述签名复用），
   材质请求指向它。这样不需要宿主句柄，`HostCompositeFrame` 也就少一个 token 参数。
   注意 `PERSISTENT` 的 backing 由 `VulkanResourceManager` 复用，`releasePersistentBackings()`
   由 runtime close 调用。
2. **宿主分配**：让 Mod 通过 Minecraft 的分配器创建 4 字节缓冲并导入，需要新的 transport 入口
   （`importExternalBuffer`）与 Mod 侧分配代码，成本更高、也把引擎内部细节推给了宿主。

建议走第 1 种；`HostCompositeFrame` 的 `parameterRegistrationToken` 参数届时改为
"是否声明参数缓冲"的布尔或构造期固定。

---

## 17. materialize probe 的正确做法（先要一份带材质的夹具）

探针是 C++，不能调用 Core 的 Java 编码器，所以**不能**像 §16 设想那样直接在探针里编材质段。
要按既有 `ClearGraphProtocolFixtures` 的模式多一步：

1. **Core 生成夹具**：在 `ClearGraphProtocolFixtures`（或新类）里用
   `RenderingFrameRequestEncoder.writeRealize(..., MaterialsEncodingFixtures.builtin())`
   与带 `pipelineSlots()/bindingSlots()` 的 `writeEnqueue(...)` 产出两份 `.bin`：
   `MaterialsRealizationRequestVersionOne.bin`、`MaterialsEnqueueRequestVersionOne.bin`，
   落进 `TestData/RenderingProtocol/`。
2. **探针消费**：`BarriEwwVulkanDeviceProbe` 新增 `runMaterializeProbe`：
   create → realize（材质夹具）→ enqueue（槽夹具）→ submit → poll →
   读 `VulkanBatchCommandRecorder::getMaterializedBindingCount()` 与管线数量，
   打印 `materialize probe: pipelines=1 bindings=1`，失败时用新的退出码（建议 12）。
3. **注意**：enqueue 的 `table_module_bytes` 是必需段（§11），夹具里必须给一个合法段
   （内容可以来自本节材质模块或为空但结构合法）。

这样"材质段被解码"（§14 已证明）与"材质段被物化"（本探针）就成了两条独立证据。

---

## 18. materialize probe 还缺一个观察接缝（第 2 步的真实前提）

`getMaterializedBindingCount()` 只存在于 `VulkanBatchCommandRecorder` 上，而录制器是
`ExecutionCoordinator` 内部每个执行创建的——**探针没有任何路径能拿到它**，管线数量更是连访问器
都没有。所以探针不能凭空打印 `pipelines=1 bindings=1`。

要补的最小接缝（三处，按依赖顺序）：

1. `VulkanBatchCommandRecorder`：补 `getMaterializedPipelineCount()`（`m_pipelines.size()`）。
2. `VulkanExecutionBackend`：把当前执行用到的录制器计数暴露成两个 getter
   （`getMaterializedPipelineCount()` / `getMaterializedBindingCount()`），
   内部转发到 `m_command_recorder`（注意它可能是借用或自持，两种都要处理）。
3. 探针可取之处：`ExecutionCoordinator`（ticket 持有）→ backend → 上述 getter；
   或者更简单，让 `RenderingRuntimeBoundary::pollRenderingExecution` 的响应里带一个
   "materialized 计数"字段——但那要改协议，不建议只为观测量动协议。

**推荐**：走第 1–2 步的 getter，探针在 poll 拿到 COMPLETED 后、ticket 释放前读计数并打印；
失败（计数为 0 或 poll 未完成）用退出码 12。

在此之前，探针能诚实断言的最强结论是："enqueue/submit/poll 走完且没有出现
'frame table retained no material sections' 或物化错误"——这已经比 §14 的解码验证进一步，
但**不等于**物化成功，所以不能打印 `pipelines=1`。

---

## 19. 探针已通：`materialize probe: pipelines=1 bindings=1`（2026-12-04）

`BarriEwwVulkanDeviceProbe` 新增 `runMaterializeProbe`：create → attach（宿主路径）→
导入两张宿主 BGRA8 16×16 图（token 9001/9002）→ realize（材质夹具）→ enqueue（改写偏移 80 的
帧表 token）→ submit → poll 到 COMPLETED → 读计数 → 释放票/帧表 → drain → destroy，失败退出码 **12**。
真机（Apple M5 Max / MoltenVK 1.4.363）输出：

```
materialize probe: pipelines=1 bindings=1
probe finished            （exit 0）
```

探针不只会"通过"——它按顺序暴露了三处真实缺陷，都已修。以后再接材质相关功能时，
**先跑探针**，比读代码可靠。

### 19.1 任务命令流不能带 BECS 0.1 的 32 字节 lane 头（`CopyDrawer`）

第一道失败：`enqueue failed: status=5 detail=command reserved word must be zero`。
`CopyDrawer` 把 `CommandStreamWriter.finish()` 的整段产物（32 字节 "BECS" lane 头 + 64 字节命令）
当作任务命令流交给 0.2 编码器，而 Native 的 `RenderingCommandStreamParser` 只读**裸命令序列**
（08 §266 也写明"新增任务编码不走保留黄金格式的 0.1 writer"）。解析器把 lane 头当命令，
第一个 u16 是 "BE"（0x4245），第二个 u16 "CS" 非零 → 拒绝。
修法：`CopyDrawer.buildCommandStream()` 只交付 `[32, 96)` 的裸命令（`m_command_stream_byte_size = 64`），
`CopyDrawerTests` 与 `HostCompositeFrameTests` 改为断言命令头（`41 00 00 00 40 00 00 00`）。
**规则**：任务命令流 = 裸命令；lane 头只属于 BECS 0.1 模块格式。新的 drawer 若用
`CommandStreamWriter`，必须切掉前 32 字节。

### 19.2 槽按**身份**解析，不是表下标（`SlotSelection` 语义定案）

录制器原先把 `planIdentifier` 当 `binding_layouts` / `pipelines` 的下标，但线上要求两条身份都为正
（§4.2），所以下标读法**永远不可能**对上行数据——这段代码此前从未被真实生产者驱动过。
现在定案并写进 `SlotSelection` 的类注释：

- `selectionIdentifier`：槽服务的材质选择；物化出的描述符集 / 管线登记在它名下，命令按它解析；
- `planIdentifier`：槽绑定的计划记录身份——binding 槽是 `BindingLayout32.layoutIdentifier`，
  pipeline 槽是 `Pipeline160.pipelineIdentifier`。录制器按身份查找（解码器已保证身份唯一），
  找不到明确报 `binding slot names a layout outside the frame table` /
  `pipeline slot names a pipeline outside the frame table`；
- 管线经 `layoutIndex` 找到 `BindingLayout`，再按其 `layoutIdentifier` 找已物化的 set 布局
  （`VulkanSlotObjects::m_set_layouts_by_plan`）。

夹具随之改为 `bindingSlots = (61, 71)`、`pipelineSlots = (61, 81)`（61 = 材质选择，71 = 布局，81 = 管线）；
`MaterialsEnqueueRequestVersionOne.bin` 只有这两个 u64 对换（4 字节差异）。

### 19.3 中性格式码必须经 `mapCommandStreamImageFormat`

`materializePipelines` 原先 `static_cast<VkFormat>(pipeline.m_color_formats[i])`。中性格式码 2 是
BGRA8，而 `VkFormat(2)` 是 `R4G4B4A4_UNORM_PACK16`——在 MoltenVK 上这会"成功"造出一条格式错误的
管线，探针会假阳性。同仓的 `VulkanGraphicsPipelineTable` 一直是映射后再用，现在物化路径一致。
单测用 `FakePipelineBackend` 从 `VkPipelineRenderingCreateInfo` 读回格式并断言
`VK_FORMAT_B8G8R8A8_UNORM`。

### 19.4 观察接缝要穿过工厂的"捆绑包"

§18 设想的 `dynamic_cast<VulkanExecutionBackend*>` 不成立：协调器持有的是
`VulkanExecutionBundle`（匿名命名空间里的 `ExecutionBackend` 实现），Vulkan 后端在它里面。
所以把两个观察 getter 做成 `ExecutionBackend` 的虚函数（默认 0），捆绑包转发，`VulkanExecutionBackend`
override。探针直接 `ticket->getCoordinator().getBackend().getMaterializedPipelineCount()`。

### 19.5 物化失败后的登记也要清掉

新增的"pipeline 槽指向不存在的管线"用例抓到：失败路径 `releaseMaterializedObjects()` 释放了
描述符集 / 管线对象，却把 `VulkanSlotObjects` 里指向它们的登记留下了（后续 bind 可能解析到已销毁
对象）。现在释放时同步擦掉对应槽的登记并清空 set 布局表。

### 19.6 门禁与已知问题

- Native：baseline 与 vkON-thOFF 各 250/250；`BarriEwwClearGraphIntegrationTests` 三帧 256/256；
  探针 exit 0；命名 0 违规。**vkOFF 两变体自 `48133d3`（2026-11-26）起就编不过**：
  `RenderingRuntimeBoundary.cpp` 无条件包含 `Vulkan/VulkanDeviceCapabilityProvider.hpp`
  → `<vulkan/vulkan.h>`，而 vkOFF 配置没有 Vulkan 头文件路径——与本次改动无关，尚未处理。
- Core：408 用例全过，命名 0 违规，行覆盖 0.9017。
- 探针用的设备现在按 1.3 创建并启用 dynamic rendering（+sync2，若支持）；不支持的设备会打印
  `materialize probe: skipped ...` 并返回 12，而不是在驱动里崩。

### 19.7 下一步（第二段：全屏采样绘制）

物化已有证据，但夹具帧只跑了一条 COPY 任务，材质**还没被任何命令消费**。要接通采样绘制需要：
① 绑定描述符（`material_textures`(27) / `samplers`(28) 段目前夹具不写；`BIND_RESOURCE_BINDINGS`
   或等价命令把 set 0 绑到管线）；② 给源图建 `VkImageView`（导入图需要 SAMPLED 用法）；
③ `BIND_GRAPHICS_PIPELINE 0 → SET_VIEWPORT/SCISSOR → DRAW 3` 写进任务命令流；
④ 管线的颜色格式码应来自目标图（当前夹具固定写 1=RGBA8，目标是 BGRA8 应为 2）；
⑤ 像素证据：读回目标图，断言 R/B 互换后的清屏色。

---

## 20. 采样合成帧已在设备上画出像素（2026-12-05）

§19.7 的第二段完成：夹具帧不再只跑一条 COPY，而是绑管线、绑材质绑定槽、设视口/裁剪、
画一个覆盖全屏的三角形，片元着色器采样主机帧后按呈现图像的通道顺序输出。真机
（Apple M5 Max / MoltenVK 1.4.363）读回证明：

```
materialize probe: pipelines=1 bindings=1
materialize probe: bgra(191,128,64,255)
materialize probe: sampled texels=256/256
probe finished            （exit 0）
```

主机帧是 RGBA8、呈现图像是 BGRA8，逻辑色 (0.25, 0.5, 0.75, 1.0) 落到 BGRA8 目标上正是
`191,128,64,255`——只有真的采样并按目标格式写出才会得到这个字节序，整图拷贝只会把主机的
字节原样留下（红蓝在屏幕上互换）。探针的退出码现在以 256 个纹素全部命中为准。
Khronos 验证层对这一帧干净（`VK_LAYER_PATH=$SDK/share/vulkan/explicit_layer.d
VK_INSTANCE_LAYERS=VK_LAYER_KHRONOS_validation`）。

### 20.1 帧表必须留住 enqueue 还需要的东西：`FrameResourceEntry.m_format`

第二道失败：`enqueue failed: material texture has no backing image`。根因不是缺图，而是
**enqueue 请求根本不携带资源段**——`VulkanExecutionBundle` 传给录制器的是 `m_empty_resources`，
而录制器原先靠 realize 的资源段查采样视图的格式。realize 的输入到 enqueue 时已经消失，
只有帧表能留住它：

- `FrameResourceEntry` 增加 `std::uint32_t m_format`（中性格式码，缓冲区为 0），
  `VulkanResourceManager::realize` 的三处条目构造（borrowed / persistent-reuse / fresh）都写入；
- **字段放在结构体末尾**：分发器测试里有按位置初始化的聚合体，插在中间会让两个用例失败；
- 录制器改读 `entry->m_format`，并把错误拆成两条：格式为 0 → `material texture names a resource
  that is not an image`；格式有但没有后备图像 → `material texture has no backing image`。

**规则**：enqueue 期要用到的任何 realize 期事实（格式、用法、尺寸）都得由帧表保留，
不要指望 enqueue 请求会带资源段。

### 20.2 线上状态码是一基的：夹具里的字面量 3 曾经是 LINE_STRIP

第一版读回是 `bgra(0,0,0,255)`、命中 0/256：整帧只有作用域的清屏色，绘制没有产生任何片元。
排查顺序：着色器（`spirv-val` 干净）→
命令流字节（解码夹具，视口/裁剪/draw 都对）→ 管线状态码 → 槽解析 → 分发器；把片元着色器临时换成
纯绿仍然只有清屏色，于是排除采样；最后在 api_dump 里看到
`topology: VK_PRIMITIVE_TOPOLOGY_LINE_STRIP (2)`。

中性目录是**一基**的：`PointList=1, LineList=2, LineStrip=3, TriangleList=4, TriangleStrip=5`
（`CullMode NONE=1`、`FrontFace COUNTER_CLOCKWISE=1`、`CompareOperation NEVER=1` 同理）。
`MaterialsEncodingFixtures` 里写死的 3 命名的是 LINE_STRIP，三角形被当成线段画。

**规则**：夹具与编码器一律用枚举访问器（`CommandStreamPrimitiveTopology.TRIANGLE_LIST
.rawTopologyValue()` 等），不写字面量；并加按字节断言状态码的测试（`MaterialsEncodingFixturesTests`）。
另外这条经验适用于所有"看似只是常量"的线上字段。

### 20.3 材质夹具必须从帧上取句柄

第一道失败：`realize failed: a material texture names a resource that was never requested`。
`MaterialsProtocolFixtures` 用了未绑定的 `MaterialsEncodingFixtures.builtin()`，而帧只请求了
自己那两张图。修法：`HostCompositeFrame` 新增 `getMaterialFixtures()`（可为 null，COPY 帧不带
参数 token 时就是 null），SAMPLE 帧用它；另加两条回归测试（帧级 + 字节级，
`MaterialsProtocolFixturesTests.realizeFixtureTextureNamesAnImageTheFrameRequests`）。

### 20.4 验证层抓到的两处用法缺陷

- `VUID-vkCmdCopyImageToBuffer-dstBuffer-00191`：`VkDeviceUploadBackend::createStaging` 的暂存缓冲区
  只有 `TRANSFER_SRC`，读回拷入需要 `TRANSFER_DST`。改为两者都带。
- `VUID-VkImageMemoryBarrier-oldLayout-01208`：探针的源图缺 `COLOR_ATTACHMENT` 用法（主机把它留在
  颜色附件布局）。源图用法改为 `1|2|128|256`（采样 + 颜色附件 + 传输源/目的），目标图 `2|128`
  （颜色附件 + 传输源，像一张 swapchain 图像）。

### 20.5 测试要按所有者顺序释放（修掉退出期 SIGSEGV）

`BarriEwwNativeTests` 整体跑时 113/116 在退出期 SIGFAULT（此前被记为"既有的退出期 SIGSEGV"）。
lldb 回溯指向 `VulkanResourceManager::releaseTable` 访问已死的 `m_driver`：`RealizeUploadFlowTests`
的两个成功用例没释放帧表就销毁了运行时。修法是新增 `releaseFrameTable(runtimeToken, realizeResponse)`
助手，并按**票 → 帧表 → 运行时 → 设备绑定 → 宿主图像**的顺序收尾。整包现在连续五次 exit 0，
ctest baseline 与 vkON-thOFF 各 257/257。**规则**：新增流程测试时照这个顺序写 teardown，
不要只销毁运行时。

### 20.6 门禁

- Native：229 用例 / 7188 断言全过；ctest baseline 257/257、vkON-thOFF 257/257；
  `BarriEwwClearGraphIntegrationTests` 三帧 256/256；探针 exit 0；命名 0 违规；
  materialize 帧验证层干净。
- Core：`check` 通过——416 单元用例 + 22 nativeIntegration，行覆盖 0.9017，命名 0 违规。
- Mod：`check` 通过——138 用例，行覆盖 0.9018。

### 20.7 仍然遗留（未处理，与本次改动无关）

- **vkOFF 两变体自 `48133d3`（2026-11-26）起编不过**：`RenderingRuntimeBoundary.cpp` 无条件包含
  `Vulkan/VulkanDeviceCapabilityProvider.hpp` → `<vulkan/vulkan.h>`，而 vkOFF 配置没有 Vulkan 头文件
  路径。需要所有者决定是加条件包含还是给 vkOFF 补头文件路径。
- **copy 探针的读回布局不匹配**：`runColourReadbackProbe` 结束后把目标图留在
  `TRANSFER_SRC_OPTIMAL`，而 `VulkanFrameOutputReader::readImage` 假定颜色输出在
  `COLOR_ATTACHMENT_OPTIMAL`。这是当前唯一残留的验证层报错，属于 copy 探针自身，不是材质路径。
- `docs/superpowers/plans/2026-11-17-dynamic-rendering-execution-plan.md` 的归属待所有者决定。
