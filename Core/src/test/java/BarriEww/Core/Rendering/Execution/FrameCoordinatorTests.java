package BarriEww.Core.Rendering.Execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.FormatCapabilities;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Graph.GraphDefinition;
import BarriEww.Core.Rendering.Graph.GraphIdentityAllocator;
import BarriEww.Core.Rendering.Graph.GraphTestFixtures;
import BarriEww.Core.Rendering.Graph.PassExecutionDomain;
import BarriEww.Core.Rendering.Graph.PassSideEffect;
import BarriEww.Core.Rendering.Graph.PreparedPass;
import BarriEww.Core.Rendering.Graph.RenderPassNode;
import BarriEww.Core.Rendering.Graph.RenderingDescription;
import BarriEww.Core.Rendering.Resources.FrameResourceView;
import BarriEww.Core.Rendering.Resources.ResourceRequestBuilder;
import BarriEww.Core.Rendering.Scene.MatrixFourByFour;
import BarriEww.Core.Rendering.Scene.SceneSnapshot;
import BarriEww.Core.Rendering.Scene.ViewSnapshot;
import java.lang.foreign.Arena;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Unit tests for execution allocation, stage driving and cancellation. */
class FrameCoordinatorTests {

    private static ExecutionIdentity m_scene_identity;

    private static DeviceCapabilities createCapabilities() {
        return new DeviceCapabilities(1L, 0, 0b111L, 8192, 8, 1073741824L, 256L, 16L, true, true,
                true, false, false, false, Map.of(7,
                        new FormatCapabilities(7, 0b11L, 0b10, true, false)));
    }

    private static SceneSnapshot createScene(
            BarriEww.Core.Rendering.Assets.AssetManager[] managerHolder, long executionSequence)
            throws Exception {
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
        m_scene_identity = new ExecutionIdentity(201L, 1L, executionSequence, 1L);
        ViewSnapshot viewSnapshot = new ViewSnapshot(1L, 1L, 16, 16,
                MatrixFourByFour.createIdentity(), MatrixFourByFour.createIdentity(),
                MatrixFourByFour.createIdentity(), 0.0f, 0.0f, 0.0f, 0.0f, false, null);
        return new SceneSnapshot(m_scene_identity, 1L, manager.snapshot(List.of(identifier)),
                new BarriEww.Core.Rendering.Scene.RenderObjectSnapshot[0],
                new BarriEww.Core.Rendering.Scene.LightSnapshot[0], viewSnapshot);
    }

    private static GraphDefinition createDefinition() {
        return new GraphDefinition(201L, 1L,
                List.of(new RenderPassNode(1L, "pass", new RenderingDescription(List.of(),
                        List.of(), null, null), PassExecutionDomain.GRAPHICS,
                        PassSideEffect.NONE)),
                List.of(), List.of(), List.of(), List.of(), 0L);
    }

    @Test
    void coordinatorAllocatesAndDrivesOneExecutionToCompletion() throws Exception {
        BarriEww.Core.Rendering.Assets.AssetManager[] managerHolder =
                new BarriEww.Core.Rendering.Assets.AssetManager[1];
        SceneSnapshot sceneSnapshot = createScene(managerHolder, 1L);
        FrameCoordinator coordinator = new FrameCoordinator(
                RenderingLimits.createDevelopmentDefaults(), new GraphIdentityAllocator());
        FrameExecution execution = coordinator.beginFrame(createDefinition(), sceneSnapshot,
                createCapabilities(), 0);
        assertEquals(1L, execution.getExecutionIdentity().getExecutionSequence());
        assertEquals(FrameAdvanceStatus.WAITING, coordinator.getAdvanceStatus(execution));
        assertEquals(1, coordinator.getLiveExecutionCount());

        BarriEww.Core.Rendering.Graph.GraphPreparationTransaction transaction =
                new BarriEww.Core.Rendering.Graph.GraphPreparationTransaction(
                        execution.getExecutionIdentity(), createDefinition(), List.of(),
                        RenderingLimits.createDevelopmentDefaults(), 1L,
                        new GraphIdentityAllocator());
        coordinator.beginPreparation(execution, transaction);
        BarriEww.Core.Rendering.Resources.LogicalResourceRegistry registry =
                new BarriEww.Core.Rendering.Resources.LogicalResourceRegistry(201L, 2);
        BarriEww.Core.Rendering.Resources.LogicalResourceSnapshot logicalSnapshot =
                registry.freeze(execution.getExecutionIdentity());
        transaction.openPassEditor(1L).finish(true,
                new BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot(
                        execution.getExecutionIdentity(), Map.of()), List.of(), 0L);
        BarriEww.Core.Rendering.Graph.FrozenGraph frozenGraph = transaction.freeze(logicalSnapshot);
        coordinator.publishFrozenGraph(execution, logicalSnapshot, frozenGraph);
        PreparedPass preparedPass = GraphTestFixtures.createPreparedPass(
                execution.getExecutionIdentity(), 1L);
        FramePlan framePlan = GraphTestFixtures.createPlan(execution.getExecutionIdentity(),
                preparedPass, 1L);
        coordinator.publishFramePlan(execution, framePlan);
        assertEquals(FrameAdvanceStatus.PROGRESSED, coordinator.getAdvanceStatus(execution));
        coordinator.beginResourceResolution(execution, new ResourceRequestBuilder(
                execution.getExecutionIdentity(), RenderingLimits.createDevelopmentDefaults()));
        coordinator.beginTaskBuilding(execution, new RenderTaskBuilder(framePlan,
                new FrameResourceView(execution.getExecutionIdentity(), 5L),
                RenderingLimits.createDevelopmentDefaults()));
        coordinator.publishTaskBatch(execution, new RenderTaskBatch(
                execution.getExecutionIdentity(), 5L, List.of(), List.of(), List.of(), List.of(),
                List.of(), 0L, Arena.ofConfined()));
        coordinator.markReadyToSubmit(execution);
        coordinator.markSubmitted(execution);
        coordinator.markCompleted(execution);
        assertEquals(FrameAdvanceStatus.COMPLETE, coordinator.getAdvanceStatus(execution));
        coordinator.retire(execution);
        assertEquals(0, coordinator.getLiveExecutionCount());
        coordinator.close();
        coordinator.close();
        assertTrue(coordinator.isClosed());
        sceneSnapshot.close();
        managerHolder[0].close();
    }

