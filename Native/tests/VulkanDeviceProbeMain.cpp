#include "BarriEww/Rendering/Foundation/ResourceRange.hpp"
#include "BarriEww/Rendering/Interoperability/FrameResourceTable.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingCommandLayout.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingCommandStream.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingProtocol.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRuntime.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRuntimeBoundary.hpp"
#include "BarriEww/Rendering/Interoperability/ResourceDriver.hpp"
#include "BarriEww/Rendering/Interoperability/ResourceSlot.hpp"
#include "BarriEww/Vulkan/RenderingCommandDispatcher.hpp"
#include "BarriEww/Vulkan/VkDeviceBufferAllocator.hpp"
#include "BarriEww/Vulkan/VkDeviceCommandBackend.hpp"
#include "BarriEww/Vulkan/VkDeviceCommandSink.hpp"
#include "BarriEww/Vulkan/VkDeviceImageAllocator.hpp"
#include "BarriEww/Vulkan/VkDeviceUploadBackend.hpp"
#include "BarriEww/Vulkan/VulkanCommandPool.hpp"
#include "BarriEww/Vulkan/VulkanDeviceRuntimeBinding.hpp"
#include "BarriEww/Vulkan/VulkanFrameOutputReader.hpp"
#include "BarriEww/Vulkan/VulkanResourceDriver.hpp"
#include "BarriEww/Vulkan/VulkanSlotResolver.hpp"

#include <cstdio>
#include <cstring>
#include <expected>
#include <fstream>
#include <optional>
#include <span>
#include <string>
#include <string_view>
#include <vector>

#include <vulkan/vulkan.h>

