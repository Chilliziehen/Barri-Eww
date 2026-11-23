#pragma once

#include "BarriEww/Rendering/Foundation/ResourceHandle.hpp"
#include "BarriEww/Rendering/Foundation/ResourceRange.hpp"

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one ResourceSlot96 record: a frame-table entry with its view contract.
 */
struct ResourceSlot {
    Foundation::ResourceHandle m_resource_handle;
    Foundation::ResourceRange m_resource_range;
    std::uint32_t m_view_format = 0u;
    std::uint32_t m_view_kind = 0u;
    std::uint64_t m_table_entry_identifier = 0u;

    /**
     * @return bool Whether the view kind matches the handle kind and the entry is identified
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        if (!m_resource_handle.isValid() || !m_resource_range.isValid()
            || m_table_entry_identifier == 0u) {
            return false;
        }
        if (m_view_kind == 1u) {
            return m_resource_handle.m_resource_kind == Foundation::ResourceKind::BUFFER
                && m_resource_range.isBufferRange();
        }
        return m_view_kind >= 2u && m_view_kind <= 7u
            && m_resource_handle.m_resource_kind == Foundation::ResourceKind::IMAGE
            && m_resource_range.isImageRange();
    }
};

} // namespace BarriEww::Rendering::Interoperability
