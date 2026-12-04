#pragma once

#include "BarriEww/Rendering/Interoperability/FrameResourceTable.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"
#include "BarriEww/Vulkan/VulkanBackingAccess.hpp"

#include <cstdint>
#include <expected>
#include <optional>
#include <unordered_map>
#include <span>
#include <string_view>

namespace BarriEww {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One resource slot resolved to a backend object. Exactly one of the buffer/image handles is set;
 * the range fields keep the logical range so the recorder can build the right subresource.
 */
struct VulkanResolvedResourceSlot {
    VkBuffer m_buffer = VK_NULL_HANDLE;
    VkImage m_image = VK_NULL_HANDLE;
    VkFormat m_view_format = VK_FORMAT_UNDEFINED;
    bool m_is_image = false;
    std::uint64_t m_byte_offset = 0u;
    std::uint64_t m_byte_length = 0u;
    std::uint32_t m_base_mipmap_level = 0u;
    std::uint32_t m_mipmap_level_count = 0u;
    std::uint32_t m_base_array_layer = 0u;
    std::uint32_t m_array_layer_count = 0u;
    std::uint64_t m_table_entry_identifier = 0u;
};

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Objects one execution materialized for its slots: descriptor sets by binding identifier and
 * pipelines (with their layouts) by pipeline identifier.
 */
struct VulkanSlotObjects {
    std::unordered_map<std::uint64_t, VkDescriptorSet> m_descriptor_sets;
    std::unordered_map<std::uint64_t, VkDescriptorSetLayout> m_set_layouts_by_plan;
    std::unordered_map<std::uint64_t, VkPipeline> m_pipelines;
    std::unordered_map<std::uint64_t, VkPipelineLayout> m_pipeline_layouts;

    /**
     * @param std::uint64_t selectionIdentifier Binding identifier to register
     * @param VkDescriptorSet descriptorSet Materialized set
     */
    void registerBinding(std::uint64_t selectionIdentifier, VkDescriptorSet descriptorSet) {
        m_descriptor_sets.insert_or_assign(selectionIdentifier, descriptorSet);
    }

    /**
     * @param std::uint64_t layoutIdentifier Identity of the binding layout the set layout serves
     * @param VkDescriptorSetLayout setLayout Set layout created for that binding layout
     */
    void registerSetLayout(std::uint64_t layoutIdentifier, VkDescriptorSetLayout setLayout) {
        m_set_layouts_by_plan.insert_or_assign(layoutIdentifier, setLayout);
    }

    /**
     * @param std::uint64_t layoutIdentifier Identity of the binding layout
     * @return VkDescriptorSetLayout Set layout of that binding layout, or VK_NULL_HANDLE
     */
    [[nodiscard]] VkDescriptorSetLayout findSetLayout(std::uint64_t layoutIdentifier) const noexcept {
        const auto layoutIterator = m_set_layouts_by_plan.find(layoutIdentifier);
        if (layoutIterator == m_set_layouts_by_plan.end()) {
            return VK_NULL_HANDLE;
        }
        return layoutIterator->second;
    }

    /**
     * @param std::uint64_t selectionIdentifier Pipeline identifier to register
     * @param VkPipeline pipeline Materialized pipeline
     * @param VkPipelineLayout pipelineLayout Its layout
     */
    void registerPipeline(std::uint64_t selectionIdentifier, VkPipeline pipeline,
                          VkPipelineLayout pipelineLayout) {
        m_pipelines.insert_or_assign(selectionIdentifier, pipeline);
        m_pipeline_layouts.insert_or_assign(selectionIdentifier, pipelineLayout);
    }
};

/**
 * @note ThreadSafety: Read-only lookups on the owner thread; the frame table and the backing access
 * must outlive the resolver.
 * Resolves RESOURCE_SLOTS of one execution to the Vulkan objects of its frame table. A slot is
 * looked up by logical handle, so a stale handle or a slot whose backing is gone is rejected. The
 * descriptor-set and pipeline slot kinds are not resolvable yet because descriptor allocation and
 * pipeline creation do not exist in the Native layer; those lookups report that explicitly.
 */
class VulkanSlotResolver {
public:
    VulkanSlotResolver(const VulkanBackingAccess& backingAccess,
                       std::span<const Rendering::Interoperability::FrameResourceEntry> entries,
                       const Rendering::Interoperability::RenderingResourceSections& resources,
                       const VulkanSlotObjects* slotObjects = nullptr);

    /**
     * @param Rendering::Interoperability::ResourceSlot& slot Slot to resolve
     * @return std::expected<VulkanResolvedResourceSlot, std::string_view> Resolved object, or a
     *         stable reason
     */
    [[nodiscard]] std::expected<VulkanResolvedResourceSlot, std::string_view> resolveResource(
        const Rendering::Interoperability::ResourceSlot& slot) const noexcept;

    /**
     * @param Rendering::Interoperability::SlotSelection& slot Selection slot to resolve
     * @return std::expected<void, std::string_view> Always a stable "not supported" reason today
     */
    /**
     * @param Rendering::Interoperability::SlotSelection& slot Selection slot to resolve
     * @return std::expected<VkDescriptorSet, std::string_view> Materialized set, or a stable reason
     */
    [[nodiscard]] std::expected<VkDescriptorSet, std::string_view> resolveBinding(
        const Rendering::Interoperability::SlotSelection& slot) const noexcept;

    /**
     * @param Rendering::Interoperability::SlotSelection& slot Pipeline slot to resolve
     * @return std::expected<VkPipeline, std::string_view> Materialized pipeline, or a stable reason
     */
    [[nodiscard]] std::expected<VkPipeline, std::string_view> resolvePipeline(
        const Rendering::Interoperability::SlotSelection& slot) const noexcept;

    /**
     * @param Rendering::Interoperability::SlotSelection& slot Pipeline slot whose layout is wanted
     * @return std::expected<VkPipelineLayout, std::string_view> Its layout, or a stable reason
     */
    [[nodiscard]] std::expected<VkPipelineLayout, std::string_view> resolvePipelineLayout(
        const Rendering::Interoperability::SlotSelection& slot) const noexcept;

private:
    const Rendering::Interoperability::FrameResourceEntry* findEntry(
        const Rendering::Foundation::ResourceHandle& handle) const noexcept;

    const Rendering::Interoperability::BufferDescription* findBufferDescription(
        const Rendering::Foundation::ResourceHandle& handle) const noexcept;

    const VulkanBackingAccess& m_backing_access;
    std::span<const Rendering::Interoperability::FrameResourceEntry> m_entries;
    const Rendering::Interoperability::RenderingResourceSections& m_resources;
    const VulkanSlotObjects* m_slot_objects;
};

} // namespace BarriEww
