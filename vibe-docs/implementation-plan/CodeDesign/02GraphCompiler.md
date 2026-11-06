# 02 · 图编译、值依赖裁剪与同步计划

> 待实施规格。基线每执行完整编译、单graphics queue、无同帧内存别名；不是整图命令预录。输入模型见[01](01GraphModel.md)，调用时序见[03](03FrameOrchestration.md)，取舍见[设计思路](../DesignRationale/01GraphAndPhases.md)。Native完成事实不写进FramePlan。

## 1. 文件与公共输出类型

所有文件完整根为`Core/src/main/java/BarriEww/Core/Rendering/Graph/`，每行/小节是独立同名`.java`。所有值类型遵循01的不可变、复制、构造验证、getter/equality规则；字段初值全部来自完整构造参数；唯一写者构造线程，发布后任意CPU只读，无GPU所有权。以下显式构造就是第一版API，不得用无约束Map取代。

### 1.1 HazardKind.java

enum值：`READ_AFTER_WRITE`、`WRITE_AFTER_READ`、`WRITE_AFTER_WRITE`、`STATE_TRANSITION`、`EXTERNAL_ENTRY`、`OUTPUT_EXIT`。无可变字段。前3项是内存访问hazard；STATE_TRANSITION可出现在只读到只读但image状态不同；最后两项连接本执行入口/出口，不是伪造一个已完成GPU Pass。

### 1.2 PlannedResourceUse.java

```java
public PlannedResourceUse(long passIdentifier, ResourceHandle resourceHandle,
    ResourceRange range, AccessMode accessMode, Set<ResourceUsage> readUsages,
    Set<ResourceUsage> writeUsages, InitializationAction initializationAction,
    WriteCoverage writeCoverage, ResourceStorePolicy storePolicy,
    List<String> sourceDescriptions);
```

字段分别`m_pass_identifier`、`m_resource_handle`、`m_range`、`m_access_mode`、`m_read_usages`、`m_write_usages`、`m_initialization_action`、`m_write_coverage`、`m_store_policy`、`m_source_descriptions`，类型与参数相同。getter逐项为`getPassIdentifier/getResourceHandle/getRange/getAccessMode/getReadUsages/getWriteUsages/getInitializationAction/getWriteCoverage/getStorePolicy/getSourceDescriptions`。AccessMode来自Foundation；ResourceUsage来自Resources。

一项是某Pass对一个canonical叶子、一个分区的聚合效果。读或写集合与mode一致；PRESERVE_UNWRITTEN形成有效的旧值读取，规范化时纳入READ_WRITE。初始化CLEAR的附件内部混合不添加对旧内容的依赖，但后端根据COLOR_ATTACHMENT用途生成正确read/write阶段。来源列表去重但保留所有不同材料/声明理由。

### 1.3 PlannedPass.java

```java
public PlannedPass(long passIdentifier, int stableOrderIndex, int executionOrderIndex,
    PassExecutionDomain executionDomain, PreparedPass preparedPass,
    List<Long> incomingPassIdentifiers);
```

字段为`long m_pass_identifier`、`int m_stable_order_index/m_execution_order_index`、`PassExecutionDomain m_execution_domain`、`PreparedPass m_prepared_pass`、`List<Long> m_incoming_pass_identifiers`。getter按参数完整命名。stableOrderIndex为定义顺序0-based，executionOrderIndex为本次拓扑顺序；二者不能混用。PreparedPass提供附件/Drawer/Material选择，列表只含存活前驱且无自己、无重复。不是一个command buffer，也不是一次submit。

### 1.4 PassDependency.java

```java
public PassDependency(long sourcePassIdentifier, long destinationPassIdentifier,
    Set<HazardKind> hazardKinds, boolean isExplicitOrder);
```

字段`m_source_pass_identifier/m_destination_pass_identifier`、`m_hazard_kinds`、`m_is_explicit_order`；getter `getSourcePassIdentifier/getDestinationPassIdentifier/getHazardKinds/isExplicitOrder`。两个正ID不同。它描述活Pass调度边；具体资源范围由SynchronizationRequirement保留。`isExplicitOrder=true`允许hazard集合为空。不可把此边全当作裁剪的值依赖。

