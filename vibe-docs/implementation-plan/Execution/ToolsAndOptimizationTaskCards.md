# 执行任务卡：工具、编辑器、平台和优化

> 可选优化在动态正确基线之后实施；关闭优化必须仍满足相同资源/任务/提交合同。代码设计13、14、15是字段和函数的权威来源。所有卡当前待实施。

## B01 — 命名、构建与旧行为兼容迁移

阅读15§1、CurrentCode逐文件映射、P31；先移动Java包与Native namespace，再成员/方法/record，最后更新资源JSON、反射字符串、Gradle mainClass与测试。用case-only双rename，保留7个C symbols和旧wire。实现NamingConventionVerifier及两个组织脚本；检查器明确区分局部变量/参数/字段和第三方名字，不误改mod id。

完成门：当前已有全部纯测试、真实FFM、Native backend ON/OFF、录制ON/OFF、Mod remap与golden通过；变化只有命名/等价显式类，不混入动态图实现。缺失既有验证环境要记录未运行项，不能把下一阶段新测试代替旧回归。

## B02 — 新模块source sets、Native target和依赖锁

依赖B01及各新增功能已存在源码。按15为Core增加renderingIntegrationTest/namingCheck/verification tasks，为Native显式增加runtime tests/tools，为Mod打包新Core；固定JSON/SPIRV反射依赖与license/checksum。构建脚本不扫描不存在实现来生成占位target；source list每项对应真实文件。

验收source set隔离、依赖锁可复现、backend-neutral不include Vulkan、测试库不进入正式artifact、Java25正式API、旧Gradle property仍可用。发布/上传产物不属于此卡，CI只构建存档。

## B03 — macOS架构与库打包

依赖B01，独立可先做。修Core LWJGL arm64 classifier、build.sh Darwin dylib、Mod平台/架构资源映射及原子解包；新增环境检查报告。所有路径支持空格，unknown架构明确失败，不落到x64。

验收Apple Silicon CPU/FFM/native库加载、实际可用Vulkan profile、打包manifest/digest、旧Windows/Linux回归。Minecraft backend不支持时保持诚实的“不支持此GPU路径”，不创建另一设备绕过借用边界；不宣称Metal后端已实现。

## B04 — CI能力profile与失败证据

依赖B02、X08、X14；新增RenderingCapabilityProbe和RequiredCapabilities，改ci.yml必需GPU profile缺失fail/skip统计，合并覆盖率并保存失败dump/replay manifest。RT/多queue硬件profile另列，未通过则对应能力disabled。

验收故意移除Vulkan loader会红、测试0执行会红、required case skip会红、真实新FFM库路径正确；local optional profile仍可明确skip。sanitizer独立job验证worker/retirement race，日志有上限。

## E01 — Editor构建骨架

依赖B01，按14/15创建Editor配置及Main/Preload/Renderer入口，精确pinNode26.13.0/npm11.20.0和依赖版本，生成lockfile。先最小窗口与IPC白名单，再typecheck/Vitest/coverage，最后打包检查模式。现有Editor只有.gitkeep，不能把旧skip结果算交付。

验收npm ci→typecheck/test/build/package，packaged application启动关闭，renderer无Node权限，main/preload产物路径正确；不引入未使用React/图形库。修改root build入口调用Editor原有约定，根部不新增package.json。

## E02 — 图文档与扩展schema贯通

依赖G09/G11、E01；实现Editor Shared GraphDocument/ExtensionMetadata、主进程FileService与Core GraphDocument往返。64bit文档key保留string；runtime identity由Core重新映射；dynamic members不序列化。精确helper版本与配置schema未知就失败，不能反射className。

验收Core写→Editor改→Core读、ID>2^53、duplicate/unknown schema、保存中断保持旧文件、异步保存响应不能清除新dirty；旧图仍可运行直到新candidate被接受。

## E03 — 可用的图编辑与属性面板

依赖E02；实现EditorStore/EditorCommand、GraphCanvas/Layout、PropertyPanel、ResourceAccessPanel。顺序是不可变document commands→undo/redo→selection/drag→schema校验→稳定layout。编辑动作只生成定义数据，不能伪造实际compiler依赖结论。

测试拖动一次undo、属性invalid不污染document、循环关系可诊断、不支持配置拒绝、1000节点限预算交互、键盘focus与缩放。监听器dispose和animation frame取消完整，无每次rerender叠加事件。

## E04 — Inspection与诊断查看

依赖E03/X14；实现InspectorDocument/DiagnosticsPanel，显示logical叶子/physical代际、scope、RAW/WAR/WAW、裁剪和retirement blocker。第一版离线读dump，界面明确显示来源文件/执行身份；没有远程协议不显示连接成功。

验收真实失败dump能定位pass/resource、未知dump版本拒绝、恶意字符串只作为textContent、加载dump不pin运行资源；Editor关闭不影响引擎执行。完成可见操作与打包往返检查。

## E05 — 受限参数表达式

依赖R05/S03、G11；实现14 Parameters包全部类型，加载时parse/typecheck/compile，执行时有界scratch批量求值。支持约定常量/input/算术/clamp/select，不增循环、I/O、反射或逐draw任意脚本。

验收独立数学参考对照、类型/arity/环/深度/除0/finite、矩阵布局、scratch隔离、候选参数失败保留旧材质；表达式变化推进content version，不改变无关handle。必要Editor属性面板按schema展示纯数据表达式。

