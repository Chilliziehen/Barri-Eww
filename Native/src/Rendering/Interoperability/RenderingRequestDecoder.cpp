#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"

#include <algorithm>
#include <optional>

namespace BarriEww::Rendering::Interoperability {
namespace {

constexpr std::uint32_t m_section_entry_byte_size = 32u;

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

} // namespace BarriEww::Rendering::Interoperability
