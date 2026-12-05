#include "BarriEww/Rendering/Foundation/ResourceRange.hpp"
#include "BarriEww/Rendering/Interoperability/ExecutionTicket.hpp"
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
#include <memory>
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

void writeUint64(std::span<std::byte> bytes, std::size_t offset, std::uint64_t value) {
    for (std::size_t byteIndex = 0u; byteIndex < 8u; ++byteIndex) {
        bytes[offset + byteIndex] =
            static_cast<std::byte>((value >> (8u * byteIndex)) & 0xFFu);
    }
}

/**
 * @brief Locates one section payload inside a response envelope, using the directory layout the
 *        boundary writes (type, stride, byte offset, element count and byte size per entry).
 * @param response Response bytes
 * @param sectionType Section to find
 * @return std::span<const std::byte> Section payload, or an empty span
 */
std::span<const std::byte> findResponseSection(std::span<const std::byte> response,
                                               std::uint32_t sectionType) {
    using BarriEww::Rendering::Interoperability::RenderingProtocol;
    if (response.size() < RenderingProtocol::m_response_header_byte_size
        || readUint32(response, RenderingProtocol::m_response_magic_offset)
            != RenderingProtocol::m_response_magic) {
        return {};
    }
    const std::uint32_t sectionCount =
        readUint32(response, RenderingProtocol::m_response_section_count_offset);
    for (std::uint32_t entryIndex = 0u; entryIndex < sectionCount; ++entryIndex) {
        const std::size_t entryOffset = RenderingProtocol::m_response_header_byte_size
            + static_cast<std::size_t>(entryIndex) * RenderingProtocol::m_section_entry_byte_size;
        if (entryOffset + RenderingProtocol::m_section_entry_byte_size > response.size()) {
            return {};
        }
        if (readUint32(response, entryOffset) != sectionType) {
            continue;
        }
        const std::uint64_t byteOffset = readUint64(response, entryOffset + 8u);
        const std::uint64_t byteSize = readUint64(response, entryOffset + 24u);
        if (byteOffset > response.size() || byteSize > response.size() - byteOffset) {
            return {};
        }
        return response.subspan(static_cast<std::size_t>(byteOffset),
                                static_cast<std::size_t>(byteSize));
    }
    return {};
}

