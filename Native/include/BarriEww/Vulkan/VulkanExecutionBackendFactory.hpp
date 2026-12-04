#pragma once

#include "BarriEww/Rendering/Interoperability/ExecutionBackendFactory.hpp"
#include "BarriEww/Vulkan/VulkanBackingAccess.hpp"
#include "BarriEww/Vulkan/VkDeviceScopeAttachmentFactory.hpp"
#include "BarriEww/Vulkan/VulkanImageStateCache.hpp"
#include "BarriEww/Vulkan/VulkanBatchCommandRecorder.hpp"
#include "BarriEww/Vulkan/VulkanCommandBackend.hpp"
#include "BarriEww/Vulkan/VulkanDescriptorAllocator.hpp"
#include "BarriEww/Vulkan/VulkanExecutionBackend.hpp"
#include "BarriEww/Vulkan/VulkanPipelineAllocator.hpp"
#include "BarriEww/Vulkan/VulkanSamplerBackend.hpp"
#include "BarriEww/Vulkan/VulkanSlotResolver.hpp"

#include <cstdint>
#include <expected>
#include <memory>
#include <string_view>

namespace BarriEww {

/**
 * @note ThreadSafety: Installed once per runtime; create runs on the owner thread.
 * Production factory composing the device command path with the batch recorder. The created
 * backend owns the frame table reference, a deep copy of the enqueue sections, its allocators, its
 * slot objects and its recorder, so nothing outlives the request buffers. Missing frame table or
 * enqueue sections are reported instead of accepting work that would be skipped.
 */
class VulkanExecutionBackendFactory final
    : public Rendering::Interoperability::ExecutionBackendFactory,
      public RenderingCommandSinkFactory {
public:
    VulkanExecutionBackendFactory(VulkanCommandBackend& commandBackend,
                                  const VulkanBackingAccess& backingAccess,
                                  VulkanDescriptorBackend& descriptorBackend,
                                  VulkanSamplerBackend& samplerBackend,
                                  VulkanPipelineBackend& pipelineBackend, VkQueue queue,
                                  std::uint32_t queueFamilyIndex,
                                  std::uint64_t deviceGeneration,
                                  VulkanImageStateCache* stateCache = nullptr);

    [[nodiscard]] std::expected<std::unique_ptr<Rendering::Interoperability::ExecutionBackend>,
                                std::string_view>
    create(const Rendering::Interoperability::ExecutionBackendCreateRequest& request) override;

    [[nodiscard]] std::unique_ptr<RenderingCommandSink> create(
        VkCommandBuffer commandBuffer) override;

    /**
     * @note ThreadSafety: Owner thread, before the first create call.
     * Replaces the sink factory the bundle uses. The production path keeps the default (real
     * VkDeviceCommandSink); tests inject a fake sink so no Vulkan call ever runs.
     *
     * @param RenderingCommandSinkFactory* sinkFactory Borrowed factory, or null for the default
     */
    void setSinkFactory(RenderingCommandSinkFactory* sinkFactory) noexcept;

private:
    VulkanCommandBackend& m_command_backend;
    const VulkanBackingAccess& m_backing_access;
    VulkanDescriptorBackend& m_descriptor_backend;
    VulkanSamplerBackend& m_sampler_backend;
    VulkanPipelineBackend& m_pipeline_backend;
    VkQueue m_queue;
    std::uint32_t m_queue_family_index;
    std::uint64_t m_device_generation;
    RenderingCommandSinkFactory* m_sink_factory = nullptr;
    std::unique_ptr<VkDeviceScopeAttachmentFactory> m_attachment_factory;
    VulkanImageStateCache* m_state_cache;
};

} // namespace BarriEww