## O01 — 结构计划缓存

依赖G06、X08；实现13 FramePlanCacheKey/Entry/Template/Lease/Cache。先canonical结构编码及完整相等，再预算LRU，最后当前执行instantiate；模板不得持SceneSnapshot、外部layout或completion。

验收参数数值变命中、访问/附件/集合/extension变失效、强制hash碰撞安全、physical代际变仍重新绑定、external state每次重新实例化。缓存关闭结果等价；活lease entry不能被驱逐并复用。

## O02 — Executor局部命令缓存

依赖X04/X05、R08、O01非强制；实现13 LocalCommandCache/Key/Entry/CommandLease。只缓存明确可复用executor任务，key列全pipeline/binding/geometry/attachment/viewport/嵌入参数/device/pool代际；未提交缓存与pending使用分开跟踪。

验收资源换代/热更/offset变各自失效；初版pending entry禁止同时复用；驱逐等lease+GPU完成才reset/free；仍产生本次barrier和receipt。缓存命中不作为Graph执行前提，不建立整图预录矩阵。

## O03 — Descriptor索引优化

依赖R08/X05/S10；实现BindlessDescriptorTable/BindlessSlotLease以及请求finish稳定dense index与专用参数打包。先actual capability/limits，再frame table分页，再slot generation/可达集合和退休；普通descriptor路径保留。

验收shader动态索引保守集合、slot回收不覆盖在途读、table满降级、material长ID不截断、update-after-bind条件、关闭优化相同输出。不能只让descriptorPool返回数字就称bindless完成。

## O04 — 并行Prepare

依赖G07/G09、R01、S10；实现13 ParallelPreparationScheduler和FrameContextFactory，扩展metadata声明parallel-safe且provider写集不冲突才并行。每pass私有editor，依赖按CPU preparation图，协调线程稳定merge。

验收并行/串行冻结结果相同、upload最后seal、一个异常停止新任务并join全部已接受回调、取消不依赖Future.cancel的表面状态、执行之间不共享可变helper。unknown extension默认串行。

## O05 — 同帧物理内存别名

依赖R07/R09/G06、S10；实现MemoryAliasPlanner/Assignment/Allocator。仅TRANSIENT且无外部/history/cache pin，基于DAG happens-before和memory requirement兼容配组，显式alias boundary。

验收跨queue并行不可误别名、未初始化读、alignment/type/flags不兼容、group创建中途失败回滚、所有成员lease结束才free、关闭相同像素。报告padding/退休峰值，不能用拓扑数组位置代替完成关系。

## O06 — 多queue与timeline

依赖X05/R09、S10；扩展现有SubmissionCoordinator/CompletionTracker/ResourceStateTracker，读取实际enabled timeline及各queue family，按task域分配有收益的队列；release/acquire ownership成对，跨queue信号等待与每queue submission sequence独立。

先两queue transfer→graphics，再compute→graphics，最后独立并发。测试queue同family/异family、一个submit失败后下游不能等未发token、timeline值单调无回绕、history与presentation尾段真实跨队列依赖。必须真实硬件/合适driver验收，单queue baseline仍可用。

## O07 — 运行时Java调用特化

依赖G09/E05、O01、S10；用Java25 ClassFile API实现ExecutionKernelSpecializer/Artifact/ClassLoader/SpecializedExecutionKernel。生成稳定调用/offset，动态资源数/handle从当前snapshot获取，产物key覆盖schema/extension/compiler。

验收class bytes验证、未知extension回退、加载失败回滚、活CPU回调保持ClassLoader、生成与解释任务/输出等价、每帧不创建新class。JVM代码卸载不作为GPU完成信号，永不把本帧MemorySegment放static常量。

## O08 — 光追加速结构与协议

依赖X01/R07/R09/S01/S10；按13§7/9/11登记独立0.3，新增AS whole-object range/descriptor和所有请求表、实例generated upload、pipeline/SBT plans。先CPU/golden/negative，再bottom build，再top build，最后shader group/SBT。

验收完整Java→Native request、未知minor拒绝、AS范围RAW、源version精确、scratch并发租约、SBT对齐及显式Upload producer、descriptor AS pNext寿命。未通过硬件阶段不得宣告RT capability，只完成编码也不够。

## O09 — 光追shader、组合与refit

依赖O08/S07；实现13 rgen/miss/hit/anyHit，triangle hit/miss readback后接反射输出→显式组合→TAA。再做UPDATE/refit能力，严格检查原创建flags/拓扑/范围，pipeline热更SBT换代。

验收不同材质/alpha、transform update、topology rebuild、部分build/trace提交失败、无能力Prepare关闭整分支、GPU真实输出；噪声filter独立有明确实现与测试，不能称TAA自动解决所有RT噪声。动态source light与Minecraft baked light不混为同一模型。

## O10 — 优化组合压力与最终交付

依赖已启用的所有O卡；实现OptimizationEquivalenceTests和长时间场景脚本，按配置组合cache/bindless/并行/alias/queue，固定seed动态灯/对象/资产/resize/cut。采样CPU各阶段、GPU、live/retired byte峰值、命中原因，不用单平均FPS替代证据。

完成门：每个能力有开/关结果、未支持状态诚实、没有资源/线程泄漏、预算有界、旧ABI完整、Editor/Mod/demo构建可重复，README和arch实现状态同步。仍未验收的可选能力保留未完成任务，不把总计划伪标全部完成。
