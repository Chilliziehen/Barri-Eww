#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"

#include <catch2/catch_test_macros.hpp>

#include <array>
#include <bit>
#include <cstddef>
#include <cstdint>
#include <fstream>
#include <span>
#include <string>
#include <vector>

using namespace BarriEww::Rendering;
using namespace BarriEww::Rendering::Interoperability;

namespace {

std::vector<std::byte> readFixtureFile(const char* fileName) {
    const std::string absoluteFilePath =
        std::string(BARRIEWW_TEST_DATA_DIRECTORY) + "/RenderingProtocol/" + fileName;
    std::ifstream fileStream(absoluteFilePath, std::ios::binary | std::ios::ate);
    REQUIRE(fileStream.is_open());
    const std::streamsize fileByteCount = fileStream.tellg();
    fileStream.seekg(0);
    std::vector<std::byte> fileBytes(static_cast<std::size_t>(fileByteCount));
    fileStream.read(reinterpret_cast<char*>(fileBytes.data()), fileByteCount);
    return fileBytes;
}

std::vector<std::byte> readFixture() {
    return readFixtureFile("FrameRealizationRequestVersionOne.bin");
}

std::span<const std::byte> asSpan(const std::vector<std::byte>& bytes) {
    return std::span<const std::byte>(bytes.data(), bytes.size());
}

std::uint32_t readUint32At(std::span<const std::byte> payload, std::size_t offset) {
    std::uint32_t value = 0u;
    for (std::size_t byteIndex = 0u; byteIndex < 4u; ++byteIndex) {
        value |= std::to_integer<std::uint32_t>(payload[offset + byteIndex]) << (8u * byteIndex);
    }
    return value;
}

void writeUint64At(std::vector<std::byte>& bytes, std::size_t offset, std::uint64_t value) {
    for (std::size_t byteIndex = 0u; byteIndex < 8u; ++byteIndex) {
        bytes[offset + byteIndex] =
            static_cast<std::byte>((value >> (8u * byteIndex)) & 0xFFu);
    }
}

std::uint64_t readUint64At(std::span<const std::byte> payload, std::size_t offset) {
    std::uint64_t value = 0u;
    for (std::size_t byteIndex = 0u; byteIndex < 8u; ++byteIndex) {
        value |= std::to_integer<std::uint64_t>(payload[offset + byteIndex]) << (8u * byteIndex);
    }
    return value;
}

} // namespace

