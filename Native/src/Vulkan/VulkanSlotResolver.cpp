#include "BarriEww/Vulkan/VulkanSlotResolver.hpp"

#include "BarriEww/Vulkan/VulkanFormatMapping.hpp"

namespace BarriEww {

VulkanSlotResolver::VulkanSlotResolver(
    const VulkanBackingAccess& backingAccess,
    std::span<const Rendering::Interoperability::FrameResourceEntry> entries,
    const Rendering::Interoperability::RenderingResourceSections& resources,
    const VulkanSlotObjects* slotObjects)
    : m_backing_access(backingAccess),
      m_entries(entries),
      m_resources(resources),
      m_slot_objects(slotObjects) {
}

const Rendering::Interoperability::FrameResourceEntry* VulkanSlotResolver::findEntry(
    const Rendering::Foundation::ResourceHandle& handle) const noexcept {
    for (const Rendering::Interoperability::FrameResourceEntry& entry : m_entries) {
        if (entry.m_resource_handle == handle) {
            return &entry;
        }
    }
    return nullptr;
}

const Rendering::Interoperability::BufferDescription*
VulkanSlotResolver::findBufferDescription(
    const Rendering::Foundation::ResourceHandle& handle) const noexcept {
    for (const Rendering::Interoperability::ResourceRequestDescription& request :
         m_resources.m_requests) {
        if (!(request.m_resource_handle == handle)) {
            continue;
        }
        if (request.m_resource_handle.m_resource_kind
            != Rendering::Foundation::ResourceKind::BUFFER) {
            return nullptr;
        }
        return &m_resources.m_buffer_descriptions[
            static_cast<std::size_t>(request.m_description_index)];
    }
    return nullptr;
}

std::expected<VulkanResolvedResourceSlot, std::string_view>
VulkanSlotResolver::resolveResource(
    const Rendering::Interoperability::ResourceSlot& slot) const noexcept {
    const Rendering::Interoperability::FrameResourceEntry* entry =
        findEntry(slot.m_resource_handle);
    if (entry == nullptr) {
        return std::unexpected("resource slot names a handle outside the frame table");
    }
    VulkanResolvedResourceSlot resolvedSlot;
    resolvedSlot.m_table_entry_identifier = slot.m_table_entry_identifier;
    if (slot.m_view_kind == 1u) {
        const auto bufferHandles = m_backing_access.getBuffer(entry->m_backing_identifier);
        if (!bufferHandles.has_value()) {
            return std::unexpected("resource slot has no live buffer backing");
        }
        resolvedSlot.m_buffer = bufferHandles->m_buffer;
        resolvedSlot.m_byte_offset = slot.m_resource_range.m_byte_offset;
        resolvedSlot.m_byte_length = slot.m_resource_range.m_byte_length;
        return resolvedSlot;
    }
    const auto imageHandles = m_backing_access.getImage(entry->m_backing_identifier);
    if (!imageHandles.has_value()) {
        return std::unexpected("resource slot has no live image backing");
    }
    if (slot.m_view_format == 0u || slot.m_view_format > 7u) {
        return std::unexpected("image slot needs an assigned view format");
    }
    resolvedSlot.m_image = imageHandles->m_image;
    resolvedSlot.m_is_image = true;
    resolvedSlot.m_view_format = mapCommandStreamImageFormat(
        static_cast<CommandStreamImageFormat>(slot.m_view_format));
    resolvedSlot.m_base_mipmap_level = slot.m_resource_range.m_base_mipmap_level;
    resolvedSlot.m_mipmap_level_count = slot.m_resource_range.m_mipmap_level_count;
    resolvedSlot.m_base_array_layer = slot.m_resource_range.m_base_array_layer;
    resolvedSlot.m_array_layer_count = slot.m_resource_range.m_array_layer_count;
    return resolvedSlot;
}

std::expected<VkDescriptorSet, std::string_view> VulkanSlotResolver::resolveBinding(
    const Rendering::Interoperability::SlotSelection& slot) const noexcept {
    if (m_slot_objects == nullptr) {
        return std::unexpected("binding slots need a materialized descriptor set table");
    }
    const auto setIterator =
        m_slot_objects->m_descriptor_sets.find(slot.m_selection_identifier);
    if (setIterator == m_slot_objects->m_descriptor_sets.end()
        || setIterator->second == VK_NULL_HANDLE) {
        return std::unexpected("binding slot has no materialized descriptor set");
    }
    return setIterator->second;
}

std::expected<VkPipeline, std::string_view> VulkanSlotResolver::resolvePipeline(
    const Rendering::Interoperability::SlotSelection& slot) const noexcept {
    if (m_slot_objects == nullptr) {
        return std::unexpected("pipeline slots need a materialized pipeline table");
    }
    const auto pipelineIterator =
        m_slot_objects->m_pipelines.find(slot.m_selection_identifier);
    if (pipelineIterator == m_slot_objects->m_pipelines.end()
        || pipelineIterator->second == VK_NULL_HANDLE) {
        return std::unexpected("pipeline slot has no materialized pipeline");
    }
    return pipelineIterator->second;
}

std::expected<VkPipelineLayout, std::string_view> VulkanSlotResolver::resolvePipelineLayout(
    const Rendering::Interoperability::SlotSelection& slot) const noexcept {
    if (m_slot_objects == nullptr) {
        return std::unexpected("pipeline slots need a materialized pipeline table");
    }
    const auto layoutIterator =
        m_slot_objects->m_pipeline_layouts.find(slot.m_selection_identifier);
    if (layoutIterator == m_slot_objects->m_pipeline_layouts.end()
        || layoutIterator->second == VK_NULL_HANDLE) {
        return std::unexpected("pipeline slot has no materialized pipeline layout");
    }
    return layoutIterator->second;
}

} // namespace BarriEww
