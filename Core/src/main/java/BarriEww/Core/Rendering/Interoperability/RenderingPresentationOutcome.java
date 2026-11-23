package BarriEww.Core.Rendering.Interoperability;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Result of one presentation call, as reported by PresentationOutcome32. The accepted flag never
 * replaces the receipt: the GPU token stays in SubmissionReceipt96.
 */
public final class RenderingPresentationOutcome {
    private final int m_state;
    private final boolean m_was_submission_accepted;
    private final int m_present_result;
    private final int m_submit_result;
    private final long m_host_generation;
    private final long m_frame_sequence;

    RenderingPresentationOutcome(int state, boolean wasSubmissionAccepted, int presentResult,
                                 int submitResult, long hostGeneration, long frameSequence) {
        m_state = state;
        m_was_submission_accepted = wasSubmissionAccepted;
        m_present_result = presentResult;
        m_submit_result = submitResult;
        m_host_generation = hostGeneration;
        m_frame_sequence = frameSequence;
    }

    public int getState() {
        return m_state;
    }

    public boolean wasSubmissionAccepted() {
        return m_was_submission_accepted;
    }

    public int getPresentResult() {
        return m_present_result;
    }

    public int getSubmitResult() {
        return m_submit_result;
    }

    public long getHostGeneration() {
        return m_host_generation;
    }

    public long getFrameSequence() {
        return m_frame_sequence;
    }
}
