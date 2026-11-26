package BarriEww.Core.CommandStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Unit tests preserving value semantics of the previously recorded value types. */
class CommandStreamValueSemanticsTests {

    @Test
    void imageFormatResolvesEveryWireValueAndRejectsUnknownOnes() {
        for (CommandStreamImageFormat format : CommandStreamImageFormat.values()) {
            assertEquals(format,
                    CommandStreamImageFormat.fromRawImageFormatValue(
                            format.rawImageFormatValue()));
        }
        /* The neutral swapchain codes a presentation image reports reuse the same wire values. */
        assertEquals(CommandStreamImageFormat.R8G8B8A8_UNORM,
                CommandStreamImageFormat.fromRawImageFormatValue(1));
        assertEquals(CommandStreamImageFormat.B8G8R8A8_UNORM,
                CommandStreamImageFormat.fromRawImageFormatValue(2));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> CommandStreamImageFormat.fromRawImageFormatValue(0));
    }

    @Test
    void depthStateKeepsValueEqualityAndDiagnostics() {
        CommandStreamGraphicsPipelineTableWriter.DepthState first =
                new CommandStreamGraphicsPipelineTableWriter.DepthState(
                        CommandStreamImageFormat.D32_FLOAT, true, true,
                        Optional.of(CommandStreamCompareOperation.LESS));
        CommandStreamGraphicsPipelineTableWriter.DepthState second =
                new CommandStreamGraphicsPipelineTableWriter.DepthState(
                        CommandStreamImageFormat.D32_FLOAT, true, true,
                        Optional.of(CommandStreamCompareOperation.LESS));
        CommandStreamGraphicsPipelineTableWriter.DepthState different =
                new CommandStreamGraphicsPipelineTableWriter.DepthState(
                        CommandStreamImageFormat.D32_FLOAT, false, true,
                        Optional.of(CommandStreamCompareOperation.LESS));

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        assertNotEquals(first, different);
        assertFalse(first.equals(null));
        assertFalse(first.equals("not a depth state"));
        assertEquals(first, first);
        assertTrue(first.toString().startsWith("DepthState["));
        assertEquals(CommandStreamImageFormat.D32_FLOAT, first.depthAttachmentFormat());
        assertTrue(first.isDepthTestEnabled());
        assertTrue(first.isDepthWriteEnabled());
        assertEquals(Optional.of(CommandStreamCompareOperation.LESS),
                first.depthCompareOperation());
    }

    @Test
    void barrierDescriptionsKeepValueEquality() {
        CommandStreamBarrierBatchTableWriter.GlobalBarrierDescription globalFirst =
                new CommandStreamBarrierBatchTableWriter.GlobalBarrierDescription(1L, 2L, 3L, 4L);
        CommandStreamBarrierBatchTableWriter.GlobalBarrierDescription globalSecond =
                new CommandStreamBarrierBatchTableWriter.GlobalBarrierDescription(1L, 2L, 3L, 4L);
        CommandStreamBarrierBatchTableWriter.BufferBarrierDescription buffer =
                new CommandStreamBarrierBatchTableWriter.BufferBarrierDescription(
                        1L, 2L, 3L, 4L, 5, 8L, 16L);
        CommandStreamBarrierBatchTableWriter.ImageBarrierDescription image =
                new CommandStreamBarrierBatchTableWriter.ImageBarrierDescription(
                        1L, 2L, 3L, 4L, 5, 6, 7, 8, 0, 1, 0, 1);

        assertEquals(globalFirst, globalSecond);
        assertEquals(globalFirst.hashCode(), globalSecond.hashCode());
        assertNotEquals(globalFirst, new CommandStreamBarrierBatchTableWriter
                .GlobalBarrierDescription(9L, 2L, 3L, 4L));
        assertEquals(1L, globalFirst.sourceStageMask());
        assertEquals(2L, globalFirst.sourceAccessMask());
        assertEquals(3L, globalFirst.destinationStageMask());
        assertEquals(4L, globalFirst.destinationAccessMask());
        assertTrue(globalFirst.toString().contains("sourceStageMask=1"));
        assertEquals(5, buffer.bufferSlot());
        assertEquals(8L, buffer.byteOffset());
        assertEquals(16L, buffer.byteCount());
        assertEquals(1L, buffer.sourceStageMask());
        assertEquals(2L, buffer.sourceAccessMask());
        assertEquals(3L, buffer.destinationStageMask());
        assertEquals(4L, buffer.destinationAccessMask());
        assertEquals(5, image.imageSlot());
        assertEquals(6, image.aspectMaskValue());
        assertEquals(7, image.oldLayoutValue());
        assertEquals(8, image.newLayoutValue());
        assertEquals(0, image.baseMipLevel());
        assertEquals(1, image.mipLevelCount());
        assertEquals(0, image.baseArrayLayer());
        assertEquals(1, image.arrayLayerCount());
        assertEquals(image, new CommandStreamBarrierBatchTableWriter.ImageBarrierDescription(
                1L, 2L, 3L, 4L, 5, 6, 7, 8, 0, 1, 0, 1));
    }

    @Test
    void attachmentDescriptionKeepsValueEquality() {
        CommandStreamRenderingTemplateTableWriter.AttachmentDescription first =
                new CommandStreamRenderingTemplateTableWriter.AttachmentDescription(1,
                        CommandStreamImageLayout.COLOR_ATTACHMENT,
                        CommandStreamAttachmentLoadOperation.CLEAR,
                        CommandStreamAttachmentStoreOperation.STORE, 0.1f, 0.2f, 0.3f, 1.0f);
        CommandStreamRenderingTemplateTableWriter.AttachmentDescription second =
                new CommandStreamRenderingTemplateTableWriter.AttachmentDescription(1,
                        CommandStreamImageLayout.COLOR_ATTACHMENT,
                        CommandStreamAttachmentLoadOperation.CLEAR,
                        CommandStreamAttachmentStoreOperation.STORE, 0.1f, 0.2f, 0.3f, 1.0f);

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        assertEquals(1, first.imageViewSlot());
        assertEquals(CommandStreamImageLayout.COLOR_ATTACHMENT, first.imageLayout());
        assertEquals(CommandStreamAttachmentLoadOperation.CLEAR, first.loadOperation());
        assertEquals(CommandStreamAttachmentStoreOperation.STORE, first.storeOperation());
        assertEquals(0.1f, first.clearRed(), 0.0f);
        assertEquals(0.2f, first.clearGreen(), 0.0f);
        assertEquals(0.3f, first.clearBlue(), 0.0f);
        assertEquals(1.0f, first.clearAlpha(), 0.0f);
        assertTrue(first.toString().contains("imageViewSlot=1"));
    }
}