/** Prints the detail text of a failed boundary response, so a probe failure names its cause. */
void printResponseFailure(const char* step, std::uint32_t status,
                          std::span<const std::byte> response) {
    const std::span<const std::byte> detail = findResponseSection(
        response, BarriEww::Rendering::Interoperability::RenderingProtocol::m_section_detail_text);
    std::printf("materialize probe: %s failed: status=%u detail=%.*s\n", step, status,
                static_cast<int>(detail.size()), reinterpret_cast<const char*>(detail.data()));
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
    imageRequest.m_usage_mask = 2u | 128u | 256u; // colour attachment + transfer source + destination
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

/**
 * @brief Runs the sampled composite frame through the exported 0.2 boundary. The two fixtures the
 *        Java encoder produced (a realize request with the material sections, an enqueue request
 *        naming the pipeline and binding slots and carrying the full-screen draw) are realized,
 *        enqueued, submitted and polled; then the recorder is asked how many pipelines and
 *        descriptor sets it materialized, and the presentation image is read back to see the
 *        drawn pixels. The host frame is RGBA8 and the presentation image BGRA8, so the draw must
 *        hand the surface the bytes in the surface's own order: a whole-image copy would leave the
 *        host's bytes in place and swap red and blue on screen.
 *
 * @param VkPhysicalDevice physicalDevice Probe device
 * @param VkDevice logicalDevice Probe device
 * @param VkQueue graphicsQueue Probe queue
 * @param std::uint32_t graphicsQueueFamily Family of that queue
 * @param BarriEww::VkDeviceUploadBackend& uploadBackend Barriers of the host image preparation
 * @param BarriEww::VkDeviceCommandBackend& commandBackend Submission of that preparation
 * @param BarriEww::VulkanResourceDriver& driver Owner of the two host images
 * @return bool Whether the frame completed with exactly one pipeline and one descriptor set, every
 *         presentation texel carries the reordered host colour, and teardown left nothing behind
 */
bool runMaterializeProbe(VkPhysicalDevice physicalDevice, VkDevice logicalDevice,
                         VkQueue graphicsQueue, std::uint32_t graphicsQueueFamily,
                         BarriEww::VkDeviceUploadBackend& uploadBackend,
                         BarriEww::VkDeviceCommandBackend& commandBackend,
                         BarriEww::VulkanResourceDriver& driver) {
    using namespace BarriEww::Rendering::Interoperability;
    using Protocol = BarriEww::Rendering::Interoperability::RenderingProtocol;

    constexpr std::uint32_t m_width = 16u;
    constexpr std::uint32_t m_height = 16u;
    /* The host frame is RGBA8 (code 1), the presentation image BGRA8 (code 2), as the fixtures
       declare them. */
    constexpr std::uint32_t m_source_format = 1u;
    constexpr std::uint32_t m_destination_format = 2u;
    constexpr std::uint64_t m_source_registration_token = 9001u;
    constexpr std::uint64_t m_destination_registration_token = 9002u;
    constexpr std::uint32_t m_execution_state_completed = 5u;
    constexpr std::uint64_t m_poll_budget_iterations = 100000u;
    constexpr std::size_t m_expected_materialized_count = 1u;
    constexpr float m_clear_color[4] = {0.25f, 0.5f, 0.75f, 1.0f};
    /* The logical colour above, stored by a BGRA8 target: blue 0.75, green 0.5, red 0.25. */
    constexpr std::uint8_t m_expected_bytes[4] = {191u, 128u, 64u, 255u};

    const std::vector<std::byte> createRequest =
        readFixture("RuntimeCreateRequestVersionOne.bin");
    const std::vector<std::byte> realizeRequest =
        readFixture("MaterialsRealizationRequestVersionOne.bin");
    const std::vector<std::byte> enqueueRequest =
        readFixture("MaterialsEnqueueRequestVersionOne.bin");
    if (createRequest.empty() || realizeRequest.empty() || enqueueRequest.empty()) {
        return false;
    }

    /* Host images under the tokens the fixtures request. The source sits in the colour-attachment
       layout the host leaves it in; the destination stays undefined until the scope clears it,
       like a freshly acquired swapchain image. */
    ResourceDriver::ImageAllocationRequest sourceRequest;
    sourceRequest.m_format = m_source_format;
    sourceRequest.m_width = m_width;
    sourceRequest.m_height = m_height;
    sourceRequest.m_depth = 1u;
    sourceRequest.m_mipmap_level_count = 1u;
    sourceRequest.m_layer_count = 1u;
    sourceRequest.m_sample_count = 1u;
    sourceRequest.m_dimension = 2u;
    /* sampled + colour attachment (the layout the host leaves it in) + transfer source +
       transfer destination (for the host clear) */
    sourceRequest.m_usage_mask = 1u | 2u | 128u | 256u;
    ResourceDriver::ImageAllocationRequest destinationRequest = sourceRequest;
    destinationRequest.m_format = m_destination_format;
    /* colour attachment + transfer source (the readback), like a swapchain image */
    destinationRequest.m_usage_mask = 2u | 128u;
    const auto sourceBacking = driver.createImage(sourceRequest);
    const auto destinationBacking = driver.createImage(destinationRequest);
    if (!sourceBacking.has_value() || !destinationBacking.has_value()) {
        std::printf("materialize probe: host createImage failed\n");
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
        std::printf("materialize probe: host image handles unavailable\n");
        driver.destroyBacking(destinationBacking->m_backing_identifier);
        driver.destroyBacking(sourceBacking->m_backing_identifier);
        return false;
    }

    BarriEww::VulkanCommandPool commandPool(commandBackend, graphicsQueueFamily, graphicsQueue);
    const auto prepared = commandPool.execute(
        [&](VkCommandBuffer commandBuffer) -> std::expected<void, std::string_view> {
            uploadBackend.cmdImageBarrier(commandBuffer, sourceHandles->m_image,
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
            vkCmdClearColorImage(commandBuffer, sourceHandles->m_image,
                                 VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, &clearValue, 1u, &range);
            uploadBackend.cmdImageBarrier(commandBuffer, sourceHandles->m_image,
                                          VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                                          VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
                                          VK_IMAGE_ASPECT_COLOR_BIT, 0u, 1u);
            return std::expected<void, std::string_view>{};
        },
        5000000000u);
    if (!prepared.has_value()) {
        std::printf("materialize probe: host image preparation failed: %s\n",
                    std::string(prepared.error()).c_str());
        driver.destroyBacking(destinationBacking->m_backing_identifier);
        driver.destroyBacking(sourceBacking->m_backing_identifier);
        return false;
    }

    std::vector<std::byte> response(65536u, std::byte{0});
    const std::span<const std::byte> responseView(response.data(), response.size());
    std::uint64_t runtimeToken = 0u;
    std::uint64_t frameTableToken = 0u;
    std::uint64_t ticketToken = 0u;
    std::size_t pipelineCount = 0u;
    std::size_t bindingCount = 0u;

    const auto runFrame = [&]() -> bool {
        const std::uint32_t createStatus = RenderingRuntimeBoundary::createRenderingRuntime(
            createRequest.data(), createRequest.size(), response.data(), response.size());
        runtimeToken = readUint64(responseView, 32u);
        if (createStatus != Protocol::m_operation_status_success || runtimeToken == 0u) {
            printResponseFailure("create", createStatus, responseView);
            return false;
        }
        /* The host path: the real handles go through the 0.2 boundary instead of a process hook. */
        const std::uint32_t attachStatus = RenderingRuntimeBoundary::attachVulkanDevice(
            runtimeToken, reinterpret_cast<std::uint64_t>(physicalDevice),
            reinterpret_cast<std::uint64_t>(logicalDevice),
            reinterpret_cast<std::uint64_t>(graphicsQueue), graphicsQueueFamily, response.data(),
            response.size());
        if (attachStatus != Protocol::m_operation_status_success) {
            printResponseFailure("attachVulkanDevice", attachStatus, responseView);
            return false;
        }
        const std::uint32_t sourceImportStatus = RenderingRuntimeBoundary::importExternalImage(
            runtimeToken, m_source_registration_token,
            reinterpret_cast<std::uint64_t>(sourceHandles->m_image), m_source_format, m_width,
            m_height, static_cast<std::uint32_t>(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL),
            response.data(), response.size());
        const std::uint32_t destinationImportStatus =
            RenderingRuntimeBoundary::importExternalImage(
                runtimeToken, m_destination_registration_token,
                reinterpret_cast<std::uint64_t>(destinationHandles->m_image),
                m_destination_format, m_width, m_height,
                static_cast<std::uint32_t>(VK_IMAGE_LAYOUT_UNDEFINED), response.data(),
                response.size());
        if (sourceImportStatus != Protocol::m_operation_status_success) {
            printResponseFailure("import source image", sourceImportStatus, responseView);
            return false;
        }
        if (destinationImportStatus != Protocol::m_operation_status_success) {
            printResponseFailure("import destination image", destinationImportStatus, responseView);
            return false;
        }

        const std::uint32_t realizeStatus = RenderingRuntimeBoundary::realizeRenderingFrame(
            runtimeToken, realizeRequest.data(), realizeRequest.size(), response.data(),
            response.size());
        frameTableToken = readUint64(responseView, Protocol::m_response_subject_token_offset);
        if (realizeStatus != Protocol::m_operation_status_success || frameTableToken == 0u) {
            printResponseFailure("realize", realizeStatus, responseView);
            return false;
        }
        /* The encoder cannot know the runtime's frame table token, so the harness binds it. */
        std::vector<std::byte> enqueueBytes = enqueueRequest;
        writeUint64(enqueueBytes, 80u, frameTableToken);
        const std::uint32_t enqueueStatus = RenderingRuntimeBoundary::enqueueRenderingFrame(
            runtimeToken, enqueueBytes.data(), enqueueBytes.size(), response.data(),
            response.size());
        ticketToken = readUint64(responseView, Protocol::m_response_subject_token_offset);
        if (enqueueStatus != Protocol::m_operation_status_success || ticketToken == 0u) {
            printResponseFailure("enqueue", enqueueStatus, responseView);
            return false;
        }
        const std::uint32_t submitStatus =
            RenderingRuntimeBoundary::submitReadyRenderingExecution(
                runtimeToken, ticketToken, 0u, response.data(), response.size());
        if (submitStatus != Protocol::m_operation_status_success) {
            printResponseFailure("submit", submitStatus, responseView);
            return false;
        }
        bool isCompleted = false;
        for (std::uint64_t pollIndex = 0u; pollIndex < m_poll_budget_iterations; ++pollIndex) {
            const std::uint32_t pollStatus = RenderingRuntimeBoundary::pollRenderingExecution(
                runtimeToken, ticketToken, 0u, response.data(), response.size());
            if (pollStatus != Protocol::m_operation_status_success) {
                printResponseFailure("poll", pollStatus, responseView);
                return false;
            }
            if (readUint32(responseView, Protocol::m_response_execution_state_offset)
                == m_execution_state_completed) {
                isCompleted = true;
                break;
            }
        }
        if (!isCompleted) {
            std::printf("materialize probe: execution did not complete within the poll budget\n");
            return false;
        }
        /* Counts are read after completion and before the ticket is released; the acquired
           reference keeps the backend alive while it is asked. The seam is the backend interface
           itself, because the ticket holds the factory's per-execution bundle, not the Vulkan
           backend inside it. */
        const auto ticket = RenderingRuntime::getTicketRegistry().acquire(ticketToken, runtimeToken);
        if (!ticket.has_value()) {
            std::printf("materialize probe: ticket cannot be acquired: %s\n",
                        std::string(ticket.error()).c_str());
            return false;
        }
        const ExecutionBackend& backend = ticket.value()->getCoordinator().getBackend();
        pipelineCount = backend.getMaterializedPipelineCount();
        bindingCount = backend.getMaterializedBindingCount();
        return pipelineCount == m_expected_materialized_count
            && bindingCount == m_expected_materialized_count;
    };

    const bool isMaterialized = runFrame();
    std::printf("materialize probe: pipelines=%zu bindings=%zu\n", pipelineCount, bindingCount);

    /* Owner order: ticket, frame table, then the runtime, which releases the persistent parameter
       buffer of the frame. Everything must be gone before the device binding and the host images. */
    if (ticketToken != 0u) {
        (void) RenderingRuntimeBoundary::releaseRenderingExecution(runtimeToken, ticketToken,
                                                                   response.data(),
                                                                   response.size());
    }
    if (frameTableToken != 0u) {
        (void) RenderingRuntimeBoundary::releaseRenderingFrameResources(
            runtimeToken, frameTableToken, response.data(), response.size());
    }
    if (runtimeToken != 0u) {
        (void) RenderingRuntimeBoundary::drainRenderingRuntime(runtimeToken, 1000000000u,
                                                               response.data(),
                                                               response.size());
        (void) RenderingRuntimeBoundary::destroyRenderingRuntime(runtimeToken, response.data(),
                                                                 response.size());
    }
    RenderingRuntime::getTicketRegistry().collectUnreferenced();
    RenderingRuntime::getTableRegistry().collectUnreferenced();
    RenderingRuntime::getRuntimeRegistry().collectUnreferenced();
    const std::size_t liveTableCount = RenderingRuntime::getTableRegistry().size();
    const std::size_t liveRuntimeCount = RenderingRuntime::getLiveRuntimeCount();
    if (liveTableCount != 0u || liveRuntimeCount != 0u) {
        std::printf("materialize probe: teardown left live objects: tables=%zu runtimes=%zu\n",
                    liveTableCount, liveRuntimeCount);
    }

    /* The presentation image is read through the production output reader, which expects a colour
       output in its attachment layout: the scope stored it there. A BGRA8 target keeps the logical
       colour as blue, green, red, alpha bytes, so a matching texel proves the shader sampled the
       host's RGBA8 image and wrote it in the surface's own order. */
    constexpr std::size_t m_texel_count = static_cast<std::size_t>(m_width) * m_height;
    std::size_t sampledTexelCount = 0u;
    if (isMaterialized) {
        BarriEww::Rendering::Foundation::ResourceHandle destinationHandle{
            1u, 0u, 1u, BarriEww::Rendering::Foundation::ResourceKind::IMAGE};
        BarriEww::Rendering::Foundation::ResourceRange destinationRange;
        destinationRange.m_kind =
            BarriEww::Rendering::Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES;
        destinationRange.m_aspect_mask =
            BarriEww::Rendering::Foundation::ResourceRange::m_color_aspect_mask;
        destinationRange.m_mipmap_level_count = 1u;
        destinationRange.m_array_layer_count = 1u;

        FrameOutputEntry outputEntry;
        outputEntry.m_output_name = "probe.materialize";
        outputEntry.m_resource_handle = destinationHandle;
        outputEntry.m_resource_range = destinationRange;
        outputEntry.m_output_kind = BarriEww::Rendering::Graph::GraphOutputKind::READBACK;
        outputEntry.m_width = m_width;
        outputEntry.m_height = m_height;
        outputEntry.m_depth = 1u;
        outputEntry.m_texel_byte_size = 4u;

        FrameResourceEntry tableEntry;
        tableEntry.m_resource_handle = destinationHandle;
        tableEntry.m_resource_range = destinationRange;
        tableEntry.m_backing_identifier = destinationBacking->m_backing_identifier;
        tableEntry.m_backing_generation = destinationBacking->m_backing_generation;
        tableEntry.m_table_entry_identifier = 1u;
        const std::vector<FrameResourceEntry> tableEntries{tableEntry};
        FrameResourceTable readbackTable(1u, tableEntries);

        BarriEww::VulkanFrameOutputReader reader(logicalDevice, driver, commandBackend,
                                                 uploadBackend, graphicsQueue,
                                                 graphicsQueueFamily);
        const auto readbackBytes = reader.read(
            readbackTable, outputEntry, 0u, static_cast<std::uint32_t>(m_texel_count * 4u),
            5000000000u);
        if (!readbackBytes.has_value()) {
            std::printf("materialize probe: readback failed: %s\n",
                        std::string(readbackBytes.error()).c_str());
        } else {
            const auto* texels = reinterpret_cast<const std::uint8_t*>(readbackBytes->data());
            for (std::size_t texelIndex = 0u; texelIndex < m_texel_count; ++texelIndex) {
                const std::uint8_t* texel = texels + texelIndex * 4u;
                if (texel[0] == m_expected_bytes[0] && texel[1] == m_expected_bytes[1]
                    && texel[2] == m_expected_bytes[2] && texel[3] == m_expected_bytes[3]) {
                    ++sampledTexelCount;
                }
            }
            std::printf("materialize probe: bgra(%u,%u,%u,%u)\n",
                        static_cast<unsigned>(texels[0]), static_cast<unsigned>(texels[1]),
                        static_cast<unsigned>(texels[2]), static_cast<unsigned>(texels[3]));
        }
    }
    std::printf("materialize probe: sampled texels=%zu/%zu\n", sampledTexelCount, m_texel_count);

    driver.destroyBacking(destinationBacking->m_backing_identifier);
    driver.destroyBacking(sourceBacking->m_backing_identifier);
    return isMaterialized && sampledTexelCount == m_texel_count && liveTableCount == 0u
        && liveRuntimeCount == 0u;
}

} // namespace

int main() {
    VkApplicationInfo applicationInfo{};
    applicationInfo.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO;
    applicationInfo.pApplicationName = "BarriEwwVulkanDeviceProbe";
    applicationInfo.applicationVersion = VK_MAKE_VERSION(1, 0, 0);
    applicationInfo.pEngineName = "BarriEww";
    applicationInfo.engineVersion = VK_MAKE_VERSION(1, 0, 0);
    /* Dynamic rendering is core in 1.3; materialized graphics pipelines are created against it. */
    applicationInfo.apiVersion = VK_API_VERSION_1_3;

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
    /* The device query decides what the materialize probe may rely on: a graphics pipeline with
       VkPipelineRenderingCreateInfo needs dynamic rendering, so a device without it cannot prove
       materialization and the probe reports that instead of failing inside the driver. */
    const bool supportsVulkan13 = properties.apiVersion >= VK_API_VERSION_1_3;
    VkPhysicalDeviceVulkan13Features supportedVulkan13Features{};
    supportedVulkan13Features.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_1_3_FEATURES;
    VkPhysicalDeviceFeatures2 supportedFeatures{};
    supportedFeatures.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_FEATURES_2;
    supportedFeatures.pNext = &supportedVulkan13Features;
    vkGetPhysicalDeviceFeatures2(physicalDevice, &supportedFeatures);
    const bool supportsDynamicRendering =
        supportsVulkan13 && supportedVulkan13Features.dynamicRendering == VK_TRUE;
    VkPhysicalDeviceVulkan13Features enabledVulkan13Features{};
    enabledVulkan13Features.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_1_3_FEATURES;
    enabledVulkan13Features.dynamicRendering = supportsDynamicRendering ? VK_TRUE : VK_FALSE;
    enabledVulkan13Features.synchronization2 =
        supportsVulkan13 && supportedVulkan13Features.synchronization2 == VK_TRUE
        ? VK_TRUE
        : VK_FALSE;
    std::printf("dynamic rendering %s, synchronization2 %s\n",
                supportsDynamicRendering ? "supported" : "unsupported",
                enabledVulkan13Features.synchronization2 == VK_TRUE ? "enabled" : "disabled");

    VkPhysicalDeviceFeatures features{};
    VkDeviceCreateInfo deviceCreateInfo{};
    deviceCreateInfo.sType = VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO;
    deviceCreateInfo.pNext = supportsVulkan13 ? &enabledVulkan13Features : nullptr;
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
    if (supportsDynamicRendering) {
        if (!runMaterializeProbe(physicalDevice, logicalDevice, graphicsQueue,
                                 graphicsFamily.value(), uploadBackend, commandBackend, driver)
            && exitCode == 0u) {
            exitCode = 12u;
        }
    } else {
        std::printf("materialize probe: skipped, the device cannot create rendering pipelines\n");
        if (exitCode == 0u) {
            exitCode = 12u;
        }
    }

    vkDeviceWaitIdle(logicalDevice);
    vkDestroyDevice(logicalDevice, nullptr);
    vkDestroyInstance(instance, nullptr);
    std::printf("probe finished\n");
    return static_cast<int>(exitCode);
}
