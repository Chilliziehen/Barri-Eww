#include "BarriEww/Rendering/Interoperability/RenderingCommandStream.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstddef>
#include <cstdint>
#include <span>
#include <vector>

using namespace BarriEww::Rendering::Interoperability;

namespace {

void writeUint16(std::vector<std::byte>& bytes, std::size_t offset, std::uint16_t value) {
    bytes[offset] = static_cast<std::byte>(value & 0xFFu);
    bytes[offset + 1u] = static_cast<std::byte>((value >> 8u) & 0xFFu);
}

void writeUint32(std::vector<std::byte>& bytes, std::size_t offset, std::uint32_t value) {
    for (std::size_t byteIndex = 0u; byteIndex < 4u; ++byteIndex) {
        bytes[offset + byteIndex] =
            static_cast<std::byte>((value >> (8u * byteIndex)) & 0xFFu);
    }
}

std::uint32_t readUint32(std::span<const std::byte> bytes, std::size_t offset) {
    std::uint32_t value = 0u;
    for (std::size_t byteIndex = 0u; byteIndex < 4u; ++byteIndex) {
        value |= std::to_integer<std::uint32_t>(bytes[offset + byteIndex]) << (8u * byteIndex);
    }
    return value;
}

std::vector<std::byte> buildStream() {
    std::vector<std::byte> stream(200u, std::byte{0});
    // PushConstants: byteCount 8, data at 24, logical size 32.
    writeUint16(stream, 0u, RenderingCommandLayout::m_opcode_push_constants);
    writeUint32(stream, 4u, 32u);
    writeUint32(stream, 8u, 16u);
    writeUint32(stream, 12u, 1u);
    writeUint32(stream, 16u, 8u);
    // BindResourceBindings: two dynamic offsets, logical size 24 + 8 = 32.
    writeUint16(stream, 32u, RenderingCommandLayout::m_opcode_bind_resource_bindings);
    writeUint32(stream, 36u, 32u);
    writeUint32(stream, 40u, 7u);
    writeUint32(stream, 44u, RenderingCommandLayout::m_bind_point_graphics);
    writeUint32(stream, 48u, 0u);
    writeUint32(stream, 52u, 2u);
    writeUint32(stream, 56u, 64u);
    writeUint32(stream, 60u, 128u);
    // ClearDepthStencilImage: exactly 48 bytes, viewport aligned span 48.
    writeUint16(stream, 64u, RenderingCommandLayout::m_opcode_clear_depth_stencil_image);
    writeUint32(stream, 68u, 48u);
    writeUint32(stream, 72u, 3u);
    writeUint32(stream, 76u, 2u);
    writeUint32(stream, 80u, 0x3F800000u);
    writeUint32(stream, 84u, 7u);
    writeUint32(stream, 88u, 2u);
    writeUint32(stream, 92u, 0u);
    writeUint32(stream, 96u, 1u);
    writeUint32(stream, 100u, 0u);
    writeUint32(stream, 104u, 2u);
    return stream;
}

} // namespace

TEST_CASE("Command stream parser decodes the three 0.2 command layouts") {
    const std::vector<std::byte> stream = buildStream();

    const auto commands = RenderingCommandStreamParser::parse(
        std::span<const std::byte>(stream.data(), 112u));

    REQUIRE(commands.has_value());
    REQUIRE(commands->size() == 3u);
    const RenderingCommandView& pushConstants = commands->at(0);
    REQUIRE(pushConstants.m_opcode == RenderingCommandLayout::m_opcode_push_constants);
    REQUIRE(pushConstants.m_byte_size == 32u);
    REQUIRE(pushConstants.m_span_byte_size == 32u);
    REQUIRE(readUint32(pushConstants.m_payload,
            RenderingCommandLayout::m_push_constants_offset_field_offset) == 16u);
    REQUIRE(readUint32(pushConstants.m_payload,
            RenderingCommandLayout::m_push_constants_byte_count_offset) == 8u);

    const RenderingCommandView& bindings = commands->at(1);
    REQUIRE(bindings.m_opcode == RenderingCommandLayout::m_opcode_bind_resource_bindings);
    REQUIRE(readUint32(bindings.m_payload,
            RenderingCommandLayout::m_bind_bindings_slot_offset) == 7u);
    REQUIRE(readUint32(bindings.m_payload,
            RenderingCommandLayout::m_bind_bindings_dynamic_offset_count_offset) == 2u);
    REQUIRE(readUint32(bindings.m_payload,
            RenderingCommandLayout::m_bind_bindings_dynamic_offsets_offset) == 64u);
    REQUIRE(readUint32(bindings.m_payload,
            RenderingCommandLayout::m_bind_bindings_dynamic_offsets_offset + 4u) == 128u);

    const RenderingCommandView& clearDepth = commands->at(2);
    REQUIRE(clearDepth.m_opcode == RenderingCommandLayout::m_opcode_clear_depth_stencil_image);
    REQUIRE(clearDepth.m_byte_size == 48u);
    REQUIRE(readUint32(clearDepth.m_payload,
            RenderingCommandLayout::m_clear_depth_aspect_mask_offset) == 2u);
    REQUIRE(readUint32(clearDepth.m_payload,
            RenderingCommandLayout::m_clear_depth_layer_count_offset) == 2u);
}

