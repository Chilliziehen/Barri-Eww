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
#include "BarriEww/Vulkan/VulkanSamplerAllocator.hpp"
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
    /* Samplers of the material textures; null leaves every sampled texture unmaterializable. */
    VulkanSamplerAllocator* m_sampler_allocator = nullptr;
};

/**
 * @note ThreadSafety: Owned by one execution backend and used on the record thread.
 * Materializes one descriptor set per BINDING_SLOTS entry from the retained binding layouts,
 * writing the material request's textures into it (one view and one sampler per combined image
 * sampler), then one pipeline per PIPELINE_SLOTS entry, and records every command stream of the
 * batch through the 0.2 dispatcher. Sampled textures are moved into the shader-read layout around
 * the batch and back to the layout the state cache says they had. Any failure releases every
 * object created so far, so the coordinator records FAILED(RECORDING_FAILED) without leaking.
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

    /**
     * @return std::size_t Number of material textures written into descriptor sets
     */
    [[nodiscard]] std::size_t getMaterializedTextureCount() const noexcept;

private:
    [[nodiscard]] std::expected<void, std::string_view> materializeBindings();

    /**
     * @note ThreadSafety: Record thread, during materialization.
     * Writes every texture of the material request a binding slot serves into its descriptor set.
     *
     * @param const Rendering::Interoperability::RenderingMaterialSections& materials Retained
     *        material sections
     * @param std::uint64_t selectionIdentifier Material selection the slot serves
     * @param VkDescriptorSet descriptorSet Set materialized for that selection
     * @param const Rendering::Interoperability::BindingLayout& layout Layout the set was built from
     * @return std::expected<void, std::string_view> Success, or the first failing texture
     */
    [[nodiscard]] std::expected<void, std::string_view> materializeTextures(
        const Rendering::Interoperability::RenderingMaterialSections& materials,
        std::uint64_t selectionIdentifier, VkDescriptorSet descriptorSet,
        const Rendering::Interoperability::BindingLayout& layout);

    /**
     * @note ThreadSafety: Record thread, around the batch commands.
     * Moves every sampled texture between the layout the state cache records for it and the
     * shader-read layout, recording the move so the next batch starts from the truth.
     *
     * @param RenderingCommandSink& sink Sink of the current command buffer
     * @param bool toShaderReadOnly True on entering the batch, false on leaving it
     * @return std::expected<void, std::string_view> Success, or the first unknown layout
     */
    [[nodiscard]] std::expected<void, std::string_view> transitionSampledTextures(
        RenderingCommandSink& sink, bool toShaderReadOnly);

    /**
     * @note ThreadSafety: Record thread, after a failed batch that entered its textures.
     * Nothing of a failed batch is submitted, so the cache is put back to the layouts the images
     * really are in.
     */
    void restoreSampledTextureLayouts() noexcept;

    /**
     * @note ThreadSafety: Record thread, between entering and leaving the textures.
     * The instance, the task commands and the end of the instance.
     *
     * @param std::uint64_t batchIdentifier Batch being recorded
     * @param RenderingCommandSink& batchSink Sink of the current command buffer
     * @param std::vector<VkImageView>& createdViews Views the scopes created
     * @return std::expected<void, std::string_view> Success, or the first failing step
     */
    [[nodiscard]] std::expected<void, std::string_view> recordBatchCommands(
        std::uint64_t batchIdentifier, RenderingCommandSink& batchSink,
        std::vector<VkImageView>& createdViews);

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

    /**
     * @note ThreadSafety: Record-thread value.
     * One material texture written into a descriptor set: the image it reads, the subresource the
     * view covers and the layout the image had before the batch moved it.
     */
    struct SampledTexture {
        VkImage m_image = VK_NULL_HANDLE;
        std::uint64_t m_backing_identifier = 0u;
        std::uint32_t m_aspect_key = 0u;
        VkImageAspectFlags m_aspect_mask = 0u;
        std::uint32_t m_base_mipmap_level = 0u;
        std::uint32_t m_mipmap_level_count = 0u;
        std::uint32_t m_base_array_layer = 0u;
        std::uint32_t m_array_layer_count = 0u;
        VkImageLayout m_layout_before_batch = VK_IMAGE_LAYOUT_UNDEFINED;
    };

    const VulkanBatchCommandRecorderInput& m_recorder_input;
    std::vector<VulkanDescriptorSetHandles> m_descriptor_sets;
    std::vector<VkSampler> m_samplers;
    std::vector<VkImageView> m_texture_views;
    std::vector<SampledTexture> m_sampled_textures;
    bool m_sampled_textures_entered = false;
    std::vector<VulkanPipelineHandles> m_pipelines;
    std::vector<VkImageView> m_retained_attachment_views;
    RenderingScopeAttachmentFactory* m_retained_view_factory = nullptr;
    /* Per-execution fallback when the runtime did not inject a shared state cache. */
    VulkanImageStateCache m_local_state_cache;
    bool m_is_materialized = false;
};

} // namespace BarriEww
