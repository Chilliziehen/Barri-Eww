package BarriEww.Core.Rendering.Foundation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/** Unit tests for the per-execution budgets. */
class RenderingLimitsTests {

    @Test
    void developmentDefaultsArePositiveAndReadable() {
        RenderingLimits limits = RenderingLimits.createDevelopmentDefaults();

        assertEquals(512, limits.getMaximumPassCount());
        assertEquals(65536, limits.getMaximumResourceCount());
        assertEquals(262144, limits.getMaximumResourceAccessCount());
        assertEquals(65536, limits.getMaximumResourcePartitionCount());
        assertEquals(16384, limits.getMaximumTaskCount());
        assertEquals(268435456L, limits.getMaximumUploadByteCount());
        assertEquals(67108864L, limits.getMaximumCommandByteCount());
        assertEquals(3, limits.getMaximumInFlightExecutionCount());
        assertEquals(2, limits.getMaximumReplanAttemptCount());
        assertEquals(8, limits.getMaximumHistoryVersionCount());
        assertEquals(128, limits.getMaximumAssetDependencyDepth());
        assertEquals(536870912L, limits.getMaximumRetiredByteCount());
    }

    @Test
    void nonPositiveValuesAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new RenderingLimits(0, 1, 1, 1, 1, 1L, 1L, 1, 1, 1, 1, 1L));
        assertThrows(IllegalArgumentException.class,
                () -> new RenderingLimits(1, -1, 1, 1, 1, 1L, 1L, 1, 1, 1, 1, 1L));
        assertThrows(IllegalArgumentException.class,
                () -> new RenderingLimits(1, 1, 1, 1, 1, 0L, 1L, 1, 1, 1, 1, 1L));
    }

    @Test
    void inFlightOverrideCopiesEveryOtherBudget() {
        RenderingLimits limits = RenderingLimits.createDevelopmentDefaults();
        RenderingLimits updated = limits.withInFlightExecutionCount(5);

        assertEquals(5, updated.getMaximumInFlightExecutionCount());
        assertEquals(limits.getMaximumPassCount(), updated.getMaximumPassCount());
        assertEquals(limits.getMaximumRetiredByteCount(), updated.getMaximumRetiredByteCount());
        assertNotEquals(limits.getMaximumInFlightExecutionCount(),
                updated.getMaximumInFlightExecutionCount());
    }
}
