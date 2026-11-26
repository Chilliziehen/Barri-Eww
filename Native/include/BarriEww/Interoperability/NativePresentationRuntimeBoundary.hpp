#pragma once

#include <cstddef>
#include <cstdint>
#include <type_traits>

#if defined(_WIN32)
    #if defined(BARRIEWW_NATIVE_FFM_EXPORTS)
        #define BARRIEWW_PRESENTATION_FFM_EXPORT __declspec(dllexport)
    #else
        #define BARRIEWW_PRESENTATION_FFM_EXPORT __declspec(dllimport)
    #endif
#else
    #define BARRIEWW_PRESENTATION_FFM_EXPORT __attribute__((visibility("default")))
#endif

namespace BarriEww {

/**
 * @note ThreadSafety: Enumeration; trivially thread-safe.
 * @brief Stable operation-level results of presentation runtime creation/destruction.
 */
enum class NativePresentationRuntimeOperationResult : std::uint32_t {
    Success = 0,
    InvalidArgument = 1,
    UnsupportedSurface = 2,
    VulkanFailure = 3,
    InternalFailure = 4,
};

/**
 * @note ThreadSafety: Enumeration; trivially thread-safe.
 * @brief Normal Version 1 frame outcomes; ordinary recreation is not an exception.
 */
enum class NativePresentationFrameStatus : std::uint32_t {
    Success = 0,
    SurfaceUnavailable = 1,
    RecreateRequired = 2,
    Suboptimal = 3,
};

/**
 * @note ThreadSafety: Plain input record; separate instances are concurrency-safe.
 * @brief Java-owned Vulkan bootstrap handles borrowed by one Native presentation runtime.
 * @warning MemoryOwnership: Java owns every encoded Vulkan handle and keeps it valid until
 *          Native runtime destruction returns. Native copies scalar values and destroys
 *          none of the borrowed bootstrap objects.
 */
struct NativePresentationRuntimeCreateInfoVersion1 {
    std::uint64_t m_instanceHandle;
    std::uint64_t m_physicalDeviceHandle;
    std::uint64_t m_logicalDeviceHandle;
    std::uint64_t m_surfaceHandle;
    std::uint64_t m_graphicsQueueHandle;
    std::uint64_t m_presentQueueHandle;
    std::uint32_t m_graphicsQueueFamilyIndex;
    std::uint32_t m_presentQueueFamilyIndex;
    std::uint32_t m_framebufferWidth;
    std::uint32_t m_framebufferHeight;
    std::uint32_t m_framesInFlightCount;
    std::uint32_t m_reservedFlags;
};

/**
 * @note ThreadSafety: Plain output record; separate instances are concurrency-safe.
 * @brief Creation result containing one Native-owned opaque runtime address.
 * @warning MemoryOwnership: Native owns runtimeAddress after Success; Java must destroy it
 *          exactly once before destroying any borrowed Vulkan bootstrap object.
 */
struct NativePresentationRuntimeCreateResultVersion1 {
    std::uint64_t m_runtimeAddress;
    std::int32_t m_vulkanResult;
    std::uint32_t m_selectedFormatValue;
    std::uint32_t m_selectedPresentModeValue;
    std::uint32_t m_selectedSharingModeValue;
    std::uint32_t m_swapchainImageCount;
    std::uint32_t m_reserved;
};

static_assert(sizeof(NativePresentationRuntimeCreateInfoVersion1) == 72u);
static_assert(offsetof(NativePresentationRuntimeCreateInfoVersion1, m_surfaceHandle) == 24u);
static_assert(offsetof(NativePresentationRuntimeCreateInfoVersion1,
                       m_graphicsQueueFamilyIndex) == 48u);
static_assert(std::is_standard_layout_v<NativePresentationRuntimeCreateInfoVersion1>);
static_assert(std::is_trivially_copyable_v<NativePresentationRuntimeCreateInfoVersion1>);
static_assert(sizeof(NativePresentationRuntimeCreateResultVersion1) == 32u);
static_assert(std::is_standard_layout_v<NativePresentationRuntimeCreateResultVersion1>);

/**
 * @note ThreadSafety: Plain output record; separate instances are concurrency-safe.
 * @brief Completed-frame CPU/GPU timings and identity (§6.7.3). GPU durations are populated
 *        only when timestamp metrics are compiled in; validFlags reports which are valid.
 */
struct NativePresentationFrameMetricsVersion1 {
    std::uint64_t m_frameSequence;
    std::uint64_t m_swapchainGeneration;
    std::uint32_t m_frameSlotIndex;
    std::uint32_t m_imageIndex;
    std::uint32_t m_validFlags;
    std::int32_t m_presentResultValue;
    std::uint64_t m_fenceWaitNanoseconds;
    std::uint64_t m_acquireNanoseconds;
    std::uint64_t m_nativeSubmitCallNanoseconds;
    std::uint64_t m_presentCallNanoseconds;
    std::uint64_t m_totalCpuFrameNanoseconds;
    std::uint64_t m_computeGpuNanoseconds;
    std::uint64_t m_graphicsGpuNanoseconds;
    std::uint64_t m_finalTransferGpuNanoseconds;
    std::uint64_t m_totalSubmittedGpuNanoseconds;
    std::uint32_t m_presentModeValue;
    std::uint32_t m_sharingModeValue;
};

static_assert(sizeof(NativePresentationFrameMetricsVersion1) == 112u);
static_assert(offsetof(NativePresentationFrameMetricsVersion1, m_fenceWaitNanoseconds) == 32u);
static_assert(offsetof(NativePresentationFrameMetricsVersion1, m_presentModeValue) == 104u);
static_assert(std::is_standard_layout_v<NativePresentationFrameMetricsVersion1>);
static_assert(std::is_trivially_copyable_v<NativePresentationFrameMetricsVersion1>);

/**
 * @note ThreadSafety: Plain output record; separate instances are concurrency-safe.
 * @brief Begin-frame identity and status; priorMetricsValid marks a populated metrics
 *        out-parameter for the prior frame that reused this slot.
 */
struct NativePresentationBeginFrameResultVersion1 {
    std::uint32_t m_frameStatusValue;
    std::uint32_t m_frameSlotIndex;
    std::uint32_t m_imageIndex;
    std::uint32_t m_priorMetricsValid;
    std::uint64_t m_frameSequence;
    std::uint64_t m_swapchainGeneration;
    std::int32_t m_vulkanResult;
    std::uint32_t m_reserved;
};

static_assert(sizeof(NativePresentationBeginFrameResultVersion1) == 40u);
static_assert(std::is_standard_layout_v<NativePresentationBeginFrameResultVersion1>);

/**
 * @note ThreadSafety: Plain output record; separate instances are concurrency-safe.
 * @brief Submit-and-present status and raw Vulkan result.
 */
struct NativePresentationSubmitFrameResultVersion1 {
    std::uint32_t m_frameStatusValue;
    std::int32_t m_vulkanResult;
};

static_assert(sizeof(NativePresentationSubmitFrameResultVersion1) == 8u);
static_assert(std::is_standard_layout_v<NativePresentationSubmitFrameResultVersion1>);

/**
 * @note ThreadSafety: Plain output record; separate instances are concurrency-safe.
 * @brief The swapchain image the open frame owns, exposed so an external renderer can write it
 *        and the runtime can present it afterwards.
 * @warning MemoryOwnership: The handle stays owned by the Native presentation runtime and is
 *          invalid as soon as the runtime is destroyed or the swapchain is recreated.
 */
struct NativePresentationAcquiredImageVersion1 {
    std::uint64_t m_imageHandle;
    std::uint32_t m_imageIndex;
    std::uint32_t m_width;
    std::uint32_t m_height;
    std::uint32_t m_formatValue;
    std::uint32_t m_reserved;
};

static_assert(sizeof(NativePresentationAcquiredImageVersion1) == 32u);
static_assert(offsetof(NativePresentationAcquiredImageVersion1, m_width) == 12u);
static_assert(std::is_standard_layout_v<NativePresentationAcquiredImageVersion1>);
static_assert(std::is_trivially_copyable_v<NativePresentationAcquiredImageVersion1>);

} // namespace BarriEww