### 1.5 SynchronizationRequirement.java

```java
public SynchronizationRequirement(long sourcePassIdentifier,
    long destinationPassIdentifier, ResourceHandle resourceHandle,
    ResourceRange range, Set<ResourceUsage> sourceUsages,
    Set<ResourceUsage> destinationUsages, Set<HazardKind> hazardKinds);
```

字段依次为`m_source_pass_identifier`、`m_destination_pass_identifier`、`m_resource_handle`、`m_range`、`m_source_usages`、`m_destination_usages`、`m_hazard_kinds`；getter逐项完整get...。source=0表示外部入口，destination=0表示出口，不能两者均0。普通边两ID须存活且不同。

这是逻辑state/access需求，不存VkImage、layout数值、queue-family、fence或CompletionToken。Native realize使用实际backing/import状态与ResourceRequestBatch中真实producer/未提交计划租约实例化；即使逻辑FramePlan缓存命中也必须重做本次实例化。基线只有graphics queue；Compute/Transfer逻辑域仍在该队列执行，不能凭本结构假设timeline或多队列已经启用。

### 1.6 ResourceLifetime.java

```java
public ResourceLifetime(ResourceHandle resourceHandle, int firstExecutionOrderIndex,
    int lastExecutionOrderIndex, Set<ResourceUsage> requiredUsages,
    boolean isExported, boolean isExternallyOwned);
```

字段`m_resource_handle`、`m_first_execution_order_index/m_last_execution_order_index`、`m_required_usages`、`m_is_exported/m_is_externally_owned`；getter `getResourceHandle/getFirstExecutionOrderIndex/getLastExecutionOrderIndex/getRequiredUsages/isExported/isExternallyOwned`。0<=first<=last；仅外部直接导出且无Pass使用时二者=-1，其他情况不得-1。资源存活区间是分配需求参考，不是GPU回收凭据。导出范围与具体owned/borrowed归资源描述/request契约，两个bool不能替代它们。

### 1.7 FramePlan.java

```java
public FramePlan(ExecutionIdentity executionIdentity,
    List<PlannedPass> passes, List<PlannedResourceUse> resourceUses,
    List<PassDependency> dependencies,
    List<SynchronizationRequirement> synchronizationRequirements,
    List<ResourceLifetime> resourceLifetimes,
    List<GraphOutputDeclaration> outputDeclarations,
    List<Long> culledPassIdentifiers);
```

字段对应`m_execution_identity/m_passes/m_resource_uses/m_dependencies/m_synchronization_requirements/m_resource_lifetimes/m_output_declarations/m_culled_pass_identifiers`，全部final且防御复制。getter分别`getExecutionIdentity/getPasses/getResourceUses/getDependencies/getSynchronizationRequirements/getResourceLifetimes/getOutputDeclarations/getCulledPassIdentifiers`。

额外方法`public PlannedPass getPass(long passIdentifier)`线性查找O(P)，不存在抛IllegalArgumentException；`public boolean allowsAccess(long passIdentifier, ResourceHandle resourceHandle, ResourceRange range, AccessMode accessMode, Set<ResourceUsage> usages)`按下述覆盖算法O(U)检查，不以“存在一个重叠条目”判定允许。内部可后续建立immutable索引，基线不需要cache。

allowsAccess：初始化uncovered=[range]；仅遍历相同pass+handle，且声明mode包含请求读写、usage集合分别覆盖请求的条目；对每条声明把uncovered每段subtract(declared.range)，空列表时成功；最后仍有段则false。限制fragment总数不超过编译预算；错误kind/越界返回false，不能自动扩大。requested mode含读/写时分别验证允许的readUsages/writeUsages；一个usage的只读声明不能授权storage写。集合的空洞不能用最小/最大包围范围授权。

最终Plan不包含GraphDefinition可变引用、native owner、预录矩阵或“最新”资源查询。它保留PreparedPass的冻结CPU配置；FrameCoordinator执行结束后释放整个Plan的CPU引用，Native拷贝后的资源/命令寿命按其独立lease继续。

