package BarriEww.Core.Rendering.Execution;

import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Graph.PlannedPass;
import BarriEww.Core.Rendering.Graph.PlannedResourceUse;
import BarriEww.Core.Rendering.Graph.PreparedRenderingScope;
import BarriEww.Core.Rendering.Resources.FrameResourceView;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Coordination-thread only; one builder per execution. Candidates are mutable
 * until finish publishes one immutable batch.
 * Collects tasks, submission batches and command bytes for one execution. It holds the frame
 * resource view lease until finish or close.
 */
public final class RenderTaskBuilder implements AutoCloseable {
    private final FramePlan m_frame_plan;
    private final FrameResourceView m_resource_view;
    private final RenderingLimits m_limits;
    private final Arena m_command_arena;
    private final Map<Long, MutableBatch> m_batches = new LinkedHashMap<>();
    private final List<RenderTask> m_tasks = new ArrayList<>();
    private final List<MemorySegment> m_command_streams = new ArrayList<>();
    private final List<ExecutionDependency> m_execution_dependencies = new ArrayList<>();
    private final Set<Long> m_task_identifiers = new LinkedHashSet<>();
    private final Set<Long> m_upload_identifiers = new LinkedHashSet<>();
    private long m_encoded_byte_count;
    private long m_next_task_identifier = 1L;
    private boolean m_is_finished;
    private boolean m_is_closed;

    /**
     * @param FramePlan framePlan Plan of this execution
     * @param FrameResourceView resourceView Resolved resources of this execution
     * @param RenderingLimits limits Per-execution budgets
     * @throws IllegalArgumentException When the plan and view belong to different executions, or
     *         the view is closed
     */
    public RenderTaskBuilder(FramePlan framePlan, FrameResourceView resourceView,
                             RenderingLimits limits) {
        m_frame_plan = Objects.requireNonNull(framePlan, "framePlan");
        m_resource_view = Objects.requireNonNull(resourceView, "resourceView");
        m_limits = Objects.requireNonNull(limits, "limits");
        if (!framePlan.getExecutionIdentity().equals(resourceView.getExecutionIdentity())) {
            throw new IllegalArgumentException(
                    "Frame plan and resource view belong to different executions");
        }
        if (resourceView.isClosed()) {
            throw new IllegalArgumentException("Frame resource view is already closed");
        }
        m_command_arena = Arena.ofConfined();
    }

