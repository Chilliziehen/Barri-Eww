# 工作计划—代码设计：Shader、参数布局与资产输入格式

> 本章补齐“有材质系统但是无法产生实际图像”的落地缺口。资产生命周期与选择算法归05，descriptor/Pipeline归07，命令支持归08/09；这里定义具体数据格式、解码器、Shader输入输出与可观测结果。不修改旧BECS枚举或黄金文件含义。

## 1. 生产文件与测试资产目录

| 路径 | 新增内容 |
| --- | --- |
| `Core/src/main/java/BarriEww/Core/Rendering/Assets/DirectoryAssetSource.java` | 有根目录、大小/路径限制的AssetSource实现 |
| 同目录 `TextureAssetDecoder.java` | 定长raw纹理及PNG导入后的中立内容 |
| 同目录 `MeshAssetDecoder.java` | 受检网格格式，不把任意宿主指针存入资产 |
| 同目录 `ShaderAssetDecoder.java` | 已编译程序/反射清单/schema的完整验证 |
| 同目录 `MaterialAssetDecoder.java` | 材质JSON到RenderMaterial及依赖 |
| 同目录 `AssetDocumentReader.java` | 有限深度、重复键拒绝、数值精度可控的JSON读入口 |
| 同目录 `ShaderReflectionValidator.java` | 程序反射结果与声明manifest比对 |
| 同目录 `ShaderParameterLayoutWriter.java` | 确定布局的buffer填充，不按Java对象内存布局copy |
| `Core/src/main/java/BarriEww/Core/Rendering/Scene/ToneMappingPassHelper.java` | 线性HDR到呈现输出的显式Pass |
| 同目录 `ToneMappingDrawer.java`、`ToneMappingDrawerConfiguration.java` | 全屏调色及已冻结颜色契约 |
| `Native/shaders/Rendering/ObjectVertex.vert` | 当前/前次对象与摄像机变换、法线/UV/motion |
| 同目录 `ShadowDepth.vert`、`ShadowAlpha.frag` | shadow caster与alpha cut |
| 同目录 `GeometryBuffer.frag` | 标准MRT输出 |
| 同目录 `FullscreenTriangle.vert` | 无顶点资源的全屏三角形 |
| 同目录 `DeferredLighting.frag` | 灯/阴影/GBuffer读取与线性HDR输出 |
| 同目录 `TemporalAntiAliasing.comp`、`HistoryInitialize.comp` | 有效历史/初始历史两种完整用途 |
| 同目录 `ForwardTransparency.frag` | 显式混合语义的forward透明 |
| 同目录 `ToneMapping.frag` | 线性HDR→显示编码UNORM |
| 同目录 `PresentationComposite.frag` | 当前宿主GUI与世界输出的固定合成尾段 |
| 同目录 `RenderingBindings.glsl` | 固定参数布局/语义约定；是include资产依赖 |
| `TestData/Rendering/` | 图配置、材质/纹理/mesh输入与确定性expected readback |

编译产物放Native各build目录，不用手工覆盖现有 `TestData/Shaders/*.spv`。新的golden可以提交到 `TestData/Rendering/CompiledShaders/`，但必须同时存compiler版本、选项、源hash和产物hash，并在CI重编比对。运行时Native Worker只消费已验证程序，不spawn编译器。

## 2. AssetSource 与 JSON 边界

### 2.1 DirectoryAssetSource

实现05的 `AssetSource`。字段final `Path m_root_directory`（canonical真实路径，构造验证目录）、`long m_maximum_source_byte_count`（>0）、`int m_read_chunk_byte_count`（默认65536）。不拥有AssetManager，不缓存可变资产字节。

方法 `byte[] read(AssetIdentifier assetIdentifier,CancellationToken cancellationToken) throws IOException`：将identifier的仓内path解析到root；拒绝绝对路径、`..`穿越、symlink逃逸；打开后校验实际可读大小，分块检查取消，增长受maximum限制；返回自有数组，关闭stream不论成功失败。IO路径只在加载线程执行。不能只在打开前stat后假设文件未增长；超限即失败，不能读取一半当完整内容。

