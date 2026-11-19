package BarriEww.Core.Rendering.Execution;

import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Graph.FrozenGraph;
import BarriEww.Core.Rendering.Graph.GraphDefinition;
import BarriEww.Core.Rendering.Graph.GraphIdentityAllocator;
import BarriEww.Core.Rendering.Graph.GraphPreparationTransaction;
import BarriEww.Core.Rendering.Resources.LogicalResourceSnapshot;
import BarriEww.Core.Rendering.Resources.ResourceRequestBuilder;
import BarriEww.Core.Rendering.Scene.SceneSnapshot;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * @note ThreadSafety: Coordination-thread only. Every stage transition is serialized here; workers
 * never call this type.
 * Owns the execution table of one runtime and drives one execution through the documented stages.
 * It allocates identities, never fabricates completion, and never submits from a worker thread.
 */
public final class FrameCoordinator implements AutoCloseable {
    private final Thread m_owner_thread;
    private final RenderingLimits m_limits;
    private final GraphIdentityAllocator m_identity_allocator;
    private final Map<Long, FrameExecution> m_executions = new LinkedHashMap<>();
    private long m_next_execution_sequence = 1L;
    private boolean m_is_closed;

    /**
     * @param RenderingLimits limits Per-execution budgets
     * @param GraphIdentityAllocator identityAllocator Engine-wide graph identity allocator
     */
    public FrameCoordinator(RenderingLimits limits, GraphIdentityAllocator identityAllocator) {
        m_owner_thread = Thread.currentThread();
        m_limits = Objects.requireNonNull(limits, "limits");
        m_identity_allocator = Objects.requireNonNull(identityAllocator, "identityAllocator");
    }

    /**
     * @param GraphDefinition definition Definition to execute
     * @param SceneSnapshot sceneSnapshot Frozen scene captured for this execution
     * @param DeviceCapabilities deviceCapabilities Capabilities captured at begin
     * @param int replanAttemptCount Consumed replan attempts
     * @return FrameExecution Fresh execution in the created stage
     * @throws RenderingOperationException When the coordinator is closed, the scene belongs to
     *         another execution or the in-flight budget is exhausted
     */
    public FrameExecution beginFrame(GraphDefinition definition, SceneSnapshot sceneSnapshot,
                                     DeviceCapabilities deviceCapabilities,
                                     int replanAttemptCount)
            throws RenderingOperationException {
        requireOwnership();
        if (m_is_closed) {
            throw failure(RenderingErrorCode.STALE_HANDLE, 0L, "beginFrame",
                    "coordinator is closed");
        }
        if (m_executions.size() >= m_limits.getMaximumInFlightExecutionCount()) {
            throw failure(RenderingErrorCode.BUDGET_EXCEEDED, 0L, "beginFrame",
                    "in-flight execution budget is exhausted");
        }
        if (m_next_execution_sequence == Long.MAX_VALUE) {
            throw failure(RenderingErrorCode.BUDGET_EXCEEDED, 0L, "beginFrame",
                    "execution sequence space is exhausted");
        }
        ExecutionIdentity executionIdentity = new ExecutionIdentity(
                definition.getGraphIdentifier(), definition.getDefinitionRevision(),
                m_next_execution_sequence, sceneSnapshot.getViewSnapshot().getViewIdentifier());
        if (!sceneSnapshot.getExecutionIdentity().equals(executionIdentity)) {
            throw failure(RenderingErrorCode.STALE_HANDLE, 0L, "beginFrame",
                    "scene snapshot was captured for another execution");
        }
        m_next_execution_sequence = m_next_execution_sequence + 1L;
        FrameExecution execution = new FrameExecution(this, executionIdentity, definition,
                sceneSnapshot, deviceCapabilities, replanAttemptCount);
        m_executions.put(executionIdentity.getExecutionSequence(), execution);
        return execution;
    }

    /**
     * @param FrameExecution execution Execution to advance
     * @param GraphPreparationTransaction preparationTransaction Preparation transaction to start
     * @throws RenderingOperationException When the execution is unknown or the stage is wrong
     */
    public void beginPreparation(FrameExecution execution,
                                 GraphPreparationTransaction preparationTransaction)
            throws RenderingOperationException {
        requireKnownExecution(execution, "beginPreparation");
        execution.beginPreparation(preparationTransaction);
    }

