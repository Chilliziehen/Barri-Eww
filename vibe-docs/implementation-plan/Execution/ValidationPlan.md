# 验证计划、故障矩阵与完成证据

> 这些是未来代码实施必须执行的检查，本轮只验证文档。每个测试要注明输入、真实执行边界、断言和能力profile；不能用mock结果替代真实FFM/GPU/宿主验收。

## 1. 分层与命令入口

| 层 | 入口/产物 | 证明范围 |
| --- | --- | --- |
| Core纯状态 | `./Core/gradlew -p Core test` | 身份、图算法、registry、asset/history状态、fake gateway |
| Native纯状态 | backend OFF变体的CMake build + ctest | wire、owned输入、调度/账本fake、失败回滚 |
| 旧FFM | `nativeIntegrationTest`及`demoTest`，均指定真实库property | 已有validation/presentation ABI回归 |
| 动态FFM | 新`renderingIntegrationTest`，指定同矩阵构建库 | Java完整请求→Native复制/录制/submit/完成/readback |
| Vulkan | Native Vulkan ON、threaded ON/OFF | driver实际barrier/descriptor/pipeline/shader/copy/readback |
| Mod | `./Mod/gradlew -p Mod test`、`check`、`remapJar`及真实`runClient` | hook加载/借用device/安全窗口/world与GUI/退出 |
| Editor | `npm ci`、typecheck、test、coverage、build、package、verify:package | 图文档往返、交互状态、打包入口与IPC |
| 性能/优化 | 固定scenario manifest+capability+版本+多次稳定采样 | 各阶段成本、内存峰值、命中原因；不代替正确性 |

库路径使用当前产物绝对路径；native-access JVM参数遵循现有构建配置。每个Native build dir独立包含backend/thread/config/arch，避免CMakeCache串用。CI required GPU profile缺失直接失败；本地optional可明确skip并列未验收项。

## 2. 身份、范围、图和准备

| 编号 | 输入与触发 | 必须断言 |
| --- | --- | --- |
| V001 | registry相同slot不同generation、不同registry同slot | 旧handle解析STALE_HANDLE；不可只比较slot |
| V002 | 候选create暴露handle后abort再create | 新generation严格不同，失败身份永不复活 |
| V003 | identity/version逼近long上限 | 拒绝发行且无回绕到0/负数；已发行值不变 |
| V004 | buffer端点溢出、image mip/layer/aspect越界 | 构造/Freeze受检失败，无部分发布 |
| V005 | view链指向共享texture不同子范围 | canonical相同叶子，overlap精确；无假独立身份 |
| V006 | 同一范围read→write、write→read、write→write | WAR/RAW/WAW边正确，原因可检查 |
| V007 | 不相交byte/layer范围 | 无不必要强制冲突；保守策略如有边必须有解释 |
| V008 | READ_WRITE首次使用但无producer | UNINITIALIZED_READ，不能当“也写所以合法” |
| V009 | clear/full overwrite/partial preserve/store discard | 初始化coverage准确；discard后下游读失败 |
| V010 | dead writer加live reader、裁剪改变拓扑 | 活值来源正确，裁剪后重建同步，不使用死pass索引 |
| V011 | PERSISTENT/READBACK/PRESENTATION/外部副作用 | 必需根不被裁剪，动态输出名字唯一 |
| V012 | 多scope独立shadow附件、scope越界/重复clear | 每scope匹配冻结附件/area，重叠不支持时拒绝 |
| V013 | readonly depth+透明LOAD color | depth只READ，color READ_WRITE，不能隐式写depth |
| V014 | pass/资源/访问分区超budget | 在冻结/分析阶段失败，不发生无界分配 |
| V015 | provider重复编辑/非法provider/冻结后mutate | 拒绝且旧published ResourceNode不改变 |
| V016 | Prepare中途异常，已发行图资源/history保留 | ledger完整清理；已发布registry控制状态按合同保留 |
| V017 | CPU prepare顺序与GPU顺序相反的Upload图 | Prepare收集完整，GPU producer在consumer前，无混合DAG假环 |
| V018 | BuildTasks只缩小候选 vs 新增资源访问 | 前者通过，后者UNDECLARED_ACCESS并按有界重规划策略处理 |
| V019 | snapshot属于另一execution/view | 拒绝，不能把frameSlot当execution identity |
| V020 | reserve身份后提取失败/重复begin/cancel | 预算正确归还，已消费/已取消预留不能再次使用 |

小规模随机图用独立byte/subresource枚举oracle核对真实依赖，固定seed；对构造不出的非法图使用受控输入decoder，不通过修改private字段越过正常边界后得出无意义结论。

## 3. 资产、材质、物理与绑定

