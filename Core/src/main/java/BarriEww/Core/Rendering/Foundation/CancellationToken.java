package BarriEww.Core.Rendering.Foundation;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * @note ThreadSafety: Thread-safe through one atomic flag; request and query from any thread.
 * Cooperative CPU cancellation for one execution. It stops pending CPU work and later
 * submissions, but it never claims that the driver cancelled submitted GPU work.
 */
public final class CancellationToken {
    private final AtomicBoolean m_is_cancellation_requested = new AtomicBoolean(false);

    /**
     * @return boolean Whether this call changed the token from pending to cancelled
     */
    public boolean requestCancellation() {
        return m_is_cancellation_requested.compareAndSet(false, true);
    }

    /**
     * @return boolean Whether cancellation was already requested
     */
    public boolean isCancellationRequested() {
        return m_is_cancellation_requested.get();
    }
}
