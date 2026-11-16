package BarriEww.Core.Rendering.Foundation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Unit tests for monotonic graph identity issuing. */
class GraphIdentityAllocatorTests {

    @Test
    void issuedIdentitiesArePositiveAndStrictlyIncreasing() {
        GraphIdentityAllocator identityAllocator = new GraphIdentityAllocator();

        assertEquals(1L, identityAllocator.peekNextIdentifier());
        assertEquals(1L, identityAllocator.allocate());
        assertEquals(2L, identityAllocator.allocate());
        assertFalse(identityAllocator.isExhausted());
    }

    @Test
    void failedRequestsNeverReissueTheSameIdentity() {
        GraphIdentityAllocator identityAllocator = new GraphIdentityAllocator();
        long firstIdentity = identityAllocator.allocate();
        try {
            throw new IllegalStateException("simulated preparation failure");
        } catch (IllegalStateException simulatedFailure) {
            long secondIdentity = identityAllocator.allocate();
            assertTrue(secondIdentity > firstIdentity);
        }
    }

    @Test
    void concurrentAllocationIsUnique() {
        GraphIdentityAllocator identityAllocator = new GraphIdentityAllocator();
        Set<Long> observedIdentities = ConcurrentHashMap.newKeySet();

        IntStream.range(0, 2_000).parallel()
                .forEach(ignoredIndex -> observedIdentities.add(identityAllocator.allocate()));

        assertEquals(2_000, observedIdentities.size());
        assertEquals(2_001L, identityAllocator.peekNextIdentifier());
    }

    @Test
    void exhaustionIsPermanentAndDoesNotWrap() {
        GraphIdentityAllocator nearExhaustionAllocator =
                new GraphIdentityAllocator(Long.MAX_VALUE - 1L);

        assertEquals(Long.MAX_VALUE - 1L, nearExhaustionAllocator.allocate());
        assertThrows(IllegalStateException.class, nearExhaustionAllocator::allocate);
        assertTrue(nearExhaustionAllocator.isExhausted());
        assertThrows(IllegalStateException.class, nearExhaustionAllocator::allocate);
        assertThrows(IllegalArgumentException.class, () -> new GraphIdentityAllocator(0L));
    }
}
