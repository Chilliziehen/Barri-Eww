package BarriEww.Core.Rendering.Execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.FormatCapabilities;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Graph.FrozenGraph;
import BarriEww.Core.Rendering.Graph.GraphDefinition;
import BarriEww.Core.Rendering.Graph.GraphIdentityAllocator;
import BarriEww.Core.Rendering.Graph.GraphPreparationTransaction;
import BarriEww.Core.Rendering.Graph.GraphTestFixtures;
import BarriEww.Core.Rendering.Graph.PassExecutionDomain;
import BarriEww.Core.Rendering.Graph.PassSideEffect;
import BarriEww.Core.Rendering.Graph.PreparedPass;
import BarriEww.Core.Rendering.Graph.RenderPassNode;
import BarriEww.Core.Rendering.Graph.RenderingDescription;
import BarriEww.Core.Rendering.Resources.FrameResourceView;
import BarriEww.Core.Rendering.Resources.LogicalResourceRegistry;
import BarriEww.Core.Rendering.Resources.LogicalResourceSnapshot;
import BarriEww.Core.Rendering.Resources.ResourceRequestBuilder;
import BarriEww.Core.Rendering.Scene.MatrixFourByFour;
import BarriEww.Core.Rendering.Scene.SceneSnapshot;
import BarriEww.Core.Rendering.Scene.ViewSnapshot;
import java.lang.foreign.Arena;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Unit tests for the frame execution stage machine. */
class FrameExecutionTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(191L, 1L, 1L, 0L);

    private static DeviceCapabilities createCapabilities() {
        return new DeviceCapabilities(1L, 0, 0b111L, 8192, 8, 1073741824L, 256L, 16L, true, true,
                true, false, false, false, Map.of(7,
                        new FormatCapabilities(7, 0b11L, 0b10L == 0L ? 0b10 : 0b10, true, false)));
    }

    private static SceneSnapshot createScene(
            BarriEww.Core.Rendering.Assets.AssetManager[] managerHolder) throws Exception {
        BarriEww.Core.Rendering.Assets.AssetManager manager =
                new BarriEww.Core.Rendering.Assets.AssetManager(Map.of(), Map.of(),
                        new java.util.concurrent.AbstractExecutorService() {
                            @Override
                            public void execute(Runnable command) {
                                command.run();
                            }

                            @Override
                            public void shutdown() {
                            }

                            @Override
                            public List<Runnable> shutdownNow() {
                                return List.of();
                            }

                            @Override
                            public boolean isShutdown() {
                                return false;
                            }

                            @Override
                            public boolean isTerminated() {
                                return false;
                            }

                            @Override
                            public boolean awaitTermination(long timeout,
                                                            java.util.concurrent.TimeUnit unit) {
                                return true;
                            }
                        }, 4, 8, 64, 4);
        BarriEww.Core.Rendering.Assets.AssetIdentifier identifier =
                new BarriEww.Core.Rendering.Assets.AssetIdentifier("barrieww", "shader/test");
        manager.publishGeneratedAsset(identifier,
                new BarriEww.Core.Rendering.Assets.ShaderAssetContent(List.of(), List.of()));
        managerHolder[0] = manager;
        ViewSnapshot viewSnapshot = new ViewSnapshot(1L, 1L, 16, 16,
                MatrixFourByFour.createIdentity(), MatrixFourByFour.createIdentity(),
                MatrixFourByFour.createIdentity(), 0.0f, 0.0f, 0.0f, 0.0f, false, null);
        return new SceneSnapshot(m_execution_identity, 1L, manager.snapshot(List.of(identifier)),
                new BarriEww.Core.Rendering.Scene.RenderObjectSnapshot[0],
                new BarriEww.Core.Rendering.Scene.LightSnapshot[0], viewSnapshot);
    }

    private static GraphDefinition createDefinition() {
        return new GraphDefinition(191L, 1L,
                List.of(new RenderPassNode(1L, "pass", new RenderingDescription(List.of(),
                        List.of(), null, null), PassExecutionDomain.GRAPHICS,
                        PassSideEffect.NONE)),
                List.of(), List.of(), List.of(), List.of(), 0L);
    }

    @Test
    void executionAdvancesThroughTheDocumentedStages() throws Exception {
        BarriEww.Core.Rendering.Assets.AssetManager[] managerHolder =
                new BarriEww.Core.Rendering.Assets.AssetManager[1];
        SceneSnapshot sceneSnapshot = createScene(managerHolder);
        GraphDefinition definition = createDefinition();
        FrameExecution execution = new FrameExecution(new Object(), m_execution_identity,
                definition, sceneSnapshot, createCapabilities(), 0);
        assertEquals(FrameStage.CREATED, execution.getStage());
        assertTrue(execution.getFailure().isEmpty());

        GraphPreparationTransaction transaction = new GraphPreparationTransaction(
                m_execution_identity, definition, List.of(),
                RenderingLimits.createDevelopmentDefaults(), 1L, new GraphIdentityAllocator());
        execution.beginPreparation(transaction);
        assertEquals(FrameStage.PREPARING, execution.getStage());

        LogicalResourceRegistry registry = new LogicalResourceRegistry(191L, 2);
        LogicalResourceSnapshot snapshot = registry.freeze(m_execution_identity);
        PreparedPass preparedPass = GraphTestFixtures.createPreparedPass(m_execution_identity, 1L);
        transaction.openPassEditor(1L).finish(true,
                new BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot(
                        m_execution_identity, Map.of()), List.of(), 0L);
        FrozenGraph frozenGraph = transaction.freeze(snapshot);
        execution.publishFrozenGraph(snapshot, frozenGraph);
        assertEquals(FrameStage.FROZEN, execution.getStage());

        execution.beginPlanning();
        FramePlan framePlan = GraphTestFixtures.createPlan(m_execution_identity, preparedPass, 1L);
        execution.publishFramePlan(framePlan);
        assertTrue(execution.hasConfirmedBaseline());
        execution.beginResourceResolution(new ResourceRequestBuilder(m_execution_identity,
                RenderingLimits.createDevelopmentDefaults()));
        execution.beginTaskBuilding(new RenderTaskBuilder(framePlan,
                new FrameResourceView(m_execution_identity, 3L),
                RenderingLimits.createDevelopmentDefaults()));
        execution.publishTaskBatch(new RenderTaskBatch(m_execution_identity, 3L, List.of(),
                List.of(), List.of(), List.of(), List.of(), 0L, Arena.ofConfined()));
        execution.markReadyToSubmit();
        execution.markSubmitted();
        execution.markCompleted();
        assertTrue(execution.isTerminal());
        assertEquals(FrameStage.COMPLETED, execution.getStage());
        execution.retire();
        assertEquals(FrameStage.RETIRED, execution.getStage());
        execution.getTaskBatch().orElseThrow().close();
        sceneSnapshot.close();
        managerHolder[0].close();
    }

    @Test
    void outOfOrderAndPostTerminalTransitionsAreRejected() throws Exception {
        BarriEww.Core.Rendering.Assets.AssetManager[] managerHolder =
                new BarriEww.Core.Rendering.Assets.AssetManager[1];
        SceneSnapshot sceneSnapshot = createScene(managerHolder);
        FrameExecution execution = new FrameExecution(new Object(), m_execution_identity,
                createDefinition(), sceneSnapshot, createCapabilities(), 1);

        assertThrows(RenderingOperationException.class, execution::beginPlanning);
        assertThrows(RenderingOperationException.class, execution::markSubmitted);
        RenderingFailure cancellationFailure = new RenderingFailure(
                RenderingErrorCode.CANCELLED, m_execution_identity, 0L, null, "cancel", "", null);
        execution.markCancelledBeforeSubmit(cancellationFailure);
        assertTrue(execution.isTerminal());
        assertEquals(RenderingErrorCode.CANCELLED,
                execution.getFailure().orElseThrow().getErrorCode());
        assertThrows(RenderingOperationException.class,
                () -> execution.markCancelledBeforeSubmit(cancellationFailure));
        sceneSnapshot.close();
        managerHolder[0].close();
    }

    @Test
    void deviceLossIsolatesInsteadOfCompleting() throws Exception {
        BarriEww.Core.Rendering.Assets.AssetManager[] managerHolder =
                new BarriEww.Core.Rendering.Assets.AssetManager[1];
        SceneSnapshot sceneSnapshot = createScene(managerHolder);
        FrameExecution execution = new FrameExecution(new Object(), m_execution_identity,
                createDefinition(), sceneSnapshot, createCapabilities(), 0);
        execution.markDeviceIsolated(new RenderingFailure(RenderingErrorCode.DEVICE_LOST,
                m_execution_identity, 0L, null, "device", "", null));
        assertEquals(FrameStage.DEVICE_ISOLATED, execution.getStage());
        assertThrows(RenderingOperationException.class, execution::retire);
        assertThrows(IllegalArgumentException.class, () -> new FrameExecution(new Object(),
                new ExecutionIdentity(199L, 1L, 1L, 0L), createDefinition(), sceneSnapshot,
                createCapabilities(), 0));
        sceneSnapshot.close();
        managerHolder[0].close();
    }
}
