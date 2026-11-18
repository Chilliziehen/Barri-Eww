package BarriEww.Core.Rendering.Execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Unit tests for presentation vocabulary, frame tokens and outcomes. */
class PresentationValueTests {

    @Test
    void vocabularyUsesExplicitProtocolValues() {
        assertEquals(3, PresentationMode.values().length);
        assertEquals(1, PresentationMode.CLEAR.getProtocolValue());
        assertEquals(3, PresentationMode.WORLD_WITH_HOST_OVERLAY.getProtocolValue());
        assertEquals(8, PresentationOutcomeState.values().length);
        assertEquals(0, PresentationOutcomeState.NONE.getProtocolValue());
        assertEquals(7, PresentationOutcomeState.DEVICE_LOST.getProtocolValue());
        assertEquals(3, PresentationColorEncoding.values().length);
        assertEquals(4, PresentationAlphaMode.values().length);
        assertEquals(2, PresentationCompositionPolicy.values().length);
        assertEquals(2, PresentationHostContentKind.values().length);
        assertEquals(PresentationMode.HOST_COPY, PresentationMode.fromProtocolValue(2));
        assertEquals(PresentationAlphaMode.PREMULTIPLIED,
                PresentationAlphaMode.fromProtocolValue(3));
        assertThrows(IllegalArgumentException.class, () -> PresentationMode.fromProtocolValue(9));
        assertThrows(IllegalArgumentException.class,
                () -> PresentationOutcomeState.fromProtocolValue(8));
    }

    @Test
    void frameTokenValidatesIdentitiesAndComparesByValue() {
        PresentationFrameToken token = new PresentationFrameToken(11L, 2L, 3L, 0);

        assertEquals(11L, token.getTokenIdentifier());
        assertEquals(2L, token.getHostGeneration());
        assertEquals(3L, token.getFrameSequence());
        assertEquals(0, token.getImageIndex());
        assertEquals(token, new PresentationFrameToken(11L, 2L, 3L, 0));
        assertEquals(token.hashCode(), new PresentationFrameToken(11L, 2L, 3L, 0).hashCode());
        assertNotEquals(token, new PresentationFrameToken(11L, 2L, 4L, 0));
        assertTrue(token.toString().contains("image=0"));
        assertThrows(IllegalArgumentException.class,
                () -> new PresentationFrameToken(0L, 1L, 1L, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new PresentationFrameToken(1L, 0L, 1L, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new PresentationFrameToken(1L, 1L, 1L, -1));
    }

    @Test
    void outcomeKeepsNotCalledSentinelAndExposesFields() {
        PresentationOutcome outcome = new PresentationOutcome(PresentationOutcomeState.SUBOPTIMAL,
                true, 1000001003, PresentationOutcome.getNotCalledResult(), 2L, 5L);

        assertEquals(PresentationOutcomeState.SUBOPTIMAL, outcome.getState());
        assertTrue(outcome.wasSubmissionAccepted());
        assertEquals(1000001003, outcome.getPresentResult());
        assertEquals(Integer.MIN_VALUE, outcome.getSubmitResult());
        assertEquals(2L, outcome.getHostGeneration());
        assertEquals(5L, outcome.getFrameSequence());
        assertTrue(outcome.toString().contains("SUBOPTIMAL"));
        assertThrows(IllegalArgumentException.class, () -> new PresentationOutcome(
                PresentationOutcomeState.FAILED, false, 0, 0, 0L, 1L));
        assertThrows(IllegalArgumentException.class, () -> new PresentationOutcome(
                PresentationOutcomeState.FAILED, false, 0, 0, 1L, 0L));
        PresentationOutcome acquireOnly = new PresentationOutcome(
                PresentationOutcomeState.ACQUIRED, false, PresentationOutcome.getNotCalledResult(),
                PresentationOutcome.getNotCalledResult(), 1L, 1L);
        assertFalse(acquireOnly.wasSubmissionAccepted());
    }
}
