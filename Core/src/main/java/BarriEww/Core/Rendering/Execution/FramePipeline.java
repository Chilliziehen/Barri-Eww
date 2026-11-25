package BarriEww.Core.Rendering.Execution;

import BarriEww.Core.Rendering.Extensions.PassExecutionHelper;
import BarriEww.Core.Rendering.Foundation.CancellationToken;
import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Graph.FrozenGraph;
import BarriEww.Core.Rendering.Graph.GraphDefinition;
import BarriEww.Core.Rendering.Graph.GraphIdentityAllocator;
import BarriEww.Core.Rendering.Graph.GraphPreparationTransaction;
import BarriEww.Core.Rendering.Graph.PlannedPass;
import BarriEww.Core.Rendering.Graph.RenderGraphCompiler;
import BarriEww.Core.Rendering.Graph.RenderPassNode;
import BarriEww.Core.Rendering.Graph.ResourceNode;
import BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot;
import BarriEww.Core.Rendering.Resources.FrameResourceView;
import BarriEww.Core.Rendering.Resources.LogicalResourceRegistry;
import BarriEww.Core.Rendering.Resources.LogicalResourceSnapshot;
import BarriEww.Core.Rendering.Resources.ResourceEditTransaction;
import BarriEww.Core.Rendering.Resources.ResourceRequestBuilder;
import BarriEww.Core.Rendering.Scene.SceneSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;

/**
 * @note ThreadSafety: One instance drives one execution on the coordination thread; it holds no
 * cross-execution state.
 * Drives the fixed frame pipeline: reserve, capture, asset preparation, per-pass Prepare (CPU order
 * with the upload producer last), freeze, compile, resource resolution, task building (GPU order) and
 * enqueue. Every stage transition goes through {@link FrameCoordinator}, so the state machine stays
 * the single source of truth.
 */
public final class FramePipeline {
    private static final long m_first_definition_revision = 1L;
    private static final long m_preparation_transaction_identifier = 1L;
    private final RenderGraphCompiler m_compiler;

    /**
     * @param RenderGraphCompiler compiler Compiler used for the freeze output
     */
    public FramePipeline(RenderGraphCompiler compiler) {
        m_compiler = Objects.requireNonNull(compiler, "compiler");
    }

    /**
     * @param FrameCoordinator coordinator Coordinator of this frame
     * @param GraphDefinition definition Definition to execute
     * @param SceneSnapshot sceneSnapshot Frozen scene of the execution
     * @param DeviceCapabilities deviceCapabilities Capabilities captured at begin
     * @param LogicalResourceRegistry resourceRegistry Caller-owned registry of this execution
     * @param Map<Long, PassExecutionHelper> helpersByPass One helper per definition pass
     * @param BiConsumer<ResourceEditTransaction, ResourceRequestBuilder> assetPreparation
     *        Asset-side preparation that runs before any pass, or null when the frame has none
     * @param long frameTableIdentifier Frame table identity used by the resource view
     * @return FrameExecution Execution advanced to the recording stage with one published batch
     * @throws RenderingOperationException When a stage, a helper or the plan rejects the frame
     */
    public FrameExecution run(FrameCoordinator coordinator, GraphDefinition definition,
                              SceneSnapshot sceneSnapshot, DeviceCapabilities deviceCapabilities,
                              RenderingLimits limits,
                              LogicalResourceRegistry resourceRegistry,
                              Map<Long, PassExecutionHelper> helpersByPass,
                              BiConsumer<ResourceEditTransaction, ResourceRequestBuilder>
                                      assetPreparation,
                              long frameTableIdentifier) throws RenderingOperationException {
        Objects.requireNonNull(coordinator, "coordinator");
        Objects.requireNonNull(definition, "definition");
        Objects.requireNonNull(sceneSnapshot, "sceneSnapshot");
        Objects.requireNonNull(deviceCapabilities, "deviceCapabilities");
        Objects.requireNonNull(limits, "limits");
        Objects.requireNonNull(resourceRegistry, "resourceRegistry");
        Objects.requireNonNull(helpersByPass, "helpersByPass");
        requireHelpersForEveryPass(definition, helpersByPass);

        FrameExecution execution = coordinator.beginFrame(definition, sceneSnapshot,
                deviceCapabilities, 0);
        ExecutionIdentity executionIdentity = execution.getExecutionIdentity();
        LogicalResourceRegistry registry = resourceRegistry;
        ResourceRequestBuilder requestBuilder = new ResourceRequestBuilder(executionIdentity,
                limits);
        GraphPreparationTransaction preparation = new GraphPreparationTransaction(
                executionIdentity, definition, publishedResourceNodes(definition), limits,
                m_preparation_transaction_identifier, new GraphIdentityAllocator());
        coordinator.beginPreparation(execution, preparation);

        try (ResourceEditTransaction resourceTransaction = registry.beginEdit(
                m_first_definition_revision)) {
            if (assetPreparation != null) {
                assetPreparation.accept(resourceTransaction, requestBuilder);
            }
            preparePasses(preparation, definition, sceneSnapshot, executionIdentity, limits,
                    requestBuilder, helpersByPass, execution.getCancellationToken());
            resourceTransaction.commit();
        }

        LogicalResourceSnapshot logicalSnapshot = registry.freeze(executionIdentity);
        FrozenGraph frozenGraph = preparation.freeze(logicalSnapshot);
        coordinator.publishFrozenGraph(execution, logicalSnapshot, frozenGraph);

        FramePlan framePlan = m_compiler.compile(frozenGraph, deviceCapabilities, limits);
        coordinator.publishFramePlan(execution, framePlan);
        coordinator.beginResourceResolution(execution, requestBuilder);

        FrameResourceView resourceView = new FrameResourceView(executionIdentity,
                frameTableIdentifier);
        RenderTaskBuilder taskBuilder = new RenderTaskBuilder(framePlan, resourceView, limits);
        coordinator.beginTaskBuilding(execution, taskBuilder);
        buildTasks(framePlan, sceneSnapshot, execution.getCancellationToken(), helpersByPass,
                resourceView, taskBuilder);
        coordinator.publishTaskBatch(execution, taskBuilder.finish());
        return execution;
    }

