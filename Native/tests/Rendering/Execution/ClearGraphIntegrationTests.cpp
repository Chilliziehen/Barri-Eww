#include "BarriEww/Rendering/Interoperability/RenderingProtocol.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRuntime.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRuntimeBoundary.hpp"
#include "BarriEww/Vulkan/VkDeviceBufferAllocator.hpp"
#include "BarriEww/Vulkan/VkDeviceCommandBackend.hpp"
#include "BarriEww/Vulkan/VkDeviceDescriptorBackend.hpp"
#include "BarriEww/Vulkan/VkDeviceImageAllocator.hpp"
#include "BarriEww/Vulkan/VkDevicePipelineBackend.hpp"
#include "BarriEww/Vulkan/VkDeviceUploadBackend.hpp"
#include "BarriEww/Vulkan/VulkanCommandPool.hpp"
#include "BarriEww/Vulkan/VulkanDeviceRuntimeBinding.hpp"

#include <cstdio>
#include <cstring>
#include <fstream>
#include <span>
#include <string>
#include <vector>

#include <vulkan/vulkan.h>

using BarriEww::Rendering::Interoperability::RenderingProtocol;

namespace {

constexpr std::uint32_t m_execution_state_completed = 5u;
constexpr std::uint64_t m_poll_budget_iterations = 100000u;
constexpr std::uint64_t m_readback_byte_count = 16u * 16u * 4u;
constexpr std::uint32_t m_width_of_fixture = 16u;
constexpr std::uint32_t m_height_of_fixture = 16u;
constexpr std::uint64_t m_colour_registration_token = 9001u;
constexpr std::uint64_t m_depth_registration_token = 9002u;

std::vector<std::byte> readFixture(const std::string& directory, const char* fileName) {
    const std::string absolutePath = directory + "/" + fileName;
    std::ifstream fileStream(absolutePath, std::ios::binary | std::ios::ate);
    if (!fileStream.is_open()) {
        std::printf("cannot open fixture %s\n", absolutePath.c_str());
        return {};
    }
    const std::streamsize byteCount = fileStream.tellg();
    fileStream.seekg(0);
    std::vector<std::byte> fileBytes(static_cast<std::size_t>(byteCount));
    fileStream.read(reinterpret_cast<char*>(fileBytes.data()), byteCount);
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

void writeUint64(std::vector<std::byte>& bytes, std::size_t offset, std::uint64_t value) {
    for (std::size_t byteIndex = 0u; byteIndex < 8u; ++byteIndex) {
        bytes[offset + byteIndex] = static_cast<std::byte>((value >> (8u * byteIndex)) & 0xFFu);
    }
}


/**
 * Locates one section payload inside a response envelope. The response header and directory use the
 * same layout the encoder writes: type, stride, byte offset, element count and byte size per entry.
 */
std::span<const std::byte> findResponseSection(std::span<const std::byte> response,
                                               std::uint32_t sectionType) {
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

} // namespace

/**
 * Protocol-level device test of the minimal dynamic path: create → realize → enqueue (clear task +
 * depth readback) → submit → poll → read the depth bytes back. Every step goes through the exported
 * 0.2 boundary, so the fixture bytes the Java encoder produced are what the GPU executes.
 */
int main() {
    std::setvbuf(stdout, nullptr, _IONBF, 0u);
    using namespace BarriEww::Rendering::Interoperability;

    const std::string fixtureDirectory = BARRIEWW_TEST_DATA_DIRECTORY "/RenderingProtocol";
    std::vector<std::byte> createRequest =
        readFixture(fixtureDirectory, "RuntimeCreateRequestVersionOne.bin");
    std::vector<std::byte> realizeRequest =
        readFixture(fixtureDirectory, "ClearGraphRealizationRequestVersionOne.bin");
    std::vector<std::byte> enqueueRequest =
        readFixture(fixtureDirectory, "ClearGraphEnqueueRequestVersionOne.bin");
    std::vector<std::byte> loadOnlyRealizeRequest =
        readFixture(fixtureDirectory, "ClearGraphLoadOnlyRealizationRequestVersionOne.bin");
    std::vector<std::byte> loadOnlyEnqueueRequest =
        readFixture(fixtureDirectory, "ClearGraphLoadOnlyEnqueueRequestVersionOne.bin");
    if (createRequest.empty() || realizeRequest.empty() || enqueueRequest.empty()
        || loadOnlyRealizeRequest.empty() || loadOnlyEnqueueRequest.empty()) {
        return 1;
    }
    std::printf("fixtures loaded: create=%zu realize=%zu enqueue=%zu\n", createRequest.size(),
                realizeRequest.size(), enqueueRequest.size());

    VkApplicationInfo applicationInfo{};
    applicationInfo.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO;
    applicationInfo.pApplicationName = "BarriEwwClearGraphIntegrationTests";
    /* Dynamic rendering is core in 1.3; requesting 1.1 would need the KHR extension instead. */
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
    if (vkCreateInstance(&instanceCreateInfo, nullptr, &instance) != VK_SUCCESS) {
        std::printf("vkCreateInstance failed\n");
        return 1;
    }

    std::uint32_t deviceCount = 0u;
    vkEnumeratePhysicalDevices(instance, &deviceCount, nullptr);
    if (deviceCount == 0u) {
        std::printf("no physical device\n");
        vkDestroyInstance(instance, nullptr);
        return 1;
    }
    std::vector<VkPhysicalDevice> devices(deviceCount);
    vkEnumeratePhysicalDevices(instance, &deviceCount, devices.data());
    const VkPhysicalDevice physicalDevice = devices.front();

    std::uint32_t familyCount = 0u;
    vkGetPhysicalDeviceQueueFamilyProperties(physicalDevice, &familyCount, nullptr);
    std::vector<VkQueueFamilyProperties> families(familyCount);
    vkGetPhysicalDeviceQueueFamilyProperties(physicalDevice, &familyCount, families.data());
    std::uint32_t graphicsFamily = familyCount;
    for (std::uint32_t familyIndex = 0u; familyIndex < familyCount; ++familyIndex) {
        if ((families[familyIndex].queueFlags & VK_QUEUE_GRAPHICS_BIT) != 0u) {
            graphicsFamily = familyIndex;
            break;
        }
    }
    if (graphicsFamily == familyCount) {
        std::printf("no graphics queue family\n");
        vkDestroyInstance(instance, nullptr);
        return 1;
    }

    const float queuePriority = 1.0f;
    VkDeviceQueueCreateInfo queueCreateInfo{};
    queueCreateInfo.sType = VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO;
    queueCreateInfo.queueFamilyIndex = graphicsFamily;
    queueCreateInfo.queueCount = 1u;
    queueCreateInfo.pQueuePriorities = &queuePriority;
    std::vector<VkExtensionProperties> availableExtensions;
    {
        std::uint32_t extensionCount = 0u;
        vkEnumerateDeviceExtensionProperties(physicalDevice, nullptr, &extensionCount, nullptr);
        availableExtensions.resize(extensionCount);
        vkEnumerateDeviceExtensionProperties(physicalDevice, nullptr, &extensionCount,
                                            availableExtensions.data());
    }
    std::vector<const char*> deviceExtensions;
    for (const VkExtensionProperties& extension : availableExtensions) {
        if (std::strcmp(extension.extensionName, "VK_KHR_portability_subset") == 0) {
            deviceExtensions.push_back("VK_KHR_portability_subset");
            break;
        }
    }
    /* Dynamic rendering is a Vulkan 1.3 feature; without enabling it vkCmdBeginRendering is not
       usable, so the device query decides whether the clear graph path can run at all. */
    VkPhysicalDeviceVulkan13Features supportedVulkan13Features{};
    supportedVulkan13Features.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_1_3_FEATURES;
    VkPhysicalDeviceFeatures2 supportedFeatures{};
    supportedFeatures.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_FEATURES_2;
    supportedFeatures.pNext = &supportedVulkan13Features;
    vkGetPhysicalDeviceFeatures2(physicalDevice, &supportedFeatures);
    if (supportedVulkan13Features.dynamicRendering != VK_TRUE) {
        std::printf("device does not support dynamic rendering\n");
        vkDestroyInstance(instance, nullptr);
        return 1;
    }
    VkPhysicalDeviceVulkan13Features enabledVulkan13Features{};
    enabledVulkan13Features.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_1_3_FEATURES;
    enabledVulkan13Features.dynamicRendering = VK_TRUE;
    enabledVulkan13Features.synchronization2 = supportedVulkan13Features.synchronization2;
    VkPhysicalDeviceFeatures enabledFeatures{};
    VkDeviceCreateInfo deviceCreateInfo{};
    deviceCreateInfo.sType = VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO;
    deviceCreateInfo.pNext = &enabledVulkan13Features;
    deviceCreateInfo.queueCreateInfoCount = 1u;
    deviceCreateInfo.pQueueCreateInfos = &queueCreateInfo;
    deviceCreateInfo.pEnabledFeatures = &enabledFeatures;
    deviceCreateInfo.enabledExtensionCount =
        static_cast<std::uint32_t>(deviceExtensions.size());
    deviceCreateInfo.ppEnabledExtensionNames =
        deviceExtensions.empty() ? nullptr : deviceExtensions.data();
    VkDevice logicalDevice = VK_NULL_HANDLE;
    if (vkCreateDevice(physicalDevice, &deviceCreateInfo, nullptr, &logicalDevice) != VK_SUCCESS) {
        std::printf("vkCreateDevice failed\n");
        vkDestroyInstance(instance, nullptr);
        return 1;
    }
    std::printf("device created\n");
    VkQueue graphicsQueue = VK_NULL_HANDLE;
    vkGetDeviceQueue(logicalDevice, graphicsFamily, 0u, &graphicsQueue);
    if (graphicsQueue == VK_NULL_HANDLE) {
        std::printf("no graphics queue\n");
        vkDestroyDevice(logicalDevice, nullptr);
        vkDestroyInstance(instance, nullptr);
        return 1;
    }

    auto deviceBinding = BarriEww::VulkanDeviceRuntimeBinding::create(
        physicalDevice, logicalDevice, graphicsQueue, graphicsFamily, 801u);
    if (!deviceBinding.has_value()) {
        std::printf("device binding failed: %s\n",
                    std::string(deviceBinding.error()).c_str());
        vkDestroyDevice(logicalDevice, nullptr);
        vkDestroyInstance(instance, nullptr);
        return 1;
    }
    std::printf("device binding ok\n");

    int exitCode = 0;
    std::vector<std::byte> response(65536u, std::byte{0});
    const std::span<std::byte> responseView(response.data(), response.size());

    const std::uint32_t createStatus = RenderingRuntimeBoundary::createRenderingRuntime(
        createRequest.data(), createRequest.size(), response.data(), response.size());
    const std::uint64_t runtimeToken = readUint64(responseView, 32u);
    if (createStatus != RenderingProtocol::m_operation_status_success || runtimeToken == 0u) {
        std::printf("create failed: status=%u\n", createStatus);
        exitCode = 2;
    }
    if (exitCode == 0) {
        /* The host path: the real handles go through the 0.2 boundary instead of a process hook. */
        const std::uint32_t attachStatus = RenderingRuntimeBoundary::attachVulkanDevice(
            runtimeToken, reinterpret_cast<std::uint64_t>(physicalDevice),
            reinterpret_cast<std::uint64_t>(logicalDevice),
            reinterpret_cast<std::uint64_t>(graphicsQueue), graphicsFamily, response.data(),
            response.size());
        if (attachStatus != RenderingProtocol::m_operation_status_success) {
            std::printf("attachVulkanDevice failed: status=%u\n", attachStatus);
            exitCode = 21;
        }
    }
    if (exitCode == 0) {
        /* The attach carries the device facts a host needs before it compiles a frame; without
           them it cannot describe the device at all. */
        const std::span<const std::byte> capabilitiesSection = findResponseSection(
            std::span<const std::byte>(response.data(), response.size()),
            RenderingProtocol::m_section_device_capabilities);
        if (capabilitiesSection.size() < RenderingProtocol::m_device_capabilities_stride) {
            std::printf("attach reported no device capabilities\n");
            exitCode = 22;
        } else {
            std::printf("attach capabilities: generation=%llu maxImage2D=%u maxColorAttachments=%u "
                        "featureMask=0x%llx\n",
                        static_cast<unsigned long long>(
                            readUint64(capabilitiesSection,
                                       RenderingProtocol::
                                           m_device_capabilities_device_generation_offset)),
                        readUint32(capabilitiesSection,
                                   RenderingProtocol::
                                       m_device_capabilities_maximum_image_dimension_offset),
                        readUint32(capabilitiesSection,
                                   RenderingProtocol::
                                       m_device_capabilities_maximum_color_attachments_offset),
                        static_cast<unsigned long long>(
                            readUint64(capabilitiesSection,
                                       RenderingProtocol::
                                           m_device_capabilities_feature_mask_offset)));
        }
    }

    std::vector<std::byte> firstFrameReadback;
    std::vector<std::byte> secondFrameReadback;
    std::vector<std::byte> loadOnlyReadback;
    std::uint64_t firstFrameImageBackings[2] = {0u, 0u};
    const auto runFrame = [&](std::vector<std::byte>& realizeBytes,
                              std::vector<std::byte>& enqueueBytes,
                              std::vector<std::byte>& readbackOut,
                              std::uint64_t* imageBackingsOut) -> int {
        const std::uint32_t realizeStatus = RenderingRuntimeBoundary::realizeRenderingFrame(
            runtimeToken, realizeBytes.data(), realizeBytes.size(), response.data(),
            response.size());
        const std::uint64_t frameTableToken =
            readUint64(responseView, RenderingProtocol::m_response_subject_token_offset);
        if (realizeStatus != RenderingProtocol::m_operation_status_success
            || frameTableToken == 0u) {
            const std::span<const std::byte> detail = findResponseSection(
                std::span<const std::byte>(response.data(), response.size()),
                RenderingProtocol::m_section_detail_text);
            std::printf("realize failed: status=%u detail=%.*s\n", realizeStatus,
                        static_cast<int>(detail.size()),
                        reinterpret_cast<const char*>(detail.data()));
            (void) RenderingRuntimeBoundary::releaseRenderingFrameResources(
                runtimeToken, frameTableToken, response.data(), response.size());
            return 3;
        }
        if (imageBackingsOut != nullptr) {
            const auto sourceTable = RenderingRuntime::getTableRegistry().acquire(
                frameTableToken, runtimeToken);
            std::size_t imageIndex = 0u;
            if (sourceTable.has_value()) {
                for (const auto& tableEntry : sourceTable.value()->getEntries()) {
                    if (tableEntry.m_resource_handle.m_resource_kind
                            == BarriEww::Rendering::Foundation::ResourceKind::IMAGE
                        && imageIndex < 2u) {
                        imageBackingsOut[imageIndex] = tableEntry.m_backing_identifier;
                        ++imageIndex;
                    }
                }
            }
        }
        /* The encoder cannot know the runtime's frame table token, so the harness binds it. */
        writeUint64(enqueueBytes, 80u, frameTableToken);
        const std::uint32_t enqueueStatus = RenderingRuntimeBoundary::enqueueRenderingFrame(
            runtimeToken, enqueueBytes.data(), enqueueBytes.size(), response.data(),
            response.size());
        const std::uint64_t ticketToken =
            readUint64(responseView, RenderingProtocol::m_response_subject_token_offset);
        int frameExitCode = 0;
        if (enqueueStatus != RenderingProtocol::m_operation_status_success
            || ticketToken == 0u) {
            const std::span<const std::byte> detail = findResponseSection(
                std::span<const std::byte>(response.data(), response.size()),
                RenderingProtocol::m_section_detail_text);
            std::printf("enqueue failed: status=%u detail=%.*s\n", enqueueStatus,
                        static_cast<int>(detail.size()),
                        reinterpret_cast<const char*>(detail.data()));
            frameExitCode = 4;
        } else {
            const std::uint32_t submitStatus =
                RenderingRuntimeBoundary::submitReadyRenderingExecution(
                    runtimeToken, ticketToken, 0u, response.data(), response.size());
            if (submitStatus != RenderingProtocol::m_operation_status_success) {
                std::printf("submit failed: status=%u\n", submitStatus);
                frameExitCode = 5;
            } else {
                bool isCompleted = false;
                for (std::uint64_t pollIndex = 0u; pollIndex < m_poll_budget_iterations;
                     ++pollIndex) {
                    const std::uint32_t pollStatus =
                        RenderingRuntimeBoundary::pollRenderingExecution(
                            runtimeToken, ticketToken, 0u, response.data(), response.size());
                    if (pollStatus != RenderingProtocol::m_operation_status_success) {
                        const std::span<const std::byte> detail = findResponseSection(
                            std::span<const std::byte>(response.data(), response.size()),
                            RenderingProtocol::m_section_detail_text);
                        std::printf("poll failed: status=%u detail=%.*s\n", pollStatus,
                                    static_cast<int>(detail.size()),
                                    reinterpret_cast<const char*>(detail.data()));
                        frameExitCode = 6;
                        break;
                    }
                    if (readUint32(responseView,
                                   RenderingProtocol::m_response_execution_state_offset)
                        == m_execution_state_completed) {
                        isCompleted = true;
                        break;
                    }
                }
                if (!isCompleted && frameExitCode == 0) {
                    std::printf("execution did not complete within the poll budget\n");
                    frameExitCode = 7;
                }
                if (isCompleted) {
                    const std::span<const std::byte> readbackBytes = findResponseSection(
                        std::span<const std::byte>(response.data(), response.size()),
                        RenderingProtocol::m_section_data_bytes);
                    readbackOut.assign(readbackBytes.begin(), readbackBytes.end());
                }
            }
        }
        (void) RenderingRuntimeBoundary::releaseRenderingExecution(
            runtimeToken, ticketToken, response.data(), response.size());
        (void) RenderingRuntimeBoundary::releaseRenderingFrameResources(
            runtimeToken, frameTableToken, response.data(), response.size());
        return frameExitCode;
    };

    const auto countMatchingTexels = [](const std::vector<std::byte>& readbackBytes) {
        std::size_t matchingTexelCount = 0u;
        const std::size_t texelCount = m_readback_byte_count / 4u;
        for (std::size_t texelIndex = 0u; texelIndex < texelCount; ++texelIndex) {
            const auto* texel = reinterpret_cast<const unsigned char*>(
                readbackBytes.data() + texelIndex * 4u);
            if (texel[0] == 64u && texel[1] == 128u && texel[2] == 191u && texel[3] == 255u) {
                ++matchingTexelCount;
            }
        }
        return matchingTexelCount;
    };

    if (exitCode == 0) {
        exitCode = runFrame(realizeRequest, enqueueRequest, firstFrameReadback,
                            firstFrameImageBackings);
    }
    if (exitCode == 0) {
        exitCode = runFrame(realizeRequest, enqueueRequest, secondFrameReadback, nullptr);
    }
    if (exitCode == 0 && (firstFrameImageBackings[0] == 0u || firstFrameImageBackings[1] == 0u)) {
        std::printf("frame 1 did not expose both image backings\n");
        exitCode = 17;
    }
    BarriEww::VkDeviceCommandBackend hostCommandBackend(logicalDevice, graphicsQueue);
    BarriEww::VkDeviceUploadBackend uploadBackend(physicalDevice, logicalDevice);
    BarriEww::VulkanCommandPool commandPool(hostCommandBackend, graphicsFamily, graphicsQueue);
    BarriEww::VkDeviceBufferAllocator hostBufferAllocator(physicalDevice, logicalDevice,
                                                          graphicsFamily);
    BarriEww::VkDeviceImageAllocator hostImageAllocator(physicalDevice, logicalDevice);
    BarriEww::VulkanResourceDriver hostDriver(hostBufferAllocator, hostImageAllocator);
    auto createHostImage = [&](std::uint32_t neutralFormat, std::uint64_t usageMask,
                               VkImageLayout clearedLayout) -> VkImage {
        BarriEww::Rendering::Interoperability::ResourceDriver::ImageAllocationRequest request;
        request.m_format = neutralFormat;
        request.m_width = m_width_of_fixture;
        request.m_height = m_height_of_fixture;
        request.m_depth = 1u;
        request.m_mipmap_level_count = 1u;
        request.m_layer_count = 1u;
        request.m_sample_count = 1u;
        request.m_dimension = 2u;
        request.m_usage_mask = usageMask;
        const auto backing = hostDriver.createImage(request);
        if (!backing.has_value()) {
            return VK_NULL_HANDLE;
        }
        const auto handles = hostDriver.getImage(backing->m_backing_identifier);
        if (!handles.has_value()) {
            return VK_NULL_HANDLE;
        }
        const auto cleared = commandPool.execute(
            [&](VkCommandBuffer commandBuffer) -> std::expected<void, std::string_view> {
                const VkImageAspectFlags aspectFlags = neutralFormat == 1u
                    ? VK_IMAGE_ASPECT_COLOR_BIT
                    : VK_IMAGE_ASPECT_DEPTH_BIT;
                uploadBackend.cmdImageBarrier(commandBuffer, handles->m_image,
                                              VK_IMAGE_LAYOUT_UNDEFINED, clearedLayout,
                                              aspectFlags, 0u, 1u);
                VkImageSubresourceRange range{};
                range.aspectMask = aspectFlags;
                range.levelCount = 1u;
                range.layerCount = 1u;
                if (neutralFormat == 1u) {
                    VkClearColorValue clearValue{};
                    clearValue.float32[0] = 0.25f;
                    clearValue.float32[1] = 0.5f;
                    clearValue.float32[2] = 0.75f;
                    clearValue.float32[3] = 1.0f;
                    vkCmdClearColorImage(commandBuffer, handles->m_image, clearedLayout,
                                         &clearValue, 1u, &range);
                } else {
                    VkClearDepthStencilValue clearValue{};
                    clearValue.depth = 1.0f;
                    vkCmdClearDepthStencilImage(commandBuffer, handles->m_image, clearedLayout,
                                                &clearValue, 1u, &range);
                }
                return std::expected<void, std::string_view>{};
            },
            5000000000u);
        if (!cleared.has_value()) {
            return VK_NULL_HANDLE;
        }
        return handles->m_image;
    };

    if (exitCode == 0) {
        /* Import host-owned images under the tokens the load-only fixture requests: that frame never
           writes them, so its pixels can only come from the imported contents. */
        const VkImage hostColour = createHostImage(1u, 2u | 128u,
                                                   VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
        const VkImage hostDepth = createHostImage(
            5u, 4u | 128u, VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL);
        if (hostColour == VK_NULL_HANDLE || hostDepth == VK_NULL_HANDLE) {
            std::printf("host image creation failed\n");
            exitCode = 19;
        } else {
            const std::uint32_t colourImportStatus =
                RenderingRuntimeBoundary::importExternalImage(
                    runtimeToken, m_colour_registration_token,
                    reinterpret_cast<std::uint64_t>(hostColour), 1u, m_width_of_fixture,
                    m_height_of_fixture,
                    static_cast<std::uint32_t>(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL),
                    response.data(), response.size());
            const std::uint32_t depthImportStatus =
                RenderingRuntimeBoundary::importExternalImage(
                    runtimeToken, m_depth_registration_token,
                    reinterpret_cast<std::uint64_t>(hostDepth), 5u, m_width_of_fixture,
                    m_height_of_fixture,
                    static_cast<std::uint32_t>(VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL),
                    response.data(), response.size());
            if (colourImportStatus != RenderingProtocol::m_operation_status_success
                || depthImportStatus != RenderingProtocol::m_operation_status_success) {
                std::printf("importing host images failed: colour=%u depth=%u\n",
                            colourImportStatus, depthImportStatus);
                exitCode = 20;
            }
        }
    }
    if (exitCode == 0) {
        exitCode = runFrame(loadOnlyRealizeRequest, loadOnlyEnqueueRequest, loadOnlyReadback,
                            nullptr);
    }

    if (exitCode == 0) {
        const std::size_t texelCount = m_readback_byte_count / 4u;
        const std::size_t firstMatching = countMatchingTexels(firstFrameReadback);
        const std::size_t secondMatching = countMatchingTexels(secondFrameReadback);
        const std::size_t loadOnlyMatching = countMatchingTexels(loadOnlyReadback);
        std::printf("frame 1 texels=%zu/%zu, frame 2 texels=%zu/%zu, "
                    "load-only frame texels=%zu/%zu\n",
                    firstMatching, texelCount, secondMatching, texelCount, loadOnlyMatching,
                    texelCount);
        if (firstFrameReadback.size() != m_readback_byte_count
            || secondFrameReadback.size() != m_readback_byte_count
            || loadOnlyReadback.size() != m_readback_byte_count
            || firstMatching != texelCount || secondMatching != texelCount
            || loadOnlyMatching != texelCount) {
            exitCode = 8;
        }
    }

    if (runtimeToken != 0u) {
        (void) RenderingRuntimeBoundary::destroyRenderingRuntime(runtimeToken, response.data(),
                                                                 response.size());
    }
    /* Tables and tickets must be gone before the device binding, which owns the backings. */
    RenderingRuntime::getTicketRegistry().collectUnreferenced();
    RenderingRuntime::getTableRegistry().collectUnreferenced();
    RenderingRuntime::getRuntimeRegistry().collectUnreferenced();
    if (RenderingRuntime::getTableRegistry().size() != 0u
        || RenderingRuntime::getLiveRuntimeCount() != 0u) {
        std::printf("teardown left live objects: tables=%zu runtimes=%zu\n",
                    RenderingRuntime::getTableRegistry().size(),
                    RenderingRuntime::getLiveRuntimeCount());
        exitCode = 10;
    }
    deviceBinding.value().reset();
    std::printf("device binding released\n");
    vkDeviceWaitIdle(logicalDevice);
    vkDestroyDevice(logicalDevice, nullptr);
    vkDestroyInstance(instance, nullptr);
    std::printf("clear graph integration finished with exit code %d\n", exitCode);
    return exitCode;
}