namespace {

const char* deviceTypeName(VkPhysicalDeviceType deviceType) noexcept {
    switch (deviceType) {
        case VK_PHYSICAL_DEVICE_TYPE_INTEGRATED_GPU: return "integrated";
        case VK_PHYSICAL_DEVICE_TYPE_DISCRETE_GPU: return "discrete";
        case VK_PHYSICAL_DEVICE_TYPE_VIRTUAL_GPU: return "virtual";
        case VK_PHYSICAL_DEVICE_TYPE_CPU: return "cpu";
        default: return "other";
    }
}

std::optional<std::uint32_t> findGraphicsQueueFamily(VkPhysicalDevice physicalDevice) {
    std::uint32_t familyCount = 0u;
    vkGetPhysicalDeviceQueueFamilyProperties(physicalDevice, &familyCount, nullptr);
    std::vector<VkQueueFamilyProperties> families(familyCount);
    vkGetPhysicalDeviceQueueFamilyProperties(physicalDevice, &familyCount, families.data());
    for (std::uint32_t familyIndex = 0u; familyIndex < familyCount; ++familyIndex) {
        if ((families[familyIndex].queueFlags & VK_QUEUE_GRAPHICS_BIT) != 0u) {
            return familyIndex;
        }
    }
    return std::nullopt;
}

std::vector<std::byte> readFixture(const char* fileName) {
    const std::string absoluteFilePath =
        std::string(BARRIEWW_TEST_DATA_DIRECTORY) + "/RenderingProtocol/" + fileName;
    std::ifstream fileStream(absoluteFilePath, std::ios::binary | std::ios::ate);
    if (!fileStream.is_open()) {
        std::printf("cannot open fixture %s\n", absoluteFilePath.c_str());
        return {};
    }
    const std::streamsize fileByteCount = fileStream.tellg();
    fileStream.seekg(0);
    std::vector<std::byte> fileBytes(static_cast<std::size_t>(fileByteCount));
    fileStream.read(reinterpret_cast<char*>(fileBytes.data()), fileByteCount);
    return fileBytes;
}

std::uint32_t readUint32(std::span<const std::byte> bytes, std::size_t offset) {
    std::uint32_t value = 0u;
    for (std::size_t byteIndex = 0u; byteIndex < 4u; ++byteIndex) {
        value |= std::to_integer<std::uint32_t>(bytes[offset + byteIndex]) << (8u * byteIndex);
    }
    return value;
}

std::uint64_t readUint64(std::span<const std::byte> bytes, std::size_t offset) {
    std::uint64_t value = 0u;
    for (std::size_t byteIndex = 0u; byteIndex < 8u; ++byteIndex) {
        value |= std::to_integer<std::uint64_t>(bytes[offset + byteIndex]) << (8u * byteIndex);
    }
    return value;
}

void writeUint16(std::span<std::byte> bytes, std::size_t offset, std::uint16_t value) {
    bytes[offset] = static_cast<std::byte>(value & 0xFFu);
    bytes[offset + 1u] = static_cast<std::byte>((value >> 8u) & 0xFFu);
}

void writeUint32(std::span<std::byte> bytes, std::size_t offset, std::uint32_t value) {
    for (std::size_t byteIndex = 0u; byteIndex < 4u; ++byteIndex) {
        bytes[offset + byteIndex] =
            static_cast<std::byte>((value >> (8u * byteIndex)) & 0xFFu);
    }
}

void writeFloat(std::span<std::byte> bytes, std::size_t offset, float value) {
    std::uint32_t bits = 0u;
    static_assert(sizeof(bits) == sizeof(value));
    std::memcpy(&bits, &value, sizeof(bits));
    writeUint32(bytes, offset, bits);
}

/**
 * Records one real depth clear through the production dispatcher and reads the depth image back
 * through a host-visible buffer, so the clear proof does not depend on any fake sink.
 */
bool runDepthClearProbe(BarriEww::VulkanResourceDriver& driver,
                        BarriEww::VkDeviceUploadBackend& uploadBackend,
                        BarriEww::VkDeviceCommandBackend& commandBackend, VkDevice logicalDevice,
                        VkQueue graphicsQueue, std::uint32_t graphicsQueueFamily) {
    using namespace BarriEww::Rendering;
    using namespace BarriEww::Rendering::Interoperability;

    constexpr std::uint32_t m_width = 64u;
    constexpr std::uint32_t m_height = 64u;
    constexpr float m_clear_depth = 1.0f;

    ResourceDriver::ImageAllocationRequest imageRequest;
    imageRequest.m_format = 5u; // D32_SFLOAT
    imageRequest.m_width = m_width;
    imageRequest.m_height = m_height;
    imageRequest.m_depth = 1u;
    imageRequest.m_mipmap_level_count = 1u;
    imageRequest.m_layer_count = 1u;
    imageRequest.m_sample_count = 1u;
    imageRequest.m_dimension = 2u;
    /* depth/stencil attachment + transfer source + transfer destination */
    imageRequest.m_usage_mask = 4u | 128u | 256u;
    const auto imageBacking = driver.createImage(imageRequest);
    if (!imageBacking.has_value()) {
        std::printf("clear probe: createImage failed: %s\n",
                    std::string(imageBacking.error()).c_str());
        return false;
    }

    ResourceDriver::BufferAllocationRequest readbackRequest;
    readbackRequest.m_byte_size = static_cast<std::uint64_t>(m_width) * m_height * 4u;
    readbackRequest.m_alignment = 4u;
    readbackRequest.m_usage_mask = 256u; // transfer destination
    readbackRequest.m_memory_kind = 2u;  // host visible coherent
    const auto readbackBacking = driver.createBuffer(readbackRequest);
    if (!readbackBacking.has_value()) {
        std::printf("clear probe: readback createBuffer failed: %s\n",
                    std::string(readbackBacking.error()).c_str());
        driver.destroyBacking(imageBacking->m_backing_identifier);
        return false;
    }
    const auto imageHandles = driver.getImage(imageBacking->m_backing_identifier);
    const auto readbackHandles = driver.getBuffer(readbackBacking->m_backing_identifier);
    if (!imageHandles.has_value() || !readbackHandles.has_value()) {
        std::printf("clear probe: backing handles unavailable\n");
        driver.destroyBacking(imageBacking->m_backing_identifier);
        driver.destroyBacking(readbackBacking->m_backing_identifier);
        return false;
    }

    Foundation::ResourceHandle slotHandle{1u, 0u, 1u, Foundation::ResourceKind::IMAGE};
    Foundation::ResourceRange slotRange;
    slotRange.m_kind = Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES;
    slotRange.m_aspect_mask = Foundation::ResourceRange::m_depth_aspect_mask;
    slotRange.m_mipmap_level_count = 1u;
    slotRange.m_array_layer_count = 1u;

    ResourceSlot slot;
    slot.m_resource_handle = slotHandle;
    slot.m_resource_range = slotRange;
    slot.m_view_format = 5u;
    slot.m_view_kind = 2u;
    slot.m_table_entry_identifier = 1u;

    FrameResourceEntry entry;
    entry.m_resource_handle = slotHandle;
    entry.m_resource_range = slotRange;
    entry.m_backing_identifier = imageBacking->m_backing_identifier;
    entry.m_backing_generation = imageBacking->m_backing_generation;
    entry.m_table_entry_identifier = 1u;

    const std::vector<ResourceSlot> slots{slot};
    const std::vector<FrameResourceEntry> entries{entry};
    const RenderingResourceSections emptyResources;
    const BarriEww::VulkanSlotResolver resolver(driver, entries, emptyResources);

    std::vector<std::byte> commandBytes(
        RenderingCommandLayout::alignToEight(
            RenderingCommandLayout::m_clear_depth_minimum_byte_size),
        std::byte{0});
    const std::span<std::byte> commandView(commandBytes.data(), commandBytes.size());
    writeUint16(commandView, 0u, RenderingCommandLayout::m_opcode_clear_depth_stencil_image);
    writeUint16(commandView, 2u, 0u);
    writeUint32(commandView, 4u,
                RenderingCommandLayout::m_clear_depth_minimum_byte_size);
    writeUint32(commandView, RenderingCommandLayout::m_clear_depth_image_slot_offset, 0u);
    writeUint32(commandView, RenderingCommandLayout::m_clear_depth_layout_offset,
                static_cast<std::uint32_t>(VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL));
    writeFloat(commandView, RenderingCommandLayout::m_clear_depth_depth_value_offset,
               m_clear_depth);
    writeUint32(commandView, RenderingCommandLayout::m_clear_depth_stencil_value_offset, 0u);
    writeUint32(commandView, RenderingCommandLayout::m_clear_depth_aspect_mask_offset,
                Foundation::ResourceRange::m_depth_aspect_mask);
    writeUint32(commandView, RenderingCommandLayout::m_clear_depth_mip_count_offset, 1u);
    writeUint32(commandView, RenderingCommandLayout::m_clear_depth_layer_count_offset, 1u);

    const auto parsedCommands = RenderingCommandStreamParser::parse(
        std::span<const std::byte>(commandBytes.data(), commandBytes.size()));
    if (!parsedCommands.has_value()) {
        std::printf("clear probe: command stream rejected: %s\n",
                    std::string(parsedCommands.error()).c_str());
        driver.destroyBacking(imageBacking->m_backing_identifier);
        driver.destroyBacking(readbackBacking->m_backing_identifier);
        return false;
    }

    BarriEww::VulkanCommandPool commandPool(commandBackend, graphicsQueueFamily, graphicsQueue);
    const BarriEww::RenderingCommandBindingState bindingState;
    const auto executed = commandPool.execute(
        [&](VkCommandBuffer commandBuffer) -> std::expected<void, std::string_view> {
            BarriEww::VkDeviceCommandSink sink(commandBuffer);
            BarriEww::RenderingCommandDispatcher dispatcher(resolver, slots, bindingState, sink);
            uploadBackend.cmdImageBarrier(commandBuffer, imageHandles->m_image,
                                          VK_IMAGE_LAYOUT_UNDEFINED,
                                          VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                                          VK_IMAGE_ASPECT_DEPTH_BIT, 0u, 1u);
            const auto dispatchResult = dispatcher.dispatch(parsedCommands.value());
            if (!dispatchResult.has_value()) {
                return dispatchResult;
            }
            uploadBackend.cmdImageBarrier(commandBuffer, imageHandles->m_image,
                                          VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                                          VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                                          VK_IMAGE_ASPECT_DEPTH_BIT, 0u, 1u);
            VkBufferImageCopy copyRegion{};
            copyRegion.imageSubresource.aspectMask = VK_IMAGE_ASPECT_DEPTH_BIT;
            copyRegion.imageSubresource.layerCount = 1u;
            copyRegion.imageExtent.width = m_width;
            copyRegion.imageExtent.height = m_height;
            copyRegion.imageExtent.depth = 1u;
            vkCmdCopyImageToBuffer(commandBuffer, imageHandles->m_image,
                                   VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                                   readbackHandles->m_buffer, 1u, &copyRegion);
            return std::expected<void, std::string_view>{};
        },
        5000000000u);
    if (!executed.has_value()) {
        std::printf("clear probe: submission failed: %s\n",
                    std::string(executed.error()).c_str());
        driver.destroyBacking(imageBacking->m_backing_identifier);
        driver.destroyBacking(readbackBacking->m_backing_identifier);
        return false;
    }

    void* mappedBytes = nullptr;
    if (vkMapMemory(logicalDevice, readbackHandles->m_memory, 0u, readbackHandles->m_byte_size,
                    0u, &mappedBytes)
            != VK_SUCCESS
        || mappedBytes == nullptr) {
        std::printf("clear probe: readback map failed\n");
        driver.destroyBacking(imageBacking->m_backing_identifier);
        driver.destroyBacking(readbackBacking->m_backing_identifier);
        return false;
    }
    const float* depths = static_cast<const float*>(mappedBytes);
    const std::size_t texelCount = static_cast<std::size_t>(m_width) * m_height;
    std::size_t clearedTexelCount = 0u;
    for (std::size_t texelIndex = 0u; texelIndex < texelCount; ++texelIndex) {
        if (depths[texelIndex] == m_clear_depth) {
            ++clearedTexelCount;
        }
    }
    std::printf("clear probe: depths[0]=%f cleared texels=%zu/%zu\n",
                static_cast<double>(depths[0]), clearedTexelCount, texelCount);
    vkUnmapMemory(logicalDevice, readbackHandles->m_memory);
    driver.destroyBacking(readbackBacking->m_backing_identifier);
    driver.destroyBacking(imageBacking->m_backing_identifier);
    return clearedTexelCount == texelCount;
}

/**
 * @brief Copies a genuinely cleared colour image into a second image through the production sink and
 *        reads the destination back, so the copy path is proven on the device rather than only by
 *        fake sinks.
 *
 * @param BarriEww::VulkanResourceDriver& driver Resource driver of the probe device
 * @param BarriEww::VkDeviceUploadBackend& uploadBackend Barriers and staging
 * @param BarriEww::VkDeviceCommandBackend& commandBackend Command pool and submission
 * @param VkDevice logicalDevice Probe device
 * @param VkQueue graphicsQueue Probe queue
 * @param std::uint32_t graphicsQueueFamily Family of that queue
 * @return bool Whether every destination texel carries the copied colour
 */
bool runColourCopyProbe(BarriEww::VulkanResourceDriver& driver,
                        BarriEww::VkDeviceUploadBackend& uploadBackend,
                        BarriEww::VkDeviceCommandBackend& commandBackend, VkDevice logicalDevice,
                        VkQueue graphicsQueue, std::uint32_t graphicsQueueFamily) {
    using namespace BarriEww::Rendering;
    using namespace BarriEww::Rendering::Interoperability;

    constexpr std::uint32_t m_width = 32u;
    constexpr std::uint32_t m_height = 32u;
    constexpr float m_clear_color[4] = {0.25f, 0.5f, 0.75f, 1.0f};

    ResourceDriver::ImageAllocationRequest imageRequest;
    imageRequest.m_format = 1u; // R8G8B8A8_UNORM
    imageRequest.m_width = m_width;
    imageRequest.m_height = m_height;
    imageRequest.m_depth = 1u;
    imageRequest.m_mipmap_level_count = 1u;
    imageRequest.m_layer_count = 1u;
    imageRequest.m_sample_count = 1u;
    imageRequest.m_dimension = 2u;
    /* colour attachment + transfer source + transfer destination */
    imageRequest.m_usage_mask = 2u | 128u | 256u;
    const auto sourceBacking = driver.createImage(imageRequest);
    const auto destinationBacking = driver.createImage(imageRequest);
    if (!sourceBacking.has_value() || !destinationBacking.has_value()) {
        std::printf("copy probe: createImage failed\n");
        if (sourceBacking.has_value()) {
            driver.destroyBacking(sourceBacking->m_backing_identifier);
        }
        if (destinationBacking.has_value()) {
            driver.destroyBacking(destinationBacking->m_backing_identifier);
        }
        return false;
    }
    const auto sourceHandles = driver.getImage(sourceBacking->m_backing_identifier);
    const auto destinationHandles = driver.getImage(destinationBacking->m_backing_identifier);
    if (!sourceHandles.has_value() || !destinationHandles.has_value()) {
        std::printf("copy probe: image handles unavailable\n");
        driver.destroyBacking(sourceBacking->m_backing_identifier);
        driver.destroyBacking(destinationBacking->m_backing_identifier);
        return false;
    }

    BarriEww::VulkanCommandPool commandPool(commandBackend, graphicsQueueFamily, graphicsQueue);
    const auto copied = commandPool.execute(
        [&](VkCommandBuffer commandBuffer) -> std::expected<void, std::string_view> {
            BarriEww::VkDeviceCommandSink sink(commandBuffer);
            sink.cmdClearColorImage(sourceHandles->m_image, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                                    m_clear_color, VK_IMAGE_ASPECT_COLOR_BIT, 0u, 1u, 0u, 1u);
            VkExtent3D extent{m_width, m_height, 1u};
            sink.cmdCopyImage(sourceHandles->m_image, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                              destinationHandles->m_image,
                              VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, VK_IMAGE_ASPECT_COLOR_BIT,
                              0u, 0u, 0u, 0u, 1u, extent);
            uploadBackend.cmdImageBarrier(commandBuffer, destinationHandles->m_image,
                                          VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                                          VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                                          VK_IMAGE_ASPECT_COLOR_BIT, 0u, 1u);
            return std::expected<void, std::string_view>{};
        },
        5000000000u);
    if (!copied.has_value()) {
        std::printf("copy probe: submission failed: %s\n", std::string(copied.error()).c_str());
        driver.destroyBacking(sourceBacking->m_backing_identifier);
        driver.destroyBacking(destinationBacking->m_backing_identifier);
        return false;
    }

    Foundation::ResourceHandle handle{1u, 0u, 1u, Foundation::ResourceKind::IMAGE};
    Foundation::ResourceRange range;
    range.m_kind = Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES;
    range.m_aspect_mask = Foundation::ResourceRange::m_color_aspect_mask;
    range.m_mipmap_level_count = 1u;
    range.m_array_layer_count = 1u;

    FrameOutputEntry outputEntry;
    outputEntry.m_output_name = "probe.copy";
    outputEntry.m_resource_handle = handle;
    outputEntry.m_resource_range = range;
    outputEntry.m_output_kind = Graph::GraphOutputKind::READBACK;
    outputEntry.m_width = m_width;
    outputEntry.m_height = m_height;
    outputEntry.m_depth = 1u;
    outputEntry.m_texel_byte_size = 4u;

    FrameResourceEntry tableEntry;
    tableEntry.m_resource_handle = handle;
    tableEntry.m_resource_range = range;
    tableEntry.m_backing_identifier = destinationBacking->m_backing_identifier;
    tableEntry.m_backing_generation = destinationBacking->m_backing_generation;
    tableEntry.m_table_entry_identifier = 1u;
    const std::vector<FrameResourceEntry> tableEntries{tableEntry};
    FrameResourceTable frameTable(1u, tableEntries);

    BarriEww::VulkanFrameOutputReader reader(logicalDevice, driver, commandBackend, uploadBackend,
                                             graphicsQueue, graphicsQueueFamily);
    const std::uint64_t byteCount = static_cast<std::uint64_t>(m_width) * m_height * 4u;
    const auto readbackBytes = reader.read(frameTable, outputEntry, 0u,
                                           static_cast<std::uint32_t>(byteCount), 5000000000u);
    if (!readbackBytes.has_value()) {
        std::printf("copy probe: read failed: %s\n", std::string(readbackBytes.error()).c_str());
        driver.destroyBacking(sourceBacking->m_backing_identifier);
        driver.destroyBacking(destinationBacking->m_backing_identifier);
        return false;
    }
    const auto* texels = reinterpret_cast<const std::uint8_t*>(readbackBytes->data());
    std::size_t matchingTexelCount = 0u;
    const std::size_t texelCount = static_cast<std::size_t>(m_width) * m_height;
    for (std::size_t texelIndex = 0u; texelIndex < texelCount; ++texelIndex) {
        const std::uint8_t* texel = texels + texelIndex * 4u;
        if (texel[0] == 64u && texel[1] == 128u && texel[2] == 191u && texel[3] == 255u) {
            ++matchingTexelCount;
        }
    }
    std::printf("copy probe: computed texels=%zu/%zu\n", matchingTexelCount, texelCount);
    const bool isComplete = matchingTexelCount == texelCount;
    driver.destroyBacking(sourceBacking->m_backing_identifier);
    driver.destroyBacking(destinationBacking->m_backing_identifier);
    return isComplete;
}

/**
 * Clears a colour image on the device, then reads it back through the production frame output
 * reader, so the readback step itself is proven against real Vulkan.
 */
bool runColourReadbackProbe(BarriEww::VulkanResourceDriver& driver,
                            BarriEww::VkDeviceUploadBackend& uploadBackend,
                            BarriEww::VkDeviceCommandBackend& commandBackend, VkDevice logicalDevice,
                            VkQueue graphicsQueue, std::uint32_t graphicsQueueFamily) {
    using namespace BarriEww::Rendering;
    using namespace BarriEww::Rendering::Interoperability;

    constexpr std::uint32_t m_width = 32u;
    constexpr std::uint32_t m_height = 32u;
    constexpr float m_clear_color[4] = {0.25f, 0.5f, 0.75f, 1.0f};

    ResourceDriver::ImageAllocationRequest imageRequest;
    imageRequest.m_format = 1u; // R8G8B8A8_UNORM
    imageRequest.m_width = m_width;
    imageRequest.m_height = m_height;
    imageRequest.m_depth = 1u;
    imageRequest.m_mipmap_level_count = 1u;
    imageRequest.m_layer_count = 1u;
    imageRequest.m_sample_count = 1u;
    imageRequest.m_dimension = 2u;
    imageRequest.m_usage_mask = 2u | 128u; // colour attachment + transfer source
    const auto imageBacking = driver.createImage(imageRequest);
    if (!imageBacking.has_value()) {
        std::printf("readback probe: createImage failed: %s\n",
                    std::string(imageBacking.error()).c_str());
        return false;
    }
    const auto imageHandles = driver.getImage(imageBacking->m_backing_identifier);
    if (!imageHandles.has_value()) {
        std::printf("readback probe: image handles unavailable\n");
        driver.destroyBacking(imageBacking->m_backing_identifier);
        return false;
    }

    BarriEww::VulkanCommandPool commandPool(commandBackend, graphicsQueueFamily, graphicsQueue);
    const auto cleared = commandPool.execute(
        [&](VkCommandBuffer commandBuffer) -> std::expected<void, std::string_view> {
            uploadBackend.cmdImageBarrier(commandBuffer, imageHandles->m_image,
                                          VK_IMAGE_LAYOUT_UNDEFINED,
                                          VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                                          VK_IMAGE_ASPECT_COLOR_BIT, 0u, 1u);
            VkClearColorValue clearValue{};
            for (int component = 0; component < 4; ++component) {
                clearValue.float32[component] = m_clear_color[component];
            }
            VkImageSubresourceRange range{};
            range.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
            range.levelCount = 1u;
            range.layerCount = 1u;
            vkCmdClearColorImage(commandBuffer, imageHandles->m_image,
                                 VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, &clearValue, 1u, &range);
            uploadBackend.cmdImageBarrier(commandBuffer, imageHandles->m_image,
                                          VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                                          VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
                                          VK_IMAGE_ASPECT_COLOR_BIT, 0u, 1u);
            return std::expected<void, std::string_view>{};
        },
        5000000000u);
    if (!cleared.has_value()) {
        std::printf("readback probe: clear submission failed: %s\n",
                    std::string(cleared.error()).c_str());
        driver.destroyBacking(imageBacking->m_backing_identifier);
        return false;
    }

    Foundation::ResourceHandle handle{1u, 0u, 1u, Foundation::ResourceKind::IMAGE};
    Foundation::ResourceRange range;
    range.m_kind = Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES;
    range.m_aspect_mask = Foundation::ResourceRange::m_color_aspect_mask;
    range.m_mipmap_level_count = 1u;
    range.m_array_layer_count = 1u;

    FrameOutputEntry outputEntry;
    outputEntry.m_output_name = "probe.color";
    outputEntry.m_resource_handle = handle;
    outputEntry.m_resource_range = range;
    outputEntry.m_output_kind = Graph::GraphOutputKind::READBACK;
    outputEntry.m_width = m_width;
    outputEntry.m_height = m_height;
    outputEntry.m_depth = 1u;
    outputEntry.m_texel_byte_size = 4u;

    FrameResourceEntry tableEntry;
    tableEntry.m_resource_handle = handle;
    tableEntry.m_resource_range = range;
    tableEntry.m_backing_identifier = imageBacking->m_backing_identifier;
    tableEntry.m_backing_generation = imageBacking->m_backing_generation;
    tableEntry.m_table_entry_identifier = 1u;
    const std::vector<FrameResourceEntry> tableEntries{tableEntry};
    FrameResourceTable frameTable(1u, tableEntries);

    BarriEww::VulkanFrameOutputReader reader(logicalDevice, driver, commandBackend, uploadBackend,
                                             graphicsQueue, graphicsQueueFamily);
    const std::uint64_t byteCount =
        static_cast<std::uint64_t>(m_width) * m_height * 4u;
    const auto readbackBytes = reader.read(frameTable, outputEntry, 0u,
                                           static_cast<std::uint32_t>(byteCount), 5000000000u);
    if (!readbackBytes.has_value()) {
        std::printf("readback probe: read failed: %s\n",
                    std::string(readbackBytes.error()).c_str());
        driver.destroyBacking(imageBacking->m_backing_identifier);
        return false;
    }
    const auto* texels = reinterpret_cast<const std::uint8_t*>(readbackBytes->data());
    std::size_t matchingTexelCount = 0u;
    const std::size_t texelCount = static_cast<std::size_t>(m_width) * m_height;
    for (std::size_t texelIndex = 0u; texelIndex < texelCount; ++texelIndex) {
        const std::uint8_t* texel = texels + texelIndex * 4u;
        if (texel[0] == 64u && texel[1] == 128u && texel[2] == 191u && texel[3] == 255u) {
            ++matchingTexelCount;
        }
    }
    std::printf("readback probe: rgba(%u,%u,%u,%u) matching texels=%zu/%zu\n",
                static_cast<unsigned>(texels[0]), static_cast<unsigned>(texels[1]),
                static_cast<unsigned>(texels[2]), static_cast<unsigned>(texels[3]),
                matchingTexelCount, texelCount);
    driver.destroyBacking(imageBacking->m_backing_identifier);
    return matchingTexelCount == texelCount;
}

} // namespace

