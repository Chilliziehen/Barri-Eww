package BarriEww.Core.CommandStream;

/**
 * @note ThreadSafety: Enum constants are immutable; fully thread-safe.
 * Backend-neutral image formats of the ImageHandleTable schema (v0.1 minimal set,
 * additive growth per ADR-0002 D6), mirroring the C++ side
 * (CommandStreamImageFormat.hpp). The native loader maps them onto concrete API
 * formats.
 */
public enum CommandStreamImageFormat {
    R8G8B8A8_UNORM(1),
    B8G8R8A8_UNORM(2),
    R16G16B16A16_FLOAT(3),
    R32_UINT(4),
    D32_FLOAT(5),
    D24_UNORM_S8_UINT(6),
    R32_FLOAT(7);

    private final int m_raw_image_format_value;

    CommandStreamImageFormat(int rawImageFormatValue) {
        this.m_raw_image_format_value = rawImageFormatValue;
    }

    /**
     * @note ThreadSafety: Thread-safe (immutable value read).
     * The raw 32-bit image format value as written on the wire.
     *
     * @return int The image format value
     */
    public int rawImageFormatValue() {
        return m_raw_image_format_value;
    }

    /**
     * @note ThreadSafety: Thread-safe (reads immutable enum constants).
     * Resolves the format a wire or neutral code names, so a caller that received only a code
     * (for example from a swapchain image) can describe the image without its own mapping table.
     *
     * @param int rawImageFormatValue Image format value as published on the wire
     * @return CommandStreamImageFormat Matching constant
     * @throws IllegalArgumentException When no format carries that value
     */
    public static CommandStreamImageFormat fromRawImageFormatValue(int rawImageFormatValue) {
        for (CommandStreamImageFormat candidate : values()) {
            if (candidate.m_raw_image_format_value == rawImageFormatValue) {
                return candidate;
            }
        }
        throw new IllegalArgumentException(
                "unknown image format value: " + rawImageFormatValue);
    }
}
