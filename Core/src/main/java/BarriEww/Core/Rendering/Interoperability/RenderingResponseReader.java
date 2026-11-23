package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.CompletionToken;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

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
    private static final int m_resolved_resource_stride = 112;
    private static final int m_resolved_material_stride = 48;
    private static final int m_submission_receipt_stride = 96;
    private static final int m_submitted_resource_use_stride = 96;
    private static final int m_presentation_outcome_stride = 32;
    private static final int m_device_capabilities_stride = 128;
    private static final int m_format_capabilities_stride = 32;
    private static final int m_defined_sample_count_bits = 1 | 2 | 4 | 8;
    private static final long m_defined_queue_operation_bits = 1L | 2L | 4L;
    private static final long m_defined_usage_bits = 1L | 2L | 4L | 8L | 16L | 32L | 64L | 128L
            | 256L | 512L | 1024L | 2048L | 4096L | 8192L;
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

    /**
     * @param RenderingResponseView view Validated response view
     * @return RenderingDeviceCapabilities Enabled capabilities with their format table
     * @throws RenderingOperationException When the record is absent, malformed or disagrees with
     *         the format table
     */
    public static RenderingDeviceCapabilities readDeviceCapabilities(RenderingResponseView view)
            throws RenderingOperationException {
        MemorySegment payload = requireSingleRecord(view,
                RenderingResponseView.m_section_device_capabilities, m_device_capabilities_stride);
        long deviceGeneration = payload.get(m_long_layout, 0L);
        int graphicsQueueIdentifier = payload.get(m_integer_layout, 8L);
        int maximumImageDimension = payload.get(m_integer_layout, 12L);
        long queueOperationBits = payload.get(m_long_layout, 16L);
        int maximumColorAttachmentCount = payload.get(m_integer_layout, 24L);
        int reservedLow = payload.get(m_integer_layout, 28L);
        long maximumStorageBufferRange = payload.get(m_long_layout, 32L);
        long uniformBufferOffsetAlignment = payload.get(m_long_layout, 40L);
        long storageBufferOffsetAlignment = payload.get(m_long_layout, 48L);
        long enabledFeatureMask = payload.get(m_long_layout, 56L);
        int firstFormat = payload.get(m_integer_layout, 64L);
        int formatCount = payload.get(m_integer_layout, 68L);
        if (deviceGeneration <= 0L || graphicsQueueIdentifier < 0 || maximumImageDimension <= 0
                || maximumColorAttachmentCount < 0 || reservedLow != 0
                || maximumStorageBufferRange <= 0L || uniformBufferOffsetAlignment <= 0L
                || storageBufferOffsetAlignment <= 0L || firstFormat != 0
                || formatCount < 0) {
            throw failure("device capabilities are outside their domain");
        }
        if ((queueOperationBits & ~m_defined_queue_operation_bits) != 0L) {
            throw failure("device capabilities carry unknown queue operation bits");
        }
        for (long byteOffset = 0L; byteOffset < 56L; byteOffset++) {
            if (payload.get(ValueLayout.JAVA_BYTE, 72L + byteOffset) != 0) {
                throw failure("device capabilities reserved words must be zero");
            }
        }
        List<RenderingFormatCapabilities> formats = readFormatCapabilities(view);
        if (formats.size() != formatCount) {
            throw failure("device capabilities format count differs from the format table");
        }
        return new RenderingDeviceCapabilities(deviceGeneration, graphicsQueueIdentifier,
                maximumImageDimension, queueOperationBits, maximumColorAttachmentCount,
                maximumStorageBufferRange, uniformBufferOffsetAlignment,
                storageBufferOffsetAlignment, enabledFeatureMask, firstFormat, formatCount,
                formats);
    }

    /**
     * @param RenderingResponseView view Validated response view
     * @return List<RenderingFormatCapabilities> Immutable format table; empty when absent
     * @throws RenderingOperationException When a format record is malformed or not unique
     */
    public static List<RenderingFormatCapabilities> readFormatCapabilities(
            RenderingResponseView view) throws RenderingOperationException {
        var section = view.findSection(RenderingResponseView.m_section_format_capabilities);
        if (section.isEmpty()) {
            return List.of();
        }
        if (section.get().getStride() != m_format_capabilities_stride) {
            throw failure("format capabilities section has an unexpected layout");
        }
        long elementCount = section.get().getElementCount();
        if (elementCount <= 0L || elementCount > 256L) {
            throw failure("format capabilities leave their table budget");
        }
        MemorySegment payload = view.payloadOf(section.get());
        List<RenderingFormatCapabilities> formats = new ArrayList<>((int) elementCount);
        for (int formatIndex = 0; formatIndex < elementCount; formatIndex++) {
            long rowBase = (long) formatIndex * m_format_capabilities_stride;
            int formatCode = payload.get(m_integer_layout, rowBase);
            int sampleCountBits = payload.get(m_integer_layout, rowBase + 4L);
            long usageBits = payload.get(m_long_layout, rowBase + 8L);
            int filterable = payload.get(m_integer_layout, rowBase + 16L);
            int comparisonSampled = payload.get(m_integer_layout, rowBase + 20L);
            if (formatCode < 1 || formatCode > 7) {
                throw failure("format capabilities carry an unassigned neutral format");
            }
            if ((sampleCountBits & ~m_defined_sample_count_bits) != 0) {
                throw failure("format capabilities carry unknown sample count bits");
            }
            if (usageBits != 0L && (usageBits & ~m_defined_usage_bits) != 0L) {
                throw failure("format capabilities carry unknown usage bits");
            }
            if ((filterable != 0 && filterable != 1)
                    || (comparisonSampled != 0 && comparisonSampled != 1)) {
                throw failure("format capabilities booleans must be zero or one");
            }
            if (payload.get(m_long_layout, rowBase + 24L) != 0L) {
                throw failure("format capabilities reserved words must be zero");
            }
            for (int earlierIndex = 0; earlierIndex < formatIndex; earlierIndex++) {
                if (formats.get(earlierIndex).getFormatCode() == formatCode) {
                    throw failure("format capabilities must name each format once");
                }
            }
            formats.add(new RenderingFormatCapabilities(formatCode, sampleCountBits, usageBits,
                    filterable == 1, comparisonSampled == 1));
        }
        return List.copyOf(formats);
    }

    /**
     * @param RenderingResponseView view Validated response view
     * @return List<RenderingResolvedResource> Immutable realized resource table; empty when absent
     * @throws RenderingOperationException When a record is malformed
     */
    public static List<RenderingResolvedResource> readResolvedResources(
            RenderingResponseView view) throws RenderingOperationException {
        MemorySegment payload = requireTable(view,
                RenderingResponseView.m_section_resolved_resources, m_resolved_resource_stride);
        List<RenderingResolvedResource> resources = new ArrayList<>(
                (int) (payload.byteSize() / m_resolved_resource_stride));
        for (long rowBase = 0L; rowBase < payload.byteSize();
             rowBase += m_resolved_resource_stride) {
            ResourceHandle handle = decodeResourceHandle(payload, rowBase);
            ResourceRange range = decodeResourceRange(payload, rowBase + 32L);
            long backingIdentifier = payload.get(m_long_layout, rowBase + 72L);
            long backingGeneration = payload.get(m_long_layout, rowBase + 80L);
            long capabilityMask = payload.get(m_long_layout, rowBase + 88L);
            long tableEntryIdentifier = payload.get(m_long_layout, rowBase + 96L);
            if (backingIdentifier <= 0L || backingGeneration <= 0L
                    || payload.get(m_long_layout, rowBase + 104L) != 0L) {
                throw failure("resolved resource identity or reserved words are invalid");
            }
            resources.add(new RenderingResolvedResource(handle, range, backingIdentifier,
                    backingGeneration, capabilityMask, tableEntryIdentifier));
        }
        return List.copyOf(resources);
    }

    /**
     * @param RenderingResponseView view Validated response view
     * @return List<RenderingResolvedMaterial> Immutable material table; empty when absent
     * @throws RenderingOperationException When a record is malformed or a selection repeats
     */
    public static List<RenderingResolvedMaterial> readResolvedMaterials(
            RenderingResponseView view) throws RenderingOperationException {
        MemorySegment payload = requireTable(view,
                RenderingResponseView.m_section_resolved_materials, m_resolved_material_stride);
        List<RenderingResolvedMaterial> materials = new ArrayList<>(
                (int) (payload.byteSize() / m_resolved_material_stride));
        for (long rowBase = 0L; rowBase < payload.byteSize();
             rowBase += m_resolved_material_stride) {
            long selectionIdentifier = payload.get(m_long_layout, rowBase);
            long bindingPlanIdentifier = payload.get(m_long_layout, rowBase + 8L);
            long pipelineIdentifier = payload.get(m_long_layout, rowBase + 16L);
            long parameterEntryIdentifier = payload.get(m_long_layout, rowBase + 24L);
            long interfaceVersion = payload.get(m_long_layout, rowBase + 32L);
            int bindingIndex = payload.get(m_integer_layout, rowBase + 40L);
            if (selectionIdentifier <= 0L || bindingPlanIdentifier <= 0L
                    || pipelineIdentifier <= 0L || interfaceVersion <= 0L || bindingIndex < 0
                    || payload.get(m_integer_layout, rowBase + 44L) != 0) {
                throw failure("resolved material identity or reserved words are invalid");
            }
            for (RenderingResolvedMaterial earlierMaterial : materials) {
                if (earlierMaterial.getSelectionIdentifier() == selectionIdentifier) {
                    throw failure("resolved materials must name each selection once");
                }
            }
            materials.add(new RenderingResolvedMaterial(selectionIdentifier,
                    bindingPlanIdentifier, pipelineIdentifier, parameterEntryIdentifier,
                    interfaceVersion, bindingIndex));
        }
        return List.copyOf(materials);
    }

    /**
     * @param RenderingResponseView view Validated response view
     * @return List<RenderingSubmissionReceipt> Immutable receipt table; empty when absent
     * @throws RenderingOperationException When sequences are not strictly increasing or a use
     *         window leaves the submitted use table
     */
    public static List<RenderingSubmissionReceipt> readSubmissionReceipts(
            RenderingResponseView view) throws RenderingOperationException {
        MemorySegment payload = requireTable(view,
                RenderingResponseView.m_section_submission_receipts,
                m_submission_receipt_stride);
        long submittedUseCount = 0L;
        var usesSection = view.findSection(RenderingResponseView.m_section_submitted_resource_uses);
        if (usesSection.isPresent()) {
            submittedUseCount = usesSection.get().getElementCount();
        }
        List<RenderingSubmissionReceipt> receipts = new ArrayList<>(
                (int) (payload.byteSize() / m_submission_receipt_stride));
        long previousSequence = 0L;
        for (long rowBase = 0L; rowBase < payload.byteSize();
             rowBase += m_submission_receipt_stride) {
            long receiptSequence = payload.get(m_long_layout, rowBase);
            long batchIdentifier = payload.get(m_long_layout, rowBase + 8L);
            long deviceGeneration = payload.get(m_long_layout, rowBase + 16L);
            int queueIdentifier = payload.get(m_integer_layout, rowBase + 24L);
            int tokenReserved = payload.get(m_integer_layout, rowBase + 28L);
            long submissionSequence = payload.get(m_long_layout, rowBase + 32L);
            long graphIdentifier = payload.get(m_long_layout, rowBase + 40L);
            long definitionRevision = payload.get(m_long_layout, rowBase + 48L);
            long executionSequence = payload.get(m_long_layout, rowBase + 56L);
            long viewIdentifier = payload.get(m_long_layout, rowBase + 64L);
            int firstUse = payload.get(m_integer_layout, rowBase + 72L);
            int useCount = payload.get(m_integer_layout, rowBase + 76L);
            if (receiptSequence <= previousSequence || batchIdentifier <= 0L || firstUse < 0
                    || useCount < 0 || tokenReserved != 0
                    || payload.get(m_long_layout, rowBase + 80L) != 0L
                    || payload.get(m_long_layout, rowBase + 88L) != 0L) {
                throw failure("submission receipt identity, order or reserved words are invalid");
            }
            if ((long) firstUse + useCount > submittedUseCount) {
                throw failure("submission receipt use window leaves the submitted use table");
            }
            previousSequence = receiptSequence;
            CompletionToken completionToken;
            ExecutionIdentity executionIdentity;
            try {
                completionToken = new CompletionToken(deviceGeneration, queueIdentifier,
                        submissionSequence);
                executionIdentity = new ExecutionIdentity(graphIdentifier, definitionRevision,
                        executionSequence, viewIdentifier);
            } catch (IllegalArgumentException invalidValue) {
                throw failure("submission receipt token or identity is outside its domain");
            }
            receipts.add(new RenderingSubmissionReceipt(receiptSequence, batchIdentifier,
                    completionToken, executionIdentity, firstUse, useCount));
        }
        var progressSection = view.findSection(RenderingResponseView.m_section_execution_progress);
        if (progressSection.isPresent()) {
            RenderingExecutionProgress progress = readExecutionProgress(view);
            if (progress.getReturnedReceiptCount() != receipts.size()) {
                throw failure("returned receipt count differs from the receipt table");
            }
            if (!receipts.isEmpty()
                    && (progress.getFirstAvailableReceiptSequence()
                                != receipts.get(0).getReceiptSequence()
                        || progress.getLastAvailableReceiptSequence()
                                != receipts.get(receipts.size() - 1).getReceiptSequence())) {
                throw failure("progress receipt cursor differs from the receipt table");
            }
        }
        return List.copyOf(receipts);
    }

    /**
     * @param RenderingResponseView view Validated response view
     * @return List<RenderingSubmittedResourceUse> Immutable submitted use table
     * @throws RenderingOperationException When a record is malformed
     */
    public static List<RenderingSubmittedResourceUse> readSubmittedResourceUses(
            RenderingResponseView view) throws RenderingOperationException {
        MemorySegment payload = requireTable(view,
                RenderingResponseView.m_section_submitted_resource_uses,
                m_submitted_resource_use_stride);
        List<RenderingSubmittedResourceUse> uses = new ArrayList<>(
                (int) (payload.byteSize() / m_submitted_resource_use_stride));
        for (long rowBase = 0L; rowBase < payload.byteSize();
             rowBase += m_submitted_resource_use_stride) {
            ResourceHandle handle = decodeResourceHandle(payload, rowBase);
            ResourceRange range = decodeResourceRange(payload, rowBase + 32L);
            int accessModeCode = payload.get(m_integer_layout, rowBase + 72L);
            long backingIdentifier = payload.get(m_long_layout, rowBase + 80L);
            long backingGeneration = payload.get(m_long_layout, rowBase + 88L);
            if (accessModeCode < 1 || accessModeCode > 3
                    || payload.get(m_integer_layout, rowBase + 76L) != 0
                    || backingIdentifier <= 0L || backingGeneration <= 0L) {
                throw failure("submitted resource use is outside its domain");
            }
            uses.add(new RenderingSubmittedResourceUse(handle, range,
                    AccessMode.fromProtocolCode(accessModeCode), backingIdentifier,
                    backingGeneration));
        }
        return List.copyOf(uses);
    }

    /**
     * @param RenderingResponseView view Validated response view
     * @return Optional<RenderingPresentationOutcome> Outcome, or empty when the section is absent
     * @throws RenderingOperationException When the record is malformed
     */
    public static Optional<RenderingPresentationOutcome> readPresentationOutcome(
            RenderingResponseView view) throws RenderingOperationException {
        var section = view.findSection(RenderingResponseView.m_section_presentation_outcome);
        if (section.isEmpty()) {
            return Optional.empty();
        }
        if (section.get().getStride() != m_presentation_outcome_stride
                || section.get().getElementCount() != 1L) {
            throw failure("presentation outcome section has an unexpected layout");
        }
        MemorySegment payload = view.payloadOf(section.get());
        int state = payload.get(m_integer_layout, 0L);
        int submissionAccepted = payload.get(m_integer_layout, 4L);
        if (state < 0 || state > 7 || (submissionAccepted != 0 && submissionAccepted != 1)) {
            throw failure("presentation outcome state or flag is outside its domain");
        }
        return Optional.of(new RenderingPresentationOutcome(state, submissionAccepted == 1,
                payload.get(m_integer_layout, 8L), payload.get(m_integer_layout, 12L),
                payload.get(m_long_layout, 16L), payload.get(m_long_layout, 24L)));
    }

    /**
     * @param RenderingResponseView view Validated response view
     * @param int expectedByteCount Exact number of bytes the caller asked for; positive
     * @return byte[] Owned copy of the readback bytes
     * @throws RenderingOperationException When the section is absent or its size differs
     */
    public static byte[] readReadbackBytes(RenderingResponseView view, int expectedByteCount)
            throws RenderingOperationException {
        if (expectedByteCount <= 0) {
            throw failure("readback byte count must be positive");
        }
        var section = view.findSection(RenderingResponseView.m_section_data_bytes);
        if (section.isEmpty()) {
            throw failure("readback response has no data section");
        }
        var dataSection = section.get();
        if (dataSection.getStride() != 1
                || dataSection.getByteSize() != expectedByteCount) {
            throw failure("readback response data size differs from the requested byte count");
        }
        MemorySegment payload = view.payloadOf(dataSection);
        byte[] bytes = new byte[expectedByteCount];
        for (int byteIndex = 0; byteIndex < expectedByteCount; byteIndex++) {
            bytes[byteIndex] = payload.get(ValueLayout.JAVA_BYTE, byteIndex);
        }
        return bytes;
    }

    private static MemorySegment requireTable(RenderingResponseView view, int sectionType,
                                             int expectedStride)
            throws RenderingOperationException {
        var section = view.findSection(sectionType);
        if (section.isEmpty()) {
            return MemorySegment.NULL;
        }
        if (section.get().getStride() != expectedStride) {
            throw failure("response table " + sectionType + " has an unexpected layout");
        }
        return view.payloadOf(section.get());
    }

    private static ResourceHandle decodeResourceHandle(MemorySegment payload, long rowBase)
            throws RenderingOperationException {
        long registryIdentifier = payload.get(m_long_layout, rowBase);
        int slotIndex = payload.get(m_integer_layout, rowBase + 8L);
        int kindCode = payload.get(m_integer_layout, rowBase + 12L);
        long slotGeneration = payload.get(m_long_layout, rowBase + 16L);
        if (payload.get(m_long_layout, rowBase + 24L) != 0L) {
            throw failure("resource handle reserved words must be zero");
        }
        try {
            return new ResourceHandle(registryIdentifier, slotIndex, slotGeneration,
                    ResourceKind.fromProtocolCode(kindCode));
        } catch (IllegalArgumentException invalidHandle) {
            throw failure("resource handle is outside its domain");
        }
    }

    private static ResourceRange decodeResourceRange(MemorySegment payload, long rowBase)
            throws RenderingOperationException {
        int kindCode = payload.get(m_integer_layout, rowBase);
        int aspectMask = payload.get(m_integer_layout, rowBase + 4L);
        int baseMip = payload.get(m_integer_layout, rowBase + 8L);
        int mipCount = payload.get(m_integer_layout, rowBase + 12L);
        int baseLayer = payload.get(m_integer_layout, rowBase + 16L);
        int layerCount = payload.get(m_integer_layout, rowBase + 20L);
        long byteOffset = payload.get(m_long_layout, rowBase + 24L);
        long byteLength = payload.get(m_long_layout, rowBase + 32L);
        try {
            if (kindCode == 1) {
                return ResourceRange.createBufferRange(byteOffset, byteLength);
            }
            return ResourceRange.createImageRange(aspectMask, baseMip, mipCount, baseLayer,
                    layerCount);
        } catch (IllegalArgumentException invalidRange) {
            throw failure("resource range is outside its domain");
        }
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
