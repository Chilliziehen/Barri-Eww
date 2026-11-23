#include "BarriEww/Rendering/Interoperability/RealizationConsistency.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstddef>
#include <cstdint>
#include <fstream>
#include <span>
#include <string>
#include <vector>

using namespace BarriEww::Rendering;
using namespace BarriEww::Rendering::Interoperability;

namespace {

std::vector<std::byte> readFixture() {
    const std::string absoluteFilePath = std::string(BARRIEWW_TEST_DATA_DIRECTORY)
        + "/RenderingProtocol/FrameRealizationRequestVersionOne.bin";
    std::ifstream fileStream(absoluteFilePath, std::ios::binary | std::ios::ate);
    REQUIRE(fileStream.is_open());
    const std::streamsize fileByteCount = fileStream.tellg();
    fileStream.seekg(0);
    std::vector<std::byte> fileBytes(static_cast<std::size_t>(fileByteCount));
    fileStream.read(reinterpret_cast<char*>(fileBytes.data()), fileByteCount);
    return fileBytes;
}

struct DecodedRealization {
    RenderingPlanSections m_plan;
    RenderingResourceSections m_resources;
    RenderingMaterialSections m_materials;
};

DecodedRealization decodeRealization() {
    const std::vector<std::byte> bytes = readFixture();
    const auto view = RenderingRequestDecoder::decode(
        std::span<const std::byte>(bytes.data(), bytes.size()));
    REQUIRE(view.has_value());
    const auto plan = RenderingRequestDecoder::decodeRenderingPlan(view.value());
    REQUIRE(plan.has_value());
    const auto resources = RenderingRequestDecoder::decodeResourceSections(view.value());
    REQUIRE(resources.has_value());
    const auto materials = RenderingRequestDecoder::decodeMaterialSections(view.value());
    REQUIRE(materials.has_value());
    return DecodedRealization{plan.value(), resources.value(), materials.value()};
}

} // namespace

TEST_CASE("Committed realization is internally consistent") {
    const DecodedRealization decoded = decodeRealization();

    const auto failure = validateRealizationConsistency(decoded.m_plan, decoded.m_resources,
                                                       decoded.m_materials);

    REQUIRE_FALSE(failure.has_value());
}

TEST_CASE("Realization consistency rejects unrequested handles and overflowing ranges") {
    SECTION("plan use names an unrequested handle") {
        DecodedRealization decoded = decodeRealization();
        decoded.m_plan.m_planned_resource_uses[0].m_resource_handle.m_registry_identifier = 99u;
        REQUIRE(validateRealizationConsistency(decoded.m_plan, decoded.m_resources,
                decoded.m_materials).has_value());
    }
    SECTION("plan use range leaves the image description") {
        DecodedRealization decoded = decodeRealization();
        decoded.m_plan.m_planned_resource_uses[0].m_resource_range.m_mipmap_level_count = 2u;
        REQUIRE(validateRealizationConsistency(decoded.m_plan, decoded.m_resources,
                decoded.m_materials).has_value());
    }
    SECTION("lifetime names an unrequested handle") {
        DecodedRealization decoded = decodeRealization();
        decoded.m_plan.m_resource_lifetimes[0].m_resource_handle.m_slot_index = 7u;
        REQUIRE(validateRealizationConsistency(decoded.m_plan, decoded.m_resources,
                decoded.m_materials).has_value());
    }
    SECTION("upload target is not requested") {
        DecodedRealization decoded = decodeRealization();
        decoded.m_resources.m_uploads[0].m_target_handle.m_slot_index = 6u;
        REQUIRE(validateRealizationConsistency(decoded.m_plan, decoded.m_resources,
                decoded.m_materials).has_value());
    }
    SECTION("material texture names an unrequested handle") {
        DecodedRealization decoded = decodeRealization();
        decoded.m_materials.m_material_textures[0].m_texture_handle.m_registry_identifier = 77u;
        REQUIRE(validateRealizationConsistency(decoded.m_plan, decoded.m_resources,
                decoded.m_materials).has_value());
    }
    SECTION("graph output names an unrequested handle") {
        DecodedRealization decoded = decodeRealization();
        decoded.m_plan.m_graph_outputs[0].m_resource_handle.m_registry_identifier = 88u;
        REQUIRE(validateRealizationConsistency(decoded.m_plan, decoded.m_resources,
                decoded.m_materials).has_value());
    }
}
