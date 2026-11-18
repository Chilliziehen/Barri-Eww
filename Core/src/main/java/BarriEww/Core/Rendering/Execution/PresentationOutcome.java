package BarriEww.Core.Rendering.Execution;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; one instance per presentation step.
 * Result of one acquire, submit or present step. Uncalled results keep the explicit sentinel; an
 * unrelated VkResult is never reused to mean "not called".
 */
public final class PresentationOutcome {
    private static final int m_not_called_result = Integer.MIN_VALUE;

    private final PresentationOutcomeState m_state;
    private final boolean m_was_submission_accepted;
    private final int m_present_result;
    private final int m_submit_result;
    private final long m_host_generation;
    private final long m_frame_sequence;

    /**
     * @param PresentationOutcomeState state Outcome state
     * @param boolean wasSubmissionAccepted Whether the driver accepted the submission
     * @param int presentResult Present result code, or the explicit not-called sentinel
     * @param int submitResult Submit result code, or the explicit not-called sentinel
     * @param long hostGeneration Host attachment generation the step belongs to
     * @param long frameSequence Frame sequence the step belongs to
     * @throws IllegalArgumentException When the generation or sequence is not positive
     */
    public PresentationOutcome(PresentationOutcomeState state, boolean wasSubmissionAccepted,
                               int presentResult, int submitResult, long hostGeneration,
                               long frameSequence) {
        if (hostGeneration <= 0L || frameSequence <= 0L) {
            throw new IllegalArgumentException(
                    "Host generation and frame sequence must be positive");
        }
        m_state = Objects.requireNonNull(state, "state");
        m_was_submission_accepted = wasSubmissionAccepted;
        m_present_result = presentResult;
        m_submit_result = submitResult;
        m_host_generation = hostGeneration;
        m_frame_sequence = frameSequence;
    }

    /**
     * @return PresentationOutcomeState Outcome state
     */
    public PresentationOutcomeState getState() {
        return m_state;
    }

    /**
     * @return boolean Whether the driver accepted the submission
     */
    public boolean wasSubmissionAccepted() {
        return m_was_submission_accepted;
    }

    /**
     * @return int Present result code, or the not-called sentinel
     */
    public int getPresentResult() {
        return m_present_result;
    }

    /**
     * @return int Submit result code, or the not-called sentinel
     */
    public int getSubmitResult() {
        return m_submit_result;
    }

    /**
     * @return long Host attachment generation
     */
    public long getHostGeneration() {
        return m_host_generation;
    }

    /**
     * @return long Frame sequence
     */
    public long getFrameSequence() {
        return m_frame_sequence;
    }

    /**
     * @return int Explicit sentinel meaning the corresponding call was not made
     */
    public static int getNotCalledResult() {
        return m_not_called_result;
    }

    @Override
    public String toString() {
        return "PresentationOutcome[" + m_state + ", accepted=" + m_was_submission_accepted
                + ", present=" + m_present_result + ", submit=" + m_submit_result + "]";
    }
}
