#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"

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

void writeResourceHandle(std::vector<std::byte>& payload, std::size_t rowBase,
                         std::uint64_t registryIdentifier, std::uint32_t slotIndex,
                         std::uint32_t kindCode, std::uint64_t slotGeneration) {
    writeUint64(payload, rowBase + 0u, registryIdentifier);
    writeUint32(payload, rowBase + 8u, slotIndex);
    writeUint32(payload, rowBase + 12u, kindCode);
    writeUint64(payload, rowBase + 16u, slotGeneration);
}

void writeImageRange(std::vector<std::byte>& payload, std::size_t rowBase) {
    writeUint32(payload, rowBase + 0u, 2u);
    writeUint32(payload, rowBase + 4u, 1u);
    writeUint32(payload, rowBase + 12u, 1u);
    writeUint32(payload, rowBase + 20u, 1u);
}

struct EnqueueFixture {
    std::vector<std::byte> m_tasks = std::vector<std::byte>(96u, std::byte{0});
    std::vector<std::byte> m_batches = std::vector<std::byte>(64u, std::byte{0});
    std::vector<std::byte> m_dependencies = std::vector<std::byte>(24u, std::byte{0});
    std::vector<std::byte> m_use_indices = std::vector<std::byte>(8u, std::byte{0});
    std::vector<std::byte> m_streams = std::vector<std::byte>(16u, std::byte{0});
    std::vector<std::byte> m_command_bytes = std::vector<std::byte>(8u, std::byte{0x11});
    std::vector<std::byte> m_resource_slots = std::vector<std::byte>(96u, std::byte{0});
    std::vector<std::byte> m_binding_slots = std::vector<std::byte>(16u, std::byte{0});
    std::vector<std::byte> m_pipeline_slots = std::vector<std::byte>(16u, std::byte{0});
};

EnqueueFixture buildValidEnqueue() {
    EnqueueFixture fixture;

    writeUint64(fixture.m_tasks, 0u, 1000u);
    writeUint64(fixture.m_tasks, 8u, 7u);
    writeUint64(fixture.m_tasks, 16u, 200u);
    writeUint64(fixture.m_tasks, 24u, 5u);
    writeUint64(fixture.m_tasks, 32u, 8u);
    writeUint32(fixture.m_tasks, 40u, 0u);
    writeUint32(fixture.m_tasks, 44u, 1u);
    writeUint32(fixture.m_tasks, 48u, 0u);
    writeUint32(fixture.m_tasks, 52u, 2u);
    writeUint32(fixture.m_tasks, 56u, 0u);
    writeUint32(fixture.m_tasks, 60u, 0u);
    writeUint32(fixture.m_tasks, 64u, 0u);
    writeUint32(fixture.m_tasks, 68u, 0u);
    writeUint32(fixture.m_tasks, 72u, 0u);

    writeUint64(fixture.m_batches, 0u, 200u);
    writeUint64(fixture.m_batches, 8u, 7u);
    writeUint32(fixture.m_batches, 16u, 0u);
    writeUint32(fixture.m_batches, 20u, 0u);
    writeUint32(fixture.m_batches, 24u, 1u);
    writeUint32(fixture.m_batches, 28u, 0u);
    writeUint32(fixture.m_batches, 32u, 0u);
    writeUint32(fixture.m_batches, 36u, 0u);
    writeUint32(fixture.m_batches, 40u, 2u);
    writeUint32(fixture.m_batches, 44u, 0u);

    writeUint64(fixture.m_dependencies, 0u, 900u);
    writeUint64(fixture.m_dependencies, 8u, 200u);
    writeUint64(fixture.m_dependencies, 16u, 200u);

    writeUint32(fixture.m_use_indices, 0u, 0u);
    writeUint32(fixture.m_use_indices, 4u, 1u);

    writeUint64(fixture.m_streams, 0u, 0u);
    writeUint64(fixture.m_streams, 8u, 8u);

    writeResourceHandle(fixture.m_resource_slots, 0u, 5u, 3u, 1u, 9u);
    writeImageRange(fixture.m_resource_slots, 32u);
    writeUint32(fixture.m_resource_slots, 72u, 1u);
    writeUint32(fixture.m_resource_slots, 76u, 3u);
    writeUint64(fixture.m_resource_slots, 80u, 300u);

    writeUint64(fixture.m_binding_slots, 0u, 400u);
    writeUint64(fixture.m_binding_slots, 8u, 401u);
    writeUint64(fixture.m_pipeline_slots, 0u, 500u);
    writeUint64(fixture.m_pipeline_slots, 8u, 501u);
    return fixture;
}

