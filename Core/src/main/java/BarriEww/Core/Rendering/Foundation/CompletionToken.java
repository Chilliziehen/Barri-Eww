package BarriEww.Core.Rendering.Foundation;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Evidence that the driver accepted one submission. A token is created only from an accepted
 * submission; reserved-but-unaccepted sequence numbers must never become business tokens.
 */
public final class CompletionToken {
    private final long m_device_generation;
    private final int m_queue_identifier;
    private final long m_submission_sequence;

    /**
     * @param long deviceGeneration Device lifetime this submission belongs to; positive
     * @param int queueIdentifier Runtime-controlled queue number; not a queue family index
     * @param long submissionSequence Accepted submission number on that queue; positive
     * @throws IllegalArgumentException When a field is outside its domain
     */
    public CompletionToken(long deviceGeneration, int queueIdentifier, long submissionSequence) {
        if (deviceGeneration <= 0L || queueIdentifier < 0 || submissionSequence <= 0L) {
            throw new IllegalArgumentException("Invalid completion token: device="
                    + deviceGeneration + ", queue=" + queueIdentifier + ", sequence="
                    + submissionSequence);
        }
        m_device_generation = deviceGeneration;
        m_queue_identifier = queueIdentifier;
        m_submission_sequence = submissionSequence;
    }

    /**
     * @return long Device lifetime generation of this submission
     */
    public long getDeviceGeneration() {
        return m_device_generation;
    }

    /**
     * @return int Runtime-controlled queue number
     */
    public int getQueueIdentifier() {
        return m_queue_identifier;
    }

    /**
     * @return long Accepted submission sequence on that queue
     */
    public long getSubmissionSequence() {
        return m_submission_sequence;
    }

    /**
     * @param CompletionToken other Token of the same device and queue domain
     * @return long Negative, zero or positive ordering inside the queue; never subtracts
     * @throws IllegalArgumentException When the tokens belong to different domains
     */
    public long compareWithinQueue(CompletionToken other) {
        requireSameQueue(other);
        return Long.compare(m_submission_sequence, other.m_submission_sequence);
    }

    /**
     * @param CompletionToken other Token to compare against
     * @return boolean Whether both tokens share one device generation and queue
     */
    public boolean isSameQueue(CompletionToken other) {
        return m_device_generation == other.m_device_generation
                && m_queue_identifier == other.m_queue_identifier;
    }

    private void requireSameQueue(CompletionToken other) {
        Objects.requireNonNull(other, "other");
        if (!isSameQueue(other)) {
            throw new IllegalArgumentException(
                    "Completion tokens belong to different device or queue domains");
        }
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof CompletionToken otherToken)) {
            return false;
        }
        return m_device_generation == otherToken.m_device_generation
                && m_queue_identifier == otherToken.m_queue_identifier
                && m_submission_sequence == otherToken.m_submission_sequence;
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_device_generation, m_queue_identifier, m_submission_sequence);
    }

    @Override
    public String toString() {
        return "CompletionToken[device=" + m_device_generation + ", queue="
                + m_queue_identifier + ", sequence=" + m_submission_sequence + "]";
    }
}
