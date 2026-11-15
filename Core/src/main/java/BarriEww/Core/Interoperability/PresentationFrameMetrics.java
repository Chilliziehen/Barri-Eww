package BarriEww.Core.Interoperability;

import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Completed-frame CPU/GPU timings and identity decoded from the Version 1 FrameMetrics ABI
 * (§6.7.3). GPU nanosecond fields are valid only when the GPU-metrics bit is set in
 * validFlags; the Java-measured parameter-write duration is not part of the native record.
 */
public final class PresentationFrameMetrics {
    private final long m_frame_sequence;
    private final long m_swapchain_generation;
    private final int m_frame_slot_index;
    private final int m_image_index;
    private final int m_valid_flags;
    private final int m_present_result_value;
    private final long m_fence_wait_nanoseconds;
    private final long m_acquire_nanoseconds;
    private final long m_native_submit_call_nanoseconds;
    private final long m_present_call_nanoseconds;
    private final long m_total_cpu_frame_nanoseconds;
    private final long m_compute_gpu_nanoseconds;
    private final long m_graphics_gpu_nanoseconds;
    private final long m_final_transfer_gpu_nanoseconds;
    private final long m_total_submitted_gpu_nanoseconds;
    private final int m_present_mode_value;
    private final int m_sharing_mode_value;

    public PresentationFrameMetrics(long frameSequence, long swapchainGeneration, int frameSlotIndex, int imageIndex, int validFlags, int presentResultValue, long fenceWaitNanoseconds, long acquireNanoseconds, long nativeSubmitCallNanoseconds, long presentCallNanoseconds, long totalCpuFrameNanoseconds, long computeGpuNanoseconds, long graphicsGpuNanoseconds, long finalTransferGpuNanoseconds, long totalSubmittedGpuNanoseconds, int presentModeValue, int sharingModeValue) {
        m_frame_sequence = frameSequence;
        m_swapchain_generation = swapchainGeneration;
        m_frame_slot_index = frameSlotIndex;
        m_image_index = imageIndex;
        m_valid_flags = validFlags;
        m_present_result_value = presentResultValue;
        m_fence_wait_nanoseconds = fenceWaitNanoseconds;
        m_acquire_nanoseconds = acquireNanoseconds;
        m_native_submit_call_nanoseconds = nativeSubmitCallNanoseconds;
        m_present_call_nanoseconds = presentCallNanoseconds;
        m_total_cpu_frame_nanoseconds = totalCpuFrameNanoseconds;
        m_compute_gpu_nanoseconds = computeGpuNanoseconds;
        m_graphics_gpu_nanoseconds = graphicsGpuNanoseconds;
        m_final_transfer_gpu_nanoseconds = finalTransferGpuNanoseconds;
        m_total_submitted_gpu_nanoseconds = totalSubmittedGpuNanoseconds;
        m_present_mode_value = presentModeValue;
        m_sharing_mode_value = sharingModeValue;
    }

    public long frameSequence() {
        return m_frame_sequence;
    }

    public long swapchainGeneration() {
        return m_swapchain_generation;
    }

    public int frameSlotIndex() {
        return m_frame_slot_index;
    }

    public int imageIndex() {
        return m_image_index;
    }

    public int validFlags() {
        return m_valid_flags;
    }

    public int presentResultValue() {
        return m_present_result_value;
    }

    public long fenceWaitNanoseconds() {
        return m_fence_wait_nanoseconds;
    }

    public long acquireNanoseconds() {
        return m_acquire_nanoseconds;
    }

    public long nativeSubmitCallNanoseconds() {
        return m_native_submit_call_nanoseconds;
    }

    public long presentCallNanoseconds() {
        return m_present_call_nanoseconds;
    }

    public long totalCpuFrameNanoseconds() {
        return m_total_cpu_frame_nanoseconds;
    }

    public long computeGpuNanoseconds() {
        return m_compute_gpu_nanoseconds;
    }

    public long graphicsGpuNanoseconds() {
        return m_graphics_gpu_nanoseconds;
    }