    private void preparePasses(GraphPreparationTransaction preparation, GraphDefinition definition,
                               SceneSnapshot sceneSnapshot, ExecutionIdentity executionIdentity,
                               RenderingLimits limits, ResourceRequestBuilder requestBuilder,
                               Map<Long, PassExecutionHelper> helpersByPass,
                               CancellationToken cancellationToken)
            throws RenderingOperationException {
        List<RenderPassNode> preparationOrder = new ArrayList<>(definition.getPassNodes());
        long uploadPassIdentifier = definition.getUploadPassIdentifier();
        preparationOrder.sort((leftPass, rightPass) -> {
            boolean leftIsUpload = leftPass.getPassIdentifier() == uploadPassIdentifier;
            boolean rightIsUpload = rightPass.getPassIdentifier() == uploadPassIdentifier;
            if (leftIsUpload == rightIsUpload) {
                return 0;
            }
            return leftIsUpload ? 1 : -1;
        });
        MaterialSelectionSnapshot emptySelection =
                new MaterialSelectionSnapshot(executionIdentity, Map.of());
        for (RenderPassNode passNode : preparationOrder) {
            PassExecutionHelper helper = helpersByPass.get(passNode.getPassIdentifier());
            PreparePassContext context = new PreparePassContext(executionIdentity, limits,
                    passNode.getPassIdentifier(), preparation.openPassEditor(
                            passNode.getPassIdentifier()), requestBuilder, sceneSnapshot,
                    cancellationToken);
            helper.prepare(context);
            context.getEditor().finish(true, emptySelection, context.getDrawerConfigurations(), 0L);
        }
    }

    private void buildTasks(FramePlan framePlan, SceneSnapshot sceneSnapshot,
                            CancellationToken cancellationToken,
                            Map<Long, PassExecutionHelper> helpersByPass,
                            FrameResourceView resourceView, RenderTaskBuilder taskBuilder)
            throws RenderingOperationException {
        for (PlannedPass plannedPass : framePlan.getPasses()) {
            PassExecutionHelper helper = helpersByPass.get(plannedPass.getPassIdentifier());
            ResolvedPassContext context = new ResolvedPassContext(
                    framePlan.getExecutionIdentity(), framePlan, plannedPass, resourceView,
                    sceneSnapshot, cancellationToken);
            helper.buildTasks(context, taskBuilder);
        }
    }

    private static List<ResourceNode> publishedResourceNodes(GraphDefinition definition) {
        return List.of();
    }

    private void requireHelpersForEveryPass(GraphDefinition definition,
                                            Map<Long, PassExecutionHelper> helpersByPass)
            throws RenderingOperationException {
        for (RenderPassNode passNode : definition.getPassNodes()) {
            if (!helpersByPass.containsKey(passNode.getPassIdentifier())) {
                throw new RenderingOperationException(new RenderingFailure(
                        RenderingErrorCode.INVALID_ARGUMENT, null, passNode.getPassIdentifier(),
                        null, "framePipeline", "pass has no execution helper", null));
            }
        }
    }

}
