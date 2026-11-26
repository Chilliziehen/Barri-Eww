#pragma once

#include <chrono>
#include <cstdint>
#include <expected>
#include <vector>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Single-threaded creation/destruction and frame access.
 * @brief Owns the baseline visible presentation swapchain generation while borrowing the
 *        Java-created device, surface and queues (ADR-0004).
 * @warning MemoryOwnership: Owns swapchain, image views and per-frame synchronization
 *          objects. Borrows all bootstrap handles.
 */
class VulkanPresentationRuntime {
public:
    struct CreateInfo {
        VkPhysicalDevice m_physicalDevice;
        VkDevice m_logicalDevice;
        VkSurfaceKHR m_surface;
        VkQueue m_graphicsQueue;
        VkQueue m_presentQueue;
        std::uint32_t m_graphicsQueueFamilyIndex;
        std::uint32_t m_presentQueueFamilyIndex;
        std::uint32_t m_framebufferWidth;
        std::uint32_t m_framebufferHeight;
        std::uint32_t m_framesInFlightCount;
    };

    struct CreationFailure {
        std::int32_t m_vulkanResult;
        bool m_unsupportedSurface;
    };

    /**
     * @brief Completed-frame CPU timing and identity (FrameMetricsVersion1 semantics).
     *        GPU durations are populated only when timestamp metrics are compiled in.
     */
    struct FrameMetrics {
        std::uint64_t m_frameSequence = 0u;
        std::uint64_t m_swapchainGeneration = 0u;
        std::uint32_t m_frameSlotIndex = 0u;
        std::uint32_t m_imageIndex = 0u;
        std::int32_t m_presentResultValue = 0;
        std::uint32_t m_validFlags = 0u;
        std::uint64_t m_fenceWaitNanoseconds = 0u;
        std::uint64_t m_acquireNanoseconds = 0u;
        std::uint64_t m_nativeSubmitCallNanoseconds = 0u;
        std::uint64_t m_presentCallNanoseconds = 0u;
        std::uint64_t m_totalCpuFrameNanoseconds = 0u;
        std::uint64_t m_computeGpuNanoseconds = 0u;
        std::uint64_t m_graphicsGpuNanoseconds = 0u;
        std::uint64_t m_finalTransferGpuNanoseconds = 0u;
        std::uint64_t m_totalSubmittedGpuNanoseconds = 0u;
    };

    /** The validFlags bit set once a completed frame recorded CPU timings. */
    static constexpr std::uint32_t m_cpuMetricsValidFlag = 0x1u;

    enum class FrameStatus : std::uint32_t {
        Success = 0,
        SurfaceUnavailable = 1,
        RecreateRequired = 2,
        Suboptimal = 3,
    };

    struct BeginFrameResult {
        FrameStatus m_status = FrameStatus::Success;
        std::uint32_t m_frameSlotIndex = 0u;
        std::uint32_t m_imageIndex = 0u;
        std::uint64_t m_frameSequence = 0u;
        std::uint64_t m_swapchainGeneration = 0u;
        bool m_priorMetricsValid = false;
        FrameMetrics m_priorMetrics{};
        std::int32_t m_vulkanResult = 0;
    };

    struct SubmitFrameResult {
        FrameStatus m_status = FrameStatus::Success;
        std::int32_t m_vulkanResult = 0;
    };

    /**
     * @brief The swapchain image the open frame owns, exposed so an external renderer can write it.
     * @note After beginFrame the presentation engine no longer reads the image and its previous
     *       contents are undefined, so a writer may declare VK_IMAGE_LAYOUT_UNDEFINED as the
     *       layout it starts from.
     */
    struct AcquiredImage {
        VkImage m_image = VK_NULL_HANDLE;
        std::uint32_t m_imageIndex = 0u;
        std::uint32_t m_width = 0u;
        std::uint32_t m_height = 0u;
        VkFormat m_format = VK_FORMAT_UNDEFINED;
    };

