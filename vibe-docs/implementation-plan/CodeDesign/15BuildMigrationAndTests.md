# 工作计划—代码设计：构建、命名迁移、测试设施和交付

> 本章指定配套代码/脚本的实现工作。当前环境及现有源码以 [CurrentCode](../Inventory/CurrentCode.md) 为事实依据；测试执行顺序见 [ValidationPlan](../Execution/ValidationPlan.md)。本轮不声称已经运行这些未来测试。

## 1. 先做独立的命名迁移

保持 Java25、Gradle9.6.1、C++23、CMake4.4。迁移不是Java版本升级。先完成全量源码标识符迁移并跑旧行为回归，再加入动态图功能，避免无法分辨字节变化来自改名还是功能。

逐文件源→目标映射见CurrentCode。Java包从 `barrieww.core.*` 转 `BarriEww.Core.*`，Mod同理；Native `barrieww` namespace转 `BarriEww`，子命名空间按完整PascalCase。旧 `Op`扩为`Operation`，自有`Ffm`扩为`ForeignFunction`，`Gpu`扩为`GraphicsProcessor`或按明确类型职责取完整名称；**已发布C符号、wire常量、第三方类型和Gradle property保持外部拼写**。Native既有路径`Vulkan*`为产品/外部API名称，不能把Vulkan拆词。统一资源经理使用07权威类型`GraphicsResourceManager`，禁止迁移时创造第二套经理。

大小写路径迁移用两步rename：原路径→唯一临时路径→目标路径，git diff --summary必须显示目标大小写。仅编辑package声明而不移动文件不完成迁移。旧Java 17个Core record与3个Mod record改显式final类：每component→private final m_字段；保留旧调用行为时显式完整getter，更新全部调用点；equals/hashCode/toString按原值语义写，数组是否深比较以现有协议契约确定，不能机械生成改变行为。

所有成员（含static常量、native static data member）用`m_small_snake`；实例方法/静态方法/形参完整camelCase；模块/namespace自由全局值使用`g_small_snake`；枚举值保持清晰UPPER_SNAKE（枚举项不是普通字段），注入宏/外部symbol例外必须列在工具白名单。非局部变量和类型禁自造缩写。类型参数同样完整词，如`ValueType`，不新写`T/K/V`。外部方法override名字按语言API，文档说明而不强行改名。

修改构建入口：`Core/build.gradle.kts` mainClass/test filters/source sets，`Mod/build.gradle.kts`入口/打包，`Mod/src/main/resources/fabric.mod.json`与mixin JSON完整类名，所有反射`Class.forName`/method lookup测试、JNI/FFM查找字符串（仅Java类字符串改，C symbol不改）、Native namespace/include guards/include路径。不能全仓替换barrieww字符串，否则mod id、系统属性、library名和打包路径会破坏兼容。

新检查脚本放 `Core/scripts/VerifyNaming.py` 和 `Native/scripts/VerifyNaming.py`；跨模块总入口仍用build.sh/bat。每脚本函数 `collectSourceFiles(rootPath)`, `readAllowedExternalNames(configurationPath)`, `inspectDeclarations(sourcePath)`, `reportViolations(violations)->int`；脚本只读，结果含文件行与标识符。Java分析优先利用JDK compiler Tree API对应生产parser测试，Python脚本仅组织调用；C++可使用Clang AST导出覆盖实际编译分支；不以正则把注释/字符串当声明。新增检查器Java类 `Core/src/namingCheck/java/BarriEww/Core/Tools/NamingConventionVerifier.java`，成员sourceRoots/allowlist/diagnostics；`main/verify/visitClass/visitMethod/visitVariable`分辨局部/成员/形参，构造器名与类名一致。脚本依赖缺失明确报错，不能通过空结果。

迁移验收：Core test/nativeIntegrationTest/demoTest、Mod test/remapJar、Native Vulkan ON/OFF与录制ON/OFF、7份旧golden byte-exact、7个旧C symbol真实lookup、Fabric/mixin目标可加载。新增命名检查覆盖main/test/demo/namingCheck；测试类也不能留旧包。迁移后CurrentCode更新为已完成映射，保留旧名称兼容说明。

## 2. Gradle与依赖

Core增加source sets：保留main/test/demo/demoTest；新增`renderingIntegrationTest`（实际Java→Native动态图执行）、`namingCheck`（静态规范），不在main依赖测试框架。新integration复用test runtime但tag独立；普通test排除nativeIntegration/renderingIntegration，显式integration缺library或symbol应失败。

