# 总体架构 PlantUML 图集

> 2026-11-06；依据 [ADR-0007](../../adr/ADR-0007-DynamicFramePlanningAndUnifiedResources.md) 和 [架构文档](../README.md) 编写。图中展示批准的目标设计，不表示相关模块或新 ABI 已实现。当前差距见 [MigrationAndValidation](../MigrationAndValidation.md)。

## 查看图

推荐用浏览器打开 [Review.html 图集](Review.html)：按编号浏览，点击图片可打开可缩放的 SVG，每张图同时提供 PNG、PlantUML 源码和对应设计文档。所有图在本机编译，不依赖在线渲染服务。

先看 **01 总览 → 05 资源模型 → 03 完整帧时序**，再查看资源、任务、场景与扩展图。

| 编号 | 图 / SVG | 展示范围 | 其他入口 |
| --- | --- | --- | --- |
| 01 | [总体渲染架构](rendered/ArchitectureOverview.svg) | 模块分层与逻辑、物理、执行之间的数据流 | [PNG](rendered/ArchitectureOverview.png) · [源码](ArchitectureOverview.puml) · [设计](../ArchitectureOverview.md) |
| 02 | [模块与呈现边界](rendered/ModuleBoundaries.svg) | Core / Native / Mod / Editor、RHI 与 Presentation | [PNG](rendered/ModuleBoundaries.png) · [源码](ModuleBoundaries.puml) · [设计](../RHIAndBackendBoundary.md) |
| 03 | [完整帧时序](rendered/FrameLifecycle.svg) | Prepare → Freeze → Compile → Realize → BuildTasks → Submit → Retire | [PNG](rendered/FrameLifecycle.png) · [源码](FrameLifecycle.puml) · [设计](../FrameLifecycle.md) |
| 04 | [帧状态与失败分区](rendered/FrameStateMachine.svg) | 未提交取消、部分提交失败、完成与退休 | [PNG](rendered/FrameStateMachine.png) · [源码](FrameStateMachine.puml) · [设计](../FrameLifecycle.md) |
| 05 | [RenderGraph 资源模型](rendered/ResourceModel.svg) | Pass、RenderingDescription、ResourceNode、ResourceAccess 与 helper | [PNG](rendered/ResourceModel.png) · [源码](ResourceModel.puml) · [设计](../RenderGraph.md) |
| 06 | [统一资源映射与退休](rendered/ResourceRealization.svg) | 资产 / 持久 / 临时 / 导入资源到 RHI 物理表示 | [PNG](rendered/ResourceRealization.png) · [源码](ResourceRealization.puml) · [设计](../GPUResourceManager.md) |
| 07 | [资产与材质](rendered/MaterialAssets.svg) | BERenderMaterial、实例覆盖、Shader 用途、共享纹理与复合表示 | [PNG](rendered/MaterialAssets.png) · [源码](MaterialAssets.puml) · [设计](../MaterialSystem.md) |
| 08 | [TAA 跨帧资源](rendered/HistoryLifecycle.svg) | 读租约、写预留、producer、有效性和跨帧冲突 | [PNG](rendered/HistoryLifecycle.png) · [源码](HistoryLifecycle.puml) · [设计](../PersistentResourceManager.md) |
| 09 | [绑定与 Pipeline](rendered/BindingsAndPipelines.svg) | 声明上传、绑定计划、DescriptorPool、Worker 私有绑定 | [PNG](rendered/BindingsAndPipelines.png) · [源码](BindingsAndPipelines.puml) · [设计](../BindingAndPipeline.md) |
| 10 | [任务调度与同步](rendered/TaskScheduling.svg) | CPU 并行录制、GPU 依赖、跨队列提交与完成跟踪 | [PNG](rendered/TaskScheduling.png) · [源码](TaskScheduling.puml) · [设计](../TaskSchedulingAndSynchronization.md) |
| 11 | [独立缓存与失效](rendered/CommandCaching.svg) | 图分析缓存、绑定 / Pipeline 缓存、执行器局部命令缓存 | [PNG](rendered/CommandCaching.png) · [源码](CommandCaching.puml) · [设计](../CommandRecordingAndCaching.md) |
| 12 | [渲染流程与资源依赖](rendered/RenderingPipeline.svg) | Shadow / GBuffer / Lighting / 可选 RT / TAA / Presentation | [PNG](rendered/RenderingPipeline.png) · [源码](RenderingPipeline.puml) · [设计](../RenderingScenarios.md) |
| 13 | [动态光源与阴影](rendered/DynamicShadows.svg) | 光源 → 阴影视图 → 逻辑集合 → 物理资源 → Drawer | [PNG](rendered/DynamicShadows.png) · [源码](DynamicShadows.puml) · [设计](../RenderingScenarios.md) |
| 14 | [物体、材质与 Drawer](rendered/ObjectDrawing.svg) | 场景快照、候选集合、Shader 匹配、排序和批次 | [PNG](rendered/ObjectDrawing.png) · [源码](ObjectDrawing.puml) · [设计](../SceneDataAndDrawers.md) |
| 15 | [动态变化与 dirty](rendered/ResourceChanges.svg) | 变化分类、冻结边界、重映射和安全退休 | [PNG](rendered/ResourceChanges.png) · [源码](ResourceChanges.puml) · [设计](../ResourcesAndAccess.md) |
| 16 | [用户扩展契约](rendered/ExtensionContracts.svg) | 注册、Prepare / BuildTasks、能力校验、失败与卸载 | [PNG](rendered/ExtensionContracts.png) · [源码](ExtensionContracts.puml) · [设计](../ExtensionContracts.md) |

[ArchitectureTheme.puml](ArchitectureTheme.puml) 为共用样式，不是第 17 张独立图。

## 图的含义与阅读约定

