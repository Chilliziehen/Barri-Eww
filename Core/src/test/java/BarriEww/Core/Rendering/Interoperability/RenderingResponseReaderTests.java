package BarriEww.Core.Rendering.Interoperability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Cross-language golden test for the 0.2 failure response fixture. */
class RenderingResponseReaderTests {

    private static final ValueLayout.OfInt m_integer_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfLong m_long_layout =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    @Test
    void committedFailureResponseDecodesHeaderProgressFailureAndDetail() throws Exception {
        MemorySegment response = MemorySegment.ofArray(readFixture());

        RenderingResponseView view = RenderingResponseReader.decode(response);
        assertEquals(RenderingResponseView.m_operation_status_invalid_argument,
                view.getOperationStatus());
        assertFalse(view.isSuccess());
        assertEquals(3L, view.getRequestSequence());
        assertEquals(11L, view.getRuntimeToken());
        assertEquals(0L, view.getSubjectToken());
        assertEquals(1, view.getErrorCode());
        assertEquals(-2, view.getNativeResult());
        assertEquals(128L, view.getErrorByteOffset());
        assertEquals(4, view.getExecutionState());
        assertEquals(7L, view.getLastReceiptSequence());
        assertEquals(5L, view.getFlags());
        assertEquals(3, view.getSections().size());

        RenderingExecutionProgress progress =
                RenderingResponseReader.readExecutionProgress(view);
        assertEquals(4, progress.getState());
        assertEquals(2, progress.getRecordedTaskCount());
        assertEquals(1, progress.getTerminalTaskCount());
        assertEquals(3, progress.getTotalTaskCount());
        assertEquals(5L, progress.getFirstAvailableReceiptSequence());
        assertEquals(7L, progress.getLastAvailableReceiptSequence());
        assertEquals(2, progress.getReturnedReceiptCount());
        assertEquals(96, progress.getRequiredResponseByteCount());
        assertEquals(1L, progress.getFlags());

        RenderingResponseFailure failure = RenderingResponseReader.readFailureContext(view);
        assertEquals(1, failure.getErrorCode());
        assertEquals(1, failure.getPhase());
        assertEquals(21L, failure.getPassIdentifier());
        assertEquals(4L, failure.getCommandIndex());
        assertEquals(-2, failure.getNativeResult());
        assertEquals(5L, failure.getResourceHandle().getRegistryIdentifier());
        assertEquals(3, failure.getResourceHandle().getSlotIndex());
        assertEquals(9L, failure.getResourceHandle().getSlotGeneration());
        assertEquals(ResourceKind.IMAGE, failure.getResourceHandle().getResourceKind());

        assertEquals("realizeFrame\nmissing section",
                RenderingResponseReader.readDetailText(view));
    }

    @Test
    void readerRejectsMalformedResponses() throws Exception {
        byte[] fixtureBytes = readFixture();

        assertThrows(RenderingOperationException.class, () -> {
            byte[] mutated = fixtureBytes.clone();
            mutated[0] = 0;
            RenderingResponseReader.decode(MemorySegment.ofArray(mutated));
        });
        assertThrows(RenderingOperationException.class, () -> {
            byte[] mutated = fixtureBytes.clone();
            MemorySegment segment = MemorySegment.ofArray(mutated);
            segment.set(m_integer_layout, 8L, 64);
            RenderingResponseReader.decode(segment);
        });
        assertThrows(RenderingOperationException.class, () -> {
            byte[] mutated = fixtureBytes.clone();
            MemorySegment segment = MemorySegment.ofArray(mutated);
            segment.set(m_long_layout, 16L, mutated.length + 8L);
            RenderingResponseReader.decode(segment);
        });
        assertThrows(RenderingOperationException.class, () -> {
            byte[] mutated = fixtureBytes.clone();
            MemorySegment segment = MemorySegment.ofArray(mutated);
            segment.set(m_integer_layout, 100L, 32);
            RenderingResponseView view = RenderingResponseReader.decode(segment);
            RenderingResponseReader.readExecutionProgress(view);
        });
        assertThrows(RenderingOperationException.class, () -> {
            byte[] mutated = fixtureBytes.clone();
            MemorySegment segment = MemorySegment.ofArray(mutated);
            long detailOffset = segment.get(m_long_layout, 168L);
            segment.set(ValueLayout.JAVA_BYTE, detailOffset + 12L, (byte) 0xFF);
            RenderingResponseView view = RenderingResponseReader.decode(segment);
            RenderingResponseReader.readDetailText(view);
        });
        assertThrows(RenderingOperationException.class, () -> {
            byte[] mutated = fixtureBytes.clone();
            MemorySegment segment = MemorySegment.ofArray(mutated);
            long detailOffset = segment.get(m_long_layout, 168L);
            for (int byteIndex = 0; byteIndex <= 12; byteIndex++) {
                segment.set(ValueLayout.JAVA_BYTE, detailOffset + byteIndex, (byte) 'x');
            }
            RenderingResponseView view = RenderingResponseReader.decode(segment);
            RenderingResponseReader.readDetailText(view);
        });
    }

