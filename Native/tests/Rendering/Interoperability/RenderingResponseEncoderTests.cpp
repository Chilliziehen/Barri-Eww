#include "BarriEww/Rendering/Interoperability/RenderingResponseEncoder.hpp"

#include <catch2/catch_test_macros.hpp>

#include <array>
#include <cstddef>
#include <cstdint>
#include <fstream>
#include <span>
#include <string>
#include <vector>

using namespace BarriEww;
using namespace BarriEww::Rendering;
using namespace BarriEww::Rendering::Interoperability;

namespace {

std::uint32_t readUint32(std::span<const std::byte> bytes, std::size_t offset) {
    std::uint32_t value = 0u;
    for (std::size_t byteIndex = 0u; byteIndex < 4u; ++byteIndex) {
        value |= std::to_integer<std::uint32_t>(bytes[offset + byteIndex]) << (8u * byteIndex);
    }
    return value;
}

std::uint64_t readUint64(std::span<const std::byte> bytes, std::size_t offset) {
    std::uint64_t value = 0u;
    for (std::size_t byteIndex = 0u; byteIndex < 8u; ++byteIndex) {
        value |= std::to_integer<std::uint64_t>(bytes[offset + byteIndex]) << (8u * byteIndex);
    }
    return value;
}

ResponseDescription buildFailureResponse() {
    ResponseDescription description;
    description.m_operation_status = RenderingProtocol::m_operation_status_invalid_argument;
    description.m_request_sequence = 3u;
    description.m_runtime_token = 11u;
    description.m_subject_token = 0u;
    description.m_error_code = 1u;
    description.m_native_result = -2;
    description.m_error_byte_offset = 128u;
    description.m_execution_state = 4u;
    description.m_last_receipt_sequence = 7u;
    description.m_flags = 5u;
    ExecutionProgressDescription progress;
    progress.m_state = 4u;
    progress.m_recorded_task_count = 2u;
    progress.m_terminal_task_count = 1u;
    progress.m_total_task_count = 3u;
    progress.m_first_available_receipt_sequence = 5u;
    progress.m_last_available_receipt_sequence = 7u;
    progress.m_returned_receipt_count = 2u;
    progress.m_required_response_byte_count = 96u;
    progress.m_flags = 1u;
    description.m_progress = progress;
    FailureContextDescription failure;
    failure.m_error_code = 1u;
    failure.m_phase = 1u;
    failure.m_pass_identifier = 21u;
    failure.m_command_index = 4u;
    failure.m_native_result = -2;
    failure.m_resource_handle.m_registry_identifier = 5u;
    failure.m_resource_handle.m_slot_index = 3u;
    failure.m_resource_handle.m_slot_generation = 9u;
    failure.m_resource_handle.m_resource_kind = Foundation::ResourceKind::IMAGE;
    description.m_failure = failure;
    description.m_operation_name = "realizeFrame";
    description.m_detail = "missing section";
    return description;
}

} // namespace

TEST_CASE("Response encoder writes the header, directory and payloads at fixed offsets") {
    const ResponseDescription description = buildFailureResponse();
    const std::uint64_t requiredByteCount =
        RenderingResponseEncoder::requiredResponseBytes(description);
    REQUIRE(requiredByteCount == 352u);

    std::vector<std::byte> buffer(static_cast<std::size_t>(requiredByteCount), std::byte{0x7F});
    const auto written = RenderingResponseEncoder::writeResponse(
        description, std::span<std::byte>(buffer.data(), buffer.size()));
    REQUIRE(written.has_value());
    const std::span<const std::byte> response = written.value();
    REQUIRE(response.size() == requiredByteCount);

    REQUIRE(readUint32(response, 0u) == RenderingProtocol::m_response_magic);
    REQUIRE(readUint32(response, 8u) == 96u);
    REQUIRE(readUint32(response, 12u) == RenderingProtocol::m_operation_status_invalid_argument);
    REQUIRE(readUint64(response, 16u) == requiredByteCount);
    REQUIRE(readUint64(response, 24u) == 3u);
    REQUIRE(readUint64(response, 32u) == 11u);
    REQUIRE(readUint64(response, 40u) == 0u);
    REQUIRE(readUint32(response, 48u) == 1u);
    REQUIRE(static_cast<std::int32_t>(readUint32(response, 52u)) == -2);
    REQUIRE(readUint64(response, 56u) == 128u);
    REQUIRE(readUint64(response, 64u) == 96u);
    REQUIRE(readUint32(response, 72u) == 3u);
    REQUIRE(readUint32(response, 76u) == 4u);
    REQUIRE(readUint64(response, 80u) == 7u);
    REQUIRE(readUint64(response, 88u) == 5u);

    REQUIRE(readUint32(response, 96u) == RenderingProtocol::m_section_execution_progress);
    REQUIRE(readUint32(response, 100u) == 64u);
    REQUIRE(readUint64(response, 104u) == 192u);
    REQUIRE(readUint32(response, 128u) == RenderingProtocol::m_section_failure_context);
    REQUIRE(readUint32(response, 132u) == 64u);
    REQUIRE(readUint64(response, 136u) == 256u);
    REQUIRE(readUint32(response, 160u) == RenderingProtocol::m_section_detail_text);
    REQUIRE(readUint32(response, 164u) == 1u);
    REQUIRE(readUint64(response, 168u) == 320u);
    REQUIRE(readUint64(response, 176u) == 28u);
    REQUIRE(readUint64(response, 184u) == 28u);

    REQUIRE(readUint32(response, 192u) == 4u);
    REQUIRE(readUint32(response, 196u) == 2u);
    REQUIRE(readUint32(response, 200u) == 1u);
    REQUIRE(readUint32(response, 204u) == 3u);
    REQUIRE(readUint64(response, 208u) == 5u);
    REQUIRE(readUint64(response, 216u) == 7u);
    REQUIRE(readUint32(response, 224u) == 2u);
    REQUIRE(readUint32(response, 228u) == 96u);
    REQUIRE(readUint64(response, 232u) == 1u);

    REQUIRE(readUint32(response, 256u) == 1u);
    REQUIRE(readUint32(response, 260u) == 1u);
    REQUIRE(readUint64(response, 264u) == 21u);
    REQUIRE(readUint64(response, 272u) == 4u);
    REQUIRE(static_cast<std::int32_t>(readUint32(response, 280u)) == -2);
    REQUIRE(readUint64(response, 288u) == 5u);
    REQUIRE(readUint32(response, 296u) == 3u);
    REQUIRE(readUint32(response, 300u) == 1u);
    REQUIRE(readUint64(response, 304u) == 9u);

    const std::size_t newlineOffset = 320u + std::string("realizeFrame").size();
    REQUIRE(response[newlineOffset] == std::byte{'\n'});
    constexpr char expectedDetail[] = "missing section";
    for (std::size_t detailIndex = 0u; detailIndex < sizeof(expectedDetail) - 1u;
         ++detailIndex) {
        REQUIRE(response[newlineOffset + 1u + detailIndex]
                == static_cast<std::byte>(expectedDetail[detailIndex]));
    }
    for (std::size_t trailingOffset = newlineOffset + 16u; trailingOffset < response.size();
         ++trailingOffset) {
        REQUIRE(response[trailingOffset] == std::byte{0});
    }
}

