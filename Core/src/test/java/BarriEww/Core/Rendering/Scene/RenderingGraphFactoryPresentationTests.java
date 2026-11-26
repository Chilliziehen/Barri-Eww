package BarriEww.Core.Rendering.Scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Graph.GraphDefinition;
import BarriEww.Core.Rendering.Graph.GraphIdentityAllocator;
import BarriEww.Core.Rendering.Graph.GraphOutputDeclaration;
import BarriEww.Core.Rendering.Graph.GraphOutputKind;
import BarriEww.Core.Rendering.Graph.PassAttachmentConfiguration;
import BarriEww.Core.Rendering.Graph.ResourceReference;
import BarriEww.Core.Rendering.Resources.ImageResourceDescription;
import BarriEww.Core.Rendering.Resources.ResourceOwnership;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import BarriEww.Core.Rendering.Resources.ImageDimension;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * @note ThreadSafety: Fresh instances per test method; no shared state.
 * Verifies the presentation twin of the host colour graph declares exactly one presentation output.
 */
class RenderingGraphFactoryPresentationTests {
    private static final long m_graph_identifier = 8801L;
    private static final long m_definition_revision = 1L;

    private static ResourceHandle createColorHandle() {
        ImageResourceDescription description = new ImageResourceDescription(
                ResourceOwnership.BORROWED, ImageDimension.TWO_DIMENSIONAL,
                CommandStreamImageFormat.B8G8R8A8_UNORM, 64, 32, 1, 1, 1, 1,
                Set.of(ResourceUsage.COLOR_ATTACHMENT, ResourceUsage.PRESENT));
        return new ResourceHandle(9801L, 0, 1L,
                BarriEww.Core.Rendering.Foundation.ResourceKind.IMAGE);
    }

    private static ResourceRange createColorRange() {
        ImageResourceDescription description = new ImageResourceDescription(
                ResourceOwnership.BORROWED, ImageDimension.TWO_DIMENSIONAL,
                CommandStreamImageFormat.B8G8R8A8_UNORM, 64, 32, 1, 1, 1, 1,
                Set.of(ResourceUsage.COLOR_ATTACHMENT, ResourceUsage.PRESENT));
        return description.getWholeRange();
    }

    @Test
    void presentationGraphDeclaresOnePresentationOutput() throws Exception {
        GraphDefinition definition = RenderingGraphFactory.createPresentationGraph(
                m_graph_identifier, m_definition_revision, createColorHandle(),
                createColorRange(), new double[] {0.1, 0.2, 0.3, 1.0}, 64, 32, "swapchain.color",
                new GraphIdentityAllocator());

        assertEquals(1, definition.getPassNodes().size());
        assertEquals(1, definition.getOutputDeclarations().size());
        GraphOutputDeclaration output = definition.getOutputDeclarations().get(0);
        assertEquals("swapchain.color", output.getOutputName());
        assertEquals(GraphOutputKind.PRESENTATION, output.getOutputKind());
        assertEquals(ResourceUsage.PRESENT, output.getFinalUsage());
        PassAttachmentConfiguration attachments = definition.getPassNodes().get(0)
                .getRenderingDescription().getAttachmentConfiguration();
        assertEquals(1, attachments.getColorAttachments().size());
        assertEquals(64, attachments.getRenderArea().orElseThrow().getWidth());
        assertEquals(32, attachments.getRenderArea().orElseThrow().getHeight());
        assertTrue(attachments.getDepthStencilAttachment().isEmpty());
        assertEquals(ResourceReference.forLeaf(createColorHandle(), createColorRange())
                .getResourceHandle(), attachments.getColorAttachments().get(0)
                .getResourceReference().getResourceHandle());
    }

    @Test
    void presentationGraphRejectsMissingArgumentsAndNonPositiveExtents() {
        ResourceHandle colorHandle = createColorHandle();
        ResourceRange colorRange = createColorRange();
        GraphIdentityAllocator identityAllocator = new GraphIdentityAllocator();
        assertThrows(NullPointerException.class,
                () -> RenderingGraphFactory.createPresentationGraph(m_graph_identifier,
                        m_definition_revision, null, colorRange, new double[] {0, 0, 0, 1}, 64,
                        32, "swapchain.color", identityAllocator));
        assertThrows(NullPointerException.class,
                () -> RenderingGraphFactory.createPresentationGraph(m_graph_identifier,
                        m_definition_revision, colorHandle, null, new double[] {0, 0, 0, 1}, 64,
                        32, "swapchain.color", identityAllocator));
        assertThrows(NullPointerException.class,
                () -> RenderingGraphFactory.createPresentationGraph(m_graph_identifier,
                        m_definition_revision, colorHandle, colorRange, null, 64, 32,
                        "swapchain.color", identityAllocator));
        assertThrows(NullPointerException.class,
                () -> RenderingGraphFactory.createPresentationGraph(m_graph_identifier,
                        m_definition_revision, colorHandle, colorRange, new double[] {0, 0, 0, 1},
                        64, 32, null, identityAllocator));
        assertThrows(NullPointerException.class,
                () -> RenderingGraphFactory.createPresentationGraph(m_graph_identifier,
                        m_definition_revision, colorHandle, colorRange, new double[] {0, 0, 0, 1},
                        64, 32, "swapchain.color", null));
        assertThrows(IllegalArgumentException.class,
                () -> RenderingGraphFactory.createPresentationGraph(0L, m_definition_revision,
                        colorHandle, colorRange, new double[] {0, 0, 0, 1}, 64, 32,
                        "swapchain.color", identityAllocator));
        assertThrows(IllegalArgumentException.class,
                () -> RenderingGraphFactory.createPresentationGraph(m_graph_identifier, 0L,
                        colorHandle, colorRange, new double[] {0, 0, 0, 1}, 64, 32,
                        "swapchain.color", identityAllocator));
        assertThrows(IllegalArgumentException.class,
                () -> RenderingGraphFactory.createPresentationGraph(m_graph_identifier,
                        m_definition_revision, colorHandle, colorRange, new double[] {0, 0, 0, 1},
                        0, 32, "swapchain.color", identityAllocator));
        assertThrows(IllegalArgumentException.class,
                () -> RenderingGraphFactory.createPresentationGraph(m_graph_identifier,
                        m_definition_revision, colorHandle, colorRange, new double[] {0, 0, 0, 1},
                        64, 0, "swapchain.color", identityAllocator));
        List<GraphOutputDeclaration> outputs = List.of();
        assertTrue(outputs.isEmpty());
    }
}
