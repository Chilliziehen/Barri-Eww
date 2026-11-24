#pragma once

#include "BarriEww/Vulkan/VulkanPipelineMapping.hpp"

#include <array>
#include <cstdint>
#include <expected>
#include <string_view>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Owned by one allocator and used on the owner thread.
 * Device-level seam of pipeline creation. The production implementation issues the real calls;
 * tests inject a fake that captures every create info and injects failures.
 */
class VulkanPipelineBackend {
public:
    virtual ~VulkanPipelineBackend() = default;

    [[nodiscard]] virtual std::expected<VkPipelineLayout, std::string_view> createPipelineLayout(
        const VkPipelineLayoutCreateInfo& createInfo) = 0;

    [[nodiscard]] virtual std::expected<VkShaderModule, std::string_view> createShaderModule(
        const VkShaderModuleCreateInfo& createInfo) = 0;

    [[nodiscard]] virtual std::expected<VkPipeline, std::string_view> createGraphicsPipeline(
        const VkGraphicsPipelineCreateInfo& createInfo) = 0;

    virtual void destroyPipeline(VkPipeline pipeline) noexcept = 0;

    virtual void destroyPipelineLayout(VkPipelineLayout pipelineLayout) noexcept = 0;

    virtual void destroyShaderModule(VkShaderModule shaderModule) noexcept = 0;
};

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Owned handles of one created graphics pipeline.
 */
struct VulkanPipelineHandles {
    VkShaderModule m_vertex_shader = VK_NULL_HANDLE;
    VkShaderModule m_fragment_shader = VK_NULL_HANDLE;
    VkPipelineLayout m_layout = VK_NULL_HANDLE;
    VkPipeline m_pipeline = VK_NULL_HANDLE;
};

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Neutral description of one graphics pipeline plus the already-created layout and shader modules.
 */
struct VulkanGraphicsPipelineRequest {
    VkPipelineLayout m_layout = VK_NULL_HANDLE;
    VkShaderModule m_vertex_shader = VK_NULL_HANDLE;
    VkShaderModule m_fragment_shader = VK_NULL_HANDLE;
    std::uint32_t m_topology_code = 4u;
    std::uint32_t m_cull_mode_code = 3u;
    std::uint32_t m_front_face_code = 1u;
    std::uint32_t m_depth_compare_code = 4u;
    bool m_depth_test_enabled = true;
    bool m_depth_write_enabled = true;
    std::uint32_t m_sample_count = 1u;
    VkFormat m_depth_format = VK_FORMAT_UNDEFINED;
    std::array<VkFormat, 8> m_color_formats{};
    std::uint32_t m_color_format_count = 0u;
    std::uint32_t m_blend_preset_code = 0u;
    std::uint32_t m_dynamic_state_mask = 0u;
};

/**
 * @note ThreadSafety: Owned by one runtime and used on the owner thread.
 * Creates the pipeline layout (descriptor set layout + optional push constant range) and the
 * graphics pipeline through the attached backend, using dynamic rendering instead of render passes.
 * Shader modules are created from owned SPIR-V words; every failure destroys exactly the objects
 * created so far.
 */
class VulkanPipelineAllocator {
public:
    explicit VulkanPipelineAllocator(VulkanPipelineBackend& backend) : m_backend(backend) {
    }

    /**
     * @param VkDescriptorSetLayout setLayout Descriptor set layout, or VK_NULL_HANDLE
     * @param std::uint32_t pushConstantByteCount Push constant range size, or zero
     * @param std::uint32_t pushConstantStageMask Neutral stage bits of the range
     * @return std::expected<VkPipelineLayout, std::string_view> Layout, or a stable reason
     */
    [[nodiscard]] std::expected<VkPipelineLayout, std::string_view> createLayout(
        VkDescriptorSetLayout setLayout, std::uint32_t pushConstantByteCount,
        std::uint32_t pushConstantStageMask);

    /**
     * @param const std::uint32_t* spirvWords Vertex SPIR-V words, or null
     * @param std::size_t vertexWordCount Vertex word count
     * @param const std::uint32_t* fragmentSpirvWords Fragment SPIR-V words, or null
     * @param std::size_t fragmentWordCount Fragment word count
     * @param VulkanGraphicsPipelineRequest& request Remaining pipeline state
     * @return std::expected<VulkanPipelineHandles, std::string_view> Created handles, or a stable
     *         reason after a full rollback
     */
    [[nodiscard]] std::expected<VulkanPipelineHandles, std::string_view> createGraphicsPipeline(
        const std::uint32_t* spirvWords, std::size_t vertexWordCount,
        const std::uint32_t* fragmentSpirvWords, std::size_t fragmentWordCount,
        const VulkanGraphicsPipelineRequest& request);

    /**
     * @param VkPipelineLayout pipelineLayout Layout to destroy
     */
    void destroyLayout(VkPipelineLayout pipelineLayout) noexcept;

    /**
     * @param VulkanPipelineHandles& handles Handles to destroy
     */
    void release(VulkanPipelineHandles& handles) noexcept;

private:
    VulkanPipelineBackend& m_backend;
};

} // namespace BarriEww
