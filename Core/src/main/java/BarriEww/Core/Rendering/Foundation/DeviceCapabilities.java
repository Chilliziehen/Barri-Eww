package BarriEww.Core.Rendering.Foundation;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; valid only for the device generation it was created for.
 * Capabilities of the actual enabled logical device. Physical support alone never substitutes
 * for an enabled feature, and callers must not infer features from extension name strings.
 */
public final class DeviceCapabilities {
    private final long m_device_generation;
    private final int m_graphics_queue_identifier;
    private final long m_graphics_queue_operation_bits;
    private final int m_maximum_image_dimension;
    private final int m_maximum_color_attachment_count;
    private final long m_maximum_storage_buffer_range;
    private final long m_uniform_buffer_offset_alignment;
    private final long m_storage_buffer_offset_alignment;
    private final boolean m_is_dynamic_rendering_enabled;
    private final boolean m_is_synchronization_two_enabled;
    private final boolean m_is_buffer_device_address_enabled;
    private final boolean m_is_descriptor_indexing_enabled;
    private final boolean m_is_timeline_semaphore_enabled;
    private final boolean m_is_ray_tracing_enabled;
    private final Map<Integer, FormatCapabilities> m_format_capabilities;

    /**
     * @param long deviceGeneration Device lifetime this snapshot describes; positive
     * @param int graphicsQueueIdentifier Default unified submission queue
     * @param long graphicsQueueOperationBits Real graphics/compute/transfer operation bits
     * @param int maximumImageDimension Maximum 2D image dimension
     * @param int maximumColorAttachmentCount Maximum color attachments per rendering scope
     * @param long maximumStorageBufferRange Maximum storage buffer range in bytes
     * @param long uniformBufferOffsetAlignment Uniform slice alignment; positive power of two
     * @param long storageBufferOffsetAlignment Storage slice alignment; positive power of two
     * @param boolean isDynamicRenderingEnabled Whether dynamic rendering is enabled
     * @param boolean isSynchronizationTwoEnabled Whether synchronization2 is enabled
     * @param boolean isBufferDeviceAddressEnabled Whether buffer device address is enabled
     * @param boolean isDescriptorIndexingEnabled Whether descriptor indexing is enabled
     * @param boolean isTimelineSemaphoreEnabled Whether timeline semaphores are enabled
     * @param boolean isRayTracingEnabled Whether every ray tracing feature is enabled
     * @param Map<Integer, FormatCapabilities> formatCapabilities Per-format capability table
     * @throws IllegalArgumentException When a numeric field is outside its domain
     * @throws NullPointerException When the format table is null
     */
    public DeviceCapabilities(long deviceGeneration, int graphicsQueueIdentifier,
                              long graphicsQueueOperationBits, int maximumImageDimension,
                              int maximumColorAttachmentCount, long maximumStorageBufferRange,
                              long uniformBufferOffsetAlignment,
                              long storageBufferOffsetAlignment,
                              boolean isDynamicRenderingEnabled,
                              boolean isSynchronizationTwoEnabled,
                              boolean isBufferDeviceAddressEnabled,
                              boolean isDescriptorIndexingEnabled,
                              boolean isTimelineSemaphoreEnabled, boolean isRayTracingEnabled,
                              Map<Integer, FormatCapabilities> formatCapabilities) {
        if (deviceGeneration <= 0L) {
            throw new IllegalArgumentException(
                    "deviceGeneration must be positive: " + deviceGeneration);
        }
        if (graphicsQueueIdentifier < 0) {
            throw new IllegalArgumentException(
                    "graphicsQueueIdentifier must not be negative: " + graphicsQueueIdentifier);
        }
        if (maximumImageDimension <= 0 || maximumColorAttachmentCount <= 0
                || maximumStorageBufferRange <= 0L) {
            throw new IllegalArgumentException("Device limits must be positive");
        }
        requirePowerOfTwo(uniformBufferOffsetAlignment, "uniformBufferOffsetAlignment");
        requirePowerOfTwo(storageBufferOffsetAlignment, "storageBufferOffsetAlignment");
        m_device_generation = deviceGeneration;
        m_graphics_queue_identifier = graphicsQueueIdentifier;
        m_graphics_queue_operation_bits = graphicsQueueOperationBits;
        m_maximum_image_dimension = maximumImageDimension;
        m_maximum_color_attachment_count = maximumColorAttachmentCount;
        m_maximum_storage_buffer_range = maximumStorageBufferRange;
        m_uniform_buffer_offset_alignment = uniformBufferOffsetAlignment;
        m_storage_buffer_offset_alignment = storageBufferOffsetAlignment;
        m_is_dynamic_rendering_enabled = isDynamicRenderingEnabled;
        m_is_synchronization_two_enabled = isSynchronizationTwoEnabled;
        m_is_buffer_device_address_enabled = isBufferDeviceAddressEnabled;
        m_is_descriptor_indexing_enabled = isDescriptorIndexingEnabled;
        m_is_timeline_semaphore_enabled = isTimelineSemaphoreEnabled;
        m_is_ray_tracing_enabled = isRayTracingEnabled;
        m_format_capabilities = Map.copyOf(Objects.requireNonNull(formatCapabilities,
                "formatCapabilities"));
    }

