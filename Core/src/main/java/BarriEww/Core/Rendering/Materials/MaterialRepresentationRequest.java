package BarriEww.Core.Rendering.Materials;

import BarriEww.Core.Rendering.Assets.AssetVersionReference;
import BarriEww.Core.Rendering.Bindings.BindingLayoutDescription;
import BarriEww.Core.Rendering.Bindings.PipelineDescription;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to publish into a request batch.
 * Physical representation request of one material selection: the exact material and shader
 * versions, parameter range, texture bindings, layout and pipeline. It creates no descriptor and
 * uploads nothing.
 */
public final class MaterialRepresentationRequest {
    private final long m_selection_identifier;
    private final AssetVersionReference m_material_version;
    private final ShaderSelection m_shader_selection;
    private final ResourceHandle m_parameter_handle;
    private final ResourceRange m_parameter_range;
    private final List<MaterialTextureBindingRequest> m_texture_bindings;
    private final BindingLayoutDescription m_binding_layout;
    private final PipelineDescription m_pipeline_description;

    /**
     * @param long selectionIdentifier Material selection identity; positive
     * @param AssetVersionReference materialVersion Exact material version
     * @param ShaderSelection shaderSelection Chosen shader implementation
     * @param ResourceHandle parameterHandle Buffer that stores the parameters
     * @param ResourceRange parameterRange Range inside that buffer
     * @param List<MaterialTextureBindingRequest> textureBindings Texture bindings
     * @param BindingLayoutDescription bindingLayout Descriptor layout
     * @param PipelineDescription pipelineDescription Complete pipeline description
     * @throws IllegalArgumentException When the identity is not positive, the parameter handle is
     *         not a buffer, or the layout differs from the pipeline
     */
    public MaterialRepresentationRequest(long selectionIdentifier,
                                         AssetVersionReference materialVersion,
                                         ShaderSelection shaderSelection,
                                         ResourceHandle parameterHandle,
                                         ResourceRange parameterRange,
                                         List<MaterialTextureBindingRequest> textureBindings,
                                         BindingLayoutDescription bindingLayout,
                                         PipelineDescription pipelineDescription) {
        if (selectionIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "selectionIdentifier must be positive: " + selectionIdentifier);
        }
        Objects.requireNonNull(parameterHandle, "parameterHandle");
        if (parameterHandle.getResourceKind() != BarriEww.Core.Rendering.Foundation.ResourceKind
                .BUFFER) {
            throw new IllegalArgumentException("Material parameters live in a buffer");
        }
        m_selection_identifier = selectionIdentifier;
        m_material_version = Objects.requireNonNull(materialVersion, "materialVersion");
        m_shader_selection = Objects.requireNonNull(shaderSelection, "shaderSelection");
        m_parameter_handle = parameterHandle;
        m_parameter_range = Objects.requireNonNull(parameterRange, "parameterRange");
        m_texture_bindings = List.copyOf(
                Objects.requireNonNull(textureBindings, "textureBindings"));
        m_binding_layout = Objects.requireNonNull(bindingLayout, "bindingLayout");
        m_pipeline_description = Objects.requireNonNull(pipelineDescription,
                "pipelineDescription");
        if (pipelineDescription.getBindingLayout() != bindingLayout) {
            throw new IllegalArgumentException(
                    "Pipeline description must use the request binding layout");
        }
    }

    /**
     * @return long Material selection identity
     */
    public long getSelectionIdentifier() {
        return m_selection_identifier;
    }

    /**
     * @return AssetVersionReference Exact material version
     */
    public AssetVersionReference getMaterialVersion() {
        return m_material_version;
    }

    /**
     * @return ShaderSelection Chosen shader implementation
     */
    public ShaderSelection getShaderSelection() {
        return m_shader_selection;
    }

    /**
     * @return ResourceHandle Buffer that stores the parameters
     */
    public ResourceHandle getParameterHandle() {
        return m_parameter_handle;
    }

    /**
     * @return ResourceRange Range inside that buffer
     */
    public ResourceRange getParameterRange() {
        return m_parameter_range;
    }

    /**
     * @return List<MaterialTextureBindingRequest> Immutable texture bindings
     */
    public List<MaterialTextureBindingRequest> getTextureBindings() {
        return m_texture_bindings;
    }

    /**
     * @return BindingLayoutDescription Descriptor layout
     */
    public BindingLayoutDescription getBindingLayout() {
        return m_binding_layout;
    }

    /**
     * @return PipelineDescription Complete pipeline description
     */
    public PipelineDescription getPipelineDescription() {
        return m_pipeline_description;
    }
}