    /** Creates one MAILBOX→FIFO swapchain generation with TRANSFER_DST support. */
    [[nodiscard]] static std::expected<VulkanPresentationRuntime, CreationFailure>
    create(const CreateInfo& createInfo);

    VulkanPresentationRuntime(const VulkanPresentationRuntime&) = delete;
    VulkanPresentationRuntime& operator=(const VulkanPresentationRuntime&) = delete;

    /** Move transfers every owned swapchain and synchronization object. */
    VulkanPresentationRuntime(VulkanPresentationRuntime&& movedFrom) noexcept;

    VulkanPresentationRuntime& operator=(VulkanPresentationRuntime&&) = delete;

    /** Destroys sync objects, image views and swapchain after draining borrowed queues. */
    ~VulkanPresentationRuntime();

    /**
     * @brief Waits the next frame slot, acquires a swapchain image and reports the metrics
     *        of the previous frame that reused that slot.
     * @param framebufferWidth Current framebuffer width; 0 means the surface is unavailable
     * @param framebufferHeight Current framebuffer height; 0 means the surface is unavailable
     */
    [[nodiscard]] BeginFrameResult beginFrame(std::uint32_t framebufferWidth,
                                              std::uint32_t framebufferHeight);

    /**
     * @brief Submits the prerecorded command buffer for the open frame and presents it.
     * @param commandBuffer The prerecorded primary command buffer, or VK_NULL_HANDLE for a
     *        transition-free present of the acquired image
     * @note The acquire of this frame completed before beginFrame returned, so the submission
     *       itself waits on no semaphore and may target the image directly.
     */
    [[nodiscard]] SubmitFrameResult submitAndPresentFrame(VkCommandBuffer commandBuffer);

    /**
     * @brief Records the acquired image's transition from the caller-declared layout into
     *        VK_IMAGE_LAYOUT_PRESENT_SRC_KHR, then submits and presents that transition.
     *        It is the closing half of rendering the acquired image from outside this runtime.
     * @param sourceLayout The layout the external renderer left the image in
     * @return SubmitFrameResult Submission status, with VK_NOT_READY when no frame is open
     */
    [[nodiscard]] SubmitFrameResult presentAcquiredImageFromLayout(VkImageLayout sourceLayout);

    /**
     * @brief Records a clear for the already-open frame, then submits and presents it.
     * @param const float clearColor[3] The RGB clear color (alpha is forced to 1)
     * @return SubmitFrameResult Submission status, with VK_NOT_READY when no frame is open
     */
    [[nodiscard]] SubmitFrameResult submitAndPresentClearFrame(const float clearColor[3]);

    /**
     * @brief Begins a frame, records a clear of the acquired swapchain image to the given
     *        color (transition Undefined -> TransferDestination -> clear -> Present), submits
     *        and presents it. This is the baseline visible milestone (ADR-0004 D5.1).
     * @param framebufferWidth Current framebuffer width; 0 signals an unavailable surface
     * @param framebufferHeight Current framebuffer height; 0 signals an unavailable surface
     * @param clearColor The RGBA clear color (alpha is forced to 1)
     * @param outBeginResult Receives the begin-frame identity, status and prior metrics
     */
    [[nodiscard]] SubmitFrameResult presentClearFrame(std::uint32_t framebufferWidth,
                                                      std::uint32_t framebufferHeight,
                                                      const float clearColor[3],
                                                      BeginFrameResult& outBeginResult);

    /** The selected concrete surface format. */
    [[nodiscard]] VkFormat imageFormat() const noexcept { return m_surfaceFormat.format; }

    /**
     * @brief The image acquired by the open frame, or an image-less value when no frame is open.
     */
    [[nodiscard]] AcquiredImage acquiredImage() const noexcept {
        if (!m_isFrameOpen || m_acquiredImageIndex >= m_images.size()) {
            return AcquiredImage{};
        }
        return AcquiredImage{m_images[m_acquiredImageIndex], m_acquiredImageIndex,
                             m_extent.width, m_extent.height, m_surfaceFormat.format};
    }

