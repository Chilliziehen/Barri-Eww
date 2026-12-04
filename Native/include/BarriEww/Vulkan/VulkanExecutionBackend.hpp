#pragma once

#include "BarriEww/Rendering/Interoperability/ExecutionCoordinator.hpp"
#include "BarriEww/Vulkan/BatchCommandRecorder.hpp"
#include "BarriEww/Vulkan/VulkanCommandBackend.hpp"

#include <cstdint>
#include <expected>
#include <memory>
#include <string_view>
#include <unordered_map>
#include <vector>

namespace BarriEww {

/**
 * @note ThreadSafety: Owned by one runtime and used on the owner thread; the coordinator serializes
 * calls.
 * Real execution backend: one command buffer per batch recorded through the attached recorder, one
 * queue submission per batch with its own fence, and completion tokens whose submission sequence is
 * the receipt sequence. Without an attached recorder the execution is refused before any submit,
 * because ignoring the command streams and submitting empty batches would misreport completion.
 */
class VulkanExecutionBackend final
    : public Rendering::Interoperability::ExecutionBackend {
public:
    VulkanExecutionBackend(VulkanCommandBackend& commandBackend, VkQueue queue,
                           std::uint32_t queueFamilyIndex, std::uint64_t deviceGeneration,
                           std::vector<std::uint64_t> batchIdentifiers);

    ~VulkanExecutionBackend() override;

    VulkanExecutionBackend(const VulkanExecutionBackend&) = delete;
    VulkanExecutionBackend& operator=(const VulkanExecutionBackend&) = delete;

    /**
     * @param std::unique_ptr<BatchCommandRecorder> recorder Recorder to adopt
     */
    /**
     * @param std::unique_ptr<BatchCommandRecorder> recorder Recorder to adopt
     */
    void attachCommandRecorder(std::unique_ptr<BatchCommandRecorder> recorder);

    /**
     * @note ThreadSafety: Owner thread; the borrowed recorder must outlive this backend.
     * Attaches a recorder the backend does not own, used by the per-execution bundle where the
     * recorder is destroyed after the backend.
     *
     * @param BatchCommandRecorder* recorder Borrowed recorder
     */
    void attachBorrowedCommandRecorder(BatchCommandRecorder* recorder);

    [[nodiscard]] std::expected<void, std::string_view> record() override;

    [[nodiscard]] std::expected<Rendering::Foundation::CompletionToken, std::string_view> submit(
        std::uint64_t batchIdentifier, std::uint64_t receiptSequence) override;

    [[nodiscard]] bool isComplete(
        const Rendering::Foundation::CompletionToken& completionToken) const override;

    /**
     * @return std::uint32_t Number of recorded batch buffers still held
     */
    [[nodiscard]] std::uint32_t getRecordedBatchCount() const noexcept;

    /**
     * @return std::size_t Number of pipelines the current recorder materialized, or zero when the
     *         recorder is not a Vulkan one (for example a borrowed recorder of another backend)
     */
    [[nodiscard]] std::size_t getMaterializedPipelineCount() const noexcept override;

    /**
     * @return std::size_t Number of descriptor sets the current recorder materialized, or zero
     */
    [[nodiscard]] std::size_t getMaterializedBindingCount() const noexcept override;

    /**
     * @return std::uint32_t Number of fences still held
     */
    [[nodiscard]] std::uint32_t getOutstandingFenceCount() const noexcept;

private:
    void releaseRecordedBuffers() noexcept;

    VulkanCommandBackend& m_command_backend;
    VkQueue m_queue;
    std::uint32_t m_queue_family_index;
    std::uint64_t m_device_generation;
    std::unique_ptr<BatchCommandRecorder> m_owned_command_recorder;
    BatchCommandRecorder* m_command_recorder = nullptr;
    VkCommandPool m_pool = VK_NULL_HANDLE;
    std::vector<std::uint64_t> m_batch_identifiers;
    std::vector<VkCommandBuffer> m_recorded_buffers;
    std::vector<std::uint64_t> m_recorded_batch_identifiers;
    std::unordered_map<std::uint64_t, VkFence> m_fences_by_sequence;
};

} // namespace BarriEww