/**
 * @note ThreadSafety: Not thread-safe; call on the single presentation/render thread.
 * @brief Creates the Native-owned Version 1 swapchain and frame runtime around Java-owned
 *        Vulkan bootstrap handles.
 * @param const BarriEww::NativePresentationRuntimeCreateInfoVersion1* createInfo Borrowed
 *        fixed-layout creation input
 * @param BarriEww::NativePresentationRuntimeCreateResultVersion1* createResult Writable
 *        creation result, cleared before work
 * @return BarriEww::NativePresentationRuntimeOperationResult Stable operation result
 * @warning MemoryOwnership: Java owns both records and every input handle; Native borrows
 *          them during the call. Success transfers ownership only of runtimeAddress to Java.
 */
extern "C" BARRIEWW_PRESENTATION_FFM_EXPORT
BarriEww::NativePresentationRuntimeOperationResult
barriEwwCreatePresentationRuntimeVersion1(
    const BarriEww::NativePresentationRuntimeCreateInfoVersion1* createInfo,
    BarriEww::NativePresentationRuntimeCreateResultVersion1* createResult) noexcept;

/**
 * @note ThreadSafety: Not thread-safe; call on the owning presentation/render thread.
 * @brief Drains and destroys one Version 1 Native presentation runtime.
 * @param std::uint64_t runtimeAddress Native-owned address returned by create
 * @return BarriEww::NativePresentationRuntimeOperationResult Stable operation result
 * @warning MemoryOwnership: Native frees the runtime. Java must never reuse the address.
 */