    /**
     * @param long passIdentifier Live pass that owns the batch
     * @param int stableOrderIndex Stable batch order; non-negative
     * @param List<Long> predecessorBatchIdentifiers Explicit predecessor batches
     * @return long Fresh submission batch identity
     * @throws RenderingOperationException When the pass is not planned, an index is invalid, or a
     *         predecessor is missing
     */
    public long beginSubmissionBatch(long passIdentifier, int stableOrderIndex,
                                     List<Long> predecessorBatchIdentifiers)
            throws RenderingOperationException {
        requireOpen();
        PlannedPass plannedPass = findPlannedPass(passIdentifier);
        if (stableOrderIndex < 0) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, passIdentifier,
                    "beginSubmissionBatch", "stableOrderIndex must not be negative");
        }
        for (MutableBatch existingBatch : m_batches.values()) {
            if (existingBatch.m_stable_order_index == stableOrderIndex) {
                throw failure(RenderingErrorCode.INVALID_ARGUMENT, passIdentifier,
                        "beginSubmissionBatch",
                        "stable order index is already used: " + stableOrderIndex);
            }
        }
        for (Long predecessorBatchIdentifier : predecessorBatchIdentifiers) {
            MutableBatch predecessorBatch = m_batches.get(predecessorBatchIdentifier);
            if (predecessorBatch == null) {
                throw failure(RenderingErrorCode.INVALID_ARGUMENT, passIdentifier,
                        "beginSubmissionBatch",
                        "predecessor batch is unknown: " + predecessorBatchIdentifier);
            }
            if (predecessorBatch.m_stable_order_index >= stableOrderIndex) {
                throw failure(RenderingErrorCode.INVALID_ARGUMENT, passIdentifier,
                        "beginSubmissionBatch",
                        "predecessor batch must precede this batch in stable order");
            }
        }
        long batchIdentifier = m_batches.size() + 1L;
        m_batches.put(batchIdentifier, new MutableBatch(batchIdentifier,
                plannedPass.getPassIdentifier(), stableOrderIndex,
                List.copyOf(predecessorBatchIdentifiers)));
        return batchIdentifier;
    }

    /**
     * @param long submissionBatchIdentifier Batch that owns the task
     * @param RenderTaskKind taskKind Task category; must not be UPLOAD
     * @param long executionOrderKey Stable draw order; non-negative
     * @param long renderingScopeIdentifier Rendering scope; positive for graphics, zero otherwise
     * @param MemorySegment completedCommandStream Finished command bytes, or null for empty work
     * @param List<Integer> resourceUseIndices Indices into the plan resource uses
     * @param List<Long> recordingDependencyIdentifiers Preceding recording tasks
     * @return long Fresh task identity
     * @throws RenderingOperationException When a field or combination is invalid or a budget
     *         is exhausted
     */
    public long appendTask(long submissionBatchIdentifier, RenderTaskKind taskKind,
                           long executionOrderKey, long renderingScopeIdentifier,
                           MemorySegment completedCommandStream,
                           List<Integer> resourceUseIndices,
                           List<Long> recordingDependencyIdentifiers)
            throws RenderingOperationException {
        requireOpen();
        MutableBatch batch = requireBatch(submissionBatchIdentifier);
        if (taskKind == RenderTaskKind.UPLOAD) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, batch.m_pass_identifier,
                    "appendTask", "upload tasks use appendUploadTask");
        }
        if (m_tasks.size() >= m_limits.getMaximumTaskCount()) {
            throw failure(RenderingErrorCode.BUDGET_EXCEEDED, batch.m_pass_identifier,
                    "appendTask", "task count budget is exhausted");
        }
        int commandStreamIndex = -1;
        if (completedCommandStream != null) {
            long byteCount = completedCommandStream.byteSize();
            if (byteCount > m_limits.getMaximumCommandByteCount()) {
                throw failure(RenderingErrorCode.BUDGET_EXCEEDED, batch.m_pass_identifier,
                        "appendTask", "command stream exceeds its byte budget");
            }
            try {
                MemorySegment builderStream = m_command_arena.allocate(byteCount, 8L);
                MemorySegment.copy(completedCommandStream, 0L, builderStream, 0L, byteCount);
                m_command_streams.add(builderStream.asReadOnly());
            } catch (IllegalStateException inaccessibleStream) {
                throw failure(RenderingErrorCode.INVALID_ARGUMENT, batch.m_pass_identifier,
                        "appendTask", "command stream is not accessible on this thread");
            }
            commandStreamIndex = m_command_streams.size() - 1;
        }
        requireStableTaskOrder(batch, executionOrderKey, "appendTask");
        requireRenderingScope(batch.m_pass_identifier, taskKind, renderingScopeIdentifier,
                "appendTask");
        requireResourceUsesCovered(batch.m_pass_identifier, resourceUseIndices);
        requireRecordingDependencies(recordingDependencyIdentifiers);
        batch.m_execution_order_keys.add(executionOrderKey);
        long taskIdentifier = allocateTaskIdentifier(batch.m_pass_identifier);
        RenderTask renderTask = new RenderTask(taskIdentifier, batch.m_pass_identifier,
                submissionBatchIdentifier, taskKind, executionOrderKey,
                renderingScopeIdentifier, commandStreamIndex, List.of(),
                List.copyOf(resourceUseIndices), List.copyOf(recordingDependencyIdentifiers));
        batch.m_task_identifiers.add(taskIdentifier);
        m_tasks.add(renderTask);
        return taskIdentifier;
    }

    /**
     * @param long submissionBatchIdentifier Batch that owns the task
     * @param long executionOrderKey Stable task order; non-negative
     * @param List<Long> uploadIdentifiers Upload identities of this execution
     * @param List<Integer> resourceUseIndices Indices into the plan resource uses
     * @param List<Long> recordingDependencyIdentifiers Preceding recording tasks
     * @return long Fresh task identity
     * @throws RenderingOperationException When the identity list is empty or a budget is exhausted
     */
    public long appendUploadTask(long submissionBatchIdentifier, long executionOrderKey,
                                 List<Long> uploadIdentifiers,
                                 List<Integer> resourceUseIndices,
                                 List<Long> recordingDependencyIdentifiers)
            throws RenderingOperationException {
        requireOpen();
        MutableBatch batch = requireBatch(submissionBatchIdentifier);
        if (uploadIdentifiers.isEmpty()) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, batch.m_pass_identifier,
                    "appendUploadTask", "upload tasks need upload identities");
        }
        if (m_tasks.size() >= m_limits.getMaximumTaskCount()) {
            throw failure(RenderingErrorCode.BUDGET_EXCEEDED, batch.m_pass_identifier,
                    "appendUploadTask", "task count budget is exhausted");
        }
        requireStableTaskOrder(batch, executionOrderKey, "appendUploadTask");
        for (Long uploadIdentifier : uploadIdentifiers) {
            if (uploadIdentifier == null || uploadIdentifier <= 0L) {
                throw failure(RenderingErrorCode.INVALID_ARGUMENT, batch.m_pass_identifier,
                        "appendUploadTask", "upload identities must be positive");
            }
            if (!m_upload_identifiers.add(uploadIdentifier)) {
                throw failure(RenderingErrorCode.INVALID_ARGUMENT, batch.m_pass_identifier,
                        "appendUploadTask",
                        "upload identity is already used: " + uploadIdentifier);
            }
        }
        requireResourceUsesCovered(batch.m_pass_identifier, resourceUseIndices);
        requireRecordingDependencies(recordingDependencyIdentifiers);
        batch.m_execution_order_keys.add(executionOrderKey);
        long taskIdentifier = allocateTaskIdentifier(batch.m_pass_identifier);
        RenderTask renderTask = new RenderTask(taskIdentifier, batch.m_pass_identifier,
                submissionBatchIdentifier, RenderTaskKind.UPLOAD, executionOrderKey, 0L, -1,
                List.copyOf(uploadIdentifiers), List.copyOf(resourceUseIndices),
                List.copyOf(recordingDependencyIdentifiers));
        batch.m_task_identifiers.add(taskIdentifier);
        m_tasks.add(renderTask);
        return taskIdentifier;
    }

    /**
     * @param ExecutionDependency dependency Planned dependency on an earlier execution
     * @throws RenderingOperationException When the builder is closed, the dependent batch is
     *         unknown, or the predecessor ticket was already released
     */
    public void addExecutionDependency(ExecutionDependency dependency)
            throws RenderingOperationException {
        requireOpen();
        Objects.requireNonNull(dependency, "dependency");
        if (!m_batches.containsKey(dependency.getDependentSubmissionBatchIdentifier())) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, 0L, "addExecutionDependency",
                    "dependent batch is unknown: "
                            + dependency.getDependentSubmissionBatchIdentifier());
        }
        if (dependency.getPredecessorTicket().isReleased()) {
            throw failure(RenderingErrorCode.STALE_HANDLE, 0L, "addExecutionDependency",
                    "predecessor ticket was already released");
        }
        m_execution_dependencies.add(dependency);
    }

    /**
     * @return List<SubmissionBatchDescription> Immutable preview of the batches collected so far
     */
    public List<SubmissionBatchDescription> getSubmissionBatchDescriptions() {
        List<SubmissionBatchDescription> batchDescriptions = new ArrayList<>();
        for (MutableBatch batch : m_batches.values()) {
            batchDescriptions.add(new SubmissionBatchDescription(batch.m_batch_identifier,
                    batch.m_pass_identifier, batch.m_stable_order_index,
                    List.copyOf(batch.m_task_identifiers), batch.m_predecessor_batch_identifiers,
                    List.of(),
                    batch.m_task_identifiers.isEmpty()
                        && hasRenderingScope(batch.m_pass_identifier)));
        }
        return List.copyOf(batchDescriptions);
    }

    /**
     * @return boolean Whether the builder already published its batch
     */
    public boolean isFinished() {
        return m_is_finished;
    }

    /**
     * @return RenderTaskBatch Immutable batch that takes ownership of the command arena
     * @throws RenderingOperationException When the builder is closed, has no batch, or a batch has no
     *         task
     */
    public RenderTaskBatch finish() throws RenderingOperationException {
        requireOpen();
        for (MutableBatch batch : m_batches.values()) {
            if (batch.m_task_identifiers.isEmpty()
                && !hasRenderingScope(batch.m_pass_identifier)) {
                /* A batch may carry no task only when the pass itself owns a rendering scope: the
                   scope's clear/load contract is the work. Everything else would be an empty
                   submission claiming a pass it never executed. */
                throw failure(RenderingErrorCode.INVALID_ARGUMENT, batch.m_pass_identifier,
                        "finish", "submission batch has no task");
            }
        }
        requireCompleteUseSubset();
        m_is_finished = true;
        return new RenderTaskBatch(m_frame_plan.getExecutionIdentity(),
                m_resource_view.getTableIdentifier(), List.copyOf(m_tasks),
                getSubmissionBatchDescriptions(), m_frame_plan.getResourceUses(),
                List.copyOf(m_execution_dependencies), List.copyOf(m_command_streams),
                m_encoded_byte_count, m_command_arena);
    }

    /**
     * @note ThreadSafety: Idempotent on the coordination thread.
     * Releases the arena and the frame resource view lease when nothing was published.
     */
    @Override
    public void close() {
        if (m_is_closed) {
            return;
        }
        m_is_closed = true;
        if (!m_is_finished) {
            m_command_arena.close();
            m_resource_view.close();
        }
    }

    private PlannedPass findPlannedPass(long passIdentifier) throws RenderingOperationException {
        try {
            return m_frame_plan.getPass(passIdentifier);
        } catch (IllegalArgumentException unknownPass) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, passIdentifier,
                    "beginSubmissionBatch", "pass is not part of the frame plan");
        }
    }

    private MutableBatch requireBatch(long submissionBatchIdentifier)
            throws RenderingOperationException {
        MutableBatch batch = m_batches.get(submissionBatchIdentifier);
        if (batch == null) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, 0L, "appendTask",
                    "submission batch is unknown: " + submissionBatchIdentifier);
        }
        return batch;
    }

    private void requireResourceUsesCovered(long passIdentifier, List<Integer> resourceUseIndices)
            throws RenderingOperationException {
        int resourceUseCount = m_frame_plan.getResourceUses().size();
        Set<Integer> uniqueUseIndices = new LinkedHashSet<>();
        for (Integer resourceUseIndex : resourceUseIndices) {
            if (resourceUseIndex == null || resourceUseIndex < 0
                    || resourceUseIndex >= resourceUseCount) {
                throw failure(RenderingErrorCode.UNDECLARED_ACCESS, passIdentifier,
                        "appendTask", "resource use index is out of range: " + resourceUseIndex);
            }
            if (!uniqueUseIndices.add(resourceUseIndex)) {
                throw failure(RenderingErrorCode.INVALID_ARGUMENT, passIdentifier,
                        "appendTask", "resource use index repeats: " + resourceUseIndex);
            }
            if (m_frame_plan.getResourceUses().get(resourceUseIndex).getPassIdentifier()
                    != passIdentifier) {
                throw failure(RenderingErrorCode.UNDECLARED_ACCESS, passIdentifier,
                        "appendTask", "resource use belongs to another pass");
            }
        }
    }

    private void requireStableTaskOrder(MutableBatch batch, long executionOrderKey,
                                        String operationName)
            throws RenderingOperationException {
        if (executionOrderKey < 0L) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, batch.m_pass_identifier,
                    operationName, "executionOrderKey must not be negative");
        }
        if (batch.m_execution_order_keys.contains(executionOrderKey)) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, batch.m_pass_identifier,
                    operationName,
                    "executionOrderKey is already used inside this batch: "
                            + executionOrderKey);
        }
    }

    private void requireRenderingScope(long passIdentifier, RenderTaskKind taskKind,
                                       long renderingScopeIdentifier, String operationName)
            throws RenderingOperationException {
        if (taskKind != RenderTaskKind.GRAPHICS) {
            if (renderingScopeIdentifier != 0L) {
                throw failure(RenderingErrorCode.INVALID_ARGUMENT, passIdentifier,
                        operationName, "non-graphics tasks carry no rendering scope");
            }
            return;
        }
        if (renderingScopeIdentifier <= 0L) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, passIdentifier, operationName,
                    "graphics tasks need a positive rendering scope");
        }
        List<PreparedRenderingScope> scopes =
                m_frame_plan.getPass(passIdentifier).getPreparedPass().getRenderingScopes();
        if (scopes.isEmpty()) {
            return;
        }
        for (PreparedRenderingScope scope : scopes) {
            if (scope.getScopeIdentifier() == renderingScopeIdentifier) {
                return;
            }
        }
        throw failure(RenderingErrorCode.INVALID_ARGUMENT, passIdentifier, operationName,
                "rendering scope is not part of the prepared pass: "
                        + renderingScopeIdentifier);
    }

    private boolean hasRenderingScope(long passIdentifier) {
        for (BarriEww.Core.Rendering.Graph.PlannedPass plannedPass :
                m_frame_plan.getPasses()) {
            if (plannedPass.getPassIdentifier() == passIdentifier) {
                return !plannedPass.getPreparedPass().getRenderingScopes().isEmpty();
            }
        }
        return false;
    }

    private void requireCompleteUseSubset() throws RenderingOperationException {
        List<PlannedResourceUse> plannedUses = m_frame_plan.getResourceUses();
        if (plannedUses.isEmpty()) {
            return;
        }
        Set<Long> passesWithTasks = new LinkedHashSet<>();
        Set<Integer> referencedUseIndices = new LinkedHashSet<>();
        for (RenderTask task : m_tasks) {
            passesWithTasks.add(task.getPassIdentifier());
            referencedUseIndices.addAll(task.getResourceUseIndices());
        }
        for (int useIndex = 0; useIndex < plannedUses.size(); useIndex++) {
            PlannedResourceUse plannedUse = plannedUses.get(useIndex);
            if (passesWithTasks.contains(plannedUse.getPassIdentifier())
                    && !referencedUseIndices.contains(useIndex)) {
                throw failure(RenderingErrorCode.UNDECLARED_ACCESS,
                        plannedUse.getPassIdentifier(), "finish",
                        "planned resource use is not referenced by any task: " + useIndex);
            }
        }
    }

    private void requireRecordingDependencies(List<Long> recordingDependencyIdentifiers)
            throws RenderingOperationException {
        for (Long dependencyIdentifier : recordingDependencyIdentifiers) {
            if (dependencyIdentifier == null
                    || !m_task_identifiers.contains(dependencyIdentifier)) {
                throw failure(RenderingErrorCode.INVALID_ARGUMENT, 0L, "appendTask",
                        "recording dependency is unknown: " + dependencyIdentifier);
            }
        }
    }

    private long allocateTaskIdentifier(long passIdentifier) throws RenderingOperationException {
        if (m_next_task_identifier == Long.MAX_VALUE) {
            throw failure(RenderingErrorCode.BUDGET_EXCEEDED, passIdentifier, "appendTask",
                    "task identity space is exhausted");
        }
        long taskIdentifier = m_next_task_identifier;
        m_next_task_identifier = m_next_task_identifier + 1L;
        m_task_identifiers.add(taskIdentifier);
        return taskIdentifier;
    }

    private void requireOpen() throws RenderingOperationException {
        if (m_is_finished || m_is_closed) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, 0L, "builder",
                    "task builder is already finished or closed");
        }
    }

    private RenderingOperationException failure(RenderingErrorCode errorCode, long passIdentifier,
                                                String operationName, String detail) {
        return new RenderingOperationException(new RenderingFailure(errorCode,
                m_frame_plan.getExecutionIdentity(), passIdentifier, null, operationName, detail,
                null));
    }

    /** Mutable batch candidate; converted to an immutable description on publication. */
    private static final class MutableBatch {
        private final long m_batch_identifier;
        private final long m_pass_identifier;
        private final int m_stable_order_index;
        private final List<Long> m_predecessor_batch_identifiers;
        private final List<Long> m_task_identifiers = new ArrayList<>();
        private final Set<Long> m_execution_order_keys = new LinkedHashSet<>();

        private MutableBatch(long batchIdentifier, long passIdentifier, int stableOrderIndex,
                             List<Long> predecessorBatchIdentifiers) {
            m_batch_identifier = batchIdentifier;
            m_pass_identifier = passIdentifier;
            m_stable_order_index = stableOrderIndex;
            m_predecessor_batch_identifiers = predecessorBatchIdentifiers;
        }
    }
}
