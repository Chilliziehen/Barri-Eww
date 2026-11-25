package BarriEww.Core.Rendering.Execution;

import BarriEww.Core.Rendering.Foundation.CancellationToken;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Graph.PlannedPass;
import BarriEww.Core.Rendering.Resources.FrameResourceView;
import BarriEww.Core.Rendering.Scene.SceneSnapshot;
import java.util.Objects;

/**
 * @note ThreadSafety: Borrowed context for one task-building call; never retained across executions.
 * Everything task building may read: the plan, the pass, the frame resource view, the frozen scene and
 * the cancellation token. It exposes no registry, no "latest" lookup and no submission interface.
 */
public final class ResolvedPassContext {
    private final ExecutionIdentity m_execution_identity;
    private final FramePlan m_frame_plan;
    private final PlannedPass m_planned_pass;
    private final FrameResourceView m_frame_resource_view;
    private final SceneSnapshot m_scene_snapshot;
    private final CancellationToken m_cancellation_token;

    /**
     * @param ExecutionIdentity executionIdentity Execution being built
     * @param FramePlan framePlan Plan the pass belongs to
     * @param PlannedPass plannedPass Planned pass of this execution
     * @param FrameResourceView frameResourceView Resolved resources of this execution
     * @param SceneSnapshot sceneSnapshot Frozen scene of this execution
     * @param CancellationToken cancellationToken Token of this execution
     * @throws IllegalArgumentException When the identities differ or the view is closed
     */
    public ResolvedPassContext(ExecutionIdentity executionIdentity, FramePlan framePlan,
                               PlannedPass plannedPass, FrameResourceView frameResourceView,
                               SceneSnapshot sceneSnapshot,
                               CancellationToken cancellationToken) {
        Objects.requireNonNull(executionIdentity, "executionIdentity");
        Objects.requireNonNull(framePlan, "framePlan");
        Objects.requireNonNull(plannedPass, "plannedPass");
        Objects.requireNonNull(frameResourceView, "frameResourceView");
        Objects.requireNonNull(sceneSnapshot, "sceneSnapshot");
        Objects.requireNonNull(cancellationToken, "cancellationToken");
        if (!frameResourceView.getExecutionIdentity().equals(executionIdentity)) {
            throw new IllegalArgumentException(
                    "Frame resource view belongs to another execution");
        }
        if (!sceneSnapshot.getExecutionIdentity().equals(executionIdentity)) {
            throw new IllegalArgumentException("Scene snapshot belongs to another execution");
        }
        if (frameResourceView.isClosed()) {
            throw new IllegalArgumentException("Frame resource view is already closed");
        }
        m_execution_identity = executionIdentity;
        m_frame_plan = framePlan;
        m_planned_pass = plannedPass;
        m_frame_resource_view = frameResourceView;
        m_scene_snapshot = sceneSnapshot;
        m_cancellation_token = cancellationToken;
    }

    /**
     * @return ExecutionIdentity Execution being built
     */
    public ExecutionIdentity getExecutionIdentity() {
        return m_execution_identity;
    }

    /**
     * @return FramePlan Plan the pass belongs to
     */
    public FramePlan getFramePlan() {
        return m_frame_plan;
    }

    /**
     * @return PlannedPass Planned pass of this execution
     */
    public PlannedPass getPlannedPass() {
        return m_planned_pass;
    }

    /**
     * @return FrameResourceView Resolved resources of this execution
     */
    public FrameResourceView getFrameResourceView() {
        return m_frame_resource_view;
    }

    /**
     * @return SceneSnapshot Frozen scene of this execution
     */
    public SceneSnapshot getSceneSnapshot() {
        return m_scene_snapshot;
    }

    /**
     * @return CancellationToken Token of this execution
     */
    public CancellationToken getCancellationToken() {
        return m_cancellation_token;
    }
}