| 编号 | 场景 | 必须断言 |
| --- | --- | --- |
| V021 | 异步加载取消/依赖循环/解码失败 | 无半AssetVersion发布，dependency pins归还，旧版本可用 |
| V022 | 连续hotreload且旧snapshot延迟realize | 精确旧版本仍可解析；最后snapshot退出后版本retention可释放 |
| V023 | 同texture被多个material共享 | 只有canonical leaf一份，上传producer一致；不复制身份逃依赖 |
| V024 | 相同material不同purpose | shader/纹理需求分别正确；missing purpose有明确策略 |
| V025 | material热更发生在Freeze之后 | 本execution选旧版本，下一execution选新，混合版本被拒 |
| V026 | shader隐藏binding/不同entry/stage/push range | Java早期或Native reflection拒绝，不进入driver录制 |
| V027 | 纹理/mesh上传仅部分submit | 只accepted范围推进ready；失败内容不伪造producer |
| V028 | 寄存同handle改变extent/format | 新backing generation；旧table和inflight仍保旧对象 |
| V029 | realize第N项创建失败 | 全candidate反序回滚，不破坏已published backing |
| V030 | descriptor申请/写失败、pipeline编译失败 | 资源lease完整归还，cache无半entry |
| V031 | 普通descriptor帧复用且旧GPU未完成 | 不覆写pending set；page/slot退休后才复用 |
| V032 | 非coherent host upload/readback | flush/invalidate按atom size及allocation bounds正确；完成前不读 |
| V033 | borrowed image/buffer关闭 | 从不destroy/free宿主对象；外部lease/release合同准确 |
| V034 | actual layout在realize后被合法前序改变 | submit前按07实际状态生成同步；不能提交陈旧entry barrier |
| V035 | 多queue reader组→writer | 等所有真实读者；同queue可合并，跨queue不能取单一最大序号 |
| V036 | 资源只剩ASSET/PERSISTENT retention | frame view退出不驱逐；明确release后仍等GPU use |
| V037 | resource从未realize就release版本/handle | 幂等成功、无误删其他代际，Core释放队列可ack |
| V038 | 源indexed mesh展开为vertex pulling | part firstVertex/count正确、bytes预算、法线/UV/tint无错位 |
| V039 | 参数buffer offset/stride/normal matrix | byte-exact与reflection一致，无long selection ID截断 |
| V040 | Material/Asset manager close仍有inflight | 停新请求、保既有租约，不提前GPU销毁 |

压力：同一资产至少数千次内容版本更新，混合取消/延迟snapshot；等待所有可退休完成后live/retired回到稳定区间。不能只看单帧RSS，也不能把预留池正常峰值当泄漏；同时断言所有权账本。

## 4. History及跨执行同步

| 编号 | 场景 | 必须断言 |
| --- | --- | --- |
| V041 | 首帧无history | 不采样未初始化图像，声明实际写入与动态PERSISTENT输出 |
| V042 | read预留尚未submit，下一帧试图overwrite | 写者不能忽略未提交reader，选择新槽或依赖/等待 |
| V043 | writer预留取消或buildTasks失败 | 不发布候选内容，解除自己未提交保留，已接受部分不动 |
| V044 | producer已submit尚未完成 | 可选为read但必须带真实token等待，不使用CPU帧序号 |
| V045 | COLOR写成功、DEPTH写未接受 | group不发布，COLOR backing继续按已接受token保活 |
| V046 | metadata/jitter/exposure/extent不一致 | 不组合成有效group；读写选择可解释 |
| V047 | resize/cut/world切换 | history generation失效，旧GPU资源按旧lease退休 |
| V048 | 重复receipt/乱序poll分页 | commit幂等，不重复计数，不跳过未覆盖range |
| V049 | history N-2而motion只对应N-1 | weight0/初始化，不能产生错误重投影 |
| V050 | 有效读acquire后透明策略不用history | 仅撤unused reader reservation，保writer和必要输出 |
| V051 | history slot预算不足 | 明确等待/降级/失败；不覆写仍可能读取的槽 |
| V052 | present失败但history写已submit | 保留真实producer，是否失效由显式视图策略决定 |

先用受控完成模型穷举，再真实两/三帧inflight readback；测试开/关TAA的pixel和group ledger，不用“画面大致没闪”代替。

## 5. 任务、跨语言和提交

| 编号 | 场景 | 必须断言 |
| --- | --- | --- |
| V053 | enqueue返回后立即关闭Arena/改写bytes | Native行为不变，证明copy所有权 |
| V054 | buffer不足/offset重叠/未知record/索引越界 | request整体拒绝，无已接收任务和GPU作用 |
| V055 | token错runtime/旧generation/错误kind | 拒绝，不把token当pointer解引用 |
| V056 | Worker完成顺序反转 | task executionOrder保持原透明/作用顺序 |
| V057 | queue满和停止时仍有等待线程 | 背压可取消，stop唤醒并join，无丢失accepted任务 |
| V058 | poll重复调用 | 不submit，进度/receipt幂等 |
| V059 | submit第1/第2/N批失败 | 仅成功批更新lastUse/receipt，后续不能等虚构signal |
| V060 | driver接受后Core返回路径失败 | Native已先记录不可丢账本，后续poll能恢复事实 |
| V061 | reset fence后submit失败 | 不无限等待未signal fence，slot进入明确恢复/隔离状态 |
| V062 | library关闭时runtime/ticket仍存活 | 正确顺序拒绝或drain，不卸载正在执行函数代码 |
| V063 | READBACK producer未完成/完成/关闭票据 | NOT_READY→独立byte[]；closed拒绝；不返回mapped pointer |
| V064 | scalar endian/alignment及u64超Java域 | 明确拒绝或支持约定，不负数绕过边界 |

