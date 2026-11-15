package BarriEww.Core.Rendering.Foundation;

/**
 * @note ThreadSafety: Stateless utility; safe to call from any thread.
 * Checked size and offset arithmetic shared by every module. Each method rejects overflow
 * instead of silently truncating, and no method depends on platform integer widths.
 */
public final class CheckedArithmetic {

    private CheckedArithmetic() {
    }

    /**
     * @param long leftByteCount First non-negative byte count
     * @param long rightByteCount Second non-negative byte count
     * @return long Sum of both counts
     * @throws IllegalArgumentException When an operand is negative or the sum overflows
     */
    public static long addByteCounts(long leftByteCount, long rightByteCount) {
        requireNonNegative(leftByteCount, "leftByteCount");
        requireNonNegative(rightByteCount, "rightByteCount");
        try {
            return Math.addExact(leftByteCount, rightByteCount);
        } catch (ArithmeticException overflow) {
            throw new IllegalArgumentException("Byte count addition overflow", overflow);
        }
    }

    /**
     * @param long elementCount Non-negative element count
     * @param long elementByteSize Non-negative size of one element
     * @return long Total byte count
     * @throws IllegalArgumentException When an operand is negative or the product overflows
     */
    public static long multiplyByteCount(long elementCount, long elementByteSize) {
        requireNonNegative(elementCount, "elementCount");
        requireNonNegative(elementByteSize, "elementByteSize");
        try {
            return Math.multiplyExact(elementCount, elementByteSize);
        } catch (ArithmeticException overflow) {
            throw new IllegalArgumentException("Byte count multiplication overflow", overflow);
        }
    }

    /**
     * @param long byteOffset Non-negative offset to align
     * @param long byteAlignment Positive power-of-two alignment
     * @return long Smallest aligned offset greater or equal to byteOffset
     * @throws IllegalArgumentException When the offset is negative, the alignment invalid, or the
     *         aligned result overflows
     */
    public static long alignByteOffset(long byteOffset, long byteAlignment) {
        requireNonNegative(byteOffset, "byteOffset");
        if (byteAlignment <= 0L || (byteAlignment & (byteAlignment - 1L)) != 0L) {
            throw new IllegalArgumentException(
                    "byteAlignment must be a positive power of two: " + byteAlignment);
        }
        long alignedOffset = addByteCounts(byteOffset, byteAlignment - 1L) & ~(byteAlignment - 1L);
        if (alignedOffset < byteOffset) {
            throw new IllegalArgumentException("Alignment overflow for offset " + byteOffset);
        }
        return alignedOffset;
    }

    /**
     * @param long capacityByteCount Non-negative capacity of the containing allocation
     * @param long byteOffset Non-negative offset inside that allocation
     * @param long byteCount Non-negative byte count of the range
     * @throws IllegalArgumentException When the range leaves the allocation
     */
    public static void requireContainedRange(long capacityByteCount, long byteOffset,
                                             long byteCount) {
        requireNonNegative(capacityByteCount, "capacityByteCount");
        requireNonNegative(byteOffset, "byteOffset");
        requireNonNegative(byteCount, "byteCount");
        if (byteOffset > capacityByteCount || byteCount > capacityByteCount - byteOffset) {
            throw new IllegalArgumentException("Range [" + byteOffset + ", +" + byteCount
                    + ") leaves capacity " + capacityByteCount);
        }
    }

    /**
     * @param long count Non-negative count to narrow
     * @return int The same count as a Java integer count
     * @throws IllegalArgumentException When the count is negative or exceeds {@code int} range
     */
    public static int requireIntegerCount(long count) {
        requireNonNegative(count, "count");
        if (count > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Count exceeds integer range: " + count);
        }
        return (int) count;
    }

    private static void requireNonNegative(long value, String name) {
        if (value < 0L) {
            throw new IllegalArgumentException(name + " must not be negative: " + value);
        }
    }
}
