package BarriEww.Core.Rendering.Materials;

import BarriEww.Core.Rendering.Bindings.PipelineDescription;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Graph.ResourceReferenceKind;
import BarriEww.Core.Rendering.Graph.ResourceAccess;
import BarriEww.Core.Rendering.Graph.ResourceReference;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One material selection for one object, slot and purpose: the exact snapshot, the chosen shader
 * implementation and the pipeline, plus the accesses the selection declares.
 */
public final class MaterialSelection {
    private final long m_selection_identifier;
    private final MaterialSnapshot m_snapshot;
    private final MaterialPurpose m_purpose;
    private final byte[] m_parameter_bytes;
    private final List<ResourceAccess> m_access_declarations;
    private final ShaderSelection m_shader_selection;
    private final PipelineDescription m_pipeline_description;

    /**
     * @param long selectionIdentifier Selection identity inside one execution; positive
     * @param MaterialSnapshot snapshot Material snapshot with its instance
     * @param MaterialPurpose purpose Purpose this selection was made for
     * @param byte[] parameterBytes Effective parameter bytes; length must equal the schema size
     * @param List<ResourceAccess> accessDeclarations Declared reads and writes
     * @param ShaderSelection shaderSelection Chosen shader implementation
     * @param PipelineDescription pipelineDescription Complete pipeline description
     * @throws IllegalArgumentException When the identity is not positive, the purpose is
     *         unsupported, or the parameter bytes do not fit the schema
     */
    public MaterialSelection(long selectionIdentifier, MaterialSnapshot snapshot,
                             MaterialPurpose purpose, byte[] parameterBytes,
                             List<ResourceAccess> accessDeclarations,
                             ShaderSelection shaderSelection,
                             PipelineDescription pipelineDescription) {
        if (selectionIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "selectionIdentifier must be positive: " + selectionIdentifier);
        }
        m_snapshot = Objects.requireNonNull(snapshot, "snapshot");
        m_purpose = Objects.requireNonNull(purpose, "purpose");
        if (!snapshot.getMaterial().getSupportedPurposes().contains(purpose)) {
            throw new IllegalArgumentException(
                    "Material does not support purpose " + purpose);
        }
        Objects.requireNonNull(parameterBytes, "parameterBytes");
        if (parameterBytes.length != snapshot.getMaterial().getParameterSchema().getByteSize()) {
            throw new IllegalArgumentException(
                    "Parameter bytes must match the material schema size");
        }
        m_selection_identifier = selectionIdentifier;
        m_parameter_bytes = parameterBytes.clone();
        m_access_declarations = List.copyOf(
                Objects.requireNonNull(accessDeclarations, "accessDeclarations"));
        m_shader_selection = Objects.requireNonNull(shaderSelection, "shaderSelection");
        m_pipeline_description = Objects.requireNonNull(pipelineDescription, "pipelineDescription");
    }

    /**
     * @return long Selection identity inside one execution
     */
    public long getSelectionIdentifier() {
        return m_selection_identifier;
    }

    /**
     * @return MaterialSnapshot Material snapshot with its instance
     */
    public MaterialSnapshot getSnapshot() {
        return m_snapshot;
    }

    /**
     * @return MaterialPurpose Purpose this selection was made for
     */
    public MaterialPurpose getPurpose() {
        return m_purpose;
    }

    /**
     * @return byte[] Defensive copy of the effective parameter bytes
     */
    public byte[] getParameterBytes() {
        return m_parameter_bytes.clone();
    }

    /**
     * @return List<ResourceAccess> Immutable declared accesses
     */
    public List<ResourceAccess> getAccessDeclarations() {
        return m_access_declarations;
    }

    /**
     * @return ShaderSelection Chosen shader implementation
     */
    public ShaderSelection getShaderSelection() {
        return m_shader_selection;
    }

    /**
     * @return PipelineDescription Complete pipeline description
     */
    public PipelineDescription getPipelineDescription() {
        return m_pipeline_description;
    }

    /**
     * @return Set<ResourceHandle> Deduplicated leaf handles referenced by the declared accesses
     */
    public Set<ResourceHandle> getResourceReferences() {
        LinkedHashSet<ResourceHandle> referencedHandles = new LinkedHashSet<>();
        for (ResourceAccess access : m_access_declarations) {
            ResourceReference reference = access.getResourceReference();
            if (reference.getReferenceKind() == ResourceReferenceKind.LEAF) {
                referencedHandles.add(reference.getResourceHandle());
            }
        }
        return Set.copyOf(referencedHandles);
    }
}
