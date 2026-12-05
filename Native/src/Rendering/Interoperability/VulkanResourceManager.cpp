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

std::uint64_t descriptionSignature(const ResourceRequestDescription& request,
                                   const RenderingResourceSections& resources) noexcept {
    std::uint64_t signature = 1469598103934665603ull;
    const auto mix = [&signature](std::uint64_t value) {
        signature ^= value;
        signature *= 1099511628211ull;
    };
    mix(static_cast<std::uint64_t>(request.m_resource_handle.m_resource_kind));
    mix(request.m_description_kind);
    if (request.m_resource_handle.m_resource_kind == Foundation::ResourceKind::IMAGE) {
        const ImageDescription& description =
            resources.m_image_descriptions[static_cast<std::size_t>(request.m_description_index)];
        mix(description.m_format);
        mix(description.m_width);
        mix(description.m_height);
        mix(description.m_depth);
        mix(description.m_mipmap_level_count);
        mix(description.m_layer_count);
        mix(description.m_sample_count);
        mix(static_cast<std::uint64_t>(description.m_dimension));
        mix(description.m_usage_mask);
    } else {
        const BufferDescription& description = resources.m_buffer_descriptions[
            static_cast<std::size_t>(request.m_description_index)];
        mix(description.m_byte_size);
        mix(description.m_alignment);
        mix(description.m_usage_mask);
        mix(static_cast<std::uint64_t>(description.m_memory_kind));
    }
    return signature;
}

bool isPersistentOwnership(Resources::ResourceOwnership ownership) noexcept {
    /* Only PERSISTENT outlives the frame today: ASSET residency needs the asset lease rules from
       the persistence card before it may keep a backing alive past its frame. */
    return ownership == Resources::ResourceOwnership::PERSISTENT;
}

/* The neutral format the entry is realized under; buffers keep zero. */
std::uint32_t entryFormatOf(const ResourceRequestDescription& request,
                            const RenderingResourceSections& resources) noexcept {
    if (request.m_resource_handle.m_resource_kind != Foundation::ResourceKind::IMAGE) {
        return 0u;
    }
    return resources.m_image_descriptions[
        static_cast<std::size_t>(request.m_description_index)].m_format;
}

} // namespace

VulkanResourceManager::StoredBacking* VulkanResourceManager::findStoredBacking(
    const Foundation::ResourceHandle& resourceHandle) noexcept {
    for (StoredBacking& stored : m_stored_backings) {
        if (stored.m_resource_handle == resourceHandle) {
            return &stored;
        }
    }
    return nullptr;
}

bool VulkanResourceManager::importExternalBacking(std::uint64_t token, ExternalBackingKey key,
                                                  ResourceDriver::DriverBacking backing) {
    if (token == 0u) {
        return false;
    }
    for (const ImportedBacking& imported : m_imported_backings) {
        if (imported.m_token == token) {
            return false;
        }
    }
    m_imported_backings.push_back(ImportedBacking{token, key, backing});
    return true;
}

