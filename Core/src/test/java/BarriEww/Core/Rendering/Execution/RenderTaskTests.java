package BarriEww.Core.Rendering.Execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit tests for task categories, task values and batch descriptions. */
class RenderTaskTests {

    @Test
    void taskKindAndExecutionStateUseExplicitProtocolValues() {
        assertEquals(5, RenderTaskKind.values().length);
        assertEquals(1, RenderTaskKind.GRAPHICS.getProtocolValue());
        assertEquals(5, RenderTaskKind.UPLOAD.getProtocolValue());
        assertEquals(RenderTaskKind.COPY, RenderTaskKind.fromProtocolValue(3));
        assertThrows(IllegalArgumentException.class, () -> RenderTaskKind.fromProtocolValue(0));

        assertEquals(13, ExecutionState.values().length);
        assertEquals(13, ExecutionState.RETIRED.getProtocolValue());
        assertEquals(ExecutionState.DEVICE_LOST, ExecutionState.fromProtocolValue(12));
        assertThrows(IllegalArgumentException.class, () -> ExecutionState.fromProtocolValue(14));
    }

    @Test
    void graphicsTaskValidatesScopeAndCombinations() {
        RenderTask graphicsTask = new RenderTask(1L, 2L, 3L, RenderTaskKind.GRAPHICS, 0L, 7L, 0,
                List.of(), List.of(0, 1), List.of());

        assertEquals(1L, graphicsTask.getTaskIdentifier());
        assertEquals(RenderTaskKind.GRAPHICS, graphicsTask.getTaskKind());
        assertEquals(7L, graphicsTask.getRenderingScopeIdentifier());
        assertEquals(List.of(0, 1), graphicsTask.getResourceUseIndices());
        assertTrue(graphicsTask.toString().contains("GRAPHICS"));
        assertEquals(graphicsTask, new RenderTask(1L, 2L, 3L, RenderTaskKind.GRAPHICS, 0L, 7L, 0,
                List.of(), List.of(0, 1), List.of()));
        assertEquals(graphicsTask.hashCode(), new RenderTask(1L, 2L, 3L, RenderTaskKind.GRAPHICS,
                0L, 7L, 0, List.of(), List.of(0, 1), List.of()).hashCode());
        assertNotEquals(graphicsTask, new RenderTask(1L, 2L, 3L, RenderTaskKind.COMPUTE, 0L, 0L,
                0, List.of(), List.of(0, 1), List.of()));

        assertThrows(IllegalArgumentException.class, () -> new RenderTask(0L, 2L, 3L,
                RenderTaskKind.GRAPHICS, 0L, 7L, 0, List.of(), List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new RenderTask(1L, 2L, 3L,
                RenderTaskKind.GRAPHICS, 0L, 0L, 0, List.of(), List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new RenderTask(1L, 2L, 3L,
                RenderTaskKind.COMPUTE, 0L, 0L, -1, List.of(), List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new RenderTask(1L, 2L, 3L,
                RenderTaskKind.COMPUTE, 0L, 0L, 0, List.of(5L), List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new RenderTask(1L, 2L, 3L,
                RenderTaskKind.COMPUTE, 0L, 0L, 0, List.of(), List.of(-1), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new RenderTask(1L, 2L, 3L,
                RenderTaskKind.COMPUTE, 0L, 0L, 0, List.of(), List.of(), List.of(1L)));
    }

    @Test
    void uploadTaskRequiresUploadIdentitiesAndNoCommandStream() {
        RenderTask uploadTask = new RenderTask(4L, 5L, 6L, RenderTaskKind.UPLOAD, 1L, 0L, -1,
                List.of(11L, 12L), List.of(), List.of());

        assertEquals(List.of(11L, 12L), uploadTask.getUploadIdentifiers());
        assertEquals(-1, uploadTask.getCommandStreamIndex());
        assertThrows(IllegalArgumentException.class, () -> new RenderTask(4L, 5L, 6L,
                RenderTaskKind.UPLOAD, 1L, 0L, 0, List.of(11L), List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new RenderTask(4L, 5L, 6L,
                RenderTaskKind.UPLOAD, 1L, 0L, -1, List.of(), List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new RenderTask(4L, 5L, 6L,
                RenderTaskKind.UPLOAD, 1L, 0L, -1, List.of(11L, 11L), List.of(), List.of()));
    }

    @Test
    void batchDescriptionKeepsOrderAndRejectsEmptyTaskList() {
        SubmissionBatchDescription batchDescription = new SubmissionBatchDescription(8L, 2L, 1,
                List.of(1L, 2L), List.of(7L), List.of(0, 3));

        assertEquals(8L, batchDescription.getSubmissionBatchIdentifier());
        assertEquals(2L, batchDescription.getPassIdentifier());
        assertEquals(1, batchDescription.getStableOrderIndex());
        assertEquals(List.of(1L, 2L), batchDescription.getTaskIdentifiers());
        assertEquals(List.of(7L), batchDescription.getPredecessorBatchIdentifiers());
        assertEquals(List.of(0, 3), batchDescription.getResourceUseIndices());

        assertThrows(IllegalArgumentException.class,
                () -> new SubmissionBatchDescription(8L, 2L, 1, List.of(), List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new SubmissionBatchDescription(0L, 2L,
                1, List.of(1L), List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new SubmissionBatchDescription(8L, 2L,
                -1, List.of(1L), List.of(), List.of()));
    }
}
