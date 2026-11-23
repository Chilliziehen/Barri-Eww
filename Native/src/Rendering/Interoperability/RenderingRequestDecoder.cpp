#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"

#include <algorithm>
#include <bit>
#include <cmath>
#include <limits>

namespace BarriEww::Rendering::Interoperability {
namespace {

constexpr std::uint32_t m_section_entry_byte_size = 32u;
constexpr std::uint64_t m_maximum_positive_long =
    static_cast<std::uint64_t>(std::numeric_limits<std::int64_t>::max());
constexpr std::uint32_t m_maximum_positive_int =
    static_cast<std::uint32_t>(std::numeric_limits<std::int32_t>::max());

std::uint16_t readUint16(const std::span<const std::byte>& requestBytes, std::size_t offset) {
    const std::uint16_t lowByte = static_cast<std::uint16_t>(requestBytes[offset]);
    const std::uint16_t highByte = static_cast<std::uint16_t>(requestBytes[offset + 1u]) << 8u;
    return static_cast<std::uint16_t>(lowByte | highByte);
}

std::uint32_t readUint32(const std::span<const std::byte>& requestBytes, std::size_t offset) {
    std::uint32_t value = 0u;
    for (std::size_t byteIndex = 0u; byteIndex < 4u; ++byteIndex) {
        value |= static_cast<std::uint32_t>(requestBytes[offset + byteIndex]) << (8u * byteIndex);
    }
    return value;
}

std::uint64_t readUint64(const std::span<const std::byte>& requestBytes, std::size_t offset) {
    std::uint64_t value = 0u;
    for (std::size_t byteIndex = 0u; byteIndex < 8u; ++byteIndex) {
        value |= static_cast<std::uint64_t>(requestBytes[offset + byteIndex]) << (8u * byteIndex);
    }
    return value;
}

std::uint32_t readUint32At(const std::span<const std::byte>& payload, std::size_t rowBase,
                           std::uint32_t fieldOffset) {
    return readUint32(payload, rowBase + fieldOffset);
}

std::uint64_t readUint64At(const std::span<const std::byte>& payload, std::size_t rowBase,
                           std::uint32_t fieldOffset) {
    return readUint64(payload, rowBase + fieldOffset);
}

std::int32_t readInt32At(const std::span<const std::byte>& payload, std::size_t rowBase,
                         std::uint32_t fieldOffset) {
    return std::bit_cast<std::int32_t>(readUint32At(payload, rowBase, fieldOffset));
}

float readFloatAt(const std::span<const std::byte>& payload, std::size_t rowBase,
                  std::uint32_t fieldOffset) {
    return std::bit_cast<float>(readUint32At(payload, rowBase, fieldOffset));
}

bool isZeroRange(const std::span<const std::byte>& payload, std::size_t startOffset,
                 std::size_t byteCount) {
    for (std::size_t byteIndex = 0u; byteIndex < byteCount; ++byteIndex) {
        if (payload[startOffset + byteIndex] != std::byte{0}) {
            return false;
        }
    }
    return true;
}

bool isPositiveLong(std::uint64_t value) {
    return value != 0u && value <= m_maximum_positive_long;
}

bool isNonNegativeInt(std::uint32_t value) {
    return value <= m_maximum_positive_int;
}

std::expected<std::span<const std::byte>, std::string_view> findPayload(
    const RenderingRequestView& request, std::uint32_t sectionType,
    std::uint32_t expectedStride) noexcept {
    const std::optional<RenderingSectionEntry> section = request.findSection(sectionType);
    if (!section.has_value()) {
        return std::span<const std::byte>{};
    }
    if (section->m_stride != expectedStride) {
        return std::unexpected("section stride differs from the protocol");
    }
    return request.payloadOf(section.value());
}

std::expected<Foundation::ResourceHandle, std::string_view> decodeResourceHandle(
    const std::span<const std::byte>& payload, std::size_t rowBase) noexcept {
    const std::uint64_t registryIdentifier = readUint64At(
        payload, rowBase, RenderingProtocol::m_resource_handle_registry_offset);
    const std::uint32_t slotIndex = readUint32At(
        payload, rowBase, RenderingProtocol::m_resource_handle_slot_offset);
    const std::uint32_t kindCode = readUint32At(
        payload, rowBase, RenderingProtocol::m_resource_handle_kind_offset);
    const std::uint64_t slotGeneration = readUint64At(
        payload, rowBase, RenderingProtocol::m_resource_handle_generation_offset);
    if (!isZeroRange(payload, rowBase + RenderingProtocol::m_resource_handle_reserved_offset, 8u)) {
        return std::unexpected("resource handle reserved words must be zero");
    }
    if (!isPositiveLong(registryIdentifier) || !isPositiveLong(slotGeneration)
        || !isNonNegativeInt(slotIndex)) {
        return std::unexpected("resource handle identity is outside its domain");
    }
    const std::optional<Foundation::ResourceKind> resourceKind =
        Foundation::resourceKindFromProtocolCode(kindCode);
    if (!resourceKind.has_value()) {
        return std::unexpected("unknown resource kind code");
    }
    Foundation::ResourceHandle resourceHandle;
    resourceHandle.m_registry_identifier = registryIdentifier;
    resourceHandle.m_slot_index = slotIndex;
    resourceHandle.m_slot_generation = slotGeneration;
    resourceHandle.m_resource_kind = resourceKind.value();
    return resourceHandle;
}

std::expected<Foundation::ResourceRange, std::string_view> decodeResourceRange(
    const std::span<const std::byte>& payload, std::size_t rowBase) noexcept {
    const std::uint32_t kindCode = readUint32At(
        payload, rowBase, RenderingProtocol::m_resource_range_kind_offset);
    Foundation::ResourceRange resourceRange;
    resourceRange.m_aspect_mask = readUint32At(
        payload, rowBase, RenderingProtocol::m_resource_range_aspect_mask_offset);
    resourceRange.m_base_mipmap_level = readUint32At(
        payload, rowBase, RenderingProtocol::m_resource_range_base_mip_offset);
    resourceRange.m_mipmap_level_count = readUint32At(
        payload, rowBase, RenderingProtocol::m_resource_range_mip_count_offset);
    resourceRange.m_base_array_layer = readUint32At(
        payload, rowBase, RenderingProtocol::m_resource_range_base_layer_offset);
    resourceRange.m_array_layer_count = readUint32At(
        payload, rowBase, RenderingProtocol::m_resource_range_layer_count_offset);
    resourceRange.m_byte_offset = readUint64At(
        payload, rowBase, RenderingProtocol::m_resource_range_byte_offset_offset);
    resourceRange.m_byte_length = readUint64At(
        payload, rowBase, RenderingProtocol::m_resource_range_byte_length_offset);
    const std::optional<Foundation::ResourceRangeKind> rangeKind =
        Foundation::resourceRangeKindFromProtocolCode(kindCode);
    if (!rangeKind.has_value()) {
        return std::unexpected("unknown resource range kind code");
    }
    resourceRange.m_kind = rangeKind.value();
    if (resourceRange.m_kind == Foundation::ResourceRangeKind::BUFFER_BYTES) {
        if (resourceRange.m_byte_length == 0u
            || resourceRange.m_byte_length > m_maximum_positive_long
            || resourceRange.m_byte_offset > m_maximum_positive_long
            || resourceRange.m_byte_offset
                    > m_maximum_positive_long - resourceRange.m_byte_length) {
            return std::unexpected("buffer range bytes are outside their domain");
        }
        if (!resourceRange.isBufferRange()) {
            return std::unexpected("buffer range carries image coordinates");
        }
        return resourceRange;
    }
    if (resourceRange.m_aspect_mask == 0u
        || (resourceRange.m_aspect_mask & ~Foundation::ResourceRange::m_all_image_aspect_mask)
                != 0u
        || resourceRange.m_mipmap_level_count == 0u
        || resourceRange.m_array_layer_count == 0u
        || resourceRange.m_byte_offset != 0u
        || resourceRange.m_byte_length != 0u) {
        return std::unexpected("image range box is empty or carries byte coordinates");
    }
    if (!isNonNegativeInt(resourceRange.m_base_mipmap_level)
        || !isNonNegativeInt(resourceRange.m_base_array_layer)
        || resourceRange.m_base_mipmap_level
                > m_maximum_positive_int - resourceRange.m_mipmap_level_count
        || resourceRange.m_base_array_layer
                > m_maximum_positive_int - resourceRange.m_array_layer_count) {
        return std::unexpected("image range box overflows");
    }
    return resourceRange;
}

std::optional<PlanWindow> readPlanWindow(const std::span<const std::byte>& payload,
                                         std::size_t rowBase, std::uint32_t firstOffset,
                                         std::uint32_t countOffset) {
    PlanWindow window;
    window.m_first_index = readUint32At(payload, rowBase, firstOffset);
    window.m_item_count = readUint32At(payload, rowBase, countOffset);
    if (!isNonNegativeInt(window.m_first_index) || !isNonNegativeInt(window.m_item_count)) {
        return std::nullopt;
    }
    return window;
}

bool windowFits(const PlanWindow& window, std::size_t itemCount) {
    return static_cast<std::uint64_t>(window.getEndIndex()) <= itemCount;
}

bool isValidUtf8(const std::span<const std::byte>& bytes) {
    std::size_t byteIndex = 0u;
    while (byteIndex < bytes.size()) {
        const std::uint32_t leadByte = std::to_integer<std::uint32_t>(bytes[byteIndex]);
        if (leadByte == 0u) {
            return false;
        }
        if (leadByte < 0x80u) {
            ++byteIndex;
            continue;
        }
        std::uint32_t codePoint = 0u;
        std::size_t continuationByteCount = 0u;
        if ((leadByte & 0xE0u) == 0xC0u) {
            codePoint = leadByte & 0x1Fu;
            continuationByteCount = 1u;
        } else if ((leadByte & 0xF0u) == 0xE0u) {
            codePoint = leadByte & 0x0Fu;
            continuationByteCount = 2u;
        } else if ((leadByte & 0xF8u) == 0xF0u) {
            codePoint = leadByte & 0x07u;
            continuationByteCount = 3u;
        } else {
            return false;
        }
        if (bytes.size() - byteIndex - 1u < continuationByteCount) {
            return false;
        }
        for (std::size_t offset = 1u; offset <= continuationByteCount; ++offset) {
            const std::uint32_t continuationByte =
                std::to_integer<std::uint32_t>(bytes[byteIndex + offset]);
            if ((continuationByte & 0xC0u) != 0x80u) {
                return false;
            }
            codePoint = (codePoint << 6u) | (continuationByte & 0x3Fu);
        }
        const std::uint32_t minimumCodePoint = continuationByteCount == 1u ? 0x80u
            : continuationByteCount == 2u ? 0x800u : 0x10000u;
        if (codePoint < minimumCodePoint || codePoint > 0x10FFFFu
            || (codePoint >= 0xD800u && codePoint <= 0xDFFFu)) {
            return false;
        }
        byteIndex += continuationByteCount + 1u;
    }
    return true;
}

bool hasSameName(const std::span<const std::byte>& dataBytes, const GraphOutputDeclaration& left,
                 const GraphOutputDeclaration& right) {
    if (left.m_output_name_byte_count != right.m_output_name_byte_count) {
        return false;
    }
    for (std::uint32_t byteIndex = 0u; byteIndex < left.m_output_name_byte_count; ++byteIndex) {
        if (dataBytes[left.m_output_name_offset + byteIndex]
            != dataBytes[right.m_output_name_offset + byteIndex]) {
            return false;
        }
    }
    return true;
}

} // namespace

std::expected<RenderingRequestView, std::string_view> RenderingRequestDecoder::decode(
    std::span<const std::byte> request_bytes) noexcept {
    if (request_bytes.size() < RenderingRequestView::m_header_byte_size) {
        return std::unexpected("request is smaller than the header");
    }
    if (readUint32(request_bytes, 0u) != RenderingRequestView::m_magic) {
        return std::unexpected("request magic is not BERT");
    }
    if (readUint16(request_bytes, 4u) != RenderingRequestView::m_major_version
        || readUint16(request_bytes, 6u) != RenderingRequestView::m_minor_version) {
        return std::unexpected("unsupported request version");
    }
    if (readUint32(request_bytes, 8u) != RenderingRequestView::m_header_byte_size) {
        return std::unexpected("unexpected header byte size");
    }
    const std::uint64_t total_byte_size = readUint64(request_bytes, 16u);
    if (total_byte_size < RenderingRequestView::m_header_byte_size
        || total_byte_size > request_bytes.size()) {
        return std::unexpected("total byte size is inconsistent with the buffer");
    }
    if (readUint64(request_bytes, 64u) != RenderingRequestView::m_header_byte_size) {
        return std::unexpected("directory offset must equal the header size");
    }
    if (readUint32(request_bytes, 76u) != 0u || readUint64(request_bytes, 88u) != 0u) {
        return std::unexpected("reserved header fields must be zero");
    }
    const std::uint32_t section_count = readUint32(request_bytes, 72u);
    const std::uint64_t directory_end = RenderingRequestView::m_header_byte_size
        + static_cast<std::uint64_t>(section_count) * m_section_entry_byte_size;
    if (directory_end > total_byte_size) {
        return std::unexpected("section directory leaves the envelope");
    }
    std::vector<RenderingSectionEntry> sections;
    sections.reserve(section_count);
    std::uint32_t previous_type = 0u;
    for (std::uint32_t section_index = 0u; section_index < section_count; ++section_index) {
        const std::size_t entry_offset = RenderingRequestView::m_header_byte_size
            + static_cast<std::size_t>(section_index) * m_section_entry_byte_size;
        RenderingSectionEntry section;
        section.m_type = readUint32(request_bytes, entry_offset);
        section.m_stride = readUint32(request_bytes, entry_offset + 4u);
        section.m_byte_offset = readUint64(request_bytes, entry_offset + 8u);
        section.m_element_count = readUint64(request_bytes, entry_offset + 16u);
        section.m_byte_size = readUint64(request_bytes, entry_offset + 24u);
        if (section.m_type == 0u || section.m_type <= previous_type) {
            return std::unexpected("sections must be strictly ascending and unique");
        }
        previous_type = section.m_type;
        if (section.m_stride == 0u) {
            return std::unexpected("section stride must be positive");
        }
        const std::uint64_t expected_byte_size =
            static_cast<std::uint64_t>(section.m_stride) * section.m_element_count;
        if (section.m_element_count != 0u
            && expected_byte_size / section.m_element_count != section.m_stride) {
            return std::unexpected("section byte size overflows");
        }
        if (expected_byte_size != section.m_byte_size) {
            return std::unexpected("section byte size differs from stride times count");
        }
        if (section.m_byte_size != 0u) {
            if (section.m_byte_offset < directory_end
                || section.m_byte_offset > total_byte_size
                || section.m_byte_size > total_byte_size - section.m_byte_offset) {
                return std::unexpected("section payload leaves the envelope");
            }
        }
        sections.push_back(section);
    }
    for (std::size_t first_index = 0u; first_index < sections.size(); ++first_index) {
        for (std::size_t second_index = first_index + 1u; second_index < sections.size();
             ++second_index) {
            const RenderingSectionEntry& first = sections[first_index];
            const RenderingSectionEntry& second = sections[second_index];
            const std::uint64_t first_end = first.m_byte_offset + first.m_byte_size;
            const std::uint64_t second_end = second.m_byte_offset + second.m_byte_size;
            if (first.m_byte_size != 0u && second.m_byte_size != 0u
                && first.m_byte_offset < second_end && second.m_byte_offset < first_end) {
                return std::unexpected("section payloads must not overlap");
            }
        }
    }
    return RenderingRequestView(request_bytes.first(static_cast<std::size_t>(total_byte_size)),
                                readUint32(request_bytes, 12u), readUint64(request_bytes, 24u),
                                readUint64(request_bytes, 32u), readUint64(request_bytes, 40u),
                                readUint64(request_bytes, 48u), readUint64(request_bytes, 56u),
                                readUint64(request_bytes, 80u), std::move(sections));
}

std::expected<RenderingPlanSections, std::string_view> RenderingRequestDecoder::decodeRenderingPlan(
    const RenderingRequestView& request) noexcept {
    RenderingPlanSections planSections;
    const auto identifiersPayload = findPayload(
        request, RenderingProtocol::m_section_identifiers,
        RenderingProtocol::m_identifier_stride);
    if (!identifiersPayload.has_value()) {
        return std::unexpected(identifiersPayload.error());
    }
    const auto plannedPassesPayload = findPayload(
        request, RenderingProtocol::m_section_planned_passes,
        RenderingProtocol::m_planned_pass_stride);
    if (!plannedPassesPayload.has_value()) {
        return std::unexpected(plannedPassesPayload.error());
    }
    if (!request.findSection(RenderingProtocol::m_section_planned_passes).has_value()) {
        return std::unexpected("planned passes section is required");
    }
    const auto scopesPayload = findPayload(
        request, RenderingProtocol::m_section_rendering_scopes,
        RenderingProtocol::m_rendering_scope_stride);
    if (!scopesPayload.has_value()) {
        return std::unexpected(scopesPayload.error());
    }
    const auto attachmentsPayload = findPayload(
        request, RenderingProtocol::m_section_pass_attachments,
        RenderingProtocol::m_pass_attachment_stride);
    if (!attachmentsPayload.has_value()) {
        return std::unexpected(attachmentsPayload.error());
    }
    const auto usesPayload = findPayload(
        request, RenderingProtocol::m_section_planned_resource_uses,
        RenderingProtocol::m_planned_resource_use_stride);
    if (!usesPayload.has_value()) {
        return std::unexpected(usesPayload.error());
    }
    const auto synchronizationPayload = findPayload(
        request, RenderingProtocol::m_section_synchronization_requirements,
        RenderingProtocol::m_synchronization_requirement_stride);
    if (!synchronizationPayload.has_value()) {
        return std::unexpected(synchronizationPayload.error());
    }
    const auto outputsPayload = findPayload(
        request, RenderingProtocol::m_section_graph_outputs,
        RenderingProtocol::m_graph_output_stride);
    if (!outputsPayload.has_value()) {
        return std::unexpected(outputsPayload.error());
    }
    const auto lifetimesPayload = findPayload(
        request, RenderingProtocol::m_section_resource_lifetimes,
        RenderingProtocol::m_resource_lifetime_stride);
    if (!lifetimesPayload.has_value()) {
        return std::unexpected(lifetimesPayload.error());
    }
    const auto dataBytesPayload = findPayload(
        request, RenderingProtocol::m_section_data_bytes, 1u);
    if (!dataBytesPayload.has_value()) {
        return std::unexpected(dataBytesPayload.error());
    }
    planSections.m_data_bytes = dataBytesPayload.value();

    const std::span<const std::byte> identifiers = identifiersPayload.value();
    for (std::size_t identifierOffset = 0u; identifierOffset < identifiers.size();
         identifierOffset += RenderingProtocol::m_identifier_stride) {
        const std::uint64_t identifier = readUint64(identifiers, identifierOffset);
        if (!isPositiveLong(identifier)) {
            return std::unexpected("identifier is outside the positive long domain");
        }
        planSections.m_identifiers.push_back(identifier);
    }

    const std::span<const std::byte> plannedPasses = plannedPassesPayload.value();
    for (std::size_t rowBase = 0u; rowBase < plannedPasses.size();
         rowBase += RenderingProtocol::m_planned_pass_stride) {
        if (!isZeroRange(plannedPasses,
                         rowBase + RenderingProtocol::m_planned_pass_reserved_offset, 8u)) {
            return std::unexpected("planned pass reserved words must be zero");
        }
        PlannedPassDescription description;
        description.m_pass_identifier = readUint64At(
            plannedPasses, rowBase, RenderingProtocol::m_planned_pass_identifier_offset);
        description.m_stable_order_index = readUint32At(
            plannedPasses, rowBase, RenderingProtocol::m_planned_pass_stable_order_index_offset);
        const std::uint32_t domainCode = readUint32At(
            plannedPasses, rowBase, RenderingProtocol::m_planned_pass_domain_offset);
        description.m_flags = readUint32At(
            plannedPasses, rowBase, RenderingProtocol::m_planned_pass_flags_offset);
        description.m_execution_order_index = readUint32At(
            plannedPasses, rowBase,
            RenderingProtocol::m_planned_pass_execution_order_index_offset);
        const std::optional<Graph::PassExecutionDomain> executionDomain =
            Graph::passExecutionDomainFromProtocolCode(domainCode);
        if (!executionDomain.has_value()) {
            return std::unexpected("unknown pass execution domain code");
        }
        description.m_execution_domain = executionDomain.value();
        const std::optional<PlanWindow> scopeWindow = readPlanWindow(plannedPasses, rowBase,
                RenderingProtocol::m_planned_pass_first_scope_offset,
                RenderingProtocol::m_planned_pass_scope_count_offset);
        const std::optional<PlanWindow> useWindow = readPlanWindow(plannedPasses, rowBase,
                RenderingProtocol::m_planned_pass_first_use_offset,
                RenderingProtocol::m_planned_pass_use_count_offset);
        const std::optional<PlanWindow> predecessorWindow = readPlanWindow(plannedPasses, rowBase,
                RenderingProtocol::m_planned_pass_first_predecessor_offset,
                RenderingProtocol::m_planned_pass_predecessor_count_offset);
        const std::optional<PlanWindow> synchronizationWindow = readPlanWindow(plannedPasses,
                rowBase, RenderingProtocol::m_planned_pass_first_synchronization_offset,
                RenderingProtocol::m_planned_pass_synchronization_count_offset);
        if (!scopeWindow.has_value() || !useWindow.has_value()
            || !predecessorWindow.has_value() || !synchronizationWindow.has_value()) {
            return std::unexpected("planned pass window leaves the int domain");
        }
        description.m_scope_window = scopeWindow.value();
        description.m_use_window = useWindow.value();
        description.m_predecessor_window = predecessorWindow.value();
        description.m_synchronization_window = synchronizationWindow.value();
        if (!isPositiveLong(description.m_pass_identifier)
            || !isNonNegativeInt(description.m_stable_order_index)
            || !isNonNegativeInt(description.m_execution_order_index)
            || !description.isValid()) {
            return std::unexpected("planned pass carries an invalid identity or flag");
        }
        planSections.m_planned_passes.push_back(description);
    }

    const std::span<const std::byte> scopes = scopesPayload.value();
    for (std::size_t rowBase = 0u; rowBase < scopes.size();
         rowBase += RenderingProtocol::m_rendering_scope_stride) {
        if (readUint32At(scopes, rowBase, RenderingProtocol::m_rendering_scope_flags_offset)
                    != 0u
            || readUint32At(scopes, rowBase, RenderingProtocol::m_rendering_scope_reserved_offset)
                    != 0u) {
            return std::unexpected("rendering scope flags and reserved words must be zero");
        }
        RenderingScopeDescription scope;
        scope.m_pass_identifier = readUint64At(
            scopes, rowBase, RenderingProtocol::m_rendering_scope_pass_identifier_offset);
        scope.m_scope_identifier = readUint64At(
            scopes, rowBase, RenderingProtocol::m_rendering_scope_identifier_offset);
        scope.m_area_x = readInt32At(
            scopes, rowBase, RenderingProtocol::m_rendering_scope_area_x_offset);
        scope.m_area_y = readInt32At(
            scopes, rowBase, RenderingProtocol::m_rendering_scope_area_y_offset);
        scope.m_area_width = readUint32At(
            scopes, rowBase, RenderingProtocol::m_rendering_scope_area_width_offset);
        scope.m_area_height = readUint32At(
            scopes, rowBase, RenderingProtocol::m_rendering_scope_area_height_offset);
        const std::optional<PlanWindow> attachmentWindow = readPlanWindow(scopes, rowBase,
                RenderingProtocol::m_rendering_scope_first_attachment_offset,
                RenderingProtocol::m_rendering_scope_attachment_count_offset);
        if (!attachmentWindow.has_value()) {
            return std::unexpected("rendering scope window leaves the int domain");
        }
        scope.m_attachment_window = attachmentWindow.value();
        if (!isPositiveLong(scope.m_pass_identifier)
            || !isPositiveLong(scope.m_scope_identifier)
            || !isNonNegativeInt(scope.m_area_width)
            || !isNonNegativeInt(scope.m_area_height)
            || !scope.isValid()) {
            return std::unexpected("rendering scope carries an invalid area or identity");
        }
        planSections.m_rendering_scopes.push_back(scope);
    }

    const std::span<const std::byte> attachments = attachmentsPayload.value();
    for (std::size_t rowBase = 0u; rowBase < attachments.size();
         rowBase += RenderingProtocol::m_pass_attachment_stride) {
        PassAttachmentDescription attachment;
        attachment.m_pass_identifier = readUint64At(
            attachments, rowBase,
            RenderingProtocol::m_pass_attachment_pass_identifier_offset);
        attachment.m_scope_identifier = readUint64At(
            attachments, rowBase,
            RenderingProtocol::m_pass_attachment_scope_identifier_offset);
        attachment.m_attachment_slot = readInt32At(
            attachments, rowBase, RenderingProtocol::m_pass_attachment_slot_offset);
        const std::uint32_t loadCode = readUint32At(
            attachments, rowBase, RenderingProtocol::m_pass_attachment_load_policy_offset);
        const std::uint32_t storeCode = readUint32At(
            attachments, rowBase, RenderingProtocol::m_pass_attachment_store_policy_offset);
        const std::uint32_t coverageCode = readUint32At(
            attachments, rowBase, RenderingProtocol::m_pass_attachment_write_coverage_offset);
        const std::uint32_t flags = readUint32At(
            attachments, rowBase, RenderingProtocol::m_pass_attachment_flags_offset);
        const std::optional<Graph::AttachmentLoadPolicy> loadPolicy =
            Graph::attachmentLoadPolicyFromProtocolCode(loadCode);
        const std::optional<Graph::ResourceStorePolicy> storePolicy =
            Graph::resourceStorePolicyFromProtocolCode(storeCode);
        const std::optional<Graph::WriteCoverage> writeCoverage =
            Graph::writeCoverageFromProtocolCode(coverageCode);
        if (!loadPolicy.has_value() || !storePolicy.has_value()
            || !writeCoverage.has_value()) {
            return std::unexpected("pass attachment uses an unknown policy code");
        }
        attachment.m_load_policy = loadPolicy.value();
        attachment.m_store_policy = storePolicy.value();
        attachment.m_write_coverage = writeCoverage.value();
        if ((flags & ~Graph::m_attachment_flag_read_only) != 0u) {
            return std::unexpected("pass attachment carries unknown flag bits");
        }
        attachment.m_is_read_only = (flags & Graph::m_attachment_flag_read_only) != 0u;
        const auto resourceHandle = decodeResourceHandle(
            attachments, rowBase + RenderingProtocol::m_pass_attachment_handle_offset);
        if (!resourceHandle.has_value()) {
            return std::unexpected(resourceHandle.error());
        }
        attachment.m_resource_handle = resourceHandle.value();
        const auto resourceRange = decodeResourceRange(
            attachments, rowBase + RenderingProtocol::m_pass_attachment_range_offset);
        if (!resourceRange.has_value()) {
            return std::unexpected(resourceRange.error());
        }
        attachment.m_resource_range = resourceRange.value();
        for (std::uint32_t valueIndex = 0u; valueIndex < 4u; ++valueIndex) {
            const float clearValue = readFloatAt(attachments, rowBase,
                    RenderingProtocol::m_pass_attachment_clear_values_offset + 4u * valueIndex);
            if (!std::isfinite(clearValue)) {
                return std::unexpected("pass attachment clear value is not finite");
            }
            attachment.m_clear_values[valueIndex] = clearValue;
        }
        attachment.m_clear_stencil = readUint32At(
            attachments, rowBase, RenderingProtocol::m_pass_attachment_clear_stencil_offset);
        if (attachment.m_attachment_slot < -2
            || !isPositiveLong(attachment.m_pass_identifier)
            || !isPositiveLong(attachment.m_scope_identifier)) {
            return std::unexpected("pass attachment carries an invalid slot or identity");
        }
        if (attachment.isDepthStencilSlot()) {
            const float depthClearValue = attachment.m_clear_values[0];
            if (attachment.m_load_policy == Graph::AttachmentLoadPolicy::CLEAR
                && (depthClearValue < 0.0f || depthClearValue > 1.0f)) {
                return std::unexpected("depth clear value leaves the unit interval");
            }
        }
        if (!attachment.isValid()) {
            return std::unexpected("read-only attachment contradicts its load/store contract");
        }
        planSections.m_pass_attachments.push_back(attachment);
    }

    const std::span<const std::byte> uses = usesPayload.value();
    for (std::size_t rowBase = 0u; rowBase < uses.size();
         rowBase += RenderingProtocol::m_planned_resource_use_stride) {
        if (!isZeroRange(uses, rowBase + RenderingProtocol::m_planned_use_reserved_offset, 16u)) {
            return std::unexpected("planned resource use reserved words must be zero");
        }
        PlannedResourceUse use;
        use.m_pass_identifier = readUint64At(
            uses, rowBase, RenderingProtocol::m_planned_use_pass_identifier_offset);
        const std::uint32_t accessModeCode = readUint32At(
            uses, rowBase, RenderingProtocol::m_planned_use_access_mode_offset);
        const std::uint32_t initializationCode = readUint32At(
            uses, rowBase, RenderingProtocol::m_planned_use_initialization_action_offset);
        const std::uint32_t coverageCode = readUint32At(
            uses, rowBase, RenderingProtocol::m_planned_use_write_coverage_offset);
        const std::uint32_t storeCode = readUint32At(
            uses, rowBase, RenderingProtocol::m_planned_use_store_policy_offset);
        if (accessModeCode > 0xFFu) {
            return std::unexpected("planned resource use access mode is outside its domain");
        }
        const std::optional<Foundation::AccessMode> accessMode =
            Foundation::accessModeFromProtocolCode(static_cast<std::uint8_t>(accessModeCode));
        const std::optional<Graph::InitializationAction> initializationAction =
            Graph::initializationActionFromProtocolCode(initializationCode);
        const std::optional<Graph::WriteCoverage> writeCoverage =
            Graph::writeCoverageFromProtocolCode(coverageCode);
        const std::optional<Graph::ResourceStorePolicy> storePolicy =
            Graph::resourceStorePolicyFromProtocolCode(storeCode);
        if (!accessMode.has_value() || !initializationAction.has_value()
            || !writeCoverage.has_value() || !storePolicy.has_value()) {
            return std::unexpected("planned resource use uses an unknown code");
        }
        use.m_access_mode = accessMode.value();
        use.m_initialization_action = initializationAction.value();
        use.m_write_coverage = writeCoverage.value();
        use.m_store_policy = storePolicy.value();
        use.m_read_usage_mask = readUint64At(
            uses, rowBase, RenderingProtocol::m_planned_use_read_usage_mask_offset);
        use.m_write_usage_mask = readUint64At(
            uses, rowBase, RenderingProtocol::m_planned_use_write_usage_mask_offset);
        const auto resourceHandle = decodeResourceHandle(
            uses, rowBase + RenderingProtocol::m_planned_use_handle_offset);
        if (!resourceHandle.has_value()) {
            return std::unexpected(resourceHandle.error());
        }
        use.m_resource_handle = resourceHandle.value();
        const auto resourceRange = decodeResourceRange(
            uses, rowBase + RenderingProtocol::m_planned_use_range_offset);
        if (!resourceRange.has_value()) {
            return std::unexpected(resourceRange.error());
        }
        use.m_resource_range = resourceRange.value();
        if (!isPositiveLong(use.m_pass_identifier) || !use.isValid()) {
            return std::unexpected("planned resource use carries an invalid identity or mask");
        }
        planSections.m_planned_resource_uses.push_back(use);
    }

    const std::span<const std::byte> synchronizationRows = synchronizationPayload.value();
    for (std::size_t rowBase = 0u; rowBase < synchronizationRows.size();
         rowBase += RenderingProtocol::m_synchronization_requirement_stride) {
        if (!isZeroRange(synchronizationRows,
                         rowBase + RenderingProtocol::m_synchronization_reserved_offset, 20u)) {
            return std::unexpected("synchronization reserved words must be zero");
        }
        SynchronizationRequirement requirement;
        requirement.m_source_pass_identifier = readUint64At(synchronizationRows, rowBase,
                RenderingProtocol::m_synchronization_source_pass_offset);
        requirement.m_destination_pass_identifier = readUint64At(synchronizationRows, rowBase,
                RenderingProtocol::m_synchronization_destination_pass_offset);
        requirement.m_source_usage_mask = readUint64At(synchronizationRows, rowBase,
                RenderingProtocol::m_synchronization_source_usage_mask_offset);
        requirement.m_destination_usage_mask = readUint64At(synchronizationRows, rowBase,
                RenderingProtocol::m_synchronization_destination_usage_mask_offset);
        requirement.m_hazard_mask = readUint32At(synchronizationRows, rowBase,
                RenderingProtocol::m_synchronization_hazard_mask_offset);
        const auto resourceHandle = decodeResourceHandle(
            synchronizationRows, rowBase + RenderingProtocol::m_synchronization_handle_offset);
        if (!resourceHandle.has_value()) {
            return std::unexpected(resourceHandle.error());
        }
        requirement.m_resource_handle = resourceHandle.value();
        const auto resourceRange = decodeResourceRange(
            synchronizationRows, rowBase + RenderingProtocol::m_synchronization_range_offset);
        if (!resourceRange.has_value()) {
            return std::unexpected(resourceRange.error());
        }
        requirement.m_resource_range = resourceRange.value();
        if ((requirement.m_source_pass_identifier != 0u
                && !isPositiveLong(requirement.m_source_pass_identifier))
            || (requirement.m_destination_pass_identifier != 0u
                && !isPositiveLong(requirement.m_destination_pass_identifier))
            || !requirement.isValid()) {
            return std::unexpected("synchronization requirement is not a valid edge");
        }
        planSections.m_synchronization_requirements.push_back(requirement);
    }

    const std::span<const std::byte> outputs = outputsPayload.value();
    for (std::size_t rowBase = 0u; rowBase < outputs.size();
         rowBase += RenderingProtocol::m_graph_output_stride) {
        if (readUint32At(outputs, rowBase, RenderingProtocol::m_graph_output_reserved_offset)
                != 0u) {
            return std::unexpected("graph output reserved words must be zero");
        }
        GraphOutputDeclaration output;
        output.m_output_name_offset = readUint64At(
            outputs, rowBase, RenderingProtocol::m_graph_output_name_offset);
        output.m_output_name_byte_count = readUint32At(
            outputs, rowBase, RenderingProtocol::m_graph_output_name_byte_count_offset);
        const std::uint32_t kindCode = readUint32At(
            outputs, rowBase, RenderingProtocol::m_graph_output_kind_offset);
        output.m_required_final_usage = readUint32At(
            outputs, rowBase, RenderingProtocol::m_graph_output_final_usage_offset);
        const std::optional<Graph::GraphOutputKind> outputKind =
            Graph::graphOutputKindFromProtocolCode(kindCode);
        if (!outputKind.has_value()) {
            return std::unexpected("unknown graph output kind code");
        }
        output.m_output_kind = outputKind.value();
        const auto resourceHandle = decodeResourceHandle(
            outputs, rowBase + RenderingProtocol::m_graph_output_handle_offset);
        if (!resourceHandle.has_value()) {
            return std::unexpected(resourceHandle.error());
        }
        output.m_resource_handle = resourceHandle.value();
        const auto resourceRange = decodeResourceRange(
            outputs, rowBase + RenderingProtocol::m_graph_output_range_offset);
        if (!resourceRange.has_value()) {
            return std::unexpected(resourceRange.error());
        }
        output.m_resource_range = resourceRange.value();
        if (output.m_output_name_offset > m_maximum_positive_long || !output.isValid()) {
            return std::unexpected("graph output name or final usage is outside its domain");
        }
        planSections.m_graph_outputs.push_back(output);
    }

    const std::span<const std::byte> lifetimes = lifetimesPayload.value();
    for (std::size_t rowBase = 0u; rowBase < lifetimes.size();
         rowBase += RenderingProtocol::m_resource_lifetime_stride) {
        if (!isZeroRange(lifetimes,
                         rowBase + RenderingProtocol::m_resource_lifetime_reserved_offset,
                         12u)) {
            return std::unexpected("resource lifetime reserved words must be zero");
        }
        ResourceLifetime lifetime;
        lifetime.m_first_execution_order_index = readInt32At(lifetimes, rowBase,
                RenderingProtocol::m_resource_lifetime_first_index_offset);
        lifetime.m_last_execution_order_index = readInt32At(lifetimes, rowBase,
                RenderingProtocol::m_resource_lifetime_last_index_offset);
        lifetime.m_required_usage_mask = readUint64At(lifetimes, rowBase,
                RenderingProtocol::m_resource_lifetime_required_usage_mask_offset);
        lifetime.m_flags = readUint32At(
            lifetimes, rowBase, RenderingProtocol::m_resource_lifetime_flags_offset);
        const auto resourceHandle = decodeResourceHandle(
            lifetimes, rowBase + RenderingProtocol::m_resource_lifetime_handle_offset);
        if (!resourceHandle.has_value()) {
            return std::unexpected(resourceHandle.error());
        }
        lifetime.m_resource_handle = resourceHandle.value();
        if (!lifetime.isValid()) {
            return std::unexpected("resource lifetime interval or flags are invalid");
        }
        planSections.m_resource_lifetimes.push_back(lifetime);
    }

    // Cross-table validation: windows, ownership of rows and duplicate identities.
    for (std::size_t passIndex = 0u; passIndex < planSections.m_planned_passes.size(); ++passIndex) {
        const PlannedPassDescription& pass = planSections.m_planned_passes[passIndex];
        if (!windowFits(pass.m_scope_window, planSections.m_rendering_scopes.size())
            || !windowFits(pass.m_use_window, planSections.m_planned_resource_uses.size())
            || !windowFits(pass.m_predecessor_window, planSections.m_identifiers.size())
            || !windowFits(pass.m_synchronization_window,
                    planSections.m_synchronization_requirements.size())) {
            return std::unexpected("planned pass window leaves its section");
        }
        for (std::size_t otherIndex = 0u; otherIndex < passIndex; ++otherIndex) {
            if (planSections.m_planned_passes[otherIndex].m_pass_identifier
                    == pass.m_pass_identifier) {
                return std::unexpected("planned pass identities must be unique");
            }
        }
        for (std::uint32_t scopeOffset = 0u; scopeOffset < pass.m_scope_window.m_item_count;
             ++scopeOffset) {
            const RenderingScopeDescription& scope = planSections.m_rendering_scopes[
                pass.m_scope_window.m_first_index + scopeOffset];
            if (scope.m_pass_identifier != pass.m_pass_identifier) {
                return std::unexpected("rendering scope must belong to its planned pass");
            }
            if (!windowFits(scope.m_attachment_window,
                    planSections.m_pass_attachments.size())) {
                return std::unexpected("scope attachment window leaves the section");
            }
            if (scope.m_attachment_window.m_item_count == 0u) {
                return std::unexpected("rendering scope needs at least one attachment");
            }
            for (std::uint32_t otherOffset = 0u; otherOffset < scopeOffset; ++otherOffset) {
                const RenderingScopeDescription& otherScope =
                    planSections.m_rendering_scopes[pass.m_scope_window.m_first_index
                        + otherOffset];
                if (otherScope.m_scope_identifier == scope.m_scope_identifier) {
                    return std::unexpected("scope identities must be unique inside a pass");
                }
            }
            std::vector<std::int32_t> colorSlots;
            std::uint32_t depthStencilSlotCount = 0u;
            for (std::uint32_t attachmentOffset = 0u;
                 attachmentOffset < scope.m_attachment_window.m_item_count;
                 ++attachmentOffset) {
                const PassAttachmentDescription& attachment =
                    planSections.m_pass_attachments[scope.m_attachment_window.m_first_index
                        + attachmentOffset];
                if (attachment.m_pass_identifier != pass.m_pass_identifier
                    || attachment.m_scope_identifier != scope.m_scope_identifier) {
                    return std::unexpected("pass attachment must belong to its scope");
                }
                if (attachment.isDepthStencilSlot()) {
                    ++depthStencilSlotCount;
                } else {
                    colorSlots.push_back(attachment.m_attachment_slot);
                }
            }
            if (depthStencilSlotCount > 1u) {
                return std::unexpected("a scope carries at most one depth/stencil attachment");
            }
            std::sort(colorSlots.begin(), colorSlots.end());
            for (std::size_t slotIndex = 0u; slotIndex < colorSlots.size(); ++slotIndex) {
                if (colorSlots[slotIndex] != static_cast<std::int32_t>(slotIndex)) {
                    return std::unexpected(
                        "color attachment slots must be contiguous from zero");
                }
            }
        }
        for (std::uint32_t useOffset = 0u; useOffset < pass.m_use_window.m_item_count;
             ++useOffset) {
            const PlannedResourceUse& use = planSections.m_planned_resource_uses[
                pass.m_use_window.m_first_index + useOffset];
            if (use.m_pass_identifier != pass.m_pass_identifier) {
                return std::unexpected("planned resource use must belong to its pass");
            }
        }
        for (std::uint32_t requirementOffset = 0u;
             requirementOffset < pass.m_synchronization_window.m_item_count;
             ++requirementOffset) {
            const SynchronizationRequirement& requirement =
                planSections.m_synchronization_requirements[
                    pass.m_synchronization_window.m_first_index + requirementOffset];
            if (requirement.m_source_pass_identifier != pass.m_pass_identifier
                && requirement.m_destination_pass_identifier != pass.m_pass_identifier) {
                return std::unexpected(
                    "synchronization requirement must touch its planned pass");
            }
        }
        for (std::uint32_t predecessorOffset = 0u;
             predecessorOffset < pass.m_predecessor_window.m_item_count;
             ++predecessorOffset) {
            const std::uint64_t predecessorIdentifier = planSections.m_identifiers[
                pass.m_predecessor_window.m_first_index + predecessorOffset];
            if (predecessorIdentifier == pass.m_pass_identifier) {
                return std::unexpected("a pass cannot depend on itself");
            }
            bool isLivePass = false;
            for (const PlannedPassDescription& candidate : planSections.m_planned_passes) {
                if (candidate.m_pass_identifier == predecessorIdentifier) {
                    isLivePass = true;
                    break;
                }
            }
            if (!isLivePass) {
                return std::unexpected("predecessor identifier is not a live pass");
            }
        }
    }

    for (std::size_t outputIndex = 0u; outputIndex < planSections.m_graph_outputs.size();
         ++outputIndex) {
        const GraphOutputDeclaration& output = planSections.m_graph_outputs[outputIndex];
        if (output.m_output_name_offset > planSections.m_data_bytes.size()
            || output.m_output_name_byte_count
                    > planSections.m_data_bytes.size() - output.m_output_name_offset) {
            return std::unexpected("graph output name leaves the data section");
        }
        const std::span<const std::byte> outputName = planSections.m_data_bytes.subspan(
            static_cast<std::size_t>(output.m_output_name_offset),
            output.m_output_name_byte_count);
        if (!isValidUtf8(outputName)) {
            return std::unexpected("graph output name is not valid UTF-8");
        }
        for (std::size_t earlierIndex = 0u; earlierIndex < outputIndex; ++earlierIndex) {
            if (hasSameName(planSections.m_data_bytes, output,
                    planSections.m_graph_outputs[earlierIndex])) {
                return std::unexpected("graph output names must be unique");
            }
        }
    }

    for (std::size_t lifetimeIndex = 0u;
         lifetimeIndex < planSections.m_resource_lifetimes.size(); ++lifetimeIndex) {
        for (std::size_t earlierIndex = 0u; earlierIndex < lifetimeIndex; ++earlierIndex) {
            if (planSections.m_resource_lifetimes[earlierIndex].m_resource_handle
                == planSections.m_resource_lifetimes[lifetimeIndex].m_resource_handle) {
                return std::unexpected("resource lifetimes must name distinct resources");
            }
        }
    }

    return planSections;
}


std::expected<RenderingResourceSections, std::string_view> RenderingRequestDecoder::
    decodeResourceSections(const RenderingRequestView& request) noexcept {
    RenderingResourceSections resourceSections;
    const auto requestsPayload = findPayload(
        request, RenderingProtocol::m_section_resource_requests,
        RenderingProtocol::m_resource_request_stride);
    if (!requestsPayload.has_value()) {
        return std::unexpected(requestsPayload.error());
    }
    const auto imageDescriptionsPayload = findPayload(
        request, RenderingProtocol::m_section_image_descriptions,
        RenderingProtocol::m_image_description_stride);
    if (!imageDescriptionsPayload.has_value()) {
        return std::unexpected(imageDescriptionsPayload.error());
    }
    const auto bufferDescriptionsPayload = findPayload(
        request, RenderingProtocol::m_section_buffer_descriptions,
        RenderingProtocol::m_buffer_description_stride);
    if (!bufferDescriptionsPayload.has_value()) {
        return std::unexpected(bufferDescriptionsPayload.error());
    }
    const auto rangesPayload = findPayload(
        request, RenderingProtocol::m_section_resource_ranges,
        RenderingProtocol::m_resource_range_stride);
    if (!rangesPayload.has_value()) {
        return std::unexpected(rangesPayload.error());
    }
    const auto tokensPayload = findPayload(
        request, RenderingProtocol::m_section_completion_tokens,
        RenderingProtocol::m_completion_token_stride);
    if (!tokensPayload.has_value()) {
        return std::unexpected(tokensPayload.error());
    }
    const auto uploadsPayload = findPayload(
        request, RenderingProtocol::m_section_resource_uploads,
        RenderingProtocol::m_resource_upload_stride);
    if (!uploadsPayload.has_value()) {
        return std::unexpected(uploadsPayload.error());
    }
    const auto dataBytesPayload = findPayload(
        request, RenderingProtocol::m_section_data_bytes, 1u);
    if (!dataBytesPayload.has_value()) {
        return std::unexpected(dataBytesPayload.error());
    }
    resourceSections.m_data_bytes = dataBytesPayload.value();

    const std::span<const std::byte> requests = requestsPayload.value();
    for (std::size_t rowBase = 0u; rowBase < requests.size();
         rowBase += RenderingProtocol::m_resource_request_stride) {
        if (!isZeroRange(
                requests, rowBase + RenderingProtocol::m_resource_request_reserved_offset, 8u)) {
            return std::unexpected("resource request reserved words must be zero");
        }
        ResourceRequestDescription description;
        description.m_description_revision = readUint64At(requests, rowBase,
            RenderingProtocol::m_resource_request_description_revision_offset);
        description.m_content_version = readUint64At(requests, rowBase,
            RenderingProtocol::m_resource_request_content_version_offset);
        description.m_description_kind = readUint32At(requests, rowBase,
            RenderingProtocol::m_resource_request_description_kind_offset);
        description.m_description_index = readUint64At(requests, rowBase,
            RenderingProtocol::m_resource_request_description_index_offset);
        description.m_external_registration_token = readUint64At(requests, rowBase,
            RenderingProtocol::m_resource_request_external_token_offset);
        const std::uint32_t ownershipCode = readUint32At(requests, rowBase,
            RenderingProtocol::m_resource_request_ownership_offset);
        const std::optional<Resources::ResourceOwnership> ownership =
            Resources::resourceOwnershipFromProtocolCode(ownershipCode);
        if (!ownership.has_value()) {
            return std::unexpected("unknown resource ownership code");
        }
        description.m_ownership = ownership.value();
        const auto resourceHandle = decodeResourceHandle(
            requests, rowBase + RenderingProtocol::m_resource_request_handle_offset);
        if (!resourceHandle.has_value()) {
            return std::unexpected(resourceHandle.error());
        }
        description.m_resource_handle = resourceHandle.value();
        const std::optional<PlanWindow> rangeWindow = readPlanWindow(requests, rowBase,
            RenderingProtocol::m_resource_request_first_range_offset,
            RenderingProtocol::m_resource_request_range_count_offset);
        const std::optional<PlanWindow> completionWindow = readPlanWindow(requests, rowBase,
            RenderingProtocol::m_resource_request_first_completion_offset,
            RenderingProtocol::m_resource_request_completion_count_offset);
        if (!rangeWindow.has_value() || !completionWindow.has_value()) {
            return std::unexpected("resource request window leaves the int domain");
        }
        description.m_initial_range_window = rangeWindow.value();
        description.m_producer_completion_window = completionWindow.value();
        if (description.m_description_revision > m_maximum_positive_long
            || description.m_content_version > m_maximum_positive_long
            || description.m_description_index > m_maximum_positive_long
            || description.m_external_registration_token > m_maximum_positive_long
            || !description.isValid()) {
            return std::unexpected("resource request carries an invalid identity or version");
        }
        resourceSections.m_requests.push_back(description);
    }

    const std::span<const std::byte> imageDescriptions = imageDescriptionsPayload.value();
    for (std::size_t rowBase = 0u; rowBase < imageDescriptions.size();
         rowBase += RenderingProtocol::m_image_description_stride) {
        if (!isZeroRange(imageDescriptions,
                rowBase + RenderingProtocol::m_image_description_reserved_offset, 24u)) {
            return std::unexpected("image description reserved words must be zero");
        }
        ImageDescription description;
        description.m_format = readUint32At(imageDescriptions, rowBase,
            RenderingProtocol::m_image_description_format_offset);
        description.m_width = readUint32At(imageDescriptions, rowBase,
            RenderingProtocol::m_image_description_width_offset);
        description.m_height = readUint32At(imageDescriptions, rowBase,
            RenderingProtocol::m_image_description_height_offset);
        description.m_depth = readUint32At(imageDescriptions, rowBase,
            RenderingProtocol::m_image_description_depth_offset);
        description.m_mipmap_level_count = readUint32At(imageDescriptions, rowBase,
            RenderingProtocol::m_image_description_mip_count_offset);
        description.m_layer_count = readUint32At(imageDescriptions, rowBase,
            RenderingProtocol::m_image_description_layer_count_offset);
        description.m_sample_count = readUint32At(imageDescriptions, rowBase,
            RenderingProtocol::m_image_description_sample_count_offset);
        description.m_usage_mask = readUint64At(imageDescriptions, rowBase,
            RenderingProtocol::m_image_description_usage_mask_offset);
        const std::uint32_t dimensionCode = readUint32At(imageDescriptions, rowBase,
            RenderingProtocol::m_image_description_dimension_offset);
        const std::optional<Resources::ImageDimension> dimension =
            Resources::imageDimensionFromProtocolCode(dimensionCode);
        if (!dimension.has_value()) {
            return std::unexpected("unknown image dimension code");
        }
        description.m_dimension = dimension.value();
        if (!isNonNegativeInt(description.m_width) || !isNonNegativeInt(description.m_height)
            || !isNonNegativeInt(description.m_depth)
            || !isNonNegativeInt(description.m_mipmap_level_count)
            || !isNonNegativeInt(description.m_layer_count) || !description.isValid()) {
            return std::unexpected("image description carries an invalid extent or usage");
        }
        resourceSections.m_image_descriptions.push_back(description);
    }

    const std::span<const std::byte> bufferDescriptions = bufferDescriptionsPayload.value();
    for (std::size_t rowBase = 0u; rowBase < bufferDescriptions.size();
         rowBase += RenderingProtocol::m_buffer_description_stride) {
        if (readUint32At(bufferDescriptions, rowBase,
                RenderingProtocol::m_buffer_description_reserved_offset) != 0u) {
            return std::unexpected("buffer description reserved words must be zero");
        }
        BufferDescription description;
        description.m_byte_size = readUint64At(bufferDescriptions, rowBase,
            RenderingProtocol::m_buffer_description_byte_size_offset);
        description.m_alignment = readUint64At(bufferDescriptions, rowBase,
            RenderingProtocol::m_buffer_description_alignment_offset);
        description.m_usage_mask = readUint64At(bufferDescriptions, rowBase,
            RenderingProtocol::m_buffer_description_usage_mask_offset);
        const std::uint32_t memoryKindCode = readUint32At(bufferDescriptions, rowBase,
            RenderingProtocol::m_buffer_description_memory_kind_offset);
        if (!isAssignedCommandStreamBufferMemoryKind(memoryKindCode)) {
            return std::unexpected("unknown buffer memory kind code");
        }
        description.m_memory_kind =
            static_cast<CommandStreamBufferMemoryKind>(memoryKindCode);
        if (description.m_byte_size > m_maximum_positive_long
            || !description.isValid()) {
            return std::unexpected("buffer description carries an invalid size or usage");
        }
        resourceSections.m_buffer_descriptions.push_back(description);
    }

    const std::span<const std::byte> ranges = rangesPayload.value();
    for (std::size_t rowBase = 0u; rowBase < ranges.size();
         rowBase += RenderingProtocol::m_resource_range_stride) {
        const auto resourceRange = decodeResourceRange(ranges, rowBase);
        if (!resourceRange.has_value()) {
            return std::unexpected(resourceRange.error());
        }
        resourceSections.m_ranges.push_back(resourceRange.value());
    }

    const std::span<const std::byte> tokens = tokensPayload.value();
    for (std::size_t rowBase = 0u; rowBase < tokens.size();
         rowBase += RenderingProtocol::m_completion_token_stride) {
        if (readUint32At(tokens, rowBase,
                RenderingProtocol::m_completion_token_reserved_offset) != 0u) {
            return std::unexpected("completion token reserved words must be zero");
        }
        Foundation::CompletionToken completionToken;
        completionToken.m_device_generation = readUint64At(tokens, rowBase,
            RenderingProtocol::m_completion_token_device_generation_offset);
        completionToken.m_queue_identifier = readUint32At(tokens, rowBase,
            RenderingProtocol::m_completion_token_queue_identifier_offset);
        completionToken.m_submission_sequence = readUint64At(tokens, rowBase,
            RenderingProtocol::m_completion_token_submission_sequence_offset);
        if (!isPositiveLong(completionToken.m_device_generation)
            || !isPositiveLong(completionToken.m_submission_sequence)
            || !isNonNegativeInt(completionToken.m_queue_identifier)) {
            return std::unexpected("completion token is outside its domain");
        }
        resourceSections.m_completion_tokens.push_back(completionToken);
    }

    const std::span<const std::byte> uploads = uploadsPayload.value();
    for (std::size_t rowBase = 0u; rowBase < uploads.size();
         rowBase += RenderingProtocol::m_resource_upload_stride) {
        if (readUint32At(uploads, rowBase,
                RenderingProtocol::m_resource_upload_reserved_offset) != 0u) {
            return std::unexpected("resource upload reserved words must be zero");
        }
        ResourceUpload upload;
        upload.m_blob_relative_offset = readUint64At(uploads, rowBase,
            RenderingProtocol::m_resource_upload_blob_offset_offset);
        upload.m_byte_count = readUint64At(uploads, rowBase,
            RenderingProtocol::m_resource_upload_byte_count_offset);
        upload.m_row_pitch_bytes = readUint64At(uploads, rowBase,
            RenderingProtocol::m_resource_upload_row_pitch_offset);
        upload.m_image_pitch_bytes = readUint64At(uploads, rowBase,
            RenderingProtocol::m_resource_upload_image_pitch_offset);
        upload.m_declared_pass_identifier = readUint64At(uploads, rowBase,
            RenderingProtocol::m_resource_upload_declared_pass_offset);
        upload.m_upload_identifier = readUint64At(uploads, rowBase,
            RenderingProtocol::m_resource_upload_identifier_offset);
        const std::uint32_t uploadKindCode = readUint32At(uploads, rowBase,
            RenderingProtocol::m_resource_upload_kind_offset);
        const std::optional<Resources::ResourceUploadKind> uploadKind =
            Resources::resourceUploadKindFromProtocolCode(uploadKindCode);
        if (!uploadKind.has_value()) {
            return std::unexpected("unknown resource upload kind code");
        }
        upload.m_upload_kind = uploadKind.value();
        const auto targetHandle = decodeResourceHandle(
            uploads, rowBase + RenderingProtocol::m_resource_upload_target_handle_offset);
        if (!targetHandle.has_value()) {
            return std::unexpected(targetHandle.error());
        }
        upload.m_target_handle = targetHandle.value();
        const auto targetRange = decodeResourceRange(
            uploads, rowBase + RenderingProtocol::m_resource_upload_target_range_offset);
        if (!targetRange.has_value()) {
            return std::unexpected(targetRange.error());
        }
        upload.m_target_range = targetRange.value();
        if (upload.m_blob_relative_offset > m_maximum_positive_long
            || upload.m_byte_count > m_maximum_positive_long
            || upload.m_row_pitch_bytes > m_maximum_positive_long
            || upload.m_image_pitch_bytes > m_maximum_positive_long
            || !isPositiveLong(upload.m_declared_pass_identifier)
            || !isPositiveLong(upload.m_upload_identifier) || !upload.isValid()) {
            return std::unexpected("resource upload carries an invalid range or identity");
        }
        resourceSections.m_uploads.push_back(upload);
    }

    // Cross-table validation of the request windows against their own sections.
    for (std::size_t requestIndex = 0u; requestIndex < resourceSections.m_requests.size();
         ++requestIndex) {
        const ResourceRequestDescription& description =
            resourceSections.m_requests[requestIndex];
        for (std::size_t earlierIndex = 0u; earlierIndex < requestIndex; ++earlierIndex) {
            if (resourceSections.m_requests[earlierIndex].m_resource_handle
                == description.m_resource_handle) {
                return std::unexpected("resource request handles must be unique");
            }
        }
        const bool isImage = description.m_resource_handle.m_resource_kind
            == Foundation::ResourceKind::IMAGE;
        const std::size_t descriptionCount = isImage
            ? resourceSections.m_image_descriptions.size()
            : resourceSections.m_buffer_descriptions.size();
        if (description.m_description_index >= descriptionCount) {
            return std::unexpected("resource request description index leaves its table");
        }
        if (!windowFits(description.m_initial_range_window, resourceSections.m_ranges.size())
            || !windowFits(description.m_producer_completion_window,
                    resourceSections.m_completion_tokens.size())) {
            return std::unexpected("resource request window leaves its section");
        }
        for (std::uint32_t rangeOffset = 0u;
             rangeOffset < description.m_initial_range_window.m_item_count; ++rangeOffset) {
            const Foundation::ResourceRange& initialRange = resourceSections.m_ranges[
                description.m_initial_range_window.m_first_index + rangeOffset];
            const bool isImageRange =
                initialRange.m_kind == Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES;
            if (isImageRange != isImage) {
                return std::unexpected("initial range kind differs from its description kind");
            }
        }
        if (!isImage) {
            const BufferDescription& bufferDescription = resourceSections.m_buffer_descriptions[
                static_cast<std::size_t>(description.m_description_index)];
            if (bufferDescription.m_memory_kind == CommandStreamBufferMemoryKind::None
                && description.m_ownership != Resources::ResourceOwnership::BORROWED) {
                return std::unexpected("absent buffer memory placement is only for borrowed");
            }
        }
    }

    for (std::size_t uploadIndex = 0u; uploadIndex < resourceSections.m_uploads.size();
         ++uploadIndex) {
        const ResourceUpload& upload = resourceSections.m_uploads[uploadIndex];
        bool isRequestedTarget = false;
        for (const ResourceRequestDescription& description : resourceSections.m_requests) {
            if (description.m_resource_handle == upload.m_target_handle) {
                isRequestedTarget = true;
                break;
            }
        }
        if (!isRequestedTarget) {
            return std::unexpected("upload target is not a requested resource");
        }
        if (upload.m_blob_relative_offset > resourceSections.m_data_bytes.size()
            || upload.m_byte_count
                > resourceSections.m_data_bytes.size() - upload.m_blob_relative_offset) {
            return std::unexpected("upload bytes leave the data section");
        }
        if (upload.m_upload_kind != Resources::ResourceUploadKind::BUFFER_IMAGE_COPY
            && upload.m_byte_count != upload.m_target_range.m_byte_length) {
            return std::unexpected("upload byte count differs from its declared range");
        }
        for (std::size_t earlierIndex = 0u; earlierIndex < uploadIndex; ++earlierIndex) {
            if (resourceSections.m_uploads[earlierIndex].m_upload_identifier
                == upload.m_upload_identifier) {
                return std::unexpected("upload identifiers must be unique inside one execution");
            }
        }
    }

    return resourceSections;
}


std::expected<RenderingMaterialSections, std::string_view> RenderingRequestDecoder::
    decodeMaterialSections(const RenderingRequestView& request) noexcept {
    RenderingMaterialSections materialSections;
    const auto materialPayload = findPayload(
        request, RenderingProtocol::m_section_material_requests,
        RenderingProtocol::m_material_request_stride);
    if (!materialPayload.has_value()) {
        return std::unexpected(materialPayload.error());
    }
    const auto texturePayload = findPayload(
        request, RenderingProtocol::m_section_material_textures,
        RenderingProtocol::m_material_texture_stride);
    if (!texturePayload.has_value()) {
        return std::unexpected(texturePayload.error());
    }
    const auto samplerPayload = findPayload(
        request, RenderingProtocol::m_section_samplers, RenderingProtocol::m_sampler_stride);
    if (!samplerPayload.has_value()) {
        return std::unexpected(samplerPayload.error());
    }
    const auto bindingLayoutPayload = findPayload(
        request, RenderingProtocol::m_section_binding_layouts,
        RenderingProtocol::m_binding_layout_stride);
    if (!bindingLayoutPayload.has_value()) {
        return std::unexpected(bindingLayoutPayload.error());
    }
    const auto layoutBindingPayload = findPayload(
        request, RenderingProtocol::m_section_layout_bindings,
        RenderingProtocol::m_layout_binding_stride);
    if (!layoutBindingPayload.has_value()) {
        return std::unexpected(layoutBindingPayload.error());
    }
    const auto pipelinePayload = findPayload(
        request, RenderingProtocol::m_section_pipelines, RenderingProtocol::m_pipeline_stride);
    if (!pipelinePayload.has_value()) {
        return std::unexpected(pipelinePayload.error());
    }
    const auto shaderBlobPayload = findPayload(
        request, RenderingProtocol::m_section_shader_blobs,
        RenderingProtocol::m_shader_blob_stride);
    if (!shaderBlobPayload.has_value()) {
        return std::unexpected(shaderBlobPayload.error());
    }
    const auto dataBytesPayload = findPayload(
        request, RenderingProtocol::m_section_data_bytes, 1u);
    if (!dataBytesPayload.has_value()) {
        return std::unexpected(dataBytesPayload.error());
    }
    materialSections.m_data_bytes = dataBytesPayload.value();

    const std::span<const std::byte> materials = materialPayload.value();
    for (std::size_t rowBase = 0u; rowBase < materials.size();
         rowBase += RenderingProtocol::m_material_request_stride) {
        if (!isZeroRange(materials,
                rowBase + RenderingProtocol::m_material_request_reserved_offset, 16u)) {
            return std::unexpected("material request reserved words must be zero");
        }
        MaterialRequest material;
        material.m_selection_identifier = readUint64At(materials, rowBase,
            RenderingProtocol::m_material_request_selection_offset);
        material.m_shader_version = readUint64At(materials, rowBase,
            RenderingProtocol::m_material_request_shader_version_offset);
        material.m_interface_version = readUint64At(materials, rowBase,
            RenderingProtocol::m_material_request_interface_version_offset);
        material.m_binding_layout_index = readUint32At(materials, rowBase,
            RenderingProtocol::m_material_request_binding_layout_index_offset);
        material.m_pipeline_index = readUint32At(materials, rowBase,
            RenderingProtocol::m_material_request_pipeline_index_offset);
        const auto parameterHandle = decodeResourceHandle(
            materials, rowBase + RenderingProtocol::m_material_request_parameter_handle_offset);
        if (!parameterHandle.has_value()) {
            return std::unexpected(parameterHandle.error());
        }
        material.m_parameter_handle = parameterHandle.value();
        const auto parameterRange = decodeResourceRange(
            materials, rowBase + RenderingProtocol::m_material_request_parameter_range_offset);
        if (!parameterRange.has_value()) {
            return std::unexpected(parameterRange.error());
        }
        material.m_parameter_range = parameterRange.value();
        const std::optional<PlanWindow> textureWindow = readPlanWindow(materials, rowBase,
            RenderingProtocol::m_material_request_first_texture_offset,
            RenderingProtocol::m_material_request_texture_count_offset);
        if (!textureWindow.has_value()) {
            return std::unexpected("material texture window leaves the int domain");
        }
        material.m_texture_window = textureWindow.value();
        if (material.m_selection_identifier > m_maximum_positive_long
            || material.m_shader_version > m_maximum_positive_long
            || material.m_interface_version > m_maximum_positive_long
            || !isNonNegativeInt(material.m_binding_layout_index)
            || !isNonNegativeInt(material.m_pipeline_index) || !material.isValid()) {
            return std::unexpected("material request carries an invalid identity or parameter");
        }
        materialSections.m_material_requests.push_back(material);
    }

    const std::span<const std::byte> textures = texturePayload.value();
    for (std::size_t rowBase = 0u; rowBase < textures.size();
         rowBase += RenderingProtocol::m_material_texture_stride) {
        MaterialTexture texture;
        texture.m_channel_identifier = readUint64At(textures, rowBase,
            RenderingProtocol::m_material_texture_channel_offset);
        texture.m_sampler_index = readUint32At(textures, rowBase,
            RenderingProtocol::m_material_texture_sampler_index_offset);
        texture.m_layout_binding_number = readUint32At(textures, rowBase,
            RenderingProtocol::m_material_texture_layout_binding_offset);
        texture.m_view_kind = readUint32At(textures, rowBase,
            RenderingProtocol::m_material_texture_view_kind_offset);
        texture.m_element_index = readUint32At(textures, rowBase,
            RenderingProtocol::m_material_texture_element_index_offset);
        const auto textureHandle = decodeResourceHandle(
            textures, rowBase + RenderingProtocol::m_material_texture_handle_offset);
        if (!textureHandle.has_value()) {
            return std::unexpected(textureHandle.error());
        }
        texture.m_texture_handle = textureHandle.value();
        const auto textureRange = decodeResourceRange(
            textures, rowBase + RenderingProtocol::m_material_texture_range_offset);
        if (!textureRange.has_value()) {
            return std::unexpected(textureRange.error());
        }
        texture.m_texture_range = textureRange.value();
        if (texture.m_channel_identifier > m_maximum_positive_long
            || !isNonNegativeInt(texture.m_sampler_index)
            || !isNonNegativeInt(texture.m_layout_binding_number)
            || !isNonNegativeInt(texture.m_element_index) || !texture.isValid()) {
            return std::unexpected("material texture carries an invalid channel or view");
        }
        materialSections.m_material_textures.push_back(texture);
    }

    const std::span<const std::byte> samplers = samplerPayload.value();
    for (std::size_t rowBase = 0u; rowBase < samplers.size();
         rowBase += RenderingProtocol::m_sampler_stride) {
        if (!isZeroRange(samplers, rowBase + RenderingProtocol::m_sampler_reserved_offset, 8u)) {
            return std::unexpected("sampler reserved words must be zero");
        }
        Sampler sampler;
        const std::uint32_t minFilterCode = readUint32At(samplers, rowBase,
            RenderingProtocol::m_sampler_min_filter_offset);
        const std::uint32_t magFilterCode = readUint32At(samplers, rowBase,
            RenderingProtocol::m_sampler_mag_filter_offset);
        const std::uint32_t mipmapCode = readUint32At(samplers, rowBase,
            RenderingProtocol::m_sampler_mipmap_mode_offset);
        const std::uint32_t addressUCode = readUint32At(samplers, rowBase,
            RenderingProtocol::m_sampler_address_u_offset);
        const std::uint32_t addressVCode = readUint32At(samplers, rowBase,
            RenderingProtocol::m_sampler_address_v_offset);
        const std::uint32_t addressWCode = readUint32At(samplers, rowBase,
            RenderingProtocol::m_sampler_address_w_offset);
        const std::uint32_t compareOperationCode = readUint32At(samplers, rowBase,
            RenderingProtocol::m_sampler_compare_operation_offset);
        const std::uint32_t borderColorCode = readUint32At(samplers, rowBase,
            RenderingProtocol::m_sampler_border_color_offset);
        const auto minFilter = Bindings::samplerFilterFromProtocolCode(minFilterCode);
        const auto magFilter = Bindings::samplerFilterFromProtocolCode(magFilterCode);
        const auto mipmapMode = Bindings::samplerFilterFromProtocolCode(mipmapCode);
        const auto addressU = Bindings::samplerAddressModeFromProtocolCode(addressUCode);
        const auto addressV = Bindings::samplerAddressModeFromProtocolCode(addressVCode);
        const auto addressW = Bindings::samplerAddressModeFromProtocolCode(addressWCode);
        const auto borderColor =
            Bindings::samplerBorderColorFromProtocolCode(borderColorCode);
        if (!minFilter.has_value() || !magFilter.has_value() || !mipmapMode.has_value()
            || !addressU.has_value() || !addressV.has_value() || !addressW.has_value()
            || !borderColor.has_value()
            || compareOperationCode < 1u || compareOperationCode > 8u) {
            return std::unexpected("sampler uses an unknown code");
        }
        sampler.m_min_filter = minFilter.value();
        sampler.m_mag_filter = magFilter.value();
        sampler.m_mipmap_mode = mipmapMode.value();
        sampler.m_address_u = addressU.value();
        sampler.m_address_v = addressV.value();
        sampler.m_address_w = addressW.value();
        sampler.m_border_color = borderColor.value();
        sampler.m_comparison_operation =
            static_cast<CommandStreamCompareOperation>(compareOperationCode);
        sampler.m_comparison_enabled = readUint32At(samplers, rowBase,
            RenderingProtocol::m_sampler_compare_enabled_offset) != 0u;
        sampler.m_anisotropy_enabled = readUint32At(samplers, rowBase,
            RenderingProtocol::m_sampler_anisotropy_enabled_offset) != 0u;
        sampler.m_minimum_level = readFloatAt(samplers, rowBase,
            RenderingProtocol::m_sampler_minimum_level_offset);
        sampler.m_maximum_level = readFloatAt(samplers, rowBase,
            RenderingProtocol::m_sampler_maximum_level_offset);
        sampler.m_level_bias = readFloatAt(samplers, rowBase,
            RenderingProtocol::m_sampler_level_bias_offset);
        sampler.m_maximum_anisotropy = readFloatAt(samplers, rowBase,
            RenderingProtocol::m_sampler_maximum_anisotropy_offset);
        if (!sampler.isValid()) {
            return std::unexpected("sampler levels are not finite or not ordered");
        }
        materialSections.m_samplers.push_back(sampler);
    }

    const std::span<const std::byte> bindingLayouts = bindingLayoutPayload.value();
    for (std::size_t rowBase = 0u; rowBase < bindingLayouts.size();
         rowBase += RenderingProtocol::m_binding_layout_stride) {
        BindingLayout layout;
        layout.m_layout_identifier = readUint64At(bindingLayouts, rowBase,
            RenderingProtocol::m_binding_layout_identifier_offset);
        layout.m_interface_version = readUint64At(bindingLayouts, rowBase,
            RenderingProtocol::m_binding_layout_interface_version_offset);
        layout.m_push_constant_byte_count = readUint32At(bindingLayouts, rowBase,
            RenderingProtocol::m_binding_layout_push_constant_size_offset);
        layout.m_push_constant_stage_mask = readUint32At(bindingLayouts, rowBase,
            RenderingProtocol::m_binding_layout_push_constant_stage_mask_offset);
        const std::optional<PlanWindow> bindingWindow = readPlanWindow(bindingLayouts, rowBase,
            RenderingProtocol::m_binding_layout_first_binding_offset,
            RenderingProtocol::m_binding_layout_binding_count_offset);
        if (!bindingWindow.has_value()) {
            return std::unexpected("binding layout window leaves the int domain");
        }
        layout.m_binding_window = bindingWindow.value();
        if (layout.m_layout_identifier > m_maximum_positive_long
            || layout.m_interface_version > m_maximum_positive_long
            || !layout.isValid()) {
            return std::unexpected("binding layout carries an invalid identity or stage mask");
        }
        materialSections.m_binding_layouts.push_back(layout);
    }

    const std::span<const std::byte> layoutBindings = layoutBindingPayload.value();
    for (std::size_t rowBase = 0u; rowBase < layoutBindings.size();
         rowBase += RenderingProtocol::m_layout_binding_stride) {
        if (readUint32At(layoutBindings, rowBase,
                RenderingProtocol::m_layout_binding_reserved_offset) != 0u) {
            return std::unexpected("layout binding reserved words must be zero");
        }
        LayoutBinding binding;
        binding.m_set_number = readUint32At(layoutBindings, rowBase,
            RenderingProtocol::m_layout_binding_set_offset);
        binding.m_binding_number = readUint32At(layoutBindings, rowBase,
            RenderingProtocol::m_layout_binding_binding_offset);
        binding.m_descriptor_count = readUint32At(layoutBindings, rowBase,
            RenderingProtocol::m_layout_binding_descriptor_count_offset);
        binding.m_stage_mask = readUint32At(layoutBindings, rowBase,
            RenderingProtocol::m_layout_binding_stage_mask_offset);
        const std::uint32_t descriptorKindCode = readUint32At(layoutBindings, rowBase,
            RenderingProtocol::m_layout_binding_descriptor_kind_offset);
        const std::uint32_t frequencyCode = readUint32At(layoutBindings, rowBase,
            RenderingProtocol::m_layout_binding_frequency_offset);
        const std::uint32_t flags = readUint32At(layoutBindings, rowBase,
            RenderingProtocol::m_layout_binding_flags_offset);
        const auto descriptorKind =
            Bindings::descriptorKindFromProtocolCode(descriptorKindCode);
        const auto frequency = Bindings::bindingFrequencyFromProtocolCode(frequencyCode);
        if (!descriptorKind.has_value() || !frequency.has_value()
            || (flags & ~Bindings::m_layout_binding_flag_optional) != 0u) {
            return std::unexpected("layout binding uses an unknown code or flag");
        }
        binding.m_descriptor_kind = descriptorKind.value();
        binding.m_frequency = frequency.value();
        binding.m_is_optional = (flags & Bindings::m_layout_binding_flag_optional) != 0u;
        if (!binding.isValid()) {
            return std::unexpected("layout binding carries an empty array or stage mask");
        }
        materialSections.m_layout_bindings.push_back(binding);
    }

    const std::span<const std::byte> pipelines = pipelinePayload.value();
    for (std::size_t rowBase = 0u; rowBase < pipelines.size();
         rowBase += RenderingProtocol::m_pipeline_stride) {
        if (!isZeroRange(pipelines,
                rowBase + RenderingProtocol::m_pipeline_reserved_offset, 12u)) {
            return std::unexpected("pipeline reserved words must be zero");
        }
        Pipeline pipeline;
        pipeline.m_pipeline_identifier = readUint64At(pipelines, rowBase,
            RenderingProtocol::m_pipeline_identifier_offset);
        pipeline.m_shader_version = readUint64At(pipelines, rowBase,
            RenderingProtocol::m_pipeline_shader_version_offset);
        pipeline.m_layout_index = readUint32At(pipelines, rowBase,
            RenderingProtocol::m_pipeline_layout_index_offset);
        pipeline.m_kind = readUint32At(pipelines, rowBase,
            RenderingProtocol::m_pipeline_kind_offset);
        pipeline.m_vertex_shader_blob_index = readUint32At(pipelines, rowBase,
            RenderingProtocol::m_pipeline_vertex_blob_offset);
        pipeline.m_fragment_shader_blob_index = readUint32At(pipelines, rowBase,
            RenderingProtocol::m_pipeline_fragment_blob_offset);
        pipeline.m_compute_shader_blob_index = readUint32At(pipelines, rowBase,
            RenderingProtocol::m_pipeline_compute_blob_offset);
        const std::uint32_t topologyCode = readUint32At(pipelines, rowBase,
            RenderingProtocol::m_pipeline_topology_offset);
        const std::uint32_t cullModeCode = readUint32At(pipelines, rowBase,
            RenderingProtocol::m_pipeline_cull_mode_offset);
        const std::uint32_t frontFaceCode = readUint32At(pipelines, rowBase,
            RenderingProtocol::m_pipeline_front_face_offset);
        const std::uint32_t depthCompareCode = readUint32At(pipelines, rowBase,
            RenderingProtocol::m_pipeline_depth_compare_offset);
        if (topologyCode < 1u || topologyCode > 5u || cullModeCode < 1u || cullModeCode > 4u
            || frontFaceCode < 1u || frontFaceCode > 2u
            || depthCompareCode < 1u || depthCompareCode > 8u) {
            return std::unexpected("pipeline uses an unknown state code");
        }
        pipeline.m_topology = static_cast<CommandStreamPrimitiveTopology>(topologyCode);
        pipeline.m_cull_mode = static_cast<CommandStreamCullMode>(cullModeCode);
        pipeline.m_front_face = static_cast<CommandStreamFrontFace>(frontFaceCode);
        pipeline.m_depth_compare =
            static_cast<CommandStreamCompareOperation>(depthCompareCode);
        pipeline.m_depth_test_enabled = readUint32At(pipelines, rowBase,
            RenderingProtocol::m_pipeline_depth_test_offset) != 0u;
        pipeline.m_depth_write_enabled = readUint32At(pipelines, rowBase,
            RenderingProtocol::m_pipeline_depth_write_offset) != 0u;
        pipeline.m_sample_count = readUint32At(pipelines, rowBase,
            RenderingProtocol::m_pipeline_sample_count_offset);
        pipeline.m_color_attachment_count = readUint32At(pipelines, rowBase,
            RenderingProtocol::m_pipeline_color_count_offset);
        pipeline.m_depth_format = readUint32At(pipelines, rowBase,
            RenderingProtocol::m_pipeline_depth_format_offset);
        pipeline.m_stencil_format = readUint32At(pipelines, rowBase,
            RenderingProtocol::m_pipeline_stencil_format_offset);
        pipeline.m_dynamic_state_mask = readUint32At(pipelines, rowBase,
            RenderingProtocol::m_pipeline_dynamic_state_mask_offset);
        pipeline.m_vertex_interface = readUint32At(pipelines, rowBase,
            RenderingProtocol::m_pipeline_vertex_interface_offset);
        for (std::uint32_t slotIndex = 0u; slotIndex < 8u; ++slotIndex) {
            pipeline.m_color_formats[slotIndex] = readUint32At(pipelines, rowBase,
                RenderingProtocol::m_pipeline_color_formats_offset + 4u * slotIndex);
            pipeline.m_blend_modes[slotIndex] = readUint32At(pipelines, rowBase,
                RenderingProtocol::m_pipeline_blend_modes_offset + 4u * slotIndex);
        }
        if (pipeline.m_pipeline_identifier > m_maximum_positive_long
            || pipeline.m_shader_version > m_maximum_positive_long
            || !isNonNegativeInt(pipeline.m_layout_index) || !pipeline.isValid()) {
            return std::unexpected("pipeline carries an invalid identity or attachment table");
        }
        materialSections.m_pipelines.push_back(pipeline);
    }

    const std::span<const std::byte> shaderBlobs = shaderBlobPayload.value();
    for (std::size_t rowBase = 0u; rowBase < shaderBlobs.size();
         rowBase += RenderingProtocol::m_shader_blob_stride) {
        if (readUint32At(shaderBlobs, rowBase,
                RenderingProtocol::m_shader_blob_reserved_offset) != 0u) {
            return std::unexpected("shader blob reserved words must be zero");
        }
        ShaderBlob shaderBlob;
        shaderBlob.m_blob_relative_offset = readUint64At(shaderBlobs, rowBase,
            RenderingProtocol::m_shader_blob_blob_offset_offset);
        shaderBlob.m_byte_count = readUint64At(shaderBlobs, rowBase,
            RenderingProtocol::m_shader_blob_byte_count_offset);
        shaderBlob.m_content_version = readUint64At(shaderBlobs, rowBase,
            RenderingProtocol::m_shader_blob_content_version_offset);
        shaderBlob.m_stage_mask = readUint32At(shaderBlobs, rowBase,
            RenderingProtocol::m_shader_blob_stage_offset);
        if (shaderBlob.m_blob_relative_offset > m_maximum_positive_long
            || shaderBlob.m_byte_count > m_maximum_positive_long
            || shaderBlob.m_content_version > m_maximum_positive_long
            || !shaderBlob.isValid()) {
            return std::unexpected("shader blob carries an invalid offset, size or stage");
        }
        materialSections.m_shader_blobs.push_back(shaderBlob);
    }

    // Cross-table validation of material, layout, pipeline and blob indices.
    for (std::size_t materialIndex = 0u;
         materialIndex < materialSections.m_material_requests.size(); ++materialIndex) {
        const MaterialRequest& material = materialSections.m_material_requests[materialIndex];
        for (std::size_t earlierIndex = 0u; earlierIndex < materialIndex; ++earlierIndex) {
            if (materialSections.m_material_requests[earlierIndex].m_selection_identifier
                == material.m_selection_identifier) {
                return std::unexpected("material selection identities must be unique");
            }
        }
        if (!windowFits(material.m_texture_window,
                materialSections.m_material_textures.size())) {
            return std::unexpected("material texture window leaves its section");
        }
        if (material.m_binding_layout_index >= materialSections.m_binding_layouts.size()
            || material.m_pipeline_index >= materialSections.m_pipelines.size()) {
            return std::unexpected("material layout or pipeline index leaves its table");
        }
        const BindingLayout& layout =
            materialSections.m_binding_layouts[material.m_binding_layout_index];
        for (std::uint32_t textureOffset = 0u;
             textureOffset < material.m_texture_window.m_item_count; ++textureOffset) {
            const MaterialTexture& texture = materialSections.m_material_textures[
                material.m_texture_window.m_first_index + textureOffset];
            if (texture.m_sampler_index >= materialSections.m_samplers.size()) {
                return std::unexpected("material texture sampler index leaves its table");
            }
            bool hasBinding = false;
            for (std::uint32_t bindingOffset = 0u;
                 bindingOffset < layout.m_binding_window.m_item_count; ++bindingOffset) {
                if (materialSections.m_layout_bindings[layout.m_binding_window.m_first_index
                        + bindingOffset].m_binding_number
                    == texture.m_layout_binding_number) {
                    hasBinding = true;
                    break;
                }
            }
            if (!hasBinding) {
                return std::unexpected("material texture names a binding outside its layout");
            }
            for (std::uint32_t earlierOffset = 0u; earlierOffset < textureOffset;
                 ++earlierOffset) {
                const MaterialTexture& earlierTexture =
                    materialSections.m_material_textures[
                        material.m_texture_window.m_first_index + earlierOffset];
                if (earlierTexture.m_layout_binding_number
                            == texture.m_layout_binding_number
                    && earlierTexture.m_element_index == texture.m_element_index) {
                    return std::unexpected(
                        "material textures must not repeat a binding element");
                }
            }
        }
    }

    for (std::size_t layoutIndex = 0u;
         layoutIndex < materialSections.m_binding_layouts.size(); ++layoutIndex) {
        const BindingLayout& layout = materialSections.m_binding_layouts[layoutIndex];
        if (!windowFits(layout.m_binding_window,
                materialSections.m_layout_bindings.size())) {
            return std::unexpected("binding layout window leaves its section");
        }
        for (std::size_t earlierIndex = 0u; earlierIndex < layoutIndex; ++earlierIndex) {
            if (materialSections.m_binding_layouts[earlierIndex].m_layout_identifier
                == layout.m_layout_identifier) {
                return std::unexpected("binding layout identities must be unique");
            }
        }
    }

    for (std::size_t pipelineIndex = 0u;
         pipelineIndex < materialSections.m_pipelines.size(); ++pipelineIndex) {
        const Pipeline& pipeline = materialSections.m_pipelines[pipelineIndex];
        if (pipeline.m_layout_index >= materialSections.m_binding_layouts.size()) {
            return std::unexpected("pipeline layout index leaves its table");
        }
        for (std::size_t earlierIndex = 0u; earlierIndex < pipelineIndex; ++earlierIndex) {
            if (materialSections.m_pipelines[earlierIndex].m_pipeline_identifier
                == pipeline.m_pipeline_identifier) {
                return std::unexpected("pipeline identities must be unique");
            }
        }
        const std::array<std::uint32_t, 3> blobIndices{
            pipeline.m_vertex_shader_blob_index, pipeline.m_fragment_shader_blob_index,
            pipeline.m_compute_shader_blob_index};
        for (std::uint32_t blobIndex : blobIndices) {
            if (blobIndex != Pipeline::m_unused_shader_blob_index
                && blobIndex >= materialSections.m_shader_blobs.size()) {
                return std::unexpected("pipeline shader blob index leaves its table");
            }
        }
    }

    for (const ShaderBlob& shaderBlob : materialSections.m_shader_blobs) {
        if (shaderBlob.m_blob_relative_offset > materialSections.m_data_bytes.size()
            || shaderBlob.m_byte_count
                > materialSections.m_data_bytes.size() - shaderBlob.m_blob_relative_offset) {
            return std::unexpected("shader blob bytes leave the data section");
        }
    }

    return materialSections;
}


std::expected<RenderingCreateSections, std::string_view> RenderingRequestDecoder::
    decodeCreateSections(const RenderingRequestView& request) noexcept {
    const auto createPayload = findPayload(
        request, RenderingProtocol::m_section_runtime_create,
        RenderingProtocol::m_runtime_create_stride);
    if (!createPayload.has_value()) {
        return std::unexpected(createPayload.error());
    }
    const auto limitsPayload = findPayload(
        request, RenderingProtocol::m_section_runtime_limits,
        RenderingProtocol::m_runtime_limits_stride);
    if (!limitsPayload.has_value()) {
        return std::unexpected(limitsPayload.error());
    }
    const auto createSection = request.findSection(RenderingProtocol::m_section_runtime_create);
    const auto limitsSection = request.findSection(RenderingProtocol::m_section_runtime_limits);
    if (!createSection.has_value() || createSection->m_element_count != 1u) {
        return std::unexpected("create requests need exactly one runtime create record");
    }
    if (!limitsSection.has_value() || limitsSection->m_element_count != 1u) {
        return std::unexpected("create requests need exactly one runtime limits record");
    }
    const std::span<const std::byte> createBytes = createPayload.value();
    const std::span<const std::byte> limitBytes = limitsPayload.value();

    RenderingCreateSections sections;
    RuntimeCreate& create = sections.m_create;
    create.m_instance_handle = readUint64At(createBytes, 0u,
        RenderingProtocol::m_runtime_create_instance_handle_offset);
    create.m_physical_device_handle = readUint64At(createBytes, 0u,
        RenderingProtocol::m_runtime_create_physical_device_offset);
    create.m_logical_device_handle = readUint64At(createBytes, 0u,
        RenderingProtocol::m_runtime_create_logical_device_offset);
    create.m_graphics_queue_handle = readUint64At(createBytes, 0u,
        RenderingProtocol::m_runtime_create_graphics_queue_offset);
    create.m_present_queue_handle = readUint64At(createBytes, 0u,
        RenderingProtocol::m_runtime_create_present_queue_offset);
    create.m_surface_handle = readUint64At(createBytes, 0u,
        RenderingProtocol::m_runtime_create_surface_offset);
    create.m_device_generation = readUint64At(createBytes, 0u,
        RenderingProtocol::m_runtime_create_device_generation_offset);
    create.m_host_owner_generation = readUint64At(createBytes, 0u,
        RenderingProtocol::m_runtime_create_host_owner_generation_offset);
    create.m_graphics_queue_family = readUint32At(createBytes, 0u,
        RenderingProtocol::m_runtime_create_graphics_queue_family_offset);
    create.m_present_queue_family = readUint32At(createBytes, 0u,
        RenderingProtocol::m_runtime_create_present_queue_family_offset);
    create.m_worker_count = readUint32At(createBytes, 0u,
        RenderingProtocol::m_runtime_create_worker_count_offset);
    create.m_queue_capacity = readUint32At(createBytes, 0u,
        RenderingProtocol::m_runtime_create_queue_capacity_offset);
    create.m_maximum_frames_in_flight = readUint32At(createBytes, 0u,
        RenderingProtocol::m_runtime_create_frames_in_flight_offset);
    create.m_enabled_api_version = readUint32At(createBytes, 0u,
        RenderingProtocol::m_runtime_create_api_version_offset);
    create.m_maximum_tasks_per_execution = readUint64At(createBytes, 0u,
        RenderingProtocol::m_runtime_create_maximum_tasks_offset);
    create.m_maximum_input_bytes = readUint64At(createBytes, 0u,
        RenderingProtocol::m_runtime_create_maximum_input_bytes_offset);
    create.m_maximum_resource_count = readUint64At(createBytes, 0u,
        RenderingProtocol::m_runtime_create_maximum_resource_count_offset);
    create.m_enabled_capability_mask = readUint64At(createBytes, 0u,
        RenderingProtocol::m_runtime_create_capability_mask_offset);
    create.m_shutdown_timeout_nanoseconds = readUint64At(createBytes, 0u,
        RenderingProtocol::m_runtime_create_shutdown_timeout_offset);
    if (!isNonNegativeInt(create.m_graphics_queue_family)
        || !isNonNegativeInt(create.m_present_queue_family)
        || !isNonNegativeInt(create.m_worker_count)
        || !isNonNegativeInt(create.m_queue_capacity)
        || !isNonNegativeInt(create.m_maximum_frames_in_flight)
        || !isNonNegativeInt(create.m_enabled_api_version) || !create.isValid()) {
        return std::unexpected("runtime create carries an invalid handle, generation or budget");
    }

    RuntimeLimits& limits = sections.m_limits;
    for (std::size_t limitIndex = 0u; limitIndex < RuntimeLimits::m_foundation_limit_count;
         ++limitIndex) {
        limits.m_foundation_limits[limitIndex] = readUint64At(limitBytes, 0u,
            RenderingProtocol::m_runtime_limits_first_offset
                + static_cast<std::uint32_t>(8u * limitIndex));
    }
    limits.m_maximum_receipt_count = readUint64At(limitBytes, 0u,
        RenderingProtocol::m_runtime_limits_maximum_receipt_count_offset);
    limits.m_maximum_descriptor_count = readUint64At(limitBytes, 0u,
        RenderingProtocol::m_runtime_limits_maximum_descriptor_count_offset);
    limits.m_maximum_barrier_count = readUint64At(limitBytes, 0u,
        RenderingProtocol::m_runtime_limits_maximum_barrier_count_offset);
    if (!isZeroRange(limitBytes, RenderingProtocol::m_runtime_limits_reserved_offset, 8u)) {
        return std::unexpected("runtime limits reserved words must be zero");
    }
    if (!limits.isValid()) {
        return std::unexpected("runtime limits must all be positive");
    }
    if (limits.m_foundation_limits[1] != create.m_maximum_resource_count
        || limits.m_foundation_limits[4] != create.m_maximum_tasks_per_execution
        || limits.m_foundation_limits[7] != create.m_maximum_frames_in_flight) {
        return std::unexpected("task, resource and in-flight budgets must be identical");
    }
    return sections;
}


std::expected<RenderingEnqueueSections, std::string_view> RenderingRequestDecoder::
    decodeEnqueueSections(const RenderingRequestView& request) noexcept {
    RenderingEnqueueSections sections;
    const auto tasksPayload = findPayload(
        request, RenderingProtocol::m_section_render_tasks,
        RenderingProtocol::m_render_task_stride);
    if (!tasksPayload.has_value()) {
        return std::unexpected(tasksPayload.error());
    }
    const auto batchesPayload = findPayload(
        request, RenderingProtocol::m_section_submission_batches,
        RenderingProtocol::m_submission_batch_stride);
    if (!batchesPayload.has_value()) {
        return std::unexpected(batchesPayload.error());
    }
    if (!request.findSection(RenderingProtocol::m_section_render_tasks).has_value()
        || !request.findSection(RenderingProtocol::m_section_submission_batches).has_value()) {
        return std::unexpected("enqueue requests need render tasks and submission batches");
    }
    const auto dependencyPayload = findPayload(
        request, RenderingProtocol::m_section_execution_dependencies,
        RenderingProtocol::m_execution_dependency_stride);
    const auto useIndexPayload = findPayload(
        request, RenderingProtocol::m_section_use_indices,
        RenderingProtocol::m_use_index_stride);
    const auto streamPayload = findPayload(
        request, RenderingProtocol::m_section_command_streams,
        RenderingProtocol::m_command_stream_stride);
    const auto commandBytesPayload = findPayload(
        request, RenderingProtocol::m_section_command_bytes, 1u);
    const auto resourceSlotPayload = findPayload(
        request, RenderingProtocol::m_section_resource_slots,
        RenderingProtocol::m_resource_slot_stride);
    const auto bindingSlotPayload = findPayload(
        request, RenderingProtocol::m_section_binding_slots,
        RenderingProtocol::m_slot_selection_stride);
    const auto pipelineSlotPayload = findPayload(
        request, RenderingProtocol::m_section_pipeline_slots,
        RenderingProtocol::m_slot_selection_stride);
    const auto tableModulePayload = findPayload(
        request, RenderingProtocol::m_section_table_module_bytes, 1u);
    const auto identifierPayload = findPayload(
        request, RenderingProtocol::m_section_identifiers,
        RenderingProtocol::m_identifier_stride);
    const std::array<std::expected<std::span<const std::byte>, std::string_view>, 7>
        optionalPayloads{dependencyPayload, useIndexPayload, streamPayload, commandBytesPayload,
                         resourceSlotPayload, bindingSlotPayload, pipelineSlotPayload};
    for (const auto& payload : optionalPayloads) {
        if (!payload.has_value()) {
            return std::unexpected(payload.error());
        }
    }
    if (!tableModulePayload.has_value()) {
        return std::unexpected(tableModulePayload.error());
    }
    if (!identifierPayload.has_value()) {
        return std::unexpected(identifierPayload.error());
    }
    sections.m_command_bytes = commandBytesPayload.value();
    sections.m_table_module_bytes = tableModulePayload.value();
    sections.m_identifiers = identifierPayload.value();

    const std::span<const std::byte> useIndices = useIndexPayload.value();
    for (std::size_t rowBase = 0u; rowBase < useIndices.size();
         rowBase += RenderingProtocol::m_use_index_stride) {
        sections.m_use_indices.push_back(readUint32(useIndices, rowBase));
    }

    const std::span<const std::byte> tasks = tasksPayload.value();
    for (std::size_t rowBase = 0u; rowBase < tasks.size();
         rowBase += RenderingProtocol::m_render_task_stride) {
        if (!isZeroRange(tasks, rowBase + RenderingProtocol::m_render_task_reserved_offset, 20u)) {
            return std::unexpected("render task reserved words must be zero");
        }
        RenderTask task;
        task.m_task_identifier = readUint64At(tasks, rowBase,
            RenderingProtocol::m_render_task_identifier_offset);
        task.m_pass_identifier = readUint64At(tasks, rowBase,
            RenderingProtocol::m_render_task_pass_identifier_offset);
        task.m_batch_identifier = readUint64At(tasks, rowBase,
            RenderingProtocol::m_render_task_batch_identifier_offset);
        task.m_execution_order_key = readUint64At(tasks, rowBase,
            RenderingProtocol::m_render_task_execution_order_key_offset);
        task.m_scope_identifier = readUint64At(tasks, rowBase,
            RenderingProtocol::m_render_task_scope_identifier_offset);
        task.m_command_stream_index = readUint32At(tasks, rowBase,
            RenderingProtocol::m_render_task_command_stream_index_offset);
        task.m_task_kind = readUint32At(tasks, rowBase,
            RenderingProtocol::m_render_task_kind_offset);
        task.m_flags = readUint32At(tasks, rowBase,
            RenderingProtocol::m_render_task_flags_offset);
        const std::optional<PlanWindow> useWindow = readPlanWindow(tasks, rowBase,
            RenderingProtocol::m_render_task_first_use_offset,
            RenderingProtocol::m_render_task_use_count_offset);
        const std::optional<PlanWindow> dependencyWindow = readPlanWindow(tasks, rowBase,
            RenderingProtocol::m_render_task_first_dependency_offset,
            RenderingProtocol::m_render_task_dependency_count_offset);
        const std::optional<PlanWindow> uploadWindow = readPlanWindow(tasks, rowBase,
            RenderingProtocol::m_render_task_first_upload_offset,
            RenderingProtocol::m_render_task_upload_count_offset);
        if (!useWindow.has_value() || !dependencyWindow.has_value()
            || !uploadWindow.has_value()) {
            return std::unexpected("render task window leaves the int domain");
        }
        task.m_use_window = useWindow.value();
        task.m_dependency_window = dependencyWindow.value();
        task.m_upload_window = uploadWindow.value();
        if (!task.isValid() || !windowFits(task.m_use_window, sections.m_use_indices.size())
            || !windowFits(task.m_dependency_window, sections.m_identifiers.size() / 8u)
            || !windowFits(task.m_upload_window, sections.m_identifiers.size() / 8u)) {
            return std::unexpected("render task carries an invalid kind or window");
        }
        sections.m_render_tasks.push_back(task);
    }

    const std::span<const std::byte> batches = batchesPayload.value();
    for (std::size_t rowBase = 0u; rowBase < batches.size();
         rowBase += RenderingProtocol::m_submission_batch_stride) {
        if (!isZeroRange(batches,
                         rowBase + RenderingProtocol::m_submission_batch_reserved_offset, 16u)) {
            return std::unexpected("submission batch reserved words must be zero");
        }
        SubmissionBatch batch;
        batch.m_batch_identifier = readUint64At(batches, rowBase,
            RenderingProtocol::m_submission_batch_identifier_offset);
        batch.m_pass_identifier = readUint64At(batches, rowBase,
            RenderingProtocol::m_submission_batch_pass_identifier_offset);
        batch.m_stable_order_index = readUint32At(batches, rowBase,
            RenderingProtocol::m_submission_batch_stable_order_index_offset);
        batch.m_flags = readUint32At(batches, rowBase,
            RenderingProtocol::m_submission_batch_flags_offset);
        const std::optional<PlanWindow> taskWindow = readPlanWindow(batches, rowBase,
            RenderingProtocol::m_submission_batch_first_task_offset,
            RenderingProtocol::m_submission_batch_task_count_offset);
        const std::optional<PlanWindow> predecessorWindow = readPlanWindow(batches, rowBase,
            RenderingProtocol::m_submission_batch_first_predecessor_offset,
            RenderingProtocol::m_submission_batch_predecessor_count_offset);
        const std::optional<PlanWindow> useWindow = readPlanWindow(batches, rowBase,
            RenderingProtocol::m_submission_batch_first_use_offset,
            RenderingProtocol::m_submission_batch_use_count_offset);
        if (!taskWindow.has_value() || !predecessorWindow.has_value()
            || !useWindow.has_value()) {
            return std::unexpected("submission batch window leaves the int domain");
        }
        batch.m_task_window = taskWindow.value();
        batch.m_predecessor_window = predecessorWindow.value();
        batch.m_use_window = useWindow.value();
        if (!batch.isValid() || !windowFits(batch.m_task_window, sections.m_render_tasks.size())
            || !windowFits(batch.m_predecessor_window, sections.m_submission_batches.size())
            || !windowFits(batch.m_use_window, sections.m_use_indices.size())) {
            return std::unexpected("submission batch carries an invalid window");
        }
        sections.m_submission_batches.push_back(batch);
    }

    const std::span<const std::byte> dependencies = dependencyPayload.value();
    for (std::size_t rowBase = 0u; rowBase < dependencies.size();
         rowBase += RenderingProtocol::m_execution_dependency_stride) {
        ExecutionDependency dependency;
        dependency.m_predecessor_ticket_token = readUint64At(dependencies, rowBase,
            RenderingProtocol::m_execution_dependency_ticket_offset);
        dependency.m_predecessor_batch_identifier = readUint64At(dependencies, rowBase,
            RenderingProtocol::m_execution_dependency_predecessor_batch_offset);
        dependency.m_dependent_batch_identifier = readUint64At(dependencies, rowBase,
            RenderingProtocol::m_execution_dependency_dependent_batch_offset);
        if (!dependency.isValid()) {
            return std::unexpected("execution dependency identities must be positive");
        }
        sections.m_dependencies.push_back(dependency);
    }

    const std::span<const std::byte> streams = streamPayload.value();
    for (std::size_t rowBase = 0u; rowBase < streams.size();
         rowBase += RenderingProtocol::m_command_stream_stride) {
        CommandStream stream;
        stream.m_command_blob_relative_offset = readUint64At(streams, rowBase,
            RenderingProtocol::m_command_stream_blob_offset_offset);
        stream.m_byte_count = readUint64At(streams, rowBase,
            RenderingProtocol::m_command_stream_byte_count_offset);
        if (!stream.isValid()
            || stream.m_command_blob_relative_offset > sections.m_command_bytes.size()
            || stream.m_byte_count
                > sections.m_command_bytes.size() - stream.m_command_blob_relative_offset) {
            return std::unexpected("command stream leaves the command byte section");
        }
        sections.m_command_streams.push_back(stream);
    }

    const std::span<const std::byte> resourceSlots = resourceSlotPayload.value();
    for (std::size_t rowBase = 0u; rowBase < resourceSlots.size();
         rowBase += RenderingProtocol::m_resource_slot_stride) {
        if (!isZeroRange(resourceSlots,
                         rowBase + RenderingProtocol::m_resource_slot_reserved_offset, 8u)) {
            return std::unexpected("resource slot reserved words must be zero");
        }
        ResourceSlot slot;
        const auto resourceHandle = decodeResourceHandle(
            resourceSlots, rowBase + RenderingProtocol::m_resource_slot_handle_offset);
        if (!resourceHandle.has_value()) {
            return std::unexpected(resourceHandle.error());
        }
        slot.m_resource_handle = resourceHandle.value();
        const auto resourceRange = decodeResourceRange(
            resourceSlots, rowBase + RenderingProtocol::m_resource_slot_range_offset);
        if (!resourceRange.has_value()) {
            return std::unexpected(resourceRange.error());
        }
        slot.m_resource_range = resourceRange.value();
        slot.m_view_format = readUint32At(resourceSlots, rowBase,
            RenderingProtocol::m_resource_slot_view_format_offset);
        slot.m_view_kind = readUint32At(resourceSlots, rowBase,
            RenderingProtocol::m_resource_slot_view_kind_offset);
        slot.m_table_entry_identifier = readUint64At(resourceSlots, rowBase,
            RenderingProtocol::m_resource_slot_table_entry_offset);
        if (slot.m_view_format > 7u || !slot.isValid()) {
            return std::unexpected("resource slot carries an invalid view or identity");
        }
        sections.m_resource_slots.push_back(slot);
    }

    const std::span<const std::byte> bindingSlots = bindingSlotPayload.value();
    for (std::size_t rowBase = 0u; rowBase < bindingSlots.size();
         rowBase += RenderingProtocol::m_slot_selection_stride) {
        SlotSelection selection;
        selection.m_selection_identifier = readUint64At(bindingSlots, rowBase,
            RenderingProtocol::m_slot_selection_identifier_offset);
        selection.m_plan_identifier = readUint64At(bindingSlots, rowBase,
            RenderingProtocol::m_slot_plan_identifier_offset);
        if (!selection.isValid()) {
            return std::unexpected("binding slot identities must be positive");
        }
        sections.m_binding_slots.push_back(selection);
    }

    const std::span<const std::byte> pipelineSlots = pipelineSlotPayload.value();
    for (std::size_t rowBase = 0u; rowBase < pipelineSlots.size();
         rowBase += RenderingProtocol::m_slot_selection_stride) {
        SlotSelection selection;
        selection.m_selection_identifier = readUint64At(pipelineSlots, rowBase,
            RenderingProtocol::m_slot_selection_identifier_offset);
        selection.m_plan_identifier = readUint64At(pipelineSlots, rowBase,
            RenderingProtocol::m_slot_plan_identifier_offset);
        if (!selection.isValid()) {
            return std::unexpected("pipeline slot identities must be positive");
        }
        sections.m_pipeline_slots.push_back(selection);
    }

    // Cross-table validation: identities, ownership of rows and stream indices.
    for (std::size_t taskIndex = 0u; taskIndex < sections.m_render_tasks.size(); ++taskIndex) {
        const RenderTask& task = sections.m_render_tasks[taskIndex];
        for (std::size_t earlierIndex = 0u; earlierIndex < taskIndex; ++earlierIndex) {
            if (sections.m_render_tasks[earlierIndex].m_task_identifier
                == task.m_task_identifier) {
                return std::unexpected("render task identities must be unique");
            }
        }
        if (task.m_task_kind != RenderTask::m_kind_upload
            && task.m_command_stream_index >= sections.m_command_streams.size()) {
            return std::unexpected("render task command stream index leaves its table");
        }
    }
    for (std::size_t batchIndex = 0u; batchIndex < sections.m_submission_batches.size();
         ++batchIndex) {
        const SubmissionBatch& batch = sections.m_submission_batches[batchIndex];
        for (std::size_t earlierIndex = 0u; earlierIndex < batchIndex; ++earlierIndex) {
            if (sections.m_submission_batches[earlierIndex].m_batch_identifier
                == batch.m_batch_identifier) {
                return std::unexpected("submission batch identities must be unique");
            }
        }
        for (std::uint32_t taskOffset = 0u; taskOffset < batch.m_task_window.m_item_count;
             ++taskOffset) {
            const RenderTask& task = sections.m_render_tasks[
                batch.m_task_window.m_first_index + taskOffset];
            if (task.m_batch_identifier != batch.m_batch_identifier) {
                return std::unexpected("render task must belong to its submission batch");
            }
        }
    }
    for (const ExecutionDependency& dependency : sections.m_dependencies) {
        bool hasPredecessor = false;
        bool hasDependent = false;
        for (const SubmissionBatch& batch : sections.m_submission_batches) {
            hasPredecessor = hasPredecessor
                || batch.m_batch_identifier == dependency.m_predecessor_batch_identifier;
            hasDependent = hasDependent
                || batch.m_batch_identifier == dependency.m_dependent_batch_identifier;
        }
        if (!hasPredecessor || !hasDependent) {
            return std::unexpected("execution dependency names an unknown batch");
        }
    }
    for (std::size_t slotIndex = 0u; slotIndex < sections.m_resource_slots.size(); ++slotIndex) {
        for (std::size_t earlierIndex = 0u; earlierIndex < slotIndex; ++earlierIndex) {
            if (sections.m_resource_slots[earlierIndex].m_table_entry_identifier
                == sections.m_resource_slots[slotIndex].m_table_entry_identifier) {
                return std::unexpected("resource slot table entries must be unique");
            }
        }
    }
    return sections;
}


std::expected<ReadbackRequest, std::string_view> RenderingRequestDecoder::decodeReadbackRequest(
    const RenderingRequestView& request) noexcept {
    const auto payload = findPayload(request, RenderingProtocol::m_section_readback_request,
                                    RenderingProtocol::m_readback_request_stride);
    if (!payload.has_value()) {
        return std::unexpected(payload.error());
    }
    const auto section = request.findSection(RenderingProtocol::m_section_readback_request);
    if (!section.has_value() || section->m_element_count != 1u) {
        return std::unexpected("readback requests need exactly one record");
    }
    const std::span<const std::byte> bytes = payload.value();
    if (readUint32At(bytes, 0u, RenderingProtocol::m_readback_request_name_reserved_offset) != 0u
        || !isZeroRange(bytes, RenderingProtocol::m_readback_request_reserved_offset, 20u)) {
        return std::unexpected("readback request reserved words must be zero");
    }
    ReadbackRequest readbackRequest;
    readbackRequest.m_output_name_blob_relative_offset = readUint64At(bytes, 0u,
        RenderingProtocol::m_readback_request_name_offset_offset);
    readbackRequest.m_output_name_byte_count = readUint32At(bytes, 0u,
        RenderingProtocol::m_readback_request_name_byte_count_offset);
    readbackRequest.m_readback_byte_offset = readUint64At(bytes, 0u,
        RenderingProtocol::m_readback_request_byte_offset_offset);
    readbackRequest.m_readback_byte_count = readUint32At(bytes, 0u,
        RenderingProtocol::m_readback_request_byte_count_offset);
    if (readbackRequest.m_output_name_blob_relative_offset > m_maximum_positive_long
        || !readbackRequest.isValid()
        || !isNonNegativeInt(readbackRequest.m_output_name_byte_count)
        || !isNonNegativeInt(readbackRequest.m_readback_byte_count)) {
        return std::unexpected("readback request name or byte range is outside its domain");
    }
    const auto dataBytes = findPayload(request, RenderingProtocol::m_section_data_bytes, 1u);
    if (!dataBytes.has_value()) {
        return std::unexpected(dataBytes.error());
    }
    if (readbackRequest.m_output_name_blob_relative_offset > dataBytes->size()
        || readbackRequest.m_output_name_byte_count
            > dataBytes->size() - readbackRequest.m_output_name_blob_relative_offset) {
        return std::unexpected("readback output name leaves the data section");
    }
    return readbackRequest;
}

} // namespace BarriEww::Rendering::Interoperability
