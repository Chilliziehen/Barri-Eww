#pragma once

#include "BarriEww/Vulkan/VulkanBufferMapping.hpp"
#include "BarriEww/Vulkan/VulkanUploadBackend.hpp"

#include <cstdint>
#include <expected>
#include <string_view>

namespace BarriEww {

/**
 * @note ThreadSafety: Borrows one logical device; every call runs on the owner thread.
 * Production upload backend: host-visible coherent staging buffers with a persistent mapping and
 * the real copy and barrier commands. Staging memory is never device-local and is destroyed as soon
 * as the caller releases it.
 */
class VkDeviceUploadBackend final : public VulkanUploadBackend {
public:
    VkDeviceUploadBackend(VkPhysicalDevice physicalDevice, VkDevice logicalDevice);

    [[nodiscard]] std::expected<VulkanStagingAllocation, std::string_view> createStaging(
        std::uint64_t byteSize) override;

    void writeStaging(const VulkanStagingAllocation& staging, std::uint64_t byteOffset,
                      const void* sourceBytes, std::uint64_t byteCount) noexcept override;

    void destroyStaging(const VulkanStagingAllocation& staging) noexcept override;

    void cmdStagingBarrier(VkCommandBuffer commandBuffer,
                           VkBuffer stagingBuffer) noexcept override;

    void cmdCopyBuffer(VkCommandBuffer commandBuffer, VkBuffer source, VkBuffer destination,
                       std::uint64_t sourceOffset, std::uint64_t destinationOffset,
                       std::uint64_t byteCount) noexcept override;

    void cmdCopyBufferToImage(VkCommandBuffer commandBuffer, VkBuffer source,
                              VkImage destination, std::uint64_t sourceOffset,
                              std::uint32_t rowPitchBytes, std::uint32_t texelByteSize,
                              std::uint32_t imageHeight,
                              std::uint32_t width, std::uint32_t height,
                              std::uint32_t mipLevel, std::uint32_t arrayLayer) noexcept override;

    void cmdImageBarrier(VkCommandBuffer commandBuffer, VkImage image,
                         VkImageLayout oldLayout, VkImageLayout newLayout,
                         std::uint32_t aspectMask, std::uint32_t mipLevel,
                         std::uint32_t layerCount) noexcept override;

private:
    VkPhysicalDevice m_physical_device;
    VkDevice m_logical_device;
    VkPhysicalDeviceMemoryProperties m_memory_properties{};
};

} // namespace BarriEww