int main() {
    VkApplicationInfo applicationInfo{};
    applicationInfo.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO;
    applicationInfo.pApplicationName = "BarriEwwVulkanDeviceProbe";
    applicationInfo.applicationVersion = VK_MAKE_VERSION(1, 0, 0);
    applicationInfo.pEngineName = "BarriEww";
    applicationInfo.engineVersion = VK_MAKE_VERSION(1, 0, 0);
    applicationInfo.apiVersion = VK_API_VERSION_1_1;

    std::vector<const char*> instanceExtensions;
#if defined(__APPLE__)
    instanceExtensions.push_back(VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME);
    instanceExtensions.push_back(VK_KHR_GET_PHYSICAL_DEVICE_PROPERTIES_2_EXTENSION_NAME);
#endif
    VkInstanceCreateInfo instanceCreateInfo{};
    instanceCreateInfo.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
    instanceCreateInfo.pApplicationInfo = &applicationInfo;
    instanceCreateInfo.enabledExtensionCount =
        static_cast<std::uint32_t>(instanceExtensions.size());
    instanceCreateInfo.ppEnabledExtensionNames =
        instanceExtensions.empty() ? nullptr : instanceExtensions.data();
#if defined(__APPLE__)
    instanceCreateInfo.flags = VK_INSTANCE_CREATE_ENUMERATE_PORTABILITY_BIT_KHR;
#endif

    VkInstance instance = VK_NULL_HANDLE;
    if (vkCreateInstance(&instanceCreateInfo, nullptr, &instance) != VK_SUCCESS
        || instance == VK_NULL_HANDLE) {
        std::printf("vkCreateInstance failed\n");
        return 1;
    }
    std::printf("vkCreateInstance ok\n");

    std::uint32_t deviceCount = 0u;
    if (vkEnumeratePhysicalDevices(instance, &deviceCount, nullptr) != VK_SUCCESS
        || deviceCount == 0u) {
        std::printf("no physical device\n");
        vkDestroyInstance(instance, nullptr);
        return 2;
    }
    std::vector<VkPhysicalDevice> devices(deviceCount);
    vkEnumeratePhysicalDevices(instance, &deviceCount, devices.data());
    const VkPhysicalDevice physicalDevice = devices.front();
    VkPhysicalDeviceProperties properties{};
    vkGetPhysicalDeviceProperties(physicalDevice, &properties);
    std::printf("device: %s (%s) api=%u.%u.%u\n", properties.deviceName,
                deviceTypeName(properties.deviceType), VK_VERSION_MAJOR(properties.apiVersion),
                VK_VERSION_MINOR(properties.apiVersion),
                VK_VERSION_PATCH(properties.apiVersion));

    const std::optional<std::uint32_t> graphicsFamily =
        findGraphicsQueueFamily(physicalDevice);
    if (!graphicsFamily.has_value()) {
        std::printf("no graphics queue family\n");
        vkDestroyInstance(instance, nullptr);
        return 3;
    }
    const float queuePriority = 1.0f;
    VkDeviceQueueCreateInfo queueCreateInfo{};
    queueCreateInfo.sType = VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO;
    queueCreateInfo.queueFamilyIndex = graphicsFamily.value();
    queueCreateInfo.queueCount = 1u;
    queueCreateInfo.pQueuePriorities = &queuePriority;

    std::vector<VkExtensionProperties> availableExtensions;
    {
        std::uint32_t extensionCount = 0u;
        vkEnumerateDeviceExtensionProperties(physicalDevice, nullptr, &extensionCount, nullptr);
        availableExtensions.resize(extensionCount);
        vkEnumerateDeviceExtensionProperties(physicalDevice, nullptr, &extensionCount,
                                            availableExtensions.data());
        std::printf("device extensions (%u):", extensionCount);
        for (const VkExtensionProperties& extension : availableExtensions) {
            std::printf(" %s", extension.extensionName);
        }
        std::printf("\n");
    }

    const auto hasDeviceExtension = [&availableExtensions](const char* name) {
        for (const VkExtensionProperties& extension : availableExtensions) {
            if (std::strcmp(extension.extensionName, name) == 0) {
                return true;
            }
        }
        return false;
    };

    std::vector<const char*> deviceExtensions;
    // Only request optional extensions that this device actually advertises.
    if (hasDeviceExtension("VK_KHR_portability_subset")) {
        deviceExtensions.push_back("VK_KHR_portability_subset");
        std::printf("requesting VK_KHR_portability_subset\n");
    } else {
        std::printf("VK_KHR_portability_subset not advertised; not requesting\n");
    }
    VkPhysicalDeviceFeatures features{};
    VkDeviceCreateInfo deviceCreateInfo{};
    deviceCreateInfo.sType = VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO;
    deviceCreateInfo.queueCreateInfoCount = 1u;
    deviceCreateInfo.pQueueCreateInfos = &queueCreateInfo;
    deviceCreateInfo.pEnabledFeatures = &features;
    deviceCreateInfo.enabledExtensionCount =
        static_cast<std::uint32_t>(deviceExtensions.size());
    deviceCreateInfo.ppEnabledExtensionNames =
        deviceExtensions.empty() ? nullptr : deviceExtensions.data();

    VkDevice logicalDevice = VK_NULL_HANDLE;
    const VkResult createDeviceResult =
        vkCreateDevice(physicalDevice, &deviceCreateInfo, nullptr, &logicalDevice);
    if (createDeviceResult != VK_SUCCESS || logicalDevice == VK_NULL_HANDLE) {
        std::printf("vkCreateDevice failed: %d\n", static_cast<int>(createDeviceResult));
        vkDestroyInstance(instance, nullptr);
        return 4;
    }
    std::printf("vkCreateDevice ok (graphics family %u)\n", graphicsFamily.value());

    BarriEww::VkDeviceBufferAllocator bufferAllocator(physicalDevice, logicalDevice,
                                                      graphicsFamily.value());
    BarriEww::VkDeviceImageAllocator imageAllocator(physicalDevice, logicalDevice);
    BarriEww::VulkanResourceDriver driver(bufferAllocator, imageAllocator);

    BarriEww::Rendering::Interoperability::ResourceDriver::BufferAllocationRequest bufferRequest;
    bufferRequest.m_byte_size = 4096u;
    bufferRequest.m_alignment = 256u;
    bufferRequest.m_usage_mask = 128u | 512u;
    bufferRequest.m_memory_kind = 1u;
    const auto bufferBacking = driver.createBuffer(bufferRequest);
    if (!bufferBacking.has_value()) {
        std::printf("createBuffer failed: %s\n",
                    std::string(bufferBacking.error()).c_str());
    } else {
        std::printf("createBuffer ok: backing=%llu generation=%llu\n",
                    static_cast<unsigned long long>(bufferBacking->m_backing_identifier),
                    static_cast<unsigned long long>(bufferBacking->m_backing_generation));
        driver.destroyBacking(bufferBacking->m_backing_identifier);
        std::printf("destroyBacking(buffer) ok\n");
    }

    BarriEww::Rendering::Interoperability::ResourceDriver::ImageAllocationRequest imageRequest;
    imageRequest.m_format = 5u;
    imageRequest.m_width = 320u;
    imageRequest.m_height = 240u;
    imageRequest.m_depth = 1u;
    imageRequest.m_mipmap_level_count = 1u;
    imageRequest.m_layer_count = 1u;
    imageRequest.m_sample_count = 1u;
    imageRequest.m_dimension = 2u;
    imageRequest.m_usage_mask = 4u | 128u;
    const auto imageBacking = driver.createImage(imageRequest);
    if (!imageBacking.has_value()) {
        std::printf("createImage failed: %s\n",
                    std::string(imageBacking.error()).c_str());
    } else {
        std::printf("createImage ok: backing=%llu\n",
                    static_cast<unsigned long long>(imageBacking->m_backing_identifier));
        driver.destroyBacking(imageBacking->m_backing_identifier);
        std::printf("destroyBacking(image) ok\n");
    }

    VkQueue graphicsQueue = VK_NULL_HANDLE;
    vkGetDeviceQueue(logicalDevice, graphicsFamily.value(), 0u, &graphicsQueue);
    if (graphicsQueue == VK_NULL_HANDLE) {
        std::printf("vkGetDeviceQueue returned no queue\n");
        vkDeviceWaitIdle(logicalDevice);
        vkDestroyDevice(logicalDevice, nullptr);
        vkDestroyInstance(instance, nullptr);
        return 5;
    }

    using namespace BarriEww::Rendering::Interoperability;

    auto deviceBinding =
        BarriEww::VulkanDeviceRuntimeBinding::create(physicalDevice, logicalDevice, graphicsQueue,
                                                     graphicsFamily.value(), 11u);
    if (!deviceBinding.has_value()) {
        std::printf("VulkanDeviceRuntimeBinding failed: %s\n",
                    std::string(deviceBinding.error()).c_str());
        vkDeviceWaitIdle(logicalDevice);
        vkDestroyDevice(logicalDevice, nullptr);
        vkDestroyInstance(instance, nullptr);
        return 6;
    }
    std::printf("VulkanDeviceRuntimeBinding ok\n");

    RenderingRuntime::installBackendAttachment(
        &BarriEww::VulkanDeviceRuntimeBinding::attachWithContext, deviceBinding.value().get());
    std::uint32_t exitCode = 0u;
    {
        const std::vector<std::byte> createRequest =
            readFixture("RuntimeCreateRequestVersionOne.bin");
        std::vector<std::byte> createResponse(1024u, std::byte{0});
        const std::uint32_t createStatus = RenderingRuntimeBoundary::createRenderingRuntime(
            createRequest.data(), createRequest.size(), createResponse.data(),
            createResponse.size());
        const std::span<const std::byte> createResponseView(createResponse.data(),
                                                          createResponse.size());
        const std::uint64_t runtimeToken = readUint64(createResponseView, 32u);
        if (createStatus != RenderingProtocol::m_operation_status_success
            || runtimeToken == 0u) {
            std::printf("boundary create failed: status=%u\n", createStatus);
            exitCode = 7u;
        } else {
            std::printf("boundary create ok: runtime=%llu\n",
                        static_cast<unsigned long long>(runtimeToken));
        }

        if (exitCode == 0u) {
            const std::vector<std::byte> realizeRequest =
                readFixture("FrameRealizationRequestVersionOne.bin");
            std::vector<std::byte> realizeResponse(4096u, std::byte{0});
            const std::uint32_t realizeStatus = RenderingRuntimeBoundary::realizeRenderingFrame(
                runtimeToken, realizeRequest.data(), realizeRequest.size(),
                realizeResponse.data(), realizeResponse.size());
            const std::span<const std::byte> realizeResponseView(realizeResponse.data(),
                                                               realizeResponse.size());
            const std::uint64_t frameTableToken = readUint64(realizeResponseView, 40u);
            if (realizeStatus != RenderingProtocol::m_operation_status_success) {
                std::printf("realize failed: status=%u\n", realizeStatus);
                exitCode = 8u;
            } else {
                std::printf("realize ok: frameTable=%llu\n",
                            static_cast<unsigned long long>(frameTableToken));
            }

            std::vector<std::byte> releaseResponse(512u, std::byte{0});
            const std::uint32_t releaseStatus =
                RenderingRuntimeBoundary::releaseRenderingFrameResources(
                    runtimeToken, frameTableToken, releaseResponse.data(),
                    releaseResponse.size());
            std::printf("releaseFrameResources status=%u\n", releaseStatus);

            std::vector<std::byte> drainResponse(512u, std::byte{0});
            const std::uint32_t drainStatus = RenderingRuntimeBoundary::drainRenderingRuntime(
                runtimeToken, 1000000000u, drainResponse.data(), drainResponse.size());
            std::printf("drain status=%u\n", drainStatus);

            std::vector<std::byte> destroyResponse(512u, std::byte{0});
            const std::uint32_t destroyStatus =
                RenderingRuntimeBoundary::destroyRenderingRuntime(
                    runtimeToken, destroyResponse.data(), destroyResponse.size());
            std::printf("destroy status=%u\n", destroyStatus);
        }
    }
    RenderingRuntime::installBackendAttachment(nullptr, nullptr);
    RenderingRuntime::getRuntimeRegistry().collectUnreferenced();

    BarriEww::VkDeviceUploadBackend uploadBackend(physicalDevice, logicalDevice);
    BarriEww::VkDeviceCommandBackend commandBackend(logicalDevice, graphicsQueue);
    if (!runDepthClearProbe(driver, uploadBackend, commandBackend, logicalDevice, graphicsQueue,
                            graphicsFamily.value())
        && exitCode == 0u) {
        exitCode = 9u;
    }
    if (!runColourReadbackProbe(driver, uploadBackend, commandBackend, logicalDevice,
                                graphicsQueue, graphicsFamily.value())
        && exitCode == 0u) {
        exitCode = 10u;
    }
    if (!runColourCopyProbe(driver, uploadBackend, commandBackend, logicalDevice, graphicsQueue,
                            graphicsFamily.value())
        && exitCode == 0u) {
        exitCode = 11u;
    }

    vkDeviceWaitIdle(logicalDevice);
    vkDestroyDevice(logicalDevice, nullptr);
    vkDestroyInstance(instance, nullptr);
    std::printf("probe finished\n");
    return static_cast<int>(exitCode);
}
