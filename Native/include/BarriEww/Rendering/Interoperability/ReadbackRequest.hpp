#pragma once

#include "BarriEww/Rendering/Interoperability/RenderingProtocol.hpp"

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one ReadbackRequest48 record. The output name stays in DATA_BYTES and the
 * readback offset is relative to the declared output range, never to the allocation start.
 */
struct ReadbackRequest {
    std::uint64_t m_output_name_blob_relative_offset = 0u;
    std::uint32_t m_output_name_byte_count = 0u;
    std::uint64_t m_readback_byte_offset = 0u;
    std::uint32_t m_readback_byte_count = 0u;

    /**
     * @return bool Whether the name and the readback range are non-empty and bounded
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        return m_output_name_byte_count != 0u
            && m_output_name_byte_count <= RenderingProtocol::m_output_name_maximum_byte_count
            && m_readback_byte_count != 0u;
    }
};

} // namespace BarriEww::Rendering::Interoperability
