#include "BarriEww/Vulkan/VulkanResourceDriver.hpp"

#include "BarriEww/Vulkan/VulkanBufferMapping.hpp"

namespace BarriEww {

std::expected<Rendering::Interoperability::ResourceDriver::DriverBacking, std::string_view>
VulkanResourceDriver::createBuffer(const BufferAllocationRequest& request) {
    const std::optional<VkBufferUsageFlags> usageFlags =
        mapBufferUsageMask(request.m_usage_mask);
    if (!usageFlags.has_value()) {
        return std::unexpected("buffer usage mask has no Vulkan equivalent");
    }
    const std::optional<VkMemoryPropertyFlags> memoryProperties =
        bufferMemoryProperties(request.m_memory_kind);
    if (!memoryProperties.has_value()) {
        return std::unexpected("buffer memory kind has no Vulkan equivalent");
    }
    if (request.m_byte_size == 0u) {
        return std::unexpected("buffer byte size must be positive");
    }
    VkBufferCreateInfo createInfo{};
    createInfo.sType = VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO;
    createInfo.size = request.m_byte_size;
    createInfo.usage = usageFlags.value();
    createInfo.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
    createInfo.queueFamilyIndexCount = 0u;
    createInfo.pQueueFamilyIndices = nullptr;
    const auto createdBuffer = m_buffer_allocator.createBuffer(createInfo);
    if (!createdBuffer.has_value()) {
        return std::unexpected(createdBuffer.error());
    }
    const VkBuffer buffer = createdBuffer.value();
    const VkMemoryRequirements requirements =
        m_buffer_allocator.bufferMemoryRequirements(buffer);
    const auto memoryTypeIndex =
        m_buffer_allocator.selectMemoryType(requirements.memoryTypeBits,
                                            memoryProperties.value());
    if (!memoryTypeIndex.has_value()) {
        m_buffer_allocator.destroyBuffer(buffer);
        return std::unexpected(memoryTypeIndex.error());
    }
    const auto allocatedMemory =
        m_buffer_allocator.allocateMemory(requirements.size, memoryTypeIndex.value());
    if (!allocatedMemory.has_value()) {
        m_buffer_allocator.destroyBuffer(buffer);
        return std::unexpected(allocatedMemory.error());
    }
    const VkDeviceMemory memory = allocatedMemory.value();
    const auto bound = m_buffer_allocator.bindBufferMemory(buffer, memory, 0u);
    if (!bound.has_value()) {
        m_buffer_allocator.freeMemory(memory);
        m_buffer_allocator.destroyBuffer(buffer);
        return std::unexpected(bound.error());
    }
    DriverBacking backing;
    backing.m_backing_identifier = m_next_backing_identifier++;
    backing.m_backing_generation = 1u;
    backing.m_capability_mask = 0u;
    m_buffer_backings.insert_or_assign(backing.m_backing_identifier,
                                       BufferBacking{buffer, memory, request.m_byte_size});
    return backing;
}

std::expected<Rendering::Interoperability::ResourceDriver::DriverBacking, std::string_view>
VulkanResourceDriver::createImage(const ImageAllocationRequest& request) {
    (void) request;
    return std::unexpected("image allocation is not implemented yet");
}

void VulkanResourceDriver::destroyBacking(std::uint64_t backingIdentifier) noexcept {
    const auto backingIterator = m_buffer_backings.find(backingIdentifier);
    if (backingIterator == m_buffer_backings.end()) {
        return;
    }
    m_buffer_allocator.destroyBuffer(backingIterator->second.m_buffer);
    m_buffer_allocator.freeMemory(backingIterator->second.m_memory);
    m_buffer_backings.erase(backingIterator);
}

bool VulkanResourceDriver::containsBacking(std::uint64_t backingIdentifier) const noexcept {
    return m_buffer_backings.find(backingIdentifier) != m_buffer_backings.end();
}

} // namespace BarriEww
