#pragma once

#include "BarriEww/Rendering/Interoperability/RenderingCommandLayout.hpp"

#include <cstddef>
#include <cstdint>
#include <expected>
#include <span>
#include <string_view>
#include <vector>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable view over borrowed command bytes; the caller keeps them alive.
 * One parsed command: its opcode, the logical payload byte size, the aligned span it occupies and a
 * borrowed payload view whose offsets are relative to the command start.
 */
struct RenderingCommandView {
    std::uint16_t m_opcode = 0u;
    std::uint32_t m_byte_size = 0u;
    std::uint32_t m_span_byte_size = 0u;
    std::span<const std::byte> m_payload;
};

/**
 * @note ThreadSafety: Stateless; parses borrowed bytes on the calling thread.
 * Parses one 0.2 COMMAND_BYTES stream. Every command must be eight-byte aligned, carry a non-zero
 * reserved word of zero, stay inside the stream and declare a byte size that matches its opcode
 * layout; unknown opcodes are rejected rather than skipped.
 */
class RenderingCommandStreamParser {
public:
    /**
     * @param std::span<const std::byte> commandBytes Borrowed command bytes
     * @return std::expected<std::vector<RenderingCommandView>, std::string_view> Parsed commands,
     *         or a stable reason
     */
    [[nodiscard]] static std::expected<std::vector<RenderingCommandView>, std::string_view> parse(
        std::span<const std::byte> commandBytes) noexcept;
};

} // namespace BarriEww::Rendering::Interoperability
