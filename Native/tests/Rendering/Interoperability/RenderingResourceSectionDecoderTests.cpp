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

void writeResourceHandle(std::vector<std::byte>& payload, std::size_t rowBase,
                         std::uint64_t registryIdentifier, std::uint32_t slotIndex,
                         std::uint32_t kindCode, std::uint64_t slotGeneration) {
    writeUint64(payload, rowBase + 0u, registryIdentifier);
    writeUint32(payload, rowBase + 8u, slotIndex);
    writeUint32(payload, rowBase + 12u, kindCode);
    writeUint64(payload, rowBase + 16u, slotGeneration);
    writeUint64(payload, rowBase + 24u, 0u);
}

void writeBufferRange(std::vector<std::byte>& payload, std::size_t rowBase,
                      std::uint64_t byteOffset, std::uint64_t byteLength) {
    writeUint32(payload, rowBase + 0u, 1u);
    writeUint64(payload, rowBase + 24u, byteOffset);
    writeUint64(payload, rowBase + 32u, byteLength);
}

void writeImageRange(std::vector<std::byte>& payload, std::size_t rowBase) {
    writeUint32(payload, rowBase + 0u, 2u);
    writeUint32(payload, rowBase + 4u, 1u);
    writeUint32(payload, rowBase + 8u, 0u);
    writeUint32(payload, rowBase + 12u, 1u);
    writeUint32(payload, rowBase + 16u, 0u);
    writeUint32(payload, rowBase + 20u, 1u);
}

struct ResourceFixture {
    std::vector<std::byte> m_requests = std::vector<std::byte>(96u * 2u, std::byte{0});
    std::vector<std::byte> m_image_descriptions = std::vector<std::byte>(64u, std::byte{0});
    std::vector<std::byte> m_buffer_descriptions = std::vector<std::byte>(32u, std::byte{0});
    std::vector<std::byte> m_ranges = std::vector<std::byte>(40u * 2u, std::byte{0});
    std::vector<std::byte> m_completion_tokens = std::vector<std::byte>(24u, std::byte{0});
    std::vector<std::byte> m_uploads = std::vector<std::byte>(128u, std::byte{0});
    std::vector<std::byte> m_data_bytes = std::vector<std::byte>(24u, std::byte{0});
};

ResourceFixture buildValidResourceSections() {
    ResourceFixture fixture;
    // Request 0: asset image with one initial range and one producer token.
    writeResourceHandle(fixture.m_requests, 0u, 5u, 3u, 1u, 9u);
    writeUint64(fixture.m_requests, 32u, 2u);
    writeUint64(fixture.m_requests, 40u, 3u);
    writeUint32(fixture.m_requests, 48u, 1u);
    writeUint32(fixture.m_requests, 52u, 2u);
    writeUint64(fixture.m_requests, 56u, 0u);
    writeUint32(fixture.m_requests, 64u, 0u);
    writeUint32(fixture.m_requests, 68u, 1u);
    writeUint32(fixture.m_requests, 72u, 0u);
    writeUint32(fixture.m_requests, 76u, 1u);
    writeUint64(fixture.m_requests, 80u, 0u);

    // Request 1: persistent buffer with one initial range and an upload.
    writeResourceHandle(fixture.m_requests, 96u, 6u, 1u, 2u, 4u);
    writeUint64(fixture.m_requests, 96u + 32u, 4u);
    writeUint64(fixture.m_requests, 96u + 40u, 5u);
    writeUint32(fixture.m_requests, 96u + 48u, 2u);
    writeUint32(fixture.m_requests, 96u + 52u, 3u);
    writeUint64(fixture.m_requests, 96u + 56u, 0u);
    writeUint32(fixture.m_requests, 96u + 64u, 1u);
    writeUint32(fixture.m_requests, 96u + 68u, 1u);
    writeUint32(fixture.m_requests, 96u + 72u, 0u);
    writeUint32(fixture.m_requests, 96u + 76u, 0u);
    writeUint64(fixture.m_requests, 96u + 80u, 0u);

    // Image description: R8G8B8A8_UNORM, 320x240x1, one mip and layer, sampled|color.
    writeUint32(fixture.m_image_descriptions, 0u, 1u);
    writeUint32(fixture.m_image_descriptions, 4u, 320u);
    writeUint32(fixture.m_image_descriptions, 8u, 240u);
    writeUint32(fixture.m_image_descriptions, 12u, 1u);
    writeUint32(fixture.m_image_descriptions, 16u, 1u);
    writeUint32(fixture.m_image_descriptions, 20u, 1u);
    writeUint32(fixture.m_image_descriptions, 24u, 1u);
    writeUint32(fixture.m_image_descriptions, 28u, 2u);
    writeUint64(fixture.m_image_descriptions, 32u, 1u | 2u);

    // Buffer description: 4096 bytes, 256 alignment, transfer destination, mapped upload.
    writeUint64(fixture.m_buffer_descriptions, 0u, 4096u);
    writeUint64(fixture.m_buffer_descriptions, 8u, 256u);
    writeUint64(fixture.m_buffer_descriptions, 16u, 256u);
    writeUint32(fixture.m_buffer_descriptions, 24u, 2u);

    writeImageRange(fixture.m_ranges, 0u);
    writeBufferRange(fixture.m_ranges, 40u, 0u, 16u);

    writeUint64(fixture.m_completion_tokens, 0u, 2u);
    writeUint32(fixture.m_completion_tokens, 8u, 7u);
    writeUint64(fixture.m_completion_tokens, 16u, 11u);

    writeResourceHandle(fixture.m_uploads, 0u, 6u, 1u, 2u, 4u);
    writeBufferRange(fixture.m_uploads, 32u, 0u, 16u);
    writeUint32(fixture.m_uploads, 72u, 1u);
    writeUint64(fixture.m_uploads, 80u, 8u);
    writeUint64(fixture.m_uploads, 88u, 16u);
    writeUint64(fixture.m_uploads, 112u, 7u);
    writeUint64(fixture.m_uploads, 120u, 1u);

    for (std::size_t byteIndex = 8u; byteIndex < 24u; ++byteIndex) {
        fixture.m_data_bytes[byteIndex] = static_cast<std::byte>(0x5A);
    }
    return fixture;
}

