#include "BarriEww/Vulkan/VulkanExecutionBackend.hpp"

#include "BarriEww/Vulkan/VulkanBatchCommandRecorder.hpp"

#include <algorithm>
#include <iterator>

namespace BarriEww {

VulkanExecutionBackend::VulkanExecutionBackend(VulkanCommandBackend& commandBackend,
                                               VkQueue queue,
                                               std::uint32_t queueFamilyIndex,
                                               std::uint64_t deviceGeneration,
                                               std::vector<std::uint64_t> batchIdentifiers)
    : m_command_backend(commandBackend),
      m_queue(queue),
      m_queue_family_index(queueFamilyIndex),
      m_device_generation(deviceGeneration),
      m_batch_identifiers(std::move(batchIdentifiers)) {
}

VulkanExecutionBackend::~VulkanExecutionBackend() {
    releaseRecordedBuffers();
    for (const auto& [sequence, fence] : m_fences_by_sequence) {
        (void) sequence;
        m_command_backend.destroyFence(fence);
    }
    m_fences_by_sequence.clear();
    if (m_pool != VK_NULL_HANDLE) {
        m_command_backend.destroyPool(m_pool);
    }
}

void VulkanExecutionBackend::attachCommandRecorder(
    std::unique_ptr<BatchCommandRecorder> recorder) {
    m_owned_command_recorder = std::move(recorder);
    m_command_recorder = m_owned_command_recorder.get();
}

void VulkanExecutionBackend::attachBorrowedCommandRecorder(BatchCommandRecorder* recorder) {
    m_owned_command_recorder.reset();
    m_command_recorder = recorder;
}

void VulkanExecutionBackend::releaseRecordedBuffers() noexcept {
    if (m_pool == VK_NULL_HANDLE) {
        m_recorded_buffers.clear();
        m_recorded_batch_identifiers.clear();
        return;
    }
    for (const VkCommandBuffer buffer : m_recorded_buffers) {
        m_command_backend.freeBuffer(m_pool, buffer);
    }
    m_recorded_buffers.clear();
    m_recorded_batch_identifiers.clear();
}

std::expected<void, std::string_view> VulkanExecutionBackend::record() {
    if (m_command_recorder == nullptr) {
        return std::unexpected("no batch command recorder is attached");
    }
    if (m_pool == VK_NULL_HANDLE) {
        auto createdPool = m_command_backend.createPool(
            m_queue_family_index, VK_COMMAND_POOL_CREATE_TRANSIENT_BIT);
        if (!createdPool.has_value()) {
            return std::unexpected(createdPool.error());
        }
        m_pool = createdPool.value();
    }
    releaseRecordedBuffers();
    for (const std::uint64_t batchIdentifier : m_batch_identifiers) {
        auto buffer = m_command_backend.allocateBuffer(m_pool, VK_COMMAND_BUFFER_LEVEL_PRIMARY);
        if (!buffer.has_value()) {
            releaseRecordedBuffers();
            return std::unexpected(buffer.error());
        }
        m_recorded_buffers.push_back(buffer.value());
        auto beginResult = m_command_backend.beginBuffer(
            buffer.value(), VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT);
        if (!beginResult.has_value()) {
            releaseRecordedBuffers();
            return std::unexpected(beginResult.error());
        }
        const auto recordResult =
            m_command_recorder->recordBatch(batchIdentifier, buffer.value());
        if (!recordResult.has_value()) {
            m_command_backend.endBuffer(buffer.value());
            releaseRecordedBuffers();
            return std::unexpected(recordResult.error());
        }
        auto endResult = m_command_backend.endBuffer(buffer.value());
        if (!endResult.has_value()) {
            releaseRecordedBuffers();
            return std::unexpected(endResult.error());
        }
        m_recorded_batch_identifiers.push_back(batchIdentifier);
    }
    return std::expected<void, std::string_view>{};
}

std::expected<Rendering::Foundation::CompletionToken, std::string_view>
VulkanExecutionBackend::submit(std::uint64_t batchIdentifier,
                               std::uint64_t receiptSequence) {
    (void) batchIdentifier;
    if (m_pool == VK_NULL_HANDLE || m_recorded_buffers.empty()) {
        return std::unexpected("no recorded batch is available to submit");
    }
    const auto batchIterator = std::find(m_recorded_batch_identifiers.begin(),
                                         m_recorded_batch_identifiers.end(), batchIdentifier);
    if (batchIterator == m_recorded_batch_identifiers.end()) {
        return std::unexpected("batch was never recorded");
    }
    const std::size_t batchIndex = static_cast<std::size_t>(
        std::distance(m_recorded_batch_identifiers.begin(), batchIterator));
    auto fence = m_command_backend.createFence();
    if (!fence.has_value()) {
        return std::unexpected(fence.error());
    }
    const auto submitResult =
        m_command_backend.submit(m_recorded_buffers[batchIndex], m_queue, fence.value());
    if (!submitResult.has_value()) {
        m_command_backend.destroyFence(fence.value());
        return std::unexpected(submitResult.error());
    }
    m_fences_by_sequence.insert_or_assign(receiptSequence, fence.value());
    Rendering::Foundation::CompletionToken token;
    token.m_device_generation = m_device_generation;
    token.m_queue_identifier = 0u;
    token.m_submission_sequence = receiptSequence;
    return token;
}

bool VulkanExecutionBackend::isComplete(
    const Rendering::Foundation::CompletionToken& completionToken) const {
    const auto fenceIterator = m_fences_by_sequence.find(completionToken.m_submission_sequence);
    if (fenceIterator == m_fences_by_sequence.end()) {
        return false;
    }
    const auto fenceStatus = m_command_backend.getFenceStatus(fenceIterator->second);
    return fenceStatus.has_value() && fenceStatus.value();
}

std::uint32_t VulkanExecutionBackend::getRecordedBatchCount() const noexcept {
    return static_cast<std::uint32_t>(m_recorded_buffers.size());
}

std::size_t VulkanExecutionBackend::getMaterializedPipelineCount() const noexcept {
    const auto* recorder = dynamic_cast<const VulkanBatchCommandRecorder*>(m_command_recorder);
    return recorder == nullptr ? 0u : recorder->getMaterializedPipelineCount();
}

std::size_t VulkanExecutionBackend::getMaterializedBindingCount() const noexcept {
    const auto* recorder = dynamic_cast<const VulkanBatchCommandRecorder*>(m_command_recorder);
    return recorder == nullptr ? 0u : recorder->getMaterializedBindingCount();
}

std::uint32_t VulkanExecutionBackend::getOutstandingFenceCount() const noexcept {
    return static_cast<std::uint32_t>(m_fences_by_sequence.size());
}

} // namespace BarriEww