## 2. 内部工作类型（同Graph路径，各一文件）

### 2.1 ResourcePartition.java

package-private final；字段`ResourceHandle m_resource_handle`、`ResourceRange m_range`、`int m_partition_index`，构造`ResourcePartition(ResourceHandle resourceHandle, ResourceRange range, int partitionIndex)`；包内getter `getResourceHandle/getRange/getPartitionIndex`。index为本compile稠密0-based，不是逻辑身份或descriptor slot。每个资源的分区互不重叠，覆盖所有需要分析的access/output范围。

### 2.2 GraphCompilationWorkspace.java

package-private final，无对外可达引用；唯一写者当前compile线程。构造`GraphCompilationWorkspace(FrozenGraph frozenGraph, DeviceCapabilities deviceCapabilities, RenderingLimits renderingLimits)`。类型字段全部明确如下，除了输入final，工作集合仅编译期间可变；未成功构造FramePlan前不发布。

| 字段 | 类型 / 初值 | 作用 |
| --- | --- | --- |
| m_frozen_graph / m_device_capabilities / m_limits | 对应输入final | 借用只读输入 |
| m_pass_identifiers | long[]，定义Pass数 | 位置到稳定ID |
| m_pass_index_by_identifier | Map<Long,Integer>，构造填完 | ID查索引，重复拒绝 |
| m_partitions | ArrayList<ResourcePartition>，空 | 所有canonical分区 |
| m_partition_indices_by_resource | Map<ResourceHandle,List<Integer>>，空 | 规范身份到分区 |
| m_accesses_by_pass | List<List<PlannedResourceUse>>，P个空列表 | 规范化聚合访问 |
| m_value_predecessors | List<Set<Integer>>，P个空LinkedHashSet | 只为值保活的前驱 |
| m_live_passes | BitSet，初始空 | 裁剪标记 |
| m_first_content_failure_by_pass | GraphValidationException[]，全null | 暂记未初始化错误，活Pass才抛 |
| m_initial_validity | boolean[]，分区建立后分配 | 导入内容合同的逐分区覆盖 |
| m_last_value_writer | int[]，建立后全-1 | 定义顺序扫描的最后写者，包括discard |
| m_current_content_validity | boolean[]，复制initial | 逻辑内容有效性，与GPU就绪分离 |
| m_dependencies | LinkedHashMap<Long,PassDependency>，空 | `(sourceIndex,destinationIndex)`组合key，合并hazard |
| m_execution_order | ArrayList<Integer>，空 | 确定性拓扑结果 |
| m_synchronization_requirements | ArrayList<SynchronizationRequirement>，空 | 本执行逻辑state需求 |
| m_outputs | List<GraphOutputDeclaration>，canonical后不可变 | 输出范围及用途 |
| m_dependency_count | long / 0 | 去重后边数预算 |

所有操作只由RenderGraphCompiler私有方法完成；这些字段采用package-private是内部协作实现，不允许其他Graph API暴露workspace。构造做P维度预算和乘加overflow检查；每次增长前检预算，拒绝而非截断。compile退出后workspace可GC，未发布状态不需要GPU回滚。

## 3. RenderGraphCompiler.java 完整接口

完整路径`Core/src/main/java/BarriEww/Core/Rendering/Graph/RenderGraphCompiler.java`。final、无字段、无可变全局缓存；构造`public RenderGraphCompiler()`。同实例可并发compile，只要每个FrozenGraph及其snapshot在调用期间有效。不得在这里resolve物理资源。

