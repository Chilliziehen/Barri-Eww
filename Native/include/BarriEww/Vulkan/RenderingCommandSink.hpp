#pragma once

#include <cstddef>
#include <cstdint>
#include <memory>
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

    /**
     * @param VkImage image Image to overwrite
     * @param VkImageLayout imageLayout Layout the clear runs in
     * @param const float* clearColor Four RGBA clear values
     * @param VkImageAspectFlags aspectMask Cleared aspect (colour only)
     * @param std::uint32_t baseMipLevel First cleared mip
     * @param std::uint32_t mipLevelCount Cleared mip count
     * @param std::uint32_t baseArrayLayer First cleared layer
     * @param std::uint32_t arrayLayerCount Cleared layer count
     */
    virtual void cmdClearColorImage(VkImage image, VkImageLayout imageLayout,
                                    const float* clearColor, VkImageAspectFlags aspectMask,
                                    std::uint32_t baseMipLevel, std::uint32_t mipLevelCount,
                                    std::uint32_t baseArrayLayer,
                                    std::uint32_t arrayLayerCount) noexcept = 0;

    /**
     * @note ThreadSafety: Records one command; the sink owns the command buffer.
     * Copies one whole image region between two images, transitioning each into its transfer layout
     * and back to the declared layout, because callers keep their images in graph-visible layouts.
     *
     * @param VkImage sourceImage Image read from
     * @param VkImageLayout sourceLayout Layout the source must keep afterwards
     * @param VkImage destinationImage Image written to
     * @param VkImageLayout destinationLayout Layout the destination ends in
     * @param VkImageAspectFlags aspectMask Copied aspect
     * @param std::uint32_t sourceMipLevel Source mip level
     * @param std::uint32_t sourceBaseArrayLayer First source layer
     * @param std::uint32_t destinationMipLevel Destination mip level
     * @param std::uint32_t destinationBaseArrayLayer First destination layer
     * @param std::uint32_t layerCount Copied layer count
     * @param VkExtent3D extent Copied extent in texels
     */
    virtual void cmdCopyImage(VkImage sourceImage, VkImageLayout sourceLayout,
                              VkImage destinationImage, VkImageLayout destinationLayout,
                              VkImageAspectFlags aspectMask, std::uint32_t sourceMipLevel,
                              std::uint32_t sourceBaseArrayLayer,
                              std::uint32_t destinationMipLevel,
                              std::uint32_t destinationBaseArrayLayer, std::uint32_t layerCount,
                              VkExtent3D extent) noexcept = 0;

    /**
     * @param VkImage image Image whose layout changes
     * @param VkImageLayout oldLayout Layout the image is in, or VK_IMAGE_LAYOUT_UNDEFINED
     * @param VkImageLayout newLayout Layout it must be in afterwards
     * @param VkImageAspectFlags aspectMask Transitioned aspect
     * @param std::uint32_t baseMipLevel First transitioned mip
     * @param std::uint32_t mipLevelCount Transitioned mip count
     * @param std::uint32_t baseArrayLayer First transitioned layer
     * @param std::uint32_t arrayLayerCount Transitioned layer count
     */
    virtual void cmdTransitionImageLayout(VkImage image, VkImageLayout oldLayout,
                                          VkImageLayout newLayout,
                                          VkImageAspectFlags aspectMask,
                                          std::uint32_t baseMipLevel,
                                          std::uint32_t mipLevelCount,
                                          std::uint32_t baseArrayLayer,
                                          std::uint32_t arrayLayerCount) noexcept = 0;

    /**
     * @param VkRenderingInfo& renderingInfo Dynamic rendering instance to open
     */
    virtual void cmdBeginRendering(const VkRenderingInfo& renderingInfo) noexcept = 0;

    /**
     * Closes the dynamic rendering instance opened by cmdBeginRendering.
     */
    virtual void cmdEndRendering() noexcept = 0;

    /**
     * @param VkPipeline pipeline Graphics pipeline to bind, or VK_NULL_HANDLE to unbind
     */
    virtual void cmdBindGraphicsPipeline(VkPipeline pipeline) noexcept = 0;

    /**
     * @param float x Left edge in framebuffer coordinates
     * @param float y Top edge in framebuffer coordinates
     * @param float width Viewport width
     * @param float height Viewport height
     * @param float minDepth Minimum depth
     * @param float maxDepth Maximum depth
     */
    virtual void cmdSetViewport(float x, float y, float width, float height, float minDepth,
                                float maxDepth) noexcept = 0;

    /**
     * @param std::int32_t offsetX Scissor left edge
     * @param std::int32_t offsetY Scissor top edge
     * @param std::uint32_t width Scissor width
     * @param std::uint32_t height Scissor height
     */
    virtual void cmdSetScissor(std::int32_t offsetX, std::int32_t offsetY, std::uint32_t width,
                               std::uint32_t height) noexcept = 0;

    /**
     * @param std::uint32_t vertexCount Vertices to draw
     * @param std::uint32_t instanceCount Instances to draw
     * @param std::uint32_t firstVertex First vertex index
     * @param std::uint32_t firstInstance First instance index
     */
    virtual void cmdDraw(std::uint32_t vertexCount, std::uint32_t instanceCount,
                         std::uint32_t firstVertex, std::uint32_t firstInstance) noexcept = 0;

    virtual void cmdPushConstants(VkPipelineLayout pipelineLayout,
                                  VkShaderStageFlags stageMask, std::uint32_t offset,
                                  std::span<const std::byte> data) noexcept = 0;

    /**
     * @note ThreadSafety: Command thread, inside a command buffer.
     * Binds one descriptor set for the following draws or dispatches. Vulkan needs the pipeline
     * layout the set is compatible with; a null layout is not a legal substitute.
     *
     * @param VkPipelineBindPoint bindPoint Graphics or compute
     * @param VkPipelineLayout pipelineLayout Layout the set is compatible with
     * @param VkDescriptorSet descriptorSet Set to bind
     * @param std::uint32_t firstSet First set number the binding covers
     * @param std::span<const std::uint32_t> dynamicOffsets Dynamic offsets, in binding order
     */
    virtual void cmdBindDescriptorSets(VkPipelineBindPoint bindPoint,
                                       VkPipelineLayout pipelineLayout,
                                       VkDescriptorSet descriptorSet, std::uint32_t firstSet,
                                       std::span<const std::uint32_t> dynamicOffsets) noexcept = 0;
};

/**
 * @note ThreadSafety: Owned by one recorder; create runs per recorded batch.
 * Creates the sink of one command buffer. The production factory returns a VkDeviceCommandSink;
 * tests return a fake sink that records the calls.
 */
class RenderingCommandSinkFactory {
public:
    virtual ~RenderingCommandSinkFactory() = default;

    [[nodiscard]] virtual std::unique_ptr<RenderingCommandSink> create(
        VkCommandBuffer commandBuffer) = 0;
};

} // namespace BarriEww