    /**
     * @param FrameExecution execution Execution to advance
     * @param LogicalResourceSnapshot logicalResourceSnapshot Frozen logical snapshot
     * @param FrozenGraph frozenGraph Frozen graph of that snapshot
     * @throws RenderingOperationException When the execution is unknown or the stage is wrong
     */
    public void publishFrozenGraph(FrameExecution execution,
                                   LogicalResourceSnapshot logicalResourceSnapshot,
                                   FrozenGraph frozenGraph) throws RenderingOperationException {
        requireKnownExecution(execution, "publishFrozenGraph");
        execution.publishFrozenGraph(logicalResourceSnapshot, frozenGraph);
    }

    /**
     * @param FrameExecution execution Execution to advance
     * @param FramePlan framePlan Compiled plan
     * @throws RenderingOperationException When the execution is unknown or the stage is wrong
     */
    public void publishFramePlan(FrameExecution execution, FramePlan framePlan)
            throws RenderingOperationException {
        requireKnownExecution(execution, "publishFramePlan");
        execution.beginPlanning();
        execution.publishFramePlan(framePlan);
    }

    /**
     * @param FrameExecution execution Execution to advance
     * @param ResourceRequestBuilder resourceRequestBuilder Request closure of this execution
     * @throws RenderingOperationException When the execution is unknown or the stage is wrong
     */
    public void beginResourceResolution(FrameExecution execution,
                                        ResourceRequestBuilder resourceRequestBuilder)
            throws RenderingOperationException {
        requireKnownExecution(execution, "beginResourceResolution");
        execution.beginResourceResolution(resourceRequestBuilder);
    }

    /**
     * @param FrameExecution execution Execution to advance
     * @param RenderTaskBuilder taskBuilder Task builder of this execution
     * @throws RenderingOperationException When the execution is unknown or the stage is wrong
     */
    public void beginTaskBuilding(FrameExecution execution, RenderTaskBuilder taskBuilder)
            throws RenderingOperationException {
        requireKnownExecution(execution, "beginTaskBuilding");
        execution.beginTaskBuilding(taskBuilder);
    }

    /**
     * @param FrameExecution execution Execution to advance
     * @param RenderTaskBatch taskBatch Published task batch
     * @throws RenderingOperationException When the execution is unknown or the stage is wrong
     */
    public void publishTaskBatch(FrameExecution execution, RenderTaskBatch taskBatch)
            throws RenderingOperationException {
        requireKnownExecution(execution, "publishTaskBatch");
        execution.publishTaskBatch(taskBatch);
    }

    /**
     * @param FrameExecution execution Execution whose recording finished
     * @throws RenderingOperationException When the execution is unknown or the stage is wrong
     */
    public void markReadyToSubmit(FrameExecution execution) throws RenderingOperationException {
        requireKnownExecution(execution, "markReadyToSubmit");
        execution.markReadyToSubmit();
    }

    /**
     * @param FrameExecution execution Execution accepted by the host submission gate
     * @throws RenderingOperationException When the execution is unknown or the stage is wrong
     */
    public void markSubmitted(FrameExecution execution) throws RenderingOperationException {
        requireKnownExecution(execution, "markSubmitted");
        execution.markSubmitted();
    }

    /**
     * @param FrameExecution execution Execution whose receipts proved completion
     * @throws RenderingOperationException When the execution is unknown or the stage is wrong
     */
    public void markCompleted(FrameExecution execution) throws RenderingOperationException {
        requireKnownExecution(execution, "markCompleted");
        execution.markCompleted();
    }

    /**
     * @param FrameExecution execution Execution to cancel before submission
     * @throws RenderingOperationException When the execution is unknown or already terminal
     */
    public void requestCancellation(FrameExecution execution) throws RenderingOperationException {
        requireKnownExecution(execution, "requestCancellation");
        execution.markCancelledBeforeSubmit(new RenderingFailure(RenderingErrorCode.CANCELLED,
                execution.getExecutionIdentity(), 0L, null, "requestCancellation",
                "cancelled before submission", null));
    }