extern "C" BARRIEWW_PRESENTATION_FFM_EXPORT
BarriEww::NativePresentationRuntimeOperationResult
barriEwwDestroyPresentationRuntimeVersion1(std::uint64_t runtimeAddress) noexcept;

/**
 * @note ThreadSafety: Not thread-safe; call on the owning presentation/render thread.
 * @brief Waits the next frame slot, acquires an image and reports prior-frame metrics.
 * @param std::uint64_t runtimeAddress Native-owned runtime address
 * @param std::uint32_t framebufferWidth Current framebuffer width; 0 means unavailable
 * @param std::uint32_t framebufferHeight Current framebuffer height; 0 means unavailable
 * @param BarriEww::NativePresentationBeginFrameResultVersion1* beginResult Writable result
 * @param BarriEww::NativePresentationFrameMetricsVersion1* priorMetrics Writable metrics of
 *        the prior frame that reused this slot; cleared then filled when valid
 * @return BarriEww::NativePresentationRuntimeOperationResult Stable operation result
 * @warning MemoryOwnership: Java owns both output records; Native writes them synchronously.
 */
extern "C" BARRIEWW_PRESENTATION_FFM_EXPORT
BarriEww::NativePresentationRuntimeOperationResult
barriEwwBeginPresentationFrameVersion1(
    std::uint64_t runtimeAddress, std::uint32_t framebufferWidth,
    std::uint32_t framebufferHeight,
    BarriEww::NativePresentationBeginFrameResultVersion1* beginResult,
    BarriEww::NativePresentationFrameMetricsVersion1* priorMetrics) noexcept;

/**
 * @note ThreadSafety: Not thread-safe; call on the owning presentation/render thread.
 * @brief Submits the open frame's prerecorded command buffer and presents it.
 * @param std::uint64_t runtimeAddress Native-owned runtime address
 * @param std::uint64_t commandBufferHandle Prerecorded primary command buffer, or 0 for none
 * @param BarriEww::NativePresentationSubmitFrameResultVersion1* submitResult Writable result
 * @return BarriEww::NativePresentationRuntimeOperationResult Stable operation result
 * @warning MemoryOwnership: Java owns submitResult and the borrowed command buffer.
 */
extern "C" BARRIEWW_PRESENTATION_FFM_EXPORT
BarriEww::NativePresentationRuntimeOperationResult
barriEwwSubmitPresentationFrameVersion1(
    std::uint64_t runtimeAddress, std::uint64_t commandBufferHandle,
    BarriEww::NativePresentationSubmitFrameResultVersion1* submitResult) noexcept;

/**
 * @note ThreadSafety: Not thread-safe; call on the owning presentation/render thread.
 * @brief Non-critical call that clears, submits and presents an already-open frame.
 * @param std::uint64_t runtimeAddress Native-owned runtime address
 * @param float clearRed Clear color red channel in [0, 1]
 * @param float clearGreen Clear color green channel in [0, 1]
 * @param float clearBlue Clear color blue channel in [0, 1]
 * @param BarriEww::NativePresentationSubmitFrameResultVersion1* submitResult Writable result,
 *        cleared before work
 * @return BarriEww::NativePresentationRuntimeOperationResult Stable operation result
 * @warning MemoryOwnership: Java owns submitResult; Native writes it synchronously and does
 *          not retain its address.
 */
