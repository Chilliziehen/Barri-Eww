package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Extensions.PreparedDrawerConfiguration;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share with task building.
 * One prepared pass of one execution: its declared description, material selections, drawer
 * configurations, dynamic outputs and every frozen rendering scope. It owns no GPU lease.
 */
public final class PreparedPass {
    private final long m_pass_identifier;
    private final long m_transaction_identifier;
    private final boolean m_is_enabled;
    private final RenderingDescription m_rendering_description;
    private final MaterialSelectionSnapshot m_material_selection_snapshot;
    private final List<PreparedDrawerConfiguration> m_drawer_configurations;
    private final long m_estimated_task_count;
    private final List<GraphOutputDeclaration> m_output_declarations;
    private final List<PreparedRenderingScope> m_rendering_scopes;

    PreparedPass(long passIdentifier, long transactionIdentifier, boolean isEnabled,
                 RenderingDescription renderingDescription,
                 MaterialSelectionSnapshot materialSelectionSnapshot,
                 List<PreparedDrawerConfiguration> drawerConfigurations,
                 long estimatedTaskCount, List<GraphOutputDeclaration> outputDeclarations,
                 List<PreparedRenderingScope> renderingScopes) {
        if (passIdentifier <= 0L || transactionIdentifier <= 0L) {
            throw new IllegalArgumentException("Pass and transaction identities must be positive");
        }
        if (estimatedTaskCount < 0L) {
            throw new IllegalArgumentException(
                    "estimatedTaskCount must not be negative: " + estimatedTaskCount);
        }
        m_pass_identifier = passIdentifier;
        m_transaction_identifier = transactionIdentifier;
        m_is_enabled = isEnabled;
        m_rendering_description = Objects.requireNonNull(renderingDescription,
                "renderingDescription");
        m_material_selection_snapshot = Objects.requireNonNull(materialSelectionSnapshot,
                "materialSelectionSnapshot");
        m_drawer_configurations = List.copyOf(
                Objects.requireNonNull(drawerConfigurations, "drawerConfigurations"));
        m_estimated_task_count = estimatedTaskCount;
        m_output_declarations = List.copyOf(
                Objects.requireNonNull(outputDeclarations, "outputDeclarations"));
        m_rendering_scopes = List.copyOf(
                Objects.requireNonNull(renderingScopes, "renderingScopes"));
    }

    /**
     * @return long Stable pass identity
     */
    public long getPassIdentifier() {
        return m_pass_identifier;
    }

    /**
     * @return long Coordination transaction that prepared this pass
     */
    public long getTransactionIdentifier() {
        return m_transaction_identifier;
    }

    /**
     * @return boolean Whether the pass generates tasks
     */
    public boolean isEnabled() {
        return m_is_enabled;
    }

    /**
     * @return RenderingDescription Frozen declared description
     */
    public RenderingDescription getRenderingDescription() {
        return m_rendering_description;
    }

    /**
     * @return MaterialSelectionSnapshot Immutable material selections of this pass
     */
    public MaterialSelectionSnapshot getMaterialSelectionSnapshot() {
        return m_material_selection_snapshot;
    }

    /**
     * @return List<PreparedDrawerConfiguration> Immutable drawer configurations
     */
    public List<PreparedDrawerConfiguration> getDrawerConfigurations() {
        return m_drawer_configurations;
    }

    /**
     * @return long Estimated task count; not a hard upper bound
     */
    public long getEstimatedTaskCount() {
        return m_estimated_task_count;
    }

    /**
     * @return List<GraphOutputDeclaration> Dynamic outputs declared by this pass
     */
    public List<GraphOutputDeclaration> getOutputDeclarations() {
        return m_output_declarations;
    }

    /**
     * @return List<PreparedRenderingScope> Every frozen rendering scope of this pass
     */
    public List<PreparedRenderingScope> getRenderingScopes() {
        return m_rendering_scopes;
    }

    /**
     * @return ExecutionIdentity Identity of the material selection snapshot
     */
    public ExecutionIdentity getExecutionIdentity() {
        return m_material_selection_snapshot.getExecutionIdentity();
    }
}
