# 工作计划—代码设计：扩展配置、诊断、参数表达式与编辑器

> Editor 当前只有 `.gitkeep`。本章是完整后续工作，不能把现有 CI 的跳过当作已交付。Editor 产出纯数据 GraphDocument；Java 注册表解析受信任 helper，不把浏览器脚本直接注入渲染线程。设计理由见 [05MigrationAndFoundation](../DesignRationale/05MigrationAndFoundation.md)。

## 1. 文件与所有权

Java 新增根 `Core/src/main/java/BarriEww/Core/Rendering/`：

| 目录 | 一类型一文件清单 |
| --- | --- |
| `Extensions/` | `ExtensionTypeMetadata.java`、`ExtensionThreadModel.java`、`ConfigurationProperty.java`、`ConfigurationValueKind.java`、`ExtensionCatalog.java`、`GraphDocument.java`、`GraphDocumentReader.java`、`GraphDocumentWriter.java`、`GraphDocumentMigrator.java`、`GraphDefinitionLoader.java` |
| `Parameters/` | `ParameterExpression.java`、`ParameterExpressionKind.java`、`ParameterValueType.java`、`ParameterInstruction.java`、`ParameterProgram.java`、`ParameterProgramCompiler.java`、`ParameterEvaluationContext.java`、`ParameterProgramEvaluator.java`、`ParameterProgramLimits.java` |
| `Diagnostics/` | `RenderingDiagnosticEvent.java`、`RenderingDiagnosticKind.java`、`RenderingDiagnosticSink.java`、`BoundedDiagnosticBuffer.java`、`GraphInspectionSnapshot.java`、`FrameTimingSnapshot.java`、`FrameInspectionWriter.java`、`RenderingReplayManifest.java` |

Native 在 `Native/include/BarriEww/Rendering/Diagnostics/` 与 `Native/src/Rendering/Diagnostics/` 增 `DiagnosticRingBuffer`、`WorkerDiagnosticBuffer`、`GraphicsProcessorTimingCollector`、`FrameTimingAccumulator` 的 `.hpp/.cpp`；纯值 `GraphicsProcessorTimingRange.hpp`、`DiagnosticEvent.hpp`。Java 与 Native 的诊断对象是两份所有权明确的数据，不能直接跨语言共享对象地址。

Editor 新增 `package.json/package-lock.json/tsconfig.json/tsconfig.Main.json/vite.config.ts/vitest.config.ts/electron-builder.yml/index.html`；入口 `src/Main/Main.ts`、`src/Main/Preload.ts`、`src/Renderer/Main.ts`。类型目录与文件名 PascalCase，npm 包名遵循 npm 外部命名规则，使用 `barrieww-editor`。不使用 TypeScript `namespace` 拼接全局；每文件 ES module。所有自有类实例和静态字段用 `m_`，模块变量用 `g_`，模块不可变字面量常量按TS规范使用UPPER_SNAKE；可优先收进类static `m_`字段，类型/接口属性若为内部对象成员同样 `m_`；JSON 外部 schema 键不受源码字段改名影响。

## 2. 扩展元数据：与03的运行时注册互补

`ExtensionThreadModel` 明确 `OWNER_THREAD_ONLY`、`EXECUTION_LOCAL_PARALLEL_SAFE`；第二项只是允许调度器并行，不允许共享可变上下文。`ConfigurationValueKind` 为 BOOLEAN、INTEGER、NUMBER、STRING、ENUMERATION、RESOURCE_REFERENCE、ASSET_REFERENCE；复杂嵌套表在 GraphDocument 中作为有 schema 的对象，不从类型名反射 Java 类。

`ConfigurationProperty` final字段：String `m_name/m_display_name/m_description`，ConfigurationValueKind `m_value_kind`，boolean `m_is_required`，Object `m_default_value`（只允许已验证不可变纯数据值），BigDecimal `m_minimum_value/m_maximum_value`（可空），List<String> `m_allowed_values`。完整构造验证类型、默认值、范围；每字段完整 getter，返回不可变值。字段生命周期跟注册版本一致，不能引用某次执行的 handle。资源引用配置保存 node identifier + member semantic，不保存上一帧物理对象。

`ExtensionTypeMetadata` final字段：String `m_type_identifier/m_display_name`，long `m_implementation_revision`，int `m_interface_version/m_configuration_schema_version`，ExtensionThreadModel `m_thread_model`，Set<PassExecutionDomain> `m_supported_domains`，Set<String> `m_required_capabilities`，List<ConfigurationProperty> `m_configuration_properties`，boolean `m_supports_plan_specialization`。完整构造+逐字段getter；type/revision/schema必须与03注册key精确对应。元数据不能自行授予能力；真实设备能力仍由 Native 查询。

