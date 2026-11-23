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
    const bool hasError =
        description.m_error_code != 0u;
    if (hasError != (description.m_operation_status
                        != RenderingProtocol::m_operation_status_success)) {
        return false;
    }
    if (hasError != description.m_failure.has_value()) {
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
    return true;
}

std::vector<PlannedSection> planSections(const ResponseDescription& description,
                                         std::uint64_t detailByteCount) {
    std::vector<PlannedSection> sections;
    if (description.m_progress.has_value()) {
        sections.push_back(PlannedSection{RenderingProtocol::m_section_execution_progress,
                                          RenderingProtocol::m_execution_progress_stride, 0u, 1u,
                                          RenderingProtocol::m_execution_progress_stride});
    }
    if (description.m_failure.has_value()) {
        sections.push_back(PlannedSection{RenderingProtocol::m_section_failure_context,
                                          RenderingProtocol::m_failure_context_stride, 0u, 1u,
                                          RenderingProtocol::m_failure_context_stride});
    }
    sections.push_back(PlannedSection{RenderingProtocol::m_section_detail_text, 1u, 0u,
                                      detailByteCount, detailByteCount});
    if (description.m_device_capabilities.has_value()) {
        sections.push_back(PlannedSection{RenderingProtocol::m_section_device_capabilities,
                                          RenderingProtocol::m_device_capabilities_stride, 0u, 1u,
                                          RenderingProtocol::m_device_capabilities_stride});
    }
    if (!description.m_format_capabilities.empty()) {
        sections.push_back(PlannedSection{RenderingProtocol::m_section_format_capabilities,
                                          RenderingProtocol::m_format_capabilities_stride, 0u,
                                          description.m_format_capabilities.size(),
                                          static_cast<std::uint64_t>(
                                              description.m_format_capabilities.size())
                                              * RenderingProtocol::m_format_capabilities_stride});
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