TEST_CASE("Command stream parser pads commands to eight-byte alignment") {
    std::vector<std::byte> stream(64u, std::byte{0});
    writeUint16(stream, 0u, RenderingCommandLayout::m_opcode_push_constants);
    writeUint32(stream, 4u, 28u);
    writeUint32(stream, 16u, 4u);
    writeUint16(stream, 32u, RenderingCommandLayout::m_opcode_bind_resource_bindings);
    writeUint32(stream, 36u, 24u);
    writeUint32(stream, 44u, 1u);
    writeUint32(stream, 48u, 0u);
    writeUint32(stream, 52u, 0u);

    const auto commands = RenderingCommandStreamParser::parse(
        std::span<const std::byte>(stream.data(), 56u));

    REQUIRE(commands.has_value());
    REQUIRE(commands->size() == 2u);
    REQUIRE(commands->at(0).m_byte_size == 28u);
    REQUIRE(commands->at(0).m_span_byte_size == 32u);
    REQUIRE(commands->at(1).m_opcode == RenderingCommandLayout::m_opcode_bind_resource_bindings);
}

TEST_CASE("Command stream parser rejects malformed streams") {
    SECTION("unknown opcode") {
        std::vector<std::byte> stream(16u, std::byte{0});
        writeUint16(stream, 0u, 0x7777u);
        writeUint32(stream, 4u, 16u);
        REQUIRE_FALSE(RenderingCommandStreamParser::parse(
            std::span<const std::byte>(stream.data(), stream.size())).has_value());
    }
    SECTION("non-zero reserved word") {
        std::vector<std::byte> stream = buildStream();
        writeUint16(stream, 2u, 1u);
        REQUIRE_FALSE(RenderingCommandStreamParser::parse(
            std::span<const std::byte>(stream.data(), 112u)).has_value());
    }
    SECTION("byte size smaller than the header") {
        std::vector<std::byte> stream(16u, std::byte{0});
        writeUint16(stream, 0u, RenderingCommandLayout::m_opcode_clear_depth_stencil_image);
        writeUint32(stream, 4u, 4u);
        REQUIRE_FALSE(RenderingCommandStreamParser::parse(
            std::span<const std::byte>(stream.data(), stream.size())).has_value());
    }
    SECTION("push constant byte count is inconsistent") {
        std::vector<std::byte> stream = buildStream();
        writeUint32(stream, 16u, 12u);
        REQUIRE_FALSE(RenderingCommandStreamParser::parse(
            std::span<const std::byte>(stream.data(), 112u)).has_value());
    }
    SECTION("push constant byte count is not word aligned") {
        std::vector<std::byte> stream = buildStream();
        writeUint32(stream, 16u, 6u);
        writeUint32(stream, 4u, 30u);
        REQUIRE_FALSE(RenderingCommandStreamParser::parse(
            std::span<const std::byte>(stream.data(), 112u)).has_value());
    }
    SECTION("dynamic offset count disagrees with byte size") {
        std::vector<std::byte> stream = buildStream();
        writeUint32(stream, 52u, 3u);
        REQUIRE_FALSE(RenderingCommandStreamParser::parse(
            std::span<const std::byte>(stream.data(), 112u)).has_value());
    }
    SECTION("depth clear size is not exactly 48") {
        std::vector<std::byte> stream = buildStream();
        writeUint32(stream, 68u, 56u);
        REQUIRE_FALSE(RenderingCommandStreamParser::parse(
            std::span<const std::byte>(stream.data(), 112u)).has_value());
    }
    SECTION("stream ends inside a header") {
        std::vector<std::byte> stream = buildStream();
        REQUIRE_FALSE(RenderingCommandStreamParser::parse(
            std::span<const std::byte>(stream.data(), 4u)).has_value());
    }
}
