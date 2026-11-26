#include "BarriEww/Vulkan/VulkanDeviceCapabilityProvider.hpp"

#include "BarriEww/CommandStream/CommandStreamImageFormat.hpp"
#include "BarriEww/Vulkan/VulkanContext.hpp"
#include "BarriEww/Vulkan/VulkanContextCreateInfo.hpp"
#include "BarriEww/Vulkan/VulkanFormatMapping.hpp"

#include <array>
#include <optional>
#include <stdexcept>

namespace BarriEww {
namespace {

constexpr std::uint32_t m_mip_level_count = 1u;
constexpr std::uint32_t m_layer_count = 1u;

VkFormatFeatureFlags optimalFeaturesOf(VkPhysicalDevice physicalDevice,
                                       CommandStreamImageFormat imageFormat) noexcept {
    VkFormatProperties formatProperties{};
    vkGetPhysicalDeviceFormatProperties(physicalDevice,
                                        mapCommandStreamImageFormat(imageFormat),
                                        &formatProperties);
    return formatProperties.optimalTilingFeatures;
}

bool supportsSampleCount(VkPhysicalDevice physicalDevice, CommandStreamImageFormat imageFormat,
                         VkImageUsageFlags usage, VkSampleCountFlagBits samples) noexcept {
    VkImageFormatProperties imageFormatProperties{};
    const VkResult result = vkGetPhysicalDeviceImageFormatProperties(
        physicalDevice, mapCommandStreamImageFormat(imageFormat), VK_IMAGE_TYPE_2D,
        VK_IMAGE_TILING_OPTIMAL, usage, 0u, &imageFormatProperties);
    if (result != VK_SUCCESS) {
        return false;
    }
    return (imageFormatProperties.sampleCounts & samples) != 0u;
}

std::uint32_t probeSampleCounts(VkPhysicalDevice physicalDevice,
                                CommandStreamImageFormat imageFormat,
                                VkImageUsageFlags usage) noexcept {
    std::uint32_t sampleCountBits = 0u;
    if (supportsSampleCount(physicalDevice, imageFormat, usage, VK_SAMPLE_COUNT_1_BIT)) {
        sampleCountBits |= 1u;
    }
    if (supportsSampleCount(physicalDevice, imageFormat, usage, VK_SAMPLE_COUNT_2_BIT)) {
        sampleCountBits |= 2u;
    }
    if (supportsSampleCount(physicalDevice, imageFormat, usage, VK_SAMPLE_COUNT_4_BIT)) {
        sampleCountBits |= 4u;
    }
    if (supportsSampleCount(physicalDevice, imageFormat, usage, VK_SAMPLE_COUNT_8_BIT)) {
        sampleCountBits |= 8u;
    }
    return sampleCountBits;
}

bool isDepthFormat(CommandStreamImageFormat imageFormat) noexcept {
    return imageFormat == CommandStreamImageFormat::D32Float
        || imageFormat == CommandStreamImageFormat::D24UnormS8Uint;
}

} // namespace

Rendering::Interoperability::FormatCapabilitiesDescription
VulkanDeviceCapabilityProvider::makeFormatCapabilities(CommandStreamImageFormat imageFormat,
                                                       VkFormatFeatureFlags features,
                                                       std::uint32_t supportedSampleCounts,
                                                       bool isComparisonSampled) noexcept {
    VulkanFormatCapabilityInput input;
    input.m_format_code = static_cast<std::uint32_t>(imageFormat);
    input.m_features = features;
    input.m_supported_sample_counts = supportedSampleCounts;
    input.m_is_comparison_sampled = isComparisonSampled;
    return buildFormatCapabilities(input);
}

std::expected<Rendering::Interoperability::DeviceCapabilityFacts, std::string_view>
VulkanDeviceCapabilityProvider::query(
    const Rendering::Interoperability::RuntimeCreate& create) {
    VulkanContextCreateInfo contextCreateInfo;
    contextCreateInfo.m_instance = reinterpret_cast<VkInstance>(
        static_cast<std::uintptr_t>(create.m_instance_handle));
    contextCreateInfo.m_physicalDevice = reinterpret_cast<VkPhysicalDevice>(
        static_cast<std::uintptr_t>(create.m_physical_device_handle));
    contextCreateInfo.m_logicalDevice = reinterpret_cast<VkDevice>(
        static_cast<std::uintptr_t>(create.m_logical_device_handle));
    contextCreateInfo.m_graphicsQueue = reinterpret_cast<VkQueue>(
        static_cast<std::uintptr_t>(create.m_graphics_queue_handle));
    contextCreateInfo.m_presentQueue = reinterpret_cast<VkQueue>(
        static_cast<std::uintptr_t>(create.m_present_queue_handle));
    contextCreateInfo.m_queueFamilyIndices.m_graphicsFamily = create.m_graphics_queue_family;
    contextCreateInfo.m_queueFamilyIndices.m_presentFamily = create.m_present_queue_family;
    std::optional<VulkanContext> context;
    try {
        context.emplace(contextCreateInfo);
    } catch (const std::invalid_argument& invalidHandles) {
        return std::unexpected(invalidHandles.what());
    }
    return queryPhysicalDevice(context->physicalDevice(), create.m_device_generation);
}

std::expected<Rendering::Interoperability::DeviceCapabilityFacts, std::string_view>
VulkanDeviceCapabilityProvider::queryPhysicalDevice(VkPhysicalDevice physicalDevice,
                                                    std::uint64_t deviceGeneration) {
    if (physicalDevice == VK_NULL_HANDLE) {
        return std::unexpected("physical device handle must not be VK_NULL_HANDLE");
    }
    VkPhysicalDeviceProperties properties{};
    vkGetPhysicalDeviceProperties(physicalDevice, &properties);

    VkPhysicalDeviceVulkan12Features features12{};
    features12.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_1_2_FEATURES;
    VkPhysicalDeviceVulkan13Features features13{};
    features13.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_1_3_FEATURES;
    VkPhysicalDeviceFeatures2 features2{};
    features2.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_FEATURES_2;
    features2.pNext = &features12;
    features12.pNext = &features13;
    vkGetPhysicalDeviceFeatures2(physicalDevice, &features2);

    VulkanCapabilityInputs inputs;
    inputs.m_device_generation = deviceGeneration;
    inputs.m_graphics_queue_identifier = 0u;
    inputs.m_graphics_queue_flags = VK_QUEUE_GRAPHICS_BIT | VK_QUEUE_COMPUTE_BIT
        | VK_QUEUE_TRANSFER_BIT;
    inputs.m_maximum_image_dimension = properties.limits.maxImageDimension2D;
    inputs.m_maximum_color_attachments = properties.limits.maxColorAttachments;
    inputs.m_maximum_storage_buffer_range = properties.limits.maxStorageBufferRange;
    inputs.m_uniform_buffer_offset_alignment =
        properties.limits.minUniformBufferOffsetAlignment;
    inputs.m_storage_buffer_offset_alignment =
        properties.limits.minStorageBufferOffsetAlignment;
    inputs.m_dynamic_rendering_enabled = features13.dynamicRendering == VK_TRUE;
    inputs.m_synchronization_two_enabled = features13.synchronization2 == VK_TRUE;
    inputs.m_buffer_device_address_enabled = features12.bufferDeviceAddress == VK_TRUE;
    inputs.m_descriptor_indexing_enabled =
        features12.descriptorIndexing == VK_TRUE;
    inputs.m_timeline_semaphore_enabled = features12.timelineSemaphore == VK_TRUE;
    // Ray tracing pipeline support lives in VkPhysicalDeviceRayTracingPipelineFeaturesKHR;
    // the baseline does not enable it, so it is reported as disabled instead of assumed.
    inputs.m_ray_tracing_enabled = false;
    inputs.m_dynamic_rendering_extension_enabled = features13.dynamicRendering == VK_TRUE;

    const std::array<CommandStreamImageFormat, 7> neutralFormats{
        CommandStreamImageFormat::R8G8B8A8Unorm, CommandStreamImageFormat::B8G8R8A8Unorm,
        CommandStreamImageFormat::R16G16B16A16Float, CommandStreamImageFormat::R32Uint,
        CommandStreamImageFormat::D32Float, CommandStreamImageFormat::D24UnormS8Uint,
        CommandStreamImageFormat::R32Float};
    std::vector<Rendering::Interoperability::FormatCapabilitiesDescription> formatCapabilities;
    formatCapabilities.reserve(neutralFormats.size());
    std::vector<VulkanFormatCapabilityInput> formatInputs;
    formatInputs.reserve(neutralFormats.size());
    for (const CommandStreamImageFormat imageFormat : neutralFormats) {
        const VkFormatFeatureFlags features =
            optimalFeaturesOf(physicalDevice, imageFormat);
        const VkImageUsageFlags usage = isDepthFormat(imageFormat)
            ? VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT | VK_IMAGE_USAGE_SAMPLED_BIT
            : VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT | VK_IMAGE_USAGE_SAMPLED_BIT;
        const std::uint32_t sampleCountBits =
            probeSampleCounts(physicalDevice, imageFormat, usage);
        VulkanFormatCapabilityInput formatInput;
        formatInput.m_format_code = static_cast<std::uint32_t>(imageFormat);
        formatInput.m_features = features;
        formatInput.m_supported_sample_counts = sampleCountBits;
        formatInput.m_is_comparison_sampled = isDepthFormat(imageFormat);
        formatInputs.push_back(formatInput);
        formatCapabilities.push_back(buildFormatCapabilities(formatInput));
    }

    Rendering::Interoperability::DeviceCapabilityFacts facts;
    facts.m_device = buildDeviceCapabilities(inputs, formatInputs);
    facts.m_formats = std::move(formatCapabilities);
    return facts;
}

} // namespace BarriEww