`ExtensionCatalog` 字段：owner Thread、Map<String,NavigableMap<Long,ExtensionTypeMetadata>>、maximumEntryCount。方法 `register(metadata)`（先校验全部再一次发布）、`get(typeIdentifier,implementationRevision)`（精确版本，缺失失败）、`snapshot()`（稳定排序、不可变）、`retire(typeIdentifier,implementationRevision)`（只影响新图）。Catalog 不拥有 helper 实例；03 Registry 拥有其执行租约，扩展管理操作在同一控制事务里注册/撤销两者，任一失败撤销本次尚未公开的新条目。未知 metadata 不能靠加载任意 className 修复。

## 3. 图文件格式与加载

新增 `TestData/GraphDocuments/DynamicDeferred.Version1.json`、`EmptyScene.Version1.json`、`InvalidCycle.Version1.json` 和 `TestData/Schemas/GraphDocument.Version1.schema.json`。schema version 首版为1；序列化对象包含 `schemaVersion`、`graphIdentifier`、`definitionRevision`、`passes`、`resourceNodes`、`preparationDependencies`、`orderConstraints`、`outputs`。64位标识与修订写十进制字符串，避免 Editor JavaScript Number 在2^53以上丢精度；数组长度、浮点值、枚举使用正常 JSON 值。所有保留字段默认拒绝，迁移器显式消费才可接受旧字段。

Pass 文档保存 `passIdentifier/name/executionDomain/helper{typeIdentifier,implementationRevision,configurationSchemaVersion,configuration}/resourceBindings`。ResourceNode 保存稳定 nodeIdentifier/name/providerPassIdentifier 及静态声明模板；**运行时动态 members、dirty位、当前history槽、Native token不写回图定义**。成员集合由 Prepare 形成。资源模板的用途、format、尺寸表达式必须能由已注册 helper 解释和验证，不把任意表达式当代码执行。

`GraphDocument` final字段 `int m_schema_version`、`Map<String,Object> m_root_values`、`byte[] m_canonical_digest`。构造递归冻结允许值（null/boolean/String/BigDecimal/List/Map）、检查深度/总节点/总字节；getter只暴露深不可变结构，digest clone。canonical编码按schema规定的对象键排序，数组顺序保留，数字规范化；用于变更检测，不能凭hash跳过结构验证。

`GraphDocumentReader` 字段 `AssetDocumentReader m_document_reader`、long m_maximum_document_byte_count、int m_maximum_document_node_count/m_maximum_document_depth；`read(byte[])->GraphDocument`使用12受限JSON读取器，拒绝重复键、非finite、超深度/长度，验证schemaVersion、所有ID字符串并精确parseLong。一次失败不修改当前运行图。`GraphDocumentWriter` 无可变共享字段，`write(GraphDocument)->byte[]`确定性UTF8，结尾单换行，稳定字段顺序；不会在保存时默默升级schema。

`GraphDocumentMigrator` 字段 `Map<Integer,UnaryOperator<GraphDocument>> m_migrations`，构造固定注册表；`migrate(document,targetVersion)`只能连续向前迁移，每步验证输出schema恰好+1并预算，保留原文档供撤销；首版1→1直接返回，其他路径显式不支持。不实现“try old/new parser直到成功”的歧义策略。

`GraphDefinitionLoader` 字段 catalog、helperRegistry、limits、GraphIdentityAllocator（借用）；`load(document)->GraphDefinition`顺序：文档验证→精确扩展版本/schema→纯数据configuration验证→解析ResourceNode和Pass节点→检查关系端点与唯一provider→构造01类型→结构校验。加载期不创建image、不运行shader、不读取Scene latest。对于文档资源模板里的自定义配置，factory在03 acquire阶段建立本执行helper。控制侧保存候选GraphDefinition，仅用于未来reserveExecutionIdentity/beginFrame，旧FrameExecution仍持旧定义；Loader不提供偷偷替换正在执行definition的接口。

图导出/导入测试：byte-exact稳定、ID超过2^53仍往返、未知schema/扩展revision拒绝、并行准备依赖与GPU顺序不混淆、dynamic members不泄漏进文件、失败仍保留旧图、原文件不被迁移器原地覆盖。