    /**
     * @param FrameExecution execution Execution that failed
     * @param RenderingFailure failure Structured failure
     * @throws RenderingOperationException When the execution is unknown or already terminal
     */
    public void markFailed(FrameExecution execution, RenderingFailure failure)
            throws RenderingOperationException {
        requireKnownExecution(execution, "markFailed");
        execution.markFailed(failure);
    }

    /**
     * @param FrameExecution execution Execution whose device was lost
     * @param RenderingFailure failure Structured device-loss failure
     */
    public void markDeviceLost(FrameExecution execution, RenderingFailure failure) {
        requireOwnership();
        execution.markDeviceIsolated(failure);
    }

    /**
     * @param FrameExecution execution Terminal execution to retire
     * @throws RenderingOperationException When the execution is unknown or still active
     */
    public void retire(FrameExecution execution) throws RenderingOperationException {
        requireKnownExecution(execution, "retire");
        execution.retire();
        m_executions.remove(execution.getExecutionIdentity().getExecutionSequence());
    }

    /**
     * @param FrameExecution execution Execution to query
     * @return FrameAdvanceStatus Non-blocking status derived from the current stage
     */
    public FrameAdvanceStatus getAdvanceStatus(FrameExecution execution) {
        requireOwnership();
        FrameStage stage = execution.getStage();
        if (stage == FrameStage.COMPLETED || stage == FrameStage.RETIRED) {
            return FrameAdvanceStatus.COMPLETE;
        }
        if (stage == FrameStage.CANCELLING_BEFORE_SUBMIT) {
            return FrameAdvanceStatus.CANCELLED;
        }
        if (stage == FrameStage.DEVICE_ISOLATED) {
            return FrameAdvanceStatus.DEVICE_LOST;
        }
        if (stage == FrameStage.FAILED_AFTER_SUBMIT) {
            return FrameAdvanceStatus.FAILED;
        }
        if (stage == FrameStage.CREATED || stage == FrameStage.PREPARING) {
            return FrameAdvanceStatus.WAITING;
        }
        return FrameAdvanceStatus.PROGRESSED;
    }

    /**
     * @param long executionSequence Execution sequence to resolve
     * @return FrameExecution Execution of that sequence
     * @throws IllegalArgumentException When no live execution uses that sequence
     */
    public FrameExecution getExecution(long executionSequence) {
        FrameExecution execution = m_executions.get(executionSequence);
        if (execution == null) {
            throw new IllegalArgumentException("No live execution " + executionSequence);
        }
        return execution;
    }

    /**
     * @return int Number of live executions
     */
    public int getLiveExecutionCount() {
        return m_executions.size();
    }

    /**
     * @return boolean Whether the coordinator refuses new executions
     */
    public boolean isClosed() {
        return m_is_closed;
    }

    /**
     * @note ThreadSafety: Idempotent on the coordination thread.
     * Refuses new executions. Live executions must still be retired by the caller; the coordinator
     * never destroys native work.
     */
    @Override
    public void close() {
        requireOwnership();
        if (m_is_closed) {
            return;
        }
        m_is_closed = true;
    }

    private void requireKnownExecution(FrameExecution execution, String operationName)
            throws RenderingOperationException {
        requireOwnership();
        Objects.requireNonNull(execution, "execution");
        if (m_executions.get(execution.getExecutionIdentity().getExecutionSequence())
                != execution) {
            throw failure(RenderingErrorCode.STALE_HANDLE,
                    execution.getExecutionIdentity().getExecutionSequence(), operationName,
                    "execution is not managed by this coordinator");
        }
    }

    private void requireOwnership() {
        if (Thread.currentThread() != m_owner_thread) {
            throw new IllegalStateException(
                    "Frame coordination must run on the coordination thread");
        }
    }

    private RenderingOperationException failure(RenderingErrorCode errorCode,
                                                long executionSequence, String operationName,
                                                String detail) {
        ExecutionIdentity executionIdentity = new ExecutionIdentity(1L, 1L,
                Math.max(1L, executionSequence), 0L);
        return new RenderingOperationException(new RenderingFailure(errorCode,
                executionIdentity, 0L, null, operationName, detail, null));
    }
}
