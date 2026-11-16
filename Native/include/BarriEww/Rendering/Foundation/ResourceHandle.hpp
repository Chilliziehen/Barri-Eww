#pragma once

#include "BarriEww/Rendering/Foundation/ResourceKind.hpp"

#include <cstdint>

namespace BarriEww::Rendering::Foundation {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Stable logical identity of one registered resource. It never owns device memory and stays
 * comparable after its slot is destroyed, while registry resolution must then fail.
 */
struct ResourceHandle {
    std::uint64_t m_registry_identifier = 0u;
    std::uint32_t m_slot_index = 0u;
    std::uint64_t m_slot_generation = 0u;
    ResourceKind m_resource_kind = ResourceKind::IMAGE;

    /**
     * @return bool Whether every identity field is inside its valid domain
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        return m_registry_identifier != 0u && m_slot_generation != 0u;
    }

    friend constexpr bool operator==(const ResourceHandle& leftHandle,
                                     const ResourceHandle& rightHandle) noexcept {
        return leftHandle.m_registry_identifier == rightHandle.m_registry_identifier
            && leftHandle.m_slot_index == rightHandle.m_slot_index
            && leftHandle.m_slot_generation == rightHandle.m_slot_generation
            && leftHandle.m_resource_kind == rightHandle.m_resource_kind;
    }

    friend constexpr bool operator!=(const ResourceHandle& leftHandle,
                                     const ResourceHandle& rightHandle) noexcept {
        return !(leftHandle == rightHandle);
    }
};

} // namespace BarriEww::Rendering::Foundation
