#pragma once

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Stateless; every entry point borrows its buffers only for the call.
 * Exported 0.2 boundary of the rendering runtime. Every export returns an operation status, never
 * throws, and writes no byte outside the caller-provided response buffer. Input buffers are
 * validated and copied before any asynchronous work is published.
 */
class RenderingRuntimeBoundary {
public:
    /**
     * @param const void* requestBytes Borrowed create request
     * @param std::uint64_t requestByteCount Request byte count
     * @param void* responseBytes Caller-owned response buffer
     * @param std::uint64_t responseCapacity Response capacity
     * @return std::uint32_t Operation status
     */
    [[nodiscard]] static std::uint32_t createRenderingRuntime(
        const void* requestBytes, std::uint64_t requestByteCount, void* responseBytes,
        std::uint64_t responseCapacity) noexcept;

    /**
     * @note ThreadSafety: Owner thread, right after create and before the first realize.
     * Attaches the host's Vulkan device to one runtime. The host guarantees the handles are real and
     * outlives the runtime; this call only checks that none of them is null.
     *
     * @param std::uint64_t runtimeToken Runtime token
     * @param std::uint64_t physicalDevice Borrowed VkPhysicalDevice handle
     * @param std::uint64_t logicalDevice Borrowed VkDevice handle
     * @param std::uint64_t graphicsQueue Borrowed VkQueue handle
     * @param std::uint32_t graphicsQueueFamily Family index of that queue
     * @param void* responseBytes Caller-owned response buffer
     * @param std::uint64_t responseCapacity Response capacity
     * @return std::uint32_t Operation status
     */
    [[nodiscard]] static std::uint32_t attachVulkanDevice(
        std::uint64_t runtimeToken, std::uint64_t physicalDevice,
        std::uint64_t logicalDevice, std::uint64_t graphicsQueue,
        std::uint32_t graphicsQueueFamily, void* responseBytes,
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
     * @note ThreadSafety: Owner thread, after attach and before the realize that uses the token.
     * Registers a host image so a BORROWED request can resolve to it through its token.
     *
     * @param std::uint64_t runtimeToken Runtime token
     * @param std::uint64_t registrationToken Token the request carries
     * @param std::uint64_t imageHandle Borrowed host image handle
     * @param std::uint32_t neutralFormat Neutral format code of that image
     * @param std::uint32_t width Image width in texels
     * @param std::uint32_t height Image height in texels
     * @param std::uint32_t initialLayout VkImageLayout the host left the image in
     * @param void* responseBytes Caller-owned response buffer
     * @param std::uint64_t responseCapacity Response capacity
     * @return std::uint32_t Operation status
     */
    [[nodiscard]] static std::uint32_t importExternalImage(
        std::uint64_t runtimeToken, std::uint64_t registrationToken, std::uint64_t imageHandle,
        std::uint32_t neutralFormat, std::uint32_t width, std::uint32_t height,
        std::uint32_t initialLayout, void* responseBytes,
        std::uint64_t responseCapacity) noexcept;

    [[nodiscard]] static std::uint32_t realizeRenderingFrame(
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
    [[nodiscard]] static std::uint32_t enqueueRenderingFrame(
        std::uint64_t runtimeToken, const void* requestBytes, std::uint64_t requestByteCount,
        void* responseBytes, std::uint64_t responseCapacity) noexcept;

    /**
     * @param std::uint64_t runtimeToken Runtime token
     * @param std::uint64_t ticketToken Execution ticket token
     * @param std::uint64_t afterReceiptSequence Return receipts strictly after this sequence
     * @param void* responseBytes Caller-owned response buffer
     * @param std::uint64_t responseCapacity Response capacity
     * @return std::uint32_t Operation status
     */
    [[nodiscard]] static std::uint32_t pollRenderingExecution(
        std::uint64_t runtimeToken, std::uint64_t ticketToken,
        std::uint64_t afterReceiptSequence, void* responseBytes,
        std::uint64_t responseCapacity) noexcept;

    /**
     * @param std::uint64_t runtimeToken Runtime token
     * @param std::uint64_t ticketToken Execution ticket token
     * @param std::uint64_t presentationFrameToken Presentation frame token, or zero
     * @param void* responseBytes Caller-owned response buffer
     * @param std::uint64_t responseCapacity Response capacity
     * @return std::uint32_t Operation status
     */
    [[nodiscard]] static std::uint32_t submitReadyRenderingExecution(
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
    [[nodiscard]] static std::uint32_t cancelRenderingExecution(
        std::uint64_t runtimeToken, std::uint64_t ticketToken, void* responseBytes,
        std::uint64_t responseCapacity) noexcept;

    /**
     * @param std::uint64_t runtimeToken Runtime token
     * @param std::uint64_t ticketToken Execution ticket token
     * @param void* responseBytes Caller-owned response buffer
     * @param std::uint64_t responseCapacity Response capacity
     * @return std::uint32_t Operation status
     */
    [[nodiscard]] static std::uint32_t releaseRenderingExecution(
        std::uint64_t runtimeToken, std::uint64_t ticketToken, void* responseBytes,
        std::uint64_t responseCapacity) noexcept;

    /**
     * @param std::uint64_t runtimeToken Runtime token
     * @param std::uint64_t frameTableToken Frame table token to release
     * @param void* responseBytes Caller-owned response buffer
     * @param std::uint64_t responseCapacity Response capacity
     * @return std::uint32_t Operation status
     */
    [[nodiscard]] static std::uint32_t releaseRenderingFrameResources(
        std::uint64_t runtimeToken, std::uint64_t frameTableToken, void* responseBytes,
        std::uint64_t responseCapacity) noexcept;

    /**
     * @param std::uint64_t runtimeToken Runtime token
     * @param std::uint64_t timeoutNanoseconds Bounded wait budget
     * @param void* responseBytes Caller-owned response buffer
     * @param std::uint64_t responseCapacity Response capacity
     * @return std::uint32_t Operation status
     */
    [[nodiscard]] static std::uint32_t drainRenderingRuntime(
        std::uint64_t runtimeToken, std::uint64_t timeoutNanoseconds, void* responseBytes,
        std::uint64_t responseCapacity) noexcept;

    /**
     * @param std::uint64_t runtimeToken Runtime token
     * @param void* responseBytes Caller-owned response buffer
     * @param std::uint64_t responseCapacity Response capacity
     * @return std::uint32_t Operation status
     */
    [[nodiscard]] static std::uint32_t destroyRenderingRuntime(
        std::uint64_t runtimeToken, void* responseBytes,
        std::uint64_t responseCapacity) noexcept;
};

} // namespace BarriEww::Rendering::Interoperability
