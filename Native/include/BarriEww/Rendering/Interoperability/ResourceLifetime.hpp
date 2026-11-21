#pragma once

#include "BarriEww/Rendering/Foundation/ResourceHandle.hpp"
#include "BarriEww/Rendering/Graph/RenderingVocabulary.hpp"
#include "BarriEww/Rendering/Resources/ResourceUsage.hpp"

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one ResourceLifetime64 record: execution-order interval, required usages and
 * ownership flags.
 */
struct ResourceLifetime {
    Foundation::ResourceHandle m_resource_handle;
    std::int32_t m_first_execution_order_index = 0;
    std::int32_t m_last_execution_order_index = 0;
    std::uint64_t m_required_usage_mask = 0u;
    std::uint32_t m_flags = 0u;

    /**
     * @return bool Whether the interval and the ownership flags are coherent
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        if (!m_resource_handle.isValid()
            || (m_flags & ~(Graph::m_lifetime_flag_externally_owned
                    | Graph::m_lifetime_flag_exported)) != 0u) {
            return false;
        }
        if (m_required_usage_mask != 0u
            && !Resources::isKnownUsageMask(m_required_usage_mask)) {
            return false;
        }
        const bool isUnusedExport = m_first_execution_order_index == -1
            && m_last_execution_order_index == -1;
        if (isUnusedExport) {
            return isExported();
        }
        return m_first_execution_order_index >= 0
            && m_last_execution_order_index >= m_first_execution_order_index;
    }

    /**
     * @return bool Whether a graph output exports this resource
     */
    [[nodiscard]] constexpr bool isExported() const noexcept {
        return (m_flags & Graph::m_lifetime_flag_exported) != 0u;
    }

    /**
     * @return bool Whether the backing belongs to the host
     */
    [[nodiscard]] constexpr bool isExternallyOwned() const noexcept {
        return (m_flags & Graph::m_lifetime_flag_externally_owned) != 0u;
    }
};

} // namespace BarriEww::Rendering::Interoperability
