package BarriEww.Core.Rendering.Foundation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests for the stable error-code protocol and retry classification. */
class RenderingErrorCodeTests {

    @Test
    void protocolCodesAreContiguousAndUnique() {
        Set<Integer> observedCodes = new HashSet<>();
        for (RenderingErrorCode errorCode : RenderingErrorCode.values()) {
            assertTrue(observedCodes.add(errorCode.getProtocolCode()),
                    "duplicate protocol code " + errorCode.getProtocolCode());
        }
        assertEquals(18, observedCodes.size());
        assertEquals(1, RenderingErrorCode.INVALID_ARGUMENT.getProtocolCode());
        assertEquals(18, RenderingErrorCode.NOT_READY.getProtocolCode());
    }

    @Test
    void protocolCodesRoundTrip() {
        for (RenderingErrorCode errorCode : RenderingErrorCode.values()) {
            assertEquals(errorCode,
                    RenderingErrorCode.fromProtocolCode(errorCode.getProtocolCode()));
        }
    }

    @Test
    void unknownProtocolCodesAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> RenderingErrorCode.fromProtocolCode(0));
        assertThrows(IllegalArgumentException.class,
                () -> RenderingErrorCode.fromProtocolCode(19));
    }

    @Test
    void notReadyIsNeverRetryableAsASubmissionFailure() {
        assertFalse(RenderingErrorCode.NOT_READY.isRetryableBeforeSubmission());
        assertTrue(RenderingErrorCode.BUDGET_EXCEEDED.isRetryableBeforeSubmission());
        assertFalse(RenderingErrorCode.SUBMISSION_FAILED.isRetryableBeforeSubmission());
    }
}
