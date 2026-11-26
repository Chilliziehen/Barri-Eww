#include "BarriEww/Interoperability/NativePresentationRuntimeBoundary.hpp"

#include <cmath>
#include <cstdint>
#include <memory>

#include <vulkan/vulkan.h>

#include "BarriEww/Vulkan/VulkanPresentationRuntime.hpp"
#include "NativePresentationRuntimeBoundaryImplementation.hpp"

namespace {

/** Converts the concrete Vulkan format into the stable neutral v0.1 format value. */
std::uint32_t neutralFormatValue(VkFormat format) {
    switch (format) {
        case VK_FORMAT_R8G8B8A8_SRGB:
        case VK_FORMAT_R8G8B8A8_UNORM: return 1u;
        case VK_FORMAT_B8G8R8A8_SRGB:
        case VK_FORMAT_B8G8R8A8_UNORM: return 2u;
        default: return 0u;
    }
}

/** Fills the fixed metrics record from a runtime frame-metrics value. */
void writeFrameMetrics(const BarriEww::VulkanPresentationRuntime& runtime,
                       const BarriEww::VulkanPresentationRuntime::FrameMetrics& source,
                       BarriEww::NativePresentationFrameMetricsVersion1* target) {
    *target = {};
    target->m_frameSequence = source.m_frameSequence;
    target->m_swapchainGeneration = source.m_swapchainGeneration;
    target->m_frameSlotIndex = source.m_frameSlotIndex;
    target->m_imageIndex = source.m_imageIndex;
    target->m_validFlags = source.m_validFlags;
    target->m_presentResultValue = source.m_presentResultValue;
    target->m_fenceWaitNanoseconds = source.m_fenceWaitNanoseconds;
    target->m_acquireNanoseconds = source.m_acquireNanoseconds;
    target->m_nativeSubmitCallNanoseconds = source.m_nativeSubmitCallNanoseconds;
    target->m_presentCallNanoseconds = source.m_presentCallNanoseconds;
    target->m_totalCpuFrameNanoseconds = source.m_totalCpuFrameNanoseconds;
    target->m_computeGpuNanoseconds = source.m_computeGpuNanoseconds;
    target->m_graphicsGpuNanoseconds = source.m_graphicsGpuNanoseconds;
    target->m_finalTransferGpuNanoseconds = source.m_finalTransferGpuNanoseconds;
    target->m_totalSubmittedGpuNanoseconds = source.m_totalSubmittedGpuNanoseconds;
    target->m_presentModeValue = static_cast<std::uint32_t>(runtime.presentMode());
    target->m_sharingModeValue = static_cast<std::uint32_t>(runtime.sharingMode());
}

/** True for the layouts a renderer may plausibly leave a written colour image in. */
bool isPresentableSourceLayout(std::uint32_t layoutValue) {
    switch (static_cast<VkImageLayout>(layoutValue)) {
        case VK_IMAGE_LAYOUT_UNDEFINED:
        case VK_IMAGE_LAYOUT_GENERAL:
        case VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL:
        case VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL:
        case VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL:
        case VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL: return true;
        default: return false;
    }
}

} // namespace

