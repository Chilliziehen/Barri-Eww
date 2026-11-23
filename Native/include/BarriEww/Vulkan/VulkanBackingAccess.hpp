#pragma once

#include <cstdint>
#include <optional>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Borrowed handles of one buffer backing. They stay valid while the frame table lives.
 */
struct VulkanBufferHandles {
    VkBuffer m_buffer = VK_NULL_HANDLE;
    VkDeviceMemory m_memory = VK_NULL_HANDLE;
    std::uint64_t m_byte_size = 0u;
};

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Borrowed handles of one image backing.
 */
struct VulkanImageHandles {
    VkImage m_image = VK_NULL_HANDLE;
    VkDeviceMemory m_memory = VK_NULL_HANDLE;
};

/**
 * @note ThreadSafety: Read-only lookups on the runtime owner thread.
 * Read-only access to the physical backings of one frame table. Recording code uses it to resolve
 * logical handles to backend objects; it never takes ownership.
 */
class VulkanBackingAccess {
public:
    virtual ~VulkanBackingAccess() = default;

    [[nodiscard]] virtual std::optional<VulkanBufferHandles> getBuffer(
        std::uint64_t backingIdentifier) const noexcept = 0;

    [[nodiscard]] virtual std::optional<VulkanImageHandles> getImage(
        std::uint64_t backingIdentifier) const noexcept = 0;
};

} // namespace BarriEww
