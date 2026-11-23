#pragma once

#include "BarriEww/Rendering/Interoperability/ResourceDriver.hpp"
#include "BarriEww/Vulkan/VulkanBackingAccess.hpp"
#include "BarriEww/Vulkan/VulkanBufferAllocator.hpp"
#include "BarriEww/Vulkan/VulkanImageAllocator.hpp"

#include <cstdint>
#include <expected>
#include <string_view>
#include <optional>
#include <unordered_map>

namespace BarriEww {

/**
 * @note ThreadSafety: Owned by one runtime and used on its owner thread.
 * Real resource driver: turns neutral allocation requests into backings through the attached
 * Vulkan buffer allocator. Buffer creation cleans up the buffer and its memory on every failure
 * path; image allocation is not implemented yet and is reported instead of faked.
 */
class VulkanResourceDriver final
    : public Rendering::Interoperability::ResourceDriver,
      public VulkanBackingAccess {
public:
    explicit VulkanResourceDriver(VulkanBufferAllocator& bufferAllocator)
        : m_buffer_allocator(bufferAllocator), m_image_allocator(nullptr) {
    }

    VulkanResourceDriver(VulkanBufferAllocator& bufferAllocator,
                         VulkanImageAllocator& imageAllocator)
        : m_buffer_allocator(bufferAllocator), m_image_allocator(&imageAllocator) {
    }

    [[nodiscard]] std::expected<DriverBacking, std::string_view> createBuffer(
        const BufferAllocationRequest& request) override;

    [[nodiscard]] std::expected<DriverBacking, std::string_view> createImage(
        const ImageAllocationRequest& request) override;

    void destroyBacking(std::uint64_t backingIdentifier) noexcept override;

    /**
     * @param std::uint64_t backingIdentifier Backing to look up
     * @return bool Whether the backing is a live buffer allocation
     */
    [[nodiscard]] bool containsBacking(std::uint64_t backingIdentifier) const noexcept;

    [[nodiscard]] std::optional<VulkanBufferHandles> getBuffer(
        std::uint64_t backingIdentifier) const noexcept override;

    [[nodiscard]] std::optional<VulkanImageHandles> getImage(
        std::uint64_t backingIdentifier) const noexcept override;

private:
    struct BufferBacking {
        VkBuffer m_buffer = VK_NULL_HANDLE;
        VkDeviceMemory m_memory = VK_NULL_HANDLE;
        std::uint64_t m_byte_size = 0u;
    };

    struct ImageBacking {
        VkImage m_image = VK_NULL_HANDLE;
        VkDeviceMemory m_memory = VK_NULL_HANDLE;
    };

    VulkanBufferAllocator& m_buffer_allocator;
    VulkanImageAllocator* m_image_allocator;
    std::unordered_map<std::uint64_t, ImageBacking> m_image_backings;
    std::unordered_map<std::uint64_t, BufferBacking> m_buffer_backings;
    std::uint64_t m_next_backing_identifier = 1u;
};

} // namespace BarriEww
