package BarriEww.Core.Rendering.Scene;

import BarriEww.Core.Rendering.Extensions.PassExecutionHelper;
import BarriEww.Core.Rendering.Extensions.PreparedDrawerConfiguration;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Graph.AttachmentConfiguration;
import BarriEww.Core.Rendering.Graph.AttachmentLoadPolicy;
import BarriEww.Core.Rendering.Graph.PassAttachmentConfiguration;
import BarriEww.Core.Rendering.Graph.RenderArea;
import BarriEww.Core.Rendering.Graph.RenderingDescriptionEditor;
import BarriEww.Core.Rendering.Graph.ResourceReference;
import BarriEww.Core.Rendering.Graph.ResourceStorePolicy;
import BarriEww.Core.Rendering.Graph.WriteCoverage;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: One instance belongs to one execution and one graph pass; created by the
 * graph factory on the coordination thread and never shared between executions.
 * Typed clear producer of the minimal dynamic graph. It owns the pass identity and the fixed clear
 * configuration, and declares the attachment scope through one explicit call so no anonymous
 * helper ever reaches production code. Task building stays with the frame-orchestration card; the
 * clear itself is expressed by the attachment load policy, not by a command stream.
 */
public final class ClearPassHelper implements PassExecutionHelper {
    /** Stable helper type identifier. */
    public static final String m_helper_type_identifier = "builtin.clear.v1";
    /** Implementation revision of this helper. */
    public static final long m_implementation_revision = 1L;

    private static final int m_color_attachment_slot = 0;
    private static final int m_depth_attachment_slot = -1;

    private final long m_pass_identifier;
    private final ClearGraphConfiguration m_configuration;
    private final RenderingLimits m_rendering_limits;

    /**
     * @param long passIdentifier Identity of the pass this helper prepares
     * @param ClearGraphConfiguration configuration Fixed clear configuration
     * @param RenderingLimits renderingLimits Budgets of the owning execution
     * @throws IllegalArgumentException When the identity or the budgets are invalid
     */
    public ClearPassHelper(long passIdentifier, ClearGraphConfiguration configuration,
                           RenderingLimits renderingLimits) {
        if (passIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "passIdentifier must be positive: " + passIdentifier);
        }
        m_pass_identifier = passIdentifier;
        m_configuration = Objects.requireNonNull(configuration, "configuration");
        m_rendering_limits = Objects.requireNonNull(renderingLimits, "renderingLimits");
    }

    /**
     * @note ThreadSafety: Coordination thread, inside one open pass editor.
     * Declares the complete clear scope: colour slot 0 and depth slot -1, both cleared and stored,
     * with the configured values and a full-range write. The editor derives the matching accesses,
     * so a zero-object scene still publishes a producer instead of an empty scope.
     *
     * @param RenderingDescriptionEditor editor Editor of the clear pass
     * @param ClearGraphConfiguration configuration Fixed clear configuration
     * @param ResourceHandle colorImage Colour attachment handle
     * @param ResourceRange colorRange Colour attachment range
     * @param ResourceHandle depthImage Depth attachment handle
     * @param ResourceRange depthRange Depth attachment range
     * @throws BarriEww.Core.Rendering.Graph.GraphValidationException When the editor rejects the
     *         scope
     */
    public static void declareClearPass(RenderingDescriptionEditor editor,
                                        ClearGraphConfiguration configuration,
                                        ResourceHandle colorImage, ResourceRange colorRange,
                                        ResourceHandle depthImage, ResourceRange depthRange)
            throws BarriEww.Core.Rendering.Graph.GraphValidationException {
        Objects.requireNonNull(editor, "editor");
        editor.setAttachments(buildAttachmentConfiguration(configuration, colorImage, colorRange,
                depthImage, depthRange));
    }

    /**
     * @note ThreadSafety: Pure function over immutable values.
     * Builds the clear scope used both by the definition (static description) and by the pass
     * editor, so the graph and its preparation can never disagree about clear values.
     *
     * @param ClearGraphConfiguration configuration Fixed clear configuration
     * @param ResourceHandle colorImage Colour attachment handle
     * @param ResourceRange colorRange Colour attachment range
     * @param ResourceHandle depthImage Depth attachment handle
     * @param ResourceRange depthRange Depth attachment range
     * @return PassAttachmentConfiguration Clear scope with colour slot 0 and depth slot -1
     * @throws IllegalArgumentException When a handle or range is missing or invalid
     */
    public static PassAttachmentConfiguration buildAttachmentConfiguration(
            ClearGraphConfiguration configuration, ResourceHandle colorImage,
            ResourceRange colorRange, ResourceHandle depthImage, ResourceRange depthRange) {
        Objects.requireNonNull(configuration, "configuration");
        Objects.requireNonNull(colorImage, "colorImage");
        Objects.requireNonNull(colorRange, "colorRange");
        Objects.requireNonNull(depthImage, "depthImage");
        Objects.requireNonNull(depthRange, "depthRange");
        AttachmentConfiguration colorAttachment = new AttachmentConfiguration(
                m_color_attachment_slot, ResourceReference.forLeaf(colorImage, colorRange),
                AttachmentLoadPolicy.CLEAR, ResourceStorePolicy.STORE,
                configuration.getClearColor(), WriteCoverage.FULL_RANGE, false);
        AttachmentConfiguration depthAttachment = new AttachmentConfiguration(
                m_depth_attachment_slot, ResourceReference.forLeaf(depthImage, depthRange),
                AttachmentLoadPolicy.CLEAR, ResourceStorePolicy.STORE,
                new double[] {configuration.getClearDepth(), configuration.getClearStencil()},
                WriteCoverage.FULL_RANGE, false);
        return new PassAttachmentConfiguration(List.of(colorAttachment), depthAttachment,
                new RenderArea(0, 0, configuration.getWidth(), configuration.getHeight()));
    }

    /**
     * @return long Identity of the pass this helper prepares
     */
    public long getPassIdentifier() {
        return m_pass_identifier;
    }

    /**
     * @return ClearGraphConfiguration Fixed clear configuration
     */
    public ClearGraphConfiguration getConfiguration() {
        return m_configuration;
    }

    @Override
    public String getHelperTypeIdentifier() {
        return m_helper_type_identifier;
    }

    @Override
    public long getImplementationRevision() {
        return m_implementation_revision;
    }

    @Override
    public void validatePreparedConfiguration(PreparedDrawerConfiguration configuration) {
        Objects.requireNonNull(configuration, "configuration");
        if (!ClearDrawerConfiguration.m_drawer_type_identifier
                .equals(configuration.getDrawerTypeIdentifier())) {
            throw new IllegalStateException(
                    "Drawer configuration belongs to another helper type: "
                            + configuration.getDrawerTypeIdentifier());
        }
        if (configuration.getImplementationRevision() != ClearDrawerConfiguration
                .m_implementation_revision) {
            throw new IllegalStateException(
                    "Drawer configuration revision does not match this helper");
        }
        configuration.validateImmutableSnapshot();
    }
}