GraphDocument额外必需字段`uploadPassIdentifier`（十进制字符串，"0"表示无），与01 GraphDefinition构造最后参数对应。文档中的graph/pass/node identifier是持久文档key，不直接当当前运行身份；Loader通过GraphIdentityAllocator建立本次document key→runtime identity映射，同次载入所有引用使用同一表，重载按显式定义替换规则保留/发行身份，绝不把已释放外部long重新注册。动态ResourceNode初始化members为空；持久图文件不能携带ResourceHandle。静态外部资源配置仅保存semantic name，由FrameContext受控provider在Prepare解析为本执行handle；动态history/presentation leaf输出由RenderingDescriptionEditor.addOutputDeclaration补齐，definition中不伪造尚不存在的leaf。

## 4. 参数表达式：只计算数值

此通道落实 ADR-0005 的有限参数表达式，不允许逐draw用户脚本、文件I/O、反射、资源创建或shader执行。表达式在图/材质加载时编译，按帧/视图/材质实例批量求值，再写入已声明参数buffer；Drawer不反复解析字符串。

`ParameterValueType` = SCALAR、VECTOR_TWO、VECTOR_THREE、VECTOR_FOUR、MATRIX_FOUR_BY_FOUR、BOOLEAN；`ParameterExpressionKind` = CONSTANT、INPUT、ADD、SUBTRACT、MULTIPLY、DIVIDE、MINIMUM、MAXIMUM、CLAMP、SELECT。类型检查规定：算术同维或显式scalar broadcast；matrix仅matrix×matrix或matrix×vector4；bool仅select条件；除0或非finite结果产生受检错误，不传播NaN。首版无循环/递归调用/用户函数。

`ParameterExpression` final字段kind、valueType、List<ParameterExpression> operands、float[] constantValues（防御复制）、String inputName（仅INPUT）及sourcePath。完整工厂 `constant/input/unary/binary/select`只允许kind对应arity，构造防循环；逐字段getter。`ParameterInstruction` 字段 operation、valueType、destinationSlot、operandSlots(int[])、constantOffset、inputIndex；不可变、索引非负，编码不使用enum ordinal。`ParameterProgram` final fields List<instruction>、float[] constants、List<String> inputNames、int requiredFloatCount/resultSlot、valueType、sourceDigest；getter与clone规则同样严格。

`ParameterProgramLimits` final int m_maximum_node_count=4096、int m_maximum_depth=64、int m_maximum_instruction_count=8192、int m_maximum_scratch_float_count=65536，完整构造可降低但不得<=0。`ParameterProgramCompiler` final limits，方法 `compile(ParameterExpression)->ParameterProgram`：显式栈DFS三色环检测、类型/arity核对、常量折叠（仅无错误且finite）、拓扑分配连续scratch槽、生成不可变instruction，超预算失败。可做公共子表达式复用但必须结构相等；不在首版引入运行时任意bytecode。

`ParameterEvaluationContext` final Map<String,float[]> 输入值（构造复制，值长度和type匹配），`readInput(int inputIndex,float[] destination,int offset)`与program约定的input序对应；构造时绑定列表，热路径不查字符串。`ParameterProgramEvaluator` final program，**不持共享scratch**；`evaluate(context,float[] scratch,float[] result)`检验容量后按instructions连续循环，checked索引全部在加载验证，执行仍保留外部长度检查；失败不发布半写material参数，调用方使用候选upload block整块提交。每执行/线程独立scratch，禁止全局static缓冲。

测试对照直接数学求值、vector/matrix布局、过深/环/类型错、除零、溢出、复用scratch不泄漏上次结果；表达式变化导致material content revision变化，而不擅自改变逻辑handle generation。

## 5. Java 诊断与可复现输入

`RenderingDiagnosticKind` = PREPARATION、GRAPH_ANALYSIS、RESOURCE_REALIZATION、TASK_RECORDING、SUBMISSION、COMPLETION、RETIREMENT、CACHE、PRESENTATION、ASSET。`RenderingDiagnosticEvent` final字段 `long m_monotonic_time_nanoseconds`、kind、RenderingFailure nullable、ExecutionIdentity nullable、long pass/task/resourceBackingIdentifier（0表示无）、String operationName、Map<String,String> attributes。构造限属性数量和文本总bytes；禁止把整texture/base64/native地址写日志。字段只在事件生成时写，后台格式化读取，不持GPUlease。

