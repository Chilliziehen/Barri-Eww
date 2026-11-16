package BarriEww.Core.Rendering.Foundation;

import java.util.concurrent.atomic.AtomicLong;

/**
 * @note ThreadSafety: Thread-safe through one atomic counter; safe for concurrent callers.
 * Issues process-local graph identities. An issued value is never reused, and exhaustion fails
 * permanently instead of wrapping around.
 */
public final class GraphIdentityAllocator {
    private final AtomicLong m_next_identifier;

    /**
     * @note ThreadSafety: Construction is single-threaded; the counter is atomic afterwards.
     * Creates an allocator that starts issuing from one.
     */
    public GraphIdentityAllocator() {
        this(1L);
    }

    /**
     * @note ThreadSafety: Construction is single-threaded; the counter is atomic afterwards.
     * Creates an allocator that starts issuing from the given identity. Callers outside this
     * package use the no-argument constructor; this overload exists so exhaustion is testable.
     *
     * @param long firstIdentifier First identity to issue; must be positive
     * @throws IllegalArgumentException When the identifier is not positive
     */
    GraphIdentityAllocator(long firstIdentifier) {
        if (firstIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "firstIdentifier must be positive: " + firstIdentifier);
        }
        m_next_identifier = new AtomicLong(firstIdentifier);
    }

    /**
     * @return long Fresh identity greater than zero
     * @throws IllegalStateException When the identity space is exhausted
     */
    public long allocate() {
        long candidateIdentifier = m_next_identifier.getAndIncrement();
        if (candidateIdentifier <= 0L || candidateIdentifier == Long.MAX_VALUE) {
            m_next_identifier.set(Long.MAX_VALUE);
            throw new IllegalStateException("Graph identity space is exhausted");
        }
        return candidateIdentifier;
    }

    /**
     * @return boolean Whether no further identity can be issued
     */
    public boolean isExhausted() {
        return m_next_identifier.get() == Long.MAX_VALUE;
    }

    /**
     * @return long The next identity that would be issued, without consuming it
     */
    public long peekNextIdentifier() {
        return m_next_identifier.get();
    }
}
