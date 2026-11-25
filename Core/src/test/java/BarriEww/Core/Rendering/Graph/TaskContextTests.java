package BarriEww.Core.Rendering.Graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Rendering.Execution.DrawerContext;
import BarriEww.Core.Rendering.Execution.RenderTaskBuilder;
import BarriEww.Core.Rendering.Execution.RenderTaskKind;
import BarriEww.Core.Rendering.Execution.ResolvedPassContext;
import BarriEww.Core.Rendering.Extensions.PreparedDrawerConfiguration;
import BarriEww.Core.Rendering.Foundation.CancellationToken;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot;
import BarriEww.Core.Rendering.Resources.FrameResourceView;
import BarriEww.Core.Rendering.Scene.AxisAlignedBounds;
import BarriEww.Core.Rendering.Scene.MatrixFourByFour;
import BarriEww.Core.Rendering.Scene.SceneSnapshot;
import BarriEww.Core.Rendering.Scene.ViewSnapshot;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Unit tests for pass and drawer contexts plus task builder budgets. */
class TaskContextTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(151L, 1L, 1L, 0L);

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
        managerHolder[0] = manager;
        BarriEww.Core.Rendering.Assets.AssetIdentifier identifier =
                new BarriEww.Core.Rendering.Assets.AssetIdentifier("barrieww", "shader/test");
        manager.publishGeneratedAsset(identifier,
                new BarriEww.Core.Rendering.Assets.ShaderAssetContent(List.of(), List.of()));
        ViewSnapshot viewSnapshot = new ViewSnapshot(1L, 1L, 16, 16,
                MatrixFourByFour.createIdentity(), MatrixFourByFour.createIdentity(),
                MatrixFourByFour.createIdentity(), 0.0f, 0.0f, 0.0f, 0.0f, false, null);
        return new SceneSnapshot(m_execution_identity, 1L, manager.snapshot(List.of(identifier)),
                new BarriEww.Core.Rendering.Scene.RenderObjectSnapshot[0],
                new BarriEww.Core.Rendering.Scene.LightSnapshot[0], viewSnapshot);
    }

    private static FramePlan createPlan() {
        PreparedPass preparedPass = new PreparedPass(1L, 1L, true,
                new RenderingDescription(List.of(), List.of(), null, null),
                new MaterialSelectionSnapshot(m_execution_identity, Map.of()), List.of(), 0L,
                List.of(), List.of());
        return new FramePlan(m_execution_identity,
                List.of(new PlannedPass(1L, 0, 0, PassExecutionDomain.GRAPHICS, preparedPass,
                        List.of())),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    }

    private static FrameResourceView closedViewSource(FrameResourceView resourceView) {
        return resourceView;
    }

    @Test
    void passAndDrawerContextsValidateExecutionIdentities() throws Exception {
        BarriEww.Core.Rendering.Assets.AssetManager[] managerHolder = new BarriEww.Core.Rendering.Assets.AssetManager[1];
        SceneSnapshot sceneSnapshot = createScene(managerHolder);
        MaterialSelectionSnapshot selectionSnapshot = new MaterialSelectionSnapshot(
                m_execution_identity, Map.of());
        FrameResourceView resourceView = new FrameResourceView(m_execution_identity, 11L);
        ResolvedPassContext passContext = new ResolvedPassContext(m_execution_identity,
                createPlan(), createPlan().getPass(1L), resourceView, sceneSnapshot,
                new CancellationToken());
        assertEquals(m_execution_identity, passContext.getExecutionIdentity());
        assertEquals(1L, passContext.getPlannedPass().getPassIdentifier());

        PreparedDrawerConfiguration configuration = new PreparedDrawerConfiguration() {
            @Override
            public String getDrawerTypeIdentifier() {
                return "dev.barrieww.drawer";
            }

            @Override
            public long getImplementationRevision() {
                return 1L;
            }

            @Override
            public void validateImmutableSnapshot() {
            }
        };
        DrawerContext drawerContext = new DrawerContext(configuration, sceneSnapshot, passContext,
                selectionSnapshot, new CancellationToken());
        assertEquals("dev.barrieww.drawer", drawerContext.getConfiguration().getDrawerTypeIdentifier());
        assertEquals(sceneSnapshot, drawerContext.getSceneSnapshot());
        assertEquals(selectionSnapshot, drawerContext.getMaterialSelectionSnapshot());

        ExecutionIdentity otherIdentity = new ExecutionIdentity(152L, 1L, 1L, 0L);
        assertThrows(IllegalArgumentException.class, () -> new ResolvedPassContext(otherIdentity,
                createPlan(), createPlan().getPass(1L), closedViewSource(resourceView),
                sceneSnapshot, new CancellationToken()));
        FrameResourceView closedView = new FrameResourceView(m_execution_identity, 12L);
        closedView.close();
        assertThrows(IllegalArgumentException.class, () -> new ResolvedPassContext(
                m_execution_identity, createPlan(), createPlan().getPass(1L), closedView,
                sceneSnapshot, new CancellationToken()));
        assertThrows(IllegalArgumentException.class, () -> new DrawerContext(configuration,
                sceneSnapshot, new ResolvedPassContext(m_execution_identity, createPlan(),
                        createPlan().getPass(1L), resourceView, sceneSnapshot,
                        new CancellationToken()),
                new MaterialSelectionSnapshot(otherIdentity, Map.of()), new CancellationToken()));
        sceneSnapshot.close();
        resourceView.close();
        managerHolder[0].close();
    }

    @Test
    void taskBudgetsAndCloseReleaseTheView() throws Exception {
        RenderTaskBuilder tinyTaskBuilder = new RenderTaskBuilder(createPlan(),
                new FrameResourceView(m_execution_identity, 13L),
                new RenderingLimits(8, 8, 8, 8, 1, 1024L, 16L, 1, 1, 1, 1, 1024L));
        long batchIdentifier = tinyTaskBuilder.beginSubmissionBatch(1L, 0, List.of());
        tinyTaskBuilder.appendUploadTask(batchIdentifier, 0L, List.of(1L), List.of(), List.of());
        RenderingOperationException taskBudgetFailure = assertThrows(
                RenderingOperationException.class, () -> tinyTaskBuilder.appendUploadTask(
                        batchIdentifier, 1L, List.of(2L), List.of(), List.of()));
        assertEquals(RenderingErrorCode.BUDGET_EXCEEDED,
                taskBudgetFailure.getFailure().getErrorCode());
        tinyTaskBuilder.close();

        RenderTaskBuilder commandBudgetBuilder = new RenderTaskBuilder(createPlan(),
                new FrameResourceView(m_execution_identity, 14L),
                new RenderingLimits(8, 8, 8, 8, 8, 1024L, 8L, 1, 1, 1, 1, 1024L));
        long commandBatchIdentifier = commandBudgetBuilder.beginSubmissionBatch(1L, 0, List.of());
        try (java.lang.foreign.Arena localArena = java.lang.foreign.Arena.ofConfined()) {
            java.lang.foreign.MemorySegment oversizedCommandStream = localArena.allocate(16L, 8L);
            RenderingOperationException commandBudgetFailure = assertThrows(
                    RenderingOperationException.class,
                    () -> commandBudgetBuilder.appendTask(commandBatchIdentifier,
                            RenderTaskKind.COMPUTE, 0L, 0L, oversizedCommandStream, List.of(),
                            List.of()));
            assertEquals(RenderingErrorCode.BUDGET_EXCEEDED,
                    commandBudgetFailure.getFailure().getErrorCode());
        }
        commandBudgetBuilder.close();

        FrameResourceView releasedView = new FrameResourceView(m_execution_identity, 15L);
        RenderTaskBuilder releasingBuilder = new RenderTaskBuilder(createPlan(), releasedView,
                RenderingLimits.createDevelopmentDefaults());
        releasingBuilder.close();
        assertTrue(releasedView.isClosed());
    }
}
