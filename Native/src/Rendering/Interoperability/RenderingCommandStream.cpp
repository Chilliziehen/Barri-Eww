#include "BarriEww/Rendering/Interoperability/RenderingCommandStream.hpp"

#include <cstddef>
#include <optional>

namespace BarriEww::Rendering::Interoperability {
namespace {

std::uint16_t readUint16(std::span<const std::byte> bytes, std::size_t offset) noexcept {
    return static_cast<std::uint16_t>(std::to_integer<std::uint16_t>(bytes[offset])
        | (std::to_integer<std::uint16_t>(bytes[offset + 1u]) << 8u));
}

std::uint32_t readUint32(std::span<const std::byte> bytes, std::size_t offset) noexcept {
    std::uint32_t value = 0u;
    for (std::size_t byteIndex = 0u; byteIndex < 4u; ++byteIndex) {
        value |= std::to_integer<std::uint32_t>(bytes[offset + byteIndex]) << (8u * byteIndex);
    }
    return value;
}

std::optional<std::uint32_t> expectedByteSize(std::span<const std::byte> commandBytes,
                                              std::uint16_t opcode,
                                              std::uint32_t declaredByteSize) noexcept {
    switch (opcode) {
        case RenderingCommandLayout::m_opcode_push_constants: {
            if (declaredByteSize < RenderingCommandLayout::m_push_constants_data_offset) {
                return std::nullopt;
            }
            const std::uint32_t byteCount = readUint32(
                commandBytes, RenderingCommandLayout::m_push_constants_byte_count_offset);
            if (byteCount == 0u || (byteCount & 3u) != 0u
                || declaredByteSize
                    != RenderingCommandLayout::m_push_constants_data_offset + byteCount) {
                return std::nullopt;
            }
            return declaredByteSize;
        }
        case RenderingCommandLayout::m_opcode_bind_resource_bindings: {
            if (declaredByteSize < RenderingCommandLayout::m_bind_bindings_dynamic_offsets_offset) {
                return std::nullopt;
            }
            const std::uint32_t dynamicOffsetCount = readUint32(
                commandBytes,
                RenderingCommandLayout::m_bind_bindings_dynamic_offset_count_offset);
            const std::uint64_t expectedSize =
                RenderingCommandLayout::m_bind_bindings_dynamic_offsets_offset
                + static_cast<std::uint64_t>(dynamicOffsetCount) * 4u;
            if (expectedSize != declaredByteSize) {
                return std::nullopt;
            }
            return static_cast<std::uint32_t>(expectedSize);
        }
        case RenderingCommandLayout::m_opcode_clear_depth_stencil_image:
            if (declaredByteSize != RenderingCommandLayout::m_clear_depth_minimum_byte_size) {
                return std::nullopt;
            }
            return declaredByteSize;
        case RenderingCommandLayout::m_opcode_bind_graphics_pipeline:
            if (declaredByteSize != RenderingCommandLayout::m_bind_graphics_pipeline_byte_size) {
                return std::nullopt;
            }
            return declaredByteSize;
        case RenderingCommandLayout::m_opcode_set_viewport:
            if (declaredByteSize != RenderingCommandLayout::m_set_viewport_byte_size) {
                return std::nullopt;
            }
            return declaredByteSize;
        case RenderingCommandLayout::m_opcode_set_scissor:
            if (declaredByteSize != RenderingCommandLayout::m_set_scissor_byte_size) {
                return std::nullopt;
            }
            return declaredByteSize;
        case RenderingCommandLayout::m_opcode_draw:
            if (declaredByteSize != RenderingCommandLayout::m_draw_byte_size) {
                return std::nullopt;
            }
            return declaredByteSize;
        case RenderingCommandLayout::m_opcode_copy_image:
            if (declaredByteSize != RenderingCommandLayout::m_copy_image_byte_size) {
                return std::nullopt;
            }
            return declaredByteSize;
        default:
            return std::nullopt;
    }
}

} // namespace

std::expected<std::vector<RenderingCommandView>, std::string_view>
RenderingCommandStreamParser::parse(std::span<const std::byte> commandBytes) noexcept {
    std::vector<RenderingCommandView> commands;
    std::size_t commandOffset = 0u;
    while (commandOffset < commandBytes.size()) {
        const std::size_t remainingBytes = commandBytes.size() - commandOffset;
        if (remainingBytes < RenderingCommandLayout::m_header_byte_size) {
            return std::unexpected("command stream ends inside a header");
        }
        const std::span<const std::byte> command = commandBytes.subspan(commandOffset);
        const std::uint16_t opcode = readUint16(command, 0u);
        const std::uint16_t reservedWord = readUint16(command, 2u);
        const std::uint32_t declaredByteSize = readUint32(command, 4u);
        if (reservedWord != 0u) {
            return std::unexpected("command reserved word must be zero");
        }
        if (declaredByteSize < RenderingCommandLayout::m_header_byte_size
            || declaredByteSize > remainingBytes) {
            return std::unexpected("command byte size leaves the stream");
        }
        const std::optional<std::uint32_t> checkedByteSize =
            expectedByteSize(command, opcode, declaredByteSize);
        if (!checkedByteSize.has_value()) {
            return std::unexpected("command uses an unknown opcode or an inconsistent size");
        }
        const std::uint32_t spanByteSize = RenderingCommandLayout::alignToEight(declaredByteSize);
        if (spanByteSize > remainingBytes) {
            return std::unexpected("aligned command span leaves the stream");
        }
        RenderingCommandView commandView;
        commandView.m_opcode = opcode;
        commandView.m_byte_size = declaredByteSize;
        commandView.m_span_byte_size = spanByteSize;
        commandView.m_payload = command.first(declaredByteSize);
        commands.push_back(commandView);
        commandOffset += spanByteSize;
    }
    return commands;
}

} // namespace BarriEww::Rendering::Interoperability
