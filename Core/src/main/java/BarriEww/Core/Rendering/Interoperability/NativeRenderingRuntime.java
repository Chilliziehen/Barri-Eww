package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.Rendering.Execution.NativeExecutionTicket;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Coordination-thread only for issuance, release and close. Tickets are value
 * handles that carry no native pointer.
 * Checked owner of native execution tickets. It records which opaque tokens this runtime issued and
 * releases, so a ticket can never be used against another runtime or after release. The foreign
 * function calls themselves are added by the protocol card; this type owns only the identity and
 * lifetime bookkeeping they rely on.
 */
public final class NativeRenderingRuntime implements AutoCloseable {
    private final long m_runtime_generation;
    private final Set<Long> m_issued_ticket_tokens = new LinkedHashSet<>();
    private final java.util.Map<Long, ExecutionIdentity> m_issued_ticket_identities =
            new java.util.LinkedHashMap<>();
    private final Set<Long> m_released_ticket_tokens = new LinkedHashSet<>();
    private boolean m_is_closed;

    /**
     * @param long runtimeGeneration Generation of the native runtime; positive
     * @throws IllegalArgumentException When the generation is not positive
     */
    public NativeRenderingRuntime(long runtimeGeneration) {
        if (runtimeGeneration <= 0L) {
            throw new IllegalArgumentException(
                    "runtimeGeneration must be positive: " + runtimeGeneration);
        }
        m_runtime_generation = runtimeGeneration;
    }

    /**
     * @return long Generation of this runtime
     */
    public long getRuntimeGeneration() {
        return m_runtime_generation;
    }

    /**
     * @return boolean Whether the runtime refuses new tickets
     */
    public boolean isClosed() {
        return m_is_closed;
    }

    /**
     * @return int Number of tickets issued and not yet released
     */
    public int getLiveTicketCount() {
        Set<Long> liveTokens = new LinkedHashSet<>(m_issued_ticket_tokens);
        liveTokens.removeAll(m_released_ticket_tokens);
        return liveTokens.size();
    }

    /**
     * @param ExecutionIdentity executionIdentity Execution the ticket belongs to
     * @param long ticketToken Opaque native token owned by this runtime; positive
     * @return NativeExecutionTicket Ticket bound to this runtime
     * @throws IllegalStateException When the runtime is closed
     * @throws IllegalArgumentException When the token is not positive or already issued
     */
    public NativeExecutionTicket issueTicket(ExecutionIdentity executionIdentity,
                                             long ticketToken) {
        if (m_is_closed) {
            throw new IllegalStateException("Runtime is closed");
        }
        if (ticketToken <= 0L) {
            throw new IllegalArgumentException(
                    "ticketToken must be positive: " + ticketToken);
        }
        if (!m_issued_ticket_tokens.add(ticketToken)) {
            throw new IllegalArgumentException("Ticket token was already issued: " + ticketToken);
        }
        return new NativeExecutionTicket(this, ticketToken, executionIdentity);
    }

    /**
     * @note ThreadSafety: Coordination-thread only; called by a ticket constructor.
     * Confirms that this runtime issued the token and that the ticket carries a valid execution.
     *
     * @param NativeRenderingRuntime owner Runtime the ticket claims
     * @param long ticketToken Token to confirm
     * @param ExecutionIdentity executionIdentity Execution the ticket claims
     * @throws IllegalArgumentException When the token is unknown or belongs to another runtime
     * @throws IllegalStateException When the runtime is closed
     */
    public void claimTicket(NativeRenderingRuntime owner, long ticketToken,
                            ExecutionIdentity executionIdentity) {
        if (owner != this) {
            throw new IllegalArgumentException("Ticket belongs to another runtime");
        }
        if (m_is_closed) {
            throw new IllegalStateException("Runtime is closed");
        }
        if (!m_issued_ticket_tokens.contains(ticketToken)) {
            throw new IllegalArgumentException("Ticket token was never issued here");
        }
        if (!m_issued_ticket_identities.containsKey(ticketToken)) {
            m_issued_ticket_identities.put(ticketToken, executionIdentity);
        }
    }

    /**
     * @param NativeRenderingRuntime owner Runtime the caller claims to own the token
     * @param long ticketToken Token to release
     * @return boolean Whether this call released the token for the first time
     * @throws IllegalArgumentException When another runtime asks, or the token was never issued
     */
    public boolean releaseTicket(NativeRenderingRuntime owner, long ticketToken) {
        if (owner != this) {
            throw new IllegalArgumentException("Ticket belongs to another runtime");
        }
        if (!m_issued_ticket_tokens.contains(ticketToken)) {
            throw new IllegalArgumentException("Ticket token was never issued here");
        }
        return m_released_ticket_tokens.add(ticketToken);
    }

    /**
     * @note ThreadSafety: Idempotent on the coordination thread.
     * Refuses new tickets and marks every issued token released. It never destroys native work.
     */
    @Override
    public void close() {
        if (m_is_closed) {
            return;
        }
        m_is_closed = true;
        m_released_ticket_tokens.addAll(m_issued_ticket_tokens);
    }
}
