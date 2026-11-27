#pragma once

#include "BarriEww/Rendering/Interoperability/FrameResourceTable.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"
#include "BarriEww/Vulkan/BatchCommandRecorder.hpp"
#include "BarriEww/Vulkan/RenderingCommandSink.hpp"
#include "BarriEww/Vulkan/RenderingScopeAttachmentFactory.hpp"
#include "BarriEww/Vulkan/VulkanBackingAccess.hpp"
#include "BarriEww/Vulkan/VulkanDescriptorAllocator.hpp"
#include "BarriEww/Vulkan/VulkanPipelineAllocator.hpp"
#include "BarriEww/Vulkan/VulkanImageStateCache.hpp"
#include "BarriEww/Vulkan/VulkanSlotResolver.hpp"

#include <cstddef>
#include <map>
#include <cstdint>
#include <expected>
#include <string_view>
#include <vector>

namespace BarriEww {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Everything the recorder needs: the realized frame table, the enqueue sections, the backing access
 * and the descriptor allocator. The recorder never takes ownership of these objects.
 */
struct VulkanBatchCommandRecorderInput {
    const Rendering::Interoperability::FrameResourceTable& m_frame_table;
    const Rendering::Interoperability::RenderingResourceSections& m_resources;
    const Rendering::Interoperability::RenderingEnqueueSections& m_enqueue;
    const VulkanBackingAccess& m_backing_access;
    VulkanDescriptorAllocator& m_descriptor_allocator;
    VulkanPipelineAllocator& m_pipeline_allocator;
    VulkanSlotObjects& m_slot_objects;
    RenderingCommandSink* m_sink = nullptr;
    RenderingCommandSinkFactory* m_sink_factory = nullptr;
    RenderingScopeAttachmentFactory* m_attachment_factory = nullptr;
    VulkanImageStateCache* m_state_cache = nullptr;
};

/**
 * @note ThreadSafety: Owned by one execution backend and used on the record thread.
 * Materializes one descriptor set per BINDING_SLOTS entry from the retained binding layouts, then
 * records every command stream of the batch through the 0.2 dispatcher. Pipeline materialization
 * needs the per-pipeline layout/set-layout pairing and is not implemented here yet; pipeline slots
 * are therefore only usable when the caller pre-populated VulkanSlotObjects. Any failure releases
 * every descriptor set created so far, so the coordinator records FAILED(RECORDING_FAILED) without
 * leaking objects.
 */
class VulkanBatchCommandRecorder final : public BatchCommandRecorder {
public:
    explicit VulkanBatchCommandRecorder(const VulkanBatchCommandRecorderInput& recorderInput);

    ~VulkanBatchCommandRecorder() override;

    [[nodiscard]] std::expected<void, std::string_view> recordBatch(
        std::uint64_t batchIdentifier, VkCommandBuffer commandBuffer) override;

    /**
     * @return std::size_t Number of descriptor sets materialized by this recorder
     */
    [[nodiscard]] std::size_t getMaterializedBindingCount() const noexcept;

    /**
     * @return std::size_t Number of graphics/compute pipelines materialized by this recorder
     */
    [[nodiscard]] std::size_t getMaterializedPipelineCount() const noexcept;

private:
    [[nodiscard]] std::expected<void, std::string_view> materializeBindings();

    [[nodiscard]] std::expected<void, std::string_view> materializePipelines();

    /**
     * @param std::uint64_t scopeIdentifier Rendering scope of the task, or zero
     * @param RenderingCommandSink& sink Sink of the current command buffer
     * @param std::vector<std::uint64_t>& clearedScopes Scopes already cleared in this batch
     * @return std::expected<void, std::string_view> Success, or the first failing step
     */
    /**
     * @note ThreadSafety: Value with its own attachment storage; {@link #info} refreshes the pointers
     * the Vulkan structure needs, so a moved instance never dangles.
     * One dynamic rendering instance: the Vulkan structure plus the attachment rows it points at.
     */
    struct RenderingInstance {
        std::vector<VkRenderingAttachmentInfo> m_color_attachments;
        VkRenderingAttachmentInfo m_depth_attachment{};
        bool m_has_depth_attachment = false;
        VkRenderingInfo m_info{};

        /**
         * @return VkRenderingInfo& Structure pointing at this instance's own storage
         */
        VkRenderingInfo& info() noexcept {
            m_info.pColorAttachments =
                m_color_attachments.empty() ? nullptr : m_color_attachments.data();
            m_info.pDepthAttachment = m_has_depth_attachment ? &m_depth_attachment : nullptr;
            return m_info;
        }

        /**
         * @return bool Whether the instance carries any attachment
         */
        [[nodiscard]] bool hasAttachments() const noexcept {
            return m_info.renderArea.extent.width != 0u;
        }
    };

    /**
     * @param std::uint64_t batchIdentifier Batch being recorded
     * @param std::vector<VkImageView>& createdViews Views this batch created; destroyed by the caller
     * @return std::expected<RenderingInstance, std::string_view> Instance to open, empty when the
     *         pass owns no rendering scope
     */
    [[nodiscard]] std::expected<RenderingInstance, std::string_view> buildRenderingInstance(
        std::uint64_t batchIdentifier, std::vector<VkImageView>& createdViews,
        RenderingCommandSink& sink);

    void releaseMaterializedObjects() noexcept;

    /**
     * @note ThreadSafety: Record-thread; views belong to this recorder.
     * Releases the attachment views the recorded scopes created. They are kept until the recorder
     * dies because a backend that defers encoding work (MoltenVK) still dereferences them when the
     * command buffer is submitted, which happens after recording returns.
     */
    void releaseRetainedAttachmentViews() noexcept;

    const VulkanBatchCommandRecorderInput& m_recorder_input;
    std::vector<VulkanDescriptorSetHandles> m_descriptor_sets;
    std::vector<VulkanPipelineHandles> m_pipelines;
    std::vector<VkImageView> m_retained_attachment_views;
    RenderingScopeAttachmentFactory* m_retained_view_factory = nullptr;
    /* Per-execution fallback when the runtime did not inject a shared state cache. */
    VulkanImageStateCache m_local_state_cache;
    bool m_is_materialized = false;
};

} // namespace BarriEww
