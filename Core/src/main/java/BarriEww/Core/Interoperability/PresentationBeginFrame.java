package BarriEww.Core.Interoperability;

import java.util.Optional;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * The result of beginning one presentation frame: the frame status, the acquired slot/image
 * identity, and the completed metrics of the prior frame that reused this slot (when valid).
 */
public final class PresentationBeginFrame {
    private final PresentationFrameStatus m_status;
    private final int m_frame_slot_index;
    private final int m_image_index;
    private final long m_frame_sequence;
    private final long m_swapchain_generation;
    private final Optional<PresentationFrameMetrics> m_prior_metrics;

    public PresentationBeginFrame(PresentationFrameStatus status, int frameSlotIndex, int imageIndex, long frameSequence, long swapchainGeneration, Optional<PresentationFrameMetrics> priorMetrics) {
        m_status = status;
        m_frame_slot_index = frameSlotIndex;
        m_image_index = imageIndex;
        m_frame_sequence = frameSequence;
        m_swapchain_generation = swapchainGeneration;
        m_prior_metrics = priorMetrics;
    }

    public PresentationFrameStatus status() {
        return m_status;
    }

    public int frameSlotIndex() {
        return m_frame_slot_index;
    }

    public int imageIndex() {
        return m_image_index;
    }

    public long frameSequence() {
        return m_frame_sequence;
    }

    public long swapchainGeneration() {
        return m_swapchain_generation;
    }

    public Optional<PresentationFrameMetrics> priorMetrics() {
        return m_prior_metrics;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof PresentationBeginFrame otherValue)) {
            return false;
        }
        return java.util.Objects.equals(m_status, otherValue.m_status) && java.util.Objects.equals(m_frame_slot_index, otherValue.m_frame_slot_index) && java.util.Objects.equals(m_image_index, otherValue.m_image_index) && java.util.Objects.equals(m_frame_sequence, otherValue.m_frame_sequence) && java.util.Objects.equals(m_swapchain_generation, otherValue.m_swapchain_generation) && java.util.Objects.equals(m_prior_metrics, otherValue.m_prior_metrics);
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(m_status, m_frame_slot_index, m_image_index, m_frame_sequence, m_swapchain_generation, m_prior_metrics);
    }

    @Override
    public String toString() {
        return "PresentationBeginFrame[" + "status=" + m_status + ", " + "frameSlotIndex=" + m_frame_slot_index + ", " + "imageIndex=" + m_image_index + ", " + "frameSequence=" + m_frame_sequence + ", " + "swapchainGeneration=" + m_swapchain_generation + ", " + "priorMetrics=" + m_prior_metrics + "]";
    }
}
