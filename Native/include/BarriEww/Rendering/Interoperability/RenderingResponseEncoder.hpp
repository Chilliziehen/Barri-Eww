#pragma once

#include "BarriEww/Rendering/Foundation/AccessMode.hpp"
#include "BarriEww/Rendering/Foundation/CompletionToken.hpp"
#include "BarriEww/Rendering/Foundation/ExecutionIdentity.hpp"
#include "BarriEww/Rendering/Foundation/ResourceHandle.hpp"
#include "BarriEww/Rendering/Foundation/ResourceRange.hpp"
#include "BarriEww/Rendering/Interoperability/PlanWindow.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingProtocol.hpp"

#include <cstdint>
#include <expected>
#include <optional>
#include <span>
#include <string>
#include <string_view>
#include <vector>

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
 * Capabilities the Native runtime actually enabled, as reported in DeviceCapabilities128.
 */
struct DeviceCapabilitiesDescription {
    std::uint64_t m_device_generation = 0u;
    std::uint32_t m_graphics_queue_identifier = 0u;
    std::uint32_t m_maximum_image_dimension = 0u;
    std::uint64_t m_graphics_queue_operation_bits = 0u;
    std::uint32_t m_maximum_color_attachment_count = 0u;
    std::uint64_t m_maximum_storage_buffer_range = 0u;
    std::uint64_t m_uniform_buffer_offset_alignment = 0u;
    std::uint64_t m_storage_buffer_offset_alignment = 0u;
    std::uint64_t m_enabled_feature_mask = 0u;
    std::uint32_t m_first_format = 0u;
    std::uint32_t m_format_count = 0u;
};

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Capabilities of one neutral format, as reported in FormatCapabilities32.
 */
struct FormatCapabilitiesDescription {
    std::uint32_t m_format_code = 0u;
    std::uint32_t m_supported_sample_count_bits = 0u;
    std::uint64_t m_supported_usage_bits = 0u;
    bool m_is_filterable = false;
    bool m_is_comparison_sampled = false;
};

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One realized physical resource, as reported in ResolvedResource112. It carries logical backing
 * identity only and never a backend handle.
 */
struct ResolvedResourceDescription {
    Foundation::ResourceHandle m_resource_handle;
    Foundation::ResourceRange m_resource_range;
    std::uint64_t m_backing_identifier = 0u;
    std::uint64_t m_backing_generation = 0u;
    std::uint64_t m_capability_mask = 0u;
    std::uint64_t m_table_entry_identifier = 0u;
};

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One resolved material binding plan, as reported in ResolvedMaterial48.
 */
struct ResolvedMaterialDescription {
    std::uint64_t m_selection_identifier = 0u;
    std::uint64_t m_binding_plan_identifier = 0u;
    std::uint64_t m_pipeline_identifier = 0u;
    std::uint64_t m_parameter_resource_entry_identifier = 0u;
    std::uint64_t m_interface_version = 0u;
    std::uint32_t m_material_binding_index = 0u;
};

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One accepted submission receipt, as reported in SubmissionReceipt96.
 */
struct SubmissionReceiptDescription {
    std::uint64_t m_receipt_sequence = 0u;
    std::uint64_t m_batch_identifier = 0u;
    Foundation::CompletionToken m_completion_token;
    Foundation::ExecutionIdentity m_execution_identity;
    PlanWindow m_use_window;
};

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One resource use actually submitted, as reported in SubmittedResourceUse96.
 */
struct SubmittedResourceUseDescription {
    Foundation::ResourceHandle m_resource_handle;
    Foundation::ResourceRange m_resource_range;
    Foundation::AccessMode m_access_mode = Foundation::AccessMode::READ;
    std::uint64_t m_backing_identifier = 0u;
    std::uint64_t m_backing_generation = 0u;
};

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Result of one presentation call, as reported in PresentationOutcome32.
 */
struct PresentationOutcomeDescription {
    std::uint32_t m_state = 0u;
    bool m_was_submission_accepted = false;
    std::int32_t m_present_result = 0;
    std::int32_t m_submit_result = 0;
    std::uint64_t m_host_generation = 0u;
    std::uint64_t m_frame_sequence = 0u;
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
    std::optional<DeviceCapabilitiesDescription> m_device_capabilities;
    std::vector<FormatCapabilitiesDescription> m_format_capabilities;
    std::vector<ResolvedResourceDescription> m_resolved_resources;
    std::vector<ResolvedMaterialDescription> m_resolved_materials;
    std::vector<SubmissionReceiptDescription> m_submission_receipts;
    std::vector<SubmittedResourceUseDescription> m_submitted_resource_uses;
    std::optional<PresentationOutcomeDescription> m_presentation_outcome;
    std::vector<std::byte> m_readback_bytes;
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
