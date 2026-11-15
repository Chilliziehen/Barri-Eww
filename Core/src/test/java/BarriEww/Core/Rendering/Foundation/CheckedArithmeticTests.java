package BarriEww.Core.Rendering.Foundation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/** Unit tests for overflow-checked size arithmetic. */
class CheckedArithmeticTests {

    @Test
    void additionRejectsOverflowAndNegativeOperands() {
        assertEquals(30L, CheckedArithmetic.addByteCounts(10L, 20L));
        assertThrows(IllegalArgumentException.class,
                () -> CheckedArithmetic.addByteCounts(Long.MAX_VALUE, 1L));
        assertThrows(IllegalArgumentException.class,
                () -> CheckedArithmetic.addByteCounts(-1L, 1L));
    }

    @Test
    void multiplicationRejectsOverflow() {
        assertEquals(64L, CheckedArithmetic.multiplyByteCount(8L, 8L));
        assertEquals(0L, CheckedArithmetic.multiplyByteCount(0L, 1234L));
        assertThrows(IllegalArgumentException.class,
                () -> CheckedArithmetic.multiplyByteCount(Long.MAX_VALUE, 2L));
        assertThrows(IllegalArgumentException.class,
                () -> CheckedArithmetic.multiplyByteCount(2L, -3L));
    }

    @Test
    void alignmentRequiresPowerOfTwoAndStaysChecked() {
        assertEquals(0L, CheckedArithmetic.alignByteOffset(0L, 16L));
        assertEquals(16L, CheckedArithmetic.alignByteOffset(1L, 16L));
        assertEquals(16L, CheckedArithmetic.alignByteOffset(16L, 16L));
        assertThrows(IllegalArgumentException.class,
                () -> CheckedArithmetic.alignByteOffset(1L, 3L));
        assertThrows(IllegalArgumentException.class,
                () -> CheckedArithmetic.alignByteOffset(1L, 0L));
        assertThrows(IllegalArgumentException.class,
                () -> CheckedArithmetic.alignByteOffset(Long.MAX_VALUE, 16L));
    }

    @Test
    void containmentUsesSubtractionToAvoidOverflow() {
        CheckedArithmetic.requireContainedRange(100L, 0L, 100L);
        CheckedArithmetic.requireContainedRange(100L, 100L, 0L);
        assertThrows(IllegalArgumentException.class,
                () -> CheckedArithmetic.requireContainedRange(100L, 90L, 11L));
        assertThrows(IllegalArgumentException.class,
                () -> CheckedArithmetic.requireContainedRange(100L, Long.MAX_VALUE, 1L));
    }

    @Test
    void integerNarrowingIsChecked() {
        assertEquals(7, CheckedArithmetic.requireIntegerCount(7L));
        assertThrows(IllegalArgumentException.class,
                () -> CheckedArithmetic.requireIntegerCount(Integer.MAX_VALUE + 1L));
        assertThrows(IllegalArgumentException.class,
                () -> CheckedArithmetic.requireIntegerCount(-1L));
    }
}