    /** The selected present mode (MAILBOX when available, FIFO otherwise). */
    [[nodiscard]] VkPresentModeKHR presentMode() const noexcept { return m_presentMode; }

    /** The selected swapchain sharing mode. */
    [[nodiscard]] VkSharingMode sharingMode() const noexcept { return m_sharingMode; }

    /** The number of swapchain images in this generation. */
    [[nodiscard]] std::uint32_t imageCount() const noexcept {
        return static_cast<std::uint32_t>(m_images.size());
    }

    /** The number of in-flight frame slots. */
    [[nodiscard]] std::uint32_t framesInFlightCount() const noexcept {
        return static_cast<std::uint32_t>(m_frameSlots.size());
    }

    /** The current swapchain generation identifier (increments on each recreation). */
    [[nodiscard]] std::uint64_t swapchainGeneration() const noexcept {
        return m_swapchainGeneration;
    }

    /** Whether a frame is currently open between beginFrame and submitAndPresentFrame. */
    [[nodiscard]] bool isFrameOpen() const noexcept { return m_isFrameOpen; }

private:
    struct FrameSlot {
        /* Acquire is fence-based: the fence signals when the presentation engine released the
           image, so beginFrame can wait for it on the CPU and every later queue submission may
           target the image without waiting on a semaphore. */
        VkFence m_acquireFence = VK_NULL_HANDLE;
        VkSemaphore m_renderFinishedSemaphore = VK_NULL_HANDLE;
        VkFence m_inFlightFence = VK_NULL_HANDLE;
        FrameMetrics m_completedMetrics{};
        bool m_hasCompletedMetrics = false;
    };

    VulkanPresentationRuntime(VkDevice logicalDevice, VkQueue graphicsQueue,
                              VkQueue presentQueue, VkSurfaceKHR surface,
                              VkSwapchainKHR swapchain, VkCommandPool commandPool,
                              VkSurfaceFormatKHR surfaceFormat,
                              VkPresentModeKHR presentMode, VkSharingMode sharingMode,
                              VkExtent2D extent, std::vector<VkImage> images,
                              std::vector<VkImageView> imageViews,
                              std::vector<VkCommandBuffer> frameCommandBuffers,
                              std::vector<FrameSlot> frameSlots) noexcept;

    void recordClearCommandBuffer(VkCommandBuffer commandBuffer, VkImage swapchainImage,
                                  const float clearColor[3]);

    void recordPresentTransition(VkCommandBuffer commandBuffer, VkImage swapchainImage,
                                 VkImageLayout sourceLayout);

    void destroyOwnedObjects() noexcept;

    VkDevice m_logicalDevice = VK_NULL_HANDLE;
    VkQueue m_graphicsQueue = VK_NULL_HANDLE;
    VkQueue m_presentQueue = VK_NULL_HANDLE;
    VkSurfaceKHR m_surface = VK_NULL_HANDLE;
    VkSwapchainKHR m_swapchain = VK_NULL_HANDLE;
    VkCommandPool m_commandPool = VK_NULL_HANDLE;
    VkSurfaceFormatKHR m_surfaceFormat{};
    VkPresentModeKHR m_presentMode = VK_PRESENT_MODE_FIFO_KHR;
    VkSharingMode m_sharingMode = VK_SHARING_MODE_EXCLUSIVE;
    VkExtent2D m_extent{};
    std::vector<VkImage> m_images;
    std::vector<VkImageView> m_imageViews;
    std::vector<VkFence> m_imageInFlightFences;
    std::vector<VkCommandBuffer> m_frameCommandBuffers;
    std::vector<FrameSlot> m_frameSlots;
    std::uint64_t m_swapchainGeneration = 1u;
    std::uint64_t m_frameSequence = 0u;
    std::uint32_t m_currentFrameSlot = 0u;
    std::uint32_t m_acquiredImageIndex = 0u;
    bool m_isFrameOpen = false;
    FrameMetrics m_openFrameMetrics{};
    std::chrono::steady_clock::time_point m_frameStartTimePoint{};
};

} // namespace BarriEww
