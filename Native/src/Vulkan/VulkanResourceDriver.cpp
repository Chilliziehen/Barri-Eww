#include "BarriEww/Vulkan/VulkanResourceDriver.hpp"

#include "BarriEww/Vulkan/VulkanBufferMapping.hpp"
#include "BarriEww/Vulkan/VulkanImageMapping.hpp"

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
    if (m_image_allocator == nullptr) {
        return std::unexpected("no image allocator is attached");
    }
    const std::optional<VkImageUsageFlags> usageFlags =
        mapImageUsageMask(request.m_usage_mask);
    if (!usageFlags.has_value()) {
        return std::unexpected("image usage mask has no Vulkan equivalent");
    }
    const std::optional<VkImageCreateInfo> createInfo =
        createImageCreateInfo(request, usageFlags.value());
    if (!createInfo.has_value()) {
        return std::unexpected("image description has no Vulkan equivalent");
    }
    const auto createdImage = m_image_allocator->createImage(createInfo.value());
    if (!createdImage.has_value()) {
        return std::unexpected(createdImage.error());
    }
    const VkImage image = createdImage.value();
    const VkMemoryRequirements requirements =
        m_image_allocator->imageMemoryRequirements(image);
    const auto memoryTypeIndex = m_image_allocator->selectMemoryType(
        requirements.memoryTypeBits, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
    if (!memoryTypeIndex.has_value()) {
        m_image_allocator->destroyImage(image);
        return std::unexpected(memoryTypeIndex.error());
    }
    const auto allocatedMemory =
        m_image_allocator->allocateMemory(requirements.size, memoryTypeIndex.value());
    if (!allocatedMemory.has_value()) {
        m_image_allocator->destroyImage(image);
        return std::unexpected(allocatedMemory.error());
    }
    const VkDeviceMemory memory = allocatedMemory.value();
    const auto bound = m_image_allocator->bindImageMemory(image, memory, 0u);
    if (!bound.has_value()) {
        m_image_allocator->freeMemory(memory);
        m_image_allocator->destroyImage(image);
        return std::unexpected(bound.error());
    }
    DriverBacking backing;
    backing.m_backing_identifier = m_next_backing_identifier++;
    backing.m_backing_generation = 1u;
    backing.m_capability_mask = 0u;
    m_image_backings.insert_or_assign(backing.m_backing_identifier,
                                      ImageBacking{image, memory});
    return backing;
}

std::expected<VulkanResourceDriver::DriverBacking, std::string_view>
VulkanResourceDriver::importExternalImage(VkImage image) {
    if (image == VK_NULL_HANDLE) {
        return std::unexpected("imported image handle is required");
    }
    DriverBacking backing;
    backing.m_backing_identifier = m_next_backing_identifier++;
    backing.m_backing_generation = 1u;
    backing.m_capability_mask = 0u;
    m_image_backings.insert_or_assign(backing.m_backing_identifier,
                                      ImageBacking{image, VK_NULL_HANDLE, true});
    return backing;
}

std::expected<VulkanResourceDriver::DriverBacking, std::string_view>
VulkanResourceDriver::importExternalBuffer(VkBuffer buffer, std::uint64_t byteSize) {
    if (buffer == VK_NULL_HANDLE || byteSize == 0u) {
        return std::unexpected("imported buffer handle and byte size are required");
    }
    DriverBacking backing;
    backing.m_backing_identifier = m_next_backing_identifier++;
    backing.m_backing_generation = 1u;
    backing.m_capability_mask = 0u;
    m_buffer_backings.insert_or_assign(backing.m_backing_identifier,
                                       BufferBacking{buffer, VK_NULL_HANDLE, byteSize, true});
    return backing;
}

void VulkanResourceDriver::destroyBacking(std::uint64_t backingIdentifier) noexcept {
    const auto bufferIterator = m_buffer_backings.find(backingIdentifier);
    if (bufferIterator != m_buffer_backings.end()) {
        if (!bufferIterator->second.m_is_borrowed) {
            m_buffer_allocator.destroyBuffer(bufferIterator->second.m_buffer);
            m_buffer_allocator.freeMemory(bufferIterator->second.m_memory);
        }
        m_buffer_backings.erase(bufferIterator);
        return;
    }
    if (m_image_allocator == nullptr) {
        return;
    }
    const auto imageIterator = m_image_backings.find(backingIdentifier);
    if (imageIterator == m_image_backings.end()) {
        return;
    }
    if (!imageIterator->second.m_is_borrowed) {
        m_image_allocator->destroyImage(imageIterator->second.m_image);
        m_image_allocator->freeMemory(imageIterator->second.m_memory);
    }
    m_image_backings.erase(imageIterator);
}

std::optional<VulkanBufferHandles> VulkanResourceDriver::getBuffer(
    std::uint64_t backingIdentifier) const noexcept {
    const auto backingIterator = m_buffer_backings.find(backingIdentifier);
    if (backingIterator == m_buffer_backings.end()) {
        return std::nullopt;
    }
    VulkanBufferHandles handles;
    handles.m_buffer = backingIterator->second.m_buffer;
    handles.m_memory = backingIterator->second.m_memory;
    handles.m_byte_size = backingIterator->second.m_byte_size;
    return handles;
}

std::optional<VulkanImageHandles> VulkanResourceDriver::getImage(
    std::uint64_t backingIdentifier) const noexcept {
    const auto backingIterator = m_image_backings.find(backingIdentifier);
    if (backingIterator == m_image_backings.end()) {
        return std::nullopt;
    }
    VulkanImageHandles handles;
    handles.m_image = backingIterator->second.m_image;
    handles.m_memory = backingIterator->second.m_memory;
    return handles;
}

bool VulkanResourceDriver::containsBacking(std::uint64_t backingIdentifier) const noexcept {
    return m_buffer_backings.find(backingIdentifier) != m_buffer_backings.end()
        || m_image_backings.find(backingIdentifier) != m_image_backings.end();
}

} // namespace BarriEww
