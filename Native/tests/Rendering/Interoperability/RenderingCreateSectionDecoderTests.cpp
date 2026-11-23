#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstddef>
#include <cstdint>
#include <span>
#include <vector>

using namespace BarriEww;
using namespace BarriEww::Rendering;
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

struct CreateFixture {
    std::vector<std::byte> m_create = std::vector<std::byte>(128u, std::byte{0});
    std::vector<std::byte> m_limits = std::vector<std::byte>(128u, std::byte{0});
};

CreateFixture buildValidCreate() {
    CreateFixture fixture;
    writeUint64(fixture.m_create, 0u, 1u);
    writeUint64(fixture.m_create, 8u, 2u);
    writeUint64(fixture.m_create, 16u, 3u);
    writeUint64(fixture.m_create, 24u, 4u);
    writeUint64(fixture.m_create, 32u, 5u);
    writeUint64(fixture.m_create, 40u, 6u);
    writeUint64(fixture.m_create, 48u, 7u);
    writeUint64(fixture.m_create, 56u, 8u);
    writeUint32(fixture.m_create, 64u, 9u);
    writeUint32(fixture.m_create, 68u, 10u);
    writeUint32(fixture.m_create, 72u, 4u);
    writeUint32(fixture.m_create, 76u, 32u);
    writeUint32(fixture.m_create, 80u, 3u);
    writeUint32(fixture.m_create, 84u, 14u);
    writeUint64(fixture.m_create, 88u, 256u);
    writeUint64(fixture.m_create, 96u, 65536u);
    writeUint64(fixture.m_create, 104u, 4096u);
    writeUint64(fixture.m_create, 112u, 3u);
    writeUint64(fixture.m_create, 120u, 1000000000u);

    const std::uint64_t limits[12] = {64u, 4096u, 8192u, 8u, 256u, 65536u,
                                      1048576u, 3u, 4u, 8u, 6u, 536870912u};
    for (std::size_t limitIndex = 0u; limitIndex < 12u; ++limitIndex) {
        writeUint64(fixture.m_limits, 8u * limitIndex, limits[limitIndex]);
    }
    writeUint64(fixture.m_limits, 96u, 64u);
    writeUint64(fixture.m_limits, 104u, 1024u);
    writeUint64(fixture.m_limits, 112u, 128u);
    return fixture;
}

std::vector<std::byte> buildEnvelope(const CreateFixture& fixture) {
    struct SectionSpec {
        std::uint32_t m_type;
        std::uint32_t m_stride;
        const std::vector<std::byte>* m_payload;
    };
    const std::vector<SectionSpec> specs{
        {1u, 128u, &fixture.m_create},
        {2u, 128u, &fixture.m_limits},
    };
    std::uint64_t cursor = 96u + static_cast<std::uint64_t>(specs.size()) * 32u;
    cursor = (cursor + 7u) & ~7ull;
    std::vector<std::uint64_t> offsets;
    for (const SectionSpec& spec : specs) {
        offsets.push_back(cursor);
        cursor += spec.m_payload->size();
        cursor = (cursor + 7u) & ~7ull;
    }
    const std::uint64_t totalByteSize = cursor;
    std::vector<std::byte> bytes(static_cast<std::size_t>(totalByteSize), std::byte{0});
    writeUint32(bytes, 0u, RenderingRequestView::m_magic);
    writeUint16(bytes, 4u, RenderingRequestView::m_major_version);
    writeUint16(bytes, 6u, RenderingRequestView::m_minor_version);
    writeUint32(bytes, 8u, RenderingRequestView::m_header_byte_size);
    writeUint32(bytes, 12u, 1u);
    writeUint64(bytes, 16u, totalByteSize);
    writeUint64(bytes, 24u, 1u);
    writeUint64(bytes, 64u, RenderingRequestView::m_header_byte_size);
    writeUint32(bytes, 72u, static_cast<std::uint32_t>(specs.size()));
    for (std::size_t sectionIndex = 0u; sectionIndex < specs.size(); ++sectionIndex) {
        const SectionSpec& spec = specs[sectionIndex];
        const std::size_t entryOffset = 96u + sectionIndex * 32u;
        writeUint32(bytes, entryOffset, spec.m_type);
        writeUint32(bytes, entryOffset + 4u, spec.m_stride);
        writeUint64(bytes, entryOffset + 8u, offsets[sectionIndex]);
        writeUint64(bytes, entryOffset + 16u, 1u);
        writeUint64(bytes, entryOffset + 24u, spec.m_payload->size());
        for (std::size_t byteIndex = 0u; byteIndex < spec.m_payload->size(); ++byteIndex) {
            bytes[static_cast<std::size_t>(offsets[sectionIndex]) + byteIndex] =
                (*spec.m_payload)[byteIndex];
        }
    }
    return bytes;
}

