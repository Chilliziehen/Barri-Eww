package BarriEww.Core.Rendering.Interoperability;

import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Capabilities the Native runtime actually enabled, as reported by DeviceCapabilities128. The
 * format table is the authoritative list of supported neutral formats for this device generation.
 */
public final class RenderingDeviceCapabilities {
    private final long m_device_generation;
    private final int m_graphics_queue_identifier;
    private final int m_maximum_image_dimension;
    private final long m_graphics_queue_operation_bits;
    private final int m_maximum_color_attachment_count;
    private final long m_maximum_storage_buffer_range;
    private final long m_uniform_buffer_offset_alignment;
    private final long m_storage_buffer_offset_alignment;
    private final long m_enabled_feature_mask;
    private final int m_first_format;
    private final int m_format_count;
    private final List<RenderingFormatCapabilities> m_format_capabilities;

    RenderingDeviceCapabilities(long deviceGeneration, int graphicsQueueIdentifier,
                                int maximumImageDimension, long graphicsQueueOperationBits,
                                int maximumColorAttachmentCount,
                                long maximumStorageBufferRange,
                                long uniformBufferOffsetAlignment,
                                long storageBufferOffsetAlignment, long enabledFeatureMask,
                                int firstFormat, int formatCount,
                                List<RenderingFormatCapabilities> formatCapabilities) {
        m_device_generation = deviceGeneration;
        m_graphics_queue_identifier = graphicsQueueIdentifier;
        m_maximum_image_dimension = maximumImageDimension;
        m_graphics_queue_operation_bits = graphicsQueueOperationBits;
        m_maximum_color_attachment_count = maximumColorAttachmentCount;
        m_maximum_storage_buffer_range = maximumStorageBufferRange;
        m_uniform_buffer_offset_alignment = uniformBufferOffsetAlignment;
        m_storage_buffer_offset_alignment = storageBufferOffsetAlignment;
        m_enabled_feature_mask = enabledFeatureMask;
        m_first_format = firstFormat;
        m_format_count = formatCount;
        m_format_capabilities = List.copyOf(
                Objects.requireNonNull(formatCapabilities, "formatCapabilities"));
    }

    public long getDeviceGeneration() {
        return m_device_generation;
    }

    public int getGraphicsQueueIdentifier() {
        return m_graphics_queue_identifier;
    }

    public int getMaximumImageDimension() {
        return m_maximum_image_dimension;
    }

    public long getGraphicsQueueOperationBits() {
        return m_graphics_queue_operation_bits;
    }

    public int getMaximumColorAttachmentCount() {
        return m_maximum_color_attachment_count;
    }

    public long getMaximumStorageBufferRange() {
        return m_maximum_storage_buffer_range;
    }

    public long getUniformBufferOffsetAlignment() {
        return m_uniform_buffer_offset_alignment;
    }

    public long getStorageBufferOffsetAlignment() {
        return m_storage_buffer_offset_alignment;
    }

    public long getEnabledFeatureMask() {
        return m_enabled_feature_mask;
    }

    public int getFirstFormat() {
        return m_first_format;
    }

    public int getFormatCount() {
        return m_format_count;
    }

    public List<RenderingFormatCapabilities> getFormatCapabilities() {
        return m_format_capabilities;
    }
}
