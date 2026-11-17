package BarriEww.Core.Rendering.Execution;

import BarriEww.Core.Rendering.Extensions.PreparedDrawerConfiguration;
import BarriEww.Core.Rendering.Foundation.CancellationToken;
import BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot;
import BarriEww.Core.Rendering.Scene.SceneSnapshot;
import java.util.Objects;

/**
 * @note ThreadSafety: Borrowed for the duration of one buildTasks call; never handed to asynchronous
 * native code.
 * Everything a drawer needs to filter, batch and encode tasks. It owns nothing and closes nothing;
 * the frame coordinator manages every lease behind it.
 */
public final class DrawerContext {
    private final PreparedDrawerConfiguration m_configuration;
    private final SceneSnapshot m_scene_snapshot;
    private final ResolvedPassContext m_resolved_pass_context;
    private final MaterialSelectionSnapshot m_material_selection_snapshot;
    private final CancellationToken m_cancellation_token;

    /**
     * @param PreparedDrawerConfiguration configuration Trusted drawer configuration
     * @param SceneSnapshot sceneSnapshot Frozen scene
     * @param ResolvedPassContext resolvedPassContext Resolved pass context
     * @param MaterialSelectionSnapshot materialSelectionSnapshot Material selections of this pass
     * @param CancellationToken cancellationToken Token of this execution
     * @throws IllegalArgumentException When the execution identities differ
     */
    public DrawerContext(PreparedDrawerConfiguration configuration, SceneSnapshot sceneSnapshot,
                         ResolvedPassContext resolvedPassContext,
                         MaterialSelectionSnapshot materialSelectionSnapshot,
                         CancellationToken cancellationToken) {
        m_configuration = Objects.requireNonNull(configuration, "configuration");
        m_scene_snapshot = Objects.requireNonNull(sceneSnapshot, "sceneSnapshot");
        m_resolved_pass_context = Objects.requireNonNull(resolvedPassContext,
                "resolvedPassContext");
        m_material_selection_snapshot = Objects.requireNonNull(materialSelectionSnapshot,
                "materialSelectionSnapshot");
        m_cancellation_token = Objects.requireNonNull(cancellationToken, "cancellationToken");
        if (!sceneSnapshot.getExecutionIdentity()
                .equals(resolvedPassContext.getExecutionIdentity())
                || !materialSelectionSnapshot.getExecutionIdentity()
                .equals(resolvedPassContext.getExecutionIdentity())) {
            throw new IllegalArgumentException(
                    "Drawer context mixes execution identities");
        }
    }

    /**
     * @return PreparedDrawerConfiguration Trusted drawer configuration
     */
    public PreparedDrawerConfiguration getConfiguration() {
        return m_configuration;
    }

    /**
     * @return SceneSnapshot Frozen scene
     */
    public SceneSnapshot getSceneSnapshot() {
        return m_scene_snapshot;
    }

    /**
     * @return ResolvedPassContext Resolved pass context
     */
    public ResolvedPassContext getResolvedPassContext() {
        return m_resolved_pass_context;
    }

    /**
     * @return MaterialSelectionSnapshot Material selections of this pass
     */
    public MaterialSelectionSnapshot getMaterialSelectionSnapshot() {
        return m_material_selection_snapshot;
    }

    /**
     * @return CancellationToken Token of this execution
     */
    public CancellationToken getCancellationToken() {
        return m_cancellation_token;
    }
}