`Path resolveSourcePath(AssetIdentifier)`私有，单一规范化入口；错误包含资产ID但不泄漏无关系统路径。构造后不关闭root本身；每次调用只拥有流。测试符号链接、并发文件增长、取消、空内容、精确上限、case-sensitive资产ID在macOS保持一致策略（包内ID按规范化原始大小写严格匹配，文件系统宽松不代表ID可混用）。

### 2.2 AssetDocumentReader

字段final `int m_maximum_depth`、`int m_maximum_member_count`、`int m_maximum_string_length`，构造>0；不自己保存当前文档状态。采用项目选定JSON库时在Core的Gradle锁定版本、checksum与依赖验证；不能把引擎的严格schema校验交给库默认“未知键忽略”。为避免增加库的不确定行为，公共包装返回自己的 `AssetDocument` 值树。

新增 `Assets/AssetDocument.java`：final `Map<String,Object> m_members` 不允许任意Java对象，白名单为String/Boolean/BigDecimal/不可变List/AssetDocument/null；构造深复制并验证，`requireString/requireBoolean/requireInteger/requireObject/requireArray`每个接收完整键名，缺失/类型错误带JSON路径；`requireOnlyKeys(Set<String>)`拒绝未知字段，schema扩展必须升版或显式extension块。类型化解码后文档可释放，无GPU寿命。

Reader方法 `AssetDocument read(byte[] sourceBytes)`：UTF-8严格解码，拒绝BOM以外非法序列（若接受BOM只在开头剥离），拒绝重复键、NaN/Infinity、尾随数据；整数先BigDecimal检查exact范围再cast。`validateDepthAndCount`用显式栈，有界计数，不能递归到stack overflow。包装库若无法提供重复键事件/精确数字，不能使用该默认配置。

**固定依赖选择**：使用 `com.fasterxml.jackson.core:jackson-core:2.22.4` 的streaming reader，版本已根据Maven Central元数据核对；JAR SHA-256为 `2d30c375cddea9657a1e1ef97547a2694b663b355facb4de53a097782b312d1a`。在Core Gradle添加精确版本、依赖锁与verification metadata。JsonFactory开启STRICT_DUPLICATE_DETECTION与StreamReadConstraints；数值通过BigDecimal并做exact范围校验。只依赖core，不启用任意多态对象反序列化。来源：[Maven Central制品](https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/jackson-core/2.22.4/)。

## 3. 资产容器和解码规则

Source只返回一个byte[]；外部依赖不能在Decoder里偷偷按相对路径读取。选择**单文件容器**：一个受检小头、UTF-8 manifest和blob区间。计划名称 `RenderingAssetContainer`，不复用BECS magic。

固定小端容器头64 bytes：magic4=`BRAS`，version u16=1，headerSize u16=64，totalSize u64，manifestOffset u64，manifestSize u64，blobDirectoryOffset u64，blobCount u32，assetType u32，contentDigestPrefix u64（仅诊断快速比较，不代替完整SHA-256），reserved u64=0。目录每entry32 bytes：identifier u64、offset u64、byteSize u64、alignment u32、flags u32。全部offset相对本容器，8byte对齐，required区间互不重叠；identifier在本容器唯一。

新增 `Assets/RenderingAssetContainerReader.java`：final limits，`read(byte[]) -> RenderingAssetContainer`校验size、magic、version、reserved、offset/range/重叠，返回持有自有immutable bytes的container；`getBlob(long blobIdentifier)`返回只读拷贝或持owner的只读segment，不能返回指向已结束Arena的view。新增 `RenderingAssetContainer.java`字段 m_manifest/m_blobs/m_content_digest（完整32bytes）及construct/getManifest/getBlob/getContentDigest；`AssetBlob.java`字段 m_identifier/m_bytes/m_alignment及getter；值对象克隆bytes。容器reader内部getter使用checked arithmetic。

manifest只引用本容器blob ID和独立AssetIdentifier。纹理/Shader blob内联在本资产container，Material/mesh引用的其他资产由getDependencies列出，让AssetManager统一加载/热更；没有decoder自由IO。

### 3.1 TextureAssetDecoder

字段final AssetDocumentReader/containerReader/maximumDimension/maximumDecodedByteCount；`decode`验证assetType=TEXTURE、schemaVersion=1、format/extent/mips/layers/colorEncoding；逐blob验证expectedBlockByteCount。初版只支持非压缩2D单layer，不支持的格式明确拒绝，不把压缩字节当RGBA。

