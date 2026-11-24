#include "BarriEww/Vulkan/VkDevicePipelineBackend.hpp"

namespace BarriEww {

std::expected<VkPipelineLayout, std::string_view>
VkDevicePipelineBackend::createPipelineLayout(const VkPipelineLayoutCreateInfo& createInfo) {
    VkPipelineLayout pipelineLayout = VK_NULL_HANDLE;
    if (vkCreatePipelineLayout(m_logical_device, &createInfo, nullptr, &pipelineLayout)
            != VK_SUCCESS
        || pipelineLayout == VK_NULL_HANDLE) {
        return std::unexpected("vkCreatePipelineLayout failed");
    }
    return pipelineLayout;
}

std::expected<VkShaderModule, std::string_view> VkDevicePipelineBackend::createShaderModule(
    const VkShaderModuleCreateInfo& createInfo) {
    VkShaderModule shaderModule = VK_NULL_HANDLE;
    if (vkCreateShaderModule(m_logical_device, &createInfo, nullptr, &shaderModule)
            != VK_SUCCESS
        || shaderModule == VK_NULL_HANDLE) {
        return std::unexpected("vkCreateShaderModule failed");
    }
    return shaderModule;
}

std::expected<VkPipeline, std::string_view> VkDevicePipelineBackend::createGraphicsPipeline(
    const VkGraphicsPipelineCreateInfo& createInfo) {
    VkPipeline pipeline = VK_NULL_HANDLE;
    if (vkCreateGraphicsPipelines(m_logical_device, VK_NULL_HANDLE, 1u, &createInfo, nullptr,
                                  &pipeline) != VK_SUCCESS
        || pipeline == VK_NULL_HANDLE) {
        return std::unexpected("vkCreateGraphicsPipelines failed");
    }
    return pipeline;
}

void VkDevicePipelineBackend::destroyPipeline(VkPipeline pipeline) noexcept {
    if (pipeline != VK_NULL_HANDLE) {
        vkDestroyPipeline(m_logical_device, pipeline, nullptr);
    }
}

void VkDevicePipelineBackend::destroyPipelineLayout(VkPipelineLayout pipelineLayout) noexcept {
    if (pipelineLayout != VK_NULL_HANDLE) {
        vkDestroyPipelineLayout(m_logical_device, pipelineLayout, nullptr);
    }
}

void VkDevicePipelineBackend::destroyShaderModule(VkShaderModule shaderModule) noexcept {
    if (shaderModule != VK_NULL_HANDLE) {
        vkDestroyShaderModule(m_logical_device, shaderModule, nullptr);
    }
}

} // namespace BarriEww
