package BarriEww.Core.Rendering.Graph;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Orders live GPU passes only. It is not a data dependency and never keeps a pass alive.
 */
public final class PassOrderConstraint {
    private final long m_before_pass_identifier;
    private final long m_after_pass_identifier;

    /**
     * @param long beforePassIdentifier Pass that runs first; positive
     * @param long afterPassIdentifier Pass that runs afterwards; positive and different
     * @throws IllegalArgumentException When an identity is not positive or both are equal
     */
    public PassOrderConstraint(long beforePassIdentifier, long afterPassIdentifier) {
        if (beforePassIdentifier <= 0L || afterPassIdentifier <= 0L) {
            throw new IllegalArgumentException("Order endpoints must be positive");
        }
        if (beforePassIdentifier == afterPassIdentifier) {
            throw new IllegalArgumentException("An order constraint needs two distinct passes");
        }
        m_before_pass_identifier = beforePassIdentifier;
        m_after_pass_identifier = afterPassIdentifier;
    }

    /**
     * @return long Pass that runs first
     */
    public long getBeforePassIdentifier() {
        return m_before_pass_identifier;
    }

    /**
     * @return long Pass that runs afterwards
     */
    public long getAfterPassIdentifier() {
        return m_after_pass_identifier;
    }
}