Core新增任务：`verifyRenderingGoldenFiles`（生成到临时目录后比对committed fixtures，禁止测试静默overwrite）、`verifyShaderArtifacts`（源码/include/options/compiler digest对照manifest）、`verifyNaming`、`renderingIntegrationTest`。`check`依赖纯单元/命名/格式；有Native配置的CI另显式运行integration，并合并JaCoCo；不能让普通check静默假装执行了GPU。Jacoco沿用90%要求，不用排除整个Rendering包提高覆盖率。

固定JSON依赖见12，Gradle开启dependency locking及verification metadata；新增`Core/gradle/verification-metadata.xml`、`Core/gradle.lockfile`（如已有就增量更新）。依赖由官方仓库解析，精确版本、sha验证；不要修改现有版本解决无关问题。Mod依赖Core构建产物使用现有property，打包必须包含新Core类，不能系统classpath偶然找到开发目录。

Java25 `Arena`/`MemorySegment`/`Linker`使用正式API，运行入口传现有必要native-access选项；不使用`--enable-preview`掩盖错误。未来ClassFile API来自JDK25，无需ASM额外jar。Arena生命周期和native方法预解析按09，Gradle测试覆盖库关闭顺序而非用`Arena.global()`规避释放。

## 3. Native CMake与新增target

修改 `Native/CMakeLists.txt` 显式注册每个新增.cpp：Foundation/GraphWireDecoder/Resources/Bindings/Execution/Interoperability/Diagnostics/Optimization/RayTracing；public头路径安装/export规则同步。`BARRIEWW_BACKEND_VULKAN=OFF`只编入backend-neutral验证/模型，不能因头文件直接include Vulkan类型导致关闭变体仍依赖Vulkan SDK。

新增target：`BarriEwwRenderingRuntimeTests`（mock driver + 调度/owner/receipt）、`BarriEwwRenderingVulkanTests`（真实headless动态图）、`BarriEwwShaderAssetCompiler`（离线反射/资源manifest工具）、`BarriEwwRenderingCapabilityProbe`（能力门禁）。前两测试在`Native/tests/CMakeLists.txt`登记Catch2 discovery，后两在`Native/tools/CMakeLists.txt`显式注册；不创建仓库根CMake。

SPIRV-Reflect按12的commit通过FetchContent或受校验源码archive锁定，只链接需要反射的runtime/tool targets，记录license；不能取浮动main。glslc编译器由Vulkan SDK工具链提供，manifest记录`--version`完整输出+binary digest+target-env+全部defines/include摘要；不同机器只靠工具版本字符串仍可能不一致，CI重编并检查内容。Shader task显式depends源/include；生成文件进入build目录，committed测试fixture通过独立更新命令产生，测试不自行改仓库。

不要新增未登记宏。若要编译裁剪RT/特殊缓存，先在BuildSystem/ProposedExtensions登记新选项；本计划首版沿用现有开关，通过运行时能力禁用未实现路径。`THREADED_RECORDING=OFF`复用同TaskBatch/receipt/lease算法在一个线程执行，不能退回另一套不同生命周期的旧录制器。

Native测试adapter新增 `Native/tests/Rendering/RecordingDriverFake.hpp/.cpp`、`SubmissionDriverFake.hpp/.cpp`、`ResourceDeviceFake.hpp/.cpp`。每fake有调用记录vector、failAtCallIndex、controlledCompletion集合、ownerThread记录；方法严格实现生产driver接口并验证合法状态。`failAtCallIndex`从0开始精确注入一次故障，不能在每个调用都无条件失败而错过rollback顺序。fake中有“提交已接受但present失败”的独立结果及device-lost标志。

## 4. macOS及跨平台产物

修改Core demo native classifier解析：操作系统×架构明确匹配；macOS arm64选`natives-macos-arm64`，x86_64选`natives-macos`；Linux/Windows同样不把arm64默认为x64。未知组合报不支持而非加载错误架构库。

修改根build.sh函数/分支：统一`detectOperatingSystem`, `detectArchitecture`, `resolveNativeLibraryPath`（脚本函数完整语义；具体shell既有函数名若风格不同一次迁移），Darwin `.dylib`、Linux `.so`、Windows `.dll`，路径允许空格，不用字符串拼接eval。build.bat提供同CLI语义，Windows不能接受macOS路径分支当成功。Native build dir按backend/threaded/config/architecture分开，避免复用错误CMakeCache。

