package BarriEww.Core.Rendering.Bindings;

import BarriEww.Core.CommandStream.CommandStreamPrimitiveTopology;
import BarriEww.Core.Rendering.Materials.MaterialRenderState;
import BarriEww.Core.Rendering.Materials.ShaderStageProgram;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads and into pipeline caches.
 * Complete pipeline description. Every field belongs to the pipeline compatibility key; the value
 * owns no device object and never claims that a backend accepted it.
 */
public final class PipelineDescription {
    private final List<ShaderStageProgram> m_stage_programs;
    private final long m_shader_content_version;
    private final BindingLayoutDescription m_binding_layout;
    private final long m_geometry_layout_identifier;
    private final PipelineAttachmentDescription m_attachments;
    private final MaterialRenderState m_render_state;
    private final PipelineBlendPreset m_blend_preset;
    private final CommandStreamPrimitiveTopology m_primitive_topology;

    /**
     * @param List<ShaderStageProgram> stagePrograms Compiled stage programs
     * @param long shaderContentVersion Shader asset content version; positive
     * @param BindingLayoutDescription bindingLayout Descriptor layout
     * @param long geometryLayoutIdentifier Registered vertex layout; positive
     * @param PipelineAttachmentDescription attachments Attachment formats and samples
     * @param MaterialRenderState renderState Depth, cull and classification state
     * @param PipelineBlendPreset blendPreset Blend preset
     * @param CommandStreamPrimitiveTopology primitiveTopology Input assembly topology
     * @throws IllegalArgumentException When the stage set is inconsistent with its domain
     */
    public PipelineDescription(List<ShaderStageProgram> stagePrograms, long shaderContentVersion,
                               BindingLayoutDescription bindingLayout,
                               long geometryLayoutIdentifier,
                               PipelineAttachmentDescription attachments,
                               MaterialRenderState renderState, PipelineBlendPreset blendPreset,
                               CommandStreamPrimitiveTopology primitiveTopology) {
        if (shaderContentVersion <= 0L || geometryLayoutIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "Shader content version and geometry layout must be positive");
        }
        List<ShaderStageProgram> copiedPrograms = List.copyOf(
                Objects.requireNonNull(stagePrograms, "stagePrograms"));
        Set<ShaderStage> observedStages = new HashSet<>();
        for (ShaderStageProgram program : copiedPrograms) {
            if (!observedStages.add(program.getStage())) {
                throw new IllegalArgumentException(
                        "Duplicate stage program: " + program.getStage());
            }
        }
        boolean isComputeOnly = observedStages.size() == 1
                && observedStages.contains(ShaderStage.COMPUTE);
        if (isComputeOnly) {
            if (attachments != null) {
                throw new IllegalArgumentException(
                        "Compute pipelines must not declare rendering attachments");
            }
        } else {
            if (!observedStages.contains(ShaderStage.VERTEX)) {
                throw new IllegalArgumentException(
                        "Graphics pipelines need exactly one vertex stage");
            }
            if (observedStages.contains(ShaderStage.COMPUTE)) {
                throw new IllegalArgumentException(
                        "Compute and graphics stages cannot share one pipeline");
            }
            if (observedStages.contains(ShaderStage.FRAGMENT) && observedStages.size() > 2) {
                throw new IllegalArgumentException(
                        "Graphics pipelines use vertex and fragment stages only");
            }
            if (attachments == null) {
                throw new IllegalArgumentException(
                        "Graphics pipelines need an attachment description");
            }
        }
        m_stage_programs = copiedPrograms;
        m_shader_content_version = shaderContentVersion;
        m_binding_layout = Objects.requireNonNull(bindingLayout, "bindingLayout");
        m_geometry_layout_identifier = geometryLayoutIdentifier;
        m_attachments = attachments;
        m_render_state = Objects.requireNonNull(renderState, "renderState");
        m_blend_preset = Objects.requireNonNull(blendPreset, "blendPreset");
        m_primitive_topology = Objects.requireNonNull(primitiveTopology, "primitiveTopology");
    }

    /**
     * @return List<ShaderStageProgram> Immutable compiled stage programs
     */
    public List<ShaderStageProgram> getStagePrograms() {
        return m_stage_programs;
    }

    /**
     * @return long Shader asset content version
     */
    public long getShaderContentVersion() {
        return m_shader_content_version;
    }

    /**
     * @return BindingLayoutDescription Descriptor layout
     */
    public BindingLayoutDescription getBindingLayout() {
        return m_binding_layout;
    }

    /**
     * @return long Registered vertex layout identity
     */
    public long getGeometryLayoutIdentifier() {
        return m_geometry_layout_identifier;
    }

    /**
     * @return PipelineAttachmentDescription Attachment formats and samples, or null for compute
     */
    public PipelineAttachmentDescription getAttachments() {
        return m_attachments;
    }

    /**
     * @return MaterialRenderState Depth, cull and classification state
     */
    public MaterialRenderState getRenderState() {
        return m_render_state;
    }

    /**
     * @return PipelineBlendPreset Blend preset
     */
    public PipelineBlendPreset getBlendPreset() {
        return m_blend_preset;
    }

    /**
     * @return CommandStreamPrimitiveTopology Input assembly topology
     */
    public CommandStreamPrimitiveTopology getPrimitiveTopology() {
        return m_primitive_topology;
    }
}
