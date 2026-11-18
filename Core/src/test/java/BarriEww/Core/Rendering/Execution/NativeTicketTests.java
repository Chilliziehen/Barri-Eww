package BarriEww.Core.Rendering.Execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Interoperability.NativeRenderingRuntime;
import org.junit.jupiter.api.Test;

/** Unit tests for runtime-owned tickets and planned execution dependencies. */
class NativeTicketTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(181L, 1L, 1L, 0L);

    @Test
    void runtimeIssuesAndReleasesTicketsOnce() {
        NativeRenderingRuntime runtime = new NativeRenderingRuntime(1L);
        NativeExecutionTicket ticket = runtime.issueTicket(m_execution_identity, 11L);

        assertEquals(m_execution_identity, ticket.getExecutionIdentity());
        assertEquals(11L, ticket.getTokenForOwner(runtime));
        assertFalse(ticket.isReleased());
        assertEquals(1, runtime.getLiveTicketCount());
        assertThrows(IllegalArgumentException.class,
                () -> runtime.issueTicket(m_execution_identity, 11L));
        assertThrows(IllegalArgumentException.class, () -> new NativeExecutionTicket(runtime, 99L,
                m_execution_identity));

        ticket.close();
        ticket.close();
        assertTrue(ticket.isReleased());
        assertEquals(0, runtime.getLiveTicketCount());
        assertThrows(IllegalStateException.class, () -> ticket.getTokenForOwner(runtime));
        runtime.close();
        runtime.close();
        assertTrue(runtime.isClosed());
        assertThrows(IllegalStateException.class,
                () -> runtime.issueTicket(m_execution_identity, 12L));
    }

    @Test
    void ticketRejectsForeignRuntimeAndClosedRuntime() {
        NativeRenderingRuntime firstRuntime = new NativeRenderingRuntime(1L);
        NativeRenderingRuntime secondRuntime = new NativeRenderingRuntime(2L);
        NativeExecutionTicket ticket = firstRuntime.issueTicket(m_execution_identity, 21L);

        assertThrows(IllegalArgumentException.class, () -> ticket.getTokenForOwner(secondRuntime));
        assertThrows(IllegalArgumentException.class, () -> new NativeExecutionTicket(secondRuntime,
                21L, m_execution_identity));
        assertThrows(IllegalArgumentException.class,
                () -> new NativeRenderingRuntime(0L));
        firstRuntime.close();
        assertThrows(IllegalStateException.class,
                () -> new NativeExecutionTicket(firstRuntime, 21L, m_execution_identity));
        ticket.close();
        secondRuntime.close();
    }

    @Test
    void dependencyRequiresDistinctBatchesAndTicket() {
        NativeRenderingRuntime runtime = new NativeRenderingRuntime(1L);
        NativeExecutionTicket ticket = runtime.issueTicket(m_execution_identity, 31L);
        ExecutionDependency dependency = new ExecutionDependency(ticket, 2L, 3L);

        assertEquals(ticket, dependency.getPredecessorTicket());
        assertEquals(2L, dependency.getPredecessorSubmissionBatchIdentifier());
        assertEquals(3L, dependency.getDependentSubmissionBatchIdentifier());
        assertThrows(IllegalArgumentException.class,
                () -> new ExecutionDependency(ticket, 0L, 3L));
        assertThrows(IllegalArgumentException.class,
                () -> new ExecutionDependency(ticket, 2L, 2L));
        assertThrows(NullPointerException.class,
                () -> new ExecutionDependency(null, 2L, 3L));
        ticket.close();
        runtime.close();
    }
}
