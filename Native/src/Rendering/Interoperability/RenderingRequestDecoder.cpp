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

} // namespace BarriEww::Rendering::Interoperability
