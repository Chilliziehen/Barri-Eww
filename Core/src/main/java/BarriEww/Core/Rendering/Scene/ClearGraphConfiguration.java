package BarriEww.Core.Rendering.Scene;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Fixed configuration of the minimal dynamic clear graph: colour and depth attachment formats, the
 * extent, the clear values and the single named readback output. It carries no resource handle, so
 * the same configuration can be reused while the frame extent stays identical.
 */
public final class ClearGraphConfiguration {
    private static final int m_color_clear_value_count = 4;
    private static final int m_rgba8_texel_byte_count = 4;
    private static final int m_rgba16_float_texel_byte_count = 8;
    private static final int m_stencil_value_maximum = 255;

    private final int m_width;
    private final int m_height;
    private final double[] m_clear_color;
    private final float m_clear_depth;
    private final int m_clear_stencil;
    private final CommandStreamImageFormat m_color_format;
    private final CommandStreamImageFormat m_depth_format;
    private final String m_readback_output_name;
    private final long m_readback_byte_count;

    /**
     * @param int width Attachment width in texels
     * @param int height Attachment height in texels
     * @param double[] clearColor Four finite clear values
     * @param float clearDepth Depth clear value in [0, 1]
     * @param int clearStencil Stencil clear value in [0, 255]
     * @param CommandStreamImageFormat colorFormat Colour attachment format
     * @param CommandStreamImageFormat depthFormat Depth attachment format
     * @param String readbackOutputName Name of the single readback output
     * @param long readbackByteCount Bytes the readback output must expose
     * @throws IllegalArgumentException When a field is outside its domain or the extent and the
     *         readback byte count disagree
     */
    public ClearGraphConfiguration(int width, int height, double[] clearColor, float clearDepth,
                                   int clearStencil, CommandStreamImageFormat colorFormat,
                                   CommandStreamImageFormat depthFormat,
                                   String readbackOutputName, long readbackByteCount) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException(
                    "Clear graph extent must be positive: " + width + "x" + height);
        }
        double[] checkedClearColor = Objects.requireNonNull(clearColor, "clearColor").clone();
        if (checkedClearColor.length != m_color_clear_value_count) {
            throw new IllegalArgumentException(
                    "Clear colour needs four values: " + checkedClearColor.length);
        }
        for (double component : checkedClearColor) {
            if (!Double.isFinite(component)) {
                throw new IllegalArgumentException("Clear colour values must be finite");
            }
        }
        if (!Float.isFinite(clearDepth) || clearDepth < 0.0f || clearDepth > 1.0f) {
            throw new IllegalArgumentException(
                    "Clear depth must be in [0, 1]: " + clearDepth);
        }
        if (clearStencil < 0 || clearStencil > m_stencil_value_maximum) {
            throw new IllegalArgumentException(
                    "Clear stencil must be in [0, 255]: " + clearStencil);
        }
        CommandStreamImageFormat checkedColorFormat =
                Objects.requireNonNull(colorFormat, "colorFormat");
        if (checkedColorFormat != CommandStreamImageFormat.R8G8B8A8_UNORM
                && checkedColorFormat != CommandStreamImageFormat.R16G16B16A16_FLOAT) {
            throw new IllegalArgumentException(
                    "Clear colour attachment needs an 8-bit or 16-bit float RGBA format: "
                            + checkedColorFormat);
        }
        CommandStreamImageFormat checkedDepthFormat =
                Objects.requireNonNull(depthFormat, "depthFormat");
        if (checkedDepthFormat != CommandStreamImageFormat.D32_FLOAT
                && checkedDepthFormat != CommandStreamImageFormat.D24_UNORM_S8_UINT) {
            throw new IllegalArgumentException(
                    "Clear depth attachment needs D32_FLOAT or D24_UNORM_S8_UINT: "
                            + checkedDepthFormat);
        }
        if (readbackOutputName == null || readbackOutputName.isBlank()) {
            throw new IllegalArgumentException("Readback output name must not be blank");
        }
        long expectedReadbackByteCount = 0L;
        try {
            expectedReadbackByteCount = Math.multiplyExact((long) width * height,
                    (long) colorTexelByteCount(checkedColorFormat));
        } catch (ArithmeticException overflow) {
            throw new IllegalArgumentException("Clear graph extent overflows its byte count",
                    overflow);
        }
        if (readbackByteCount != expectedReadbackByteCount) {
            throw new IllegalArgumentException(
                    "Readback byte count must equal width*height*texelSize: expected "
                            + expectedReadbackByteCount + " but was " + readbackByteCount);
        }
        m_width = width;
        m_height = height;
        m_clear_color = checkedClearColor;
        m_clear_depth = clearDepth;
        m_clear_stencil = clearStencil;
        m_color_format = checkedColorFormat;
        m_depth_format = checkedDepthFormat;
        m_readback_output_name = readbackOutputName;
        m_readback_byte_count = readbackByteCount;
    }

    /**
     * @return int Attachment width in texels
     */
    public int getWidth() {
        return m_width;
    }

    /**
     * @return int Attachment height in texels
     */
    public int getHeight() {
        return m_height;
    }

    /**
     * @return double[] Copy of the four clear colour values
     */
    public double[] getClearColor() {
        return m_clear_color.clone();
    }

    /**
     * @return float Depth clear value
     */
    public float getClearDepth() {
        return m_clear_depth;
    }

    /**
     * @return int Stencil clear value
     */
    public int getClearStencil() {
        return m_clear_stencil;
    }

    /**
     * @return CommandStreamImageFormat Colour attachment format
     */
    public CommandStreamImageFormat getColorFormat() {
        return m_color_format;
    }

    /**
     * @return CommandStreamImageFormat Depth attachment format
     */
    public CommandStreamImageFormat getDepthFormat() {
        return m_depth_format;
    }

    /**
     * @return String Name of the single readback output
     */
    public String getReadbackOutputName() {
        return m_readback_output_name;
    }

    /**
     * @return long Bytes the readback output must expose
     */
    public long getReadbackByteCount() {
        return m_readback_byte_count;
    }

    private static int colorTexelByteCount(CommandStreamImageFormat colorFormat) {
        return colorFormat == CommandStreamImageFormat.R16G16B16A16_FLOAT
                ? m_rgba16_float_texel_byte_count
                : m_rgba8_texel_byte_count;
    }
}
