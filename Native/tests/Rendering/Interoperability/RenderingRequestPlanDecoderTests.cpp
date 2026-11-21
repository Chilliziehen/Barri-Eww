#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstddef>
#include <cstdint>
#include <cstring>
#include <span>
#include <vector>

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

void writeFloat(std::vector<std::byte>& bytes, std::size_t offset, float value) {
    std::uint32_t bits = 0u;
    static_assert(sizeof(bits) == sizeof(value));
    std::memcpy(&bits, &value, sizeof(bits));
    writeUint32(bytes, offset, bits);
}

std::vector<std::byte> makeRow(std::size_t byteSize) {
    return std::vector<std::byte>(byteSize, std::byte{0});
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

void writeImageRange(std::vector<std::byte>& payload, std::size_t rowBase,
                     std::uint32_t aspectMask, std::uint32_t baseMip, std::uint32_t mipCount,
                     std::uint32_t baseLayer, std::uint32_t layerCount) {
    writeUint32(payload, rowBase + 0u, 2u);
    writeUint32(payload, rowBase + 4u, aspectMask);
    writeUint32(payload, rowBase + 8u, baseMip);
    writeUint32(payload, rowBase + 12u, mipCount);
    writeUint32(payload, rowBase + 16u, baseLayer);
    writeUint32(payload, rowBase + 20u, layerCount);
    writeUint64(payload, rowBase + 24u, 0u);
    writeUint64(payload, rowBase + 32u, 0u);
}

struct PlanFixture {
    std::vector<std::byte> m_passes = makeRow(64u);
    std::vector<std::byte> m_scopes = makeRow(48u);
    std::vector<std::byte> m_attachments = makeRow(128u);
    std::vector<std::byte> m_uses = makeRow(128u);
    std::vector<std::byte> m_synchronization_requirements;
    std::vector<std::byte> m_outputs = makeRow(96u);
    std::vector<std::byte> m_lifetimes = makeRow(64u);
    std::vector<std::byte> m_identifiers;
    std::vector<std::byte> m_data_bytes;
};

PlanFixture buildValidPlan() {
    PlanFixture fixture;
    // PLANNED_PASSES: identity 7, definition order 1, compute domain, execution order 3.
    writeUint64(fixture.m_passes, 0u, 7u);
    writeUint32(fixture.m_passes, 8u, 1u);
    writeUint32(fixture.m_passes, 12u, 2u);
    writeUint32(fixture.m_passes, 16u, 0u);
    writeUint32(fixture.m_passes, 20u, 0u);
    writeUint32(fixture.m_passes, 24u, 0u);
    writeUint32(fixture.m_passes, 28u, 1u);
    writeUint32(fixture.m_passes, 32u, 0u);
    writeUint32(fixture.m_passes, 36u, 0u);
    writeUint32(fixture.m_passes, 40u, 0u);
    writeUint32(fixture.m_passes, 44u, 0u);
    writeUint32(fixture.m_passes, 48u, 3u);
    writeUint32(fixture.m_passes, 52u, 1u);

    // RENDERING_SCOPES: one 320x240 scope 8 owned by pass 7.
    writeUint64(fixture.m_scopes, 0u, 7u);
    writeUint64(fixture.m_scopes, 8u, 8u);
    writeUint32(fixture.m_scopes, 16u, 0u);
    writeUint32(fixture.m_scopes, 20u, 0u);
    writeUint32(fixture.m_scopes, 24u, 320u);
    writeUint32(fixture.m_scopes, 28u, 240u);
    writeUint32(fixture.m_scopes, 32u, 0u);
    writeUint32(fixture.m_scopes, 36u, 1u);

    // PASS_ATTACHMENTS: color slot 0, clear, store, full coverage.
    writeUint64(fixture.m_attachments, 0u, 7u);
    writeResourceHandle(fixture.m_attachments, 8u, 5u, 3u, 1u, 9u);
    writeImageRange(fixture.m_attachments, 40u, 1u, 0u, 1u, 0u, 1u);
    writeUint32(fixture.m_attachments, 80u, 0u);
    writeUint32(fixture.m_attachments, 84u, 2u);
    writeUint32(fixture.m_attachments, 88u, 1u);
    writeUint32(fixture.m_attachments, 92u, 1u);
    writeFloat(fixture.m_attachments, 96u, 0.1f);
    writeFloat(fixture.m_attachments, 100u, 0.2f);
    writeFloat(fixture.m_attachments, 104u, 0.3f);
    writeFloat(fixture.m_attachments, 108u, 1.0f);
    writeUint64(fixture.m_attachments, 112u, 8u);
    writeUint32(fixture.m_attachments, 120u, 0u);
    writeUint32(fixture.m_attachments, 124u, 0u);

    // PLANNED_RESOURCE_USES: read-write with explicit read and write masks.
    writeUint64(fixture.m_uses, 0u, 7u);
    writeResourceHandle(fixture.m_uses, 8u, 5u, 3u, 1u, 9u);
    writeImageRange(fixture.m_uses, 40u, 1u, 0u, 1u, 0u, 1u);
    writeUint32(fixture.m_uses, 80u, 3u);
    writeUint32(fixture.m_uses, 84u, 2u);
    writeUint32(fixture.m_uses, 88u, 1u);
    writeUint32(fixture.m_uses, 92u, 1u);
    writeUint64(fixture.m_uses, 96u, 1u | 512u);
    writeUint64(fixture.m_uses, 104u, 2u);

    // GRAPH_OUTPUTS: readback of the same image, name "color" at blob offset 0.
    writeResourceHandle(fixture.m_outputs, 0u, 5u, 3u, 1u, 9u);
    writeImageRange(fixture.m_outputs, 32u, 1u, 0u, 1u, 0u, 1u);
    writeUint64(fixture.m_outputs, 72u, 0u);
    writeUint32(fixture.m_outputs, 80u, 5u);
    writeUint32(fixture.m_outputs, 84u, 3u);
    writeUint32(fixture.m_outputs, 88u, 8192u);

    // RESOURCE_LIFETIMES: execution orders 0..3 with the color attachment usage.
    writeResourceHandle(fixture.m_lifetimes, 0u, 5u, 3u, 1u, 9u);
    writeUint32(fixture.m_lifetimes, 32u, 0u);
    writeUint32(fixture.m_lifetimes, 36u, 3u);
    writeUint64(fixture.m_lifetimes, 40u, 2u);

    fixture.m_data_bytes = {std::byte{'c'}, std::byte{'o'}, std::byte{'l'}, std::byte{'o'},
                            std::byte{'r'}};
    return fixture;
}

std::vector<std::byte> buildEnvelope(const PlanFixture& fixture) {
    struct SectionSpec {
        std::uint32_t m_type;
        std::uint32_t m_stride;
        const std::vector<std::byte>* m_payload;
    };
    const std::vector<SectionSpec> specs{
        {10u, 64u, &fixture.m_passes},
        {11u, 128u, &fixture.m_uses},
        {12u, 128u, &fixture.m_synchronization_requirements},
        {13u, 96u, &fixture.m_outputs},
        {14u, 64u, &fixture.m_lifetimes},
        {15u, 8u, &fixture.m_identifiers},
        {16u, 128u, &fixture.m_attachments},
        {17u, 48u, &fixture.m_scopes},
        {33u, 1u, &fixture.m_data_bytes},
    };
    std::vector<SectionSpec> presentSpecs;
    for (const SectionSpec& spec : specs) {
        if (!spec.m_payload->empty()) {
            presentSpecs.push_back(spec);
        }
    }
    std::uint64_t cursor = 96u + static_cast<std::uint64_t>(presentSpecs.size()) * 32u;
    cursor = (cursor + 7u) & ~7ull;
    std::vector<std::uint64_t> offsets;
    for (const SectionSpec& spec : presentSpecs) {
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
    writeUint32(bytes, 72u, static_cast<std::uint32_t>(presentSpecs.size()));
    for (std::size_t sectionIndex = 0u; sectionIndex < presentSpecs.size(); ++sectionIndex) {
        const SectionSpec& spec = presentSpecs[sectionIndex];
        const std::size_t entryOffset = 96u + sectionIndex * 32u;
        writeUint32(bytes, entryOffset, spec.m_type);
        writeUint32(bytes, entryOffset + 4u, spec.m_stride);
        writeUint64(bytes, entryOffset + 8u, offsets[sectionIndex]);
        writeUint64(bytes, entryOffset + 16u,
                    spec.m_payload->size() / spec.m_stride);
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

std::expected<RenderingPlanSections, std::string_view> decodePlan(const PlanFixture& fixture) {
    const std::vector<std::byte> bytes = buildEnvelope(fixture);
    const auto view = RenderingRequestDecoder::decode(asSpan(bytes));
    if (!view.has_value()) {
        return std::unexpected(view.error());
    }
    return RenderingRequestDecoder::decodeRenderingPlan(view.value());
}

} // namespace

TEST_CASE("Rendering plan decoder accepts a coherent realize request") {
    const PlanFixture fixture = buildValidPlan();

    const auto decoded = decodePlan(fixture);

    REQUIRE(decoded.has_value());
    const RenderingPlanSections& plan = decoded.value();
    REQUIRE(plan.m_planned_passes.size() == 1u);
    const PlannedPassDescription& pass = plan.m_planned_passes.front();
    REQUIRE(pass.m_pass_identifier == 7u);
    REQUIRE(pass.m_stable_order_index == 1u);
    REQUIRE(pass.m_execution_domain == Graph::PassExecutionDomain::COMPUTE);
    REQUIRE(pass.m_execution_order_index == 3u);
    REQUIRE(pass.m_scope_window.m_first_index == 0u);
    REQUIRE(pass.m_scope_window.m_item_count == 1u);
    REQUIRE(pass.m_use_window.m_first_index == 0u);
    REQUIRE(pass.m_use_window.m_item_count == 1u);
    REQUIRE(pass.m_predecessor_window.isEmpty());

    REQUIRE(plan.m_rendering_scopes.size() == 1u);
    REQUIRE(plan.m_rendering_scopes.front().m_area_width == 320u);
    REQUIRE(plan.m_rendering_scopes.front().m_attachment_window.m_first_index == 0u);
    REQUIRE(plan.m_rendering_scopes.front().m_attachment_window.m_item_count == 1u);

    REQUIRE(plan.m_pass_attachments.size() == 1u);
    const PassAttachmentDescription& attachment = plan.m_pass_attachments.front();
    REQUIRE(attachment.m_attachment_slot == 0);
    REQUIRE(attachment.m_load_policy == Graph::AttachmentLoadPolicy::CLEAR);
    REQUIRE(attachment.m_store_policy == Graph::ResourceStorePolicy::STORE);
    REQUIRE(attachment.m_write_coverage == Graph::WriteCoverage::FULL_RANGE);
    REQUIRE(attachment.m_clear_values[3] == 1.0f);
    REQUIRE(attachment.m_resource_handle.m_registry_identifier == 5u);
    REQUIRE(attachment.m_resource_handle.m_resource_kind
            == Foundation::ResourceKind::IMAGE);
    REQUIRE(attachment.m_resource_range.isImageRange());

    REQUIRE(plan.m_planned_resource_uses.size() == 1u);
    const PlannedResourceUse& use = plan.m_planned_resource_uses.front();
    REQUIRE(use.m_access_mode == Foundation::AccessMode::READ_WRITE);
    REQUIRE(use.m_read_usage_mask == (1u | 512u));
    REQUIRE(use.m_write_usage_mask == 2u);

    REQUIRE(plan.m_graph_outputs.size() == 1u);
    REQUIRE(plan.m_graph_outputs.front().m_output_kind == Graph::GraphOutputKind::READBACK);
    REQUIRE(plan.m_graph_outputs.front().m_required_final_usage == 8192u);
    REQUIRE(plan.m_data_bytes.size() == 5u);

    REQUIRE(plan.m_resource_lifetimes.size() == 1u);
    REQUIRE(plan.m_resource_lifetimes.front().m_last_execution_order_index == 3);
}

TEST_CASE("Rendering plan decoder rejects malformed plan records") {
    SECTION("section stride differs from the protocol") {
        const std::vector<std::byte> bytes = [] {
            const PlanFixture fixture = buildValidPlan();
            return buildEnvelope(fixture);
        }();
        std::vector<std::byte> mutated = bytes;
        // PLANNED_PASSES is the first directory entry: keep byteSize consistent while the
        // stride no longer matches the record layout.
        writeUint32(mutated, 100u, 32u);
        writeUint64(mutated, 112u, 2u);
        const auto view = RenderingRequestDecoder::decode(asSpan(mutated));
        REQUIRE(view.has_value());
        REQUIRE_FALSE(RenderingRequestDecoder::decodeRenderingPlan(view.value()).has_value());
    }
    SECTION("missing planned passes section") {
        PlanFixture fixture = buildValidPlan();
        fixture.m_passes.clear();
        REQUIRE_FALSE(decodePlan(fixture).has_value());
    }
    SECTION("non-zero planned pass reserved words") {
        PlanFixture fixture = buildValidPlan();
        writeUint64(fixture.m_passes, 56u, 1u);
        REQUIRE_FALSE(decodePlan(fixture).has_value());
    }
    SECTION("unknown execution domain") {
        PlanFixture fixture = buildValidPlan();
        writeUint32(fixture.m_passes, 12u, 9u);
        REQUIRE_FALSE(decodePlan(fixture).has_value());
    }
    SECTION("pass window leaves its section") {
        PlanFixture fixture = buildValidPlan();
        writeUint32(fixture.m_passes, 28u, 2u);
        REQUIRE_FALSE(decodePlan(fixture).has_value());
    }
    SECTION("scope belongs to another pass") {
        PlanFixture fixture = buildValidPlan();
        writeUint64(fixture.m_scopes, 0u, 99u);
        REQUIRE_FALSE(decodePlan(fixture).has_value());
    }
    SECTION("attachment names another scope") {
        PlanFixture fixture = buildValidPlan();
        writeUint64(fixture.m_attachments, 112u, 42u);
        REQUIRE_FALSE(decodePlan(fixture).has_value());
    }
    SECTION("color slots must be contiguous") {
        PlanFixture fixture = buildValidPlan();
        writeUint32(fixture.m_attachments, 80u, 1u);
        REQUIRE_FALSE(decodePlan(fixture).has_value());
    }
    SECTION("unknown usage bit") {
        PlanFixture fixture = buildValidPlan();
        writeUint64(fixture.m_uses, 104u, 1ull << 40u);
        REQUIRE_FALSE(decodePlan(fixture).has_value());
    }
    SECTION("image range with byte coordinates") {
        PlanFixture fixture = buildValidPlan();
        writeUint64(fixture.m_uses, 40u + 32u, 16u);
        REQUIRE_FALSE(decodePlan(fixture).has_value());
    }
    SECTION("read-only attachment without its contract") {
        PlanFixture fixture = buildValidPlan();
        writeUint32(fixture.m_attachments, 80u, 0xFFFFFFFFu);
        writeUint32(fixture.m_attachments, 124u, 1u);
        REQUIRE_FALSE(decodePlan(fixture).has_value());
    }
    SECTION("graph output name leaves the data section") {
        PlanFixture fixture = buildValidPlan();
        writeUint64(fixture.m_outputs, 72u, 3u);
        REQUIRE_FALSE(decodePlan(fixture).has_value());
    }
    SECTION("graph output name is not UTF-8") {
        PlanFixture fixture = buildValidPlan();
        fixture.m_data_bytes[0] = static_cast<std::byte>(0xC0u);
        REQUIRE_FALSE(decodePlan(fixture).has_value());
    }
    SECTION("duplicate graph output names") {
        PlanFixture fixture = buildValidPlan();
        std::vector<std::byte> duplicatedOutputs = fixture.m_outputs;
        duplicatedOutputs.resize(96u * 2u, std::byte{0});
        for (std::size_t byteIndex = 0u; byteIndex < 96u; ++byteIndex) {
            duplicatedOutputs[96u + byteIndex] = fixture.m_outputs[byteIndex];
        }
        fixture.m_outputs = duplicatedOutputs;
        REQUIRE_FALSE(decodePlan(fixture).has_value());
    }
    SECTION("unused export lifetime without the exported flag") {
        PlanFixture fixture = buildValidPlan();
        writeUint32(fixture.m_lifetimes, 32u, 0xFFFFFFFFu);
        writeUint32(fixture.m_lifetimes, 36u, 0xFFFFFFFFu);
        REQUIRE_FALSE(decodePlan(fixture).has_value());
    }
    SECTION("duplicate resource lifetimes") {
        PlanFixture fixture = buildValidPlan();
        std::vector<std::byte> duplicatedLifetimes = fixture.m_lifetimes;
        duplicatedLifetimes.resize(64u * 2u, std::byte{0});
        for (std::size_t byteIndex = 0u; byteIndex < 64u; ++byteIndex) {
            duplicatedLifetimes[64u + byteIndex] = fixture.m_lifetimes[byteIndex];
        }
        fixture.m_lifetimes = duplicatedLifetimes;
        REQUIRE_FALSE(decodePlan(fixture).has_value());
    }
}
