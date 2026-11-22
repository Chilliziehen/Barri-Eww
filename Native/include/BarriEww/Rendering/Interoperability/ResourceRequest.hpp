#pragma once

#include "BarriEww/Rendering/Foundation/ResourceHandle.hpp"
#include "BarriEww/Rendering/Interoperability/PlanWindow.hpp"
#include "BarriEww/Rendering/Resources/ResourceOwnership.hpp"

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one ResourceRequest96 record: the logical leaf, its published versions and
 * the windows into the description, range and completion tables of the same request.
 */
struct ResourceRequestDescription {
    Foundation::ResourceHandle m_resource_handle;
    std::uint64_t m_description_revision = 0u;
    std::uint64_t m_content_version = 0u;
    std::uint32_t m_description_kind = 0u;
    Resources::ResourceOwnership m_ownership = Resources::ResourceOwnership::TRANSIENT;
    std::uint64_t m_description_index = 0u;
    PlanWindow m_initial_range_window;
    PlanWindow m_producer_completion_window;
    std::uint64_t m_external_registration_token = 0u;

    /**
     * @return bool Whether the identity, versions and ownership are coherent
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        const bool isImageOrBuffer = m_resource_handle.m_resource_kind
                == Foundation::ResourceKind::IMAGE
            || m_resource_handle.m_resource_kind == Foundation::ResourceKind::BUFFER;
        if (!m_resource_handle.isValid() || !isImageOrBuffer
            || m_description_revision == 0u || m_content_version == 0u) {
            return false;
        }
        const std::uint32_t expectedKind = m_resource_handle.m_resource_kind
                == Foundation::ResourceKind::IMAGE ? 1u : 2u;
        if (m_description_kind != expectedKind) {
            return false;
        }
        const bool isBorrowed = m_ownership == Resources::ResourceOwnership::BORROWED;
        return isBorrowed ? m_external_registration_token != 0u
                          : m_external_registration_token == 0u;
    }
};

} // namespace BarriEww::Rendering::Interoperability
