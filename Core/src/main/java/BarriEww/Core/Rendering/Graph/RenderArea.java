package BarriEww.Core.Rendering.Graph;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Rectangle rendered by one scope. It owns no GPU object and never implies a subresource state.
 */
public final class RenderArea {
    private final int m_offset_x;
    private final int m_offset_y;
    private final int m_width;
    private final int m_height;

    /**
     * @param int offsetX Left offset in texels; non-negative
     * @param int offsetY Top offset in texels; non-negative
     * @param int width Width in texels; positive
     * @param int height Height in texels; positive
     * @throws IllegalArgumentException When an offset is negative, an extent is not positive, or
     *         the offset plus extent overflows
     */
    public RenderArea(int offsetX, int offsetY, int width, int height) {
        if (offsetX < 0 || offsetY < 0) {
            throw new IllegalArgumentException("Render area offsets must not be negative");
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Render area extents must be positive");
        }
        try {
            Math.addExact(offsetX, width);
            Math.addExact(offsetY, height);
        } catch (ArithmeticException overflow) {
            throw new IllegalArgumentException("Render area overflows the texel grid", overflow);
        }
        m_offset_x = offsetX;
        m_offset_y = offsetY;
        m_width = width;
        m_height = height;
    }

    /**
     * @return int Left offset in texels
     */
    public int getOffsetX() {
        return m_offset_x;
    }

    /**
     * @return int Top offset in texels
     */
    public int getOffsetY() {
        return m_offset_y;
    }

    /**
     * @return int Width in texels
     */
    public int getWidth() {
        return m_width;
    }

    /**
     * @return int Height in texels
     */
    public int getHeight() {
        return m_height;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof RenderArea otherArea)) {
            return false;
        }
        return m_offset_x == otherArea.m_offset_x && m_offset_y == otherArea.m_offset_y
                && m_width == otherArea.m_width && m_height == otherArea.m_height;
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(m_offset_x, m_offset_y, m_width, m_height);
    }

    @Override
    public String toString() {
        return "RenderArea[" + m_offset_x + "," + m_offset_y + " " + m_width + "x" + m_height
                + "]";
    }
}
