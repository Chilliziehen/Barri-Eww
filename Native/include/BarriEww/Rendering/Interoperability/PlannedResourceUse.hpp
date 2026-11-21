#pragma once

#include "BarriEww/Rendering/Foundation/AccessMode.hpp"
#include "BarriEww/Rendering/Foundation/ResourceHandle.hpp"
#include "BarriEww/Rendering/Foundation/ResourceRange.hpp"
#include "BarriEww/Rendering/Graph/RenderingVocabulary.hpp"
#include "BarriEww/Rendering/Resources/ResourceUsage.hpp"

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one PlannedResourceUse128 record with its read and write usage masks.
 */
struct PlannedResourceUse {
    std::uint64_t m_pass_identifier = 0u;
    Foundation::ResourceHandle m_resource_handle;
    Foundation::ResourceRange m_resource_range;
    Foundation::AccessMode m_access_mode = Foundation::AccessMode::READ;
    Graph::InitializationAction m_initialization_action = Graph::InitializationAction::NONE;
    Graph::WriteCoverage m_write_coverage = Graph::WriteCoverage::FULL_RANGE;
    Graph::ResourceStorePolicy m_store_policy = Graph::ResourceStorePolicy::STORE;
    std::uint64_t m_read_usage_mask = 0u;
    std::uint64_t m_write_usage_mask = 0u;

    /**
     * @return bool Whether the identity, the range and both usage masks are usable
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        if (m_pass_identifier == 0u || !m_resource_handle.isValid()
            || !m_resource_range.isValid()) {
            return false;
        }
        if ((m_read_usage_mask | m_write_usage_mask) == 0u) {
            return false;
        }
        return (m_read_usage_mask == 0u || Resources::isKnownUsageMask(m_read_usage_mask))
            && (m_write_usage_mask == 0u || Resources::isKnownUsageMask(m_write_usage_mask));
    }
};

} // namespace BarriEww::Rendering::Interoperability
