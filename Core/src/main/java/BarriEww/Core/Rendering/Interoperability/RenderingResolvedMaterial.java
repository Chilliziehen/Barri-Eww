package BarriEww.Core.Rendering.Interoperability;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One resolved material binding plan as reported by ResolvedMaterial48. Identities are long and
 * never truncated to the binding index.
 */
public final class RenderingResolvedMaterial {
    private final long m_selection_identifier;
    private final long m_binding_plan_identifier;
    private final long m_pipeline_identifier;
    private final long m_parameter_resource_entry_identifier;
    private final long m_interface_version;
    private final int m_material_binding_index;

    RenderingResolvedMaterial(long selectionIdentifier, long bindingPlanIdentifier,
                              long pipelineIdentifier, long parameterResourceEntryIdentifier,
                              long interfaceVersion, int materialBindingIndex) {
        m_selection_identifier = selectionIdentifier;
        m_binding_plan_identifier = bindingPlanIdentifier;
        m_pipeline_identifier = pipelineIdentifier;
        m_parameter_resource_entry_identifier = parameterResourceEntryIdentifier;
        m_interface_version = interfaceVersion;
        m_material_binding_index = materialBindingIndex;
    }

    public long getSelectionIdentifier() {
        return m_selection_identifier;
    }

    public long getBindingPlanIdentifier() {
        return m_binding_plan_identifier;
    }

    public long getPipelineIdentifier() {
        return m_pipeline_identifier;
    }

    public long getParameterResourceEntryIdentifier() {
        return m_parameter_resource_entry_identifier;
    }

    public long getInterfaceVersion() {
        return m_interface_version;
    }

    public int getMaterialBindingIndex() {
        return m_material_binding_index;
    }
}
