#include "BarriEww/Vulkan/VulkanFrameOutputReader.hpp"

#include "BarriEww/Rendering/Foundation/ResourceKind.hpp"

#include <cstring>

namespace BarriEww {

VulkanFrameOutputReader::VulkanFrameOutputReader(VkDevice logicalDevice,
                                                 const VulkanBackingAccess& backingAccess)
    : m_logical_device(logicalDevice), m_backing_access(backingAccess) {
}

std::expected<std::vector<std::byte>, std::string_view> VulkanFrameOutputReader::read(
    const Rendering::Interoperability::FrameResourceTable& table,
    const Rendering::Interoperability::FrameOutputEntry& output, std::uint64_t byteOffset,
    std::uint32_t byteCount, std::uint64_t timeoutNanoseconds) {
    (void) timeoutNanoseconds;
    if (m_logical_device == VK_NULL_HANDLE) {
        return std::unexpected("frame output reader has no device");
    }
    if (byteCount == 0u) {
        return std::unexpected("readback byte count must be positive");
    }
    if (output.m_resource_handle.m_resource_kind != Rendering::Foundation::ResourceKind::BUFFER) {
        /* The graph copies images through an explicit TRANSFER readback pass; reading the image
           directly here would skip that contract. */
        return std::unexpected("readback output must be a host-readable buffer");
    }
    const Rendering::Interoperability::FrameResourceEntry* entry = nullptr;
    for (const Rendering::Interoperability::FrameResourceEntry& candidate :
         table.getEntries()) {
        if (candidate.m_resource_handle == output.m_resource_handle) {
            entry = &candidate;
            break;
        }
    }
    if (entry == nullptr) {
        return std::unexpected("readback output is not part of the frame table");
    }
    const std::optional<VulkanBufferHandles> bufferHandles =
        m_backing_access.getBuffer(entry->m_backing_identifier);
    if (!bufferHandles.has_value()) {
        return std::unexpected("readback output has no buffer backing");
    }
    if (byteOffset > bufferHandles->m_byte_size
        || byteCount > bufferHandles->m_byte_size - byteOffset) {
        return std::unexpected("readback window leaves the output backing");
    }
    void* mappedBytes = nullptr;
    if (vkMapMemory(m_logical_device, bufferHandles->m_memory, 0u,
                    bufferHandles->m_byte_size, 0u, &mappedBytes)
            != VK_SUCCESS
        || mappedBytes == nullptr) {
        return std::unexpected("readback output memory is not host visible");
    }
    VkMappedMemoryRange mappedRange{};
    mappedRange.sType = VK_STRUCTURE_TYPE_MAPPED_MEMORY_RANGE;
    mappedRange.memory = bufferHandles->m_memory;
    mappedRange.offset = 0u;
    mappedRange.size = VK_WHOLE_SIZE;
    (void) vkInvalidateMappedMemoryRanges(m_logical_device, 1u, &mappedRange);
    std::vector<std::byte> readbackBytes(byteCount);
    std::memcpy(readbackBytes.data(),
                static_cast<const std::byte*>(mappedBytes) + byteOffset, byteCount);
    vkUnmapMemory(m_logical_device, bufferHandles->m_memory);
    return readbackBytes;
}

} // namespace BarriEww