extern "C" BarriEww::NativePresentationRuntimeOperationResult
barriEwwCreatePresentationRuntimeVersion1(
    const BarriEww::NativePresentationRuntimeCreateInfoVersion1* createInfo,
    BarriEww::NativePresentationRuntimeCreateResultVersion1* createResult) noexcept {
    using BarriEww::NativePresentationRuntimeOperationResult;

    if (createInfo == nullptr || createResult == nullptr) {
        return NativePresentationRuntimeOperationResult::InvalidArgument;
    }
    *createResult = {};
    if (createInfo->m_instanceHandle == 0u || createInfo->m_physicalDeviceHandle == 0u
        || createInfo->m_logicalDeviceHandle == 0u || createInfo->m_surfaceHandle == 0u
        || createInfo->m_graphicsQueueHandle == 0u || createInfo->m_presentQueueHandle == 0u
        || createInfo->m_reservedFlags != 0u) {
        return NativePresentationRuntimeOperationResult::InvalidArgument;
    }

    try {
        BarriEww::VulkanPresentationRuntime::CreateInfo runtimeCreateInfo{
            reinterpret_cast<VkPhysicalDevice>(createInfo->m_physicalDeviceHandle),
            reinterpret_cast<VkDevice>(createInfo->m_logicalDeviceHandle),
            reinterpret_cast<VkSurfaceKHR>(createInfo->m_surfaceHandle),
            reinterpret_cast<VkQueue>(createInfo->m_graphicsQueueHandle),
            reinterpret_cast<VkQueue>(createInfo->m_presentQueueHandle),
            createInfo->m_graphicsQueueFamilyIndex,
            createInfo->m_presentQueueFamilyIndex,
            createInfo->m_framebufferWidth,
            createInfo->m_framebufferHeight,
            createInfo->m_framesInFlightCount};
        auto runtimeResult = BarriEww::VulkanPresentationRuntime::create(runtimeCreateInfo);
        if (!runtimeResult.has_value()) {
            createResult->m_vulkanResult = runtimeResult.error().m_vulkanResult;
            return runtimeResult.error().m_unsupportedSurface
                ? NativePresentationRuntimeOperationResult::UnsupportedSurface
                : NativePresentationRuntimeOperationResult::VulkanFailure;
        }

        auto runtime = std::make_unique<BarriEww::VulkanPresentationRuntime>(
            std::move(*runtimeResult));
        createResult->m_selectedFormatValue = neutralFormatValue(runtime->imageFormat());
        createResult->m_selectedPresentModeValue =
            static_cast<std::uint32_t>(runtime->presentMode());
        createResult->m_selectedSharingModeValue =
            static_cast<std::uint32_t>(runtime->sharingMode());
        createResult->m_swapchainImageCount = runtime->imageCount();
        createResult->m_runtimeAddress = reinterpret_cast<std::uint64_t>(runtime.release());
        return NativePresentationRuntimeOperationResult::Success;
    } catch (...) {
        *createResult = {};
        return NativePresentationRuntimeOperationResult::InternalFailure;
    }
}

extern "C" BarriEww::NativePresentationRuntimeOperationResult
barriEwwDestroyPresentationRuntimeVersion1(std::uint64_t runtimeAddress) noexcept {
    using BarriEww::NativePresentationRuntimeOperationResult;
    if (runtimeAddress == 0u) {
        return NativePresentationRuntimeOperationResult::InvalidArgument;
    }
    try {
        delete reinterpret_cast<BarriEww::VulkanPresentationRuntime*>(runtimeAddress);
        return NativePresentationRuntimeOperationResult::Success;
    } catch (...) {
        return NativePresentationRuntimeOperationResult::InternalFailure;
    }
}

extern "C" BarriEww::NativePresentationRuntimeOperationResult
barriEwwBeginPresentationFrameVersion1(
    std::uint64_t runtimeAddress, std::uint32_t framebufferWidth,
    std::uint32_t framebufferHeight,
    BarriEww::NativePresentationBeginFrameResultVersion1* beginResult,
    BarriEww::NativePresentationFrameMetricsVersion1* priorMetrics) noexcept {
    using BarriEww::NativePresentationRuntimeOperationResult;
    if (beginResult == nullptr || priorMetrics == nullptr) {
        return NativePresentationRuntimeOperationResult::InvalidArgument;
    }
    *beginResult = {};
    *priorMetrics = {};
    if (runtimeAddress == 0u) {
        return NativePresentationRuntimeOperationResult::InvalidArgument;
    }

    try {
        auto* runtime =
            reinterpret_cast<BarriEww::VulkanPresentationRuntime*>(runtimeAddress);
        const auto frameResult = runtime->beginFrame(framebufferWidth, framebufferHeight);
        beginResult->m_frameStatusValue = static_cast<std::uint32_t>(frameResult.m_status);
        beginResult->m_frameSlotIndex = frameResult.m_frameSlotIndex;
        beginResult->m_imageIndex = frameResult.m_imageIndex;
        beginResult->m_frameSequence = frameResult.m_frameSequence;
        beginResult->m_swapchainGeneration = frameResult.m_swapchainGeneration;
        beginResult->m_vulkanResult = frameResult.m_vulkanResult;
        if (frameResult.m_priorMetricsValid) {
            beginResult->m_priorMetricsValid = 1u;
            writeFrameMetrics(*runtime, frameResult.m_priorMetrics, priorMetrics);
        }
        return NativePresentationRuntimeOperationResult::Success;
    } catch (...) {
        *beginResult = {};
        *priorMetrics = {};
        return NativePresentationRuntimeOperationResult::InternalFailure;
    }
}

