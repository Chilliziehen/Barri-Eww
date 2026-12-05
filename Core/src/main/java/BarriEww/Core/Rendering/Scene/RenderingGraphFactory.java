package BarriEww.Core.Rendering.Scene;

import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Graph.AttachmentConfiguration;
import BarriEww.Core.Rendering.Graph.AttachmentLoadPolicy;
import BarriEww.Core.Rendering.Graph.GraphDefinition;
import BarriEww.Core.Rendering.Graph.GraphIdentityAllocator;
import BarriEww.Core.Rendering.Graph.GraphOutputDeclaration;
import BarriEww.Core.Rendering.Graph.GraphOutputKind;
import BarriEww.Core.Rendering.Graph.GraphValidationException;
import BarriEww.Core.Rendering.Graph.InitializationAction;
import BarriEww.Core.Rendering.Graph.PassAttachmentConfiguration;
import BarriEww.Core.Rendering.Graph.PassExecutionDomain;
import BarriEww.Core.Rendering.Graph.PassSideEffect;
import BarriEww.Core.Rendering.Graph.RenderArea;
import BarriEww.Core.Rendering.Graph.RenderPassNode;
import BarriEww.Core.Rendering.Graph.RenderingDescription;
import BarriEww.Core.Rendering.Graph.ResourceAccess;
import BarriEww.Core.Rendering.Graph.ResourceReference;
import BarriEww.Core.Rendering.Graph.ResourceStorePolicy;
import BarriEww.Core.Rendering.Graph.WriteCoverage;
import BarriEww.Core.Rendering.Graph.WriteCoverage;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Stateless; every method builds immutable values on the calling thread.
 * Built-in reference graphs. {@link #createClearGraph} is the minimal dynamic path: one clear
 * producer that owns the whole colour and depth scope, and a READBACK output declared on the same
 * colour image so the runtime copies it to host bytes when the caller reads it. The graph stays
 * correct for a scene with zero render objects because the producer is an output owner, never a
 * per-candidate pass.
 */
public final class RenderingGraphFactory {
    /** Name suffix of the presentation output. */
    public static final String m_presentation_output_name = "clear.color";

    private RenderingGraphFactory() {
    }

    /**
     * @note ThreadSafety: Pure function over immutable values.
     * Builds the minimal frame of a host-owned colour image: one clear producer writes the colour
     * attachment and a READBACK output exposes the same image, so the runtime copies it to host bytes
     * when the frame completes. It carries no depth attachment because a host colour target is not
     * paired with engine-owned depth.
     *
     * @param long graphIdentifier Stable graph identity
     * @param long definitionRevision Revision of this definition
     * @param ResourceHandle colorImage Host-owned colour image
     * @param ResourceRange colorRange Colour image range
     * @param double[] clearColor Four clear values written by the producer
     * @param int width Rendered width in texels
     * @param int height Rendered height in texels
     * @param String readbackOutputName Name of the single readback output
     * @param GraphIdentityAllocator identityAllocator Allocator of the graph identities
     * @return GraphDefinition Definition with one clear producer and one readback output
     * @throws GraphValidationException When an identity cannot be allocated
     */
    public static GraphDefinition createHostColorGraph(long graphIdentifier,
                                                       long definitionRevision,
                                                       ResourceHandle colorImage,
                                                       ResourceRange colorRange,
                                                       double[] clearColor, int width, int height,
                                                       String readbackOutputName,
                                                       GraphIdentityAllocator identityAllocator)
            throws GraphValidationException {
        Objects.requireNonNull(readbackOutputName, "readbackOutputName");
        return createHostTargetGraph(graphIdentifier, definitionRevision, colorImage, colorRange,
                clearColor, width, height, List.of(new GraphOutputDeclaration(readbackOutputName,
                        ResourceReference.forLeaf(colorImage, colorRange),
                        GraphOutputKind.READBACK, ResourceUsage.HOST_READ)),
                identityAllocator);
    }

    /**
     * @note ThreadSafety: Pure function over immutable values.
     * Builds the presentation twin of the host colour frame: the same single clear producer, but
     * the frame's only output is the PRESENTATION output naming the image it wrote, so a host can
     * present that image instead of copying it back.
     *
     * @param long graphIdentifier Stable graph identity
     * @param long definitionRevision Revision of this definition
     * @param ResourceHandle colorImage Host-owned colour image
     * @param ResourceRange colorRange Colour image range
     * @param double[] clearColor Four clear values written by the producer
     * @param int width Rendered width in texels
     * @param int height Rendered height in texels
     * @param String presentationOutputName Name of the single presentation output
     * @param GraphIdentityAllocator identityAllocator Allocator of the graph identities
     * @return GraphDefinition Definition with one clear producer and one presentation output
     * @throws GraphValidationException When an identity cannot be allocated
     */
    public static GraphDefinition createPresentationGraph(long graphIdentifier,
                                                          long definitionRevision,
                                                          ResourceHandle colorImage,
                                                          ResourceRange colorRange,
                                                          double[] clearColor, int width, int height,
                                                          String presentationOutputName,
                                                          GraphIdentityAllocator identityAllocator)
            throws GraphValidationException {
        Objects.requireNonNull(presentationOutputName, "presentationOutputName");
        return createHostTargetGraph(graphIdentifier, definitionRevision, colorImage, colorRange,
                clearColor, width, height,
                List.of(new GraphOutputDeclaration(presentationOutputName,
                        ResourceReference.forLeaf(colorImage, colorRange),
                        GraphOutputKind.PRESENTATION, ResourceUsage.PRESENT)),
                identityAllocator);
    }

    /**
     * @note ThreadSafety: Pure function over immutable values.
     * Builds the composite twin of the presentation graph: one non-graphics pass copies a source
     * image into the presentation image, so the host keeps rendering its own content while the
     * engine still owns the presented surface.
     *
     * @param long graphIdentifier Stable graph identity
     * @param long definitionRevision Revision of this definition
     * @param ResourceHandle sourceImage Image copied from
     * @param ResourceRange sourceRange Range read from that image
     * @param ResourceHandle destinationImage Image copied into
     * @param ResourceRange destinationRange Range written in that image
     * @param int width Copied width in texels
     * @param int height Copied height in texels
     * @param String presentationOutputName Name of the single presentation output
     * @param GraphIdentityAllocator identityAllocator Allocator of the graph identities
     * @return GraphDefinition Definition with one copy pass and one presentation output
     * @throws GraphValidationException When an identity cannot be allocated
     */
    public static GraphDefinition createCompositeGraph(long graphIdentifier,
                                                       long definitionRevision,
                                                       ResourceHandle sourceImage,
                                                       ResourceRange sourceRange,
                                                       ResourceHandle destinationImage,
                                                       ResourceRange destinationRange, int width,
                                                       int height, String presentationOutputName,
                                                       GraphIdentityAllocator identityAllocator)
            throws GraphValidationException {
        Objects.requireNonNull(sourceImage, "sourceImage");
        Objects.requireNonNull(sourceRange, "sourceRange");
        Objects.requireNonNull(destinationImage, "destinationImage");
        Objects.requireNonNull(destinationRange, "destinationRange");
        Objects.requireNonNull(presentationOutputName, "presentationOutputName");
        Objects.requireNonNull(identityAllocator, "identityAllocator");
        if (graphIdentifier <= 0L || definitionRevision <= 0L) {
            throw new IllegalArgumentException("graph and revision must be positive");
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("composite extent must be positive");
        }
        final long copyPassIdentifier = identityAllocator.allocateIdentifier();
        final ResourceAccess sourceRead = new ResourceAccess(
                ResourceReference.forLeaf(sourceImage, sourceRange), AccessMode.READ,
                ResourceUsage.TRANSFER_SOURCE, InitializationAction.NONE,
                WriteCoverage.NO_DEFINED_CONTENT,
                ResourceStorePolicy.STORE, "composite.source");
        final ResourceAccess destinationWrite = new ResourceAccess(
                ResourceReference.forLeaf(destinationImage, destinationRange), AccessMode.WRITE,
                ResourceUsage.TRANSFER_DESTINATION, InitializationAction.NONE,
                WriteCoverage.FULL_RANGE, ResourceStorePolicy.STORE, "composite.destination");
        final RenderPassNode copyPass = new RenderPassNode(copyPassIdentifier, "composite",
                new RenderingDescription(List.of(sourceRead), List.of(destinationWrite), null,
                        null),
                PassExecutionDomain.COMPUTE, PassSideEffect.NONE);
        final List<GraphOutputDeclaration> outputs = List.of(new GraphOutputDeclaration(
                presentationOutputName, ResourceReference.forLeaf(destinationImage,
                        destinationRange), GraphOutputKind.PRESENTATION, ResourceUsage.PRESENT));
        return new GraphDefinition(graphIdentifier, definitionRevision, List.of(copyPass),
                List.of(), List.of(), List.of(), outputs, 0L);
    }

    /**
     * @note ThreadSafety: Pure function over immutable values.
     * Builds the sampled twin of the composite graph: one graphics pass reads the source image as a
     * shader texture and draws into the presentation image through its colour scope, so the engine
     * can reorder channels (or scale) on the way to a surface whose format differs from the host's.
     * The draw itself is the drawer's command stream; the graph only grants the accesses.
     *
     * @param long graphIdentifier Stable graph identity
     * @param long definitionRevision Revision of this definition
     * @param ResourceHandle sourceImage Image sampled from
     * @param ResourceRange sourceRange Range sampled from that image
     * @param ResourceHandle destinationImage Image drawn into
     * @param ResourceRange destinationRange Range written in that image
     * @param int width Drawn width in texels
     * @param int height Drawn height in texels
     * @param double[] clearColor Four clear values the colour scope starts from
     * @param String presentationOutputName Name of the single presentation output
     * @param GraphIdentityAllocator identityAllocator Allocator of the graph identities
     * @return GraphDefinition Definition with one graphics pass and one presentation output
     * @throws GraphValidationException When an identity cannot be allocated
     */
    public static GraphDefinition createSampledCompositeGraph(long graphIdentifier,
                                                              long definitionRevision,
                                                              ResourceHandle sourceImage,
                                                              ResourceRange sourceRange,
                                                              ResourceHandle destinationImage,
                                                              ResourceRange destinationRange,
                                                              int width, int height,
                                                              double[] clearColor,
                                                              String presentationOutputName,
                                                              GraphIdentityAllocator identityAllocator)
            throws GraphValidationException {
        Objects.requireNonNull(sourceImage, "sourceImage");
        Objects.requireNonNull(sourceRange, "sourceRange");
        Objects.requireNonNull(destinationImage, "destinationImage");
        Objects.requireNonNull(destinationRange, "destinationRange");
        Objects.requireNonNull(clearColor, "clearColor");
        Objects.requireNonNull(presentationOutputName, "presentationOutputName");
        Objects.requireNonNull(identityAllocator, "identityAllocator");
        if (graphIdentifier <= 0L || definitionRevision <= 0L) {
            throw new IllegalArgumentException("graph and revision must be positive");
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("composite extent must be positive");
        }
        final long samplePassIdentifier = identityAllocator.allocateIdentifier();
        final ResourceAccess sourceRead = new ResourceAccess(
                ResourceReference.forLeaf(sourceImage, sourceRange), AccessMode.READ,
                ResourceUsage.SAMPLED, InitializationAction.NONE, WriteCoverage.NO_DEFINED_CONTENT,
                ResourceStorePolicy.STORE, "sampled.source");
        /* The colour scope is the pass's write: slot 0 is the presentation image, cleared first so
           an area the draw leaves untouched is still a known colour. */
        AttachmentConfiguration colorAttachment = new AttachmentConfiguration(0,
                ResourceReference.forLeaf(destinationImage, destinationRange),
                AttachmentLoadPolicy.CLEAR, ResourceStorePolicy.STORE, clearColor.clone(),
                WriteCoverage.FULL_RANGE, false);
        PassAttachmentConfiguration attachments = new PassAttachmentConfiguration(
                List.of(colorAttachment), null, new RenderArea(0, 0, width, height));
        RenderPassNode samplePass = new RenderPassNode(samplePassIdentifier, "sampledComposite",
                new RenderingDescription(List.of(sourceRead), List.of(), null, attachments),
                PassExecutionDomain.GRAPHICS, PassSideEffect.NONE);
        final List<GraphOutputDeclaration> outputs = List.of(new GraphOutputDeclaration(
                presentationOutputName, ResourceReference.forLeaf(destinationImage,
                        destinationRange), GraphOutputKind.PRESENTATION, ResourceUsage.PRESENT));
        return new GraphDefinition(graphIdentifier, definitionRevision, List.of(samplePass),
                List.of(), List.of(), List.of(), outputs, 0L);
    }

    private static GraphDefinition createHostTargetGraph(long graphIdentifier,
                                                         long definitionRevision,
                                                         ResourceHandle colorImage,
                                                         ResourceRange colorRange,
                                                         double[] clearColor, int width, int height,
                                                         List<GraphOutputDeclaration> outputs,
                                                         GraphIdentityAllocator identityAllocator)
            throws GraphValidationException {
        Objects.requireNonNull(colorImage, "colorImage");
        Objects.requireNonNull(colorRange, "colorRange");
        Objects.requireNonNull(clearColor, "clearColor");
        Objects.requireNonNull(identityAllocator, "identityAllocator");
        if (graphIdentifier <= 0L || definitionRevision <= 0L) {
            throw new IllegalArgumentException("graph and revision must be positive");
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("host colour extent must be positive");
        }
        final long clearPassIdentifier = identityAllocator.allocateIdentifier();
        AttachmentConfiguration colorAttachment = new AttachmentConfiguration(0,
                ResourceReference.forLeaf(colorImage, colorRange), AttachmentLoadPolicy.CLEAR,
                ResourceStorePolicy.STORE, clearColor.clone(), WriteCoverage.FULL_RANGE, false);
        PassAttachmentConfiguration attachments = new PassAttachmentConfiguration(
                List.of(colorAttachment), null, new RenderArea(0, 0, width, height));
        RenderPassNode clearPass = new RenderPassNode(clearPassIdentifier, "hostClear",
                new RenderingDescription(List.of(), List.of(), null, attachments),
                PassExecutionDomain.GRAPHICS, PassSideEffect.NONE);
        return new GraphDefinition(graphIdentifier, definitionRevision, List.of(clearPass),
                List.of(), List.of(), List.of(), outputs, 0L);
    }

    /**
     * @note ThreadSafety: Pure function over immutable values.
     * Builds the end-to-end clear graph: colour slot 0 and depth slot -1 are cleared by the
     * producer, the presentation and readback outputs both name the cleared colour image, and the
     * runtime copies that image to host bytes when a readback request asks for it.
     *
     * @param long graphIdentifier Stable graph identity
     * @param long definitionRevision Revision of this definition
     * @param ClearGraphConfiguration configuration Fixed clear configuration
     * @param ResourceHandle colorImage Colour attachment image
     * @param ResourceRange colorRange Colour image range
     * @param ResourceHandle depthImage Depth attachment image
     * @param ResourceRange depthRange Depth image range
     * @param GraphIdentityAllocator identityAllocator Allocator of the graph identities
     * @return GraphDefinition Definition with one clear producer and two outputs, no uploads
     * @throws GraphValidationException When an identity cannot be allocated
     */
    public static GraphDefinition createClearGraph(long graphIdentifier, long definitionRevision,
                                                   ClearGraphConfiguration configuration,
                                                   ResourceHandle colorImage,
                                                   ResourceRange colorRange,
                                                   ResourceHandle depthImage,
                                                   ResourceRange depthRange,
                                                   GraphIdentityAllocator identityAllocator)
            throws GraphValidationException {
        Objects.requireNonNull(configuration, "configuration");
        Objects.requireNonNull(colorImage, "colorImage");
        Objects.requireNonNull(colorRange, "colorRange");
        Objects.requireNonNull(depthImage, "depthImage");
        Objects.requireNonNull(depthRange, "depthRange");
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

        RenderPassNode clearPass = new RenderPassNode(clearPassIdentifier, "clear",
                new RenderingDescription(List.of(), List.of(), null,
                        ClearPassHelper.buildAttachmentConfiguration(configuration, colorImage,
                                colorRange, depthImage, depthRange)),
                PassExecutionDomain.GRAPHICS, PassSideEffect.NONE);
        List<GraphOutputDeclaration> outputs = List.of(
                new GraphOutputDeclaration(m_presentation_output_name,
                        ResourceReference.forLeaf(colorImage, colorRange),
                        GraphOutputKind.PRESENTATION, ResourceUsage.PRESENT),
                new GraphOutputDeclaration(configuration.getReadbackOutputName(),
                        ResourceReference.forLeaf(colorImage, colorRange),
                        GraphOutputKind.READBACK, ResourceUsage.HOST_READ));
        return new GraphDefinition(graphIdentifier, definitionRevision,
                List.of(clearPass), List.of(), List.of(), List.of(), outputs, 0L);
    }
}