    @Test
    void readerRejectsDuplicateOrDescendingSections() throws Exception {
        byte[] fixtureBytes = readFixture();
        MemorySegment segment = MemorySegment.ofArray(fixtureBytes.clone());
        segment.set(m_integer_layout, 128L, 102);
        assertThrows(RenderingOperationException.class,
                () -> RenderingResponseReader.decode(segment));
        assertTrue(fixtureBytes.length == 352);
    }

    @Test
    void committedCreateResponseDecodesDeviceAndFormatCapabilities() throws Exception {
        MemorySegment response = MemorySegment.ofArray(readTestData(
                "RuntimeCreateResponseVersionOne.bin"));

        RenderingResponseView view = RenderingResponseReader.decode(response);
        assertTrue(view.isSuccess());
        assertEquals(1L, view.getRequestSequence());
        assertEquals(11L, view.getRuntimeToken());
        assertEquals(RenderingResponseView.m_no_error_byte_offset,
                view.getErrorByteOffset());
        assertEquals("createRuntime\nok", RenderingResponseReader.readDetailText(view));

        RenderingDeviceCapabilities capabilities =
                RenderingResponseReader.readDeviceCapabilities(view);
        assertEquals(7L, capabilities.getDeviceGeneration());
        assertEquals(1, capabilities.getGraphicsQueueIdentifier());
        assertEquals(16384, capabilities.getMaximumImageDimension());
        assertEquals(3L, capabilities.getGraphicsQueueOperationBits());
        assertEquals(8, capabilities.getMaximumColorAttachmentCount());
        assertEquals(1L << 30, capabilities.getMaximumStorageBufferRange());
        assertEquals(256L, capabilities.getUniformBufferOffsetAlignment());
        assertEquals(16L, capabilities.getStorageBufferOffsetAlignment());
        assertEquals(3L, capabilities.getEnabledFeatureMask());
        assertEquals(0, capabilities.getFirstFormat());
        assertEquals(2, capabilities.getFormatCount());

        List<RenderingFormatCapabilities> formats = capabilities.getFormatCapabilities();
        assertEquals(2, formats.size());
        assertEquals(1, formats.get(0).getFormatCode());
        assertEquals(1 | 2 | 4, formats.get(0).getSupportedSampleCountBits());
        assertEquals(1L | 2L, formats.get(0).getSupportedUsageBits());
        assertTrue(formats.get(0).isFilterable());
        assertFalse(formats.get(0).isComparisonSampled());
        assertEquals(5, formats.get(1).getFormatCode());
        assertEquals(4L, formats.get(1).getSupportedUsageBits());
        assertFalse(formats.get(1).isFilterable());
        assertTrue(formats.get(1).isComparisonSampled());

        /* The compiler-facing value carries the same numbers and the enabled feature bits. */
        BarriEww.Core.Rendering.Foundation.DeviceCapabilities deviceCapabilities =
                capabilities.toDeviceCapabilities();
        assertEquals(7L, deviceCapabilities.getDeviceGeneration());
        assertEquals(16384, deviceCapabilities.getMaximumImageDimension());
        assertEquals(8, deviceCapabilities.getMaximumColorAttachmentCount());
        assertTrue(deviceCapabilities.isDynamicRenderingEnabled());
        assertTrue(deviceCapabilities.isSynchronizationTwoEnabled());
        assertFalse(deviceCapabilities.isBufferDeviceAddressEnabled());
        assertFalse(deviceCapabilities.isDescriptorIndexingEnabled());
        assertFalse(deviceCapabilities.isTimelineSemaphoreEnabled());
        assertFalse(deviceCapabilities.isRayTracingEnabled());
        assertEquals(2, deviceCapabilities.getFormatCapabilities().size());
        assertEquals(4L, deviceCapabilities.getFormatCapabilities().get(5)
                .getSupportedUsageBits());
    }