`RenderingDiagnosticSink` 接口 `boolean offer(RenderingDiagnosticEvent)`、`long getDroppedEventCount()`；不阻塞热路径。`BoundedDiagnosticBuffer` 字段 capacity、ArrayDeque事件、ReentrantLock、long dropped；用于控制侧低频事件，`offer`用tryLock，拿不到锁或满则计丢失（LongAdder单独统计），不覆盖尚未消费事件；`drain(int maximumCount)`后台线程短锁移动到本地列表后格式化。Worker细粒度事件走Native私有buffer，不能每draw回调Java或锁全局sink。`close()`停止接受并按调用方选择drain，不能在close等待GPU。

`GraphInspectionSnapshot` final字段 `ExecutionIdentity m_execution_identity`、`long m_definition_revision`、`List<PassInspection> m_passes`、`List<ResourceInspection> m_resources`、`List<DependencyInspection> m_dependencies`、`List<SubmissionInspection> m_submissions`、`List<RetirementInspection> m_retirements`。构造深不可变，只复制必要标量/文本，**不持FrameResourceView/Material/Asset租约**；getExecutionIdentity/getDefinitionRevision/getPasses/getResources/getDependencies/getSubmissions/getRetirements只读。精确子项定义见第9节。dump不阻碍GPU资源退休；必须显示canonical leaf、slot generation、backing generation、范围和来源，不能只画节点名称。

`FrameTimingSnapshot` final identity、Map<String,Long> processorPhaseDurationsNanoseconds、Map<String,Long> graphicsProcessorRangeDurationsNanoseconds、boolean graphicsProcessorTimingsAvailable、String unavailableReason、long completionSequence；CPU用同一单调时钟差值，GPU只有query可用且对应提交完成才发布；不能CPU时间减GPU时间算“等待”。

`FrameInspectionWriter` final maximumOutputBytes；`writeInspection(snapshot,OutputStream)`、`writeTiming(snapshot,OutputStream)`稳定JSON、长度限制、输出过程中IOException可失败但不影响frame；上层先写临时文件再原子改名，失败删临时文件。`RenderingReplayManifest` final graphDocumentDigest、List<asset digest/identifier pairs>、sceneSnapshotFileName、capabilitySnapshot、randomSeed、interfaceVersions、compilerRevision。它是诊断回放输入，不保存driver指针；`validateAvailableInputs(AssetSource)`逐项内容digest精确匹配，缺资产明确报错，不能假装完全可复现。

## 6. Native 事件与真实GPU计时

`WorkerDiagnosticBuffer` 字段预分配固定vector<DiagnosticEvent>、writeIndex、droppedCount、workerIdentifier；单Worker写，任务录制结束发布已填长度，协调侧消费后重置；内层无文件I/O/字符串分配。`DiagnosticEvent`值字段 identity/pass/task、kind/errorCode、numericArgument0/1、operationCode、monotonicTime；operationCode由静态表解码。`DiagnosticRingBuffer`聚合发布完成批次，固定capacity；`tryPublish(span)`要么整批接受，要么明确丢失计数，不等后台日志。

`GraphicsProcessorTimingRange` 字段passIdentifier/taskIdentifier、beginQueryIndex/endQueryIndex、submissionToken、timestampValidBits；只记录当前querypool代际。`GraphicsProcessorTimingCollector`字段 VkDevice、deviceGeneration、timestampPeriod、queueTimestampValidBits、perFrameQueryPools、freeRanges、pendingRanges、capacity。`reserveRanges(framePlan)`先预算2*N并分配本帧slot；`recordBegin/recordEnd(commandBuffer,range)`调用正确stage的timestamp命令；`onSubmitted(range,token)`只有实际submit成功才记；`collectCompleted(completionTracker)`完成且query available后读，处理有效bit回绕：delta=(end-begin)&mask，double乘period再checked转ns。querypool reset必须早于本次写且晚于旧使用完成；提交失败的未执行range归还，部分提交按token保留。

`FrameTimingAccumulator` fields executionIdentity、expectedRangeCount、received ranges、availability reason；`addCompletedRange`去重，`snapshotIfComplete`只在全体已完成或明确缺失后发布完整状态；不无限等某个从未提交的query。GPU_FRAME_METRICS=OFF时这些driver调用整体不编入，API返回availability=false及明确原因，不能伪造0ms。

## 7. Editor 各文件、字段与方法

