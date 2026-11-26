package BarriEww.Core.Interoperability;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * The swapchain image the open presentation frame owns. Its handle, index, extent and neutral
 * format are exactly what an external renderer needs to write that image before the frame is
 * presented; an all-zero value means no frame is open.
 * @warning MemoryOwnership: The handle stays owned by the Native presentation runtime and is
 * invalid as soon as that runtime is destroyed or its swapchain is recreated.
 */
public final class PresentationAcquiredImage {
    /** Byte size of the Native fixed-layout acquired-image record. */
    public static final long m_byte_size = 32;

    private final long m_image_handle;
    private final int m_image_index;
    private final int m_width;
    private final int m_height;
    private final int m_format_value;

    public PresentationAcquiredImage(long imageHandle, int imageIndex, int width, int height,
                                     int formatValue) {
        m_image_handle = imageHandle;
        m_image_index = imageIndex;
        m_width = width;
        m_height = height;
        m_format_value = formatValue;
    }

    /**
     * @return boolean Whether this value names an image at all
     */
    public boolean isPresent() {
        return m_image_handle != 0L;
    }

    public long imageHandle() {
        return m_image_handle;
    }

    public int imageIndex() {
        return m_image_index;
    }

    public int width() {
        return m_width;
    }

    public int height() {
        return m_height;
    }

    /** The neutral swapchain format code (0 unknown, 1 RGBA8, 2 BGRA8). */
    public int formatValue() {
        return m_format_value;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof PresentationAcquiredImage otherValue)) {
            return false;
        }
        return m_image_handle == otherValue.m_image_handle && m_image_index == otherValue.m_image_index
                && m_width == otherValue.m_width && m_height == otherValue.m_height
                && m_format_value == otherValue.m_format_value;
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_image_handle, m_image_index, m_width, m_height, m_format_value);
    }

    @Override
    public String toString() {
        return "PresentationAcquiredImage[" + "imageHandle=" + m_image_handle + ", "
                + "imageIndex=" + m_image_index + ", " + "width=" + m_width + ", " + "height="
                + m_height + ", " + "formatValue=" + m_format_value + "]";
    }
}
