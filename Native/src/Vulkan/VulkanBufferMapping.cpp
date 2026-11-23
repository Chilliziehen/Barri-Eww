#include "BarriEww/Vulkan/VulkanBufferMapping.hpp"

namespace BarriEww {
namespace {

constexpr std::uint64_t m_neutral_transfer_source = 128u;
constexpr std::uint64_t m_neutral_transfer_destination = 256u;
constexpr std::uint64_t m_neutral_sampled = 1u;
constexpr std::uint64_t m_neutral_storage = 8u;
constexpr std::uint64_t m_neutral_vertex = 16u;
constexpr std::uint64_t m_neutral_index = 32u;
constexpr std::uint64_t m_neutral_indirect = 64u;
constexpr std::uint64_t m_neutral_uniform = 512u;
constexpr std::uint64_t m_neutral_device_address = 4096u;
constexpr std::uint64_t m_defined_buffer_usage_bits = m_neutral_transfer_source
    | m_neutral_transfer_destination | m_neutral_sampled | m_neutral_storage | m_neutral_vertex
    | m_neutral_index | m_neutral_indirect | m_neutral_uniform | m_neutral_device_address;

} // namespace

std::optional<VkBufferUsageFlags> mapBufferUsageMask(std::uint64_t usageMask) noexcept {
    if (usageMask == 0u || (usageMask & ~m_defined_buffer_usage_bits) != 0u) {
        return std::nullopt;
    }
    VkBufferUsageFlags flags = 0u;
    if ((usageMask & m_neutral_transfer_source) != 0u) {
        flags |= VK_BUFFER_USAGE_TRANSFER_SRC_BIT;
    }
    if ((usageMask & m_neutral_transfer_destination) != 0u) {
        flags |= VK_BUFFER_USAGE_TRANSFER_DST_BIT;
    }
    if ((usageMask & m_neutral_sampled) != 0u) {
        flags |= VK_BUFFER_USAGE_UNIFORM_TEXEL_BUFFER_BIT;
    }
    if ((usageMask & m_neutral_storage) != 0u) {
        flags |= VK_BUFFER_USAGE_STORAGE_TEXEL_BUFFER_BIT
            | VK_BUFFER_USAGE_STORAGE_BUFFER_BIT;
    }
    if ((usageMask & m_neutral_vertex) != 0u) {
        flags |= VK_BUFFER_USAGE_VERTEX_BUFFER_BIT;
    }
    if ((usageMask & m_neutral_index) != 0u) {
        flags |= VK_BUFFER_USAGE_INDEX_BUFFER_BIT;
    }
    if ((usageMask & m_neutral_indirect) != 0u) {
        flags |= VK_BUFFER_USAGE_INDIRECT_BUFFER_BIT;
    }
    if ((usageMask & m_neutral_uniform) != 0u) {
        flags |= VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT;
    }
    if ((usageMask & m_neutral_device_address) != 0u) {
        flags |= VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT;
    }
    return flags;
}

std::optional<VkMemoryPropertyFlags> bufferMemoryProperties(
    std::uint32_t memoryKind) noexcept {
    switch (memoryKind) {
        case 0u:
        case 1u: return VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT;
        case 2u:
            return VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT
                | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT;
        case 3u:
            return VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT
                | VK_MEMORY_PROPERTY_HOST_CACHED_BIT;
        default: return std::nullopt;
    }
}

std::optional<std::uint32_t> selectMemoryTypeIndex(
    const VkPhysicalDeviceMemoryProperties& memoryProperties, std::uint32_t typeBits,
    VkMemoryPropertyFlags requiredProperties) noexcept {
    for (std::uint32_t typeIndex = 0u; typeIndex < memoryProperties.memoryTypeCount;
         ++typeIndex) {
        if ((typeBits & (1u << typeIndex)) == 0u) {
            continue;
        }
        const VkMemoryPropertyFlags availableProperties =
            memoryProperties.memoryTypes[typeIndex].propertyFlags;
        if ((availableProperties & requiredProperties) == requiredProperties) {
            return typeIndex;
        }
    }
    return std::nullopt;
}

} // namespace BarriEww
