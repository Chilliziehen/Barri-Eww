package BarriEww.Core.Rendering.Foundation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Unit tests for submission evidence and per-queue ordering. */
class CompletionTokenTests {

    @Test
    void sameSequenceOnDifferentDevicesIsNotEqual() {
        CompletionToken first = new CompletionToken(1L, 0, 5L);
        CompletionToken second = new CompletionToken(2L, 0, 5L);

        assertNotEquals(first, second);
        assertFalse(first.isSameQueue(second));
    }

    @Test
    void sameQueueComparesBySequenceWithoutOverflow() {
        CompletionToken earlier = new CompletionToken(1L, 0, 5L);
        CompletionToken later = new CompletionToken(1L, 0, Long.MAX_VALUE);

        assertTrue(earlier.compareWithinQueue(later) < 0);
        assertTrue(later.compareWithinQueue(earlier) > 0);
        assertEquals(0L, earlier.compareWithinQueue(new CompletionToken(1L, 0, 5L)));
    }

    @Test
    void crossQueueComparisonIsRejected() {
        CompletionToken first = new CompletionToken(1L, 0, 5L);
        CompletionToken second = new CompletionToken(1L, 1, 5L);

        assertThrows(IllegalArgumentException.class,
                () -> first.compareWithinQueue(second));
    }

    @Test
    void invalidFieldsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new CompletionToken(0L, 0, 1L));
        assertThrows(IllegalArgumentException.class, () -> new CompletionToken(1L, -1, 1L));
        assertThrows(IllegalArgumentException.class, () -> new CompletionToken(1L, 0, 0L));
    }
}
