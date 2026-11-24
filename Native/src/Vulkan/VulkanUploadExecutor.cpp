#include "BarriEww/Vulkan/VulkanUploadExecutor.hpp"

namespace BarriEww {

VulkanUploadExecutor::VulkanUploadExecutor(VulkanCommandBackend& commandBackend,
                                           VulkanUploadBackend& uploadBackend,
                                           const VulkanBackingAccess& backingAccess,
                                           std::uint32_t queueFamilyIndex, VkQueue queue)
    : m_command_pool(commandBackend, queueFamilyIndex, queue),
      m_upload_recorder(uploadBackend, backingAccess) {
}

std::expected<void, std::string_view> VulkanUploadExecutor::execute(
    const Rendering::Interoperability::UploadPlan& uploadPlan,
    std::span<const Rendering::Interoperability::FrameResourceEntry> entries,
    std::span<const std::byte> dataBytes, std::uint64_t timeoutNanoseconds) {
    const auto result = m_command_pool.execute(
        [this, &uploadPlan, entries, dataBytes](VkCommandBuffer commandBuffer) {
            return m_upload_recorder.record(commandBuffer, uploadPlan, entries, dataBytes);
        },
        timeoutNanoseconds);
    m_upload_recorder.releaseStaging();
    return result;
}

} // namespace BarriEww
