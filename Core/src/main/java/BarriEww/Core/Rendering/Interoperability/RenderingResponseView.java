package BarriEww.Core.Rendering.Interoperability;

import java.lang.foreign.MemorySegment;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * @note ThreadSafety: Immutable view over one borrowed response segment; the segment must stay
 * reachable while the view is used.
 * Decoded 0.2 response envelope: header fields, the ordered section directory and borrowed
 * payload slices. Payloads are only exposed after the reader validated every structural rule.
 */
public final class RenderingResponseView {
    /** Response magic "BERO". */
    public static final int m_response_magic = 0x4F524542;
    /** Operation status of a successful call. */
    public static final int m_operation_status_success = 0;
    /** Operation status of a rejected argument. */
    public static final int m_operation_status_invalid_argument = 1;
    /** Operation status of an unsupported version. */
    public static final int m_operation_status_unsupported_version = 2;
    /** Operation status of a stale handle. */
    public static final int m_operation_status_stale_handle = 3;
    /** Operation status of an exceeded budget. */
    public static final int m_operation_status_budget_exceeded = 4;
    /** Operation status of a failed operation. */
    public static final int m_operation_status_operation_failed = 5;
    /** Operation status of a buffer that is too small. */
    public static final int m_operation_status_buffer_too_small = 6;
    /** Operation status of work that is not ready yet. */
    public static final int m_operation_status_not_ready = 7;
    /** Operation status of a lost device. */
    public static final int m_operation_status_device_lost = 8;
    /** Operation status of an internal failure. */
    public static final int m_operation_status_internal_failure = 9;

    /** No error byte offset was reported. */
    public static final long m_no_error_byte_offset = 0xFFFFFFFFFFFFFFFFL;

    /** Section code of the readback DATA_BYTES payload. */
    public static final int m_section_data_bytes = 33;
    /** Section code of the ResolvedResource112 table. */
    public static final int m_section_resolved_resources = 100;
    /** Section code of the ResolvedMaterial48 table. */
    public static final int m_section_resolved_materials = 101;
    /** Section code of the ExecutionProgress64 record. */
    public static final int m_section_execution_progress = 102;
    /** Section code of the SubmissionReceipt96 table. */
    public static final int m_section_submission_receipts = 103;
    /** Section code of the SubmittedResourceUse96 table. */
    public static final int m_section_submitted_resource_uses = 104;
    /** Section code of the PresentationOutcome32 record. */
    public static final int m_section_presentation_outcome = 107;
    /** Section code of the FailureContext64 record. */
    public static final int m_section_failure_context = 105;
    /** Section code of the detail text. */
    public static final int m_section_detail_text = 106;
    /** Section code of the DeviceCapabilities128 record. */
    public static final int m_section_device_capabilities = 108;
    /** Section code of the FormatCapabilities32 table. */
    public static final int m_section_format_capabilities = 109;

    /** Byte size of the response header. */
    public static final int m_header_byte_size = 96;
    /** Byte size of one section directory entry. */
    public static final int m_section_entry_byte_size = 32;

    private final MemorySegment m_response;
    private final int m_operation_status;
    private final long m_request_sequence;
    private final long m_runtime_token;
    private final long m_subject_token;
    private final int m_error_code;
    private final int m_native_result;
    private final long m_error_byte_offset;
    private final int m_execution_state;
    private final long m_last_receipt_sequence;
    private final long m_flags;
    private final List<SectionEntry> m_sections;

    RenderingResponseView(MemorySegment response, int operationStatus, long requestSequence,
                          long runtimeToken, long subjectToken, int errorCode, int nativeResult,
                          long errorByteOffset, int executionState, long lastReceiptSequence,
                          long flags, List<SectionEntry> sections) {
        m_response = Objects.requireNonNull(response, "response");
        m_operation_status = operationStatus;
        m_request_sequence = requestSequence;
        m_runtime_token = runtimeToken;
        m_subject_token = subjectToken;
        m_error_code = errorCode;
        m_native_result = nativeResult;
        m_error_byte_offset = errorByteOffset;
        m_execution_state = executionState;
        m_last_receipt_sequence = lastReceiptSequence;
        m_flags = flags;
        m_sections = List.copyOf(Objects.requireNonNull(sections, "sections"));
    }

    public int getOperationStatus() {
        return m_operation_status;
    }

    public boolean isSuccess() {
        return m_operation_status == m_operation_status_success;
    }

    public long getRequestSequence() {
        return m_request_sequence;
    }

    public long getRuntimeToken() {
        return m_runtime_token;
    }

    public long getSubjectToken() {
        return m_subject_token;
    }

    public int getErrorCode() {
        return m_error_code;
    }

    public int getNativeResult() {
        return m_native_result;
    }

    public long getErrorByteOffset() {
        return m_error_byte_offset;
    }

    public int getExecutionState() {
        return m_execution_state;
    }

    public long getLastReceiptSequence() {
        return m_last_receipt_sequence;
    }

    public long getFlags() {
        return m_flags;
    }

    public List<SectionEntry> getSections() {
        return m_sections;
    }

    /**
     * @param int sectionType Registered section code to find
     * @return Optional<SectionEntry> Entry, or empty when the section is absent
     */
    public Optional<SectionEntry> findSection(int sectionType) {
        for (SectionEntry section : m_sections) {
            if (section.getType() == sectionType) {
                return Optional.of(section);
            }
        }
        return Optional.empty();
    }

    /**
     * @param SectionEntry section Entry to address
     * @return MemorySegment Borrowed payload slice of that entry
     */
    public MemorySegment payloadOf(SectionEntry section) {
        return m_response.asSlice(section.getByteOffset(), section.getByteSize());
    }

    /**
     * @note ThreadSafety: Immutable value; safe to share across threads.
     * One directory entry of a 0.2 response.
     */
    public static final class SectionEntry {
        private final int m_type;
        private final int m_stride;
        private final long m_byte_offset;
        private final long m_element_count;
        private final long m_byte_size;

        SectionEntry(int type, int stride, long byteOffset, long elementCount, long byteSize) {
            m_type = type;
            m_stride = stride;
            m_byte_offset = byteOffset;
            m_element_count = elementCount;
            m_byte_size = byteSize;
        }

        public int getType() {
            return m_type;
        }

        public int getStride() {
            return m_stride;
        }

        public long getByteOffset() {
            return m_byte_offset;
        }

        public long getElementCount() {
            return m_element_count;
        }

        public long getByteSize() {
            return m_byte_size;
        }
    }
}
