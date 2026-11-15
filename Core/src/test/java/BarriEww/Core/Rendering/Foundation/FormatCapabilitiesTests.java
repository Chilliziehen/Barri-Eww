package BarriEww.Core.Rendering.Foundation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Unit tests for per-format capability queries. */
class FormatCapabilitiesTests {

    private static FormatCapabilities createCapabilities() {
        return new FormatCapabilities(7, 0b0101L, 0b1010, true, false);
    }

    @Test
    void requiredUsageBitsMustBeFullyContained() {
        FormatCapabilities capabilities = createCapabilities();

        assertTrue(capabilities.supports(0b0100L, 0b0010));
        assertTrue(capabilities.supports(0L, 0b0010));
        assertFalse(capabilities.supports(0b0010L, 0b0010));
        assertFalse(capabilities.supports(-1L, 0b0010));
    }

    @Test
    void sampleCountMustBeASingleEnabledBit() {
        FormatCapabilities capabilities = createCapabilities();

        assertTrue(capabilities.supports(0L, 0b1000));
        assertFalse(capabilities.supports(0L, 0b0011));
        assertFalse(capabilities.supports(0L, 0));
        assertFalse(capabilities.supports(0L, 0b0100));
    }

    @Test
    void negativeUsageBitsAreRejectedAtConstruction() {
        assertThrows(IllegalArgumentException.class,
                () -> new FormatCapabilities(1, -1L, 0, false, false));
    }

    @Test
    void scalarAccessorsExposeTheSnapshot() {
        FormatCapabilities capabilities = createCapabilities();

        assertTrue(capabilities.getFormatCode() == 7);
        assertTrue(capabilities.getSupportedUsageBits() == 0b0101L);
        assertTrue(capabilities.getSupportedSampleCountBits() == 0b1010);
        assertTrue(capabilities.isFilterable());
        assertFalse(capabilities.isComparisonSampled());
    }
}