TEST_CASE("Response encoder rejects descriptions it cannot represent") {
    SECTION("buffer too small") {
        const ResponseDescription description = buildFailureResponse();
        std::array<std::byte, 64> buffer{};
        REQUIRE_FALSE(RenderingResponseEncoder::writeResponse(
                          description, std::span<std::byte>(buffer.data(), buffer.size()))
                          .has_value());
    }
    SECTION("operation name carries a newline") {
        ResponseDescription description = buildFailureResponse();
        description.m_operation_name = "realize\nFrame";
        REQUIRE(RenderingResponseEncoder::requiredResponseBytes(description) == 0u);
    }
    SECTION("detail text exceeds its budget") {
        ResponseDescription description = buildFailureResponse();
        description.m_detail = std::string(4096u, 'x');
        REQUIRE(RenderingResponseEncoder::requiredResponseBytes(description) == 0u);
    }
    SECTION("success carries an error code") {
        ResponseDescription description = buildFailureResponse();
        description.m_operation_status = RenderingProtocol::m_operation_status_success;
        REQUIRE(RenderingResponseEncoder::requiredResponseBytes(description) == 0u);
    }
    SECTION("error without a failure context") {
        ResponseDescription description = buildFailureResponse();
        description.m_failure.reset();
        REQUIRE(RenderingResponseEncoder::requiredResponseBytes(description) == 0u);
    }
}

TEST_CASE("Response encoder omits optional sections on success") {
    ResponseDescription description;
    description.m_request_sequence = 1u;
    description.m_operation_name = "pollExecution";
    description.m_detail = "ok";

    const std::uint64_t requiredByteCount =
        RenderingResponseEncoder::requiredResponseBytes(description);
    REQUIRE(requiredByteCount == 144u);
    std::vector<std::byte> buffer(static_cast<std::size_t>(requiredByteCount), std::byte{0});
    const auto written = RenderingResponseEncoder::writeResponse(
        description, std::span<std::byte>(buffer.data(), buffer.size()));
    REQUIRE(written.has_value());
    REQUIRE(readUint32(written.value(), 12u) == RenderingProtocol::m_operation_status_success);
    REQUIRE(readUint32(written.value(), 72u) == 1u);
    REQUIRE(readUint32(written.value(), 96u) == RenderingProtocol::m_section_detail_text);
}

TEST_CASE("Committed failure response equals the encoder output") {
    const std::string absoluteFilePath = std::string(BARRIEWW_TEST_DATA_DIRECTORY)
        + "/RenderingProtocol/ExecutionFailureResponseVersionOne.bin";
    std::ifstream fileStream(absoluteFilePath, std::ios::binary | std::ios::ate);
    REQUIRE(fileStream.is_open());
    const std::streamsize fileByteCount = fileStream.tellg();
    fileStream.seekg(0);
    std::vector<std::byte> fixtureBytes(static_cast<std::size_t>(fileByteCount));
    fileStream.read(reinterpret_cast<char*>(fixtureBytes.data()), fileByteCount);

    const ResponseDescription description = buildFailureResponse();
    std::vector<std::byte> encodedBytes(static_cast<std::size_t>(
        RenderingResponseEncoder::requiredResponseBytes(description)), std::byte{0});
    const auto written = RenderingResponseEncoder::writeResponse(
        description, std::span<std::byte>(encodedBytes.data(), encodedBytes.size()));
    REQUIRE(written.has_value());
    REQUIRE(encodedBytes.size() == fixtureBytes.size());
    for (std::size_t byteIndex = 0u; byteIndex < fixtureBytes.size(); ++byteIndex) {
        REQUIRE(encodedBytes[byteIndex] == fixtureBytes[byteIndex]);
    }
}
