#pragma once

#include "BarriEww/CommandStream/CommandStreamBufferMemoryKind.hpp"
#include "BarriEww/Rendering/Resources/ResourceUsage.hpp"

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one BufferDescription32 record. The memory kind keeps its neutral value;
 * an absent placement is only legal for a borrowed entry, which the cross-table validation checks.
 */
struct BufferDescription {
    std::uint64_t m_byte_size = 0u;
    std::uint64_t m_alignment = 0u;
    std::uint64_t m_usage_mask = 0u;
    CommandStreamBufferMemoryKind m_memory_kind = CommandStreamBufferMemoryKind::None;

    /**
     * @return bool Whether the size, alignment and usages are usable
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        if (m_byte_size == 0u || m_alignment == 0u
            || (m_alignment & (m_alignment - 1u)) != 0u) {
            return false;
        }
        return Resources::isKnownUsageMask(m_usage_mask);
    }
};

} // namespace BarriEww::Rendering::Interoperability
