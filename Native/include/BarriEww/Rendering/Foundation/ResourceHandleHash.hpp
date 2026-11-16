#pragma once

#include "BarriEww/Rendering/Foundation/ResourceHandle.hpp"

#include <cstddef>

namespace BarriEww::Rendering::Foundation {

/**
 * @note ThreadSafety: Stateless hash functor; safe to call from any thread.
 * Hashes every identity field for in-process container bucketing only. The hash never becomes a
 * serialized identity and unordered containers still compare all fields for equality.
 */
struct ResourceHandleHash {
    /**
     * @param ResourceHandle resourceHandle Handle to hash
     * @return std::size_t Bucket index derived from all identity fields
     */
    [[nodiscard]] std::size_t operator()(const ResourceHandle& resourceHandle) const noexcept {
        std::size_t hashValue = static_cast<std::size_t>(resourceHandle.m_registry_identifier);
        hashValue ^= static_cast<std::size_t>(resourceHandle.m_slot_index) + 0x9e3779b97f4a7c15ULL
            + (hashValue << 6u) + (hashValue >> 2u);
        hashValue ^= static_cast<std::size_t>(resourceHandle.m_slot_generation)
            + 0x9e3779b97f4a7c15ULL + (hashValue << 6u) + (hashValue >> 2u);
        hashValue ^= static_cast<std::size_t>(resourceHandle.m_resource_kind)
            + 0x9e3779b97f4a7c15ULL + (hashValue << 6u) + (hashValue >> 2u);
        return hashValue;
    }
};

} // namespace BarriEww::Rendering::Foundation