纹理manifest字段：`schemaVersion`、`kind:"Texture"`、`width/height`、`format`、`colorEncoding:"Linear"|"DisplayEncoded"|"Data"`、`alphaMode:"Straight"|"Premultiplied"|"Opaque"`、`mipLevels:[{level,blobIdentifier,rowPitchBytes}]`。每级extent=max(1,base>>level)，level从0连续，完整长度checked；mip不存在不得采样未初始化级。

TextureAssetContent最终描述用已支持的中立格式：基色可R8G8B8A8_UNORM并在Shader显式decode，normal/data绝不gamma变换。生产PNG导入作为离线工具 `Core/src/demo/java/BarriEww/Core/Tools/TextureImportTool.java`（构造root/reader、`main(String[])`解析参数，`importTexture(Path,Path,TextureImportOptions)`）；使用JDK ImageIO且明确sRGB/alpha转换，将结果封装raw容器。不要在每帧ImageIO解码。`TextureImportOptions.java`字段colorEncoding/alphaMode/generateMips以及完整构造getters，mip滤波必须在线性域处理颜色、normal重新归一化、alpha策略声明。

### 3.2 MeshAssetDecoder

manifest字段schemaVersion/kind=Mesh、vertexBlob、indexBlob、vertexCount/indexCount、vertexStrideBytes=48、materialSlots、parts。基线顶点48 bytes：position float3@0，normal float3@12，textureCoordinate float2@24，tangent float4@32。index是u32小端，索引<vertexCount，indexCount%3=0；每part firstIndex/indexCount/materialSlot检查包含和重叠策略（允许显式共享索引，不能越界）。

`MeshAssetDecoder`字段reader/limits；`decode`解析、验证数值finite、索引、stride和材质引用；layout identifier固定为通用48byte schema版本1，bounds从所有有效position求min/max（空mesh采用显式空几何标记，不造无限bounds）；返回MeshAssetContent。该现有拟类型必须补 `List<MeshPart> m_parts`、`AxisAlignedBounds m_local_bounds`、`long m_geometry_layout_identifier`；新增 `Assets/MeshPart.java` final m_first_index/m_index_count/m_material_slot_index以及constructor/getters。不能丢弃parts后让RenderObject的partIndex无法解析。

首版在加载时将indexed mesh展开为非indexed48byte顶点，复用已有draw+buffer device address路径；转换前检查indexCount*48、总上传预算，保留源内容digest与part firstVertex/count映射。MeshContent可保留源index供未来优化，但本基线物理representation只消费展开后的顶点；禁止Worker遇unsupported opcode后再转换。独立indexed路径作为后续明确协议任务，不是首版隐含前提。

### 3.3 ShaderAssetDecoder / ReflectionValidator

用途manifest包含purpose、interfaceVersion、stagePrograms（stage、entryPoint、blobIdentifier）、descriptorBindings、pushConstants、stageInputs/Outputs、resourceRequirements、attachmentSchema。graphics必须有vertex，若有颜色输出必须有fragment；compute恰一个compute；RayTracing单独能力schema。不把vertex/fragment串接为一个程序blob。

`ShaderAssetDecoder.decode`检查32bit字对齐、SPIR-V magic、版本与target environment、entry point/执行模型、接口格式。Java ShaderReflectionValidator读取embedded reflection并核对program digest与用途schema；Native ShaderReflectionValidator在候选pipeline创建时独立解析实际SPIR-V、比较descriptor/数组/stage/push/IO。具体两侧方法见3.5，不根据manifest单方面相信Shader不会访问额外资源。

新增 `Assets/ShaderReflection.java` final字段programDigest/stage/entryPoint/descriptorBindings/pushConstantRanges/inputLocations/outputLocations，所有列表immutable；getter对应。实际SPIR-V解析固定使用下述锁定SPIRV-Reflect，在离线工具与Native创建候选pipeline的冷路径运行；不在Worker重复反射，也不另写不完整解析器。