TEST_CASE("Committed realization fixture decodes with every plan section present") {
    const std::vector<std::byte> fixtureBytes = readFixture();

    const auto decodedView = RenderingRequestDecoder::decode(asSpan(fixtureBytes));
    REQUIRE(decodedView.has_value());
    const RenderingRequestView& request = decodedView.value();
    REQUIRE(request.getOperationCode() == 2u);
    REQUIRE(request.getRequestSequence() == 1u);
    REQUIRE(request.getGraphIdentifier() == 11u);
    REQUIRE(request.getDefinitionRevision() == 12u);
    REQUIRE(request.getExecutionSequence() == 13u);
    REQUIRE(request.getViewIdentifier() == 14u);
    REQUIRE(request.getFrameTableToken() == 0u);

    const std::vector<RenderingSectionEntry>& sections = request.getSections();
    REQUIRE(sections.size() == 20u);
    const std::array<std::uint32_t, 20> expectedTypes{
        10u, 11u, 13u, 14u, 16u, 17u, 20u, 21u, 22u, 23u,
        24u, 25u, 26u, 27u, 28u, 29u, 30u, 31u, 32u, 33u};
    const std::array<std::uint32_t, 20> expectedStrides{
        64u, 128u, 96u, 64u, 128u, 48u, 96u, 64u, 32u, 40u,
        24u, 128u, 128u, 96u, 64u, 32u, 32u, 160u, 32u, 1u};
    for (std::size_t sectionIndex = 0u; sectionIndex < expectedTypes.size(); ++sectionIndex) {
        REQUIRE(sections[sectionIndex].m_type == expectedTypes[sectionIndex]);
        REQUIRE(sections[sectionIndex].m_stride == expectedStrides[sectionIndex]);
        REQUIRE(sections[sectionIndex].m_byte_offset % 8u == 0u);
    }

    const auto decodedPlan = RenderingRequestDecoder::decodeRenderingPlan(request);
    REQUIRE(decodedPlan.has_value());
    const RenderingPlanSections& plan = decodedPlan.value();
    REQUIRE(plan.m_planned_passes.size() == 1u);
    REQUIRE(plan.m_planned_passes.front().m_pass_identifier == 7u);
    REQUIRE(plan.m_planned_passes.front().m_execution_domain
            == Graph::PassExecutionDomain::COMPUTE);
    REQUIRE(plan.m_planned_passes.front().m_execution_order_index == 3u);
    REQUIRE(plan.m_rendering_scopes.size() == 1u);
    REQUIRE(plan.m_rendering_scopes.front().m_area_width == 320u);
    REQUIRE(plan.m_rendering_scopes.front().m_area_height == 240u);
    REQUIRE(plan.m_pass_attachments.size() == 1u);
    REQUIRE(plan.m_pass_attachments.front().m_attachment_slot == 0);
    REQUIRE(plan.m_pass_attachments.front().m_load_policy
            == Graph::AttachmentLoadPolicy::CLEAR);
    REQUIRE(plan.m_pass_attachments.front().m_clear_values[3] == 1.0f);
    REQUIRE(plan.m_planned_resource_uses.size() == 1u);
    REQUIRE(plan.m_planned_resource_uses.front().m_read_usage_mask == (1u | 512u));
    REQUIRE(plan.m_graph_outputs.size() == 1u);
    REQUIRE(plan.m_graph_outputs.front().m_output_kind
            == Graph::GraphOutputKind::READBACK);
    REQUIRE(plan.m_graph_outputs.front().m_required_final_usage == 8192u);
    REQUIRE(plan.m_data_bytes.size() == 88u);
    REQUIRE(plan.m_resource_lifetimes.size() == 1u);
    REQUIRE(plan.m_resource_lifetimes.front().m_last_execution_order_index == 3);

    const auto decodedResources = RenderingRequestDecoder::decodeResourceSections(request);
    REQUIRE(decodedResources.has_value());
    const RenderingResourceSections& resources = decodedResources.value();
    REQUIRE(resources.m_requests.size() == 2u);
    REQUIRE(resources.m_requests[0].m_ownership == Resources::ResourceOwnership::ASSET);
    REQUIRE(resources.m_requests[0].m_initial_range_window.m_item_count == 1u);
    REQUIRE(resources.m_requests[0].m_producer_completion_window.m_item_count == 1u);
    REQUIRE(resources.m_requests[1].m_ownership == Resources::ResourceOwnership::PERSISTENT);
    REQUIRE(resources.m_image_descriptions.size() == 1u);
    REQUIRE(resources.m_image_descriptions[0].m_width == 320u);
    REQUIRE(resources.m_buffer_descriptions.size() == 1u);
    REQUIRE(resources.m_buffer_descriptions[0].m_byte_size == 4096u);
    REQUIRE(resources.m_ranges.size() == 2u);
    REQUIRE(resources.m_completion_tokens.size() == 1u);
    REQUIRE(resources.m_completion_tokens[0].m_submission_sequence == 11u);
    REQUIRE(resources.m_uploads.size() == 1u);
    REQUIRE(resources.m_uploads[0].m_upload_kind
            == Resources::ResourceUploadKind::HOST_WRITE);
    REQUIRE(resources.m_uploads[0].m_blob_relative_offset == 8u);
    REQUIRE(resources.m_data_bytes.size() == 88u);

    const auto decodedMaterials = RenderingRequestDecoder::decodeMaterialSections(request);
    REQUIRE(decodedMaterials.has_value());
    const RenderingMaterialSections& materials = decodedMaterials.value();
    REQUIRE(materials.m_material_requests.size() == 1u);
    REQUIRE(materials.m_material_requests[0].m_selection_identifier == 21u);
    REQUIRE(materials.m_material_textures.size() == 1u);
    REQUIRE(materials.m_material_textures[0].m_layout_binding_number == 7u);
    REQUIRE(materials.m_samplers.size() == 1u);
    REQUIRE(materials.m_samplers[0].m_maximum_level == 4.0f);
    REQUIRE(materials.m_binding_layouts.size() == 1u);
    REQUIRE(materials.m_binding_layouts[0].m_layout_identifier == 9u);
    REQUIRE(materials.m_layout_bindings.size() == 1u);
    REQUIRE(materials.m_layout_bindings[0].m_frequency
            == Bindings::BindingFrequency::MATERIAL);
    REQUIRE(materials.m_pipelines.size() == 1u);
    REQUIRE(materials.m_pipelines[0].m_pipeline_identifier == 31u);
    REQUIRE(materials.m_shader_blobs.size() == 2u);
    REQUIRE(materials.m_shader_blobs[0].m_stage_mask == Bindings::m_stage_vertex);
    REQUIRE(materials.m_shader_blobs[1].m_stage_mask == Bindings::m_stage_fragment);
    REQUIRE(materials.m_data_bytes.size() == 88u);
}

