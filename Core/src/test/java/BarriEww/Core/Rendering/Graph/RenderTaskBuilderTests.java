package BarriEww.Core.Rendering.Graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Rendering.Execution.ExecutionDependency;
import BarriEww.Core.Rendering.Execution.NativeExecutionTicket;
import BarriEww.Core.Rendering.Execution.RenderTask;
import BarriEww.Core.Rendering.Execution.RenderTaskBatch;
import BarriEww.Core.Rendering.Execution.RenderTaskBuilder;
import BarriEww.Core.Rendering.Execution.RenderTaskKind;
import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.Set;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Interoperability.NativeRenderingRuntime;
import BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot;
import BarriEww.Core.Rendering.Resources.FrameResourceView;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Unit tests for task building, batch publication and command stream copying. */
class RenderTaskBuilderTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(141L, 1L, 1L, 0L);

    private static FramePlan createScopedPlanWithUse() {
        ResourceHandle handle = new ResourceHandle(5L, 3, 9L, ResourceKind.IMAGE);
        ResourceRange range = ResourceRange.createImageRange(1, 0, 1, 0, 1);
        AttachmentConfiguration attachment = new AttachmentConfiguration(0,
                ResourceReference.forLeaf(handle, range), AttachmentLoadPolicy.CLEAR,
                ResourceStorePolicy.STORE, new double[] {0.0, 0.0, 0.0, 1.0},
                WriteCoverage.FULL_RANGE, false);
        PreparedRenderingScope scope = new PreparedRenderingScope(5L,
                new PassAttachmentConfiguration(List.of(attachment), null,
                        new RenderArea(0, 0, 64, 64)));
        PreparedPass preparedPass = new PreparedPass(1L, 1L, true,
                new RenderingDescription(List.of(), List.of(), null, null),
                new MaterialSelectionSnapshot(m_execution_identity, Map.of()), List.of(), 1L,
                List.of(), List.of(scope));
        PlannedResourceUse plannedUse = new PlannedResourceUse(1L, handle, range,
                AccessMode.WRITE, Set.of(), Set.of(ResourceUsage.COLOR_ATTACHMENT),
                InitializationAction.NONE, WriteCoverage.FULL_RANGE,
                ResourceStorePolicy.STORE, List.of("test"));
        return new FramePlan(m_execution_identity,
                List.of(new PlannedPass(1L, 0, 0, PassExecutionDomain.GRAPHICS, preparedPass,
                        List.of())),
                List.of(plannedUse), List.of(), List.of(), List.of(), List.of(), List.of());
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

    @Test
    void builderEnforcesStableOrderScopeAndUseSubset() throws Exception {
        RenderTaskBuilder builder = new RenderTaskBuilder(createScopedPlanWithUse(),
                new FrameResourceView(m_execution_identity, 7L),
                RenderingLimits.createDevelopmentDefaults());
        long firstBatch = builder.beginSubmissionBatch(1L, 5, List.of());
        assertThrows(RenderingOperationException.class,
                () -> builder.beginSubmissionBatch(1L, 5, List.of()));
        assertThrows(RenderingOperationException.class,
                () -> builder.beginSubmissionBatch(1L, 3, List.of(firstBatch)));
        assertThrows(RenderingOperationException.class,
                () -> builder.appendTask(firstBatch, RenderTaskKind.GRAPHICS, 0L, 7L, null,
                        List.of(0), List.of()));
        assertThrows(RenderingOperationException.class,
                () -> builder.appendTask(firstBatch, RenderTaskKind.COMPUTE, 0L, 5L, null,
                        List.of(0), List.of()));
        assertThrows(RenderingOperationException.class,
                () -> builder.appendTask(firstBatch, RenderTaskKind.GRAPHICS, 0L, 5L, null,
                        List.of(0, 0), List.of()));
        try (Arena localArena = Arena.ofConfined()) {
            MemorySegment commandBytes = localArena.allocate(16L, 8L);
            assertTrue(builder.appendTask(firstBatch, RenderTaskKind.GRAPHICS, 0L, 5L,
                    commandBytes, List.of(0), List.of()) > 0L);
        }
        assertThrows(RenderingOperationException.class,
                () -> builder.appendTask(firstBatch, RenderTaskKind.GRAPHICS, 0L, 5L, null,
                        List.of(0), List.of()));
        RenderTaskBatch taskBatch = builder.finish();
        assertEquals(1, taskBatch.getTasks().size());
        builder.close();

        RenderTaskBuilder uncoveredBuilder = new RenderTaskBuilder(createScopedPlanWithUse(),
                new FrameResourceView(m_execution_identity, 7L),
                RenderingLimits.createDevelopmentDefaults());
        long uncoveredBatch = uncoveredBuilder.beginSubmissionBatch(1L, 0, List.of());
        try (Arena localArena = Arena.ofConfined()) {
            MemorySegment commandBytes = localArena.allocate(16L, 8L);
            assertTrue(uncoveredBuilder.appendTask(uncoveredBatch, RenderTaskKind.COMPUTE, 0L,
                    0L, commandBytes, List.of(), List.of()) > 0L);
        }
        assertThrows(RenderingOperationException.class, uncoveredBuilder::finish);
        uncoveredBuilder.close();
    }

    @Test
    void uploadTasksRejectZeroAndDuplicateIdentities() throws Exception {
        RenderTaskBuilder builder = new RenderTaskBuilder(createPlan(),
                new FrameResourceView(m_execution_identity, 7L),
                RenderingLimits.createDevelopmentDefaults());
        long batchIdentifier = builder.beginSubmissionBatch(1L, 0, List.of());
        assertThrows(RenderingOperationException.class,
                () -> builder.appendUploadTask(batchIdentifier, 0L, List.of(0L), List.of(),
                        List.of()));
        assertTrue(builder.appendUploadTask(batchIdentifier, 0L, List.of(11L), List.of(),
                List.of()) > 0L);
        assertThrows(RenderingOperationException.class,
                () -> builder.appendUploadTask(batchIdentifier, 1L, List.of(11L), List.of(),
                        List.of()));
        builder.close();
    }

    @Test
    void builderPublishesTasksBatchesAndOwnsTheArena() throws Exception {
        RenderTaskBuilder builder = new RenderTaskBuilder(createPlan(),
                new FrameResourceView(m_execution_identity, 7L),
                RenderingLimits.createDevelopmentDefaults());
        long batchIdentifier = builder.beginSubmissionBatch(1L, 0, List.of());
        try (Arena localArena = Arena.ofConfined()) {
            MemorySegment commandBytes = localArena.allocate(16L, 8L);
            commandBytes.set(ValueLayout.JAVA_INT, 0L, 42);
            assertTrue(builder.appendTask(batchIdentifier, RenderTaskKind.GRAPHICS, 0L, 5L,
                    commandBytes, List.of(), List.of()) > 0L);
        }
        RenderTaskBatch taskBatch = builder.finish();
        assertEquals(1, taskBatch.getTasks().size());
        assertEquals(1, taskBatch.getSubmissionBatches().size());
        assertEquals(1, taskBatch.getCommandStreams().size());
        assertEquals(42, taskBatch.getCommandStreams().get(0).get(ValueLayout.JAVA_INT, 0L));
        assertTrue(builder.isFinished());
        assertThrows(RenderingOperationException.class, () -> builder.appendTask(batchIdentifier,
                RenderTaskKind.GRAPHICS, 0L, 5L, null, List.of(), List.of()));
        taskBatch.close();
        taskBatch.close();
        assertTrue(taskBatch.isClosed());
        builder.close();
    }

    @Test
    void builderRejectsInvalidBatchesTasksAndScopes() throws Exception {
        RenderTaskBuilder builder = new RenderTaskBuilder(createPlan(),
                new FrameResourceView(m_execution_identity, 8L),
                RenderingLimits.createDevelopmentDefaults());

        assertThrows(RenderingOperationException.class,
                () -> builder.beginSubmissionBatch(9L, 0, List.of()));
        assertThrows(RenderingOperationException.class,
                () -> builder.beginSubmissionBatch(1L, -1, List.of()));
        long batchIdentifier = builder.beginSubmissionBatch(1L, 0, List.of());
        assertThrows(RenderingOperationException.class,
                () -> builder.beginSubmissionBatch(2L, 1, List.of(99L)));
        assertThrows(RenderingOperationException.class,
                () -> builder.appendTask(99L, RenderTaskKind.COMPUTE, 0L, 0L, null, List.of(),
                        List.of()));
        assertThrows(RenderingOperationException.class,
                () -> builder.appendTask(batchIdentifier, RenderTaskKind.UPLOAD, 0L, 0L, null,
                        List.of(), List.of()));
        RenderingOperationException undeclaredUse = assertThrows(
                RenderingOperationException.class,
                () -> builder.appendTask(batchIdentifier, RenderTaskKind.COMPUTE, 0L, 0L, null,
                        List.of(0), List.of()));
        assertEquals(RenderingErrorCode.UNDECLARED_ACCESS,
                undeclaredUse.getFailure().getErrorCode());
        assertThrows(RenderingOperationException.class,
                () -> builder.appendTask(batchIdentifier, RenderTaskKind.COMPUTE, 0L, 0L, null,
                        List.of(), List.of(5L)));
        assertThrows(RenderingOperationException.class,
                () -> builder.appendUploadTask(batchIdentifier, 0L, List.of(), List.of(),
                        List.of()));
        assertThrows(RenderingOperationException.class, builder::finish);
        builder.close();
        builder.close();
    }

    @Test
    void uploadTasksCarryIdentitiesAndNoCommandStream() throws Exception {
        RenderTaskBuilder builder = new RenderTaskBuilder(createPlan(),
                new FrameResourceView(m_execution_identity, 9L),
                RenderingLimits.createDevelopmentDefaults());
        long batchIdentifier = builder.beginSubmissionBatch(1L, 0, List.of());
        assertTrue(builder.appendUploadTask(batchIdentifier, 1L, List.of(3L), List.of(),
                List.of()) > 0L);
        RenderTaskBatch taskBatch = builder.finish();
        RenderTask uploadTask = taskBatch.getTasks().get(0);
        assertEquals(RenderTaskKind.UPLOAD, uploadTask.getTaskKind());
        assertEquals(-1, uploadTask.getCommandStreamIndex());
        assertEquals(List.of(3L), uploadTask.getUploadIdentifiers());
        assertFalse(taskBatch.getSubmissionBatches().isEmpty());
        taskBatch.close();
        builder.close();
    }

    @Test
    void builderRecordsExecutionDependenciesAndRejectsReleasedTickets() throws Exception {
        NativeRenderingRuntime runtime = new NativeRenderingRuntime(1L);
        NativeExecutionTicket predecessorTicket = runtime.issueTicket(m_execution_identity, 51L);
        RenderTaskBuilder builder = new RenderTaskBuilder(createPlan(),
                new FrameResourceView(m_execution_identity, 21L),
                RenderingLimits.createDevelopmentDefaults());
        long batchIdentifier = builder.beginSubmissionBatch(1L, 0, List.of());
        builder.appendUploadTask(batchIdentifier, 0L, List.of(1L), List.of(), List.of());
        ExecutionDependency dependency = new ExecutionDependency(predecessorTicket, 4L,
                batchIdentifier);
        builder.addExecutionDependency(dependency);

        RenderTaskBatch taskBatch = builder.finish();
        assertEquals(1, taskBatch.getExecutionDependencies().size());
        assertEquals(4L, taskBatch.getExecutionDependencies().get(0)
                .getPredecessorSubmissionBatchIdentifier());
        assertEquals(21L, taskBatch.getFrameTableIdentifier());
        assertTrue(taskBatch.getResourceUses().isEmpty());
        taskBatch.close();
        assertThrows(IllegalStateException.class, taskBatch::getCommandStreams);

        predecessorTicket.close();
        RenderTaskBuilder rejectingBuilder = new RenderTaskBuilder(createPlan(),
                new FrameResourceView(m_execution_identity, 22L),
                RenderingLimits.createDevelopmentDefaults());
        long rejectingBatch = rejectingBuilder.beginSubmissionBatch(1L, 0, List.of());
        RenderingOperationException releasedTicketFailure = assertThrows(
                RenderingOperationException.class,
                () -> rejectingBuilder.addExecutionDependency(
                        new ExecutionDependency(predecessorTicket, 4L, rejectingBatch)));
        assertEquals(RenderingErrorCode.STALE_HANDLE,
                releasedTicketFailure.getFailure().getErrorCode());
        assertThrows(RenderingOperationException.class,
                () -> rejectingBuilder.addExecutionDependency(new ExecutionDependency(
                        runtime.issueTicket(m_execution_identity, 52L), 4L, 99L)));
        rejectingBuilder.close();
        runtime.close();
    }
}
