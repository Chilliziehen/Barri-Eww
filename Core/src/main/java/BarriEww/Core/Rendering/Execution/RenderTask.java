package BarriEww.Core.Rendering.Execution;

import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value published to task building and copied into Native requests.
 * One recorded unit of work. It references upload plans and resource uses by identity and never
 * owns GPU objects.
 */
public final class RenderTask {
    private final long m_task_identifier;
    private final long m_pass_identifier;
    private final long m_submission_batch_identifier;
    private final RenderTaskKind m_task_kind;
    private final long m_execution_order_key;
    private final long m_rendering_scope_identifier;
    private final int m_command_stream_index;
    private final List<Long> m_upload_identifiers;
    private final List<Integer> m_resource_use_indices;
    private final List<Long> m_recording_dependency_identifiers;

    /**
     * @param long taskIdentifier Task identity unique inside its batch; positive
     * @param long passIdentifier Live pass that owns the task; positive
     * @param long submissionBatchIdentifier Batch the task belongs to; positive
     * @param RenderTaskKind taskKind Category of the task
     * @param long executionOrderKey Stable draw order chosen by the drawer; non-negative
     * @param long renderingScopeIdentifier Rendering scope; positive for graphics, zero otherwise
     * @param int commandStreamIndex Immutable command stream index, or -1 for upload tasks
     * @param List<Long> uploadIdentifiers Upload identities; non-empty for upload tasks only
     * @param List<Integer> resourceUseIndices Indices into the batch resource uses
     * @param List<Long> recordingDependencyIdentifiers Preceding recording tasks
     * @throws IllegalArgumentException When a field or combination is invalid
     */
    public RenderTask(long taskIdentifier, long passIdentifier,
                      long submissionBatchIdentifier, RenderTaskKind taskKind,
                      long executionOrderKey, long renderingScopeIdentifier,
                      int commandStreamIndex, List<Long> uploadIdentifiers,
                      List<Integer> resourceUseIndices,
                      List<Long> recordingDependencyIdentifiers) {
        if (taskIdentifier <= 0L || passIdentifier <= 0L || submissionBatchIdentifier <= 0L) {
            throw new IllegalArgumentException("Task, pass and batch identities must be positive");
        }
        if (executionOrderKey < 0L) {
            throw new IllegalArgumentException(
                    "executionOrderKey must not be negative: " + executionOrderKey);
        }
        Objects.requireNonNull(taskKind, "taskKind");
        List<Long> copiedUploadIdentifiers = List.copyOf(
                Objects.requireNonNull(uploadIdentifiers, "uploadIdentifiers"));
        if (taskKind == RenderTaskKind.UPLOAD) {
            if (commandStreamIndex != -1) {
                throw new IllegalArgumentException("Upload tasks have no command stream");
            }
            if (copiedUploadIdentifiers.isEmpty()) {
                throw new IllegalArgumentException("Upload tasks need upload identities");
            }
            if (copiedUploadIdentifiers.size()
                    != copiedUploadIdentifiers.stream().distinct().count()) {
                throw new IllegalArgumentException("Upload identities must be unique");
            }
        } else {
            if (commandStreamIndex < 0) {
                throw new IllegalArgumentException(
                        "Non-upload tasks reference a command stream");
            }
            if (!copiedUploadIdentifiers.isEmpty()) {
                throw new IllegalArgumentException(
                        "Only upload tasks carry upload identities");
            }
        }
        if (taskKind == RenderTaskKind.GRAPHICS && renderingScopeIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "Graphics tasks need a positive rendering scope");
        }
        List<Integer> copiedResourceUseIndices = List.copyOf(
                Objects.requireNonNull(resourceUseIndices, "resourceUseIndices"));
        for (int resourceUseIndex : copiedResourceUseIndices) {
            if (resourceUseIndex < 0) {
                throw new IllegalArgumentException(
                        "Resource use indices must not be negative");
            }
        }
        List<Long> copiedDependencyIdentifiers = List.copyOf(
                Objects.requireNonNull(recordingDependencyIdentifiers,
                        "recordingDependencyIdentifiers"));
        if (copiedDependencyIdentifiers.contains(taskIdentifier)) {
            throw new IllegalArgumentException("A task cannot depend on itself");
        }
        m_task_identifier = taskIdentifier;
        m_pass_identifier = passIdentifier;
        m_submission_batch_identifier = submissionBatchIdentifier;
        m_task_kind = taskKind;
        m_execution_order_key = executionOrderKey;
        m_rendering_scope_identifier = renderingScopeIdentifier;
        m_command_stream_index = commandStreamIndex;
        m_upload_identifiers = copiedUploadIdentifiers;
        m_resource_use_indices = copiedResourceUseIndices;
        m_recording_dependency_identifiers = copiedDependencyIdentifiers;
    }

    /**
     * @return long Task identity unique inside its batch
     */
    public long getTaskIdentifier() {
        return m_task_identifier;
    }

    /**
     * @return long Live pass that owns the task
     */
    public long getPassIdentifier() {
        return m_pass_identifier;
    }

    /**
     * @return long Batch the task belongs to
     */
    public long getSubmissionBatchIdentifier() {
        return m_submission_batch_identifier;
    }

    /**
     * @return RenderTaskKind Category of the task
     */
    public RenderTaskKind getTaskKind() {
        return m_task_kind;
    }

    /**
     * @return long Stable draw order chosen by the drawer
     */
    public long getExecutionOrderKey() {
        return m_execution_order_key;
    }

    /**
     * @return long Rendering scope identity, or zero for compute and copy tasks
     */
    public long getRenderingScopeIdentifier() {
        return m_rendering_scope_identifier;
    }

    /**
     * @return int Immutable command stream index, or -1 for upload tasks
     */
    public int getCommandStreamIndex() {
        return m_command_stream_index;
    }

    /**
     * @return List<Long> Immutable upload identities
     */
    public List<Long> getUploadIdentifiers() {
        return m_upload_identifiers;
    }

    /**
     * @return List<Integer> Immutable resource use indices
     */
    public List<Integer> getResourceUseIndices() {
        return m_resource_use_indices;
    }

    /**
     * @return List<Long> Immutable recording dependency identities
     */
    public List<Long> getRecordingDependencyIdentifiers() {
        return m_recording_dependency_identifiers;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof RenderTask otherTask)) {
            return false;
        }
        return m_task_identifier == otherTask.m_task_identifier
                && m_pass_identifier == otherTask.m_pass_identifier
                && m_submission_batch_identifier == otherTask.m_submission_batch_identifier
                && m_task_kind == otherTask.m_task_kind
                && m_execution_order_key == otherTask.m_execution_order_key
                && m_rendering_scope_identifier == otherTask.m_rendering_scope_identifier
                && m_command_stream_index == otherTask.m_command_stream_index
                && m_upload_identifiers.equals(otherTask.m_upload_identifiers)
                && m_resource_use_indices.equals(otherTask.m_resource_use_indices)
                && m_recording_dependency_identifiers.equals(
                        otherTask.m_recording_dependency_identifiers);
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_task_identifier, m_pass_identifier, m_submission_batch_identifier,
                m_task_kind, m_execution_order_key, m_rendering_scope_identifier,
                m_command_stream_index, m_upload_identifiers, m_resource_use_indices,
                m_recording_dependency_identifiers);
    }

    @Override
    public String toString() {
        return "RenderTask[" + m_task_identifier + ", pass=" + m_pass_identifier + ", "
                + m_task_kind + ", order=" + m_execution_order_key + "]";
    }
}
