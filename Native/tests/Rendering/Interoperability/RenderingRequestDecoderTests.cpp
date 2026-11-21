#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"

#include <catch2/catch_test_macros.hpp>

#include <array>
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

void writeUint64(std::vector<std::byte>& bytes, std::size_t offset, std::uint64_t value) {
    for (std::size_t byteIndex = 0u; byteIndex < 8u; ++byteIndex) {
        bytes[offset + byteIndex] =
            static_cast<std::byte>((value >> (8u * byteIndex)) & 0xFFu);
    }
}

struct EnvelopeFixture {
    std::vector<std::byte> m_bytes;
    std::uint64_t m_total_byte_size = 0u;
};

EnvelopeFixture buildEnvelope(std::uint32_t section_count) {
    EnvelopeFixture fixture;
    const std::uint64_t directory_end =
        96u + static_cast<std::uint64_t>(section_count) * 32u;
    const std::uint64_t total_byte_size = directory_end + 16u;
    fixture.m_bytes.assign(static_cast<std::size_t>(total_byte_size), std::byte{0});
    fixture.m_total_byte_size = total_byte_size;
    auto& bytes = fixture.m_bytes;
    writeUint32(bytes, 0u, RenderingRequestView::m_magic);
    writeUint16(bytes, 4u, RenderingRequestView::m_major_version);
    writeUint16(bytes, 6u, RenderingRequestView::m_minor_version);
    writeUint32(bytes, 8u, RenderingRequestView::m_header_byte_size);
    writeUint32(bytes, 12u, 7u);
    writeUint64(bytes, 16u, total_byte_size);
    writeUint64(bytes, 24u, 3u);
    writeUint64(bytes, 32u, 11u);
    writeUint64(bytes, 40u, 12u);
    writeUint64(bytes, 48u, 13u);
    writeUint64(bytes, 56u, 14u);
    writeUint64(bytes, 64u, RenderingRequestView::m_header_byte_size);
    writeUint32(bytes, 72u, section_count);
    writeUint64(bytes, 80u, 0u);
    if (section_count >= 1u) {
        writeUint32(bytes, 96u, 15u);
        writeUint32(bytes, 100u, 8u);
        writeUint64(bytes, 104u, directory_end);
        writeUint64(bytes, 112u, 2u);
        writeUint64(bytes, 120u, 16u);
    }
    return fixture;
}

std::span<const std::byte> asSpan(const std::vector<std::byte>& bytes) {
    return std::span<const std::byte>(bytes.data(), bytes.size());
}

} // namespace

TEST_CASE("Rendering request decoder accepts a well-formed envelope") {
    EnvelopeFixture fixture = buildEnvelope(1u);

    const auto decoded = RenderingRequestDecoder::decode(asSpan(fixture.m_bytes));

    REQUIRE(decoded.has_value());
    const RenderingRequestView& request = decoded.value();
    REQUIRE(request.getOperationCode() == 7u);
    REQUIRE(request.getRequestSequence() == 3u);
    REQUIRE(request.getGraphIdentifier() == 11u);
    REQUIRE(request.getDefinitionRevision() == 12u);
    REQUIRE(request.getExecutionSequence() == 13u);
    REQUIRE(request.getViewIdentifier() == 14u);
    REQUIRE(request.getSections().size() == 1u);
    const auto section = request.findSection(15u);
    REQUIRE(section.has_value());
    REQUIRE(section->m_stride == 8u);
    REQUIRE(section->m_element_count == 2u);
    REQUIRE(request.payloadOf(section.value()).size() == 16u);
    REQUIRE_FALSE(request.findSection(33u).has_value());
}

TEST_CASE("Rendering request decoder rejects structural violations") {
    EnvelopeFixture fixture = buildEnvelope(1u);

    SECTION("magic") {
        fixture.m_bytes[0] = static_cast<std::byte>(0);
        REQUIRE_FALSE(RenderingRequestDecoder::decode(asSpan(fixture.m_bytes)).has_value());
    }
    SECTION("version") {
        writeUint16(fixture.m_bytes, 6u, 1u);
        REQUIRE_FALSE(RenderingRequestDecoder::decode(asSpan(fixture.m_bytes)).has_value());
    }
    SECTION("header size") {
        writeUint32(fixture.m_bytes, 8u, 64u);
        REQUIRE_FALSE(RenderingRequestDecoder::decode(asSpan(fixture.m_bytes)).has_value());
    }
    SECTION("total size beyond the buffer") {
        writeUint64(fixture.m_bytes, 16u, fixture.m_total_byte_size + 8u);
        REQUIRE_FALSE(RenderingRequestDecoder::decode(asSpan(fixture.m_bytes)).has_value());
    }
    SECTION("reserved fields") {
        writeUint32(fixture.m_bytes, 76u, 1u);
        REQUIRE_FALSE(RenderingRequestDecoder::decode(asSpan(fixture.m_bytes)).has_value());
    }
    SECTION("section size mismatch") {
        writeUint64(fixture.m_bytes, 120u, 8u);
        REQUIRE_FALSE(RenderingRequestDecoder::decode(asSpan(fixture.m_bytes)).has_value());
    }
    SECTION("section payload leaves the envelope") {
        writeUint64(fixture.m_bytes, 104u, fixture.m_total_byte_size);
        REQUIRE_FALSE(RenderingRequestDecoder::decode(asSpan(fixture.m_bytes)).has_value());
    }
    SECTION("truncated buffer") {
        fixture.m_bytes.resize(64u);
        REQUIRE_FALSE(RenderingRequestDecoder::decode(asSpan(fixture.m_bytes)).has_value());
    }
}

TEST_CASE("Rendering request decoder rejects unordered or duplicate sections") {
    EnvelopeFixture fixture = buildEnvelope(2u);
    // First entry stays 15; second entry repeats the same type.
    writeUint32(fixture.m_bytes, 128u, 15u);
    writeUint32(fixture.m_bytes, 132u, 8u);
    writeUint64(fixture.m_bytes, 136u, fixture.m_total_byte_size - 16u);
    writeUint64(fixture.m_bytes, 144u, 2u);
    writeUint64(fixture.m_bytes, 152u, 16u);

    REQUIRE_FALSE(RenderingRequestDecoder::decode(asSpan(fixture.m_bytes)).has_value());
}
