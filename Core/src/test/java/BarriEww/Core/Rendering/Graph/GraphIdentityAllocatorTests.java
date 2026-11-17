package BarriEww.Core.Rendering.Graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Unit tests for engine-wide graph identity issuing. */
class GraphIdentityAllocatorTests {

    @Test
    void issuedIdentitiesArePositiveAndStrictlyIncreasing() throws GraphValidationException {
        GraphIdentityAllocator identityAllocator = new GraphIdentityAllocator();

        assertEquals(1L, identityAllocator.peekNextIdentifier());
        assertEquals(1L, identityAllocator.allocateIdentifier());
        assertEquals(2L, identityAllocator.allocateIdentifier());
        assertFalse(identityAllocator.isExhausted());
    }

    @Test
    void failedCandidateNeverReissuesTheSameIdentity() throws GraphValidationException {
        GraphIdentityAllocator identityAllocator = new GraphIdentityAllocator();
        long firstIdentity = identityAllocator.allocateIdentifier();
        long rejectedCandidateIdentity = identityAllocator.allocateIdentifier();
        long nextIdentity = identityAllocator.allocateIdentifier();

        assertTrue(nextIdentity > rejectedCandidateIdentity);
        assertTrue(rejectedCandidateIdentity > firstIdentity);
    }

    @Test
    void concurrentAllocationIsUnique() {
        GraphIdentityAllocator identityAllocator = new GraphIdentityAllocator();
        Set<Long> observedIdentities = ConcurrentHashMap.newKeySet();

        IntStream.range(0, 2_000).parallel().forEach(ignoredIndex -> {
            try {
                observedIdentities.add(identityAllocator.allocateIdentifier());
            } catch (GraphValidationException exhaustion) {
                throw new AssertionError(exhaustion);
            }
        });

        assertEquals(2_000, observedIdentities.size());
        assertEquals(2_001L, identityAllocator.peekNextIdentifier());
    }

    @Test
    void exhaustionIsPermanent() {
        GraphIdentityAllocator identityAllocator =
                new GraphIdentityAllocator(Long.MAX_VALUE - 1L);
        try {
            assertEquals(Long.MAX_VALUE - 1L, identityAllocator.allocateIdentifier());
        } catch (GraphValidationException unexpectedFailure) {
            throw new AssertionError(unexpectedFailure);
        }
        GraphValidationException exhaustionFailure = assertThrows(GraphValidationException.class,
                identityAllocator::allocateIdentifier);
        assertEquals(RenderingErrorCode.BUDGET_EXCEEDED,
                exhaustionFailure.getFailure().getErrorCode());
        assertTrue(identityAllocator.isExhausted());
        assertThrows(GraphValidationException.class, identityAllocator::allocateIdentifier);
        assertThrows(IllegalArgumentException.class, () -> new GraphIdentityAllocator(0L));
    }
}
