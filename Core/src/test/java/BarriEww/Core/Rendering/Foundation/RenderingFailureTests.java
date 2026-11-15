package BarriEww.Core.Rendering.Foundation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Unit tests for structured failure values and their bounded diagnostics. */
class RenderingFailureTests {

    @Test
    void blankOperationNameIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new RenderingFailure(
                RenderingErrorCode.INVALID_ARGUMENT, null, 0L, null, "  ", "", null));
    }

    @Test
    void negativePassIdentifierIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new RenderingFailure(
                RenderingErrorCode.INVALID_ARGUMENT, null, -1L, null, "compile", "", null));
    }

    @Test
    void nullFieldsAreReportedSeparately() {
        assertThrows(NullPointerException.class, () -> new RenderingFailure(
                null, null, 0L, null, "compile", "", null));
        assertThrows(NullPointerException.class, () -> new RenderingFailure(
                RenderingErrorCode.INVALID_ARGUMENT, null, 0L, null, null, "", null));
    }

    @Test
    void diagnosticsCarryIdentityChainAndTruncateDetail() {
        ExecutionIdentity identity = new ExecutionIdentity(4L, 5L, 6L, 0L);
        ResourceHandle handle = new ResourceHandle(1L, 2, 3L, ResourceKind.IMAGE);
        String longDetail = "x".repeat(400);
        RenderingFailure failure = new RenderingFailure(RenderingErrorCode.INVALID_RANGE,
                identity, 9L, handle, "recordPass", longDetail, null);

        String diagnostic = failure.formatDiagnostic();
        assertTrue(diagnostic.contains("INVALID_RANGE"));
        assertTrue(diagnostic.contains("recordPass"));
        assertTrue(diagnostic.contains("pass=9"));
        assertTrue(diagnostic.contains("generation=3"));
        assertTrue(diagnostic.length() < 520);
    }

    @Test
    void exceptionPreservesTheFailureInstance() {
        RenderingFailure failure = new RenderingFailure(RenderingErrorCode.NOT_READY, null, 0L,
                null, "readCompletedOutput", "", null);
        RenderingOperationException exception = new RenderingOperationException(failure);

        assertEquals(failure, exception.getFailure());
        assertEquals(Optional.empty(), Optional.ofNullable(exception.getCause()));
    }

    @Test
    void optionalExecutionIdentityIsPreservedAsNull() {
        RenderingFailure failure = new RenderingFailure(RenderingErrorCode.CANCELLED, null, 0L,
                null, "cancelExecution", "", null);

        assertNull(failure.getExecutionIdentity());
        assertNull(failure.getResourceHandle());
    }
}
