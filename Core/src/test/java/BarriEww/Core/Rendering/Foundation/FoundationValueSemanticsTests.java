package BarriEww.Core.Rendering.Foundation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** Unit tests covering equality, hashing and diagnostic branches of the value types. */
class FoundationValueSemanticsTests {

    @Test
    void resourceHandleEqualityRejectsOtherTypesAndIdenticalReference() {
        ResourceHandle handle = new ResourceHandle(1L, 0, 1L, ResourceKind.IMAGE);

        assertTrue(handle.equals(handle));
        assertFalse(handle.equals("not a handle"));
        assertFalse(handle.equals(null));
        assertEquals(handle.hashCode(), handle.hashCode());
    }

    @Test
    void executionIdentityEqualityRejectsOtherTypesAndHashesConsistently() {
        ExecutionIdentity identity = new ExecutionIdentity(1L, 2L, 3L, 4L);

        assertTrue(identity.equals(identity));
        assertFalse(identity.equals(new Object()));
        assertEquals(identity.hashCode(), new ExecutionIdentity(1L, 2L, 3L, 4L).hashCode());
        assertTrue(identity.toString().contains("sequence=3"));
    }

    @Test
    void completionTokenEqualityAndDiagnostics() {
        CompletionToken token = new CompletionToken(1L, 0, 5L);

        assertTrue(token.equals(token));
        assertFalse(token.equals("not a token"));
        assertNotEquals(token, new CompletionToken(1L, 1, 5L));
        assertEquals(token.hashCode(), new CompletionToken(1L, 0, 5L).hashCode());
        assertTrue(token.toString().contains("sequence=5"));
    }

    @Test
    void renderingFailureExposesEveryField() {
        ExecutionIdentity identity = new ExecutionIdentity(1L, 1L, 1L, 0L);
        ResourceHandle handle = new ResourceHandle(1L, 0, 1L, ResourceKind.BUFFER);
        IllegalStateException cause = new IllegalStateException("cause");
        RenderingFailure failure = new RenderingFailure(RenderingErrorCode.INTERNAL_FAILURE,
                identity, 0L, handle, "resolve", "detail", cause);

        assertEquals(RenderingErrorCode.INTERNAL_FAILURE, failure.getErrorCode());
        assertEquals(identity, failure.getExecutionIdentity());
        assertEquals(0L, failure.getPassIdentifier());
        assertEquals(handle, failure.getResourceHandle());
        assertEquals("resolve", failure.getOperationName());
        assertEquals("detail", failure.getDetail());
        assertEquals(cause, failure.getCause());
        assertEquals(failure.formatDiagnostic(), failure.toString());
        assertNull(new RenderingFailure(RenderingErrorCode.CANCELLED, null, 0L, null,
                "cancel", null, null).getCause());
    }

    @Test
    void limitsRejectEveryNonPositiveFieldIndependently() {
        assertThrows(IllegalArgumentException.class,
                () -> new RenderingLimits(1, 1, 1, 1, 0, 1L, 1L, 1, 1, 1, 1, 1L));
        assertThrows(IllegalArgumentException.class,
                () -> new RenderingLimits(1, 1, 1, 1, 1, 1L, 1L, 0, 1, 1, 1, 1L));
        assertThrows(IllegalArgumentException.class,
                () -> new RenderingLimits(1, 1, 1, 1, 1, 1L, 1L, 1, 0, 1, 1, 1L));
        assertThrows(IllegalArgumentException.class,
                () -> new RenderingLimits(1, 1, 1, 1, 1, 1L, 1L, 1, 1, 0, 1, 1L));
        assertThrows(IllegalArgumentException.class,
                () -> new RenderingLimits(1, 1, 1, 1, 1, 1L, 1L, 1, 1, 1, 0, 1L));
        assertThrows(IllegalArgumentException.class,
                () -> new RenderingLimits(1, 1, 1, 1, 1, 1L, 1L, 1, 1, 1, 1, 0L));
        assertThrows(IllegalArgumentException.class,
                () -> new RenderingLimits(1, 0, 1, 1, 1, 1L, 1L, 1, 1, 1, 1, 1L));
        assertThrows(IllegalArgumentException.class,
                () -> new RenderingLimits(1, 1, 0, 1, 1, 1L, 1L, 1, 1, 1, 1, 1L));
        assertThrows(IllegalArgumentException.class,
                () -> new RenderingLimits(1, 1, 1, 0, 1, 1L, 1L, 1, 1, 1, 1, 1L));
    }

    @Test
    void capabilitiesRejectInvalidQueueIdentifierAndMissingFormatTable() {
        assertThrows(IllegalArgumentException.class,
                () -> new DeviceCapabilities(1L, -1, 1L, 1024, 1, 1024L, 256L, 16L,
                        true, false, false, false, false, false, Map.of()));
        assertThrows(NullPointerException.class,
                () -> new DeviceCapabilities(1L, 0, 1L, 1024, 1, 1024L, 256L, 16L,
                        true, false, false, false, false, false, null));
        assertThrows(IllegalArgumentException.class,
                () -> new DeviceCapabilities(1L, 0, 1L, 1024, 0, 1024L, 256L, 16L,
                        true, false, false, false, false, false, Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new DeviceCapabilities(1L, 0, 1L, 1024, 1, 0L, 256L, 16L,
                        true, false, false, false, false, false, Map.of()));
    }

    @Test
    void arithmeticRejectsNegativeAlignmentAndCapacity() {
        assertThrows(IllegalArgumentException.class,
                () -> CheckedArithmetic.alignByteOffset(-1L, 16L));
        assertThrows(IllegalArgumentException.class,
                () -> CheckedArithmetic.requireContainedRange(-1L, 0L, 0L));
        assertThrows(IllegalArgumentException.class,
                () -> CheckedArithmetic.requireContainedRange(1L, -1L, 0L));
        assertThrows(IllegalArgumentException.class,
                () -> CheckedArithmetic.requireContainedRange(1L, 0L, -1L));
    }
}