```java
public FramePlan compile(FrozenGraph frozenGraph,
    DeviceCapabilities deviceCapabilities, RenderingLimits renderingLimits)
    throws GraphValidationException;
private void validateDefinition(GraphCompilationWorkspace workspace)
    throws GraphValidationException;
private void expandAndPartitionResources(GraphCompilationWorkspace workspace)
    throws GraphValidationException;
private void normalizePassAccesses(GraphCompilationWorkspace workspace)
    throws GraphValidationException;
private void buildValueDependencies(GraphCompilationWorkspace workspace)
    throws GraphValidationException;
private void markLivePasses(GraphCompilationWorkspace workspace)
    throws GraphValidationException;
private void rebuildLiveDependencies(GraphCompilationWorkspace workspace)
    throws GraphValidationException;
private void scheduleLivePasses(GraphCompilationWorkspace workspace)
    throws GraphValidationException;
private void buildSynchronizationRequirements(GraphCompilationWorkspace workspace)
    throws GraphValidationException;
private FramePlan publishPlan(GraphCompilationWorkspace workspace)
    throws GraphValidationException;
```

compile顺序严格为以上九步。校验异常带ExecutionIdentity，捕获用户构造IllegalArgumentException并转INVALID_ARGUMENT；ArithmeticException转BUDGET_EXCEEDED；不得把Error（例如VirtualMachineError）伪装正常取消。未知普通扩展异常在FrameCoordinator边界收拢，不从compiler直接调用扩展。返回Plan前最后一次校验所有边/uses/outputs归属同execution；成功是单一发布点。

## 4. 分区与规范化算法

### 4.1 validateDefinition

1. execution.graphIdentifier/definitionRevision与输入Definition一致；snapshot.execution也一致。
2. 所有PreparedPass都来自该事务，ID与helper reference对应，且一个Pass一次结果；disabled的access不进入执行分析，但它的描述仍须语法合法。
3. GRAPHICS/COMPUTE/TRANSFER需要的设备能力存在；基线统一graphics queue必须支持相关操作。不同逻辑domain不代表不同物理queue。
4. 显式顺序和Prepare关系分别检查端点/自边；Prepare的环应早在03拒绝，compiler再校验FrozenGraph没有伪造。CPU准备边不复制成GPU边。
5. 遍历PreparedPass.getRenderingScopes全部配置：附件slot、format、sample、renderArea、readOnly及初始/存储政策与访问一致；同Pass不同scope canonical附件范围互不重叠；非法feedback loop在这里或规范化时拒绝。默认附件不是唯一scope，动态Shadow多view仍为同一Pass。

### 4.2 expandAndPartitionResources

先将Definition固定outputs与各PreparedPass.getOutputDeclarations合并、检查全局名称唯一并canonicalize；这份列表用于全部后续分区/裁剪/发布。所有read/write列表先按完整ResourceAccess值去重；READ_WRITE在两列表出现不能处理两次。collection用FrozenGraph节点map展开，按稳定member key排序；missing key失败，空整体集合产生零项。Material引用已经由editor.finish展开，compiler仍用snapshot.canonicalize验证leaf身份和范围。禁止MaterialHandle作为leaf。

为每canonical资源收集：所有enabled访问范围、输出范围、snapshot初始有效范围边界。BUFFER收集start/end并排序去重；相邻端点形成候选byte interval。IMAGE分别收集mip/layer端点，逐aspect进行端点区间笛卡尔积。仅保留被至少一条实际access/output覆盖的cell；初始有效范围仅切分，不使无消费者资源凭空存活。

创建每个cell前检查`getMaximumResourcePartitionCount()`（默认65536），乘积用long checked arithmetic。不能先分配巨大二维矩阵后才检查。分区顺序按ResourceHandle的registry/slot/generation/kind与range端点固定，不依赖HashMap遍历。

初始有效性计算：使用范围差集覆盖算法验证cell被initialContentRanges的并集完整覆盖；部分交集不够。新资源initial空。owner声称初始有效只是逻辑合同，Native还必须复核producer/lease；这一步不CPU等待GPU。

复杂度：按每resource边界数B，排序O(B log B)；image最坏O(B_m×B_l×aspects)，有硬预算；覆盖查询基线O(partitions×declarations)。正确性优先于首版空间树优化，不能用整资源粗略初始化替代partial覆盖证明。

### 4.3 normalizePassAccesses

每个Pass的每条expanded access覆盖哪些cell，就在该cell聚合：read/write union、usage集合union、sourceDescription去重。只有当range完整包含cell时可算覆盖；分区边界保证没有半个cell。

