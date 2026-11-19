package BarriEww.Core.Rendering.Execution;

import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Graph.PlannedResourceUse;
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
    private final long m_frame_table_identifier;
    private final List<RenderTask> m_tasks;
    private final List<SubmissionBatchDescription> m_submission_batches;
    private final List<PlannedResourceUse> m_resource_uses;
    private final List<ExecutionDependency> m_execution_dependencies;
    private final List<MemorySegment> m_command_streams;
    private final long m_encoded_byte_count;
    private final Arena m_command_arena;
    private boolean m_is_closed;

    /**
     * @param ExecutionIdentity executionIdentity Execution the batch belongs to
     * @param long frameTableIdentifier Native frame table the tasks resolve against; positive
     * @param List<RenderTask> tasks Tasks in stable order
     * @param List<SubmissionBatchDescription> submissionBatches Submission batches
     * @param List<PlannedResourceUse> resourceUses Normalized uses the tasks index into
     * @param List<ExecutionDependency> executionDependencies Planned cross-execution dependencies
     * @param List<MemorySegment> commandStreams Read-only command streams
     * @param long encodedByteCount Total command bytes; non-negative
     * @param Arena commandArena Arena that owns the command streams
     * @throws IllegalArgumentException When the table identifier is not positive or a list is null
     */
    public RenderTaskBatch(ExecutionIdentity executionIdentity, long frameTableIdentifier,
                           List<RenderTask> tasks,
                           List<SubmissionBatchDescription> submissionBatches,
                           List<PlannedResourceUse> resourceUses,
                           List<ExecutionDependency> executionDependencies,
                           List<MemorySegment> commandStreams, long encodedByteCount,
                           Arena commandArena) {
        if (frameTableIdentifier <= 0L || encodedByteCount < 0L) {
            throw new IllegalArgumentException(
                    "Frame table identity must be positive and byte count non-negative");
        }
        m_execution_identity = Objects.requireNonNull(executionIdentity, "executionIdentity");
        m_frame_table_identifier = frameTableIdentifier;
        m_tasks = List.copyOf(Objects.requireNonNull(tasks, "tasks"));
        m_submission_batches = List.copyOf(
                Objects.requireNonNull(submissionBatches, "submissionBatches"));
        m_resource_uses = List.copyOf(Objects.requireNonNull(resourceUses, "resourceUses"));
        m_execution_dependencies = List.copyOf(
                Objects.requireNonNull(executionDependencies, "executionDependencies"));
        m_command_streams = List.copyOf(Objects.requireNonNull(commandStreams, "commandStreams"));
        m_encoded_byte_count = encodedByteCount;
        m_command_arena = Objects.requireNonNull(commandArena, "commandArena");
    }

    /**
     * @return long Native frame table the tasks resolve against
     */
    public long getFrameTableIdentifier() {
        return m_frame_table_identifier;
    }

    /**
     * @return List<PlannedResourceUse> Immutable normalized uses
     */
    public List<PlannedResourceUse> getResourceUses() {
        return m_resource_uses;
    }

    /**
     * @return List<ExecutionDependency> Immutable cross-execution dependencies
     */
    public List<ExecutionDependency> getExecutionDependencies() {
        return m_execution_dependencies;
    }

    /**
     * @return long Total command bytes
     */
    public long getEncodedByteCount() {
        return m_encoded_byte_count;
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
     * @throws IllegalStateException When the batch was already closed
     */
    public List<MemorySegment> getCommandStreams() {
        if (m_is_closed) {
            throw new IllegalStateException("Command streams are no longer accessible");
        }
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