wire测试必须覆盖每个operation和新command，黄金来自独立固定表。测试数据损坏用工具生成派生临时文件，不修改committed golden。支持的错误码映射双向一致，NOT_READY与SUBMISSION_FAILED不可混淆。

## 6. 画面与Minecraft

| 编号 | 场景 | 断言 |
| --- | --- | --- |
| V065 | 0/1/多物体、两material不同shader | 同Pass兼容输出，空场景clear仍存在 |
| V066 | 光源0→3→5→2、移除中间ID | shadow metadata与image顺序匹配，旧槽无串灯 |
| V067 | point六面/cascade变化/alpha mask | 投影选择与主材质透明规则一致 |
| V068 | TAA运动/遮挡/抖动/cut | motion符号/单位、depth判定与history epoch正确 |
| V069 | 多层透明跨worker | 稳定后向前顺序，depth只读，history保守策略生效 |
| V070 | HDR tone map/host overlay/alpha | 每种编码转换次数正确，identity兼容模式不重复filmic |
| V071 | swapchain acquire失败或成功后取消 | semaphore/frame协议仍闭合，无重复present |
| V072 | shared VkQueue宿主与本引擎 | 所有新submit处于明确owner安全窗口，后台无driver提交 |
| V073 | section异步重建、迟到结果、卸载 | 只发布本world/current generation，MeshData关闭前复制 |
| V074 | biome tint/block light/sky light/overlay | 64byte布局正确，lightmap按目标版本语义，非假动态灯 |
| V075 | entity变形/新增/移除 | snapshot稳定，previous transform epoch可信，无Native借host对象 |
| V076 | resource pack reload/unsupported render type | 新旧资产版本安全，支持矩阵与完整视图fallback一致 |
| V077 | surface/device/world关闭所有阶段 | 正常drain和device-lost分支皆无提前销毁/永久等待 |

真实Minecraft验收保存版本、Mixin命中、capability、场景seed/坐标/设置、截图或短视频及frame dump。第三方mod兼容只声称已测组合；不能靠纯mock宣布所有render type可接管。

## 7. 优化、Editor和平台

| 范围 | 正确性与失败门 |
| --- | --- |
| Plan cache | 强制hash碰撞、结构失效、当前external状态实例化、活lease驱逐拒绝 |
| Local command cache | embedded state变化、pending复用、pool generation、cache资源退休、无缓存等价 |
| Bindless | shader可达集合、slotgeneration、table满、pending set覆盖拒绝、dense index稳定 |
| Parallel Prepare | CPU依赖、provider冲突、稳定合并、失败join、Upload seal |
| Alias | HB证明、不同queue重叠、内存type/alignment、组失败rollback、alias barrier |
| Multi queue | 实际feature、ownership成对、无虚构signal、queue序号不可跨域比较 |
| Java特化 | ClassFile验证、版本key、ClassLoader租约、无逐帧生成、与解释路径等价 |
| RT | whole-object范围、AS descriptor、scratch、generated instance/SBT upload、alignment、真实hit/miss、能力缺失拒绝 |
| Editor | 大ID往返、schema精确、undo/redo、保存竞态/原子性、IPC白名单、打包启动、dump只读 |
| 参数表达式 | 类型/arity/深度/环、除零、finite、scratch隔离、无逐draw脚本 |
| macOS | arm64/x64 classifier、dylib、打包架构/digest、实际enabled capability、路径空格 |

组合压力只对已逐项通过的优化进行；失败先缩到最小配置和seed，不同时改多个缓存key蒙混修复。每次性能对比使用同场景/尺寸/帧数/能力/构建variant，区分冷启动和稳态。

## 8. 证据模板与最终门

每项记录：任务ID、提交、机器/OS/arch、JDK/CMake/driver、Native variant、能力profile、命令、case执行/skip数量、成功/失败、artifact路径、尚未验证事项。错误注入报告需标注“模拟driver”或“真实GPU”，不混用。

总完成检查：所有启用能力有真实边界证据；旧ABI与golden保持；清理后CPU线程/leases/backings稳定；命名/格式/覆盖率门禁通过；README/arch/spec实现状态更新；无TODO占位/默默unsupported/default success；候选协议按实现正式登记。没有实现某个可选能力时保留明确未完成任务，不能把验收表删行使交付看似完整。
