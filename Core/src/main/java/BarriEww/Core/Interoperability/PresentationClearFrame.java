package BarriEww.Core.Interoperability;

import java.util.Optional;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * The result of rendering one clear frame: the begin-frame status/identity, the submit-and-
 * present status, and the completed metrics of the prior frame that reused this slot.
 */
public final class PresentationClearFrame {
    private final PresentationFrameStatus m_begin_status;
    private final PresentationFrameStatus m_submit_status;
    private final int m_frame_slot_index;
    private final int m_image_index;
    private final long m_frame_sequence;
    private final long m_swapchain_generation;
    private final Optional<PresentationFrameMetrics> m_prior_metrics;

    public PresentationClearFrame(PresentationFrameStatus beginStatus, PresentationFrameStatus submitStatus, int frameSlotIndex, int imageIndex, long frameSequence, long swapchainGeneration, Optional<PresentationFrameMetrics> priorMetrics) {
        m_begin_status = beginStatus;
        m_submit_status = submitStatus;
        m_frame_slot_index = frameSlotIndex;
        m_image_index = imageIndex;
        m_frame_sequence = frameSequence;
        m_swapchain_generation = swapchainGeneration;
        m_prior_metrics = priorMetrics;
    }

    public PresentationFrameStatus beginStatus() {
        return m_begin_status;
    }

    public PresentationFrameStatus submitStatus() {
        return m_submit_status;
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
        if (!(other instanceof PresentationClearFrame otherValue)) {
            return false;
        }
        return java.util.Objects.equals(m_begin_status, otherValue.m_begin_status) && java.util.Objects.equals(m_submit_status, otherValue.m_submit_status) && java.util.Objects.equals(m_frame_slot_index, otherValue.m_frame_slot_index) && java.util.Objects.equals(m_image_index, otherValue.m_image_index) && java.util.Objects.equals(m_frame_sequence, otherValue.m_frame_sequence) && java.util.Objects.equals(m_swapchain_generation, otherValue.m_swapchain_generation) && java.util.Objects.equals(m_prior_metrics, otherValue.m_prior_metrics);
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(m_begin_status, m_submit_status, m_frame_slot_index, m_image_index, m_frame_sequence, m_swapchain_generation, m_prior_metrics);
    }

    @Override
    public String toString() {
        return "PresentationClearFrame[" + "beginStatus=" + m_begin_status + ", " + "submitStatus=" + m_submit_status + ", " + "frameSlotIndex=" + m_frame_slot_index + ", " + "imageIndex=" + m_image_index + ", " + "frameSequence=" + m_frame_sequence + ", " + "swapchainGeneration=" + m_swapchain_generation + ", " + "priorMetrics=" + m_prior_metrics + "]";
    }
}