std::expected<std::shared_ptr<FrameResourceTable>, std::string_view>
VulkanResourceManager::realize(const RenderingResourceSections& resources) {
    std::vector<FrameResourceEntry> entries;
    entries.reserve(resources.m_requests.size());
    std::vector<std::uint64_t> createdBackingIdentifiers;

    for (const ResourceRequestDescription& request : resources.m_requests) {
        const std::size_t descriptionIndex =
            static_cast<std::size_t>(request.m_description_index);
        const bool isPersistent = isPersistentOwnership(request.m_ownership);
        const std::uint64_t signature = descriptionSignature(request, resources);
        if (request.m_ownership == Resources::ResourceOwnership::BORROWED) {
            /* The host owns this backing: resolve the registration token instead of allocating. */
            const ImportedBacking* imported = nullptr;
            for (const ImportedBacking& candidate : m_imported_backings) {
                if (candidate.m_token == request.m_external_registration_token) {
                    imported = &candidate;
                    break;
                }
            }
            if (imported == nullptr) {
                return std::unexpected("borrowed resource has no external registration");
            }
            bool keyMatches = imported->m_key.m_resource_kind
                == request.m_resource_handle.m_resource_kind;
            if (keyMatches && request.m_resource_handle.m_resource_kind
                    == Foundation::ResourceKind::IMAGE) {
                const ImageDescription& description = resources.m_image_descriptions[
                    static_cast<std::size_t>(request.m_description_index)];
                keyMatches = imported->m_key.m_format == description.m_format
                    && imported->m_key.m_width == description.m_width
                    && imported->m_key.m_height == description.m_height;
            } else if (keyMatches) {
                const BufferDescription& description = resources.m_buffer_descriptions[
                    static_cast<std::size_t>(request.m_description_index)];
                keyMatches = imported->m_key.m_byte_size == description.m_byte_size;
            }
            if (!keyMatches) {
                return std::unexpected(
                    "imported resource description differs from its registration");
            }
            FrameResourceEntry entry;
            entry.m_resource_handle = request.m_resource_handle;
            entry.m_resource_range = request.m_initial_range_window.m_item_count != 0u
                ? resources.m_ranges[request.m_initial_range_window.m_first_index]
                : wholeRangeOf(request, resources);
            entry.m_format = entryFormatOf(request, resources);
            entry.m_backing_identifier = imported->m_backing.m_backing_identifier;
            entry.m_backing_generation = imported->m_backing.m_backing_generation;
            entry.m_capability_mask = imported->m_backing.m_capability_mask;
            entry.m_table_entry_identifier = m_next_table_entry_identifier++;
            entries.push_back(entry);
            continue;
        }
        if (isPersistent) {
            /* A persistent resource keeps its backing across executions: a later frame must see
               the same memory, not a fresh allocation. */
            StoredBacking* stored = findStoredBacking(request.m_resource_handle);
            if (stored != nullptr) {
                if (stored->m_signature != signature) {
                    m_driver.destroyBacking(stored->m_backing.m_backing_identifier);
                    m_stored_backings.erase(m_stored_backings.begin()
                                            + (stored - m_stored_backings.data()));
                    stored = nullptr;
                } else {
                    FrameResourceEntry entry;
                    entry.m_resource_handle = request.m_resource_handle;
                    entry.m_resource_range = request.m_initial_range_window.m_item_count != 0u
                        ? resources.m_ranges[request.m_initial_range_window.m_first_index]
                        : wholeRangeOf(request, resources);
                    entry.m_format = entryFormatOf(request, resources);
            entry.m_backing_identifier = stored->m_backing.m_backing_identifier;
                    entry.m_backing_generation = stored->m_backing.m_backing_generation;
                    entry.m_capability_mask = stored->m_backing.m_capability_mask;
                    entry.m_table_entry_identifier = m_next_table_entry_identifier++;
                    entries.push_back(entry);
                    continue;
                }
            }
        }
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
        if (isPersistent) {
            m_stored_backings.push_back(StoredBacking{request.m_resource_handle, backing.value(),
                                                     signature});
        } else {
            createdBackingIdentifiers.push_back(backing->m_backing_identifier);
        }
        FrameResourceEntry entry;
        entry.m_resource_handle = request.m_resource_handle;
        entry.m_resource_range = request.m_initial_range_window.m_item_count != 0u
            ? resources.m_ranges[request.m_initial_range_window.m_first_index]
            : wholeRangeOf(request, resources);
        entry.m_format = entryFormatOf(request, resources);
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
        bool isOwnedElsewhere = false;
        for (const StoredBacking& stored : m_stored_backings) {
            if (stored.m_backing.m_backing_identifier == entry.m_backing_identifier) {
                isOwnedElsewhere = true;
                break;
            }
        }
        for (const ImportedBacking& imported : m_imported_backings) {
            if (imported.m_backing.m_backing_identifier == entry.m_backing_identifier) {
                isOwnedElsewhere = true;
                break;
            }
        }
        if (!isOwnedElsewhere) {
            m_driver.destroyBacking(entry.m_backing_identifier);
        }
    }
}

std::size_t VulkanResourceManager::releasePersistentBackings() noexcept {
    const std::size_t destroyedCount = m_stored_backings.size();
    for (const StoredBacking& stored : m_stored_backings) {
        m_driver.destroyBacking(stored.m_backing.m_backing_identifier);
    }
    m_stored_backings.clear();
    return destroyedCount;
}

} // namespace BarriEww::Rendering::Interoperability
