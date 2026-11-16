package BarriEww.Core.Rendering.Graph;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Orders Core Prepare work only. It never creates a GPU synchronization edge.
 */
public final class PreparationDependency {
    private final long m_before_pass_identifier;
    private final long m_after_pass_identifier;

    /**
     * @param long beforePassIdentifier Pass that prepares first; positive
     * @param long afterPassIdentifier Pass that prepares afterwards; positive and different
     * @throws IllegalArgumentException When an identity is not positive or both are equal
     */
    public PreparationDependency(long beforePassIdentifier, long afterPassIdentifier) {
        if (beforePassIdentifier <= 0L || afterPassIdentifier <= 0L) {
            throw new IllegalArgumentException("Preparation endpoints must be positive");
        }
        if (beforePassIdentifier == afterPassIdentifier) {
            throw new IllegalArgumentException("A preparation dependency needs two distinct passes");
        }
        m_before_pass_identifier = beforePassIdentifier;
        m_after_pass_identifier = afterPassIdentifier;
    }

    /**
     * @return long Pass that prepares first
     */
    public long getBeforePassIdentifier() {
        return m_before_pass_identifier;
    }

    /**
     * @return long Pass that prepares afterwards
     */
    public long getAfterPassIdentifier() {
        return m_after_pass_identifier;
    }
}
