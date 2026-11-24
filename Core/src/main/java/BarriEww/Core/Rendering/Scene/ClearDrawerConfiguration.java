package BarriEww.Core.Rendering.Scene;

import BarriEww.Core.Rendering.Extensions.PreparedDrawerConfiguration;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable snapshot; safe to read from preparation and task-building code.
 * Drawer configuration of the clear pass: the two attachments it owns, their frozen ranges and the
 * clear values. It carries no command bytes, because the clear is performed by the render scope's
 * clear load policy.
 */
public final class ClearDrawerConfiguration implements PreparedDrawerConfiguration {
    /** Stable drawer type identifier. */
    public static final String m_drawer_type_identifier = "builtin.clear.drawer.v1";
    /** Implementation revision of this configuration. */
    public static final long m_implementation_revision = 1L;

    private static final int m_color_clear_value_count = 4;

    private final ResourceHandle m_color_attachment;
    private final ResourceHandle m_depth_attachment;
    private final ResourceRange m_color_range;
    private final ResourceRange m_depth_range;
    private final double[] m_clear_color;
    private final float m_clear_depth;
    private final int m_clear_stencil;
    private final int m_width;
    private final int m_height;

    /**
     * @param ResourceHandle colorAttachment Colour image handle
     * @param ResourceHandle depthAttachment Depth image handle
     * @param ResourceRange colorRange Colour image range
     * @param ResourceRange depthRange Depth image range
     * @param double[] clearColor Four finite clear values
     * @param float clearDepth Depth clear value in [0, 1]
     * @param int clearStencil Stencil clear value in [0, 255]
     * @param int width Rendered width in texels
     * @param int height Rendered height in texels
     * @throws IllegalArgumentException When a field is outside its domain
     */
    public ClearDrawerConfiguration(ResourceHandle colorAttachment,
                                    ResourceHandle depthAttachment, ResourceRange colorRange,
                                    ResourceRange depthRange, double[] clearColor,
                                    float clearDepth, int clearStencil, int width, int height) {
        m_color_attachment = Objects.requireNonNull(colorAttachment, "colorAttachment");
        m_depth_attachment = Objects.requireNonNull(depthAttachment, "depthAttachment");
        m_color_range = Objects.requireNonNull(colorRange, "colorRange");
        m_depth_range = Objects.requireNonNull(depthRange, "depthRange");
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
            throw new IllegalArgumentException("Clear depth must be in [0, 1]: " + clearDepth);
        }
        if (clearStencil < 0 || clearStencil > 255) {
            throw new IllegalArgumentException(
                    "Clear stencil must be in [0, 255]: " + clearStencil);
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException(
                    "Clear extent must be positive: " + width + "x" + height);
        }
        m_clear_color = checkedClearColor;
        m_clear_depth = clearDepth;
        m_clear_stencil = clearStencil;
        m_width = width;
        m_height = height;
    }

    /**
     * @return ResourceHandle Colour image handle
     */
    public ResourceHandle getColorAttachment() {
        return m_color_attachment;
    }

    /**
     * @return ResourceHandle Depth image handle
     */
    public ResourceHandle getDepthAttachment() {
        return m_depth_attachment;
    }

    /**
     * @return ResourceRange Colour image range
     */
    public ResourceRange getColorRange() {
        return m_color_range;
    }

    /**
     * @return ResourceRange Depth image range
     */
    public ResourceRange getDepthRange() {
        return m_depth_range;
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
     * @return int Rendered width in texels
     */
    public int getWidth() {
        return m_width;
    }

    /**
     * @return int Rendered height in texels
     */
    public int getHeight() {
        return m_height;
    }

    @Override
    public String getDrawerTypeIdentifier() {
        return m_drawer_type_identifier;
    }

    @Override
    public long getImplementationRevision() {
        return m_implementation_revision;
    }

    @Override
    public void validateImmutableSnapshot() {
        if (m_color_range.getRangeKind()
                != BarriEww.Core.Rendering.Foundation.ResourceRangeKind.IMAGE_SUBRESOURCE
                || m_depth_range.getRangeKind()
                != BarriEww.Core.Rendering.Foundation.ResourceRangeKind.IMAGE_SUBRESOURCE) {
            throw new IllegalStateException("Clear attachments need image subresource ranges");
        }
        if (m_color_attachment.getResourceKind()
                != BarriEww.Core.Rendering.Foundation.ResourceKind.IMAGE
                || m_depth_attachment.getResourceKind()
                != BarriEww.Core.Rendering.Foundation.ResourceKind.IMAGE) {
            throw new IllegalStateException("Clear attachments must be images");
        }
        if (m_width <= 0 || m_height <= 0) {
            throw new IllegalStateException("Clear extent must stay positive");
        }
    }
}