修改实际 `Mod/src/main/java/BarriEww/Mod/NativeLibraryExtractor.java` 的平台/架构识别与native库资源路径映射（源路径及迁移见CurrentCode），支持 `macos/aarch64` 和 `macos/x86_64` 条目，jar内manifest保存platform/architecture/library digest/ABI revision。解包到带digest的缓存路径，原子写与并发去重，校验架构和checksum再load；旧Windows/Linux资源路径兼容。库仍借用Minecraft提供的Vulkan设备，不偷偷创建第二设备来绕过宿主能力。

Mac Vulkan能力来自当前宿主后端/MoltenVK实际开启能力，不能以机器是Apple Silicon就宣称支持全部BDA/descriptor indexing/RT。对不支持的路径：基础值/图/registry/协议/mock测试完整运行；对应GPU profile明确不可用；独立Vulkan demo可在设备满足时验收；Minecraft世界替换只有宿主Vulkan后端可用且共享queue合同成立才开启。Metal后端仍未设计完成，不把这里的平台打包任务写成Metal实现。

环境验证脚本 `Core/scripts/VerifyRenderingEnvironment.py`：`inspectJavaVersion/inspectNativeLibrary/inspectPlatform/inspectCapabilities/writeReport`返回结构化JSON和非0错误；路径存在与symbol/设备能力分别列出。脚本不自动修改用户默认JAVA_HOME，不下载未经锁定来源的库，不把未运行项显示pass。文档提供对应JDK25/CMake/SDK/loader设置，变量采用项目专用名字，不覆写系统HOME。

## 5. Editor构建具体化

