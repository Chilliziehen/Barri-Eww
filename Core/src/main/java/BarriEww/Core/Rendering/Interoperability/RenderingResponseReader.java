package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * @note ThreadSafety: Stateless; every call validates the borrowed response before decoding it.
 * Decodes the 0.2 response envelope and its progress, failure and detail records. The reader never
 * turns a malformed or failed response into a success value, and never trusts a header field the
 * directory does not agree with.
 */
public final class RenderingResponseReader {
    private static final ValueLayout.OfInt m_integer_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(java.nio.ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfLong m_long_layout =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(java.nio.ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfShort m_short_layout =
            ValueLayout.JAVA_SHORT_UNALIGNED.withOrder(java.nio.ByteOrder.LITTLE_ENDIAN);

    private static final int m_execution_progress_stride = 64;
    private static final int m_failure_context_stride = 64;
    private static final int m_detail_text_maximum_byte_count = 4096;
    private static final int m_operation_name_maximum_byte_count = 128;

    private RenderingResponseReader() {
    }

    /**
     * @param MemorySegment response Borrowed response buffer
     * @return RenderingResponseView Validated response view
     * @throws RenderingOperationException When the header, the directory or a payload is invalid
     */
    public static RenderingResponseView decode(MemorySegment response)
            throws RenderingOperationException {
        if (response == null || response.byteSize() < RenderingResponseView.m_header_byte_size) {
            throw failure("response is smaller than the header");
        }
        if (response.get(m_integer_layout, 0L) != RenderingResponseView.m_response_magic) {
            throw failure("response magic is not BERO");
        }
        if (response.get(m_short_layout, 4L) != 1
                || response.get(m_short_layout, 6L) != 0) {
            throw failure("unsupported response version");
        }
        if (response.get(m_integer_layout, 8L) != RenderingResponseView.m_header_byte_size) {
            throw failure("unexpected response header byte size");
        }
        long totalByteSize = response.get(m_long_layout, 16L);
        if (totalByteSize < RenderingResponseView.m_header_byte_size
                || totalByteSize > response.byteSize()) {
            throw failure("response total byte size is inconsistent with the buffer");
        }
        if (response.get(m_long_layout, 64L) != RenderingResponseView.m_header_byte_size) {
            throw failure("response directory offset must equal the header size");
        }
        int sectionCount = response.get(m_integer_layout, 72L);
        if (sectionCount < 0) {
            throw failure("response section count must not be negative");
        }
        long directoryEnd = RenderingResponseView.m_header_byte_size
                + (long) sectionCount * RenderingResponseView.m_section_entry_byte_size;
        if (directoryEnd > totalByteSize) {
            throw failure("response section directory leaves the envelope");
        }
        List<RenderingResponseView.SectionEntry> sections = new ArrayList<>(sectionCount);
        int previousType = 0;
        for (int sectionIndex = 0; sectionIndex < sectionCount; sectionIndex++) {
            long entryOffset = RenderingResponseView.m_header_byte_size
                    + (long) sectionIndex * RenderingResponseView.m_section_entry_byte_size;
            int type = response.get(m_integer_layout, entryOffset);
            int stride = response.get(m_integer_layout, entryOffset + 4L);
            long byteOffset = response.get(m_long_layout, entryOffset + 8L);
            long elementCount = response.get(m_long_layout, entryOffset + 16L);
            long byteSize = response.get(m_long_layout, entryOffset + 24L);
            if (type == 0 || type <= previousType) {
                throw failure("response sections must be strictly ascending and unique");
            }
            previousType = type;
            if (stride <= 0 || elementCount < 0L || byteSize < 0L) {
                throw failure("response section stride and counts must be positive or zero");
            }
            long expectedByteSize;
            try {
                expectedByteSize = Math.multiplyExact((long) stride, elementCount);
            } catch (ArithmeticException overflow) {
                throw failure("response section byte size overflows");
            }
            if (expectedByteSize != byteSize) {
                throw failure("response section byte size differs from stride times count");
            }
            if (byteSize != 0L) {
                if (byteOffset < directoryEnd || byteOffset > totalByteSize
                        || byteSize > totalByteSize - byteOffset) {
                    throw failure("response section payload leaves the envelope");
                }
            }
            sections.add(new RenderingResponseView.SectionEntry(type, stride, byteOffset,
                    elementCount, byteSize));
        }
        for (int firstIndex = 0; firstIndex < sections.size(); firstIndex++) {
            for (int secondIndex = firstIndex + 1; secondIndex < sections.size(); secondIndex++) {
                RenderingResponseView.SectionEntry first = sections.get(firstIndex);
                RenderingResponseView.SectionEntry second = sections.get(secondIndex);
                long firstEnd = first.getByteOffset() + first.getByteSize();
                long secondEnd = second.getByteOffset() + second.getByteSize();
                if (first.getByteSize() != 0L && second.getByteSize() != 0L
                        && first.getByteOffset() < secondEnd
                        && second.getByteOffset() < firstEnd) {
                    throw failure("response section payloads must not overlap");
                }
            }
        }
        return new RenderingResponseView(response, response.get(m_integer_layout, 12L),
                response.get(m_long_layout, 24L), response.get(m_long_layout, 32L),
                response.get(m_long_layout, 40L), response.get(m_integer_layout, 48L),
                response.get(m_integer_layout, 52L), response.get(m_long_layout, 56L),
                response.get(m_integer_layout, 76L), response.get(m_long_layout, 80L),
                response.get(m_long_layout, 88L), sections);
    }

    /**
     * @param RenderingResponseView view Validated response view
     * @return RenderingExecutionProgress Progress record
     * @throws RenderingOperationException When the record is absent or malformed
     */
    public static RenderingExecutionProgress readExecutionProgress(RenderingResponseView view)
            throws RenderingOperationException {
        MemorySegment payload = requireSingleRecord(view,
                RenderingResponseView.m_section_execution_progress, m_execution_progress_stride);
        return new RenderingExecutionProgress(payload.get(m_integer_layout, 0L),
                payload.get(m_integer_layout, 4L), payload.get(m_integer_layout, 8L),
                payload.get(m_integer_layout, 12L), payload.get(m_long_layout, 16L),
                payload.get(m_long_layout, 24L), payload.get(m_integer_layout, 32L),
                payload.get(m_integer_layout, 36L), payload.get(m_long_layout, 40L));
    }

    /**
     * @param RenderingResponseView view Validated response view
     * @return RenderingResponseFailure Failure record
     * @throws RenderingOperationException When the record is absent or malformed
     */
    public static RenderingResponseFailure readFailureContext(RenderingResponseView view)
            throws RenderingOperationException {
        MemorySegment payload = requireSingleRecord(view,
                RenderingResponseView.m_section_failure_context, m_failure_context_stride);
        long registryIdentifier = payload.get(m_long_layout, 32L);
        int slotIndex = payload.get(m_integer_layout, 40L);
        int kindCode = payload.get(m_integer_layout, 44L);
        long slotGeneration = payload.get(m_long_layout, 48L);
        ResourceHandle resourceHandle;
        try {
            resourceHandle = new ResourceHandle(registryIdentifier, slotIndex, slotGeneration,
                    ResourceKind.fromProtocolCode(kindCode));
        } catch (IllegalArgumentException invalidHandle) {
            throw failure("failure context resource handle is outside its domain");
        }
        return new RenderingResponseFailure(payload.get(m_integer_layout, 0L),
                payload.get(m_integer_layout, 4L), payload.get(m_long_layout, 8L),
                payload.get(m_long_layout, 16L), payload.get(m_integer_layout, 24L),
                resourceHandle);
    }

    /**
     * @param RenderingResponseView view Validated response view
     * @return String Decoded UTF-8 detail text, operation name and detail separated by one newline
     * @throws RenderingOperationException When the text is absent, too long or not valid UTF-8
     */
    public static String readDetailText(RenderingResponseView view)
            throws RenderingOperationException {
        var section = view.findSection(RenderingResponseView.m_section_detail_text);
        if (section.isEmpty()) {
            throw failure("detail text section is required");
        }
        long byteSize = section.get().getByteSize();
        if (byteSize == 0L || byteSize > m_detail_text_maximum_byte_count) {
            throw failure("detail text leaves its byte budget");
        }
        MemorySegment payload = view.payloadOf(section.get());
        byte[] detailBytes = new byte[(int) byteSize];
        for (int byteIndex = 0; byteIndex < detailBytes.length; byteIndex++) {
            detailBytes[byteIndex] = payload.get(ValueLayout.JAVA_BYTE, byteIndex);
        }
        String detailText;
        try {
            detailText = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(detailBytes)).toString();
        } catch (CharacterCodingException invalidText) {
            throw failure("detail text is not valid UTF-8");
        }
        int newlineIndex = detailText.indexOf('\n');
        if (newlineIndex <= 0 || newlineIndex > m_operation_name_maximum_byte_count) {
            throw failure("detail text must start with one bounded operation name");
        }
        return detailText;
    }

    private static MemorySegment requireSingleRecord(RenderingResponseView view, int sectionType,
                                                    int expectedStride)
            throws RenderingOperationException {
        var section = view.findSection(sectionType);
        if (section.isEmpty()) {
            throw failure("response section " + sectionType + " is required");
        }
        if (section.get().getStride() != expectedStride
                || section.get().getElementCount() != 1L) {
            throw failure("response section " + sectionType + " has an unexpected layout");
        }
        return view.payloadOf(section.get());
    }

    private static RenderingOperationException failure(String detail) {
        return new RenderingOperationException(new RenderingFailure(
                RenderingErrorCode.INVALID_ARGUMENT, null, 0L, null, "responseReader", detail,
                null));
    }
}
