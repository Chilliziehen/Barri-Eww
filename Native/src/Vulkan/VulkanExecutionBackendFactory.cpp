#include "BarriEww/Vulkan/VulkanExecutionBackendFactory.hpp"

#include "BarriEww/Vulkan/VkDeviceCommandSink.hpp"

namespace BarriEww {

VulkanExecutionBackendFactory::VulkanExecutionBackendFactory(
    VulkanCommandBackend& commandBackend, const VulkanBackingAccess& backingAccess,
    VulkanDescriptorBackend& descriptorBackend, VulkanPipelineBackend& pipelineBackend,
    VkQueue queue, std::uint32_t queueFamilyIndex, std::uint64_t deviceGeneration)
    : m_command_backend(commandBackend),
      m_backing_access(backingAccess),
      m_descriptor_backend(descriptorBackend),
      m_pipeline_backend(pipelineBackend),
      m_queue(queue),
      m_queue_family_index(queueFamilyIndex),
      m_device_generation(deviceGeneration) {
}

std::expected<std::unique_ptr<Rendering::Interoperability::ExecutionBackend>, std::string_view>
VulkanExecutionBackendFactory::create(
    const Rendering::Interoperability::ExecutionBackendCreateRequest& request) {
    (void) request;
    return std::unexpected(
        "production execution backend assembly is not implemented yet: "
        "the per-execution recorder bundle is pending");
}

std::unique_ptr<RenderingCommandSink> VulkanExecutionBackendFactory::create(
    VkCommandBuffer commandBuffer) {
    return std::make_unique<VkDeviceCommandSink>(commandBuffer);
}

} // namespace BarriEww
