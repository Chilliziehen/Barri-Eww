package BarriEww.Core.Rendering.Foundation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** Unit tests that exercise every scalar accessor of the Foundation value types. */
class FoundationAccessorTests {

    @Test
    void resourceHandleAccessorsReturnConstructionValues() {
        ResourceHandle handle = new ResourceHandle(3L, 4, 5L, ResourceKind.MATERIAL);

        assertEquals(3L, handle.getRegistryIdentifier());
        assertEquals(4, handle.getSlotIndex());
        assertEquals(5L, handle.getSlotGeneration());
        assertEquals(ResourceKind.MATERIAL, handle.getResourceKind());
    }

    @Test
    void executionIdentityAccessorsReturnConstructionValues() {
        ExecutionIdentity identity = new ExecutionIdentity(3L, 4L, 5L, 6L);

        assertEquals(3L, identity.getGraphIdentifier());
        assertEquals(4L, identity.getDefinitionRevision());
        assertEquals(5L, identity.getExecutionSequence());
        assertEquals(6L, identity.getViewIdentifier());
    }

    @Test
    void completionTokenAccessorsReturnConstructionValues() {
        CompletionToken token = new CompletionToken(3L, 4, 5L);

        assertEquals(3L, token.getDeviceGeneration());
        assertEquals(4, token.getQueueIdentifier());
        assertEquals(5L, token.getSubmissionSequence());
        assertTrue(token.isSameQueue(new CompletionToken(3L, 4, 9L)));
        assertFalse(token.isSameQueue(new CompletionToken(3L, 5, 5L)));
    }

    @Test
    void minimalFailureDiagnosticOmitsAbsentFields() {
        RenderingFailure failure = new RenderingFailure(RenderingErrorCode.NOT_READY, null, 0L,
                null, "poll", "", null);

        String diagnostic = failure.formatDiagnostic();
        assertFalse(diagnostic.contains("pass="));
        assertFalse(diagnostic.contains("resource="));
        assertFalse(diagnostic.contains(": "));
    }

    @Test
    void requireFormatReturnsTheRegisteredEntry() throws RenderingOperationException {
        FormatCapabilities formatCapabilities = new FormatCapabilities(7, 1L, 1, false, false);
        DeviceCapabilities deviceCapabilities = new DeviceCapabilities(1L, 0, 1L, 1024, 1,
                1024L, 256L, 16L, true, false, false, false, false, false,
                Map.of(7, formatCapabilities));

        assertEquals(formatCapabilities, deviceCapabilities.requireFormat(7));
    }
}