根据2026-11-06官方npm registry读取的元数据，计划精确pin：TypeScript7.0.2、Vite8.3.6、Vitest5.1.0、`@vitest/coverage-v8`5.1.0、Electron45.2.3、electron-builder26.18.0。Node构建基线精确为26.13.0、随附npm11.20.0，写入`Editor/.node-version`和CI并生成package-lock；版本来自[Node官方发行目录](https://nodejs.org/dist/v26.13.0/)，不允许`latest`写入package。官方来源：[TypeScript registry](https://registry.npmjs.org/typescript/7.0.2)、[Vite](https://registry.npmjs.org/vite/8.3.6)、[Vitest](https://registry.npmjs.org/vitest/5.1.0)、[Electron](https://registry.npmjs.org/electron/45.2.3)、[electron-builder](https://registry.npmjs.org/electron-builder/26.18.0)。精确版本存在不等于兼容已测试，E01任务需执行最小打包验证后冻结lockfile。

package scripts：`typecheck: tsc --noEmit`检查renderer/shared，main单独tsconfig；`test: vitest run`、`coverage: vitest run --coverage`、`build: tsc -p tsconfig.Main.json && vite build`、`package: npm run build && electron-builder`、`verify:package: node scripts/VerifyPackagedApplication.mjs`。配置严格模式、noUncheckedIndexedAccess/exactOptionalPropertyTypes；source maps保留开发，正式包不暴露绝对开发路径。renderer Vite build只打包browser代码，main/preload编译到独立目录；Electron package main指向Main产物，不能加载TypeScript源。

electron-builder分别生成测试平台产物，签名/发布凭据不属于本轮代码工作的自动发布授权；本计划只构建本地产物和CI artifacts。Editor的npm ci有lockfile后才能启用CI required，删除当前“没有package就跳过”的永久成功分支。

## 6. 测试设施与文件职责

| 新测试工具文件 | 类型/字段/函数与职责 |
| --- | --- |
| `Core/src/test/java/BarriEww/Core/Rendering/TestSupport/DeterministicSceneFactory.java` | seed、nextObjectIdentifier、nextLightIdentifier；`createEmpty/createOverlappingObjects/createChangingLights/createCameraCut`产生可重放snapshot；每次取得独立AssetSnapshot |
| 同目录`LogicalDeviceFixture.java` | registry、limits、capabilities、close ledger；`createImage/createBuffer/createMaterial/close`纯逻辑，无driver；close校验所有lease退出 |
| 同目录`ControlledFrameRuntimeGateway.java` | submitted batches、completion states、failure schedule；实现03gateway；`advanceRecording/acceptSubmission/completeSubmission/injectFailure`使每个状态转移可测，不使用wallclock sleep |
| 同目录`ResourceLifetimeOracle.java` | handle→版本→CPU引用/GPUtoken的独立朴素模型；`retain/submit/complete/release/assertEquivalent`；不能直接调用生产retirement算法构造期望值 |
| 同目录`GraphDependencyOracle.java` | 小规模按每个byte/texel子区间枚举读写的参考算法；`calculateDependencies/assertNoMissingEdges`，仅小输入供随机测试；真实compiler用分区算法，两者不能复制同代码 |
| `Core/src/renderingIntegrationTest/java/BarriEww/Core/Rendering/DynamicFrameIntegrationTests.java` | 临时Native库绑定、seed、readback；真实realize/enqueue/submit/poll；finally按完成/设备丢失合同关停 |
| 同目录`RenderingFailureIntegrationTests.java` | 跨FFM失败上下文、复制输入寿命、token去重、取消/部分提交；Native测试注入接口只测试构建导出，不污染正式ABI |
| `Native/tests/Rendering/RequiredCapabilities.cpp` | 命令行profile读取、probe校验；required profile不满足直接FAIL；local optional profile才允许SKIP |
| `Native/tools/RenderingCapabilityProbe.cpp` | `main/parseArguments/queryCapabilities/writeJson`；实际创建设备启用features后报告，不只查询physical支持位；不会创建presentation窗口 |
| `Core/src/demo/java/BarriEww/Core/Demo/DynamicWorldDemo.java` | graph/asset/scene/runtime持有者；`initialize/renderFrame/resize/close`展示多光源增减、多个材质、TAA、hotreload；按正确关闭顺序 |
| `TestData/Rendering/ScenarioManifest.Version1.json` | 每scenario固定seed/extent/frameCount/能力profile/预期资源上限/像素校验；不把当前随机输出自动当golden |

以上新增方法的失败必须让测试失败，不捕获后print并继续绿灯。图oracle验证多余边可以允许保守同步，但无边的正确性必须证明；资源oracle包含未提交保留，不能只按已提交fence判断。

## 7. CI具体改动

修改`.github/workflows/ci.yml`：保留现有矩阵；增加命名/schema/golden验证job；Linux Vulkan job先运行capability probe生成artifact，profile所需feature缺失立即fail；Catch2 GPU测试用required profile，解析JUnit/XML检查所需case没有skip且执行数>0。Windows backend-neutral仍不能代替真实GPU覆盖。Core动态图integration选择同一已构建Native库绝对路径，避免从旧用户缓存加载。

增加单独可选硬件runner job供RT/descriptor indexing/多queue真实验收，明确required-before-enable；环境不存在时相应feature保持disabled/unaccepted，不把整PR的CPU工作堵死，也不标功能已验收。macOS CPU/native/mock与打包job可在hosted runner执行，GPU/Minecraft host能力另记报告。

覆盖率：Java按新包路径更新过滤，Native coverage必须命中错误/取消/退休分支；Editor达到既有规范阈值。不得通过改为无意义getter测试掩盖state-machine缺分支。Sanitizer设置独立Native debug job，Address/Undefined与Thread分开（工具组合限制），重点queue/lease/snapshot同步。

产物：每失败测试保存graph dump、replaymanifest、capability snapshot、Native validation messages、receipt ledger、机器/工具版本；正常CI只保存摘要与限量失败dump，避免每帧庞大日志。日志不能包含资产完整二进制。每个任务的验收记录包括命令、构建variant、实际执行/skip数和结果路径。

## 8. 迁移/回退与最终清理

功能分支按任务卡切小步；旧Version1清色路径在新链验收前保留。新图失败可在**尚未接管的帧边界**选择声明的旧清色/宿主路径，不能已acquire/部分submit后直接返回让宿主重复submit。切换在03/10的状态机完成，取消状态要等已接受工作回收。

每阶段删除无用adapter/stub/旧死路径有独立清单与回归；旧public ABI即使内部通过新经理适配也保持export与字节布局，是否正式移除另有版本决策。测试golden只追加新schema，旧文件不批量重生成。更新README、arch实现状态、spec/proposal候选→accepted状态、当前源码清单；功能实现与文档应同任务提交。

最终交付：Core/Native真实动态图闭环、Mod host边界、完整资产/材质/history、参考渲染场景、Editor和明确可选优化均有各自任务与门禁。不能因“第一帧画出一个三角形”关闭整个工作计划，也不能把RT不支持的平台判成整个CPU架构不可用。