同Pass同cell初始化与store必须一致；多个WRITE声明coverage取“必须同时满足实际操作的保守合同”，不允许取最强FULL_RANGE掩盖另一条不保证覆盖的操作。第一版直接拒绝不同coverage/init/store的重复写声明，要求helper归并为一个明确scope。READ+WRITE形成READ_WRITE；自边留到依赖阶段显式排除。

PRESERVE_UNWRITTEN在没有CLEAR时加入前值读取；LOAD也同样。CLEAR附件初始化整个声明范围，输出FULL_RANGE；即使实际0个draw仍由scope工作履行clear。DISCARD+PRESERVE_UNWRITTEN因合同自相矛盾拒绝；READ_WRITE+CLEAR/DISCARD无论来自单条显式声明还是独立READ与初始化WRITE合并均拒绝；同Pass需要先清理再采样的操作拆分Pass，不能假设未建模的内部顺序。附件内部blending读clear后值由附件usage表达，不作为一条读旧内容的ResourceAccess，因此不会错误触发此拒绝。

用户声明的usage必须在ResourceDescription.getUsage()内，range必须有效；image sampled+attachment write、互不兼容的storage/attachment组合按DeviceCapabilities拒绝，而非仅合并mask后放给驱动。

规范化总use项数不得超过`getMaximumResourceAccessCount()`（默认262144）。存入workspace后列表固定，不随task可见性缩小而改写。

## 5. 值生产关系与内容有效性

关键：裁剪需要“消费者用到了谁的值”，不是把RAW/WAR/WAW全部当保活边。

按**定义顺序**扫描enabled Pass，每个Pass对每cell只有一个聚合use。每cell状态是lastWriter（-1为外部/初始）、contentValid。先读旧状态再更新写，不产生自己依赖自己：

```text
for pass in definitionOrder:
    for use in normalizedUses[pass]:
        cell = lookupPartition(use)
        previousWriter = lastWriter[cell]
        previousValid = contentValid[cell]
        requiresPrevious = mode.reads || preserveUnwrittenWithoutClear
        if requiresPrevious:
            if previousWriter >= 0 && previousWriter != pass:
                valuePredecessors[pass].add(previousWriter)
            if !previousValid:
                rememberFirstUninitializedFailure(pass, cell, source)
        if mode.writes:
            if store == DISCARD || coverage == NO_DEFINED_CONTENT:
                afterValid = false
            else if initialization == CLEAR || coverage == FULL_RANGE:
                afterValid = true
            else:
                afterValid = previousValid
            lastWriter[cell] = pass
            contentValid[cell] = afterValid
```

即使discard输出无效，也把lastWriter记为该Pass：后续活读必须发现它造成的无效状态，不能跳过discard回到更老的有效值。FULL_RANGE写可以覆盖过去无效内容；但如果该Pass本身读取了未初始化输入，活图仍失败。

不在此刻抛所有uninitialized错误：一个无副作用且完全无消费者的死Pass可被裁剪，不应阻止合法结果。结构/类型/越界仍全局拒绝，只有内容依赖错误延后至活图验证。每Pass最多保存第一错误，避免大量无效范围生成海量异常对象。

输出声明在定义扫描结束后逐cell读取最终值：记录最终writer为输出根；若无writer但initial有效，允许直接外部资源导出；最终无效立即报UNINITIALIZED_READ，包含输出名/range。覆盖不能只看一个“最近写过”的布尔标记。

## 6. 活Pass标记与dead write裁剪

初始根：输出范围的最终writer；PassSideEffect.EXTERNAL_EFFECT；所有实际写入外部借用对象的Pass（保守可见副作用）；明确PERSISTENT/READBACK/EXTERNAL_EXPORT输出生产者。persistent owner必须注册未来消费输出，不凭资源名字猜history。

使用显式栈沿valuePredecessors逆向标记到闭包，O(P+E_value)。只有被标记Pass的content failure才抛。被禁用却被需要的producer不会凭空初始化资源，输出/读验证失败，提示Prepare选择合法fallback或消除依赖。

典型必须通过例子：

