#pragma once

#include "BarriEww/Rendering/Interoperability/FrameResourceTable.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"
#include "BarriEww/Vulkan/VulkanBackingAccess.hpp"

#include <cstdint>
#include <expected>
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
                       const Rendering::Interoperability::RenderingResourceSections& resources);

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
    [[nodiscard]] std::expected<void, std::string_view> resolveBinding(
        const Rendering::Interoperability::SlotSelection& slot) const noexcept;

    /**
     * @param Rendering::Interoperability::SlotSelection& slot Pipeline slot to resolve
     * @return std::expected<void, std::string_view> Always a stable "not supported" reason today
     */
    [[nodiscard]] std::expected<void, std::string_view> resolvePipeline(
        const Rendering::Interoperability::SlotSelection& slot) const noexcept;

private:
    const Rendering::Interoperability::FrameResourceEntry* findEntry(
        const Rendering::Foundation::ResourceHandle& handle) const noexcept;

    const Rendering::Interoperability::BufferDescription* findBufferDescription(
        const Rendering::Foundation::ResourceHandle& handle) const noexcept;

    const VulkanBackingAccess& m_backing_access;
    std::span<const Rendering::Interoperability::FrameResourceEntry> m_entries;
    const Rendering::Interoperability::RenderingResourceSections& m_resources;
};

} // namespace BarriEww
