#pragma once

#include "BarriEww/Rendering/Interoperability/FrameResourceTable.hpp"
#include "BarriEww/Rendering/Interoperability/UploadPlan.hpp"
#include "BarriEww/Vulkan/VulkanBackingAccess.hpp"
#include "BarriEww/Vulkan/VulkanUploadBackend.hpp"

#include <cstddef>
#include <expected>
#include <span>
#include <string_view>
#include <vector>

namespace BarriEww {

/**
 * @note ThreadSafety: Owned by one runtime and used on the owner thread; one submission at a time.
 * Records the upload plan into a command buffer: one staging allocation per operation, host writes
 * into that staging, a staging barrier, then either a buffer copy or an image copy wrapped in
 * layout transitions. Staging allocations live until releaseStaging() so the caller can destroy
 * them after the submission completes; a failed record releases them immediately.
 */
class VulkanUploadRecorder {
public:
    VulkanUploadRecorder(VulkanUploadBackend& uploadBackend,
                         const VulkanBackingAccess& backingAccess)
        : m_upload_backend(uploadBackend), m_backing_access(backingAccess) {
    }

    /**
     * @param VkCommandBuffer commandBuffer Recording buffer in the recording state
     * @param UploadPlan& uploadPlan Plan to record
     * @param std::span<const Rendering::Interoperability::FrameResourceEntry> entries Frame table
     * @param std::span<const std::byte> dataBytes Owned request payload
     * @return std::expected<void, std::string_view> Success, or the first failing step
     */
    [[nodiscard]] std::expected<void, std::string_view> record(
        VkCommandBuffer commandBuffer,
        const Rendering::Interoperability::UploadPlan& uploadPlan,
        std::span<const Rendering::Interoperability::FrameResourceEntry> entries,
        std::span<const std::byte> dataBytes);

    /**
     * @note ThreadSafety: Owner thread, after the submission finished or failed.
     * Destroys every staging allocation created by the last record call.
     */
    void releaseStaging() noexcept;

    /**
     * @return std::size_t Number of live staging allocations
     */
    [[nodiscard]] std::size_t getStagingCount() const noexcept;

private:
    const Rendering::Interoperability::FrameResourceEntry* findEntry(
        std::span<const Rendering::Interoperability::FrameResourceEntry> entries,
        const Rendering::Foundation::ResourceHandle& handle) const noexcept;

    VulkanUploadBackend& m_upload_backend;
    const VulkanBackingAccess& m_backing_access;
    std::vector<VulkanStagingAllocation> m_staging;
};

} // namespace BarriEww