| 新文件（`Editor/src/`下） | 成员、方法和生命周期 |
| --- | --- |
| `Shared/GraphDocument.ts` | GraphDocument类持readonly `m_schema_version/m_root_values/m_digest`；`fromJson/serialize/cloneWithChange`深校验与不可变；JSON桥接显式转换external keys |
| `Shared/ExtensionMetadata.ts` | 对应Java catalog的只读值类；`fromJson`校验revision用string，`getProperties`返回readonly array |
| `Shared/EditorBridge.ts` | 接口 `openGraph/saveGraph/loadCatalog/openInspection`，均返回Promise的结构化结果；无通用executeShell或arbitrary filesystem接口 |
| `Main/EditorApplication.ts` | BrowserWindow nullable、DocumentFileService、isClosing；`start/createWindow/registerHandlers/close`在Electron主线程；单实例窗口关闭销毁监听；不承载渲染器GPU runtime |
| `Main/DocumentFileService.ts` | 当前文件路径nullable、lastSavedDigest、maximumFileBytes；`openGraph`系统选择器后受限读；`saveGraph(document,selectedPath)`验证→同目录临时文件→flush→rename；`readCatalog/readInspection`受限JSON，无执行内容 |
| `Main/Main.ts` | 创建唯一application，监听ready/window-all-closed/before-quit；错误显示可理解结果，不能静默丢保存 |
| `Main/Preload.ts` | contextBridge暴露4项白名单IPC，逐项验证入参/响应；不暴露ipcRenderer本体 |
| `Renderer/EditorStore.ts` | document、selectedNodeIdentifier、undoStack、redoStack、isDirty、inspectionSnapshot；`load/dispatch/undo/redo/select/markSaved`唯一状态写入口，保存版本改变后旧响应不能清新dirty |
| `Renderer/EditorCommand.ts` | 不可变before/after文档、label、affectedIdentifier集合；`apply/revert`返回文档；连续拖动一次交互合为一个command |
| `Renderer/GraphCanvas.ts` | HTMLCanvasElement、store借用、viewport、dragState、animationFrameId；`attach/render/hitTest/handlePointerDown/Move/Up/detach`；detach注销所有监听与cancelAnimationFrame |
| `Renderer/GraphLayout.ts` | 无长期状态，`layout(document)->ReadonlyMap<identifier,NodeRectangle>`拓扑分层，环显示诊断不无限递归；node尺寸按文本实际bounds，资源节点与pass不同形状 |
| `Renderer/NodeRectangle.ts` | readonly m_x/m_y/m_width/m_height；完整构造finite且size>=0；`contains/translate`返回布尔/新值 |
| `Renderer/PropertyPanel.ts` | rootElement/store/catalog；`renderSelection/validateValue/commitValue/dispose`；按schema生成控件，候选输入先验证再command；textContent渲染外部字符串 |
| `Renderer/ResourceAccessPanel.ts` | selectedPass、inspection借用；`render`显示读/写/范围/动态members，定义模式只编辑合法模板，inspection模式只读；不允许把physical index当长期引用保存 |
| `Renderer/DiagnosticsPanel.ts` | bounded event list/filter；`setSnapshot/setFilter/render/dispose`；错误可定位pass/resource，展示被裁剪原因、依赖来源、retirement blocker |
| `Renderer/InspectorDocument.ts` | 从Core dump转换的深不可变DTO；`parse`严格版本/limits，未知字段显示unsupported而不是执行HTML |
| `Renderer/Main.ts` | 初始化bridge/store/components；订阅store后统一render；页面unload按逆序dispose |
| `Renderer/Styles.css` | CSS变量定义颜色/字号/间距；键盘焦点清晰，错误不只靠颜色；大图zoom不缩小属性文本 |

所有表中省略的private字段名按完整语义前缀 `m_`逐项实现；此处每列已有字段集合，禁止临时加全局可变状态。函数形参使用完整词，局部变量可简短。功能采用原生DOM/Canvas，首版不引入React状态体系和图编辑依赖，减少第二套模型；新增需求再评估库，不先安装未使用依赖。

Electron窗口设置 `contextIsolation:true,nodeIntegration:false,sandbox:true`，只加载打包页面或开发期明确localhost地址；拦截意外navigation/new-window。IPC sender必须是该应用窗口且路径操作经过主进程选择器。此处是正常应用边界设计，不引入用户每次编辑图的额外批准步骤。

## 8. Editor 测试和验收

Vitest测试放 `Editor/src/**/Tests/*.test.ts`；GraphDocument往返/大ID/schema、EditorStore撤销重做与异步保存竞态、GraphLayout环和大图、属性输入边界、inspection拒绝物理pointer执行、FileService原子替换失败保留原文件。文件服务使用真实临时目录，纯状态测试无Electron进程；IPC白名单测试注入fake bridge。

