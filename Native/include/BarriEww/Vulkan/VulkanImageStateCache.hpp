#pragma once

#include <cstdint>
#include <map>
#include <optional>
#include <utility>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Owned by one runtime and touched on its recording thread.
 * Layout each attachment backing is in after the work recorded so far. It lives with the runtime
 * rather than one execution, so a later frame that loads a persisted backing starts from the layout
 * the previous frame left it in instead of guessing.
 */
class VulkanImageStateCache {
public:
    struct Key {
        std::uint64_t m_backing_identifier = 0u;
        std::uint32_t m_aspect_mask = 0u;
    };

    /**
     * @param std::uint64_t backingIdentifier Frame backing identity
     * @param std::uint32_t aspectMask Image aspect
     * @return std::optional<VkImageLayout> Recorded layout, or nullopt when the backing was never
     *         recorded
     */
    [[nodiscard]] std::optional<VkImageLayout> find(std::uint64_t backingIdentifier,
                                                    std::uint32_t aspectMask) const noexcept {
        const auto entry = m_layouts.find(Key{backingIdentifier, aspectMask});
        if (entry == m_layouts.end()) {
            return std::nullopt;
        }
        return entry->second;
    }

    /**
     * @param std::uint64_t backingIdentifier Frame backing identity
     * @param std::uint32_t aspectMask Image aspect
     * @param VkImageLayout layout Layout the backing is in now
     */
    void record(std::uint64_t backingIdentifier, std::uint32_t aspectMask,
                VkImageLayout layout) noexcept {
        m_layouts[Key{backingIdentifier, aspectMask}] = layout;
    }

    /**
     * @param std::uint64_t backingIdentifier Backing whose state must be forgotten
     */
    void forget(std::uint64_t backingIdentifier) noexcept {
        for (auto entry = m_layouts.begin(); entry != m_layouts.end();) {
            if (entry->first.m_backing_identifier == backingIdentifier) {
                entry = m_layouts.erase(entry);
            } else {
                ++entry;
            }
        }
    }

private:
    struct KeyLess {
        bool operator()(const Key& left, const Key& right) const noexcept {
            if (left.m_backing_identifier != right.m_backing_identifier) {
                return left.m_backing_identifier < right.m_backing_identifier;
            }
            return left.m_aspect_mask < right.m_aspect_mask;
        }
    };

    std::map<Key, VkImageLayout, KeyLess> m_layouts;
};

} // namespace BarriEww
