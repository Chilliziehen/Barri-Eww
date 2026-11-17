package BarriEww.Core.Rendering.Execution;

import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable after publication; the arena is owned by this batch once building
 * finishes and must be closed by the frame owner.
 * Complete immutable task batch of one execution, together with the command bytes it references and
 * the arena that owns those bytes.
 */
public final class RenderTaskBatch implements AutoCloseable {
    private final ExecutionIdentity m_execution_identity;
    private final List<RenderTask> m_tasks;
    private final List<SubmissionBatchDescription> m_submission_batches;
    private final List<MemorySegment> m_command_streams;
    private final Arena m_command_arena;
    private boolean m_is_closed;

    /**
     * @param ExecutionIdentity executionIdentity Execution the batch belongs to
     * @param List<RenderTask> tasks Tasks in stable order
     * @param List<SubmissionBatchDescription> submissionBatches Submission batches
     * @param List<MemorySegment> commandStreams Read-only command streams
     * @param Arena commandArena Arena that owns the command streams
     * @throws IllegalArgumentException When a list is null
     */
    public RenderTaskBatch(ExecutionIdentity executionIdentity, List<RenderTask> tasks,
                           List<SubmissionBatchDescription> submissionBatches,
                           List<MemorySegment> commandStreams, Arena commandArena) {
        m_execution_identity = Objects.requireNonNull(executionIdentity, "executionIdentity");
        m_tasks = List.copyOf(Objects.requireNonNull(tasks, "tasks"));
        m_submission_batches = List.copyOf(
                Objects.requireNonNull(submissionBatches, "submissionBatches"));
        m_command_streams = List.copyOf(Objects.requireNonNull(commandStreams, "commandStreams"));
        m_command_arena = Objects.requireNonNull(commandArena, "commandArena");
    }

    /**
     * @return ExecutionIdentity Execution the batch belongs to
     */
    public ExecutionIdentity getExecutionIdentity() {
        return m_execution_identity;
    }

    /**
     * @return List<RenderTask> Immutable tasks
     */
    public List<RenderTask> getTasks() {
        return m_tasks;
    }

    /**
     * @return List<SubmissionBatchDescription> Immutable submission batches
     */
    public List<SubmissionBatchDescription> getSubmissionBatches() {
        return m_submission_batches;
    }

    /**
     * @return List<MemorySegment> Immutable read-only command streams
     */
    public List<MemorySegment> getCommandStreams() {
        return m_command_streams;
    }

    /**
     * @return boolean Whether the owning arena was already closed
     */
    public boolean isClosed() {
        return m_is_closed;
    }

    /**
     * @note ThreadSafety: Idempotent on the frame owner thread.
     * Closes the arena that owns the command bytes. Native copies keep their own lifetime.
     */
    @Override
    public void close() {
        if (m_is_closed) {
            return;
        }
        m_is_closed = true;
        m_command_arena.close();
    }
}
