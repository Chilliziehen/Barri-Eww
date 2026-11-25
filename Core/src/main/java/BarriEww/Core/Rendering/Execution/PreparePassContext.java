package BarriEww.Core.Rendering.Execution;

import BarriEww.Core.Rendering.Extensions.PreparedDrawerConfiguration;
import BarriEww.Core.Rendering.Foundation.CancellationToken;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Graph.RenderingDescriptionEditor;
import BarriEww.Core.Rendering.Resources.ResourceRequestBuilder;
import BarriEww.Core.Rendering.Scene.SceneSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Borrowed for the duration of one prepare call; never retained across
 * executions.
 * Everything a helper's Prepare may touch: the pass editor it must fill, the resource request
 * builder it may extend, the frozen scene, the cancellation token and a place to publish the drawer
 * configurations the later buildTasks call needs. It exposes no registry, no "latest" lookup and no
 * submission interface.
 */
public final class PreparePassContext {
    private final ExecutionIdentity m_execution_identity;
    private final RenderingLimits m_rendering_limits;
    private final long m_pass_identifier;
    private final RenderingDescriptionEditor m_editor;
    private final ResourceRequestBuilder m_request_builder;
    private final SceneSnapshot m_scene_snapshot;
    private final CancellationToken m_cancellation_token;
    private final List<PreparedDrawerConfiguration> m_drawer_configurations = new ArrayList<>();

    /**
     * @param ExecutionIdentity executionIdentity Execution being prepared
     * @param RenderingLimits renderingLimits Budgets of that execution
     * @param long passIdentifier Pass being prepared
     * @param RenderingDescriptionEditor editor Editor of that pass
     * @param ResourceRequestBuilder requestBuilder Builder that collects requirements
     * @param SceneSnapshot sceneSnapshot Frozen scene of the execution
     * @param CancellationToken cancellationToken Token of the execution
     * @throws IllegalArgumentException When the identities differ or the editor is missing
     */
    public PreparePassContext(ExecutionIdentity executionIdentity, RenderingLimits renderingLimits,
                              long passIdentifier, RenderingDescriptionEditor editor,
                              ResourceRequestBuilder requestBuilder, SceneSnapshot sceneSnapshot,
                              CancellationToken cancellationToken) {
        m_execution_identity = Objects.requireNonNull(executionIdentity, "executionIdentity");
        m_rendering_limits = Objects.requireNonNull(renderingLimits, "renderingLimits");
        if (passIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "passIdentifier must be positive: " + passIdentifier);
        }
        m_pass_identifier = passIdentifier;
        m_editor = Objects.requireNonNull(editor, "editor");
        m_request_builder = Objects.requireNonNull(requestBuilder, "requestBuilder");
        m_scene_snapshot = Objects.requireNonNull(sceneSnapshot, "sceneSnapshot");
        m_cancellation_token = Objects.requireNonNull(cancellationToken, "cancellationToken");
        if (!sceneSnapshot.getExecutionIdentity().equals(executionIdentity)) {
            throw new IllegalArgumentException("Scene snapshot belongs to another execution");
        }
    }

    /**
     * @param PreparedDrawerConfiguration configuration Configuration of this pass
     * @throws IllegalStateException When the configuration was already published
     */
    public void addDrawerConfiguration(PreparedDrawerConfiguration configuration) {
        Objects.requireNonNull(configuration, "configuration");
        configuration.validateImmutableSnapshot();
        if (m_drawer_configurations.contains(configuration)) {
            throw new IllegalStateException("drawer configuration was already published");
        }
        m_drawer_configurations.add(configuration);
    }

    /**
     * @return List<PreparedDrawerConfiguration> Published configurations in publish order
     */
    public List<PreparedDrawerConfiguration> getDrawerConfigurations() {
        return List.copyOf(m_drawer_configurations);
    }

    /**
     * @return ExecutionIdentity Execution being prepared
     */
    public ExecutionIdentity getExecutionIdentity() {
        return m_execution_identity;
    }

    /**
     * @return RenderingLimits Budgets of that execution
     */
    public RenderingLimits getRenderingLimits() {
        return m_rendering_limits;
    }

    /**
     * @return long Pass being prepared
     */
    public long getPassIdentifier() {
        return m_pass_identifier;
    }

    /**
     * @return RenderingDescriptionEditor Editor of that pass
     */
    public RenderingDescriptionEditor getEditor() {
        return m_editor;
    }

    /**
     * @return ResourceRequestBuilder Builder that collects requirements
     */
    public ResourceRequestBuilder getRequestBuilder() {
        return m_request_builder;
    }

    /**
     * @return SceneSnapshot Frozen scene of the execution
     */
    public SceneSnapshot getSceneSnapshot() {
        return m_scene_snapshot;
    }

    /**
     * @return CancellationToken Token of the execution
     */
    public CancellationToken getCancellationToken() {
        return m_cancellation_token;
    }
}
