package BarriEww.Core.Rendering.Scene;

import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Graph.GraphDefinition;
import BarriEww.Core.Rendering.Graph.GraphIdentityAllocator;
import BarriEww.Core.Rendering.Graph.GraphOutputDeclaration;
import BarriEww.Core.Rendering.Graph.GraphOutputKind;
import BarriEww.Core.Rendering.Graph.GraphValidationException;
import BarriEww.Core.Rendering.Graph.PassExecutionDomain;
import BarriEww.Core.Rendering.Graph.PassSideEffect;
import BarriEww.Core.Rendering.Graph.RenderPassNode;
import BarriEww.Core.Rendering.Graph.RenderingDescription;
import BarriEww.Core.Rendering.Graph.ResourceAccess;
import BarriEww.Core.Rendering.Graph.ResourceReference;
import BarriEww.Core.Rendering.Graph.ResourceStorePolicy;
import BarriEww.Core.Rendering.Graph.WriteCoverage;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Stateless; every method builds immutable values on the calling thread.
 * Built-in reference graphs. {@link #createClearGraph} is the minimal dynamic path: one clear
 * producer that owns the whole colour and depth scope, followed by one explicit readback pass that
 * copies the colour image into a host-readable buffer. The graph stays correct for a scene with
 * zero render objects because the producer is an output owner, never a per-candidate pass.
 */
public final class RenderingGraphFactory {
    /** Name suffix of the presentation output. */
    public static final String m_presentation_output_name = "clear.color";

    private RenderingGraphFactory() {
    }

    /**
     * @note ThreadSafety: Pure function over immutable values.
     * Builds the end-to-end clear graph: colour slot 0 and depth slot -1 are cleared by the
     * producer, the readback pass reads the cleared colour image and writes the host-readable
     * buffer, and both the presentation and readback outputs keep their producers live.
     *
     * @param long graphIdentifier Stable graph identity
     * @param long definitionRevision Revision of this definition
     * @param ClearGraphConfiguration configuration Fixed clear configuration
     * @param ResourceHandle colorImage Colour attachment image
     * @param ResourceRange colorRange Colour image range
     * @param ResourceHandle depthImage Depth attachment image
     * @param ResourceRange depthRange Depth image range
     * @param ResourceHandle readbackBuffer Host-readable destination buffer
     * @param ResourceRange readbackRange Destination buffer range
     * @param GraphIdentityAllocator identityAllocator Allocator of the graph identities
     * @return GraphDefinition Definition with a clear producer and a readback pass, no uploads
     * @throws GraphValidationException When an identity cannot be allocated
     */
    public static GraphDefinition createClearGraph(long graphIdentifier, long definitionRevision,
                                                   ClearGraphConfiguration configuration,
                                                   ResourceHandle colorImage,
                                                   ResourceRange colorRange,
                                                   ResourceHandle depthImage,
                                                   ResourceRange depthRange,
                                                   ResourceHandle readbackBuffer,
                                                   ResourceRange readbackRange,
                                                   GraphIdentityAllocator identityAllocator)
            throws GraphValidationException {
        Objects.requireNonNull(configuration, "configuration");
        Objects.requireNonNull(colorImage, "colorImage");
        Objects.requireNonNull(colorRange, "colorRange");
        Objects.requireNonNull(depthImage, "depthImage");
        Objects.requireNonNull(depthRange, "depthRange");
        Objects.requireNonNull(readbackBuffer, "readbackBuffer");
        Objects.requireNonNull(readbackRange, "readbackRange");
        Objects.requireNonNull(identityAllocator, "identityAllocator");
        if (graphIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "graphIdentifier must be positive: " + graphIdentifier);
        }
        if (definitionRevision <= 0L) {
            throw new IllegalArgumentException(
                    "definitionRevision must be positive: " + definitionRevision);
        }
        final long clearPassIdentifier = identityAllocator.allocateIdentifier();
        final long readbackPassIdentifier = identityAllocator.allocateIdentifier();

        RenderPassNode clearPass = new RenderPassNode(clearPassIdentifier, "clear",
                new RenderingDescription(List.of(), List.of(), null,
                        ClearPassHelper.buildAttachmentConfiguration(configuration, colorImage,
                                colorRange, depthImage, depthRange)),
                PassExecutionDomain.GRAPHICS, PassSideEffect.NONE);
        RenderPassNode readbackPass = new RenderPassNode(readbackPassIdentifier, "readback",
                new RenderingDescription(
                        List.of(new ResourceAccess(
                                ResourceReference.forLeaf(colorImage, colorRange),
                                BarriEww.Core.Rendering.Foundation.AccessMode.READ,
                                ResourceUsage.TRANSFER_SOURCE,
                                BarriEww.Core.Rendering.Graph.InitializationAction.NONE,
                                WriteCoverage.NO_DEFINED_CONTENT, ResourceStorePolicy.STORE,
                                "readback source")),
                        List.of(new ResourceAccess(
                                ResourceReference.forLeaf(readbackBuffer, readbackRange),
                                BarriEww.Core.Rendering.Foundation.AccessMode.WRITE,
                                ResourceUsage.TRANSFER_DESTINATION,
                                BarriEww.Core.Rendering.Graph.InitializationAction.NONE,
                                WriteCoverage.FULL_RANGE, ResourceStorePolicy.STORE,
                                "readback destination")),
                        null, null),
                PassExecutionDomain.TRANSFER, PassSideEffect.NONE);

        List<GraphOutputDeclaration> outputs = List.of(
                new GraphOutputDeclaration(m_presentation_output_name,
                        ResourceReference.forLeaf(colorImage, colorRange),
                        GraphOutputKind.PRESENTATION, ResourceUsage.PRESENT),
                new GraphOutputDeclaration(configuration.getReadbackOutputName(),
                        ResourceReference.forLeaf(readbackBuffer, readbackRange),
                        GraphOutputKind.READBACK, ResourceUsage.HOST_READ));
        return new GraphDefinition(graphIdentifier, definitionRevision,
                List.of(clearPass, readbackPass), List.of(), List.of(), List.of(), outputs, 0L);
    }
}
