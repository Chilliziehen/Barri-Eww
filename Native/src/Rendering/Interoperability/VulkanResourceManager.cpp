#include "BarriEww/Rendering/Interoperability/VulkanResourceManager.hpp"

#include <cstddef>
#include <utility>

namespace BarriEww::Rendering::Interoperability {
namespace {

Foundation::ResourceRange wholeRangeOf(const ResourceRequestDescription& request,
                                       const RenderingResourceSections& resources) noexcept {
    const std::size_t descriptionIndex = static_cast<std::size_t>(request.m_description_index);
    if (request.m_resource_handle.m_resource_kind == Foundation::ResourceKind::IMAGE) {
        const ImageDescription& description = resources.m_image_descriptions[descriptionIndex];
        const std::uint32_t aspectMask =
            description.m_format == 5u ? 2u : (description.m_format == 6u ? 6u : 1u);
        return Foundation::ResourceRange{
            Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES, aspectMask, 0u,
            description.m_mipmap_level_count, 0u, description.m_layer_count, 0u, 0u};
    }
    const BufferDescription& description = resources.m_buffer_descriptions[descriptionIndex];
    return Foundation::ResourceRange{Foundation::ResourceRangeKind::BUFFER_BYTES, 0u, 0u, 0u, 0u,
                                     0u, 0u, description.m_byte_size};
}

} // namespace

std::expected<std::shared_ptr<FrameResourceTable>, std::string_view>
VulkanResourceManager::realize(const RenderingResourceSections& resources) {
    std::vector<FrameResourceEntry> entries;
    entries.reserve(resources.m_requests.size());
    std::vector<std::uint64_t> createdBackingIdentifiers;

    for (const ResourceRequestDescription& request : resources.m_requests) {
        const std::size_t descriptionIndex =
            static_cast<std::size_t>(request.m_description_index);
        std::expected<ResourceDriver::DriverBacking, std::string_view> backing =
            std::unexpected("unsupported description kind");
        if (request.m_resource_handle.m_resource_kind == Foundation::ResourceKind::IMAGE) {
            const ImageDescription& description =
                resources.m_image_descriptions[descriptionIndex];
            ResourceDriver::ImageAllocationRequest allocationRequest;
            allocationRequest.m_format = description.m_format;
            allocationRequest.m_width = description.m_width;
            allocationRequest.m_height = description.m_height;
            allocationRequest.m_depth = description.m_depth;
            allocationRequest.m_mipmap_level_count = description.m_mipmap_level_count;
            allocationRequest.m_layer_count = description.m_layer_count;
            allocationRequest.m_sample_count = description.m_sample_count;
            allocationRequest.m_dimension =
                static_cast<std::uint32_t>(description.m_dimension);
            allocationRequest.m_usage_mask = description.m_usage_mask;
            backing = m_driver.createImage(allocationRequest);
        } else if (request.m_resource_handle.m_resource_kind
                   == Foundation::ResourceKind::BUFFER) {
            const BufferDescription& description =
                resources.m_buffer_descriptions[descriptionIndex];
            ResourceDriver::BufferAllocationRequest allocationRequest;
            allocationRequest.m_byte_size = description.m_byte_size;
            allocationRequest.m_alignment = description.m_alignment;
            allocationRequest.m_usage_mask = description.m_usage_mask;
            allocationRequest.m_memory_kind =
                static_cast<std::uint32_t>(description.m_memory_kind);
            backing = m_driver.createBuffer(allocationRequest);
        }
        if (!backing.has_value()) {
            for (const std::uint64_t createdIdentifier : createdBackingIdentifiers) {
                m_driver.destroyBacking(createdIdentifier);
            }
            return std::unexpected(backing.error());
        }
        createdBackingIdentifiers.push_back(backing->m_backing_identifier);
        FrameResourceEntry entry;
        entry.m_resource_handle = request.m_resource_handle;
        entry.m_resource_range = request.m_initial_range_window.m_item_count != 0u
            ? resources.m_ranges[request.m_initial_range_window.m_first_index]
            : wholeRangeOf(request, resources);
        entry.m_backing_identifier = backing->m_backing_identifier;
        entry.m_backing_generation = backing->m_backing_generation;
        entry.m_capability_mask = backing->m_capability_mask;
        entry.m_table_entry_identifier = m_next_table_entry_identifier++;
        entries.push_back(entry);
    }
    const std::uint64_t tableToken = m_next_backing_identifier;
    m_next_backing_identifier += static_cast<std::uint64_t>(entries.size());
    return std::make_shared<FrameResourceTable>(tableToken, std::move(entries),
        [this](FrameResourceTable& table) { releaseTable(table); });
}

std::expected<std::shared_ptr<FrameResourceTable>, std::string_view>
VulkanResourceManager::realize(const RenderingResourceSections& resources,
                               std::shared_ptr<const RenderingMaterialSections> materials,
                               std::span<const std::byte> materialDataBytes) {
    auto realizedTable = realize(resources);
    if (!realizedTable.has_value()) {
        return realizedTable;
    }
    std::vector<std::byte> ownedMaterialDataBytes(materialDataBytes.begin(),
                                                  materialDataBytes.end());
    realizedTable.value()->retainMaterialSections(std::move(materials),
                                                  std::move(ownedMaterialDataBytes));
    return realizedTable;
}

void VulkanResourceManager::releaseTable(FrameResourceTable& table) noexcept {
    for (const FrameResourceEntry& entry : table.getEntries()) {
        m_driver.destroyBacking(entry.m_backing_identifier);
    }
}

} // namespace BarriEww::Rendering::Interoperability
