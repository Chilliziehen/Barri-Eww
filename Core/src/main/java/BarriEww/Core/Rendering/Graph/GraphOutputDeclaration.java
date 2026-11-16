package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Declares a resource range consumed at the end of the execution. The last pass that produces its
 * content becomes a live root; presentation outputs never carry GUI or swapchain resources.
 */
public final class GraphOutputDeclaration {
    private final String m_output_name;
    private final ResourceReference m_resource_reference;
    private final GraphOutputKind m_output_kind;
    private final ResourceUsage m_final_usage;

    /**
     * @param String outputName Unique stable output name; non-blank
     * @param ResourceReference resourceReference Single leaf reference
     * @param GraphOutputKind outputKind Kind of hand-off
     * @param ResourceUsage finalUsage Usage the output must satisfy at the end
     * @throws IllegalArgumentException When the name is blank, the reference is a collection, or a
     *         readback output does not request host reads
     */
    public GraphOutputDeclaration(String outputName, ResourceReference resourceReference,
                                  GraphOutputKind outputKind, ResourceUsage finalUsage) {
        if (outputName == null || outputName.isBlank()) {
            throw new IllegalArgumentException("outputName must not be blank");
        }
        Objects.requireNonNull(resourceReference, "resourceReference");
        if (resourceReference.getReferenceKind() != ResourceReferenceKind.LEAF) {
            throw new IllegalArgumentException("Graph outputs address one leaf");
        }
        GraphOutputKind checkedOutputKind = Objects.requireNonNull(outputKind, "outputKind");
        ResourceUsage checkedFinalUsage = Objects.requireNonNull(finalUsage, "finalUsage");
        if (checkedOutputKind == GraphOutputKind.READBACK
                && checkedFinalUsage != ResourceUsage.HOST_READ) {
            throw new IllegalArgumentException(
                    "Readback outputs must declare the HOST_READ final usage");
        }
        m_output_name = outputName;
        m_resource_reference = resourceReference;
        m_output_kind = checkedOutputKind;
        m_final_usage = checkedFinalUsage;
    }

    /**
     * @return String Unique stable output name
     */
    public String getOutputName() {
        return m_output_name;
    }

    /**
     * @return ResourceReference Single leaf reference
     */
    public ResourceReference getResourceReference() {
        return m_resource_reference;
    }

    /**
     * @return GraphOutputKind Kind of hand-off
     */
    public GraphOutputKind getOutputKind() {
        return m_output_kind;
    }

    /**
     * @return ResourceUsage Usage the output must satisfy at the end
     */
    public ResourceUsage getFinalUsage() {
        return m_final_usage;
    }
}
