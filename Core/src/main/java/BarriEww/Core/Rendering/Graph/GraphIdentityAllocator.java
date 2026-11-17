package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import java.util.concurrent.atomic.AtomicLong;

/**
 * @note ThreadSafety: Thread-safe through one atomic counter; safe for concurrent callers.
 * Issues engine-wide graph identities. An issued value is never reused, and exhaustion fails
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
     * Starts issuing from the given identity. Package-private so exhaustion is testable without
     * iterating through the whole identity space; production callers use the no-argument
     * constructor.
     *
     * @param long firstIdentifier First identity to issue; positive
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
     * @throws GraphValidationException When the identity space is exhausted
     */
    public long allocateIdentifier() throws GraphValidationException {
        while (true) {
            long candidateIdentifier = m_next_identifier.get();
            if (candidateIdentifier == Long.MAX_VALUE) {
                throw exhaustionFailure();
            }
            if (m_next_identifier.compareAndSet(candidateIdentifier, candidateIdentifier + 1L)) {
                return candidateIdentifier;
            }
        }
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

    private GraphValidationException exhaustionFailure() {
        return new GraphValidationException(new RenderingFailure(
                RenderingErrorCode.BUDGET_EXCEEDED, null, 0L, null, "allocateIdentifier",
                "graph identity space is exhausted", null));
    }
}