- 结构图的箭头表示标注的数据、依赖或所有权关系；不表示模块各自占用一个线程。时序图才描述操作先后。
- `RenderingDescription` 的读、写列表与 helper 是并列职责；读写访问使用逻辑句柄。类图为概念模型，不是新 SDK、FFM record 或序列化格式。
- `Freeze` 固定逻辑资源需求、访问及准备结果，包含集合成员、材质版本选择和 Drawer 配置；物理解析之后用 `PublishResourceView` 发布本次执行的只读映射。
- 本帧数量、尺寸、材质变化进入 Prepare。冻结后新增图可见访问须取消候选并重新准备，或延至下次执行。
- Worker 做 CPU 工作和录制；GPU 执行 Shader。CPU 任务完成、GPU 内存依赖、GPU 完成与资源退休分别表达。
- 命令缓存属于具体 Drawer / 执行器的可选优化，图编译不要求预录整图。图分析、绑定和命令缓存独立失效。
- TAA history、frame slot、swapchain image 与 execution ID 是不同身份，不用同一个帧索引隐式绑定它们。
- 世界图交付 GraphOutput；现行设计由 Presentation 管理 swapchain 和宿主 GUI 合成。当前 clear 每帧录制、单 command buffer 提交与目标动态图接口不能混为一谈。

## 编译与复现

本次编译使用 **PlantUML 1.2026.9**、本机 **OpenJDK 25**、`PingFang SC` 中文字体。结构图使用 PlantUML 内置 [Smetana 布局器](https://plantuml.com/smetana02)，无需另装 Graphviz；时序图与活动图使用各自的内置布局。命令选项见 [PlantUML 官方命令行文档](https://plantuml.com/command-line)。

本机工具位置：

```text
~/Library/Caches/Barri-Eww/plantuml/plantuml.jar
```

本次工具的 SHA-256：

```text
aa4a1d06f8911c4b842beff4828dd955be431692b631a312d04c0e9fab9581de
```

在仓库根目录执行下面命令；已有编译输出保存在 `rendered/`，工具 JAR 不纳入仓库。迁移到其他机器时先从 [官方发行页](https://github.com/plantuml/plantuml/releases/tag/v1.2026.9) 获取同版本工具，并调整 `PLANTUML_JAR`；若缺少中文字体，修改共用主题为本机可用的中文字体。

```bash
cd vibe-docs/arch/diagrams
PLANTUML_JAR="$HOME/Library/Caches/Barri-Eww/plantuml/plantuml.jar"

java -Djava.awt.headless=true -jar "$PLANTUML_JAR" \
  --charset UTF-8 --check-syntax '*.puml'

for diagram_format in svg png; do
  java -Djava.awt.headless=true -jar "$PLANTUML_JAR" \
    --charset UTF-8 --check-before-run --stop-on-error \
    --format "$diagram_format" --output-dir rendered '*.puml'
done
```

共用主题没有 `@startuml`，工具对它提示“no image”属于预期行为。应生成 **16 张 SVG + 16 张 PNG**；编译失败时不要把旧产物当成当前版本。修改源文件或主题后重新编译两种格式；新增图还须同步本索引及 Review.html。

## 建议检查的问题

- **01 总体渲染架构**：资源定义与执行策略是否保持分层，统一物理层是否覆盖所有资源来源。
- **02 模块与呈现边界**：Native 是设备对象的物理权威；世界图输出与 swapchain 呈现分工是否清晰。
- **03 完整帧时序**：访问冻结与物理映射发布是否分开；提交成功后才登记 producer / lastUse。
- **04 帧状态与失败分区**：首次提交之前和之后，能取消的工作与必须保留的资源是否正确。
- **05 RenderGraph 资源模型**：读写列表与 helper 平级，列表只持逻辑访问，集合有唯一编辑者和稳定成员键。
- **06 统一资源映射与退休**：逻辑身份保持稳定时，旧帧和新帧能否各自使用不同物理代际。
- **07 资产与材质**：不同物体的 Shader 如何选择；Material 展开后仍保留共享资源身份。
- **08 TAA 跨帧资源**：尚未提交的读者是否也阻止覆盖；帧取消和尺寸变化是否破坏历史有效性。
- **09 绑定与 Pipeline**：Descriptor 分配与纹理上传是否分开；Worker 是否遵守已经发布的资源映射。
- **10 任务调度与同步**：CPU fence、GPU barrier / semaphore 和完成 token 是否各司其职。
- **11 独立缓存与失效**：关闭命令缓存仍能正确执行；命中计划缓存也必须接入本次跨帧同步。
- **12 渲染流程与资源依赖**：Pass 顺序是否来自实际读写依赖；无依赖的 Shadow 与 GBuffer 可并行。
- **13 动态光源与阴影**：光源数、阴影视图数、物理 image 数是否解耦；元数据是否足以寻址。
- **14 物体、材质与 Drawer**：不同 Shader 是否可共享同一 Pass 的附件契约；透明顺序是否独立于 Worker 完成顺序。
- **15 动态变化与 dirty**：是否只使必要的计划、绑定和局部缓存失效；dirty 不能充当 GPU fence。
- **16 用户扩展契约**：自定义能力是否足够，同时保持访问、资源生命周期和统一提交可验证。

## 设计文档覆盖

- 总体模块与后端边界：01、02；帧生命周期：03、04。
- RenderGraph 与资源访问：05、12、15；统一 GPU 资源层：06。
- 资产与材质：07；持久资源：08；绑定与 Pipeline：09。
- 场景与 Drawer：13、14；任务调度与同步：10；命令录制与缓存：11。
- 扩展契约：16；端到端渲染示例：12–15。
- 迁移阶段和验收条目保持在文字文档中；本图集没有把尚未实现的设计升级为现有能力。
