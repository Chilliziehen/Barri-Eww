package BarriEww.Core.Rendering.Execution;

import BarriEww.Core.Rendering.Foundation.CancellationToken;
import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Graph.FrozenGraph;
import BarriEww.Core.Rendering.Graph.GraphDefinition;
import BarriEww.Core.Rendering.Graph.GraphPreparationTransaction;
import BarriEww.Core.Rendering.Graph.PreparedPass;
import BarriEww.Core.Rendering.Resources.LogicalResourceSnapshot;
import BarriEww.Core.Rendering.Resources.ResourceRequestBuilder;
import BarriEww.Core.Rendering.Scene.SceneSnapshot;
import java.util.Objects;
import java.util.Optional;

/**
 * @note ThreadSafety: Coordination-thread only. Stage transitions are package-private and validated;
 * callers observe identity, stage and failure only.
 * One execution of one graph: its frozen scene, preparation state and published plan. It never
 * reports GPU completion itself; only native receipts and progress do.
 */
public final class FrameExecution {
    private final Object m_owner;
    private final ExecutionIdentity m_execution_identity;
    private final GraphDefinition m_graph_definition;
    private final SceneSnapshot m_scene_snapshot;
    private final DeviceCapabilities m_device_capabilities;
    private final CancellationToken m_cancellation_token = new CancellationToken();
    private final int m_replan_attempt_count;
    private FrameStage m_stage = FrameStage.CREATED;
    private GraphPreparationTransaction m_preparation_transaction;
    private LogicalResourceSnapshot m_logical_resource_snapshot;
    private FrozenGraph m_frozen_graph;
    private FramePlan m_frame_plan;
    private ResourceRequestBuilder m_resource_request_builder;
    private RenderTaskBuilder m_task_builder;
    private RenderTaskBatch m_task_batch;
    private RenderingFailure m_failure;
    private boolean m_has_confirmed_baseline;

    FrameExecution(Object owner, ExecutionIdentity executionIdentity,
                   GraphDefinition graphDefinition, SceneSnapshot sceneSnapshot,
                   DeviceCapabilities deviceCapabilities, int replanAttemptCount) {
        m_owner = Objects.requireNonNull(owner, "owner");
        m_execution_identity = Objects.requireNonNull(executionIdentity, "executionIdentity");
        m_graph_definition = Objects.requireNonNull(graphDefinition, "graphDefinition");
        m_scene_snapshot = Objects.requireNonNull(sceneSnapshot, "sceneSnapshot");
        m_device_capabilities = Objects.requireNonNull(deviceCapabilities, "deviceCapabilities");
        if (replanAttemptCount < 0) {
            throw new IllegalArgumentException(
                    "replanAttemptCount must not be negative: " + replanAttemptCount);
        }
        if (executionIdentity.getGraphIdentifier() != graphDefinition.getGraphIdentifier()
                || executionIdentity.getDefinitionRevision()
                        != graphDefinition.getDefinitionRevision()) {
            throw new IllegalArgumentException(
                    "Execution identity does not match the definition");
        }
        if (!sceneSnapshot.getExecutionIdentity().equals(executionIdentity)) {
            throw new IllegalArgumentException("Scene snapshot belongs to another execution");
        }
        m_replan_attempt_count = replanAttemptCount;
    }

    /**
     * @return ExecutionIdentity Execution identity
     */
    public ExecutionIdentity getExecutionIdentity() {
        return m_execution_identity;
    }

    /**
     * @return FrameStage Current core work stage
     */
    public FrameStage getStage() {
        return m_stage;
    }

    /**
     * @return Optional<RenderingFailure> First failure, if any
     */
    public Optional<RenderingFailure> getFailure() {
        return Optional.ofNullable(m_failure);
    }

    /**
     * @return CancellationToken Token of this execution
     */
    public CancellationToken getCancellationToken() {
        return m_cancellation_token;
    }

    /**
     * @return int Consumed replan attempts
     */
    public int getReplanAttemptCount() {
        return m_replan_attempt_count;
    }

    /**
     * @return Optional<FramePlan> Published plan, if compilation succeeded
     */
    public Optional<FramePlan> getFramePlan() {
        return Optional.ofNullable(m_frame_plan);
    }

    /**
     * @return Optional<RenderTaskBatch> Published task batch, if building finished
     */
    public Optional<RenderTaskBatch> getTaskBatch() {
        return Optional.ofNullable(m_task_batch);
    }

    /**
     * @return SceneSnapshot Frozen scene owned by this execution
     */
    public SceneSnapshot getSceneSnapshot() {
        return m_scene_snapshot;
    }

    /**
     * @return GraphDefinition Borrowed definition
     */
    public GraphDefinition getGraphDefinition() {
        return m_graph_definition;
    }

    /**
     * @return DeviceCapabilities Capabilities captured at begin
     */
    public DeviceCapabilities getDeviceCapabilities() {
        return m_device_capabilities;
    }

    /**
     * @return boolean Whether the compile-confirmed baseline was published
     */
    public boolean hasConfirmedBaseline() {
        return m_has_confirmed_baseline;
    }

    void beginPreparation(GraphPreparationTransaction preparationTransaction)
            throws RenderingOperationException {
        requireStage(FrameStage.CREATED, "beginPreparation");
        m_preparation_transaction = Objects.requireNonNull(preparationTransaction,
                "preparationTransaction");
        if (!preparationTransaction.getExecutionIdentity().equals(m_execution_identity)) {
            throw failure(RenderingErrorCode.STALE_HANDLE, "beginPreparation",
                    "preparation transaction belongs to another execution");
        }
        m_stage = FrameStage.PREPARING;
    }