std::vector<std::byte> buildEnvelope(const ResourceFixture& fixture) {
    struct SectionSpec {
        std::uint32_t m_type;
        std::uint32_t m_stride;
        const std::vector<std::byte>* m_payload;
    };
    const std::vector<SectionSpec> specs{
        {20u, 96u, &fixture.m_requests},
        {21u, 64u, &fixture.m_image_descriptions},
        {22u, 32u, &fixture.m_buffer_descriptions},
        {23u, 40u, &fixture.m_ranges},
        {24u, 24u, &fixture.m_completion_tokens},
        {25u, 128u, &fixture.m_uploads},
        {33u, 1u, &fixture.m_data_bytes},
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
    writeUint32(bytes, 12u, 2u);
    writeUint64(bytes, 16u, totalByteSize);
    writeUint64(bytes, 24u, 1u);
    writeUint64(bytes, 32u, 11u);
    writeUint64(bytes, 40u, 12u);
    writeUint64(bytes, 48u, 13u);
    writeUint64(bytes, 56u, 14u);
    writeUint64(bytes, 64u, RenderingRequestView::m_header_byte_size);
    writeUint32(bytes, 72u, static_cast<std::uint32_t>(specs.size()));
    for (std::size_t sectionIndex = 0u; sectionIndex < specs.size(); ++sectionIndex) {
        const SectionSpec& spec = specs[sectionIndex];
        const std::size_t entryOffset = 96u + sectionIndex * 32u;
        writeUint32(bytes, entryOffset, spec.m_type);
        writeUint32(bytes, entryOffset + 4u, spec.m_stride);
        writeUint64(bytes, entryOffset + 8u, offsets[sectionIndex]);
        writeUint64(bytes, entryOffset + 16u, spec.m_payload->size() / spec.m_stride);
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

std::expected<RenderingResourceSections, std::string_view> decodeResources(
    const ResourceFixture& fixture) {
    const std::vector<std::byte> bytes = buildEnvelope(fixture);
    const auto view = RenderingRequestDecoder::decode(asSpan(bytes));
    if (!view.has_value()) {
        return std::unexpected(view.error());
    }
    return RenderingRequestDecoder::decodeResourceSections(view.value());
}

} // namespace

TEST_CASE("Resource section decoder accepts coherent requests, descriptions and uploads") {
    const ResourceFixture fixture = buildValidResourceSections();

    const auto decoded = decodeResources(fixture);

    REQUIRE(decoded.has_value());
    const RenderingResourceSections& resources = decoded.value();
    REQUIRE(resources.m_requests.size() == 2u);
    REQUIRE(resources.m_requests[0].m_resource_handle.m_resource_kind
            == Foundation::ResourceKind::IMAGE);
    REQUIRE(resources.m_requests[0].m_description_kind == 1u);
    REQUIRE(resources.m_requests[0].m_ownership == Resources::ResourceOwnership::ASSET);
    REQUIRE(resources.m_requests[0].m_initial_range_window.m_item_count == 1u);
    REQUIRE(resources.m_requests[0].m_producer_completion_window.m_item_count == 1u);
    REQUIRE(resources.m_requests[1].m_resource_handle.m_resource_kind
            == Foundation::ResourceKind::BUFFER);
    REQUIRE(resources.m_requests[1].m_ownership == Resources::ResourceOwnership::PERSISTENT);

    REQUIRE(resources.m_image_descriptions.size() == 1u);
    REQUIRE(resources.m_image_descriptions[0].m_format == 1u);
    REQUIRE(resources.m_image_descriptions[0].m_width == 320u);
    REQUIRE(resources.m_image_descriptions[0].m_dimension
            == Resources::ImageDimension::TWO_DIMENSIONAL);
    REQUIRE(resources.m_image_descriptions[0].m_usage_mask == 3u);

    REQUIRE(resources.m_buffer_descriptions.size() == 1u);
    REQUIRE(resources.m_buffer_descriptions[0].m_alignment == 256u);
    REQUIRE(resources.m_buffer_descriptions[0].m_memory_kind
            == CommandStreamBufferMemoryKind::HostVisiblePersistentMapped);

    REQUIRE(resources.m_ranges.size() == 2u);
    REQUIRE(resources.m_ranges[0].isImageRange());
    REQUIRE(resources.m_ranges[1].isBufferRange());
    REQUIRE(resources.m_completion_tokens.size() == 1u);
    REQUIRE(resources.m_completion_tokens[0].m_submission_sequence == 11u);
    REQUIRE(resources.m_uploads.size() == 1u);
    REQUIRE(resources.m_uploads[0].m_upload_kind
            == Resources::ResourceUploadKind::HOST_WRITE);
    REQUIRE(resources.m_uploads[0].m_byte_count == 16u);
    REQUIRE(resources.m_data_bytes.size() == 24u);
}

TEST_CASE("Resource section decoder rejects malformed requests and uploads") {
    SECTION("non-zero request reserved words") {
        ResourceFixture fixture = buildValidResourceSections();
        writeUint64(fixture.m_requests, 88u, 1u);
        REQUIRE_FALSE(decodeResources(fixture).has_value());
    }
    SECTION("unknown ownership code") {
        ResourceFixture fixture = buildValidResourceSections();
        writeUint32(fixture.m_requests, 52u, 9u);
        REQUIRE_FALSE(decodeResources(fixture).has_value());
    }
    SECTION("description kind differs from the handle kind") {
        ResourceFixture fixture = buildValidResourceSections();
        writeUint32(fixture.m_requests, 48u, 2u);
        REQUIRE_FALSE(decodeResources(fixture).has_value());
    }
    SECTION("description index leaves its table") {
        ResourceFixture fixture = buildValidResourceSections();
        writeUint64(fixture.m_requests, 56u, 4u);
        REQUIRE_FALSE(decodeResources(fixture).has_value());
    }
    SECTION("initial range kind differs from the description kind") {
        ResourceFixture fixture = buildValidResourceSections();
        writeBufferRange(fixture.m_ranges, 0u, 0u, 16u);
        REQUIRE_FALSE(decodeResources(fixture).has_value());
    }
    SECTION("absent buffer placement on an owned buffer") {
        ResourceFixture fixture = buildValidResourceSections();
        writeUint32(fixture.m_buffer_descriptions, 24u, 0u);
        REQUIRE_FALSE(decodeResources(fixture).has_value());
    }
    SECTION("duplicate request handles") {
        ResourceFixture fixture = buildValidResourceSections();
        writeResourceHandle(fixture.m_requests, 96u, 5u, 3u, 1u, 9u);
        writeUint32(fixture.m_requests, 96u + 48u, 1u);
        writeUint32(fixture.m_requests, 96u + 64u, 0u);
        writeUint32(fixture.m_requests, 96u + 68u, 1u);
        writeUint32(fixture.m_requests, 96u + 76u, 0u);
        REQUIRE_FALSE(decodeResources(fixture).has_value());
    }
    SECTION("upload target is not requested") {
        ResourceFixture fixture = buildValidResourceSections();
        writeResourceHandle(fixture.m_uploads, 0u, 6u, 2u, 2u, 4u);
        REQUIRE_FALSE(decodeResources(fixture).has_value());
    }
    SECTION("upload byte count differs from its range") {
        ResourceFixture fixture = buildValidResourceSections();
        writeUint64(fixture.m_uploads, 88u, 15u);
        REQUIRE_FALSE(decodeResources(fixture).has_value());
    }
    SECTION("upload bytes leave the data section") {
        ResourceFixture fixture = buildValidResourceSections();
        writeUint64(fixture.m_uploads, 80u, 16u);
        REQUIRE_FALSE(decodeResources(fixture).has_value());
    }
    SECTION("duplicate upload identifiers") {
        ResourceFixture fixture = buildValidResourceSections();
        std::vector<std::byte> duplicatedUploads = fixture.m_uploads;
        duplicatedUploads.resize(128u * 2u, std::byte{0});
        for (std::size_t byteIndex = 0u; byteIndex < 128u; ++byteIndex) {
            duplicatedUploads[128u + byteIndex] = fixture.m_uploads[byteIndex];
        }
        fixture.m_uploads = duplicatedUploads;
        REQUIRE_FALSE(decodeResources(fixture).has_value());
    }
    SECTION("image description sample count is unsupported") {
        ResourceFixture fixture = buildValidResourceSections();
        writeUint32(fixture.m_image_descriptions, 24u, 3u);
        REQUIRE_FALSE(decodeResources(fixture).has_value());
    }
    SECTION("buffer alignment is not a power of two") {
        ResourceFixture fixture = buildValidResourceSections();
        writeUint64(fixture.m_buffer_descriptions, 8u, 192u);
        REQUIRE_FALSE(decodeResources(fixture).has_value());
    }
}
