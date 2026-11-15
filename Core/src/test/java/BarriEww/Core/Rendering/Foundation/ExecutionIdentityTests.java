package BarriEww.Core.Rendering.Foundation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/** Unit tests for execution identity semantics. */
class ExecutionIdentityTests {

    @Test
    void identityComparesAllFourFields() {
        ExecutionIdentity identity = new ExecutionIdentity(1L, 2L, 3L, 4L);
        assertEquals(identity, new ExecutionIdentity(1L, 2L, 3L, 4L));
        assertNotEquals(identity, new ExecutionIdentity(2L, 2L, 3L, 4L));
        assertNotEquals(identity, new ExecutionIdentity(1L, 3L, 3L, 4L));
        assertNotEquals(identity, new ExecutionIdentity(1L, 2L, 4L, 4L));
        assertNotEquals(identity, new ExecutionIdentity(1L, 2L, 3L, 5L));
    }

    @Test
    void viewIdentifierAcceptsZeroForViewIndependentWork() {
        ExecutionIdentity identity = new ExecutionIdentity(1L, 1L, 1L, 0L);
        assertEquals(0L, identity.getViewIdentifier());
    }

    @Test
    void invalidFieldsAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new ExecutionIdentity(0L, 1L, 1L, 0L));
        assertThrows(IllegalArgumentException.class,
                () -> new ExecutionIdentity(1L, 0L, 1L, 0L));
        assertThrows(IllegalArgumentException.class,
                () -> new ExecutionIdentity(1L, 1L, 0L, 0L));
        assertThrows(IllegalArgumentException.class,
                () -> new ExecutionIdentity(1L, 1L, 1L, -1L));
    }
}
