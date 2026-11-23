#pragma once

#include "BarriEww/Rendering/Foundation/ResourceHandle.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingProtocol.hpp"

#include <cstdint>
#include <expected>
#include <optional>
#include <span>
#include <string>
#include <string_view>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Progress of one execution as reported in the ExecutionProgress64 response record.
 */
struct ExecutionProgressDescription {
    std::uint32_t m_state = 0u;
    std::uint32_t m_recorded_task_count = 0u;
    std::uint32_t m_terminal_task_count = 0u;
    std::uint32_t m_total_task_count = 0u;
    std::uint64_t m_first_available_receipt_sequence = 0u;
    std::uint64_t m_last_available_receipt_sequence = 0u;
    std::uint32_t m_returned_receipt_count = 0u;
    std::uint32_t m_required_response_byte_count = 0u;
    std::uint64_t m_flags = 0u;
};

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Structured failure of one operation as reported in the FailureContext64 response record.
 */
struct FailureContextDescription {
    std::uint32_t m_error_code = 0u;
    std::uint32_t m_phase = 0u;
    std::uint64_t m_pass_identifier = 0u;
    std::uint64_t m_command_index = RenderingProtocol::m_no_error_byte_offset;
    std::int32_t m_native_result = 0;
    Foundation::ResourceHandle m_resource_handle;
};

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Complete description of one 0.2 response. The detail text is always the operation name, one
 * newline and the detail; it never carries unstructured diagnostics.
 */
struct ResponseDescription {
    std::uint32_t m_operation_status = RenderingProtocol::m_operation_status_success;
    std::uint64_t m_request_sequence = 0u;
    std::uint64_t m_runtime_token = 0u;
    std::uint64_t m_subject_token = 0u;
    std::uint32_t m_error_code = 0u;
    std::int32_t m_native_result = 0;
    std::uint64_t m_error_byte_offset = RenderingProtocol::m_no_error_byte_offset;
    std::uint32_t m_execution_state = 0u;
    std::uint64_t m_last_receipt_sequence = 0u;
    std::uint64_t m_flags = 0u;
    std::optional<ExecutionProgressDescription> m_progress;
    std::optional<FailureContextDescription> m_failure;
    std::string m_operation_name;
    std::string m_detail;
};

/**
 * @note ThreadSafety: Stateless; writes into the caller-owned response buffer only.
 * Encodes the 0.2 response envelope: header, ordered section directory and the progress, failure
 * and detail payloads. Nothing is written unless the whole response fits.
 */
class RenderingResponseEncoder {
public:
    /**
     * @param ResponseDescription description Response to encode
     * @return std::uint64_t Total byte size the encoder needs; zero when the description is invalid
     */
    [[nodiscard]] static std::uint64_t requiredResponseBytes(
        const ResponseDescription& description) noexcept;

    /**
     * @param ResponseDescription description Response to encode
     * @param std::span<std::byte> target Caller-owned response buffer
     * @return std::expected<std::span<std::byte>, std::string_view> Written response, or a stable
     *         reason when the buffer is too small or the description is invalid
     */
    [[nodiscard]] static std::expected<std::span<std::byte>, std::string_view> writeResponse(
        const ResponseDescription& description, std::span<std::byte> target) noexcept;
};

} // namespace BarriEww::Rendering::Interoperability