    /**
     * @return long Device lifetime generation of this snapshot
     */
    public long getDeviceGeneration() {
        return m_device_generation;
    }

    /**
     * @return int Default unified submission queue identifier
     */
    public int getGraphicsQueueIdentifier() {
        return m_graphics_queue_identifier;
    }

    /**
     * @return long Enabled queue operation bits
     */
    public long getGraphicsQueueOperationBits() {
        return m_graphics_queue_operation_bits;
    }

    /**
     * @return int Maximum 2D image dimension
     */
    public int getMaximumImageDimension() {
        return m_maximum_image_dimension;
    }

    /**
     * @return int Maximum color attachments per rendering scope
     */
    public int getMaximumColorAttachmentCount() {
        return m_maximum_color_attachment_count;
    }

    /**
     * @return long Maximum storage buffer range in bytes
     */
    public long getMaximumStorageBufferRange() {
        return m_maximum_storage_buffer_range;
    }

    /**
     * @return long Uniform buffer slice alignment
     */
    public long getUniformBufferOffsetAlignment() {
        return m_uniform_buffer_offset_alignment;
    }

    /**
     * @return long Storage buffer slice alignment
     */
    public long getStorageBufferOffsetAlignment() {
        return m_storage_buffer_offset_alignment;
    }

    /**
     * @return boolean Whether dynamic rendering is enabled
     */
    public boolean isDynamicRenderingEnabled() {
        return m_is_dynamic_rendering_enabled;
    }

    /**
     * @return boolean Whether synchronization2 is enabled
     */
    public boolean isSynchronizationTwoEnabled() {
        return m_is_synchronization_two_enabled;
    }

    /**
     * @return boolean Whether buffer device address is enabled
     */
    public boolean isBufferDeviceAddressEnabled() {
        return m_is_buffer_device_address_enabled;
    }

    /**
     * @return boolean Whether descriptor indexing is enabled
     */
    public boolean isDescriptorIndexingEnabled() {
        return m_is_descriptor_indexing_enabled;
    }

    /**
     * @return boolean Whether timeline semaphores are enabled
     */
    public boolean isTimelineSemaphoreEnabled() {
        return m_is_timeline_semaphore_enabled;
    }

    /**
     * @return boolean Whether every ray tracing feature is enabled
     */
    public boolean isRayTracingEnabled() {
        return m_is_ray_tracing_enabled;
    }

    /**
     * @return Map<Integer, FormatCapabilities> Immutable per-format capability snapshot
     */
    public Map<Integer, FormatCapabilities> getFormatCapabilities() {
        return m_format_capabilities;
    }

    /**
     * @param int formatCode Neutral format code to look up
     * @return FormatCapabilities Capabilities of that format
     * @throws RenderingOperationException When the format is not registered
     */
    public FormatCapabilities requireFormat(int formatCode) throws RenderingOperationException {
        FormatCapabilities formatCapabilities = m_format_capabilities.get(formatCode);
        if (formatCapabilities == null) {
            throw new RenderingOperationException(new RenderingFailure(
                    RenderingErrorCode.UNSUPPORTED_CAPABILITY, null, 0L, null, "requireFormat",
                    "format code " + formatCode + " is not registered", null));
        }
        return formatCapabilities;
    }

    /**
     * @param long requiredOperationBits Queue operations the caller needs
     * @throws RenderingOperationException When an enabled operation bit is missing
     */
    public void requireQueueOperations(long requiredOperationBits)
            throws RenderingOperationException {
        if ((m_graphics_queue_operation_bits & requiredOperationBits) != requiredOperationBits) {
            throw new RenderingOperationException(new RenderingFailure(
                    RenderingErrorCode.UNSUPPORTED_CAPABILITY, null, 0L, null,
                    "requireQueueOperations",
                    "required=" + requiredOperationBits + " enabled="
                            + m_graphics_queue_operation_bits, null));
        }
    }

    /**
     * @param long deviceGeneration Generation the caller is working with
     * @throws RenderingOperationException When the generation differs from this snapshot
     */
    public void requireSameDevice(long deviceGeneration) throws RenderingOperationException {
        if (deviceGeneration != m_device_generation) {
            throw new RenderingOperationException(new RenderingFailure(
                    RenderingErrorCode.STALE_HANDLE, null, 0L, null, "requireSameDevice",
                    "expected generation " + m_device_generation + " but received "
                            + deviceGeneration, null));
        }
    }

    private static void requirePowerOfTwo(long value, String name) {
        if (value <= 0L || (value & (value - 1L)) != 0L) {
            throw new IllegalArgumentException(name + " must be a positive power of two: " + value);
        }
    }
}