std::span<const std::byte> asSpan(const std::vector<std::byte>& bytes) {
    return std::span<const std::byte>(bytes.data(), bytes.size());
}

std::expected<RenderingCreateSections, std::string_view> decodeCreate(
    const CreateFixture& fixture) {
    const std::vector<std::byte> bytes = buildEnvelope(fixture);
    const auto view = RenderingRequestDecoder::decode(asSpan(bytes));
    if (!view.has_value()) {
        return std::unexpected(view.error());
    }
    return RenderingRequestDecoder::decodeCreateSections(view.value());
}

} // namespace

TEST_CASE("Create section decoder accepts coherent bootstrap records") {
    const CreateFixture fixture = buildValidCreate();

    const auto decoded = decodeCreate(fixture);

    REQUIRE(decoded.has_value());
    const RenderingCreateSections& sections = decoded.value();
    REQUIRE(sections.m_create.m_logical_device_handle == 3u);
    REQUIRE(sections.m_create.m_device_generation == 7u);
    REQUIRE(sections.m_create.m_worker_count == 4u);
    REQUIRE(sections.m_create.m_enabled_api_version == 14u);
    REQUIRE(sections.m_create.m_maximum_tasks_per_execution == 256u);
    REQUIRE(sections.m_create.m_enabled_capability_mask == 3u);
    REQUIRE(sections.m_create.m_shutdown_timeout_nanoseconds == 1000000000u);
    REQUIRE(sections.m_limits.m_foundation_limits[0] == 64u);
    REQUIRE(sections.m_limits.m_foundation_limits[11] == 536870912u);
    REQUIRE(sections.m_limits.m_maximum_receipt_count == 64u);
    REQUIRE(sections.m_limits.m_maximum_barrier_count == 128u);
}

TEST_CASE("Create section decoder rejects malformed bootstrap records") {
    SECTION("unknown capability bit") {
        CreateFixture fixture = buildValidCreate();
        writeUint64(fixture.m_create, 112u, 1ull << 20u);
        REQUIRE_FALSE(decodeCreate(fixture).has_value());
    }
    SECTION("zero worker count") {
        CreateFixture fixture = buildValidCreate();
        writeUint32(fixture.m_create, 72u, 0u);
        REQUIRE_FALSE(decodeCreate(fixture).has_value());
    }
    SECTION("present queue without a surface") {
        CreateFixture fixture = buildValidCreate();
        writeUint64(fixture.m_create, 32u, 5u);
        writeUint64(fixture.m_create, 40u, 0u);
        REQUIRE_FALSE(decodeCreate(fixture).has_value());
    }
    SECTION("task budgets disagree") {
        CreateFixture fixture = buildValidCreate();
        writeUint64(fixture.m_limits, 32u, 512u);
        REQUIRE_FALSE(decodeCreate(fixture).has_value());
    }
    SECTION("zero foundation limit") {
        CreateFixture fixture = buildValidCreate();
        writeUint64(fixture.m_limits, 16u, 0u);
        REQUIRE_FALSE(decodeCreate(fixture).has_value());
    }
    SECTION("non-zero limits reserved words") {
        CreateFixture fixture = buildValidCreate();
        writeUint64(fixture.m_limits, 120u, 1u);
        REQUIRE_FALSE(decodeCreate(fixture).has_value());
    }
    SECTION("missing limits section") {
        CreateFixture fixture = buildValidCreate();
        fixture.m_limits.clear();
        REQUIRE_FALSE(decodeCreate(fixture).has_value());
    }
}