    @Test
    void readerRejectsIncoherentCapabilityRecords() throws Exception {
        byte[] fixtureBytes = readTestData("RuntimeCreateResponseVersionOne.bin");
        assertThrows(RenderingOperationException.class, () -> {
            byte[] mutated = fixtureBytes.clone();
            MemorySegment segment = MemorySegment.ofArray(mutated);
            segment.set(m_integer_layout, 276L, 3);
            RenderingResponseReader.readDeviceCapabilities(
                    RenderingResponseReader.decode(segment));
        });
        assertThrows(RenderingOperationException.class, () -> {
            byte[] mutated = fixtureBytes.clone();
            MemorySegment segment = MemorySegment.ofArray(mutated);
            segment.set(m_integer_layout, 336L, 9);
            RenderingResponseReader.readDeviceCapabilities(
                    RenderingResponseReader.decode(segment));
        });
        assertThrows(RenderingOperationException.class, () -> {
            byte[] mutated = fixtureBytes.clone();
            MemorySegment segment = MemorySegment.ofArray(mutated);
            segment.set(m_integer_layout, 340L, 16);
            RenderingResponseReader.readFormatCapabilities(
                    RenderingResponseReader.decode(segment));
        });
    }

    @Test
    void committedPartialSubmissionResponseDecodesProgressReceiptsAndUses() throws Exception {
        MemorySegment response = MemorySegment.ofArray(readTestData(
                "PartialSubmissionResponseVersionOne.bin"));

        RenderingResponseView view = RenderingResponseReader.decode(response);
        assertEquals(RenderingResponseView.m_operation_status_not_ready, view.getOperationStatus());
        assertEquals(2L, view.getRequestSequence());
        assertEquals(44L, view.getSubjectToken());
        assertEquals(1, view.getExecutionState());
        assertEquals(2L, view.getLastReceiptSequence());
        assertEquals(1L, view.getFlags());
        assertEquals("pollExecution\nready", RenderingResponseReader.readDetailText(view));

        List<RenderingSubmissionReceipt> receipts =
                RenderingResponseReader.readSubmissionReceipts(view);
        assertEquals(2, receipts.size());
        assertEquals(1L, receipts.get(0).getReceiptSequence());
        assertEquals(100L, receipts.get(0).getBatchIdentifier());
        assertEquals(7L, receipts.get(0).getCompletionToken().getDeviceGeneration());
        assertEquals(1, receipts.get(0).getCompletionToken().getQueueIdentifier());
        assertEquals(11L, receipts.get(0).getCompletionToken().getSubmissionSequence());
        assertEquals(11L, receipts.get(0).getExecutionIdentity().getGraphIdentifier());
        assertEquals(14L, receipts.get(0).getExecutionIdentity().getViewIdentifier());
        assertEquals(0, receipts.get(0).getFirstUse());
        assertEquals(1, receipts.get(0).getUseCount());
        assertEquals(2L, receipts.get(1).getReceiptSequence());
        assertEquals(1, receipts.get(1).getFirstUse());

        List<RenderingSubmittedResourceUse> uses =
                RenderingResponseReader.readSubmittedResourceUses(view);
        assertEquals(2, uses.size());
        assertEquals(5L, uses.get(0).getResourceHandle().getRegistryIdentifier());
        assertEquals(ResourceKind.IMAGE, uses.get(0).getResourceHandle().getResourceKind());
        assertTrue(uses.get(0).getResourceRange().getRangeKind()
                == BarriEww.Core.Rendering.Foundation.ResourceRangeKind.IMAGE_SUBRESOURCE);
        assertEquals(BarriEww.Core.Rendering.Foundation.AccessMode.READ,
                uses.get(0).getAccessMode());
        assertEquals(21L, uses.get(0).getBackingIdentifier());
        assertEquals(22L, uses.get(0).getBackingGeneration());
        assertEquals(ResourceKind.BUFFER, uses.get(1).getResourceHandle().getResourceKind());
        assertEquals(BarriEww.Core.Rendering.Foundation.AccessMode.WRITE,
                uses.get(1).getAccessMode());
        assertEquals(24L, uses.get(1).getBackingGeneration());

        assertTrue(RenderingResponseReader.readResolvedResources(view).isEmpty());
        assertTrue(RenderingResponseReader.readResolvedMaterials(view).isEmpty());
        assertTrue(RenderingResponseReader.readPresentationOutcome(view).isEmpty());
    }

