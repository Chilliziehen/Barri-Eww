package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.FormatCapabilities;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Capabilities the Native runtime actually enabled, as reported by DeviceCapabilities128. The
 * format table is the authoritative list of supported neutral formats for this device generation.
 */
public final class RenderingDeviceCapabilities {
    /* Enabled-feature bits of the DeviceCapabilities128 record, mirroring RuntimeCreate's mask. */
    private static final long m_dynamic_rendering_flag = 1L;
    private static final long m_synchronization_two_flag = 2L;
    private static final long m_buffer_device_address_flag = 4L;
    private static final long m_descriptor_indexing_flag = 8L;
    private static final long m_timeline_semaphore_flag = 16L;
    private static final long m_ray_tracing_flag = 32L;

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

    public RenderingDeviceCapabilities(long deviceGeneration, int graphicsQueueIdentifier,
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

    /**
     * @note ThreadSafety: Pure function over immutable values.
     * Expresses these reported capabilities as the compile-time capability value the graph compiler
     * and frame preparation consume. Enabled features come from the reported mask, never from
     * physical support or extension names.
     *
     * @return DeviceCapabilities Capabilities of the same device generation
     */
    public DeviceCapabilities toDeviceCapabilities() {
        final Map<Integer, FormatCapabilities> formatCapabilities = new HashMap<>();
        for (RenderingFormatCapabilities format : m_format_capabilities) {
            formatCapabilities.put(format.getFormatCode(), new FormatCapabilities(
                    format.getFormatCode(), format.getSupportedUsageBits(),
                    format.getSupportedSampleCountBits(), format.isFilterable(),
                    format.isComparisonSampled()));
        }
        return new DeviceCapabilities(m_device_generation, m_graphics_queue_identifier,
                m_graphics_queue_operation_bits, m_maximum_image_dimension,
                m_maximum_color_attachment_count, m_maximum_storage_buffer_range,
                m_uniform_buffer_offset_alignment, m_storage_buffer_offset_alignment,
                (m_enabled_feature_mask & m_dynamic_rendering_flag) != 0L,
                (m_enabled_feature_mask & m_synchronization_two_flag) != 0L,
                (m_enabled_feature_mask & m_buffer_device_address_flag) != 0L,
                (m_enabled_feature_mask & m_descriptor_indexing_flag) != 0L,
                (m_enabled_feature_mask & m_timeline_semaphore_flag) != 0L,
                (m_enabled_feature_mask & m_ray_tracing_flag) != 0L, formatCapabilities);
    }
}
