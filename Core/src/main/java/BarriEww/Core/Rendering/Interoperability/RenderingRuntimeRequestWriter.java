package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.Interoperability.PresentationBootstrapHandles;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.Objects;

/**
 * @note ThreadSafety: Stateless; every call owns one confined arena.
 * Builds the 0.2 create request of the rendering runtime from the handles a host already borrowed,
 * so a real host (Minecraft) does not need the golden generator to open a runtime.
 */
public final class RenderingRuntimeRequestWriter {
    /** Operation code of a create request. */
    public static final int m_operation_create = 1;
    /** First device generation a host creates; a rebuilt device starts a new host. */
    public static final long m_first_device_generation = 1L;
    /** First host owner generation; a rebuilt host starts a new owner. */
    public static final long m_first_host_owner_generation = 1L;
    /** Worker count the baseline runtime is created with. */
    public static final int m_worker_count = 1;
    /** Bounded submission queue capacity of the baseline runtime. */
    public static final int m_queue_capacity = 4;
    /** Application programming interface version the host negotiated. */
    public static final int m_application_programming_interface_version = 14;
    /** Shutdown budget of the baseline runtime. */
    public static final long m_shutdown_timeout_nanoseconds = 1_000_000_000L;
    /** Receipt retain count of the baseline runtime. */
    public static final long m_maximum_receipt_count = 64L;
    /** Descriptor count of the baseline runtime. */
    public static final long m_maximum_descriptor_count = 1024L;
    /** Barrier count of the baseline runtime. */
    public static final long m_maximum_barrier_count = 128L;
    /** Capability mask of a host that provides dynamic rendering and synchronization two. */
    public static final long m_default_capability_mask =
        RenderingRuntimeCreateInfo.m_capability_dynamic_rendering
            | RenderingRuntimeCreateInfo.m_capability_synchronization_two;

    private static final long m_request_byte_capacity = 4096L;
    private static final int m_maximum_section_count = 4;

    private RenderingRuntimeRequestWriter() {
    }

    /**
     * @param PresentationBootstrapHandles bootstrapHandles Borrowed host handles
     * @param RenderingLimits limits Budgets of the runtime
     * @return byte[] Canonical create request with the first device and host generations
     * @throws RenderingOperationException When a record cannot be encoded
     * @throws IllegalArgumentException When a handle is missing or the budgets are inconsistent
     */
    public static byte[] buildCreateRequest(PresentationBootstrapHandles bootstrapHandles,
                                            RenderingLimits limits)
            throws RenderingOperationException {
        return buildCreateRequest(bootstrapHandles, limits, m_first_device_generation,
                m_first_host_owner_generation, m_default_capability_mask);
    }

    /**
     * @param PresentationBootstrapHandles bootstrapHandles Borrowed host handles
     * @param RenderingLimits limits Budgets of the runtime
     * @param long deviceGeneration Generation stamped on every later submission
     * @param long hostOwnerGeneration Generation of the borrowing host
     * @param long capabilityMask Capabilities the host verified on its device
     * @return byte[] Canonical create request
     * @throws RenderingOperationException When a record cannot be encoded
     * @throws IllegalArgumentException When a handle is missing, a generation is not positive or
     *         the budgets are inconsistent with the request
     */
    public static byte[] buildCreateRequest(PresentationBootstrapHandles bootstrapHandles,
                                            RenderingLimits limits, long deviceGeneration,
                                            long hostOwnerGeneration, long capabilityMask)
            throws RenderingOperationException {
        Objects.requireNonNull(bootstrapHandles, "bootstrapHandles");
        Objects.requireNonNull(limits, "limits");
        RenderingRuntimeCreateInfo createInfo = new RenderingRuntimeCreateInfo(
                bootstrapHandles.instanceHandle(), bootstrapHandles.physicalDeviceHandle(),
                bootstrapHandles.logicalDeviceHandle(), bootstrapHandles.graphicsQueueHandle(),
                bootstrapHandles.presentQueueHandle(), bootstrapHandles.surfaceHandle(),
                deviceGeneration, hostOwnerGeneration,
                bootstrapHandles.graphicsQueueFamilyIndex(),
                bootstrapHandles.presentQueueFamilyIndex(), m_worker_count, m_queue_capacity,
                limits.getMaximumInFlightExecutionCount(),
                m_application_programming_interface_version, limits.getMaximumTaskCount(),
                limits.getMaximumCommandByteCount(), limits.getMaximumResourceCount(),
                capabilityMask, m_shutdown_timeout_nanoseconds, m_maximum_receipt_count,
                m_maximum_descriptor_count, m_maximum_barrier_count);
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(m_request_byte_capacity, 8L);
            RenderingRequestWriter writer = new RenderingRequestWriter(target,
                    m_maximum_section_count);
            writer.writeHeader(m_operation_create, 1L, null, 0L);
            MemorySegment createSection = writer.beginSection(
                    RenderingProtocolSection.m_runtime_create,
                    RenderingProtocolRecordLayout.m_runtime_create_stride, 1L);
            RenderingProtocolRecords.writeRuntimeCreate(createSection, 0L, createInfo);
            MemorySegment limitsSection = writer.beginSection(
                    RenderingProtocolSection.m_runtime_limits,
                    RenderingProtocolRecordLayout.m_runtime_limits_stride, 1L);
            RenderingProtocolRecords.writeRuntimeLimits(limitsSection, 0L, createInfo, limits);
            MemorySegment envelope = writer.finish();
            byte[] envelopeBytes = new byte[(int) envelope.byteSize()];
            for (int byteIndex = 0; byteIndex < envelopeBytes.length; byteIndex++) {
                envelopeBytes[byteIndex] = envelope.get(ValueLayout.JAVA_BYTE, byteIndex);
            }
            return envelopeBytes;
        }
    }
}
