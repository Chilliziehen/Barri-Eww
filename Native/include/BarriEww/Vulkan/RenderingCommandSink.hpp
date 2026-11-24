#pragma once

#include <cstddef>
#include <cstdint>
#include <span>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Owned by one dispatcher and used on the recording thread.
 * Receives the backend calls of the 0.2 command dispatch. The production sink forwards to vkCmd*;
 * tests inject a fake sink that records every argument without a GPU.
 */
class RenderingCommandSink {
public:
    virtual ~RenderingCommandSink() = default;

    virtual void cmdClearDepthStencilImage(VkImage image, VkImageLayout imageLayout,
                                           float depth, std::uint32_t stencil,
                                           VkImageAspectFlags aspectMask,
                                           std::uint32_t baseMipLevel,
                                           std::uint32_t mipLevelCount,
                                           std::uint32_t baseArrayLayer,
                                           std::uint32_t arrayLayerCount) noexcept = 0;

    virtual void cmdPushConstants(VkPipelineLayout pipelineLayout,
                                  VkShaderStageFlags stageMask, std::uint32_t offset,
                                  std::span<const std::byte> data) noexcept = 0;

    virtual void cmdBindDescriptorSets(VkPipelineBindPoint bindPoint,
                                       VkDescriptorSet descriptorSet, std::uint32_t firstSet,
                                       std::span<const std::uint32_t> dynamicOffsets) noexcept = 0;
};

} // namespace BarriEww
