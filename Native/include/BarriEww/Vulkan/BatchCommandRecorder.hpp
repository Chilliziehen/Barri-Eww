#pragma once

#include <cstdint>
#include <expected>
#include <string_view>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Owned by one execution backend and used on the owner thread.
 * Seam that turns one enqueue batch into recorded commands. The 0.2 command-stream interpreter is
 * not implemented yet, so the production backend has no recorder attached and refuses to record
 * instead of submitting empty batches that would look completed. Tests inject a fake recorder.
 */
class BatchCommandRecorder {
public:
    virtual ~BatchCommandRecorder() = default;

    /**
     * @param std::uint64_t batchIdentifier Batch being recorded
     * @param VkCommandBuffer commandBuffer Buffer in the recording state
     * @return std::expected<void, std::string_view> Success, or a stable recording failure
     */
    [[nodiscard]] virtual std::expected<void, std::string_view> recordBatch(
        std::uint64_t batchIdentifier, VkCommandBuffer commandBuffer) = 0;
};

} // namespace BarriEww
