package BarriEww.Core.Rendering.Execution;

import java.util.Objects;

/**
 * @note ThreadSafety: Borrowed value handed to the submission gate; consumed or terminally disposed
 * by the frame owner.
 * Identifies one acquired presentation frame. It does not own the swapchain image and never proves
 * that the GPU finished anything.
 */
public final class PresentationFrameToken {
    private final long m_token_identifier;
    private final long m_host_generation;
    private final long m_frame_sequence;
    private final int m_image_index;

    /**
     * @param long tokenIdentifier Token identity; positive
     * @param long hostGeneration Host attachment generation; positive
     * @param long frameSequence Frame sequence; positive
     * @param int imageIndex Swapchain image index; non-negative
     * @throws IllegalArgumentException When an identity is not positive or the index is negative
     */
    public PresentationFrameToken(long tokenIdentifier, long hostGeneration, long frameSequence,
                                  int imageIndex) {
        if (tokenIdentifier <= 0L || hostGeneration <= 0L || frameSequence <= 0L) {
            throw new IllegalArgumentException(
                    "Token, generation and sequence must be positive");
        }
        if (imageIndex < 0) {
            throw new IllegalArgumentException(
                    "imageIndex must not be negative: " + imageIndex);
        }
        m_token_identifier = tokenIdentifier;
        m_host_generation = hostGeneration;
        m_frame_sequence = frameSequence;
        m_image_index = imageIndex;
    }

    /**
     * @return long Token identity
     */
    public long getTokenIdentifier() {
        return m_token_identifier;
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
     * @return int Swapchain image index
     */
    public int getImageIndex() {
        return m_image_index;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof PresentationFrameToken otherToken)) {
            return false;
        }
        return m_token_identifier == otherToken.m_token_identifier
                && m_host_generation == otherToken.m_host_generation
                && m_frame_sequence == otherToken.m_frame_sequence
                && m_image_index == otherToken.m_image_index;
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_token_identifier, m_host_generation, m_frame_sequence, m_image_index);
    }

    @Override
    public String toString() {
        return "PresentationFrameToken[" + m_token_identifier + ", host=" + m_host_generation
                + ", sequence=" + m_frame_sequence + ", image=" + m_image_index + "]";
    }
}