    void publishFrozenGraph(LogicalResourceSnapshot logicalResourceSnapshot,
                            FrozenGraph frozenGraph) throws RenderingOperationException {
        requireStage(FrameStage.PREPARING, "publishFrozenGraph");
        Objects.requireNonNull(logicalResourceSnapshot, "logicalResourceSnapshot");
        Objects.requireNonNull(frozenGraph, "frozenGraph");
        if (!frozenGraph.getExecutionIdentity().equals(m_execution_identity)) {
            throw failure(RenderingErrorCode.STALE_HANDLE, "publishFrozenGraph",
                    "frozen graph belongs to another execution");
        }
        m_logical_resource_snapshot = logicalResourceSnapshot;
        m_frozen_graph = frozenGraph;
        m_stage = FrameStage.FROZEN;
    }

    void beginPlanning() throws RenderingOperationException {
        requireStage(FrameStage.FROZEN, "beginPlanning");
        if (m_frozen_graph == null) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "beginPlanning",
                    "no frozen graph was published");
        }
        m_stage = FrameStage.PLANNED;
    }

    void publishFramePlan(FramePlan framePlan) throws RenderingOperationException {
        requireStage(FrameStage.PLANNED, "publishFramePlan");
        Objects.requireNonNull(framePlan, "framePlan");
        if (!framePlan.getExecutionIdentity().equals(m_execution_identity)) {
            throw failure(RenderingErrorCode.STALE_HANDLE, "publishFramePlan",
                    "frame plan belongs to another execution");
        }
        m_frame_plan = framePlan;
        m_has_confirmed_baseline = true;
        m_stage = FrameStage.PLANNED;
    }

    void beginResourceResolution(ResourceRequestBuilder resourceRequestBuilder)
            throws RenderingOperationException {
        requireStage(FrameStage.PLANNED, "beginResourceResolution");
        m_resource_request_builder = Objects.requireNonNull(resourceRequestBuilder,
                "resourceRequestBuilder");
        m_stage = FrameStage.RESOLVED;
    }

    void beginTaskBuilding(RenderTaskBuilder taskBuilder) throws RenderingOperationException {
        requireStage(FrameStage.RESOLVED, "beginTaskBuilding");
        m_task_builder = Objects.requireNonNull(taskBuilder, "taskBuilder");
        m_stage = FrameStage.BUILDING_TASKS;
    }

    void publishTaskBatch(RenderTaskBatch taskBatch) throws RenderingOperationException {
        requireStage(FrameStage.BUILDING_TASKS, "publishTaskBatch");
        Objects.requireNonNull(taskBatch, "taskBatch");
        if (!taskBatch.getExecutionIdentity().equals(m_execution_identity)) {
            throw failure(RenderingErrorCode.STALE_HANDLE, "publishTaskBatch",
                    "task batch belongs to another execution");
        }
        m_task_batch = taskBatch;
        m_stage = FrameStage.RECORDING;
    }

    void markReadyToSubmit() throws RenderingOperationException {
        requireStage(FrameStage.RECORDING, "markReadyToSubmit");
        m_stage = FrameStage.READY_TO_SUBMIT;
    }

    void markSubmitted() throws RenderingOperationException {
        requireStage(FrameStage.READY_TO_SUBMIT, "markSubmitted");
        m_stage = FrameStage.SUBMITTED;
    }

    void markCompleted() throws RenderingOperationException {
        requireStage(FrameStage.SUBMITTED, "markCompleted");
        m_stage = FrameStage.COMPLETED;
    }

    void markCancelledBeforeSubmit(RenderingFailure failure)
            throws RenderingOperationException {
        requireNonTerminal("markCancelledBeforeSubmit");
        m_failure = Objects.requireNonNull(failure, "failure");
        m_cancellation_token.requestCancellation();
        m_stage = FrameStage.CANCELLING_BEFORE_SUBMIT;
    }

    void markFailed(RenderingFailure failure) throws RenderingOperationException {
        requireNonTerminal("markFailed");
        m_failure = Objects.requireNonNull(failure, "failure");
        m_stage = FrameStage.FAILED_AFTER_SUBMIT;
    }

    void markDeviceIsolated(RenderingFailure failure) {
        m_failure = failure;
        m_stage = FrameStage.DEVICE_ISOLATED;
    }

    void retire() throws RenderingOperationException {
        if (m_stage == FrameStage.DEVICE_ISOLATED) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "retire",
                    "a device-isolated execution cannot return to the normal pool");
        }
        m_stage = FrameStage.RETIRED;
    }

    /**
     * @return boolean Whether the stage is terminal and no further transition is allowed
     */
    public boolean isTerminal() {
        return m_stage == FrameStage.COMPLETED || m_stage == FrameStage.RETIRED
                || m_stage == FrameStage.FAILED_AFTER_SUBMIT
                || m_stage == FrameStage.CANCELLING_BEFORE_SUBMIT
                || m_stage == FrameStage.DEVICE_ISOLATED;
    }

    PreparedPass findPass(long passIdentifier) {
        if (m_frame_plan == null) {
            return null;
        }
        return m_frame_plan.getPass(passIdentifier).getPreparedPass();
    }

    private void requireStage(FrameStage requiredStage, String operationName)
            throws RenderingOperationException {
        if (m_stage != requiredStage) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, operationName,
                    "stage is " + m_stage + " but " + requiredStage + " is required");
        }
    }

    private void requireNonTerminal(String operationName) throws RenderingOperationException {
        if (isTerminal()) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, operationName,
                    "execution already reached " + m_stage);
        }
    }

    private RenderingOperationException failure(RenderingErrorCode errorCode,
                                                String operationName, String detail) {
        return new RenderingOperationException(new RenderingFailure(errorCode,
                m_execution_identity, 0L, null, operationName, detail, null));
    }
}
