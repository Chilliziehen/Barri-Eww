#include "BarriEww/Rendering/Interoperability/RenderingResponseEncoder.hpp"

#include <array>
#include <cstddef>

namespace BarriEww::Rendering::Interoperability {
namespace {

constexpr std::uint32_t m_section_entry_byte_size = 32u;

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

} // namespace

std::uint64_t RenderingResponseEncoder::requiredResponseBytes(
    const ResponseDescription& description) noexcept {
    bool hasProgress = description.m_progress.has_value();
    bool hasFailure = description.m_failure.has_value();
    if (description.m_operation_name.empty()
        || description.m_operation_name.size()
            > RenderingProtocol::m_operation_name_maximum_byte_count
        || description.m_operation_name.find('\n') != std::string::npos) {
        return 0u;
    }
    const std::uint64_t detailByteCount =
        static_cast<std::uint64_t>(description.m_operation_name.size()) + 1u
        + static_cast<std::uint64_t>(description.m_detail.size());
    if (detailByteCount > RenderingProtocol::m_detail_text_maximum_byte_count) {
        return 0u;
    }
    const bool hasError = description.m_error_code != 0u;
    if (hasError != (description.m_operation_status
                        != RenderingProtocol::m_operation_status_success)) {
        return 0u;
    }
    if (hasError != hasFailure) {
        return 0u;
    }
    const std::uint64_t sectionCount =
        static_cast<std::uint64_t>(hasProgress) + static_cast<std::uint64_t>(hasFailure) + 1u;
    std::uint64_t cursor = RenderingProtocol::m_response_header_byte_size
        + sectionCount * m_section_entry_byte_size;
    cursor = alignToEight(cursor);
    if (hasProgress) {
        cursor = alignToEight(cursor + RenderingProtocol::m_execution_progress_stride);
    }
    if (hasFailure) {
        cursor = alignToEight(cursor + RenderingProtocol::m_failure_context_stride);
    }
    return alignToEight(cursor + detailByteCount);
}

std::expected<std::span<std::byte>, std::string_view> RenderingResponseEncoder::writeResponse(
    const ResponseDescription& description, std::span<std::byte> target) noexcept {
    const std::uint64_t requiredByteCount = requiredResponseBytes(description);
    if (requiredByteCount == 0u) {
        return std::unexpected("response description is not encodable");
    }
    if (target.size() < requiredByteCount) {
        return std::unexpected("response buffer is too small");
    }
    const bool hasProgress = description.m_progress.has_value();
    const bool hasFailure = description.m_failure.has_value();
    const std::uint64_t sectionCount =
        static_cast<std::uint64_t>(hasProgress) + static_cast<std::uint64_t>(hasFailure) + 1u;
    std::array<PlannedSection, 3> sections;
    std::uint32_t sectionIndex = 0u;
    std::uint64_t cursor = RenderingProtocol::m_response_header_byte_size
        + sectionCount * m_section_entry_byte_size;
    cursor = alignToEight(cursor);
    if (hasProgress) {
        sections[sectionIndex++] = PlannedSection{
            RenderingProtocol::m_section_execution_progress,
            RenderingProtocol::m_execution_progress_stride, cursor, 1u,
            RenderingProtocol::m_execution_progress_stride};
        cursor = alignToEight(cursor + RenderingProtocol::m_execution_progress_stride);
    }
    if (hasFailure) {
        sections[sectionIndex++] = PlannedSection{
            RenderingProtocol::m_section_failure_context,
            RenderingProtocol::m_failure_context_stride, cursor, 1u,
            RenderingProtocol::m_failure_context_stride};
        cursor = alignToEight(cursor + RenderingProtocol::m_failure_context_stride);
    }
    const std::uint64_t detailByteCount =
        static_cast<std::uint64_t>(description.m_operation_name.size()) + 1u
        + static_cast<std::uint64_t>(description.m_detail.size());
    sections[sectionIndex] = PlannedSection{RenderingProtocol::m_section_detail_text, 1u, cursor,
                                            detailByteCount, detailByteCount};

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
                static_cast<std::uint32_t>(sectionCount));
    writeUint32(target, RenderingProtocol::m_response_execution_state_offset,
                description.m_execution_state);
    writeUint64(target, RenderingProtocol::m_response_last_receipt_sequence_offset,
                description.m_last_receipt_sequence);
    writeUint64(target, RenderingProtocol::m_response_flags_offset, description.m_flags);

    for (std::uint32_t entryIndex = 0u; entryIndex < sectionCount; ++entryIndex) {
        const PlannedSection& section = sections[entryIndex];
        const std::uint64_t entryOffset = RenderingProtocol::m_response_header_byte_size
            + static_cast<std::uint64_t>(entryIndex) * m_section_entry_byte_size;
        writeUint32(target, entryOffset, section.m_type);
        writeUint32(target, entryOffset + 4u, section.m_stride);
        writeUint64(target, entryOffset + 8u, section.m_byte_offset);
        writeUint64(target, entryOffset + 16u, section.m_element_count);
        writeUint64(target, entryOffset + 24u, section.m_byte_size);
    }

    if (hasProgress) {
        const ExecutionProgressDescription& progress = description.m_progress.value();
        const std::uint64_t base = sections[0].m_byte_offset;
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

    if (hasFailure) {
        const FailureContextDescription& failure = description.m_failure.value();
        const std::uint64_t base =
            sections[hasProgress ? 1u : 0u].m_byte_offset;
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
        writeUint32(target,
                    base + RenderingProtocol::m_failure_context_resource_handle_offset + 8u,
                    failure.m_resource_handle.m_slot_index);
        writeUint32(target,
                    base + RenderingProtocol::m_failure_context_resource_handle_offset + 12u,
                    static_cast<std::uint32_t>(failure.m_resource_handle.m_resource_kind));
        writeUint64(target,
                    base + RenderingProtocol::m_failure_context_resource_handle_offset + 16u,
                    failure.m_resource_handle.m_slot_generation);
    }

    const std::uint64_t detailOffset = sections[sectionIndex].m_byte_offset;
    for (std::size_t byteIndex = 0u; byteIndex < description.m_operation_name.size();
         ++byteIndex) {
        target[static_cast<std::size_t>(detailOffset + byteIndex)] =
            static_cast<std::byte>(description.m_operation_name[byteIndex]);
    }
    target[static_cast<std::size_t>(detailOffset + description.m_operation_name.size())] =
        static_cast<std::byte>('\n');
    const std::uint64_t detailTextOffset =
        detailOffset + static_cast<std::uint64_t>(description.m_operation_name.size()) + 1u;
    for (std::size_t byteIndex = 0u; byteIndex < description.m_detail.size(); ++byteIndex) {
        target[static_cast<std::size_t>(detailTextOffset + byteIndex)] =
            static_cast<std::byte>(description.m_detail[byteIndex]);
    }

    return target.first(static_cast<std::size_t>(requiredByteCount));
}

} // namespace BarriEww::Rendering::Interoperability