    @Test
    void coordinatorRejectsForeignExecutionsCancellationAndClosedState() throws Exception {
        BarriEww.Core.Rendering.Assets.AssetManager[] managerHolder =
                new BarriEww.Core.Rendering.Assets.AssetManager[1];
        SceneSnapshot sceneSnapshot = createScene(managerHolder, 1L);
        FrameCoordinator firstCoordinator = new FrameCoordinator(
                RenderingLimits.createDevelopmentDefaults(), new GraphIdentityAllocator());
        FrameCoordinator secondCoordinator = new FrameCoordinator(
                RenderingLimits.createDevelopmentDefaults(), new GraphIdentityAllocator());
        FrameExecution execution = firstCoordinator.beginFrame(createDefinition(), sceneSnapshot,
                createCapabilities(), 0);

        assertThrows(RenderingOperationException.class,
                () -> secondCoordinator.markReadyToSubmit(execution));
        assertThrows(IllegalArgumentException.class,
                () -> firstCoordinator.getExecution(9L));
        firstCoordinator.requestCancellation(execution);
        assertEquals(FrameAdvanceStatus.CANCELLED,
                firstCoordinator.getAdvanceStatus(execution));
        assertThrows(RenderingOperationException.class,
                () -> firstCoordinator.requestCancellation(execution));
        assertThrows(RenderingOperationException.class,
                () -> firstCoordinator.markCompleted(execution));
        firstCoordinator.close();
        assertThrows(RenderingOperationException.class,
                () -> firstCoordinator.beginFrame(createDefinition(), sceneSnapshot,
                        createCapabilities(), 0));
        assertFalse(execution.getFailure().isEmpty());
        secondCoordinator.close();
        sceneSnapshot.close();
        managerHolder[0].close();
    }

    @Test
    void coordinatorEnforcesInFlightBudget() throws Exception {
        BarriEww.Core.Rendering.Assets.AssetManager[] managerHolder =
                new BarriEww.Core.Rendering.Assets.AssetManager[1];
        SceneSnapshot sceneSnapshot = createScene(managerHolder, 1L);
        FrameCoordinator coordinator = new FrameCoordinator(
                new RenderingLimits(8, 8, 8, 8, 8, 1024L, 1024L, 1, 1, 1, 1, 1024L),
                new GraphIdentityAllocator());
        coordinator.beginFrame(createDefinition(), sceneSnapshot, createCapabilities(), 0);
        RenderingOperationException budgetFailure = assertThrows(
                RenderingOperationException.class,
                () -> coordinator.beginFrame(createDefinition(), sceneSnapshot,
                        createCapabilities(), 0));
        assertEquals(RenderingErrorCode.BUDGET_EXCEEDED,
                budgetFailure.getFailure().getErrorCode());
        coordinator.close();
        sceneSnapshot.close();
        managerHolder[0].close();
    }
}