std::vector<std::byte> buildEnvelope(const EnqueueFixture& fixture) {
    struct SectionSpec {
        std::uint32_t m_type;
        std::uint32_t m_stride;
        const std::vector<std::byte>* m_payload;
    };
    const std::vector<SectionSpec> specs{
        {40u, 96u, &fixture.m_tasks},
        {41u, 64u, &fixture.m_batches},
        {42u, 24u, &fixture.m_dependencies},
        {43u, 4u, &fixture.m_use_indices},
        {44u, 16u, &fixture.m_streams},
        {45u, 1u, &fixture.m_command_bytes},
        {46u, 96u, &fixture.m_resource_slots},
        {47u, 16u, &fixture.m_binding_slots},
        {48u, 16u, &fixture.m_pipeline_slots},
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
    writeUint32(bytes, 12u, 3u);
    writeUint64(bytes, 16u, totalByteSize);
    writeUint64(bytes, 24u, 3u);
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

std::expected<RenderingEnqueueSections, std::string_view> decodeEnqueue(
    const EnqueueFixture& fixture) {
    const std::vector<std::byte> bytes = buildEnvelope(fixture);
    const auto view = RenderingRequestDecoder::decode(asSpan(bytes));
    if (!view.has_value()) {
        return std::unexpected(view.error());
    }
    return RenderingRequestDecoder::decodeEnqueueSections(view.value());
}

} // namespace

TEST_CASE("Enqueue section decoder accepts coherent tasks, batches and slots") {
    const EnqueueFixture fixture = buildValidEnqueue();

    const auto decoded = decodeEnqueue(fixture);

    REQUIRE(decoded.has_value());
    const RenderingEnqueueSections& sections = decoded.value();
    REQUIRE(sections.m_render_tasks.size() == 1u);
    REQUIRE(sections.m_render_tasks[0].m_task_identifier == 1000u);
    REQUIRE(sections.m_render_tasks[0].m_batch_identifier == 200u);
    REQUIRE(sections.m_render_tasks[0].m_task_kind == RenderTask::m_kind_graphics);
    REQUIRE(sections.m_render_tasks[0].m_use_window.m_item_count == 2u);
    REQUIRE(sections.m_submission_batches.size() == 1u);
    REQUIRE(sections.m_submission_batches[0].m_batch_identifier == 200u);
    REQUIRE(sections.m_submission_batches[0].m_task_window.m_item_count == 1u);
    REQUIRE(sections.m_dependencies.size() == 1u);
    REQUIRE(sections.m_dependencies[0].m_predecessor_ticket_token == 900u);
    REQUIRE(sections.m_use_indices.size() == 2u);
    REQUIRE(sections.m_command_streams.size() == 1u);
    REQUIRE(sections.m_command_streams[0].m_byte_count == 8u);
    REQUIRE(sections.m_command_bytes.size() == 8u);
    REQUIRE(sections.m_resource_slots.size() == 1u);
    REQUIRE(sections.m_resource_slots[0].m_table_entry_identifier == 300u);
    REQUIRE(sections.m_binding_slots.size() == 1u);
    REQUIRE(sections.m_binding_slots[0].m_plan_identifier == 401u);
    REQUIRE(sections.m_pipeline_slots.size() == 1u);
    REQUIRE(sections.m_pipeline_slots[0].m_selection_identifier == 500u);
}

TEST_CASE("Enqueue section decoder rejects malformed task tables") {
    SECTION("unknown task kind") {
        EnqueueFixture fixture = buildValidEnqueue();
        writeUint32(fixture.m_tasks, 44u, 9u);
        REQUIRE_FALSE(decodeEnqueue(fixture).has_value());
    }
    SECTION("task use window leaves the use indices") {
        EnqueueFixture fixture = buildValidEnqueue();
        writeUint32(fixture.m_tasks, 52u, 3u);
        REQUIRE_FALSE(decodeEnqueue(fixture).has_value());
    }
    SECTION("non-zero task reserved words") {
        EnqueueFixture fixture = buildValidEnqueue();
        writeUint64(fixture.m_tasks, 76u, 1u);
        REQUIRE_FALSE(decodeEnqueue(fixture).has_value());
    }
    SECTION("task does not belong to its batch") {
        EnqueueFixture fixture = buildValidEnqueue();
        writeUint64(fixture.m_tasks, 16u, 201u);
        REQUIRE_FALSE(decodeEnqueue(fixture).has_value());
    }
    SECTION("dependency names an unknown batch") {
        EnqueueFixture fixture = buildValidEnqueue();
        writeUint64(fixture.m_dependencies, 16u, 999u);
        REQUIRE_FALSE(decodeEnqueue(fixture).has_value());
    }
    SECTION("command stream leaves the command bytes") {
        EnqueueFixture fixture = buildValidEnqueue();
        writeUint64(fixture.m_streams, 0u, 4u);
        REQUIRE_FALSE(decodeEnqueue(fixture).has_value());
    }
    SECTION("resource slot view kind differs from the handle kind") {
        EnqueueFixture fixture = buildValidEnqueue();
        writeUint32(fixture.m_resource_slots, 76u, 1u);
        REQUIRE_FALSE(decodeEnqueue(fixture).has_value());
    }
    SECTION("missing submission batches section") {
        EnqueueFixture fixture = buildValidEnqueue();
        fixture.m_batches.clear();
        REQUIRE_FALSE(decodeEnqueue(fixture).has_value());
    }
}

TEST_CASE("Committed enqueue fixture decodes tasks, batches and slots") {
    const std::string absoluteFilePath = std::string(BARRIEWW_TEST_DATA_DIRECTORY)
        + "/RenderingProtocol/FrameEnqueueRequestVersionOne.bin";
    std::ifstream fileStream(absoluteFilePath, std::ios::binary | std::ios::ate);
    REQUIRE(fileStream.is_open());
    const std::streamsize fileByteCount = fileStream.tellg();
    fileStream.seekg(0);
    std::vector<std::byte> fixtureBytes(static_cast<std::size_t>(fileByteCount));
    fileStream.read(reinterpret_cast<char*>(fixtureBytes.data()), fileByteCount);

    const auto decodedView = RenderingRequestDecoder::decode(asSpan(fixtureBytes));
    REQUIRE(decodedView.has_value());
    REQUIRE(decodedView.value().getOperationCode() == 3u);
    REQUIRE(decodedView.value().getSections().size() == 9u);

    const auto decoded = RenderingRequestDecoder::decodeEnqueueSections(decodedView.value());
    REQUIRE(decoded.has_value());
    const RenderingEnqueueSections& sections = decoded.value();
    REQUIRE(sections.m_render_tasks.size() == 1u);
    REQUIRE(sections.m_render_tasks[0].m_task_identifier == 1000u);
    REQUIRE(sections.m_render_tasks[0].m_execution_order_key == 5u);
    REQUIRE(sections.m_render_tasks[0].m_scope_identifier == 8u);
    REQUIRE(sections.m_render_tasks[0].m_use_window.m_item_count == 2u);
    REQUIRE(sections.m_submission_batches.size() == 1u);
    REQUIRE(sections.m_submission_batches[0].m_batch_identifier == 200u);
    REQUIRE(sections.m_dependencies.size() == 1u);
    REQUIRE(sections.m_dependencies[0].m_predecessor_ticket_token == 900u);
    REQUIRE(sections.m_use_indices.size() == 2u);
    REQUIRE(sections.m_use_indices[1] == 1u);
    REQUIRE(sections.m_command_streams.size() == 1u);
    REQUIRE(sections.m_command_streams[0].m_byte_count == 8u);
    REQUIRE(sections.m_command_bytes.size() == 8u);
    REQUIRE(sections.m_resource_slots.size() == 1u);
    REQUIRE(sections.m_resource_slots[0].m_view_format == 1u);
    REQUIRE(sections.m_resource_slots[0].m_view_kind == 3u);
    REQUIRE(sections.m_binding_slots[0].m_plan_identifier == 401u);
    REQUIRE(sections.m_pipeline_slots[0].m_selection_identifier == 500u);
}
