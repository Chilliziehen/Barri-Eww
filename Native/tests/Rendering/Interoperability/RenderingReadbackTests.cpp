#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingResponseEncoder.hpp"

#include <catch2/catch_test_macros.hpp>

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

struct ReadbackRequestFixture {
    std::vector<std::byte> m_request = std::vector<std::byte>(48u, std::byte{0});
    std::vector<std::byte> m_data_bytes = {std::byte{'c'}, std::byte{'o'}, std::byte{'l'},
                                           std::byte{'o'}, std::byte{'r'}};
};

ReadbackRequestFixture buildValidReadbackRequest() {
    ReadbackRequestFixture fixture;
    writeUint64(fixture.m_request, 0u, 0u);
    writeUint32(fixture.m_request, 8u, 5u);
    writeUint64(fixture.m_request, 16u, 8u);
    writeUint32(fixture.m_request, 24u, 16u);
    return fixture;
}

std::vector<std::byte> buildEnvelope(const ReadbackRequestFixture& fixture) {
    struct SectionSpec {
        std::uint32_t m_type;
        std::uint32_t m_stride;
        const std::vector<std::byte>* m_payload;
    };
    const std::vector<SectionSpec> specs{
        {33u, 1u, &fixture.m_data_bytes},
        {64u, 48u, &fixture.m_request},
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
    writeUint32(bytes, 12u, 18u);
    writeUint64(bytes, 16u, totalByteSize);
    writeUint64(bytes, 24u, 5u);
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

ResponseDescription buildReadbackResponse() {
    ResponseDescription description;
    description.m_operation_status = RenderingProtocol::m_operation_status_success;
    description.m_request_sequence = 4u;
    description.m_runtime_token = 11u;
    description.m_subject_token = 44u;
    description.m_execution_state = 2u;
    description.m_last_receipt_sequence = 1u;
    description.m_operation_name = "readCompletedOutput";
    description.m_detail = "ok";
    ExecutionProgressDescription progress;
    progress.m_state = 2u;
    progress.m_recorded_task_count = 1u;
    progress.m_terminal_task_count = 1u;
    progress.m_total_task_count = 1u;
    progress.m_first_available_receipt_sequence = 1u;
    progress.m_last_available_receipt_sequence = 1u;
    progress.m_required_response_byte_count = 296u;
    description.m_progress = progress;
    description.m_readback_bytes.assign(16u, std::byte{0xAB});
    return description;
}

} // namespace

TEST_CASE("Readback request decoder accepts a coherent request") {
    const ReadbackRequestFixture fixture = buildValidReadbackRequest();
    const std::vector<std::byte> bytes = buildEnvelope(fixture);
    const auto view = RenderingRequestDecoder::decode(asSpan(bytes));
    REQUIRE(view.has_value());

    const auto decoded = RenderingRequestDecoder::decodeReadbackRequest(view.value());

    REQUIRE(decoded.has_value());
    REQUIRE(decoded->m_output_name_byte_count == 5u);
    REQUIRE(decoded->m_readback_byte_offset == 8u);
    REQUIRE(decoded->m_readback_byte_count == 16u);
}

TEST_CASE("Readback request decoder rejects malformed requests") {
    SECTION("non-zero reserved words") {
        ReadbackRequestFixture fixture = buildValidReadbackRequest();
        writeUint32(fixture.m_request, 12u, 1u);
        const std::vector<std::byte> bytes = buildEnvelope(fixture);
        const auto view = RenderingRequestDecoder::decode(asSpan(bytes));
        REQUIRE(view.has_value());
        REQUIRE_FALSE(
            RenderingRequestDecoder::decodeReadbackRequest(view.value()).has_value());
    }
    SECTION("output name leaves the data section") {
        ReadbackRequestFixture fixture = buildValidReadbackRequest();
        writeUint64(fixture.m_request, 0u, 3u);
        const std::vector<std::byte> bytes = buildEnvelope(fixture);
        const auto view = RenderingRequestDecoder::decode(asSpan(bytes));
        REQUIRE(view.has_value());
        REQUIRE_FALSE(
            RenderingRequestDecoder::decodeReadbackRequest(view.value()).has_value());
    }
    SECTION("empty readback range") {
        ReadbackRequestFixture fixture = buildValidReadbackRequest();
        writeUint32(fixture.m_request, 24u, 0u);
        const std::vector<std::byte> bytes = buildEnvelope(fixture);
        const auto view = RenderingRequestDecoder::decode(asSpan(bytes));
        REQUIRE(view.has_value());
        REQUIRE_FALSE(
            RenderingRequestDecoder::decodeReadbackRequest(view.value()).has_value());
    }
}

TEST_CASE("Committed readback response equals the encoder output") {
    const std::string absoluteFilePath = std::string(BARRIEWW_TEST_DATA_DIRECTORY)
        + "/RenderingProtocol/ReadbackResponseVersionOne.bin";
    std::ifstream fileStream(absoluteFilePath, std::ios::binary | std::ios::ate);
    REQUIRE(fileStream.is_open());
    const std::streamsize fileByteCount = fileStream.tellg();
    fileStream.seekg(0);
    std::vector<std::byte> fixtureBytes(static_cast<std::size_t>(fileByteCount));
    fileStream.read(reinterpret_cast<char*>(fixtureBytes.data()), fileByteCount);

    const ResponseDescription description = buildReadbackResponse();
    REQUIRE(RenderingResponseEncoder::requiredResponseBytes(description) == 296u);
    std::vector<std::byte> encodedBytes(296u, std::byte{0});
    const auto written = RenderingResponseEncoder::writeResponse(
        description, std::span<std::byte>(encodedBytes.data(), encodedBytes.size()));
    REQUIRE(written.has_value());
    REQUIRE(encodedBytes.size() == fixtureBytes.size());
    for (std::size_t byteIndex = 0u; byteIndex < fixtureBytes.size(); ++byteIndex) {
        REQUIRE(encodedBytes[byteIndex] == fixtureBytes[byteIndex]);
    }
}
