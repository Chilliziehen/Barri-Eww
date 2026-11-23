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

    private static byte[] readFixture() throws Exception {
        String testDataDirectory = System.getProperty("barrieww.testDataDirectory");
        Path fixturePath = Path.of(testDataDirectory, "RenderingProtocol",
                "ExecutionFailureResponseVersionOne.bin");
        assertTrue(Files.isRegularFile(fixturePath), "Missing fixture: " + fixturePath);
        return Files.readAllBytes(fixturePath);
    }
}