- A全写R，B全写R，Output读R：A死、B活；WAW不应把A带活。
- A全写R，B读R并产生被使用S，C全写R，Output读S和R：A/B/C都活；B→C的WAR在下一阶段重建。
- A写R[0,8)，B写R[8,16)，输出R[0,16)：A/B都活，部分覆盖不能互相替代。
- A写R，B ReadWrite R，输出R：A/B都活，B没有自边。
- A写R，B store DISCARD R，输出R：错误，不能裁剪B后冒充A的输出。
- A仅clear空GBuffer，Lighting读取：A活且必须执行scope，即使Drawer任务为空。

显式顺序边不自动保活源/目标。若一端死，则移除此排序约束；若用户需要前置Pass发生外部效果，必须将该Pass声明EXTERNAL_EFFECT。不同于“必须执行前驱”的数据语义，避免名字叫dependency便一律保活。

## 7. 对活图重建RAW/WAR/WAW与确定调度

清空前一轮hazard临时状态；只按定义顺序扫描live Pass。每cell维护lastWriter=-1和readersSinceWrite=空Set。每次use先捕获pre-state：

```text
if reads:
    addEdge(previousWriter, currentPass, READ_AFTER_WRITE)
if writes:
    addEdge(previousWriter, currentPass, WRITE_AFTER_WRITE)
    for reader in previousReaders:
        addEdge(reader, currentPass, WRITE_AFTER_READ)
    lastWriter = currentPass
    readersSinceWrite.clear()
else if reads:
    readersSinceWrite.add(currentPass)
```

`addEdge`忽略-1和相同Pass，按pair去重并union hazard理由。READ_WRITE先读pre-state，写后不把自己留在readers集合；自己的写已包含该Pass此前读的完成。禁止从已裁剪Pass保留barrier或indegree。

Image另维护每cell的`previousStateUsages: Set<ResourceUsage>`与`stateParticipants: Set<Integer>`，初始空。当前use的状态签名为readUsages与writeUsages并集；首版不猜不同usage一定能共用layout。如果签名与前一组不同，从全部stateParticipants到当前Pass加STATE_TRANSITION边，然后清空participants；每次把当前Pass加入当前组。相同签名的多个reader可无直接相互边，但下一次状态改变必须等待整组reader，不能只依赖最后加入的reader。write的RAW/WAR/WAW仍按上述算法处理。Buffer无需layout分组，其memory hazard照常。此保守签名策略可能多排顺序，但不会将不同image状态当作可并行；后续更精确兼容表必须保持等价验证。所有边都在拓扑排序之前建立，同样受边数预算。

再加两端都live的PassOrderConstraint；初版用户顺序不能改变先前值绑定。反向约束与读写hazard冲突时产生cycle，应明确失败而不是悄悄选择另一writer版本。约束只排序互不冲突的Pass则正常。

边数独立限制为getMaximumResourceAccessCount，超过返回BUDGET_EXCEEDED。高扇入WAR可能多于access数，因此应在插入新pair时检查，不能仅依赖初始访问预算。

Kahn拓扑：indegree由去重活边计算；ready优先队列按定义stableOrderIndex排序；取最小、输出、降后继indegree；输出数不等liveCount则DEPENDENCY_CYCLE并用残余图迭代DFS给出至少一条具体环路径。复杂度O((P+E)log P)，显式栈避免用户图深度耗尽Java栈。

单graphics queue按该executionOrder提交。CPU录制可跨Pass并行，不受GPU边阻塞；图的多queue优化以后需独立契约，不能先把顺序号当跨queue happens-before。

## 8. 生命周期与本次同步需求

### 8.1 同步生成

在拓扑顺序上再扫描live uses，对每cell维护最近writer、尚未覆盖的reader集合与最近使用usage状态。产生：

