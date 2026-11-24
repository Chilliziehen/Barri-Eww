#include "BarriEww/Rendering/Interoperability/ExecutionTicket.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingProtocol.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRuntime.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRuntimeBoundary.hpp"

#include <catch2/catch_test_macros.hpp>

#include <array>
#include <expected>
#include <memory>
#include <string_view>
#include <cstddef>
#include <cstdint>
#include <string>
#include <vector>

using namespace BarriEww::Rendering;
using namespace BarriEww::Rendering::Interoperability;

namespace {

constexpr std::uint32_t m_request_magic = 0x54524542u;
constexpr std::uint32_t m_header_byte_size = 96u;
constexpr std::uint32_t m_section_entry_byte_size = 32u;

struct SectionBytes {
    std::uint32_t m_type;
    std::uint32_t m_stride;
    std::uint64_t m_element_count;
    std::vector<std::byte> m_payload;
};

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

std::size_t alignToEight(std::size_t byteCount) {
    return (byteCount + 7u) & ~static_cast<std::size_t>(7u);
}

/**
 * Builds one 0.2 request envelope from a section list, using the same header and directory layout
 * the Java writer uses. Test-only: the Native library never writes requests.
 */
std::vector<std::byte> buildEnvelope(std::uint32_t operationCode, std::uint64_t requestSequence,
                                     std::vector<SectionBytes> sections) {
    std::size_t totalByteSize = m_header_byte_size
        + static_cast<std::size_t>(sections.size()) * m_section_entry_byte_size;
    std::vector<std::size_t> sectionOffsets;
    sectionOffsets.reserve(sections.size());
    for (const SectionBytes& section : sections) {
        totalByteSize = alignToEight(totalByteSize);
        sectionOffsets.push_back(totalByteSize);
        totalByteSize += section.m_payload.size();
    }
    totalByteSize = alignToEight(totalByteSize);
    std::vector<std::byte> envelope(totalByteSize, std::byte{0});
    writeUint32(envelope, 0u, m_request_magic);
    writeUint16(envelope, 4u, 1u);
    writeUint16(envelope, 6u, 0u);
    writeUint32(envelope, 8u, m_header_byte_size);
    writeUint32(envelope, 12u, operationCode);
    writeUint64(envelope, 16u, totalByteSize);
    writeUint64(envelope, 24u, requestSequence);
    writeUint64(envelope, 32u, 1u);
    writeUint64(envelope, 40u, 1u);
    writeUint64(envelope, 48u, 1u);
    writeUint64(envelope, 56u, 0u);
    writeUint64(envelope, 64u, m_header_byte_size);
    writeUint32(envelope, 72u, static_cast<std::uint32_t>(sections.size()));
    writeUint64(envelope, 80u, 1u);
    for (std::size_t sectionIndex = 0u; sectionIndex < sections.size(); ++sectionIndex) {
        const std::size_t entryOffset =
            m_header_byte_size + sectionIndex * m_section_entry_byte_size;
        writeUint32(envelope, entryOffset, sections[sectionIndex].m_type);
        writeUint32(envelope, entryOffset + 4u, sections[sectionIndex].m_stride);
        writeUint64(envelope, entryOffset + 8u, sectionOffsets[sectionIndex]);
        writeUint64(envelope, entryOffset + 16u, sections[sectionIndex].m_element_count);
        writeUint64(envelope, entryOffset + 24u, sections[sectionIndex].m_payload.size());
        for (std::size_t byteIndex = 0u; byteIndex < sections[sectionIndex].m_payload.size();
             ++byteIndex) {
            envelope[sectionOffsets[sectionIndex] + byteIndex] =
                sections[sectionIndex].m_payload[byteIndex];
        }
    }
    return envelope;
}

SectionBytes makeReadbackSection(const std::string& outputName) {
    SectionBytes section;
    section.m_type = RenderingProtocol::m_section_readback_request;
    section.m_stride = RenderingProtocol::m_readback_request_stride;
    section.m_element_count = 1u;
    section.m_payload.assign(RenderingProtocol::m_readback_request_stride, std::byte{0});
    writeUint64(section.m_payload, RenderingProtocol::m_readback_request_name_offset_offset,
                0u);
    writeUint32(section.m_payload,
                RenderingProtocol::m_readback_request_name_byte_count_offset,
                static_cast<std::uint32_t>(outputName.size()));
    writeUint64(section.m_payload, RenderingProtocol::m_readback_request_byte_offset_offset,
                0u);
    writeUint32(section.m_payload, RenderingProtocol::m_readback_request_byte_count_offset,
                16u);
    return section;
}

SectionBytes makeDataBytesSection(const std::string& outputName) {
    SectionBytes section;
    section.m_type = RenderingProtocol::m_section_data_bytes;
    section.m_stride = 1u;
    section.m_element_count = static_cast<std::uint64_t>(outputName.size());
    section.m_payload.reserve(outputName.size());
    for (char nameByte : outputName) {
        section.m_payload.push_back(static_cast<std::byte>(nameByte));
    }
    return section;
}

class ImmediateBackend final : public ExecutionBackend {
public:
    [[nodiscard]] std::expected<void, std::string_view> record() override {
        return std::expected<void, std::string_view>{};
    }