extern "C" BarriEww::NativePresentationRuntimeOperationResult
barriEwwAcquiredPresentationImageVersion1(
    std::uint64_t runtimeAddress,
    BarriEww::NativePresentationAcquiredImageVersion1* acquiredImage) noexcept {
    using BarriEww::NativePresentationRuntimeOperationResult;
    if (acquiredImage == nullptr || runtimeAddress == 0u) {
        return NativePresentationRuntimeOperationResult::InvalidArgument;
    }
    *acquiredImage = {};

    try {
        const auto* runtime =
            reinterpret_cast<const BarriEww::VulkanPresentationRuntime*>(runtimeAddress);
        const auto image = runtime->acquiredImage();
        acquiredImage->m_imageHandle =
            static_cast<std::uint64_t>(reinterpret_cast<std::uintptr_t>(image.m_image));
        acquiredImage->m_imageIndex = image.m_imageIndex;
        acquiredImage->m_width = image.m_width;
        acquiredImage->m_height = image.m_height;
        acquiredImage->m_formatValue = neutralFormatValue(image.m_format);
        return NativePresentationRuntimeOperationResult::Success;
    } catch (...) {
        *acquiredImage = {};
        return NativePresentationRuntimeOperationResult::InternalFailure;
    }
}

extern "C" BarriEww::NativePresentationRuntimeOperationResult
barriEwwSubmitAndPresentRenderedFrameVersion1(
    std::uint64_t runtimeAddress, std::uint32_t sourceLayoutValue,
    BarriEww::NativePresentationSubmitFrameResultVersion1* submitResult) noexcept {
    using BarriEww::NativePresentationRuntimeOperationResult;
    if (submitResult == nullptr) {
        return NativePresentationRuntimeOperationResult::InvalidArgument;
    }
    *submitResult = {};
    if (runtimeAddress == 0u || !isPresentableSourceLayout(sourceLayoutValue)) {
        return NativePresentationRuntimeOperationResult::InvalidArgument;
    }

    try {
        auto* runtime =
            reinterpret_cast<BarriEww::VulkanPresentationRuntime*>(runtimeAddress);
        if (!runtime->isFrameOpen()) {
            return NativePresentationRuntimeOperationResult::InvalidArgument;
        }
        const auto frameResult = runtime->presentAcquiredImageFromLayout(
            static_cast<VkImageLayout>(sourceLayoutValue));
        submitResult->m_frameStatusValue = static_cast<std::uint32_t>(frameResult.m_status);
        submitResult->m_vulkanResult = frameResult.m_vulkanResult;
        return NativePresentationRuntimeOperationResult::Success;
    } catch (...) {
        *submitResult = {};
        return NativePresentationRuntimeOperationResult::InternalFailure;
    }
}

extern "C" BarriEww::NativePresentationRuntimeOperationResult
barriEwwSubmitPresentationFrameVersion1(
    std::uint64_t runtimeAddress, std::uint64_t commandBufferHandle,
    BarriEww::NativePresentationSubmitFrameResultVersion1* submitResult) noexcept {
    using BarriEww::NativePresentationRuntimeOperationResult;
    if (submitResult == nullptr) {
        return NativePresentationRuntimeOperationResult::InvalidArgument;
    }
    *submitResult = {};
    if (runtimeAddress == 0u) {
        return NativePresentationRuntimeOperationResult::InvalidArgument;
    }

    try {
        auto* runtime =
            reinterpret_cast<BarriEww::VulkanPresentationRuntime*>(runtimeAddress);
        if (!runtime->isFrameOpen()) {
            return NativePresentationRuntimeOperationResult::InvalidArgument;
        }
        const auto frameResult = runtime->submitAndPresentFrame(
            reinterpret_cast<VkCommandBuffer>(commandBufferHandle));
        submitResult->m_frameStatusValue = static_cast<std::uint32_t>(frameResult.m_status);
        submitResult->m_vulkanResult = frameResult.m_vulkanResult;
        return NativePresentationRuntimeOperationResult::Success;
    } catch (...) {
        *submitResult = {};
        return NativePresentationRuntimeOperationResult::InternalFailure;
    }
}