1. 首次use的EXTERNAL_ENTRY（source=0），包含destination usages；Native从本次import/backing状态接入真实ready/ownership。新undefined对象也通过入口说明实际initial layout，但没有伪外部producer。
2. RAW/WAR/WAW所需的source/destination使用集合与确切范围；同一cell同pair合并hazard，不丢read阶段。
3. 对上一阶段已有的STATE_TRANSITION边生成状态需求，包括前一组全部reader来源。具体layout选择与合法barrier在Native完成；不能以都是READ就省略，也不能在拓扑排序之后才首次发明约束。Native合并barrier时source stage/access须包含整组使用。
4. 每个export范围产生OUTPUT_EXIT（destination=0），最终usage来自GraphOutputDeclaration。READBACK的HOST_READ是合法出口：图内显式copy写host-visible readback buffer，出口要求device write→host read可见性；Native只在真实completion后让CPU读取，非coherent映射还须invalidate，不能把逻辑出口当成完成。若output直接来自external而本图无Pass，保留独立出口交接需求给request batch，不能构造0→0；此情形Plan output本身要求Native校验/转换，若需要GPU转换而无声明Pass则返回重规划，禁止Realize偷加工作。

CLEAR/上传是已声明生产操作，编译只安排；不能因发现未初始化而自动添加未在Prepare出现的clear。Host write可见性由明确upload需求和Native输入合同实现，不能凭“数据很小”省略。

### 8.2 生命周期

对每canonical handle聚合live use的first/last execution index与全部usage，并把每个GraphOutputDeclaration.finalUsage并入requiredUsages；输出交接的SAMPLED/TRANSFER_SOURCE能力不能因图内最后写是COLOR_ATTACHMENT而遗漏。image不同分区仍由同一物理对象own。export资源标isExported；外部所有权取资源描述。只有同执行中无use且直接导出的external资源可用-1/-1。

不计算同帧alias偏移，不以lastIndex立即free；资源请求器依据lifetime向物理层提出需求，Native lease与完成事实决定何时真正复用。旧帧同handle不同backing仍可并存。

### 8.3 publishPlan

按executionOrder构造PlannedPass，其incoming IDs排序；flatten uses按执行序再partition序；dependencies按source/destination稳定排序；sync按目标执行位置、canonical handle、range排序；outputs保持用户明确顺序。被裁剪ID按定义顺序保存便于诊断。先完整构造所有不可变列表，再构造FramePlan；任何分配/校验失败不发布半个Plan。

## 9. 测试文件、失败注入与验收

全部新增于`Core/src/test/java/BarriEww/Core/Rendering/Graph/`，每个测试类一个文件：

| 文件 | 必须验证 |
| --- | --- |
| ResourcePartitionTests.java | buffer端点、image深度/模板/mip/layer、initial范围切分、边界无洞；预算达到前不分配大矩阵 |
| ResourceAccessNormalizationTests.java | Material与View同leaf合并、多usage保留、READ_WRITE去重、非法feedback、部分range不扩大 |
| ValueDependencyTests.java | 多writer、读当前定义顺序版本、partial覆盖、LOAD隐含旧值、clear不读旧值、discard失效 |
| PassCullingTests.java | 本章6的全部例子；死Pass未初始化不阻塞；外部副作用/borrowed write/history根保留 |
| LiveDependencyRebuildTests.java | 裁剪后重建RAW/WAR/WAW；无死节点/自边；reader→覆盖writer不遗漏 |
| DeterministicSchedulingTests.java | 无依赖Shadow/GBuffer稳定排序；显式顺序与hazard冲突给环；重复边不重复indegree |
| SynchronizationPlanTests.java | read-read状态变化、入口/出口、范围准确；FramePlan无native实际token |
| FramePlanAccessTests.java | 访问子集可由多个相邻段覆盖，带洞/usage不足/只读变写拒绝；拒绝另execution资源 |
| RenderGraphCompilerTests.java | 空图、纯导出、0 draw仍clear、实际tuple错误定位、超过限额受控失败 |

性质验证：对小资源网格建立独立逐元素解释器，枚举短Pass序列、模式和writeCoverage，比较裁剪前后的可见最终内容来源。随机化HashMap插入顺序不改变Plan。测试不得用同一compiler函数作为expected oracle。Native integration阶段加入真实buffer/image回读验证clear/load/store和不同usage barrier；当前章不伪造GPU成功。