    public long finalTransferGpuNanoseconds() {
        return m_final_transfer_gpu_nanoseconds;
    }

    public long totalSubmittedGpuNanoseconds() {
        return m_total_submitted_gpu_nanoseconds;
    }

    public int presentModeValue() {
        return m_present_mode_value;
    }

    public int sharingModeValue() {
        return m_sharing_mode_value;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof PresentationFrameMetrics otherValue)) {
            return false;
        }
        return java.util.Objects.equals(m_frame_sequence, otherValue.m_frame_sequence) && java.util.Objects.equals(m_swapchain_generation, otherValue.m_swapchain_generation) && java.util.Objects.equals(m_frame_slot_index, otherValue.m_frame_slot_index) && java.util.Objects.equals(m_image_index, otherValue.m_image_index) && java.util.Objects.equals(m_valid_flags, otherValue.m_valid_flags) && java.util.Objects.equals(m_present_result_value, otherValue.m_present_result_value) && java.util.Objects.equals(m_fence_wait_nanoseconds, otherValue.m_fence_wait_nanoseconds) && java.util.Objects.equals(m_acquire_nanoseconds, otherValue.m_acquire_nanoseconds) && java.util.Objects.equals(m_native_submit_call_nanoseconds, otherValue.m_native_submit_call_nanoseconds) && java.util.Objects.equals(m_present_call_nanoseconds, otherValue.m_present_call_nanoseconds) && java.util.Objects.equals(m_total_cpu_frame_nanoseconds, otherValue.m_total_cpu_frame_nanoseconds) && java.util.Objects.equals(m_compute_gpu_nanoseconds, otherValue.m_compute_gpu_nanoseconds) && java.util.Objects.equals(m_graphics_gpu_nanoseconds, otherValue.m_graphics_gpu_nanoseconds) && java.util.Objects.equals(m_final_transfer_gpu_nanoseconds, otherValue.m_final_transfer_gpu_nanoseconds) && java.util.Objects.equals(m_total_submitted_gpu_nanoseconds, otherValue.m_total_submitted_gpu_nanoseconds) && java.util.Objects.equals(m_present_mode_value, otherValue.m_present_mode_value) && java.util.Objects.equals(m_sharing_mode_value, otherValue.m_sharing_mode_value);
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(m_frame_sequence, m_swapchain_generation, m_frame_slot_index, m_image_index, m_valid_flags, m_present_result_value, m_fence_wait_nanoseconds, m_acquire_nanoseconds, m_native_submit_call_nanoseconds, m_present_call_nanoseconds, m_total_cpu_frame_nanoseconds, m_compute_gpu_nanoseconds, m_graphics_gpu_nanoseconds, m_final_transfer_gpu_nanoseconds, m_total_submitted_gpu_nanoseconds, m_present_mode_value, m_sharing_mode_value);
    }

    @Override
    public String toString() {
        return "PresentationFrameMetrics[" + "frameSequence=" + m_frame_sequence + ", " + "swapchainGeneration=" + m_swapchain_generation + ", " + "frameSlotIndex=" + m_frame_slot_index + ", " + "imageIndex=" + m_image_index + ", " + "validFlags=" + m_valid_flags + ", " + "presentResultValue=" + m_present_result_value + ", " + "fenceWaitNanoseconds=" + m_fence_wait_nanoseconds + ", " + "acquireNanoseconds=" + m_acquire_nanoseconds + ", " + "nativeSubmitCallNanoseconds=" + m_native_submit_call_nanoseconds + ", " + "presentCallNanoseconds=" + m_present_call_nanoseconds + ", " + "totalCpuFrameNanoseconds=" + m_total_cpu_frame_nanoseconds + ", " + "computeGpuNanoseconds=" + m_compute_gpu_nanoseconds + ", " + "graphicsGpuNanoseconds=" + m_graphics_gpu_nanoseconds + ", " + "finalTransferGpuNanoseconds=" + m_final_transfer_gpu_nanoseconds + ", " + "totalSubmittedGpuNanoseconds=" + m_total_submitted_gpu_nanoseconds + ", " + "presentModeValue=" + m_present_mode_value + ", " + "sharingModeValue=" + m_sharing_mode_value + "]";
    }


    /** The validFlags bit set once a completed frame recorded CPU timings. */
    public static final int m_cpu_metrics_valid_flag = 0x1;

    /** The validFlags bit set once a completed frame recorded GPU timestamp timings. */
    public static final int m_gpu_metrics_valid_flag = 0x2;

    /** The fixed native FrameMetricsVersion1 record layout (112 bytes). */
    public static final MemoryLayout m_layout = MemoryLayout.structLayout(
            ValueLayout.JAVA_LONG.withName("frameSequence"),
            ValueLayout.JAVA_LONG.withName("swapchainGeneration"),
            ValueLayout.JAVA_INT.withName("frameSlotIndex"),
            ValueLayout.JAVA_INT.withName("imageIndex"),
            ValueLayout.JAVA_INT.withName("validFlags"),
            ValueLayout.JAVA_INT.withName("presentResultValue"),
            ValueLayout.JAVA_LONG.withName("fenceWaitNanoseconds"),
            ValueLayout.JAVA_LONG.withName("acquireNanoseconds"),
            ValueLayout.JAVA_LONG.withName("nativeSubmitCallNanoseconds"),
            ValueLayout.JAVA_LONG.withName("presentCallNanoseconds"),
            ValueLayout.JAVA_LONG.withName("totalCpuFrameNanoseconds"),
            ValueLayout.JAVA_LONG.withName("computeGpuNanoseconds"),
            ValueLayout.JAVA_LONG.withName("graphicsGpuNanoseconds"),
            ValueLayout.JAVA_LONG.withName("finalTransferGpuNanoseconds"),
            ValueLayout.JAVA_LONG.withName("totalSubmittedGpuNanoseconds"),
            ValueLayout.JAVA_INT.withName("presentModeValue"),
            ValueLayout.JAVA_INT.withName("sharingModeValue"));

    /** The native record byte size (112). */
    public static final long m_byte_size = m_layout.byteSize();

    /** Whether the completed frame's CPU segment timings are valid. */
    public boolean isCpuMetricsValid() {
        return (m_valid_flags & m_cpu_metrics_valid_flag) != 0;
    }

    /** Whether the completed frame's GPU timestamp timings are valid. */
    public boolean isGpuMetricsValid() {
        return (m_valid_flags & m_gpu_metrics_valid_flag) != 0;
    }

    /**
     * Decodes one native FrameMetricsVersion1 record from a 112-byte segment.
     *
     * @param MemorySegment metricsSegment Live segment holding the fixed-layout record
     * @return PresentationFrameMetrics The decoded immutable metrics value
     */
    public static PresentationFrameMetrics decode(MemorySegment metricsSegment) {
        return new PresentationFrameMetrics(
                metricsSegment.get(ValueLayout.JAVA_LONG, 0),
                metricsSegment.get(ValueLayout.JAVA_LONG, 8),
                metricsSegment.get(ValueLayout.JAVA_INT, 16),
                metricsSegment.get(ValueLayout.JAVA_INT, 20),
                metricsSegment.get(ValueLayout.JAVA_INT, 24),
                metricsSegment.get(ValueLayout.JAVA_INT, 28),
                metricsSegment.get(ValueLayout.JAVA_LONG, 32),
                metricsSegment.get(ValueLayout.JAVA_LONG, 40),
                metricsSegment.get(ValueLayout.JAVA_LONG, 48),
                metricsSegment.get(ValueLayout.JAVA_LONG, 56),
                metricsSegment.get(ValueLayout.JAVA_LONG, 64),
                metricsSegment.get(ValueLayout.JAVA_LONG, 72),
                metricsSegment.get(ValueLayout.JAVA_LONG, 80),
                metricsSegment.get(ValueLayout.JAVA_LONG, 88),
                metricsSegment.get(ValueLayout.JAVA_LONG, 96),
                metricsSegment.get(ValueLayout.JAVA_INT, 104),
                metricsSegment.get(ValueLayout.JAVA_INT, 108));
    }
}