extern "C" BARRIEWW_PRESENTATION_FFM_EXPORT
BarriEww::NativePresentationRuntimeOperationResult
barriEwwSubmitAndPresentClearFrameVersion1(
    std::uint64_t runtimeAddress, float clearRed, float clearGreen, float clearBlue,
    BarriEww::NativePresentationSubmitFrameResultVersion1* submitResult) noexcept;

/**
 * @note ThreadSafety: Not thread-safe; call on the owning presentation/render thread.
 * @brief Reports the acquired swapchain image of the open frame so an external renderer can
 *        write it.
 * @param std::uint64_t runtimeAddress Native-owned runtime address
 * @param BarriEww::NativePresentationAcquiredImageVersion1* acquiredImage Writable result,
 *        cleared before work; all-zero when no frame is open
 * @return BarriEww::NativePresentationRuntimeOperationResult Stable operation result
 * @warning MemoryOwnership: The reported handle stays owned by the runtime.
 */
extern "C" BARRIEWW_PRESENTATION_FFM_EXPORT
BarriEww::NativePresentationRuntimeOperationResult
barriEwwAcquiredPresentationImageVersion1(
    std::uint64_t runtimeAddress,
    BarriEww::NativePresentationAcquiredImageVersion1* acquiredImage) noexcept;

/**
 * @note ThreadSafety: Not thread-safe; call on the owning presentation/render thread.
 * @brief Transitions the acquired image out of the caller-declared layout into the present
 *        layout, then submits that transition and presents. It closes a frame the caller
 *        rendered into the acquired image through another runtime.
 * @param std::uint64_t runtimeAddress Native-owned runtime address
 * @param std::uint32_t sourceLayoutValue VkImageLayout the external renderer left the image in
 * @param BarriEww::NativePresentationSubmitFrameResultVersion1* submitResult Writable result,
 *        cleared before work
 * @return BarriEww::NativePresentationRuntimeOperationResult Stable operation result
 * @warning MemoryOwnership: Java owns submitResult; Native writes it synchronously.
 */
extern "C" BARRIEWW_PRESENTATION_FFM_EXPORT
BarriEww::NativePresentationRuntimeOperationResult
barriEwwSubmitAndPresentRenderedFrameVersion1(
    std::uint64_t runtimeAddress, std::uint32_t sourceLayoutValue,
    BarriEww::NativePresentationSubmitFrameResultVersion1* submitResult) noexcept;

/**
 * @note ThreadSafety: Not thread-safe; call on the owning presentation/render thread.
 * @brief Begins a frame, clears the acquired swapchain image to the given color, submits and
 *        presents it (the baseline visible milestone). Returns both the begin identity/metrics
 *        and the submit status in one call.
 * @param std::uint64_t runtimeAddress Native-owned runtime address
 * @param std::uint32_t framebufferWidth Current framebuffer width; 0 means unavailable
 * @param std::uint32_t framebufferHeight Current framebuffer height; 0 means unavailable
 * @param float clearRed Clear color red channel in [0, 1]
 * @param float clearGreen Clear color green channel in [0, 1]
 * @param float clearBlue Clear color blue channel in [0, 1]
 * @param BarriEww::NativePresentationBeginFrameResultVersion1* beginResult Writable begin result
 * @param BarriEww::NativePresentationFrameMetricsVersion1* priorMetrics Writable prior metrics
 * @param BarriEww::NativePresentationSubmitFrameResultVersion1* submitResult Writable submit result
 * @return BarriEww::NativePresentationRuntimeOperationResult Stable operation result
 * @warning MemoryOwnership: Java owns every output record; Native writes them synchronously.
 */
extern "C" BARRIEWW_PRESENTATION_FFM_EXPORT
BarriEww::NativePresentationRuntimeOperationResult
barriEwwPresentClearFrameVersion1(
    std::uint64_t runtimeAddress, std::uint32_t framebufferWidth,
    std::uint32_t framebufferHeight, float clearRed, float clearGreen, float clearBlue,
    BarriEww::NativePresentationBeginFrameResultVersion1* beginResult,
    BarriEww::NativePresentationFrameMetricsVersion1* priorMetrics,
    BarriEww::NativePresentationSubmitFrameResultVersion1* submitResult) noexcept;
