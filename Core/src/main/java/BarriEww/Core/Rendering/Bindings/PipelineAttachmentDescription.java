package BarriEww.Core.Rendering.Bindings;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import java.util.List;
import java.util.Set;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Attachment formats and sample count of one pipeline. The rendering scope supplies the actual
 * views and areas.
 */
public final class PipelineAttachmentDescription {
    private static final int m_maximum_color_attachment_count = 8;
    private static final Set<Integer> m_supported_sample_counts =
            Set.of(1, 2, 4, 8);

    private final List<CommandStreamImageFormat> m_color_formats;
    private final CommandStreamImageFormat m_depth_format;
    private final int m_sample_count;

    /**
     * @param List<CommandStreamImageFormat> colorFormats Color attachment formats in slot order
     * @param CommandStreamImageFormat depthFormat Depth/stencil format, or null
     * @param int sampleCount Capability-neutral sample count
     * @throws IllegalArgumentException When the attachment count or sample count is invalid
     */
    public PipelineAttachmentDescription(List<CommandStreamImageFormat> colorFormats,
                                         CommandStreamImageFormat depthFormat, int sampleCount) {
        List<CommandStreamImageFormat> copiedFormats = List.copyOf(
                Objects.requireNonNull(colorFormats, "colorFormats"));
        if (copiedFormats.size() > m_maximum_color_attachment_count) {
            throw new IllegalArgumentException("At most eight color attachments are supported");
        }
        if (!m_supported_sample_counts.contains(sampleCount)) {
            throw new IllegalArgumentException("Unsupported sample count: " + sampleCount);
        }
        if (copiedFormats.isEmpty() && depthFormat == null) {
            throw new IllegalArgumentException(
                    "A pipeline needs at least one color or depth attachment");
        }
        m_color_formats = copiedFormats;
        m_depth_format = depthFormat;
        m_sample_count = sampleCount;
    }

    /**
     * @return List<CommandStreamImageFormat> Immutable color attachment formats
     */
    public List<CommandStreamImageFormat> getColorFormats() {
        return m_color_formats;
    }

    /**
     * @return CommandStreamImageFormat Depth/stencil format, or null
     */
    public CommandStreamImageFormat getDepthFormat() {
        return m_depth_format;
    }

    /**
     * @return int Capability-neutral sample count
     */
    public int getSampleCount() {
        return m_sample_count;
    }
}
