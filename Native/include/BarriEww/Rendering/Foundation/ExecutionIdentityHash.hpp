#pragma once

#include "BarriEww/Rendering/Foundation/ExecutionIdentity.hpp"

#include <cstddef>

namespace BarriEww::Rendering::Foundation {

/**
 * @note ThreadSafety: Stateless hash functor; safe to call from any thread.
 * Hashes every field of an execution identity for in-process buckets only.
 */
struct ExecutionIdentityHash {
    /**
     * @param ExecutionIdentity executionIdentity Identity to hash
     * @return std::size_t Bucket index derived from all identity fields
     */
    [[nodiscard]] std::size_t operator()(const ExecutionIdentity& executionIdentity) const
        noexcept {
        std::size_t hashValue = static_cast<std::size_t>(executionIdentity.m_graph_identifier);
        hashValue ^= static_cast<std::size_t>(executionIdentity.m_definition_revision)
            + 0x9e3779b97f4a7c15ULL + (hashValue << 6u) + (hashValue >> 2u);
        hashValue ^= static_cast<std::size_t>(executionIdentity.m_execution_sequence)
            + 0x9e3779b97f4a7c15ULL + (hashValue << 6u) + (hashValue >> 2u);
        hashValue ^= static_cast<std::size_t>(executionIdentity.m_view_identifier)
            + 0x9e3779b97f4a7c15ULL + (hashValue << 6u) + (hashValue >> 2u);
        return hashValue;
    }
};

} // namespace BarriEww::Rendering::Foundation