反射依赖采用 [Khronos SPIRV-Reflect](https://github.com/KhronosGroup/SPIRV-Reflect/tree/6002a58dfc83cad60f206c5fc99b5a39d1623dcb)，固定commit `6002a58dfc83cad60f206c5fc99b5a39d1623dcb`（本次只读核对），Native独立target及license记录；`validate`本身只做schema比较，不能顺便创建VkShaderModule。测试隐藏额外binding、数组边界、错误stage、push越界、属性location不兼容、source/include变更但旧blob、相同源码不同编译选项等。

### 3.4 MaterialAssetDecoder

manifest字段schemaVersion/kind=Material、shaderAsset、parameters、textureChannels、supportedPurposes、renderState、features。textureChannel引用类型Asset/LogicalResource/FrameSemantic；持久资产文件只允许Asset和有schema的FrameSemantic，运行时LogicalResource由实例/Prepare注入，不能把上一运行slot/generation写进持久文件。

`decode`建立参数schema值，拒绝未知参数/错误类型/缺必填；参数字节由ShaderParameterLayoutWriter写入；renderState包括cull/depthTest/depthWrite/blend/alphaCutoff且必须与用途一致；所有纹理/Shader引用成为依赖，不在此创建GPU对象。字段reader/knownSchemaVersion，构造immutable；`getDependencies`基于解析结果去重稳定排序。

### 3.5 反射的实际代码落点与信任边界

新增 `Native/include/BarriEww/Rendering/Assets/ShaderReflectionValidator.hpp`、`Native/src/Rendering/Assets/ShaderReflectionValidator.cpp`，namespace `BarriEww::Rendering::Assets`；Native `ShaderReflection.hpp`包含stage、entryPoint、descriptor binding/type/count/stages、pushConstant offset/size/stages、input/output location/type的不可变值。Validator字段只有固定limits和target environment；`reflect(std::span<const std::byte> programBytes,std::string_view entryPoint)->expected<ShaderReflection,RenderingFailure>`创建SpvReflectShaderModule、验证目标entry、枚举其实际使用资源、转为自有值并在所有路径destroy reflect module；`validate(reflection,declaredInterface)`逐字段比较，不创建VkShaderModule。外部库返回的数组/字符串只在module生命周期有效，必须复制到有界candidate，不能缓存悬空指针。

Native PipelineCache的create候选在实际SPIR-V与接口digest确定后调用此Validator；结果可按完整program SHA-256+entry+反射实现revision缓存，缓存命中仍核对声明接口；额外binding/数组长度/stage/push范围直接拒绝。这样即使离线资产manifest被修改，Native也不会把未声明descriptor访问送进录制。反射只证明静态接口，动态索引可达集合仍由Material/图访问合同保守覆盖，不能认为reflection能证明任意Shader不越界。

新增 `Native/tools/ShaderAssetCompiler.cpp`（main、parseArguments、compileInput、writeReflectionManifest）与 `Native/tools/ShaderAssetCompilerOptions.hpp`（ShaderAssetCompilerOptions值类型，字段sourcePath/outputPath/entryPoint/stage/targetEnvironment/includeDirectories/defines；完整构造与getter）。main捕获工具级错误并返回非0；compileInput调用固定工具链glslc子进程，使用argv数组避免shell拼接，临时输出成功后调用Validator.reflect，再生成带program digest的manifest/blob容器；writeReflectionManifest先写临时文件再rename。编译器子进程没有GPU资源，独立工作目录并只读取列出的源/include；全部include内容进入digest。库的runtime反射入口不执行子进程。

Java `ShaderReflectionValidator`仅比较资产容器内反射表与manifest用途schema、字节digest和资源要求；将原先概念性`reflect(byte[])`落实为`readEmbeddedReflection(AssetDocument,byte[] programBytes)->ShaderReflection`，不声称这是实际SPIR-V解析。实际解析在Native候选pipeline创建时再次独立执行。Java早期拒绝格式/版本/用途错误，Native最终拒绝二进制实际接口不一致；二者错误携带同selection/asset digest，便于定位。无需为离线工具增加未定义FFM回调。

TAA depth history使用中立`R32_FLOAT=7`（当前1..6保持不变），映射`VK_FORMAT_R32_SFLOAT`，4bytes/texel。0.2扩展同时更新Java/Native格式枚举、loader、FormatCapabilities、wire解码与golden；旧0.1遇新值明确不支持。禁止把Depth附件`D32_SFLOAT`默认当支持storage的资源；source depth可sample/copy转换到R32，实际设备必须具备选择用途。无法满足时Prepare关闭TAA并走已声明copy输出。

## 4. 参数内存布局

项目通过反射和明确布局描述编解码，不使用“Java struct自然布局=GLSL布局”。首版采用std430 storage buffer，16byte对齐的区块；uniform采用反射提供的std140 offset，二者不混用。

对象参数固定224 bytes：currentObjectToWorld mat4@0（64），previousObjectToWorld mat4@64（64），normalToWorld mat4@128（64），materialParameterOffset u32@192、flags u32@196、reserved0/1 u32@200/204，objectIdentifier u64@208、padding u64@216。224是16倍数；normal矩阵仅左上3×3有语义，以mat4存消除mat3 stride歧义。materialParameterOffset是Prepare确定的当前descriptor所指buffer内偏移，checked限制u32；它不是long selectionIdentifier的截断。普通descriptor每batch选择material，不需全局material数组index。可选bindless阶段由ResourceRequestBatch.finish封闭selection集合后稳定分配dense索引，再打包专用参数，不能BuildTasks修改已发布上传数据。

View参数：currentWorldToClip@0、previousWorldToClip@64、inverseCurrentWorldToClip@128、cameraPosition float4@192、extentAndInverseExtent float4@208、currentAndPreviousJitter float4@224，合计240 bytes。所有矩阵列主序；clip z按Vulkan[0,1]；viewport Y翻转策略选一种并同时应用motion/阴影/全屏UV，不能在多个层重复flip。

Light参数固定80 bytes：position float3@0、range f32@12，direction float3@16、kind u32@28，color float3@32、intensity f32@44，innerConeCosine f32@48、outerConeCosine f32@52、flags u32@56、reserved u32@60=0，stableLightIdentifier u64@64，shadowRecordStart u32@72、shadowRecordCount u32@76。方向/颜色均finite，enum及索引用uint；大ID不经过float。

Shadow记录112 bytes：worldToShadowClip mat4@0，atlasScaleBias float4@64，depthParameters float4@80，imageIndex u32@96、layer u32@100、validity u32@104、padding u32@108；图的metadata与实际绑定的image顺序同一次构造，绑定/metadata mismatch必须校验失败。

`ShaderParameterLayoutWriter`字段final schema与byteLimit；`writeObject/ writeView/writeLight/writeShadow`每个方法接收明确类型和MemorySegment/byteOffset，先requireContainedRange与alignment、按小端写全部字段、reserved清0；不会分配native memory。仅写调用方独占的未发布区间；finish后immutable至Native复制。normal矩阵奇异时Prepare失败，不写NaN。

## 5. Shader与颜色/深度约定

以下函数名为计划中的自有GLSL函数，完整camelCase；第三方builtin名字保持原样；全局自有变量g_small_snake，block成员m_small_snake。

### 5.1 ObjectVertex.vert

输入：顶点位置/normal/UV/tangent与对象/视图参数，基线固定vertex pulling；普通vertex/index输入不混入本路径。`main()`：读顶点→currentWorld=objectToWorld*position→currentClip=view.current*world；previousClip=view.previous*object.previous*position；输出worldNormal（normalMatrix变换后normalize）、UV、current/previousClip。若previous w<=epsilon或cut标记，motion有效标记0。

函数 `calculateMotion(vec4 currentClip,vec4 previousClip)`：两者都由对应实际生产帧的**含jitter矩阵**得到，clip.xy/w按统一viewport翻转映射存储UV，返回previousStoredUv-currentStoredUv；TAA直接currentUv+motion，不再减/加一次jitter。previousClip.z/previousClip.w同时输出expectedPreviousDepth，w异常/cut时validity=0。若未来选择无jitter motion，必须同步新增previous-current jitter补偿；本基线不混用两种公式。

### 5.2 GeometryBuffer.frag / ShadowAlpha.frag

共享 `sampleBaseColor`、`applyAlphaCutoff` 完全一致UV/alphaThreshold：GBuffer和Shadow不能用两套剪裁语义。基色display-encoded纹理采样后按显式传递函数转linear；normal纹理按Data解码到[-1,1]再TBN变换；roughness夹到[minRoughness,1]，metallic[0,1]。

输出槽：0 R8G8B8A8_UNORM保存linear baseColor.rgb、metallic.a；1 R16G16B16A16_FLOAT保存worldNormal.xyz、roughness.a；2 R16G16B16A16_FLOAT保存motion.xy、expectedPreviousDepth.z、motionValidity.w（基线没有区域reactive mask，透明采用整view weight0）。Depth D32_FLOAT，基线普通Z、clear=1、LESS_OR_EQUAL；反向Z是另一显式pipeline/Shader/clear整体配置，首版不混用。

`ShadowDepth.vert`按shadow matrix输出clip，无颜色attachment时可无fragment；alpha-cut材质使用ShadowAlpha.frag discard。Bias须结合depth range与light resolution选配置，不在Shader里固定拍脑袋常数覆盖所有光源。采样比较必须与普通Z一致。

### 5.3 DeferredLighting.frag

`main()`从Depth重建worldPosition，depth等于背景且无有效GBuffer时输出已配置背景色；读取normal/roughness/baseColor/metallic；遍历本帧lightCount，分支基于lightKind。

函数：`reconstructWorldPosition(textureCoordinate,depth,inverseViewProjection)`，齐次除法前检w；`calculateDistanceAttenuation(distance,range)`采用有限范围平滑衰减且distance下界epsilon；`calculateSpotAttenuation`用inner/outer cosine smoothstep；`sampleShadowVisibility`先检查validity/image index/view range，点灯按主轴选择对应face，方向灯按view-depth选择cascade；`evaluateMaterialLighting`实现一致的Lambert漫反射与GGX镜面，`calculateNormalDistribution/calculateGeometryVisibility/calculateFresnel`是局部无资源副作用函数。

GGX基线：alpha=roughness²，distribution=alpha²/[pi*((NdotH²*(alpha²-1)+1)²)]；F0=mix(0.04,baseColor,metallic)，Schlick F=F0+(1-F0)*(1-VdotH)^5；geometry选择同一Smith近似且所有dot clamp非负；分母4*NdotV*NdotL加epsilon；diffuse=(1-metallic)*(1-F)*baseColor/pi。乘radiance*NdotL*shadowVisibility累加到linear HDR。No light输入仍有定义的ambient/background，不读空数组。

PCF采样函数的相邻UV必须受本shadow view rect限制，不能跨atlas邻灯；比较采样硬件支持则使用comparison sampler，不支持时受控手工depth compare，绑定类型与pipeline反射一致。

### 5.4 TemporalAntiAliasing.comp

`HistoryInitialize.comp`：每个有效像素写historyColorWrite与historyDepthWrite两个storage images；越界线程return。metadata只由真实提交receipt发布，shader不提交业务版本。

有效历史的算法：

```text
current = currentColor(currentUv)
motionRecord = motionTexture(currentUv)
historyUv = currentUv + motionRecord.xy
accept = motionRecord.w > 0 && inside(historyUv) && !cameraCut
accept &= compatibleHistoryMetadata && !viewHasTransparency
history = current
if accept:
    previousDepth = sample(historyDepthTexture, historyUv)
    accept &= abs(previousDepth - motionRecord.z) <= depthRejectionThreshold
if accept:
    history = sample(historyColorTexture, historyUv)
    minimumColor, maximumColor = current 3x3 neighborhood in chosen color space
    history = clamp(history, minimumColor, maximumColor)
weight = accept ? configuredWeight : 0
resolved = mix(current, history, weight)
imageStore(historyColorWrite, pixel, resolved)
imageStore(historyDepthWrite, pixel, currentDepth(pixel))
```

深度拒绝比较historyDepth与顶点前次位置投影得到的expectedPreviousDepth（同Vulkan[0,1]域），阈值为明确配置的NDC depth容差；测试远近与移动物体，若添加斜率容差须有上限。不能简单比较当前同像素depth和历史depth。完整方案固定COLOR+DEPTH双history角色，acquire/commit成组、两个必要写范围均真实提交后才整个history有效；同一compute task可以覆盖两个写范围。motion来源execution与readMetadata.producedExecution不相等、cameraCut或存在透明候选时weight强制0，禁止采样无效history。

Shader以imageStore输出resolvedColor到historyColorWrite，当前深度转换为R32_FLOAT写historyDepthWrite；ToneMapping读取前者产生独立呈现输出。TAA Helper和HistoryMetadata增加成组版本，不能单独推进color。数值测试包含静态scene收敛、移动物体、遮挡显露、jitter-only相机、cut、resize、cancel、部分submit。

### 5.5 ToneMapping / PresentationComposite

ToneMappingPass：input linear HDR，output R8G8B8A8_UNORM、display-encoded颜色；baseline `toneMap(color)=color/(1+color)`，按exposure乘法后映射，再使用分段sRGB encode，alpha=1。不把UNORM当sRGB格式硬件自动编码。配置新增 exposure、ColorEncoding枚举，参数纳入冻结快照。

`ToneMappingDrawerConfiguration` final字段input/output handles、width/height、float exposure、Execution.PresentationColorEncoding outputPresentationColorEncoding，构造finite exposure>0、输入输出不同或显式合法复用（首版不同）；逐getter及PreparedDrawerConfiguration三方法。Helper持registry/provider、Prepare声明读HDR写output并配置，并用editor.addOutputDeclaration声明该output为GraphOutputKind.PRESENTATION，finalUsage按10交接的SAMPLED/TRANSFER_SOURCE策略固定；Drawer无状态发一个full-screen任务。图顺序TAA→ToneMapping→GraphOutput。

PresentationComposite首版遵守ADR-0006的显式颜色合同：仅接受相同编码、已声明alpha及预乘所处数值域，在已约定域做source-over；不暗中加线性化。后续需要线性光合成时使用单独配置的规范化/再编码policy：各自decode到linear、按声明处理premultiplied、linear source-over后encode。两种policy分别作为shader用途/兼容键，不伪称编码域blend等同线性光正确混合。宿主只给VkImage而不给encoding/alpha/内容类型时新合成拒绝，或使用事先声明HOST_COPY/CLEAR回退。swapchain仍归presentation，owner见10。

## 6. 构建与测试任务

Native `CMakeLists.txt`增加受控shader编译target，逐文件列输入include依赖和产物；compiler来自已锁定Vulkan SDK路径，target-env按设备最小已启用能力选定，不用最新版随意产出扩展。Core资产导入工具将compiled程序与反射清单打包，Native只加载经过完整版本校验的blob。

解码测试每个header字段/offset/溢出/重复blob/错误schema/未列依赖/非finite参数；参数writer Java和Native解码共享golden逐byte一致；Shader测试真实GPU readback检查固定场景输出，不只检查编译成功。对于浮点效果定义绝对/相对epsilon和允许的设备差异，禁止用过大的容差掩盖错误bind/layout。

生产Shader源码注释遵循英文doc-style；用文字设计示例不强制工具原生GLSL预处理器支持Java注释标签，但注释内容仍完整解释matrix、motion、gamma和history约定。

## 7. Minecraft专用geometry和光照变体

通用48byte layout继续用于引擎资产；Minecraft兼容layout固定64bytes，前48语义相同，packedColor u32@48、packedLight u32@52、packedOverlay u32@56、flags u32@60。新增 `Native/shaders/Rendering/MinecraftVertexPull.vert`、`MinecraftGeometryBuffer.frag`、`MinecraftLighting.frag`、`MinecraftShadow.vert`、`MinecraftShadowAlpha.frag`；同schema的Java参数/mesh layout标识为版本2，不能把stride64默认为通用48。宿主BLOCK顶点没有normal，16按quad几何重建，不能读取不存在attribute。

Minecraft GBuffer兼容schema增加第4个RGBA16_FLOAT颜色槽，通道为block light level、sky light level、overlay U、overlay V，均0..15；vertexColor已包含biome tint/chunk ambient occlusion，Shader不再次乘相同AO。Lighting变体读取已声明的16×16 lightmap/overlay资产，texture与shader依赖经过MaterialSystem/Upload Pass，不能私下取宿主VkTexture。

兼容模式和物理模式显式区分：兼容数值域按26.2 lightmap shader规则计算，再按声明转换到引擎工作域；ToneMapping配置选择compatibility identity+目标编码，避免第二次filmic曲线改变原版亮度。物理模式采用通用lighting与显式dynamic lights，不把每个发光方块直接等价为shadow光源。具体提取时机、色彩合同、资源包重载和fallback见 [16MinecraftSceneExtraction](16MinecraftSceneExtraction.md)，本段只确定资产/Shader文件与布局接线。
