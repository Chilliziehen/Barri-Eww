#include "BarriEww/Rendering/Interoperability/RenderingResponseEncoder.hpp"

#include "BarriEww/CommandStream/CommandStreamImageFormat.hpp"
#include "BarriEww/Rendering/Resources/ResourceUsage.hpp"

#include <cstddef>
#include <vector>

namespace BarriEww::Rendering::Interoperability {
namespace {

constexpr std::uint32_t m_section_entry_byte_size = 32u;
constexpr std::uint32_t m_defined_sample_count_bits = 1u | 2u | 4u | 8u;
constexpr std::uint64_t m_defined_queue_operation_bits = 1ull | 2ull | 4ull;

std::uint64_t alignToEight(std::uint64_t byteOffset) noexcept {
    return (byteOffset + 7u) & ~7ull;
}

void writeUint16(std::span<std::byte> target, std::uint64_t offset,
                 std::uint16_t value) noexcept {
    target[static_cast<std::size_t>(offset)] = static_cast<std::byte>(value & 0xFFu);
    target[static_cast<std::size_t>(offset + 1u)] =
        static_cast<std::byte>((value >> 8u) & 0xFFu);
}

void writeUint32(std::span<std::byte> target, std::uint64_t offset,
                 std::uint32_t value) noexcept {
    for (std::uint64_t byteIndex = 0u; byteIndex < 4u; ++byteIndex) {
        target[static_cast<std::size_t>(offset + byteIndex)] =
            static_cast<std::byte>((value >> (8u * byteIndex)) & 0xFFu);
    }
}

void writeUint64(std::span<std::byte> target, std::uint64_t offset,
                 std::uint64_t value) noexcept {
    for (std::uint64_t byteIndex = 0u; byteIndex < 8u; ++byteIndex) {
        target[static_cast<std::size_t>(offset + byteIndex)] =
            static_cast<std::byte>((value >> (8u * byteIndex)) & 0xFFu);
    }
}

bool windowFits(const PlanWindow& window, std::size_t itemCount) noexcept {
    return static_cast<std::uint64_t>(window.m_first_index) + window.m_item_count
        <= static_cast<std::uint64_t>(itemCount);
}

struct PlannedSection {
    std::uint32_t m_type = 0u;
    std::uint32_t m_stride = 0u;
    std::uint64_t m_byte_offset = 0u;
    std::uint64_t m_element_count = 0u;
    std::uint64_t m_byte_size = 0u;
};

bool isDescriptionEncodable(const ResponseDescription& description) noexcept {
    if (description.m_operation_name.empty()
        || description.m_operation_name.size()
            > RenderingProtocol::m_operation_name_maximum_byte_count
        || description.m_operation_name.find('\n') != std::string::npos) {
        return false;
    }
    const std::uint64_t detailByteCount =
        static_cast<std::uint64_t>(description.m_operation_name.size()) + 1u
        + static_cast<std::uint64_t>(description.m_detail.size());
    if (detailByteCount > RenderingProtocol::m_detail_text_maximum_byte_count) {
        return false;
    }
    const bool isReportedError =
        description.m_operation_status != RenderingProtocol::m_operation_status_success
        && description.m_operation_status != RenderingProtocol::m_operation_status_not_ready
        && description.m_operation_status != RenderingProtocol::m_operation_status_buffer_too_small;
    if (description.m_operation_status == RenderingProtocol::m_operation_status_success) {
        if (description.m_error_code != 0u || description.m_failure.has_value()) {
            return false;
        }
    } else if (isReportedError) {
        if (description.m_error_code == 0u || !description.m_failure.has_value()) {
            return false;
        }
    } else if (description.m_error_code == 0u && description.m_failure.has_value()) {
        return false;
    }
    if (description.m_device_capabilities.has_value()) {
        const DeviceCapabilitiesDescription& capabilities =
            description.m_device_capabilities.value();
        if (capabilities.m_device_generation == 0u || capabilities.m_first_format != 0u
            || capabilities.m_format_count != description.m_format_capabilities.size()
            || (capabilities.m_graphics_queue_operation_bits & ~m_defined_queue_operation_bits)
                != 0u) {
            return false;
        }
        for (const FormatCapabilitiesDescription& format :
             description.m_format_capabilities) {
            if (!isAssignedCommandStreamImageFormat(format.m_format_code)
                || (format.m_supported_sample_count_bits & ~m_defined_sample_count_bits) != 0u
                || (format.m_supported_usage_bits != 0u
                    && !Resources::isKnownUsageMask(format.m_supported_usage_bits))) {
                return false;
            }
        }
    } else if (!description.m_format_capabilities.empty()) {
        return false;
    }
    for (const ResolvedResourceDescription& resolvedResource :
         description.m_resolved_resources) {
        if (!resolvedResource.m_resource_handle.isValid()
            || !resolvedResource.m_resource_range.isValid()
            || resolvedResource.m_backing_identifier == 0u
            || resolvedResource.m_backing_generation == 0u) {
            return false;
        }
    }
    for (const ResolvedMaterialDescription& resolvedMaterial :
         description.m_resolved_materials) {
        if (resolvedMaterial.m_selection_identifier == 0u
            || resolvedMaterial.m_binding_plan_identifier == 0u
            || resolvedMaterial.m_pipeline_identifier == 0u
            || resolvedMaterial.m_interface_version == 0u) {
            return false;
        }
    }
    std::uint64_t previousReceiptSequence = 0u;
    for (const SubmissionReceiptDescription& receipt : description.m_submission_receipts) {
        if (receipt.m_receipt_sequence <= previousReceiptSequence
            || receipt.m_batch_identifier == 0u
            || !receipt.m_completion_token.isValid()
            || !receipt.m_execution_identity.isValid()
            || !windowFits(receipt.m_use_window,
                           description.m_submitted_resource_uses.size())) {
            return false;
        }
        previousReceiptSequence = receipt.m_receipt_sequence;
    }
    if (description.m_submission_receipts.empty()
        != description.m_submitted_resource_uses.empty()) {
        return false;
    }
    for (const SubmittedResourceUseDescription& use : description.m_submitted_resource_uses) {
        const std::uint8_t accessModeCode = Foundation::accessModeProtocolCode(use.m_access_mode);
        if (!use.m_resource_handle.isValid() || !use.m_resource_range.isValid()
            || !Foundation::accessModeFromProtocolCode(accessModeCode).has_value()
            || use.m_backing_generation == 0u) {
            return false;
        }
    }
    if (description.m_presentation_outcome.has_value()
        && description.m_presentation_outcome->m_state > 7u) {
        return false;
    }
    if (!description.m_readback_bytes.empty()
        && description.m_readback_bytes.size()
            > RenderingProtocol::m_detail_text_maximum_byte_count * 64u) {
        return false;
    }
    if (description.m_progress.has_value()
        && !description.m_submission_receipts.empty()) {
        const ExecutionProgressDescription& progress = description.m_progress.value();
        if (progress.m_returned_receipt_count != description.m_submission_receipts.size()
            || progress.m_first_available_receipt_sequence
                != description.m_submission_receipts.front().m_receipt_sequence
            || progress.m_last_available_receipt_sequence
                != description.m_submission_receipts.back().m_receipt_sequence) {
            return false;
        }
    }
    return true;
}

std::vector<PlannedSection> planSections(const ResponseDescription& description,
                                         std::uint64_t detailByteCount) {
    std::vector<PlannedSection> sections;
    const auto addSection = [&sections](std::uint32_t type, std::uint32_t stride,
                                        std::uint64_t elementCount) {
        sections.push_back(PlannedSection{type, stride, 0u, elementCount,
                                          elementCount * static_cast<std::uint64_t>(stride)});
    };
    if (!description.m_readback_bytes.empty()) {
        addSection(RenderingProtocol::m_section_data_bytes, 1u,
                   description.m_readback_bytes.size());
    }
    if (!description.m_resolved_resources.empty()) {
        addSection(RenderingProtocol::m_section_resolved_resources,
                   RenderingProtocol::m_resolved_resource_stride,
                   description.m_resolved_resources.size());
    }
    if (!description.m_resolved_materials.empty()) {
        addSection(RenderingProtocol::m_section_resolved_materials,
                   RenderingProtocol::m_resolved_material_stride,
                   description.m_resolved_materials.size());
    }
    if (description.m_progress.has_value()) {
        addSection(RenderingProtocol::m_section_execution_progress,
                   RenderingProtocol::m_execution_progress_stride, 1u);
    }
    if (!description.m_submission_receipts.empty()) {
        addSection(RenderingProtocol::m_section_submission_receipts,
                   RenderingProtocol::m_submission_receipt_stride,
                   description.m_submission_receipts.size());
    }
    if (!description.m_submitted_resource_uses.empty()) {
        addSection(RenderingProtocol::m_section_submitted_resource_uses,
                   RenderingProtocol::m_submitted_resource_use_stride,
                   description.m_submitted_resource_uses.size());
    }
    if (description.m_failure.has_value()) {
        addSection(RenderingProtocol::m_section_failure_context,
                   RenderingProtocol::m_failure_context_stride, 1u);
    }
    addSection(RenderingProtocol::m_section_detail_text, 1u, detailByteCount);
    if (description.m_presentation_outcome.has_value()) {
        addSection(RenderingProtocol::m_section_presentation_outcome,
                   RenderingProtocol::m_presentation_outcome_stride, 1u);
    }
    if (description.m_device_capabilities.has_value()) {
        addSection(RenderingProtocol::m_section_device_capabilities,
                   RenderingProtocol::m_device_capabilities_stride, 1u);
    }
    if (!description.m_format_capabilities.empty()) {
        addSection(RenderingProtocol::m_section_format_capabilities,
                   RenderingProtocol::m_format_capabilities_stride,
                   description.m_format_capabilities.size());
    }
    std::uint64_t cursor = RenderingProtocol::m_response_header_byte_size
        + static_cast<std::uint64_t>(sections.size()) * m_section_entry_byte_size;
    cursor = alignToEight(cursor);
    for (PlannedSection& section : sections) {
        section.m_byte_offset = cursor;
        cursor = alignToEight(cursor + section.m_byte_size);
    }
    return sections;
}

void writeProgress(std::span<std::byte> target, std::uint64_t base,
                   const ExecutionProgressDescription& progress) noexcept {
    writeUint32(target, base + RenderingProtocol::m_execution_progress_state_offset,
                progress.m_state);
    writeUint32(target, base + RenderingProtocol::m_execution_progress_recorded_count_offset,
                progress.m_recorded_task_count);
    writeUint32(target, base + RenderingProtocol::m_execution_progress_terminal_count_offset,
                progress.m_terminal_task_count);
    writeUint32(target, base + RenderingProtocol::m_execution_progress_total_count_offset,
                progress.m_total_task_count);
    writeUint64(target, base + RenderingProtocol::m_execution_progress_first_receipt_offset,
                progress.m_first_available_receipt_sequence);
    writeUint64(target, base + RenderingProtocol::m_execution_progress_last_receipt_offset,
                progress.m_last_available_receipt_sequence);
    writeUint32(target, base + RenderingProtocol::m_execution_progress_returned_count_offset,
                progress.m_returned_receipt_count);
    writeUint32(target, base + RenderingProtocol::m_execution_progress_required_bytes_offset,
                progress.m_required_response_byte_count);
    writeUint64(target, base + RenderingProtocol::m_execution_progress_flags_offset,
                progress.m_flags);
}

void writeFailure(std::span<std::byte> target, std::uint64_t base,
                  const FailureContextDescription& failure) noexcept {
    writeUint32(target, base + RenderingProtocol::m_failure_context_error_code_offset,
                failure.m_error_code);
    writeUint32(target, base + RenderingProtocol::m_failure_context_phase_offset,
                failure.m_phase);
    writeUint64(target, base + RenderingProtocol::m_failure_context_pass_identifier_offset,
                failure.m_pass_identifier);
    writeUint64(target, base + RenderingProtocol::m_failure_context_command_index_offset,
                failure.m_command_index);
    writeUint32(target, base + RenderingProtocol::m_failure_context_native_result_offset,
                static_cast<std::uint32_t>(failure.m_native_result));
    writeUint64(target, base + RenderingProtocol::m_failure_context_resource_handle_offset,
                failure.m_resource_handle.m_registry_identifier);
    writeUint32(target, base + RenderingProtocol::m_failure_context_resource_handle_offset + 8u,
                failure.m_resource_handle.m_slot_index);
    writeUint32(target, base + RenderingProtocol::m_failure_context_resource_handle_offset + 12u,
                static_cast<std::uint32_t>(failure.m_resource_handle.m_resource_kind));
    writeUint64(target, base + RenderingProtocol::m_failure_context_resource_handle_offset + 16u,
                failure.m_resource_handle.m_slot_generation);
}

void writeDetail(std::span<std::byte> target, std::uint64_t base,
                 const ResponseDescription& description) noexcept {
    for (std::size_t byteIndex = 0u; byteIndex < description.m_operation_name.size();
         ++byteIndex) {
        target[static_cast<std::size_t>(base + byteIndex)] =
            static_cast<std::byte>(description.m_operation_name[byteIndex]);
    }
    target[static_cast<std::size_t>(base + description.m_operation_name.size())] =
        static_cast<std::byte>('\n');
    const std::uint64_t detailOffset =
        base + static_cast<std::uint64_t>(description.m_operation_name.size()) + 1u;
    for (std::size_t byteIndex = 0u; byteIndex < description.m_detail.size(); ++byteIndex) {
        target[static_cast<std::size_t>(detailOffset + byteIndex)] =
            static_cast<std::byte>(description.m_detail[byteIndex]);
    }
}

void writeDeviceCapabilities(std::span<std::byte> target, std::uint64_t base,
                             const DeviceCapabilitiesDescription& capabilities) noexcept {
    writeUint64(target, base + RenderingProtocol::m_device_capabilities_device_generation_offset,
                capabilities.m_device_generation);
    writeUint32(target, base + RenderingProtocol::m_device_capabilities_graphics_queue_offset,
                capabilities.m_graphics_queue_identifier);
    writeUint32(target,
                base + RenderingProtocol::m_device_capabilities_maximum_image_dimension_offset,
                capabilities.m_maximum_image_dimension);
    writeUint64(target, base + RenderingProtocol::m_device_capabilities_queue_operation_bits_offset,
                capabilities.m_graphics_queue_operation_bits);
    writeUint32(target,
                base + RenderingProtocol::m_device_capabilities_maximum_color_attachments_offset,
                capabilities.m_maximum_color_attachment_count);
    writeUint64(target, base + RenderingProtocol::m_device_capabilities_maximum_storage_range_offset,
                capabilities.m_maximum_storage_buffer_range);
    writeUint64(target, base + RenderingProtocol::m_device_capabilities_uniform_alignment_offset,
                capabilities.m_uniform_buffer_offset_alignment);
    writeUint64(target, base + RenderingProtocol::m_device_capabilities_storage_alignment_offset,
                capabilities.m_storage_buffer_offset_alignment);
    writeUint64(target, base + RenderingProtocol::m_device_capabilities_feature_mask_offset,
                capabilities.m_enabled_feature_mask);
    writeUint32(target, base + RenderingProtocol::m_device_capabilities_first_format_offset,
                capabilities.m_first_format);
    writeUint32(target, base + RenderingProtocol::m_device_capabilities_format_count_offset,
                capabilities.m_format_count);
}

void writeFormatCapabilities(std::span<std::byte> target, std::uint64_t base,
                             const FormatCapabilitiesDescription& format) noexcept {
    writeUint32(target, base + RenderingProtocol::m_format_capabilities_format_code_offset,
                format.m_format_code);
    writeUint32(target, base + RenderingProtocol::m_format_capabilities_sample_bits_offset,
                format.m_supported_sample_count_bits);
    writeUint64(target, base + RenderingProtocol::m_format_capabilities_usage_bits_offset,
                format.m_supported_usage_bits);
    writeUint32(target, base + RenderingProtocol::m_format_capabilities_filterable_offset,
                format.m_is_filterable ? 1u : 0u);
    writeUint32(target, base + RenderingProtocol::m_format_capabilities_comparison_sampled_offset,
                format.m_is_comparison_sampled ? 1u : 0u);
}

void writeResolvedResource(std::span<std::byte> target, std::uint64_t base,
                           const ResolvedResourceDescription& resolvedResource) noexcept {
    writeUint64(target, base + RenderingProtocol::m_resolved_resource_handle_offset,
                resolvedResource.m_resource_handle.m_registry_identifier);
    writeUint32(target, base + RenderingProtocol::m_resolved_resource_handle_offset + 8u,
                resolvedResource.m_resource_handle.m_slot_index);
    writeUint32(target, base + RenderingProtocol::m_resolved_resource_handle_offset + 12u,
                static_cast<std::uint32_t>(resolvedResource.m_resource_handle.m_resource_kind));
    writeUint64(target, base + RenderingProtocol::m_resolved_resource_handle_offset + 16u,
                resolvedResource.m_resource_handle.m_slot_generation);
    writeUint32(target, base + RenderingProtocol::m_resolved_resource_range_offset,
                static_cast<std::uint32_t>(resolvedResource.m_resource_range.m_kind));
    writeUint32(target, base + RenderingProtocol::m_resolved_resource_range_offset + 4u,
                resolvedResource.m_resource_range.m_aspect_mask);
    writeUint32(target, base + RenderingProtocol::m_resolved_resource_range_offset + 8u,
                resolvedResource.m_resource_range.m_base_mipmap_level);
    writeUint32(target, base + RenderingProtocol::m_resolved_resource_range_offset + 12u,
                resolvedResource.m_resource_range.m_mipmap_level_count);
    writeUint32(target, base + RenderingProtocol::m_resolved_resource_range_offset + 16u,
                resolvedResource.m_resource_range.m_base_array_layer);
    writeUint32(target, base + RenderingProtocol::m_resolved_resource_range_offset + 20u,
                resolvedResource.m_resource_range.m_array_layer_count);
    writeUint64(target, base + RenderingProtocol::m_resolved_resource_range_offset + 24u,
                resolvedResource.m_resource_range.m_byte_offset);
    writeUint64(target, base + RenderingProtocol::m_resolved_resource_range_offset + 32u,
                resolvedResource.m_resource_range.m_byte_length);
    writeUint64(target, base + RenderingProtocol::m_resolved_resource_backing_identifier_offset,
                resolvedResource.m_backing_identifier);
    writeUint64(target, base + RenderingProtocol::m_resolved_resource_backing_generation_offset,
                resolvedResource.m_backing_generation);
    writeUint64(target, base + RenderingProtocol::m_resolved_resource_capability_mask_offset,
                resolvedResource.m_capability_mask);
    writeUint64(target, base + RenderingProtocol::m_resolved_resource_table_entry_offset,
                resolvedResource.m_table_entry_identifier);
}

void writeResolvedMaterial(std::span<std::byte> target, std::uint64_t base,
                           const ResolvedMaterialDescription& resolvedMaterial) noexcept {
    writeUint64(target, base + RenderingProtocol::m_resolved_material_selection_offset,
                resolvedMaterial.m_selection_identifier);
    writeUint64(target, base + RenderingProtocol::m_resolved_material_binding_plan_offset,
                resolvedMaterial.m_binding_plan_identifier);
    writeUint64(target, base + RenderingProtocol::m_resolved_material_pipeline_identifier_offset,
                resolvedMaterial.m_pipeline_identifier);
    writeUint64(target, base + RenderingProtocol::m_resolved_material_parameter_entry_offset,
                resolvedMaterial.m_parameter_resource_entry_identifier);
    writeUint64(target, base + RenderingProtocol::m_resolved_material_interface_version_offset,
                resolvedMaterial.m_interface_version);
    writeUint32(target, base + RenderingProtocol::m_resolved_material_binding_index_offset,
                resolvedMaterial.m_material_binding_index);
}

void writeSubmissionReceipt(std::span<std::byte> target, std::uint64_t base,
                            const SubmissionReceiptDescription& receipt) noexcept {
    writeUint64(target, base + RenderingProtocol::m_submission_receipt_sequence_offset,
                receipt.m_receipt_sequence);
    writeUint64(target, base + RenderingProtocol::m_submission_receipt_batch_identifier_offset,
                receipt.m_batch_identifier);
    writeUint64(target, base + RenderingProtocol::m_submission_receipt_completion_token_offset,
                receipt.m_completion_token.m_device_generation);
    writeUint32(target,
                base + RenderingProtocol::m_submission_receipt_completion_token_offset + 8u,
                receipt.m_completion_token.m_queue_identifier);
    writeUint64(target,
                base + RenderingProtocol::m_submission_receipt_completion_token_offset + 16u,
                receipt.m_completion_token.m_submission_sequence);
    writeUint64(target, base + RenderingProtocol::m_submission_receipt_execution_identity_offset,
                receipt.m_execution_identity.m_graph_identifier);
    writeUint64(target,
                base + RenderingProtocol::m_submission_receipt_execution_identity_offset + 8u,
                receipt.m_execution_identity.m_definition_revision);
    writeUint64(target,
                base + RenderingProtocol::m_submission_receipt_execution_identity_offset + 16u,
                receipt.m_execution_identity.m_execution_sequence);
    writeUint64(target,
                base + RenderingProtocol::m_submission_receipt_execution_identity_offset + 24u,
                receipt.m_execution_identity.m_view_identifier);
    writeUint32(target, base + RenderingProtocol::m_submission_receipt_first_use_offset,
                receipt.m_use_window.m_first_index);
    writeUint32(target, base + RenderingProtocol::m_submission_receipt_use_count_offset,
                receipt.m_use_window.m_item_count);
}

void writeSubmittedResourceUse(std::span<std::byte> target, std::uint64_t base,
                               const SubmittedResourceUseDescription& use) noexcept {
    writeUint64(target, base + RenderingProtocol::m_submitted_use_handle_offset,
                use.m_resource_handle.m_registry_identifier);
    writeUint32(target, base + RenderingProtocol::m_submitted_use_handle_offset + 8u,
                use.m_resource_handle.m_slot_index);
    writeUint32(target, base + RenderingProtocol::m_submitted_use_handle_offset + 12u,
                static_cast<std::uint32_t>(use.m_resource_handle.m_resource_kind));
    writeUint64(target, base + RenderingProtocol::m_submitted_use_handle_offset + 16u,
                use.m_resource_handle.m_slot_generation);
    writeUint32(target, base + RenderingProtocol::m_submitted_use_range_offset,
                static_cast<std::uint32_t>(use.m_resource_range.m_kind));
    writeUint32(target, base + RenderingProtocol::m_submitted_use_range_offset + 4u,
                use.m_resource_range.m_aspect_mask);
    writeUint32(target, base + RenderingProtocol::m_submitted_use_range_offset + 8u,
                use.m_resource_range.m_base_mipmap_level);
    writeUint32(target, base + RenderingProtocol::m_submitted_use_range_offset + 12u,
                use.m_resource_range.m_mipmap_level_count);
    writeUint32(target, base + RenderingProtocol::m_submitted_use_range_offset + 16u,
                use.m_resource_range.m_base_array_layer);
    writeUint32(target, base + RenderingProtocol::m_submitted_use_range_offset + 20u,
                use.m_resource_range.m_array_layer_count);
    writeUint64(target, base + RenderingProtocol::m_submitted_use_range_offset + 24u,
                use.m_resource_range.m_byte_offset);
    writeUint64(target, base + RenderingProtocol::m_submitted_use_range_offset + 32u,
                use.m_resource_range.m_byte_length);
    writeUint32(target, base + RenderingProtocol::m_submitted_use_access_mode_offset,
                Foundation::accessModeProtocolCode(use.m_access_mode));
    writeUint64(target, base + RenderingProtocol::m_submitted_use_backing_identifier_offset,
                use.m_backing_identifier);
    writeUint64(target, base + RenderingProtocol::m_submitted_use_backing_generation_offset,
                use.m_backing_generation);
}

void writePresentationOutcome(std::span<std::byte> target, std::uint64_t base,
                              const PresentationOutcomeDescription& outcome) noexcept {
    writeUint32(target, base + RenderingProtocol::m_presentation_outcome_state_offset,
                outcome.m_state);
    writeUint32(target,
                base + RenderingProtocol::m_presentation_outcome_submission_accepted_offset,
                outcome.m_was_submission_accepted ? 1u : 0u);
    writeUint32(target, base + RenderingProtocol::m_presentation_outcome_present_result_offset,
                static_cast<std::uint32_t>(outcome.m_present_result));
    writeUint32(target, base + RenderingProtocol::m_presentation_outcome_submit_result_offset,
                static_cast<std::uint32_t>(outcome.m_submit_result));
    writeUint64(target, base + RenderingProtocol::m_presentation_outcome_host_generation_offset,
                outcome.m_host_generation);
    writeUint64(target, base + RenderingProtocol::m_presentation_outcome_frame_sequence_offset,
                outcome.m_frame_sequence);
}

} // namespace

std::uint64_t RenderingResponseEncoder::requiredResponseBytes(
    const ResponseDescription& description) noexcept {
    if (!isDescriptionEncodable(description)) {
        return 0u;
    }
    const std::uint64_t detailByteCount =
        static_cast<std::uint64_t>(description.m_operation_name.size()) + 1u
        + static_cast<std::uint64_t>(description.m_detail.size());
    const std::vector<PlannedSection> sections = planSections(description, detailByteCount);
    const PlannedSection& lastSection = sections.back();
    return alignToEight(lastSection.m_byte_offset + lastSection.m_byte_size);
}

std::expected<std::span<std::byte>, std::string_view> RenderingResponseEncoder::writeResponse(
    const ResponseDescription& description, std::span<std::byte> target) noexcept {
    const std::uint64_t requiredByteCount = requiredResponseBytes(description);
    if (requiredByteCount == 0u) {
        return std::unexpected("response description is not encodable");
    }
    if (target.size() < requiredByteCount) {
        if (target.size() < RenderingProtocol::m_response_header_byte_size) {
            return std::unexpected("response buffer cannot hold even the header");
        }
        for (std::uint64_t byteOffset = 0u;
             byteOffset < RenderingProtocol::m_response_header_byte_size; ++byteOffset) {
            target[static_cast<std::size_t>(byteOffset)] = std::byte{0};
        }
        writeUint32(target, RenderingProtocol::m_response_magic_offset,
                    RenderingProtocol::m_response_magic);
        writeUint16(target, RenderingProtocol::m_response_major_version_offset,
                    RenderingProtocol::m_major_version);
        writeUint16(target, RenderingProtocol::m_response_minor_version_offset,
                    RenderingProtocol::m_minor_version);
        writeUint32(target, RenderingProtocol::m_response_header_byte_size_offset,
                    RenderingProtocol::m_response_header_byte_size);
        writeUint32(target, RenderingProtocol::m_response_operation_status_offset,
                    RenderingProtocol::m_operation_status_buffer_too_small);
        writeUint64(target, RenderingProtocol::m_response_total_byte_size_offset,
                    requiredByteCount);
        writeUint64(target, RenderingProtocol::m_response_request_sequence_offset,
                    description.m_request_sequence);
        writeUint64(target, RenderingProtocol::m_response_runtime_token_offset,
                    description.m_runtime_token);
        writeUint64(target, RenderingProtocol::m_response_directory_offset_offset,
                    RenderingProtocol::m_response_header_byte_size);
        writeUint64(target, RenderingProtocol::m_response_error_byte_offset_offset,
                    RenderingProtocol::m_no_error_byte_offset);
        return target.first(RenderingProtocol::m_response_header_byte_size);
    }

    const std::uint64_t detailByteCount =
        static_cast<std::uint64_t>(description.m_operation_name.size()) + 1u
        + static_cast<std::uint64_t>(description.m_detail.size());
    const std::vector<PlannedSection> sections = planSections(description, detailByteCount);

    for (std::uint64_t byteOffset = 0u; byteOffset < requiredByteCount; ++byteOffset) {
        target[static_cast<std::size_t>(byteOffset)] = std::byte{0};
    }

    writeUint32(target, RenderingProtocol::m_response_magic_offset,
                RenderingProtocol::m_response_magic);
    writeUint16(target, RenderingProtocol::m_response_major_version_offset,
                RenderingProtocol::m_major_version);
    writeUint16(target, RenderingProtocol::m_response_minor_version_offset,
                RenderingProtocol::m_minor_version);
    writeUint32(target, RenderingProtocol::m_response_header_byte_size_offset,
                RenderingProtocol::m_response_header_byte_size);
    writeUint32(target, RenderingProtocol::m_response_operation_status_offset,
                description.m_operation_status);
    writeUint64(target, RenderingProtocol::m_response_total_byte_size_offset, requiredByteCount);
    writeUint64(target, RenderingProtocol::m_response_request_sequence_offset,
                description.m_request_sequence);
    writeUint64(target, RenderingProtocol::m_response_runtime_token_offset,
                description.m_runtime_token);
    writeUint64(target, RenderingProtocol::m_response_subject_token_offset,
                description.m_subject_token);
    writeUint32(target, RenderingProtocol::m_response_error_code_offset, description.m_error_code);
    writeUint32(target, RenderingProtocol::m_response_native_result_offset,
                static_cast<std::uint32_t>(description.m_native_result));
    writeUint64(target, RenderingProtocol::m_response_error_byte_offset_offset,
                description.m_error_byte_offset);
    writeUint64(target, RenderingProtocol::m_response_directory_offset_offset,
                RenderingProtocol::m_response_header_byte_size);
    writeUint32(target, RenderingProtocol::m_response_section_count_offset,
                static_cast<std::uint32_t>(sections.size()));
    writeUint32(target, RenderingProtocol::m_response_execution_state_offset,
                description.m_execution_state);
    writeUint64(target, RenderingProtocol::m_response_last_receipt_sequence_offset,
                description.m_last_receipt_sequence);
    writeUint64(target, RenderingProtocol::m_response_flags_offset, description.m_flags);

    for (std::size_t entryIndex = 0u; entryIndex < sections.size(); ++entryIndex) {
        const PlannedSection& section = sections[entryIndex];
        const std::uint64_t entryOffset = RenderingProtocol::m_response_header_byte_size
            + static_cast<std::uint64_t>(entryIndex) * m_section_entry_byte_size;
        writeUint32(target, entryOffset, section.m_type);
        writeUint32(target, entryOffset + 4u, section.m_stride);
        writeUint64(target, entryOffset + 8u, section.m_byte_offset);
        writeUint64(target, entryOffset + 16u, section.m_element_count);
        writeUint64(target, entryOffset + 24u, section.m_byte_size);
    }

    for (const PlannedSection& section : sections) {
        switch (section.m_type) {
            case RenderingProtocol::m_section_execution_progress:
                writeProgress(target, section.m_byte_offset,
                              description.m_progress.value());
                break;
            case RenderingProtocol::m_section_failure_context:
                writeFailure(target, section.m_byte_offset, description.m_failure.value());
                break;
            case RenderingProtocol::m_section_detail_text:
                writeDetail(target, section.m_byte_offset, description);
                break;
            case RenderingProtocol::m_section_device_capabilities:
                writeDeviceCapabilities(target, section.m_byte_offset,
                                        description.m_device_capabilities.value());
                break;
            case RenderingProtocol::m_section_data_bytes:
                for (std::size_t byteIndex = 0u;
                     byteIndex < description.m_readback_bytes.size(); ++byteIndex) {
                    target[static_cast<std::size_t>(section.m_byte_offset + byteIndex)] =
                        description.m_readback_bytes[byteIndex];
                }
                break;
            case RenderingProtocol::m_section_resolved_resources:
                for (std::size_t resourceIndex = 0u;
                     resourceIndex < description.m_resolved_resources.size(); ++resourceIndex) {
                    writeResolvedResource(target,
                                          section.m_byte_offset
                                              + static_cast<std::uint64_t>(resourceIndex)
                                                  * RenderingProtocol::
                                                      m_resolved_resource_stride,
                                          description.m_resolved_resources[resourceIndex]);
                }
                break;
            case RenderingProtocol::m_section_resolved_materials:
                for (std::size_t materialIndex = 0u;
                     materialIndex < description.m_resolved_materials.size(); ++materialIndex) {
                    writeResolvedMaterial(target,
                                          section.m_byte_offset
                                              + static_cast<std::uint64_t>(materialIndex)
                                                  * RenderingProtocol::
                                                      m_resolved_material_stride,
                                          description.m_resolved_materials[materialIndex]);
                }
                break;
            case RenderingProtocol::m_section_submission_receipts:
                for (std::size_t receiptIndex = 0u;
                     receiptIndex < description.m_submission_receipts.size(); ++receiptIndex) {
                    writeSubmissionReceipt(target,
                                          section.m_byte_offset
                                              + static_cast<std::uint64_t>(receiptIndex)
                                                  * RenderingProtocol::
                                                      m_submission_receipt_stride,
                                          description.m_submission_receipts[receiptIndex]);
                }
                break;
            case RenderingProtocol::m_section_submitted_resource_uses:
                for (std::size_t useIndex = 0u;
                     useIndex < description.m_submitted_resource_uses.size(); ++useIndex) {
                    writeSubmittedResourceUse(
                        target,
                        section.m_byte_offset
                            + static_cast<std::uint64_t>(useIndex)
                                * RenderingProtocol::m_submitted_resource_use_stride,
                        description.m_submitted_resource_uses[useIndex]);
                }
                break;
            case RenderingProtocol::m_section_presentation_outcome:
                writePresentationOutcome(target, section.m_byte_offset,
                                         description.m_presentation_outcome.value());
                break;
            case RenderingProtocol::m_section_format_capabilities:
                for (std::size_t formatIndex = 0u;
                     formatIndex < description.m_format_capabilities.size(); ++formatIndex) {
                    writeFormatCapabilities(target,
                                            section.m_byte_offset
                                                + static_cast<std::uint64_t>(formatIndex)
                                                    * RenderingProtocol::
                                                        m_format_capabilities_stride,
                                            description.m_format_capabilities[formatIndex]);
                }
                break;
            default:
                return std::unexpected("response section has no encoder");
        }
    }

    return target.first(static_cast<std::size_t>(requiredByteCount));
}

} // namespace BarriEww::Rendering::Interoperability
