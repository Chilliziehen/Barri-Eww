package BarriEww.Core.Rendering.Foundation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Unit tests for idempotent cooperative cancellation. */
class CancellationTokenTests {

    @Test
    void cancellationIsIdempotent() {
        CancellationToken cancellationToken = new CancellationToken();

        assertFalse(cancellationToken.isCancellationRequested());
        assertTrue(cancellationToken.requestCancellation());
        assertFalse(cancellationToken.requestCancellation());
        assertTrue(cancellationToken.isCancellationRequested());
    }
}
