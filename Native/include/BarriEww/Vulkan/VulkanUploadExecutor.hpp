#pragma once

#include "BarriEww/Vulkan/UploadExecutor.hpp"
#include "BarriEww/Vulkan/VulkanBackingAccess.hpp"
#include "BarriEww/Vulkan/VulkanCommandPool.hpp"
#include "BarriEww/Vulkan/VulkanUploadBackend.hpp"
#include "BarriEww/Vulkan/VulkanUploadRecorder.hpp"

#include <cstdint>
#include <memory>

namespace BarriEww {

/**
 * @note ThreadSafety: Owned by one runtime and used on the owner thread.
 * Production upload executor: records the plan through VulkanUploadRecorder inside a one-shot
 * command buffer, submits on the graphics queue, waits for the fence and only then destroys the
 * staging allocations. A failure releases staging immediately and never leaves recorded work in
 * flight.
 */
class VulkanUploadExecutor final : public UploadExecutor {
public:
    VulkanUploadExecutor(VulkanCommandBackend& commandBackend, VulkanUploadBackend& uploadBackend,
                         const VulkanBackingAccess& backingAccess,
                         std::uint32_t queueFamilyIndex, VkQueue queue);

    [[nodiscard]] std::expected<void, std::string_view> execute(
        const Rendering::Interoperability::UploadPlan& uploadPlan,
        std::span<const Rendering::Interoperability::FrameResourceEntry> entries,
        std::span<const std::byte> dataBytes,
        std::uint64_t timeoutNanoseconds) override;

private:
    VulkanCommandPool m_command_pool;
    VulkanUploadRecorder m_upload_recorder;
};

} // namespace BarriEww
