#pragma once

#include <cstdint>
#include <expected>
#include <string_view>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One host-visible staging allocation; the mapped pointer stays valid until destruction.
 */
struct VulkanStagingAllocation {
    VkBuffer m_buffer = VK_NULL_HANDLE;
    VkDeviceMemory m_memory = VK_NULL_HANDLE;
    void* m_mapped = nullptr;
    std::uint64_t m_byte_size = 0u;
};

/**
 * @note ThreadSafety: Owned by one recorder and used on the owner thread.
 * Device-level seam of upload recording: staging allocation plus the copy and barrier commands.
 * The production implementation issues the real calls; tests inject a fake that records the
 * command sequence and injects failures.
 */
class VulkanUploadBackend {
public:
    virtual ~VulkanUploadBackend() = default;

    [[nodiscard]] virtual std::expected<VulkanStagingAllocation, std::string_view>
    createStaging(std::uint64_t byteSize) = 0;

    virtual void writeStaging(const VulkanStagingAllocation& staging, std::uint64_t byteOffset,
                              const void* sourceBytes, std::uint64_t byteCount) noexcept = 0;

    virtual void destroyStaging(const VulkanStagingAllocation& staging) noexcept = 0;

    virtual void cmdStagingBarrier(VkCommandBuffer commandBuffer,
                                   VkBuffer stagingBuffer) noexcept = 0;

    virtual void cmdCopyBuffer(VkCommandBuffer commandBuffer, VkBuffer source,
                               VkBuffer destination, std::uint64_t sourceOffset,
                               std::uint64_t destinationOffset,
                               std::uint64_t byteCount) noexcept = 0;

    /**
     * @param std::uint32_t rowPitchBytes Row stride in bytes, as declared by the upload plan
     * @param std::uint32_t texelByteSize Byte size of one texel of the target format, so the
     *        backend can express the stride in texels as Vulkan requires
     */
    virtual void cmdCopyBufferToImage(VkCommandBuffer commandBuffer, VkBuffer source,
                                      VkImage destination, std::uint64_t sourceOffset,
                                      std::uint32_t rowPitchBytes,
                                      std::uint32_t texelByteSize, std::uint32_t imageHeight,
                                      std::uint32_t width,
                                      std::uint32_t height, std::uint32_t mipLevel,
                                      std::uint32_t arrayLayer) noexcept = 0;

    virtual void cmdImageBarrier(VkCommandBuffer commandBuffer, VkImage image,
                                 VkImageLayout oldLayout, VkImageLayout newLayout,
                                 std::uint32_t aspectMask, std::uint32_t mipLevel,
                                 std::uint32_t layerCount) noexcept = 0;
};

} // namespace BarriEww
