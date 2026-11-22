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
    writeUint32(payload, rowBase + 12u, 1u);
    writeUint32(payload, rowBase + 20u, 1u);
}

struct MaterialFixture {
    std::vector<std::byte> m_materials = std::vector<std::byte>(128u, std::byte{0});
    std::vector<std::byte> m_textures = std::vector<std::byte>(96u, std::byte{0});
    std::vector<std::byte> m_samplers = std::vector<std::byte>(64u, std::byte{0});
    std::vector<std::byte> m_binding_layouts = std::vector<std::byte>(32u, std::byte{0});
    std::vector<std::byte> m_layout_bindings = std::vector<std::byte>(32u, std::byte{0});
    std::vector<std::byte> m_pipelines = std::vector<std::byte>(160u, std::byte{0});
    std::vector<std::byte> m_shader_blobs = std::vector<std::byte>(64u, std::byte{0});
    std::vector<std::byte> m_data_bytes = std::vector<std::byte>(96u, std::byte{0});
};

MaterialFixture buildValidMaterialSections() {
    MaterialFixture fixture;
    writeUint64(fixture.m_materials, 0u, 21u);
    writeResourceHandle(fixture.m_materials, 8u, 6u, 1u, 2u, 4u);
    writeBufferRange(fixture.m_materials, 40u, 0u, 256u);
    writeUint64(fixture.m_materials, 80u, 3u);
    writeUint64(fixture.m_materials, 88u, 4u);
    writeUint32(fixture.m_materials, 96u, 0u);
    writeUint32(fixture.m_materials, 100u, 1u);
    writeUint32(fixture.m_materials, 104u, 0u);
    writeUint32(fixture.m_materials, 108u, 0u);

    writeUint64(fixture.m_textures, 0u, 5u);
    writeResourceHandle(fixture.m_textures, 8u, 5u, 3u, 1u, 9u);
    writeImageRange(fixture.m_textures, 40u);
    writeUint32(fixture.m_textures, 80u, 0u);
    writeUint32(fixture.m_textures, 84u, 7u);
    writeUint32(fixture.m_textures, 88u, 3u);
    writeUint32(fixture.m_textures, 92u, 0u);

    writeUint32(fixture.m_samplers, 0u, 2u);
    writeUint32(fixture.m_samplers, 4u, 2u);
    writeUint32(fixture.m_samplers, 8u, 1u);
    writeUint32(fixture.m_samplers, 12u, 1u);
    writeUint32(fixture.m_samplers, 16u, 1u);
    writeUint32(fixture.m_samplers, 20u, 1u);
    writeUint32(fixture.m_samplers, 24u, 0u);
    writeUint32(fixture.m_samplers, 28u, 1u);
    writeUint32(fixture.m_samplers, 32u, 0u);
    writeUint32(fixture.m_samplers, 36u, 0x40800000u);
    writeUint32(fixture.m_samplers, 40u, 0u);
    writeUint32(fixture.m_samplers, 44u, 0x3F800000u);
    writeUint32(fixture.m_samplers, 48u, 0u);
    writeUint32(fixture.m_samplers, 52u, 1u);

    writeUint64(fixture.m_binding_layouts, 0u, 9u);
    writeUint64(fixture.m_binding_layouts, 8u, 2u);
    writeUint32(fixture.m_binding_layouts, 16u, 0u);
    writeUint32(fixture.m_binding_layouts, 20u, 1u);
    writeUint32(fixture.m_binding_layouts, 24u, 64u);
    writeUint32(fixture.m_binding_layouts, 28u, 3u);

    writeUint32(fixture.m_layout_bindings, 0u, 0u);
    writeUint32(fixture.m_layout_bindings, 4u, 7u);
    writeUint32(fixture.m_layout_bindings, 8u, 2u);
    writeUint32(fixture.m_layout_bindings, 12u, 1u);
    writeUint32(fixture.m_layout_bindings, 16u, 2u);
    writeUint32(fixture.m_layout_bindings, 20u, 4u);
    writeUint32(fixture.m_layout_bindings, 24u, 1u);

    writeUint64(fixture.m_pipelines, 0u, 31u);
    writeUint64(fixture.m_pipelines, 8u, 3u);
    writeUint32(fixture.m_pipelines, 16u, 0u);
    writeUint32(fixture.m_pipelines, 20u, 1u);
    writeUint32(fixture.m_pipelines, 24u, 0u);
    writeUint32(fixture.m_pipelines, 28u, 1u);
    writeUint32(fixture.m_pipelines, 32u, 0xFFFFFFFFu);
    writeUint32(fixture.m_pipelines, 36u, 4u);
    writeUint32(fixture.m_pipelines, 40u, 3u);
    writeUint32(fixture.m_pipelines, 44u, 1u);
    writeUint32(fixture.m_pipelines, 48u, 1u);
    writeUint32(fixture.m_pipelines, 52u, 1u);
    writeUint32(fixture.m_pipelines, 56u, 4u);
    writeUint32(fixture.m_pipelines, 60u, 1u);
    writeUint32(fixture.m_pipelines, 64u, 1u);
    writeUint32(fixture.m_pipelines, 68u, 5u);
    writeUint32(fixture.m_pipelines, 72u, 0u);
    writeUint32(fixture.m_pipelines, 76u, 3u);
    writeUint32(fixture.m_pipelines, 80u, 1u);
    writeUint32(fixture.m_pipelines, 112u, 1u);
    writeUint32(fixture.m_pipelines, 144u, 1u);

    writeUint64(fixture.m_shader_blobs, 0u, 0u);
    writeUint64(fixture.m_shader_blobs, 8u, 32u);
    writeUint64(fixture.m_shader_blobs, 16u, 2u);
    writeUint32(fixture.m_shader_blobs, 24u, 1u);
    writeUint64(fixture.m_shader_blobs, 32u, 32u);
    writeUint64(fixture.m_shader_blobs, 40u, 32u);
    writeUint64(fixture.m_shader_blobs, 48u, 2u);
    writeUint32(fixture.m_shader_blobs, 56u, 2u);
    return fixture;
}

