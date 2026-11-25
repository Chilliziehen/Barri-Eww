#pragma once

#include <cstdint>

#if defined(_WIN32)
    #if defined(BARRIEWW_NATIVE_FFM_EXPORTS)
        #define BARRIEWW_RENDERING_FFM_EXPORT __declspec(dllexport)
    #else
        #define BARRIEWW_RENDERING_FFM_EXPORT __declspec(dllimport)
    #endif
#else
    #define BARRIEWW_RENDERING_FFM_EXPORT __attribute__((visibility("default")))
#endif

/**
 * @note ThreadSafety: Every export is stateless and forwards to the rendering runtime boundary,
 * which is noexcept and owns its own synchronization.
 * Exported 0.2 rendering runtime ABI consumed by the Java FFM binding. Pointers are borrowed for
 * the duration of one call; Native copies or writes synchronously and keeps nothing afterwards.
 */
extern "C" {

/**
 * @param const void* requestBytes Borrowed create request
 * @param std::uint64_t requestByteCount Request byte count
 * @param void* responseBytes Caller-owned response buffer
 * @param std::uint64_t responseCapacity Response capacity
 * @return std::uint32_t Operation status
 */
BARRIEWW_RENDERING_FFM_EXPORT std::uint32_t barriEwwCreateRenderingRuntimeVersion1(
    const void* requestBytes, std::uint64_t requestByteCount, void* responseBytes,
    std::uint64_t responseCapacity) noexcept;

/**
 * @param std::uint64_t runtimeToken Runtime token
 * @param const void* requestBytes Borrowed realize request
 * @param std::uint64_t requestByteCount Request byte count
 * @param void* responseBytes Caller-owned response buffer
 * @param std::uint64_t responseCapacity Response capacity
 * @return std::uint32_t Operation status
 */
/**
 * @param std::uint64_t runtimeToken Runtime token
 * @param std::uint64_t physicalDevice Borrowed VkPhysicalDevice handle
 * @param std::uint64_t logicalDevice Borrowed VkDevice handle
 * @param std::uint64_t graphicsQueue Borrowed VkQueue handle
 * @param std::uint32_t graphicsQueueFamily Family index of that queue
 * @param void* responseBytes Caller-owned response buffer
 * @param std::uint64_t responseCapacity Response capacity
 * @return std::uint32_t Operation status
 */
BARRIEWW_RENDERING_FFM_EXPORT std::uint32_t barriEwwAttachVulkanDeviceVersion1(
    std::uint64_t runtimeToken, std::uint64_t physicalDevice, std::uint64_t logicalDevice,
    std::uint64_t graphicsQueue, std::uint32_t graphicsQueueFamily, void* responseBytes,
    std::uint64_t responseCapacity) noexcept;

/**
 * @param std::uint64_t runtimeToken Runtime token
 * @param std::uint64_t registrationToken Token the borrowed request carries
 * @param std::uint64_t imageHandle Borrowed host image handle
 * @param std::uint32_t neutralFormat Neutral format code
 * @param std::uint32_t width Image width in texels
 * @param std::uint32_t height Image height in texels
 * @param std::uint32_t initialLayout VkImageLayout the host left the image in
 * @param void* responseBytes Caller-owned response buffer
 * @param std::uint64_t responseCapacity Response capacity
 * @return std::uint32_t Operation status
 */
BARRIEWW_RENDERING_FFM_EXPORT std::uint32_t barriEwwImportExternalImageVersion1(
    std::uint64_t runtimeToken, std::uint64_t registrationToken, std::uint64_t imageHandle,
    std::uint32_t neutralFormat, std::uint32_t width, std::uint32_t height,
    std::uint32_t initialLayout, void* responseBytes,
    std::uint64_t responseCapacity) noexcept;

BARRIEWW_RENDERING_FFM_EXPORT std::uint32_t barriEwwRealizeRenderingFrameVersion1(
    std::uint64_t runtimeToken, const void* requestBytes, std::uint64_t requestByteCount,
    void* responseBytes, std::uint64_t responseCapacity) noexcept;

/**
 * @param std::uint64_t runtimeToken Runtime token
 * @param const void* requestBytes Borrowed enqueue request
 * @param std::uint64_t requestByteCount Request byte count
 * @param void* responseBytes Caller-owned response buffer
 * @param std::uint64_t responseCapacity Response capacity
 * @return std::uint32_t Operation status
 */
BARRIEWW_RENDERING_FFM_EXPORT std::uint32_t barriEwwEnqueueRenderingFrameVersion1(
    std::uint64_t runtimeToken, const void* requestBytes, std::uint64_t requestByteCount,
    void* responseBytes, std::uint64_t responseCapacity) noexcept;

/**
 * @param std::uint64_t runtimeToken Runtime token
 * @param std::uint64_t ticketToken Execution ticket token
 * @param std::uint64_t afterReceiptSequence Receipt cursor
 * @param void* responseBytes Caller-owned response buffer
 * @param std::uint64_t responseCapacity Response capacity
 * @return std::uint32_t Operation status
 */
BARRIEWW_RENDERING_FFM_EXPORT std::uint32_t barriEwwPollRenderingExecutionVersion1(
    std::uint64_t runtimeToken, std::uint64_t ticketToken, std::uint64_t afterReceiptSequence,
    void* responseBytes, std::uint64_t responseCapacity) noexcept;

/**
 * @param std::uint64_t runtimeToken Runtime token
 * @param std::uint64_t ticketToken Execution ticket token
 * @param std::uint64_t presentationFrameToken Presentation frame token, or zero
 * @param void* responseBytes Caller-owned response buffer
 * @param std::uint64_t responseCapacity Response capacity
 * @return std::uint32_t Operation status
 */
BARRIEWW_RENDERING_FFM_EXPORT std::uint32_t barriEwwSubmitReadyRenderingExecutionVersion1(
    std::uint64_t runtimeToken, std::uint64_t ticketToken,
    std::uint64_t presentationFrameToken, void* responseBytes,
    std::uint64_t responseCapacity) noexcept;

/**
 * @param std::uint64_t runtimeToken Runtime token
 * @param std::uint64_t ticketToken Execution ticket token
 * @param void* responseBytes Caller-owned response buffer
 * @param std::uint64_t responseCapacity Response capacity
 * @return std::uint32_t Operation status
 */
BARRIEWW_RENDERING_FFM_EXPORT std::uint32_t barriEwwCancelRenderingExecutionVersion1(
    std::uint64_t runtimeToken, std::uint64_t ticketToken, void* responseBytes,
    std::uint64_t responseCapacity) noexcept;

/**
 * @param std::uint64_t runtimeToken Runtime token
 * @param std::uint64_t ticketToken Execution ticket token
 * @param void* responseBytes Caller-owned response buffer
 * @param std::uint64_t responseCapacity Response capacity
 * @return std::uint32_t Operation status
 */
BARRIEWW_RENDERING_FFM_EXPORT std::uint32_t barriEwwReleaseRenderingExecutionVersion1(
    std::uint64_t runtimeToken, std::uint64_t ticketToken, void* responseBytes,
    std::uint64_t responseCapacity) noexcept;

/**
 * @param std::uint64_t runtimeToken Runtime token
 * @param std::uint64_t frameTableToken Frame table token
 * @param void* responseBytes Caller-owned response buffer
 * @param std::uint64_t responseCapacity Response capacity
 * @return std::uint32_t Operation status
 */
BARRIEWW_RENDERING_FFM_EXPORT std::uint32_t barriEwwReleaseRenderingFrameResourcesVersion1(
    std::uint64_t runtimeToken, std::uint64_t frameTableToken, void* responseBytes,
    std::uint64_t responseCapacity) noexcept;

/**
 * @param std::uint64_t runtimeToken Runtime token
 * @param std::uint64_t timeoutNanoseconds Bounded drain budget
 * @param void* responseBytes Caller-owned response buffer
 * @param std::uint64_t responseCapacity Response capacity
 * @return std::uint32_t Operation status
 */
BARRIEWW_RENDERING_FFM_EXPORT std::uint32_t barriEwwDrainRenderingRuntimeVersion1(
    std::uint64_t runtimeToken, std::uint64_t timeoutNanoseconds, void* responseBytes,
    std::uint64_t responseCapacity) noexcept;

/**
 * @param std::uint64_t runtimeToken Runtime token
 * @param void* responseBytes Caller-owned response buffer
 * @param std::uint64_t responseCapacity Response capacity
 * @return std::uint32_t Operation status
 */
BARRIEWW_RENDERING_FFM_EXPORT std::uint32_t barriEwwDestroyRenderingRuntimeVersion1(
    std::uint64_t runtimeToken, void* responseBytes,
    std::uint64_t responseCapacity) noexcept;

} // extern "C"
