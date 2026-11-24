#pragma once

#include "BarriEww/Vulkan/VulkanPipelineAllocator.hpp"

#include <expected>
#include <string_view>

namespace BarriEww {

/**
 * @note ThreadSafety: Borrows one logical device; every call runs on the owner thread.
 * Production pipeline backend issuing the real layout, shader module and graphics pipeline calls.
 */
class VkDevicePipelineBackend final : public VulkanPipelineBackend {
public:
    explicit VkDevicePipelineBackend(VkDevice logicalDevice)
        : m_logical_device(logicalDevice) {
    }

    [[nodiscard]] std::expected<VkPipelineLayout, std::string_view> createPipelineLayout(
        const VkPipelineLayoutCreateInfo& createInfo) override;

    [[nodiscard]] std::expected<VkShaderModule, std::string_view> createShaderModule(
        const VkShaderModuleCreateInfo& createInfo) override;

    [[nodiscard]] std::expected<VkPipeline, std::string_view> createGraphicsPipeline(
        const VkGraphicsPipelineCreateInfo& createInfo) override;

    void destroyPipeline(VkPipeline pipeline) noexcept override;

    void destroyPipelineLayout(VkPipelineLayout pipelineLayout) noexcept override;

    void destroyShaderModule(VkShaderModule shaderModule) noexcept override;

private:
    VkDevice m_logical_device;
};

} // namespace BarriEww
