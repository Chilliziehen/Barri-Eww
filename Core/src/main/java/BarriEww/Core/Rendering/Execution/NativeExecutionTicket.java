package BarriEww.Core.Rendering.Execution;

import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Interoperability.NativeRenderingRuntime;
import java.util.Objects;

/**
 * @note ThreadSafety: One ticket is owned by one execution; closing it twice releases once.
 * Java owner handle of one accepted native execution. Closing it withdraws only this Java lease; it
 * never makes already submitted native work disappear.
 */
public final class NativeExecutionTicket implements AutoCloseable {
    private final NativeRenderingRuntime m_owner;
    private final long m_ticket_token;
    private final ExecutionIdentity m_execution_identity;
    private boolean m_is_released;

    /**
     * @param NativeRenderingRuntime owner Runtime that must have issued the token
     * @param long ticketToken Opaque token previously issued by that runtime
     * @param ExecutionIdentity executionIdentity Execution the ticket belongs to
     * @throws IllegalArgumentException When the runtime never issued that token
     * @throws IllegalStateException When the runtime is closed
     */
    public NativeExecutionTicket(NativeRenderingRuntime owner, long ticketToken,
                                 ExecutionIdentity executionIdentity) {
        m_owner = Objects.requireNonNull(owner, "owner");
        m_execution_identity = Objects.requireNonNull(executionIdentity, "executionIdentity");
        m_owner.claimTicket(m_owner, ticketToken, m_execution_identity);
        m_ticket_token = ticketToken;
    }

    /**
     * @return ExecutionIdentity Execution the ticket belongs to
     */
    public ExecutionIdentity getExecutionIdentity() {
        return m_execution_identity;
    }

    /**
     * @param NativeRenderingRuntime owner Runtime that must be the issuing owner
     * @return long Opaque ticket token for that runtime
     * @throws IllegalArgumentException When another runtime asks for the token
     * @throws IllegalStateException When the ticket was already released
     */
    public long getTokenForOwner(NativeRenderingRuntime owner) {
        if (owner != m_owner) {
            throw new IllegalArgumentException("Ticket belongs to another runtime");
        }
        if (m_is_released) {
            throw new IllegalStateException("Ticket was already released");
        }
        return m_ticket_token;
    }

    /**
     * @return boolean Whether this Java lease was released
     */
    public boolean isReleased() {
        return m_is_released;
    }

    /**
     * @note ThreadSafety: Idempotent; releases the Java lease exactly once.
     */
    @Override
    public void close() {
        if (m_is_released) {
            return;
        }
        m_is_released = true;
        m_owner.releaseTicket(m_owner, m_ticket_token);
    }
}