TEST_CASE("Committed realization fixture pins raw record offsets") {
    const std::vector<std::byte> fixtureBytes = readFixture();
    const auto decodedView = RenderingRequestDecoder::decode(asSpan(fixtureBytes));
    REQUIRE(decodedView.has_value());
    const RenderingRequestView& request = decodedView.value();

    const auto passSection = request.findSection(10u);
    const auto scopeSection = request.findSection(17u);
    const auto attachmentSection = request.findSection(16u);
    REQUIRE(passSection.has_value());
    REQUIRE(scopeSection.has_value());
    REQUIRE(attachmentSection.has_value());
    const std::span<const std::byte> passPayload = request.payloadOf(passSection.value());
    const std::span<const std::byte> scopePayload = request.payloadOf(scopeSection.value());
    const std::span<const std::byte> attachmentPayload =
        request.payloadOf(attachmentSection.value());

    REQUIRE(readUint32At(passPayload, 12u) == 2u);
    REQUIRE(readUint32At(passPayload, 48u) == 3u);
    REQUIRE(readUint64At(passPayload, 56u) == 0u);
    REQUIRE(readUint32At(scopePayload, 24u) == 320u);
    REQUIRE(readUint32At(scopePayload, 28u) == 240u);
    REQUIRE(readUint32At(attachmentPayload, 84u) == 2u);
    REQUIRE(readUint32At(attachmentPayload, 92u) == 1u);
    const float alphaValue = std::bit_cast<float>(readUint32At(attachmentPayload, 108u));
    REQUIRE(alphaValue == 1.0f);
    REQUIRE(readUint64At(attachmentPayload, 112u) == 8u);
}

TEST_CASE("Committed realization fixture rejects a mutated domain code") {
    std::vector<std::byte> mutatedBytes = readFixture();
    const auto decodedView = RenderingRequestDecoder::decode(asSpan(mutatedBytes));
    REQUIRE(decodedView.has_value());
    const auto passSection = decodedView.value().findSection(10u);
    REQUIRE(passSection.has_value());
    const std::size_t passPayloadOffset =
        static_cast<std::size_t>(passSection->m_byte_offset);
    mutatedBytes[passPayloadOffset + 12u] = static_cast<std::byte>(9);

    const auto mutatedView = RenderingRequestDecoder::decode(asSpan(mutatedBytes));
    REQUIRE(mutatedView.has_value());
    REQUIRE_FALSE(
        RenderingRequestDecoder::decodeRenderingPlan(mutatedView.value()).has_value());
}

TEST_CASE("Committed create fixture decodes bootstrap and limit records") {
    const std::vector<std::byte> fixtureBytes = readFixtureFile("RuntimeCreateRequestVersionOne.bin");

    const auto decodedView = RenderingRequestDecoder::decode(asSpan(fixtureBytes));
    REQUIRE(decodedView.has_value());
    const RenderingRequestView& request = decodedView.value();
    REQUIRE(request.getOperationCode() == 1u);
    REQUIRE(request.getRequestSequence() == 1u);
    REQUIRE(request.getGraphIdentifier() == 0u);
    REQUIRE(request.getSections().size() == 2u);

    const auto decodedCreate = RenderingRequestDecoder::decodeCreateSections(request);
    REQUIRE(decodedCreate.has_value());
    const RenderingCreateSections& sections = decodedCreate.value();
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
    REQUIRE(sections.m_limits.m_maximum_descriptor_count == 1024u);
    REQUIRE(sections.m_limits.m_maximum_barrier_count == 128u);

    const auto createSection = request.findSection(1u);
    REQUIRE(createSection.has_value());
    const std::span<const std::byte> createPayload = request.payloadOf(createSection.value());
    REQUIRE(readUint64At(createPayload, 16u) == 3u);
    REQUIRE(readUint32At(createPayload, 84u) == 14u);
    REQUIRE(readUint64At(createPayload, 120u) == 1000000000u);
}

TEST_CASE("Committed create fixture rejects a mutated capability mask") {
    std::vector<std::byte> mutatedBytes = readFixtureFile("RuntimeCreateRequestVersionOne.bin");
    const auto decodedView = RenderingRequestDecoder::decode(asSpan(mutatedBytes));
    REQUIRE(decodedView.has_value());
    const auto createSection = decodedView.value().findSection(1u);
    REQUIRE(createSection.has_value());
    const std::size_t createPayloadOffset =
        static_cast<std::size_t>(createSection->m_byte_offset);
    writeUint64At(mutatedBytes, createPayloadOffset + 112u, 1ull << 20u);

    const auto mutatedView = RenderingRequestDecoder::decode(asSpan(mutatedBytes));
    REQUIRE(mutatedView.has_value());
    REQUIRE_FALSE(
        RenderingRequestDecoder::decodeCreateSections(mutatedView.value()).has_value());
}
