package BarriEww.Core.Rendering.Graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Rendering.Foundation.ImageAspect;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit tests for render areas, attachments, prepared scopes and graph outputs. */
class GraphAttachmentTests {

    private static final ResourceHandle m_image_handle =
            new ResourceHandle(1L, 0, 1L, ResourceKind.IMAGE);

    private static ResourceReference leafReference() {
        return ResourceReference.forLeaf(m_image_handle,
                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1));
    }

    private static AttachmentConfiguration colorAttachment(int slot) {
        return new AttachmentConfiguration(slot, leafReference(), AttachmentLoadPolicy.CLEAR,
                ResourceStorePolicy.STORE, new double[] {0.0, 0.0, 0.0, 1.0},
                WriteCoverage.FULL_RANGE, false);
    }

    @Test
    void renderAreaValidatesExtentsAndOverflow() {
        RenderArea renderArea = new RenderArea(2, 3, 16, 8);

        assertEquals(2, renderArea.getOffsetX());
        assertEquals(3, renderArea.getOffsetY());
        assertEquals(16, renderArea.getWidth());
        assertEquals(8, renderArea.getHeight());
        assertEquals(renderArea, new RenderArea(2, 3, 16, 8));
        assertEquals(renderArea.hashCode(), new RenderArea(2, 3, 16, 8).hashCode());
        assertTrue(renderArea.toString().contains("16x8"));
        assertThrows(IllegalArgumentException.class, () -> new RenderArea(-1, 0, 8, 8));
        assertThrows(IllegalArgumentException.class, () -> new RenderArea(0, 0, 0, 8));
        assertThrows(IllegalArgumentException.class,
                () -> new RenderArea(Integer.MAX_VALUE, 0, 2, 8));
    }

    @Test
    void colorAttachmentCopiesClearValuesAndRejectsInvalidCombinations() {
        AttachmentConfiguration attachment = colorAttachment(0);
        double[] clearedValues = attachment.getClearValues();
        clearedValues[0] = 9.0;

        assertEquals(0, attachment.getColorAttachmentSlot());
        assertEquals(AttachmentLoadPolicy.CLEAR, attachment.getLoadPolicy());
        assertEquals(ResourceStorePolicy.STORE, attachment.getStorePolicy());
        assertEquals(0.0, attachment.getClearValues()[0]);
        assertEquals(WriteCoverage.FULL_RANGE, attachment.getDrawWriteCoverage());
        assertFalse(attachment.isReadOnly());
        assertFalse(attachment.isDepthStencilSlot());

        assertThrows(IllegalArgumentException.class, () -> new AttachmentConfiguration(0,
                leafReference(), AttachmentLoadPolicy.LOAD, ResourceStorePolicy.STORE,
                new double[] {}, WriteCoverage.FULL_RANGE, true));
        assertThrows(IllegalArgumentException.class, () -> new AttachmentConfiguration(0,
                leafReference(), AttachmentLoadPolicy.LOAD, ResourceStorePolicy.STORE,
                new double[] {1.0, 2.0}, WriteCoverage.FULL_RANGE, false));
        assertThrows(IllegalArgumentException.class, () -> new AttachmentConfiguration(0,
                leafReference(), AttachmentLoadPolicy.CLEAR, ResourceStorePolicy.STORE,
                new double[] {}, WriteCoverage.FULL_RANGE, false));
        assertThrows(IllegalArgumentException.class, () -> new AttachmentConfiguration(0,
                leafReference(), AttachmentLoadPolicy.CLEAR, ResourceStorePolicy.STORE,
                new double[] {Double.NaN, 0.0, 0.0, 1.0}, WriteCoverage.FULL_RANGE, false));
        assertThrows(IllegalArgumentException.class, () -> new AttachmentConfiguration(0,
                ResourceReference.forCollection(4L, List.of()), AttachmentLoadPolicy.LOAD,
                ResourceStorePolicy.STORE, new double[] {}, WriteCoverage.FULL_RANGE, false));
        assertThrows(IllegalArgumentException.class, () -> new AttachmentConfiguration(-2,
                leafReference(), AttachmentLoadPolicy.LOAD, ResourceStorePolicy.STORE,
                new double[] {}, WriteCoverage.FULL_RANGE, false));
        assertThrows(IllegalArgumentException.class, () -> new AttachmentConfiguration(0,
                ResourceReference.forLeaf(new ResourceHandle(1L, 1, 1L, ResourceKind.BUFFER),
                        ResourceRange.createBufferRange(0L, 4L)),
                AttachmentLoadPolicy.LOAD, ResourceStorePolicy.STORE, new double[] {},
                WriteCoverage.FULL_RANGE, false));
    }

    @Test
    void readOnlyDepthAttachmentRequiresLoadStoreAndNoCoverage() {
        AttachmentConfiguration readOnlyDepth = new AttachmentConfiguration(-1, leafReference(),
                AttachmentLoadPolicy.LOAD, ResourceStorePolicy.STORE, new double[] {},
                WriteCoverage.NO_DEFINED_CONTENT, true);
        assertTrue(readOnlyDepth.isReadOnly());
        assertTrue(readOnlyDepth.isDepthStencilSlot());

        assertThrows(IllegalArgumentException.class, () -> new AttachmentConfiguration(-1,
                leafReference(), AttachmentLoadPolicy.LOAD, ResourceStorePolicy.STORE,
                new double[] {0.5, 0.0}, WriteCoverage.NO_DEFINED_CONTENT, true));
        assertThrows(IllegalArgumentException.class, () -> new AttachmentConfiguration(-1,
                leafReference(), AttachmentLoadPolicy.CLEAR, ResourceStorePolicy.STORE,
                new double[] {1.5, 0.0}, WriteCoverage.FULL_RANGE, false));
    }

    @Test
    void attachmentSetRequiresContiguousSlotsAndConsistentArea() {
        PassAttachmentConfiguration configuration = new PassAttachmentConfiguration(
                List.of(colorAttachment(1), colorAttachment(0)), null, new RenderArea(0, 0, 8, 8));

        assertEquals(2, configuration.getColorAttachments().size());
        assertEquals(0, configuration.getColorAttachments().get(0).getColorAttachmentSlot());
        assertTrue(configuration.getDepthStencilAttachment().isEmpty());
        assertEquals(new RenderArea(0, 0, 8, 8), configuration.getRenderArea().orElseThrow());
        assertTrue(configuration.hasAttachments());
        assertTrue(configuration.hasOnlyAttachmentUsage());

        assertThrows(IllegalArgumentException.class, () -> new PassAttachmentConfiguration(
                List.of(colorAttachment(0), colorAttachment(2)), null, new RenderArea(0, 0, 8, 8)));
        assertThrows(IllegalArgumentException.class, () -> new PassAttachmentConfiguration(
                List.of(), null, new RenderArea(0, 0, 8, 8)));
        assertThrows(IllegalArgumentException.class, () -> new PassAttachmentConfiguration(
                List.of(colorAttachment(0)), null, null));
        assertThrows(IllegalArgumentException.class, () -> new PassAttachmentConfiguration(
                List.of(), colorAttachment(0), new RenderArea(0, 0, 8, 8)));
        assertTrue(new PassAttachmentConfiguration(List.of(), null, null).getColorAttachments()
                .isEmpty());
    }

    @Test
    void preparedScopeNeedsAttachmentsAndPositiveIdentity() {
        PreparedRenderingScope scope = new PreparedRenderingScope(5L,
                new PassAttachmentConfiguration(List.of(colorAttachment(0)), null,
                        new RenderArea(0, 0, 8, 8)));

        assertEquals(5L, scope.getScopeIdentifier());
        assertEquals(1, scope.getAttachmentConfiguration().getColorAttachments().size());
        assertThrows(IllegalArgumentException.class, () -> new PreparedRenderingScope(0L,
                new PassAttachmentConfiguration(List.of(colorAttachment(0)), null,
                        new RenderArea(0, 0, 8, 8))));
        assertThrows(IllegalArgumentException.class, () -> new PreparedRenderingScope(1L,
                new PassAttachmentConfiguration(List.of(), null, null)));
    }

    @Test
    void graphOutputValidatesReadbackUsageAndLeafReference() {
        GraphOutputDeclaration presentationOutput = new GraphOutputDeclaration("worldColor",
                leafReference(), GraphOutputKind.PRESENTATION, ResourceUsage.PRESENT);
        assertEquals("worldColor", presentationOutput.getOutputName());
        assertEquals(GraphOutputKind.PRESENTATION, presentationOutput.getOutputKind());
        assertEquals(ResourceUsage.PRESENT, presentationOutput.getFinalUsage());

        new GraphOutputDeclaration("readback", leafReference(), GraphOutputKind.READBACK,
                ResourceUsage.HOST_READ);
        assertThrows(IllegalArgumentException.class, () -> new GraphOutputDeclaration(" ",
                leafReference(), GraphOutputKind.PRESENTATION, ResourceUsage.PRESENT));
        assertThrows(IllegalArgumentException.class, () -> new GraphOutputDeclaration("output",
                ResourceReference.forCollection(3L, List.of()), GraphOutputKind.PERSISTENT,
                ResourceUsage.STORAGE));
        assertThrows(IllegalArgumentException.class, () -> new GraphOutputDeclaration("readback",
                leafReference(), GraphOutputKind.READBACK, ResourceUsage.TRANSFER_SOURCE));
    }
}