extern "C" BarriEww::NativePresentationRuntimeOperationResult
barriEwwSubmitAndPresentClearFrameVersion1(
    std::uint64_t runtimeAddress, float clearRed, float clearGreen, float clearBlue,
    BarriEww::NativePresentationSubmitFrameResultVersion1* submitResult) noexcept {
    using BarriEww::NativePresentationRuntimeOperationResult;
    if (submitResult == nullptr) {
        return NativePresentationRuntimeOperationResult::InvalidArgument;
    }
    *submitResult = {};
    if (runtimeAddress == 0u || !std::isfinite(clearRed) || clearRed < 0.0f
        || clearRed > 1.0f || !std::isfinite(clearGreen) || clearGreen < 0.0f
        || clearGreen > 1.0f || !std::isfinite(clearBlue) || clearBlue < 0.0f
        || clearBlue > 1.0f) {
        return NativePresentationRuntimeOperationResult::InvalidArgument;
    }

    try {
        auto* runtime =
            reinterpret_cast<BarriEww::VulkanPresentationRuntime*>(runtimeAddress);
        if (!runtime->isFrameOpen()) {
            return NativePresentationRuntimeOperationResult::InvalidArgument;
        }
        const float clearColor[3] = {clearRed, clearGreen, clearBlue};
        return BarriEww::interoperability::executeNativePresentationSubmitFrameOperation(
            submitResult,
            [runtime, &clearColor] {
                return runtime->submitAndPresentClearFrame(clearColor);
            });
    } catch (...) {
        *submitResult = {};
        return NativePresentationRuntimeOperationResult::InternalFailure;
    }
}

extern "C" BarriEww::NativePresentationRuntimeOperationResult
barriEwwPresentClearFrameVersion1(
    std::uint64_t runtimeAddress, std::uint32_t framebufferWidth,
    std::uint32_t framebufferHeight, float clearRed, float clearGreen, float clearBlue,
    BarriEww::NativePresentationBeginFrameResultVersion1* beginResult,
    BarriEww::NativePresentationFrameMetricsVersion1* priorMetrics,
    BarriEww::NativePresentationSubmitFrameResultVersion1* submitResult) noexcept {
    using BarriEww::NativePresentationRuntimeOperationResult;
    if (beginResult == nullptr || priorMetrics == nullptr || submitResult == nullptr) {
        return NativePresentationRuntimeOperationResult::InvalidArgument;
    }
    *beginResult = {};
    *priorMetrics = {};
    *submitResult = {};
    if (runtimeAddress == 0u) {
        return NativePresentationRuntimeOperationResult::InvalidArgument;
    }

    try {
        auto* runtime =
            reinterpret_cast<BarriEww::VulkanPresentationRuntime*>(runtimeAddress);
        const float clearColor[3] = {clearRed, clearGreen, clearBlue};
        BarriEww::VulkanPresentationRuntime::BeginFrameResult frameBeginResult{};
        const auto frameSubmitResult = runtime->presentClearFrame(
            framebufferWidth, framebufferHeight, clearColor, frameBeginResult);
        beginResult->m_frameStatusValue =
            static_cast<std::uint32_t>(frameBeginResult.m_status);
        beginResult->m_frameSlotIndex = frameBeginResult.m_frameSlotIndex;
        beginResult->m_imageIndex = frameBeginResult.m_imageIndex;
        beginResult->m_frameSequence = frameBeginResult.m_frameSequence;
        beginResult->m_swapchainGeneration = frameBeginResult.m_swapchainGeneration;
        beginResult->m_vulkanResult = frameBeginResult.m_vulkanResult;
        if (frameBeginResult.m_priorMetricsValid) {
            beginResult->m_priorMetricsValid = 1u;
            writeFrameMetrics(*runtime, frameBeginResult.m_priorMetrics, priorMetrics);
        }
        submitResult->m_frameStatusValue =
            static_cast<std::uint32_t>(frameSubmitResult.m_status);
        submitResult->m_vulkanResult = frameSubmitResult.m_vulkanResult;
        return NativePresentationRuntimeOperationResult::Success;
    } catch (...) {
        *beginResult = {};
        *priorMetrics = {};
        *submitResult = {};
        return NativePresentationRuntimeOperationResult::InternalFailure;
    }
}
