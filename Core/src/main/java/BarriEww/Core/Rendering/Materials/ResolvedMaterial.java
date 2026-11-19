package BarriEww.Core.Rendering.Materials;

import BarriEww.Core.Rendering.Assets.AssetVersionReference;
import BarriEww.Core.Rendering.Resources.ResolvedResourceReference;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; all native identities live only inside their
 * FrameResourceView lease.
 * Resolved representation of one material selection: dense binding index, exact versions and the
 * resolved parameter and texture identities.
 */
public final class ResolvedMaterial {
    private final long m_selection_identifier;
    private final int m_material_binding_index;
    private final AssetVersionReference m_material_version;
    private final long m_shader_content_version;
    private final long m_interface_version;
    private final ResolvedResourceReference m_parameter_reference;
    private final List<ResolvedTextureBinding> m_texture_bindings;
    private final long m_binding_plan_identifier;
    private final long m_pipeline_identifier;

    /**
     * @param long selectionIdentifier Material selection identity; positive
     * @param int materialBindingIndex Dense binding index; non-negative
     * @param AssetVersionReference materialVersion Exact material version
     * @param long shaderContentVersion Shader content version; positive
     * @param long interfaceVersion Shader interface version; positive
     * @param ResolvedResourceReference parameterReference Resolved parameter buffer slice
     * @param List<ResolvedTextureBinding> textureBindings Resolved texture bindings
     * @param long bindingPlanIdentifier Native binding plan; positive
     * @param long pipelineIdentifier Native pipeline; positive
     * @throws IllegalArgumentException When an identity is invalid
     */
    public ResolvedMaterial(long selectionIdentifier, int materialBindingIndex,
                            AssetVersionReference materialVersion, long shaderContentVersion,
                            long interfaceVersion,
                            ResolvedResourceReference parameterReference,
                            List<ResolvedTextureBinding> textureBindings,
                            long bindingPlanIdentifier, long pipelineIdentifier) {
        if (selectionIdentifier <= 0L || shaderContentVersion <= 0L || interfaceVersion <= 0L
                || bindingPlanIdentifier <= 0L || pipelineIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "Selection, shader, interface, binding and pipeline identities must be positive");
        }
        if (materialBindingIndex < 0) {
            throw new IllegalArgumentException(
                    "materialBindingIndex must not be negative: " + materialBindingIndex);
        }
        m_selection_identifier = selectionIdentifier;
        m_material_binding_index = materialBindingIndex;
        m_material_version = Objects.requireNonNull(materialVersion, "materialVersion");
        m_shader_content_version = shaderContentVersion;
        m_interface_version = interfaceVersion;
        m_parameter_reference = Objects.requireNonNull(parameterReference, "parameterReference");
        m_texture_bindings = List.copyOf(
                Objects.requireNonNull(textureBindings, "textureBindings"));
        m_binding_plan_identifier = bindingPlanIdentifier;
        m_pipeline_identifier = pipelineIdentifier;
    }

    /**
     * @return long Material selection identity
     */
    public long getSelectionIdentifier() {
        return m_selection_identifier;
    }

    /**
     * @return int Dense binding index
     */
    public int getMaterialBindingIndex() {
        return m_material_binding_index;
    }

    /**
     * @return AssetVersionReference Exact material version
     */
    public AssetVersionReference getMaterialVersion() {
        return m_material_version;
    }

    /**
     * @return long Shader content version
     */
    public long getShaderContentVersion() {
        return m_shader_content_version;
    }

    /**
     * @return long Shader interface version
     */
    public long getInterfaceVersion() {
        return m_interface_version;
    }

    /**
     * @return ResolvedResourceReference Resolved parameter buffer slice
     */
    public ResolvedResourceReference getParameterReference() {
        return m_parameter_reference;
    }

    /**
     * @return List<ResolvedTextureBinding> Immutable resolved texture bindings
     */
    public List<ResolvedTextureBinding> getTextureBindings() {
        return m_texture_bindings;
    }

    /**
     * @return long Native binding plan identity
     */
    public long getBindingPlanIdentifier() {
        return m_binding_plan_identifier;
    }

    /**
     * @return long Native pipeline identity
     */
    public long getPipelineIdentifier() {
        return m_pipeline_identifier;
    }
}
