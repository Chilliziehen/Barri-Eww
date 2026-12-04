#pragma once

#include "BarriEww/Vulkan/RenderingCommandSink.hpp"

#include <cstdint>
#include <span>

namespace BarriEww {

/**
 * @note ThreadSafety: Borrows one command buffer; the sink is valid only while that buffer is in
 * the recording state on the owner thread.
 * Production command sink: forwards the three dispatched 0.2 commands to the real vkCmd* calls.
 */
class VkDeviceCommandSink final : public RenderingCommandSink {
public:
    explicit VkDeviceCommandSink(VkCommandBuffer commandBuffer)
        : m_command_buffer(commandBuffer) {
    }

    void cmdClearDepthStencilImage(VkImage image, VkImageLayout imageLayout, float depth,
                                   std::uint32_t stencil, VkImageAspectFlags aspectMask,
                                   std::uint32_t baseMipLevel, std::uint32_t mipLevelCount,
                                   std::uint32_t baseArrayLayer,
                                   std::uint32_t arrayLayerCount) noexcept override;

    void cmdClearColorImage(VkImage image, VkImageLayout imageLayout, const float* clearColor,
                            VkImageAspectFlags aspectMask, std::uint32_t baseMipLevel,
                            std::uint32_t mipLevelCount, std::uint32_t baseArrayLayer,
                            std::uint32_t arrayLayerCount) noexcept override;

    void cmdCopyImage(VkImage sourceImage, VkImageLayout sourceLayout,
                      VkImage destinationImage, VkImageLayout destinationLayout,
                      VkImageAspectFlags aspectMask, std::uint32_t sourceMipLevel,
                      std::uint32_t sourceBaseArrayLayer, std::uint32_t destinationMipLevel,
                      std::uint32_t destinationBaseArrayLayer, std::uint32_t layerCount,
                      VkExtent3D extent) noexcept override;

    void cmdTransitionImageLayout(VkImage image, VkImageLayout oldLayout,
                                  VkImageLayout newLayout, VkImageAspectFlags aspectMask,
                                  std::uint32_t baseMipLevel, std::uint32_t mipLevelCount,
                                  std::uint32_t baseArrayLayer,
                                  std::uint32_t arrayLayerCount) noexcept override;

    void cmdBeginRendering(const VkRenderingInfo& renderingInfo) noexcept override;

    void cmdEndRendering() noexcept override;

    void cmdBindGraphicsPipeline(VkPipeline pipeline) noexcept override;

    void cmdSetViewport(float x, float y, float width, float height, float minDepth,
                        float maxDepth) noexcept override;

    void cmdSetScissor(std::int32_t offsetX, std::int32_t offsetY, std::uint32_t width,
                       std::uint32_t height) noexcept override;

    void cmdDraw(std::uint32_t vertexCount, std::uint32_t instanceCount,
                 std::uint32_t firstVertex, std::uint32_t firstInstance) noexcept override;

    void cmdPushConstants(VkPipelineLayout pipelineLayout, VkShaderStageFlags stageMask,
                          std::uint32_t offset,
                          std::span<const std::byte> data) noexcept override;

    void cmdBindDescriptorSets(VkPipelineBindPoint bindPoint, VkPipelineLayout pipelineLayout,
                               VkDescriptorSet descriptorSet, std::uint32_t firstSet,
                               std::span<const std::uint32_t> dynamicOffsets) noexcept override;

private:
    VkCommandBuffer m_command_buffer;
};

} // namespace BarriEww
