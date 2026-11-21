#pragma once

#include "BarriEww/Rendering/Foundation/ResourceHandle.hpp"
#include "BarriEww/Rendering/Foundation/ResourceRange.hpp"
#include "BarriEww/Rendering/Graph/RenderingVocabulary.hpp"
#include "BarriEww/Rendering/Resources/ResourceUsage.hpp"

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one Synchronization128 record: two endpoints, the ranges and hazard bits.
 */
struct SynchronizationRequirement {
    std::uint64_t m_source_pass_identifier = 0u;
    std::uint64_t m_destination_pass_identifier = 0u;
    Foundation::ResourceHandle m_resource_handle;
    Foundation::ResourceRange m_resource_range;
    std::uint64_t m_source_usage_mask = 0u;
    std::uint64_t m_destination_usage_mask = 0u;
    std::uint32_t m_hazard_mask = 0u;

    /**
     * @return bool Whether the endpoints, the range and the hazard bits are coherent
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        if (m_source_pass_identifier == 0u && m_destination_pass_identifier == 0u) {
            return false;
        }
        if (m_source_pass_identifier != 0u
            && m_source_pass_identifier == m_destination_pass_identifier) {
            return false;
        }
        if (!m_resource_handle.isValid() || !m_resource_range.isValid()) {
            return false;
        }
        if (m_hazard_mask == 0u
            || (m_hazard_mask & ~Graph::m_all_hazard_bits) != 0u) {
            return false;
        }
        return (m_source_usage_mask == 0u
                || Resources::isKnownUsageMask(m_source_usage_mask))
            && (m_destination_usage_mask == 0u
                || Resources::isKnownUsageMask(m_destination_usage_mask));
    }
};

} // namespace BarriEww::Rendering::Interoperability