std::vector<std::byte> buildEnvelope(const MaterialFixture& fixture) {
    struct SectionSpec {
        std::uint32_t m_type;
        std::uint32_t m_stride;
        const std::vector<std::byte>* m_payload;
    };
    const std::vector<SectionSpec> specs{
        {26u, 128u, &fixture.m_materials},
        {27u, 96u, &fixture.m_textures},
        {28u, 64u, &fixture.m_samplers},
        {29u, 32u, &fixture.m_binding_layouts},
        {30u, 32u, &fixture.m_layout_bindings},
        {31u, 160u, &fixture.m_pipelines},
        {32u, 32u, &fixture.m_shader_blobs},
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

std::expected<RenderingMaterialSections, std::string_view> decodeMaterials(
    const MaterialFixture& fixture) {
    const std::vector<std::byte> bytes = buildEnvelope(fixture);
    const auto view = RenderingRequestDecoder::decode(asSpan(bytes));
    if (!view.has_value()) {
        return std::unexpected(view.error());
    }
    return RenderingRequestDecoder::decodeMaterialSections(view.value());
}

} // namespace

TEST_CASE("Material section decoder accepts coherent material, binding and pipeline records") {
    const MaterialFixture fixture = buildValidMaterialSections();

    const auto decoded = decodeMaterials(fixture);

    REQUIRE(decoded.has_value());
    const RenderingMaterialSections& sections = decoded.value();
    REQUIRE(sections.m_material_requests.size() == 1u);
    REQUIRE(sections.m_material_requests[0].m_selection_identifier == 21u);
    REQUIRE(sections.m_material_requests[0].m_shader_version == 3u);
    REQUIRE(sections.m_material_textures.size() == 1u);
    REQUIRE(sections.m_material_textures[0].m_view_kind
            == Bindings::m_view_kind_image_two_dimensional);
    REQUIRE(sections.m_samplers.size() == 1u);
    REQUIRE(sections.m_samplers[0].m_min_filter == Bindings::SamplerFilter::LINEAR);
    REQUIRE(sections.m_samplers[0].m_border_color
            == Bindings::SamplerBorderColor::TRANSPARENT_BLACK);
    REQUIRE(sections.m_binding_layouts.size() == 1u);
    REQUIRE(sections.m_binding_layouts[0].m_push_constant_byte_count == 64u);
    REQUIRE(sections.m_layout_bindings.size() == 1u);
    REQUIRE(sections.m_layout_bindings[0].m_descriptor_kind
            == Bindings::DescriptorKind::COMBINED_IMAGE_SAMPLER);
    REQUIRE(sections.m_layout_bindings[0].m_is_optional);
    REQUIRE(sections.m_pipelines.size() == 1u);
    REQUIRE(sections.m_pipelines[0].m_kind == Bindings::m_pipeline_kind_graphics);
    REQUIRE(sections.m_pipelines[0].m_color_formats[0] == 1u);
    REQUIRE(sections.m_pipelines[0].m_blend_modes[0]
            == static_cast<std::uint32_t>(Bindings::PipelineBlendPreset::STRAIGHT_ALPHA));
    REQUIRE(sections.m_shader_blobs.size() == 2u);
    REQUIRE(sections.m_shader_blobs[1].m_blob_relative_offset == 32u);
    REQUIRE(sections.m_shader_blobs[1].m_stage_mask == Bindings::m_stage_fragment);
}

TEST_CASE("Material section decoder rejects malformed material records") {
    SECTION("unknown sampler filter code") {
        MaterialFixture fixture = buildValidMaterialSections();
        writeUint32(fixture.m_samplers, 0u, 7u);
        REQUIRE_FALSE(decodeMaterials(fixture).has_value());
    }
    SECTION("sampler levels inverted") {
        MaterialFixture fixture = buildValidMaterialSections();
        writeUint32(fixture.m_samplers, 32u, 0x41000000u);
        REQUIRE_FALSE(decodeMaterials(fixture).has_value());
    }
    SECTION("material texture names a binding outside its layout") {
        MaterialFixture fixture = buildValidMaterialSections();
        writeUint32(fixture.m_textures, 84u, 9u);
        REQUIRE_FALSE(decodeMaterials(fixture).has_value());
    }
    SECTION("material texture sampler index leaves its table") {
        MaterialFixture fixture = buildValidMaterialSections();
        writeUint32(fixture.m_textures, 80u, 3u);
        REQUIRE_FALSE(decodeMaterials(fixture).has_value());
    }
    SECTION("unknown layout binding flag") {
        MaterialFixture fixture = buildValidMaterialSections();
        writeUint32(fixture.m_layout_bindings, 24u, 4u);
        REQUIRE_FALSE(decodeMaterials(fixture).has_value());
    }
    SECTION("unknown descriptor kind") {
        MaterialFixture fixture = buildValidMaterialSections();
        writeUint32(fixture.m_layout_bindings, 8u, 9u);
        REQUIRE_FALSE(decodeMaterials(fixture).has_value());
    }
    SECTION("binding layout window leaves its section") {
        MaterialFixture fixture = buildValidMaterialSections();
        writeUint32(fixture.m_binding_layouts, 20u, 3u);
        REQUIRE_FALSE(decodeMaterials(fixture).has_value());
    }
    SECTION("pipeline blob index leaves its table") {
        MaterialFixture fixture = buildValidMaterialSections();
        writeUint32(fixture.m_pipelines, 24u, 5u);
        REQUIRE_FALSE(decodeMaterials(fixture).has_value());
    }
    SECTION("pipeline layout index leaves its table") {
        MaterialFixture fixture = buildValidMaterialSections();
        writeUint32(fixture.m_pipelines, 16u, 4u);
        REQUIRE_FALSE(decodeMaterials(fixture).has_value());
    }
    SECTION("shader blob bytes leave the data section") {
        MaterialFixture fixture = buildValidMaterialSections();
        writeUint64(fixture.m_shader_blobs, 32u, 80u);
        REQUIRE_FALSE(decodeMaterials(fixture).has_value());
    }
    SECTION("shader blob size is not word aligned") {
        MaterialFixture fixture = buildValidMaterialSections();
        writeUint64(fixture.m_shader_blobs, 8u, 33u);
        REQUIRE_FALSE(decodeMaterials(fixture).has_value());
    }
    SECTION("duplicate material selection identities") {
        MaterialFixture fixture = buildValidMaterialSections();
        std::vector<std::byte> duplicatedMaterials = fixture.m_materials;
        duplicatedMaterials.resize(128u * 2u, std::byte{0});
        for (std::size_t byteIndex = 0u; byteIndex < 128u; ++byteIndex) {
            duplicatedMaterials[128u + byteIndex] = fixture.m_materials[byteIndex];
        }
        fixture.m_materials = duplicatedMaterials;
        REQUIRE_FALSE(decodeMaterials(fixture).has_value());
    }
}
