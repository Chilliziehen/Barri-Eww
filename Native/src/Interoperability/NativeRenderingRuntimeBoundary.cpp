#include "BarriEww/Interoperability/NativeRenderingRuntimeBoundary.hpp"

#include "BarriEww/Rendering/Interoperability/RenderingRuntimeBoundary.hpp"

extern "C" std::uint32_t barriEwwCreateRenderingRuntimeVersion1(
    const void* requestBytes, std::uint64_t requestByteCount, void* responseBytes,
    std::uint64_t responseCapacity) noexcept {
    return BarriEww::Rendering::Interoperability::RenderingRuntimeBoundary::
        createRenderingRuntime(requestBytes, requestByteCount, responseBytes,
                               responseCapacity);
}

extern "C" std::uint32_t barriEwwAttachVulkanDeviceVersion1(
    std::uint64_t runtimeToken, std::uint64_t physicalDevice, std::uint64_t logicalDevice,
    std::uint64_t graphicsQueue, std::uint32_t graphicsQueueFamily, void* responseBytes,
    std::uint64_t responseCapacity) noexcept {
    return BarriEww::Rendering::Interoperability::RenderingRuntimeBoundary::attachVulkanDevice(
        runtimeToken, physicalDevice, logicalDevice, graphicsQueue, graphicsQueueFamily,
        responseBytes, responseCapacity);
}

extern "C" std::uint32_t barriEwwImportExternalImageVersion1(
    std::uint64_t runtimeToken, std::uint64_t registrationToken, std::uint64_t imageHandle,
    std::uint32_t neutralFormat, std::uint32_t width, std::uint32_t height,
    std::uint32_t initialLayout, void* responseBytes,
    std::uint64_t responseCapacity) noexcept {
    return BarriEww::Rendering::Interoperability::RenderingRuntimeBoundary::importExternalImage(
        runtimeToken, registrationToken, imageHandle, neutralFormat, width, height,
        initialLayout, responseBytes, responseCapacity);
}

extern "C" std::uint32_t barriEwwRealizeRenderingFrameVersion1(
    std::uint64_t runtimeToken, const void* requestBytes, std::uint64_t requestByteCount,
    void* responseBytes, std::uint64_t responseCapacity) noexcept {
    return BarriEww::Rendering::Interoperability::RenderingRuntimeBoundary::
        realizeRenderingFrame(runtimeToken, requestBytes, requestByteCount, responseBytes,
                              responseCapacity);
}

extern "C" std::uint32_t barriEwwEnqueueRenderingFrameVersion1(
    std::uint64_t runtimeToken, const void* requestBytes, std::uint64_t requestByteCount,
    void* responseBytes, std::uint64_t responseCapacity) noexcept {
    return BarriEww::Rendering::Interoperability::RenderingRuntimeBoundary::
        enqueueRenderingFrame(runtimeToken, requestBytes, requestByteCount, responseBytes,
                              responseCapacity);
}

extern "C" std::uint32_t barriEwwPollRenderingExecutionVersion1(
    std::uint64_t runtimeToken, std::uint64_t ticketToken, std::uint64_t afterReceiptSequence,
    void* responseBytes, std::uint64_t responseCapacity) noexcept {
    return BarriEww::Rendering::Interoperability::RenderingRuntimeBoundary::
        pollRenderingExecution(runtimeToken, ticketToken, afterReceiptSequence, responseBytes,
                               responseCapacity);
}

extern "C" std::uint32_t barriEwwSubmitReadyRenderingExecutionVersion1(
    std::uint64_t runtimeToken, std::uint64_t ticketToken,
    std::uint64_t presentationFrameToken, void* responseBytes,
    std::uint64_t responseCapacity) noexcept {
    return BarriEww::Rendering::Interoperability::RenderingRuntimeBoundary::
        submitReadyRenderingExecution(runtimeToken, ticketToken, presentationFrameToken,
                                      responseBytes, responseCapacity);
}

extern "C" std::uint32_t barriEwwCancelRenderingExecutionVersion1(
    std::uint64_t runtimeToken, std::uint64_t ticketToken, void* responseBytes,
    std::uint64_t responseCapacity) noexcept {
    return BarriEww::Rendering::Interoperability::RenderingRuntimeBoundary::
        cancelRenderingExecution(runtimeToken, ticketToken, responseBytes, responseCapacity);
}

extern "C" std::uint32_t barriEwwReleaseRenderingExecutionVersion1(
    std::uint64_t runtimeToken, std::uint64_t ticketToken, void* responseBytes,
    std::uint64_t responseCapacity) noexcept {
    return BarriEww::Rendering::Interoperability::RenderingRuntimeBoundary::
        releaseRenderingExecution(runtimeToken, ticketToken, responseBytes, responseCapacity);
}

extern "C" std::uint32_t barriEwwReleaseRenderingFrameResourcesVersion1(
    std::uint64_t runtimeToken, std::uint64_t frameTableToken, void* responseBytes,
    std::uint64_t responseCapacity) noexcept {
    return BarriEww::Rendering::Interoperability::RenderingRuntimeBoundary::
        releaseRenderingFrameResources(runtimeToken, frameTableToken, responseBytes,
                                       responseCapacity);
}

extern "C" std::uint32_t barriEwwDrainRenderingRuntimeVersion1(
    std::uint64_t runtimeToken, std::uint64_t timeoutNanoseconds, void* responseBytes,
    std::uint64_t responseCapacity) noexcept {
    return BarriEww::Rendering::Interoperability::RenderingRuntimeBoundary::
        drainRenderingRuntime(runtimeToken, timeoutNanoseconds, responseBytes,
                              responseCapacity);
}

extern "C" std::uint32_t barriEwwDestroyRenderingRuntimeVersion1(
    std::uint64_t runtimeToken, void* responseBytes,
    std::uint64_t responseCapacity) noexcept {
    return BarriEww::Rendering::Interoperability::RenderingRuntimeBoundary::
        destroyRenderingRuntime(runtimeToken, responseBytes, responseCapacity);
}
