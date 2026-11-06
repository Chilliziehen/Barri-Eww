# 普通agent实施规程

## 1. 接卡前

1. 读仓库CLAUDE/适用规范、本目录README/SharedContracts、目标卡、对应CodeDesign和DesignRationale；查看git status和现有改动，保留用户未提交文件。
2. 对照CurrentCode检查目标类型是否已由前置卡实现；路径可能已经完成PascalCase迁移，使用rg定位，不同时创建大小写两份包。
3. 写出本卡文件清单、将调用的确切public签名、owner与阶段。缺少接口时先定位权威章节，不能凭相似名字新造manager。
4. 运行本卡需要的最小现状检查，记录已存在失败。不要为了开始工作先升级所有工具和第三方依赖。

## 2. 从合同到代码

按值类型/验证→候选状态→核心算法→失败回滚→发布/释放→调用方接线→测试的顺序。字段建立时必须回答：谁拥有、初值、谁写、谁读、是否跨线程、何时失效、是否影响版本、最后谁释放。若无法回答，不要用static缓存或ConcurrentHashMap暂时掩盖。

方法必须落实输入域、返回所有权、允许调用阶段、错误、取消、复杂度与分配位置。所有数组/列表参数明确防御复制还是借用；返回值不能让调用方修改冻结图。没有作用的方法不创建占位壳；不以`return null/0/true`或空catch通过编译。

异常与回滚按边界：Java控制层可抛RenderingOperationException；Native用expected/status；FFM不传播语言异常；driver提交前可完整撤销candidate，提交已接受后只能记录事实与等待退休。账本容量必须预留在submit前，接受后更新不得再分配失败。

## 3. 字段与命名落地规则

新类型/包/namespace PascalCase；实例与static成员`m_small_snake`；方法/形参完整camelCase；非局部不用缩写；局部变量可短名。Native/Java枚举项和外部API spelling按规范明确例外，不改已发布wire。代码设计的字段表若写语义列表（如width/height），实现必须展开成独立`m_width/m_height`和准确类型/访问器，不把表中的斜杠当一个字段名。

Java不可变值类不用record自动生成冲突成员；数组constructor clone，getter clone或count/index访问。枚举wire显式映射，不用ordinal。标识/范围用值类型，不把所有参数都写long后依靠注释区分。每类一文件；private辅助类型只有真正局部实现细节才嵌套，公开DTO独立路径。

生产注释遵循项目英文doc-style与ThreadSafety要求。文档里的中文算法步骤要变成真实代码并指明调用的已定义方法；不能把`declare/emit/resolveLatest`当已有API直接补一个空壳。

## 4. 状态机与故障的实现要求

对每个manager画出状态允许边（可用现有arch图），为非法边写受检拒绝。错误路径至少包括构造失败、取消、重复close、部分提交、设备丢失、宿主已失效。资源retention、CPU录制lease、GPU lastUse分别存，不用一个引用计数同时冒充三者。

每个多步骤mutation先完整validate和预留，再一次发布；事务失败identity不回绕。每个async请求清楚谁拥有输入，成功接收后必有terminal progress。线程停止必须join真实执行体，不认为Future.cancel就说明它不再读内存。

不添加图不可见的GPU工作。Asset/Material需要读写的leaf都进入Prepare；新增upload由显式Upload Pass；history按真实receipt发布；readback按READBACK output；presentation tail走统一资源与提交owner。

## 5. 测试选择与运行

先纯状态/算法测试稳定接口，再negative/fault injection，再真实跨语言/driver。本卡改变哪个边界就运行哪个边界；修改协议必须双侧golden与真实FFM，修改descriptor/Shader必须GPU输出，修改Mod hook必须目标jar和宿主路径。不要只补mock调用次数测试。

测试不能复制生产算法作为expected。图依赖用小规模独立oracle；资源生命周期用独立引用/完成模型；Shader用手算场景/readback；wire用独立固定字节。随机测试固定seed，失败输出最小复现。控制并发采用latch/受控scheduler而非sleep猜时序。

所有必须的checks通过后停止无意义重复运行，转入集成。新变化/失败/未解决风险才扩大检查。没有GPU环境要明确未执行profile，不能用SKIP当feature验收；继续做不依赖该硬件的工作。

## 6. 集成与交付

检查新文件都入构建、类型都被真实调用、没有“永远成功”的default、warning/ignored result、错误旧包import、未登记宏/format/opcode。运行文档链接/规范检查与本卡矩阵，更新任务状态和实现状态文档。

报告具体行为、失败路径和验证证据，区分“测试已跑”与“未来需跑”。没有用户授权不推送/发布/发外部消息；本计划的代码实施授权以届时用户请求为准，本轮交付仅Markdown设计。发现计划接口冲突要给出可复现反例、修订权威定义及调用方，避免靠隐式全局状态补洞。

## 7. 开始编码前的十项自查

身份是否与版本分离；范围是否canonical；初始化是否有producer；冻结后是否只缩小访问；描述符是否保活实际backing；Worker是否只录制；submit成功事实是否先记账；history是否含未提交预留；取消是否保留已提交部分；最后使用完成前是否绝不复用/销毁。任一答案不清楚，回到相关CodeDesign补齐后再实现。
