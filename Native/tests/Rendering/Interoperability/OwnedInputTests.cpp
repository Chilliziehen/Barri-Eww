#include "BarriEww/Rendering/Interoperability/OwnedExecutionInput.hpp"
#include "BarriEww/Rendering/Interoperability/OwnedFrameRealizationInput.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstddef>
#include <cstdint>
#include <fstream>
#include <span>
#include <string>
#include <vector>

using namespace BarriEww::Rendering::Interoperability;

namespace {

std::vector<std::byte> readFixture(const char* fileName) {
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

std::span<const std::byte> asSpan(const std::vector<std::byte>& bytes) {
    return std::span<const std::byte>(bytes.data(), bytes.size());
}

} // namespace

TEST_CASE("Owned realization input survives mutation of the source bytes") {
    std::vector<std::byte> fixtureBytes = readFixture("FrameRealizationRequestVersionOne.bin");
    const auto view = RenderingRequestDecoder::decode(asSpan(fixtureBytes));
    REQUIRE(view.has_value());

    auto ownedInput = OwnedFrameRealizationInput::copyFrom(view.value());
    REQUIRE(ownedInput.has_value());
    REQUIRE(ownedInput->m_plan.m_planned_passes.size() == 1u);
    REQUIRE(ownedInput->m_resources.m_requests.size() == 2u);
    REQUIRE(ownedInput->m_materials.m_material_requests.size() == 1u);
    REQUIRE(ownedInput->m_plan_data_bytes.size() == 88u);
    REQUIRE(ownedInput->m_plan.m_data_bytes.data() == ownedInput->m_plan_data_bytes.data());

    const std::byte originalNameByte = ownedInput->m_plan_data_bytes[0];
    for (std::size_t byteIndex = 0u; byteIndex < fixtureBytes.size(); ++byteIndex) {
        fixtureBytes[byteIndex] = std::byte{0xFF};
    }

    REQUIRE(ownedInput->m_plan_data_bytes[0] == originalNameByte);
    REQUIRE(ownedInput->m_plan.m_data_bytes[0] == originalNameByte);
    REQUIRE(ownedInput->m_plan.m_planned_passes.front().m_pass_identifier == 7u);
    REQUIRE(ownedInput->m_resources.m_data_bytes.size() == 88u);
    REQUIRE(ownedInput->m_materials.m_data_bytes.size() == 88u);
}

TEST_CASE("Owned execution input copies command bytes and identifiers") {
    std::vector<std::byte> fixtureBytes = readFixture("FrameEnqueueRequestVersionOne.bin");
    const auto view = RenderingRequestDecoder::decode(asSpan(fixtureBytes));
    REQUIRE(view.has_value());

    auto ownedInput = OwnedExecutionInput::copyFrom(view.value());
    REQUIRE(ownedInput.has_value());
    REQUIRE(ownedInput->m_enqueue.m_render_tasks.size() == 1u);
    REQUIRE(ownedInput->m_command_bytes.size() == 8u);
    REQUIRE(ownedInput->m_enqueue.m_command_bytes.data()
            == ownedInput->m_command_bytes.data());

    const std::byte originalCommandByte = ownedInput->m_command_bytes[0];
    for (std::size_t byteIndex = 0u; byteIndex < fixtureBytes.size(); ++byteIndex) {
        fixtureBytes[byteIndex] = std::byte{0x00};
    }

    REQUIRE(ownedInput->m_command_bytes[0] == originalCommandByte);
    REQUIRE(ownedInput->m_enqueue.m_command_bytes[0] == originalCommandByte);
    REQUIRE(ownedInput->m_enqueue.m_render_tasks.front().m_task_identifier == 1000u);
}

TEST_CASE("Owned inputs reject requests the decoders reject") {
    std::vector<std::byte> fixtureBytes = readFixture("FrameEnqueueRequestVersionOne.bin");
    const auto view = RenderingRequestDecoder::decode(asSpan(fixtureBytes));
    REQUIRE(view.has_value());

    REQUIRE_FALSE(OwnedFrameRealizationInput::copyFrom(view.value()).has_value());
    REQUIRE(OwnedExecutionInput::copyFrom(view.value()).has_value());
}