集成测试脚本 `Editor/scripts/VerifyPackagedApplication.mjs`启动打包产物的检查模式：读取合法graph→修改配置→保存新文件→重新读→与Core GraphDocumentReader对照；失败返回非0，不要求人工在CI点击。可见验收记录图加载、资源集合展开、依赖解释、撤销/重做、save-as和关闭未保存提示；检查模式退出前必须关闭窗口和文件handle。

Editor交付门：`npm ci`锁定依赖，typecheck/test/coverage/build/package均执行；Core写→Editor读写→Core载入黄金往返；Editor不能改变图compiler的真实依赖结论，图形连线只是编辑输入。没有实现远程runtime连接时明确只支持离线inspection文件，不做永远显示“已连接”的占位UI。

明确测试文件：`Editor/src/Shared/Tests/GraphDocument.test.ts`、`ExtensionMetadata.test.ts`，`Editor/src/Renderer/Tests/EditorStore.test.ts`、`GraphLayout.test.ts`、`PropertyPanel.test.ts`、`InspectorDocument.test.ts`，`Editor/src/Main/Tests/DocumentFileService.test.ts`、`EditorBridge.test.ts`。前述每一目录后的同组文件使用相同完整目录；各职责分别为schema/大ID、catalog版本、undo/save竞态、layout/环、字段校验、dump隔离、原子文件替换、IPC白名单。测试与生产代码分目录，打包排除Tests，禁止只因检查器glob匹配0文件就通过。

## 9. Inspection值类型逐项定义

以下每类独立新增于Core `Rendering/Diagnostics/`同名.java文件；全字段private final，构造逐项接收同序完整camelCase参数、检查域并复制集合，公开每字段完整get/is访问器和value equality。只持Foundation值/字符串/枚举/数值，不持运行时manager、material snapshot或lease；所有字段从执行检查点一次复制，任意线程只读，普通GC释放。

| 类型 | 全部字段、约束和数据来源 |
| --- | --- |
| PassInspection | long m_pass_identifier>0；String m_name/m_helper_type_identifier；long m_helper_implementation_revision>0；PassExecutionDomain m_execution_domain；List<Long> m_scope_identifiers；boolean m_is_culled；String m_culling_reason（未裁剪为空）；long m_preparation_duration_nanoseconds>=0。由Prepared/PlannedPass复制，不存helper对象 |
| ResourceInspection | ResourceHandle m_resource_handle；ResourceRange m_range；String m_provider_name；long m_description_revision/m_content_version；long m_backing_identifier/m_backing_generation（尚未realize用0）；AccessMode m_access_mode；List<Long> m_pass_identifiers；String m_change_reason。只有read-only值，canonical handle与实际选定版本一起记录 |
| DependencyInspection | long m_source_pass_identifier/m_destination_pass_identifier；ResourceHandle m_resource_handle（纯显式order可空）；ResourceRange m_range（与handle同时可空）；String m_dependency_kind（RAW/WAR/WAW/EXPLICIT/PREPARATION）；String m_reason。CPU与GPU关系种类明确，不能一律画为barrier |
| SubmissionInspection | long m_receipt_sequence/m_batch_identifier>0；CompletionToken m_completion_token；List<Long> m_task_identifiers；boolean m_is_completed；String m_submission_result。复制真实receipt与采样时完成状态，isCompleted=false不等于submit失败 |
| RetirementInspection | ResourceHandle m_resource_handle；long m_backing_identifier/m_backing_generation；int m_recording_lease_count/m_retention_count>=0；List<CompletionToken> m_pending_completions；String m_blocking_reason。允许resource已逻辑卸载但旧backing仍在途 |

例如 `ResourceInspection.getBackingGeneration()`仅返回复制数字，不调用Native；`DependencyInspection.getRange()`返回可空不可变范围，writer输出JSON null；构造若只提供handle而无range拒绝。每个值类的getter生命期是该inspection snapshot存活期间，关闭原execution后仍可读，因没有借用指针。

FrameInspectionWriter序列化这些明确DTO，Editor InspectorDocument逐项映射至readonly对象，64位ID全部十进制string。PropertyPanel不得将inspection对象误作为可保存GraphDocument资源模板。测试关闭runtime后仍可读dump、强制GC不影响GPU、dump超budget截断为明确错误（不可输出半份合法JSON冒充成功）。
