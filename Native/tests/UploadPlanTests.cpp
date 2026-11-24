#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"
#include "BarriEww/Rendering/Interoperability/UploadPlan.hpp"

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

RenderingResourceSections decodeResources() {
    const std::vector<std::byte> bytes = readFixture();
    const auto view = RenderingRequestDecoder::decode(
        std::span<const std::byte>(bytes.data(), bytes.size()));
    REQUIRE(view.has_value());
    const auto resources = RenderingRequestDecoder::decodeResourceSections(view.value());
    REQUIRE(resources.has_value());
    return resources.value();
}

} // namespace

TEST_CASE("Upload plan turns host writes into ordered copy operations") {
    const RenderingResourceSections resources = decodeResources();

    const auto plan = buildUploadPlan(resources);

    REQUIRE(plan.has_value());
    REQUIRE(plan->m_operations.size() == 1u);
    const UploadCopyOperation& operation = plan->m_operations.front();
    REQUIRE(operation.m_upload_identifier == 1u);
    REQUIRE(operation.m_kind == Resources::ResourceUploadKind::HOST_WRITE);
    REQUIRE(operation.m_target_handle.m_resource_kind == Foundation::ResourceKind::BUFFER);
    REQUIRE(operation.m_blob_relative_offset == 8u);
    REQUIRE(operation.m_byte_count == 16u);
    REQUIRE(operation.m_declared_pass_identifier == 7u);
    REQUIRE(resources.m_data_bytes.size() == 88u);
}

TEST_CASE("Upload plan rejects copies that contradict their target") {
    SECTION("byte count differs from the buffer range") {
        RenderingResourceSections resources = decodeResources();
        resources.m_uploads[0].m_byte_count = 15u;
        REQUIRE_FALSE(buildUploadPlan(resources).has_value());
    }
    SECTION("host write names an image target") {
        RenderingResourceSections resources = decodeResources();
        resources.m_uploads[0].m_target_handle =
            resources.m_requests[0].m_resource_handle;
        REQUIRE_FALSE(buildUploadPlan(resources).has_value());
    }
    SECTION("image copy without pitches") {
        RenderingResourceSections resources = decodeResources();
        resources.m_uploads[0].m_target_handle =
            resources.m_requests[0].m_resource_handle;
        resources.m_uploads[0].m_target_range = Foundation::ResourceRange{
            Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES, 1u, 0u, 1u, 0u, 1u, 0u, 0u};
        resources.m_uploads[0].m_upload_kind = Resources::ResourceUploadKind::BUFFER_IMAGE_COPY;
        resources.m_uploads[0].m_row_pitch_bytes = 0u;
        resources.m_uploads[0].m_image_pitch_bytes = 0u;
        REQUIRE_FALSE(buildUploadPlan(resources).has_value());
    }
    SECTION("image copy row pitch does not cover one mip row") {
        RenderingResourceSections resources = decodeResources();
        resources.m_uploads[0].m_target_handle =
            resources.m_requests[0].m_resource_handle;
        resources.m_uploads[0].m_target_range = Foundation::ResourceRange{
            Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES, 1u, 0u, 1u, 0u, 1u, 0u, 0u};
        resources.m_uploads[0].m_upload_kind = Resources::ResourceUploadKind::BUFFER_IMAGE_COPY;
        resources.m_uploads[0].m_row_pitch_bytes = 100u;
        resources.m_uploads[0].m_image_pitch_bytes = 100u * 240u;
        resources.m_uploads[0].m_byte_count =
            resources.m_uploads[0].m_image_pitch_bytes;
        REQUIRE_FALSE(buildUploadPlan(resources).has_value());
    }
    SECTION("image copy row pitch is not a texel multiple") {
        RenderingResourceSections resources = decodeResources();
        resources.m_uploads[0].m_target_handle =
            resources.m_requests[0].m_resource_handle;
        resources.m_uploads[0].m_target_range = Foundation::ResourceRange{
            Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES, 1u, 0u, 1u, 0u, 1u, 0u, 0u};
        resources.m_uploads[0].m_upload_kind = Resources::ResourceUploadKind::BUFFER_IMAGE_COPY;
        resources.m_uploads[0].m_row_pitch_bytes = 320u * 4u + 2u;
        resources.m_uploads[0].m_image_pitch_bytes = resources.m_uploads[0].m_row_pitch_bytes
            * 240u;
        resources.m_uploads[0].m_byte_count =
            resources.m_uploads[0].m_image_pitch_bytes;
        static std::vector<std::byte> unalignedRowsData(
            static_cast<std::size_t>((320u * 4u + 2u) * 240u), std::byte{0x33});
        resources.m_data_bytes =
            std::span<const std::byte>(unalignedRowsData.data(), unalignedRowsData.size());
        resources.m_uploads[0].m_blob_relative_offset = 0u;
        const auto plan = buildUploadPlan(resources);
        REQUIRE_FALSE(plan.has_value());
        REQUIRE(plan.error() == "image upload row pitch is not a texel multiple");
    }
    SECTION("image copy covers the mip with correct pitches") {
        RenderingResourceSections resources = decodeResources();
        resources.m_uploads[0].m_target_handle =
            resources.m_requests[0].m_resource_handle;
        resources.m_uploads[0].m_target_range = Foundation::ResourceRange{
            Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES, 1u, 0u, 1u, 0u, 1u, 0u, 0u};
        resources.m_uploads[0].m_upload_kind = Resources::ResourceUploadKind::BUFFER_IMAGE_COPY;
        resources.m_uploads[0].m_row_pitch_bytes = 320u * 4u;
        resources.m_uploads[0].m_image_pitch_bytes = 320u * 4u * 240u;
        resources.m_uploads[0].m_byte_count =
            resources.m_uploads[0].m_image_pitch_bytes;
        static std::vector<std::byte> largeData(
            static_cast<std::size_t>(320u * 4u * 240u), std::byte{0x22});
        resources.m_data_bytes =
            std::span<const std::byte>(largeData.data(), largeData.size());
        resources.m_uploads[0].m_blob_relative_offset = 0u;
        const auto plan = buildUploadPlan(resources);
        REQUIRE(plan.has_value());
        REQUIRE(plan->m_operations.size() == 1u);
        REQUIRE(plan->m_operations.front().m_kind
                == Resources::ResourceUploadKind::BUFFER_IMAGE_COPY);
    }
}
