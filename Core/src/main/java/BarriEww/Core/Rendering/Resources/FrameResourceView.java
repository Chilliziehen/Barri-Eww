package BarriEww.Core.Rendering.Resources;

import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import java.util.Objects;

/**
 * @note ThreadSafety: Closing is owned by the frame owner; readers must not race a close.
 * Read-only Java owner wrapper of one native frame resource table. Closing it releases only this
 * wrapper's lease; native work that still uses the table keeps its own lifetime.
 */
public final class FrameResourceView implements AutoCloseable {
    private final ExecutionIdentity m_execution_identity;
    private final long m_table_identifier;
    private boolean m_is_closed;

    /**
     * @param ExecutionIdentity executionIdentity Execution the table belongs to
     * @param long tableIdentifier Opaque native table identifier; positive
     * @throws IllegalArgumentException When the table identifier is not positive
     */
    public FrameResourceView(ExecutionIdentity executionIdentity, long tableIdentifier) {
        if (tableIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "tableIdentifier must be positive: " + tableIdentifier);
        }
        m_execution_identity = Objects.requireNonNull(executionIdentity, "executionIdentity");
        m_table_identifier = tableIdentifier;
    }

    /**
     * @return ExecutionIdentity Execution the table belongs to
     */
    public ExecutionIdentity getExecutionIdentity() {
        return m_execution_identity;
    }

    /**
     * @return long Opaque native table identifier
     */
    public long getTableIdentifier() {
        return m_table_identifier;
    }

    /**
     * @return boolean Whether this wrapper still holds its lease
     */
    public boolean isClosed() {
        return m_is_closed;
    }

    /**
     * @note ThreadSafety: Idempotent; releases this wrapper's lease exactly once.
     */
    @Override
    public void close() {
        m_is_closed = true;
    }
}