    [[nodiscard]] std::expected<Foundation::CompletionToken, std::string_view> submit(
        std::uint64_t batchIdentifier, std::uint64_t receiptSequence) override {
        Foundation::CompletionToken token;
        token.m_device_generation = 1u;
        token.m_submission_sequence = receiptSequence + batchIdentifier;
        return token;
    }

    [[nodiscard]] bool isComplete(const Foundation::CompletionToken& completionToken)
        const override {
        (void) completionToken;
        return true;
    }
};

} // namespace

TEST_CASE("Execution ticket records readback intent and its single fetch result") {
    ExecutionTicket ticket(std::make_unique<ImmediateBackend>(),
                           Foundation::ExecutionIdentity{}, std::vector<std::uint64_t>{1u}, 1u);
    REQUIRE_FALSE(ticket.hasReadbackRequest());
    REQUIRE_FALSE(ticket.isReadbackFetched());

    ticket.setReadbackRequest(FrameReadbackRequest{"clear.readback", 4u, 8u});
    REQUIRE(ticket.hasReadbackRequest());
    REQUIRE(ticket.getReadbackRequest().m_output_name == "clear.readback");
    REQUIRE_FALSE(ticket.isReadbackFetched());

    ticket.storeReadbackBytes(std::vector<std::byte>(8u, std::byte{0x5A}));
    REQUIRE(ticket.isReadbackFetched());
    REQUIRE(ticket.getReadbackBytes().size() == 8u);
    REQUIRE(ticket.getReadbackFailure().empty());

    ExecutionTicket failingTicket(std::make_unique<ImmediateBackend>(),
                                  Foundation::ExecutionIdentity{},
                                  std::vector<std::uint64_t>{1u}, 2u);
    failingTicket.setReadbackRequest(FrameReadbackRequest{"clear.readback", 0u, 4u});
    failingTicket.storeReadbackFailure("no frame output reader is attached to this runtime");
    REQUIRE(failingTicket.isReadbackFetched());
    REQUIRE(failingTicket.getReadbackBytes().empty());
    REQUIRE(failingTicket.getReadbackFailure()
            == "no frame output reader is attached to this runtime");
}

TEST_CASE("Enqueue rejects a readback that has no realized frame table") {
    std::vector<std::byte> enqueueRequest = buildEnvelope(3u, 2u,
        {makeDataBytesSection("clear.readback"), makeReadbackSection("clear.readback")});
    std::array<std::byte, 2048> responseBuffer{};

    const std::uint32_t enqueueStatus = RenderingRuntimeBoundary::enqueueRenderingFrame(
        0xDEADBEEFull, enqueueRequest.data(), enqueueRequest.size(), responseBuffer.data(),
        responseBuffer.size());

    REQUIRE(enqueueStatus == RenderingProtocol::m_operation_status_stale_handle);
}

TEST_CASE("Readback section decodes and reports its own window") {
    std::vector<std::byte> enqueueRequest = buildEnvelope(3u, 2u,
        {makeDataBytesSection("clear.readback"), makeReadbackSection("clear.readback")});
    const auto view = RenderingRequestDecoder::decode(
        std::span<const std::byte>(enqueueRequest.data(), enqueueRequest.size()));
    REQUIRE(view.has_value());
    const auto readback = RenderingRequestDecoder::decodeReadbackRequest(view.value());
    REQUIRE(readback.has_value());
    REQUIRE(readback->m_output_name_blob_relative_offset == 0u);
    REQUIRE(readback->m_output_name_byte_count == std::string("clear.readback").size());
    REQUIRE(readback->m_readback_byte_count == 16u);
}