    @Test
    void readerRejectsIncoherentReceiptTables() throws Exception {
        byte[] fixtureBytes = readTestData("PartialSubmissionResponseVersionOne.bin");
        assertThrows(RenderingOperationException.class, () -> {
            byte[] mutated = fixtureBytes.clone();
            MemorySegment segment = MemorySegment.ofArray(mutated);
            segment.set(m_long_layout, 288L, 2L);
            RenderingResponseReader.readSubmissionReceipts(
                    RenderingResponseReader.decode(segment));
        });
        assertThrows(RenderingOperationException.class, () -> {
            byte[] mutated = fixtureBytes.clone();
            MemorySegment segment = MemorySegment.ofArray(mutated);
            segment.set(m_integer_layout, 384L + 72L, 5);
            RenderingResponseReader.readSubmissionReceipts(
                    RenderingResponseReader.decode(segment));
        });
        assertThrows(RenderingOperationException.class, () -> {
            byte[] mutated = fixtureBytes.clone();
            MemorySegment segment = MemorySegment.ofArray(mutated);
            segment.set(m_integer_layout, 256L, 1);
            RenderingResponseReader.readSubmissionReceipts(
                    RenderingResponseReader.decode(segment));
        });
        assertThrows(RenderingOperationException.class, () -> {
            byte[] mutated = fixtureBytes.clone();
            MemorySegment segment = MemorySegment.ofArray(mutated);
            segment.set(m_integer_layout, 480L + 72L, 9);
            RenderingResponseReader.readSubmittedResourceUses(
                    RenderingResponseReader.decode(segment));
        });
    }

    @Test
    void committedReadbackResponseReturnsExactBytes() throws Exception {
        MemorySegment response = MemorySegment.ofArray(readTestData(
                "ReadbackResponseVersionOne.bin"));

        RenderingResponseView view = RenderingResponseReader.decode(response);
        assertTrue(view.isSuccess());
        assertEquals("readCompletedOutput\nok",
                RenderingResponseReader.readDetailText(view));
        assertEquals(2, RenderingResponseReader.readExecutionProgress(view).getState());

        byte[] readbackBytes = RenderingResponseReader.readReadbackBytes(view, 16);
        assertEquals(16, readbackBytes.length);
        for (byte readbackByte : readbackBytes) {
            assertEquals((byte) 0xAB, readbackByte);
        }

        assertThrows(RenderingOperationException.class,
                () -> RenderingResponseReader.readReadbackBytes(view, 15));
        assertThrows(RenderingOperationException.class,
                () -> RenderingResponseReader.readReadbackBytes(view, 0));
    }

    @Test
    void readerRejectsReadbackResponseWithoutDataSection() throws Exception {
        byte[] fixtureBytes = readTestData("ReadbackResponseVersionOne.bin");
        MemorySegment segment = MemorySegment.ofArray(fixtureBytes.clone());
        segment.set(m_integer_layout, 96L, 102);
        segment.set(m_integer_layout, 128L, 106);
        segment.set(m_integer_layout, 160L, 108);
        RenderingResponseView view = RenderingResponseReader.decode(segment);
        assertThrows(RenderingOperationException.class,
                () -> RenderingResponseReader.readReadbackBytes(view, 16));
    }

    private static byte[] readFixture() throws Exception {
        return readTestData("ExecutionFailureResponseVersionOne.bin");
    }

    private static byte[] readTestData(String fileName) throws Exception {
        String testDataDirectory = System.getProperty("barrieww.testDataDirectory");
        Path fixturePath = Path.of(testDataDirectory, "RenderingProtocol", fileName);
        assertTrue(Files.isRegularFile(fixturePath), "Missing fixture: " + fixturePath);
        return Files.readAllBytes(fixturePath);
    }
}
