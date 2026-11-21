#pragma once

#include "BarriEww/Rendering/Foundation/ResourceHandle.hpp"
#include "BarriEww/Rendering/Foundation/ResourceRange.hpp"
#include "BarriEww/Rendering/Graph/RenderingVocabulary.hpp"

#include <array>
#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one PassAttachment128 record: slot, load/store contract and clear values.
 */
struct PassAttachmentDescription {
    static constexpr std::int32_t m_depth_stencil_slot = -1;

    std::uint64_t m_pass_identifier = 0u;
    Foundation::ResourceHandle m_resource_handle;
    Foundation::ResourceRange m_resource_range;
    std::int32_t m_attachment_slot = 0;
    Graph::AttachmentLoadPolicy m_load_policy = Graph::AttachmentLoadPolicy::LOAD;
    Graph::ResourceStorePolicy m_store_policy = Graph::ResourceStorePolicy::STORE;
    Graph::WriteCoverage m_write_coverage = Graph::WriteCoverage::FULL_RANGE;
    std::array<float, 4> m_clear_values{0.0f, 0.0f, 0.0f, 0.0f};
    std::uint64_t m_scope_identifier = 0u;
    std::uint32_t m_clear_stencil = 0u;
    bool m_is_read_only = false;

    /**
     * @return bool Whether the slot, the resource and the read-only combination are coherent
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        if (m_pass_identifier == 0u || m_scope_identifier == 0u
            || !m_resource_handle.isValid() || !m_resource_range.isValid()
            || m_attachment_slot < m_depth_stencil_slot) {
            return false;
        }
        if (m_is_read_only) {
            return m_attachment_slot == m_depth_stencil_slot
                && m_load_policy == Graph::AttachmentLoadPolicy::LOAD
                && m_store_policy == Graph::ResourceStorePolicy::STORE
                && m_write_coverage == Graph::WriteCoverage::NO_DEFINED_CONTENT
                && m_clear_values[0] == 0.0f && m_clear_values[1] == 0.0f
                && m_clear_values[2] == 0.0f && m_clear_values[3] == 0.0f
                && m_clear_stencil == 0u;
        }
        return true;
    }

    /**
     * @return bool Whether this slot is the depth/stencil slot
     */
    [[nodiscard]] constexpr bool isDepthStencilSlot() const noexcept {
        return m_attachment_slot == m_depth_stencil_slot;
    }
};

} // namespace BarriEww::Rendering::Interoperability
