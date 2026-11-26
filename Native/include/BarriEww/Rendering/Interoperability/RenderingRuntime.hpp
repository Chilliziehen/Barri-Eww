#pragma once

#include "BarriEww/Rendering/Foundation/RenderingLimits.hpp"
#include "BarriEww/Rendering/Interoperability/DeviceCapabilityProvider.hpp"
#include "BarriEww/Rendering/Interoperability/ExecutionBackendFactory.hpp"
#include "BarriEww/Rendering/Interoperability/FrameOutputReader.hpp"
#include "BarriEww/Rendering/Interoperability/ExecutionTicket.hpp"
#include "BarriEww/Vulkan/UploadExecutor.hpp"
#include "BarriEww/Rendering/Interoperability/FrameResourceTable.hpp"
#include "BarriEww/Rendering/Interoperability/NativeObjectRegistry.hpp"
#include "BarriEww/Rendering/Interoperability/VulkanResourceManager.hpp"
#include "BarriEww/Rendering/Interoperability/RuntimeCreate.hpp"
#include "BarriEww/Rendering/Interoperability/RuntimeLimits.hpp"
#include "BarriEww/Rendering/Interoperability/RuntimeState.hpp"

#include <atomic>
#include <cstddef>
#include <cstdint>
#include <expected>
#include <memory>
#include <mutex>
#include <optional>
#include <string_view>
#include <thread>

namespace BarriEww::Rendering::Interoperability {

class RenderingRuntime;

/**
 * @note ThreadSafety: Released with the runtime on its owner thread.
 * Object the runtime owns for its whole life because the attached backends refer to it (a device
 * binding, for example). It is destroyed before the runtime releases its managers.
 */
class RuntimeDeviceOwner {
public:
    virtual ~RuntimeDeviceOwner() = default;

    /**
     * @note ThreadSafety: Owner thread, before the realize that uses the token.
     * Registers a host image so a BORROWED request can resolve to it. Backends that cannot import
     * report it instead of pretending the image is usable.
     *
     * @param std::uintptr_t imageHandle Borrowed host image handle
     * @param std::uint32_t aspectMask Image aspect the host will use
     * @param std::uint32_t initialLayout VkImageLayout the host left the image in
     * @return std::expected<std::uint64_t, std::string_view> Backing identity, or a stable reason
     */
    virtual std::expected<std::uint64_t, std::string_view> importExternalImage(
        std::uintptr_t imageHandle, std::uint32_t aspectMask, std::uint32_t initialLayout) {
        (void) imageHandle;
        (void) aspectMask;
        (void) initialLayout;
        return std::unexpected("this device backend does not import host images");
    }

    /**
     * @param std::uintptr_t bufferHandle Borrowed host buffer handle
     * @param std::uint64_t byteSize Its byte size
     * @return std::expected<std::uint64_t, std::string_view> Backing identity, or a stable reason
     */
    virtual std::expected<std::uint64_t, std::string_view> importExternalBuffer(
        std::uintptr_t bufferHandle, std::uint64_t byteSize) {
        (void) bufferHandle;
        (void) byteSize;
        return std::unexpected("this device backend does not import host buffers");
    }
};

/**
 * @note ThreadSafety: Runs on the creating thread inside RenderingRuntime::create.
 * Host hook that attaches the device backends (resource manager, upload executor, execution
 * backend factory) to a freshly published runtime. The host owns every object the backends refer
 * to and must keep them alive until this runtime is drained and destroyed; the hook is the only
 * place where a real device is wired in, so tests that install nothing keep the runtime
 * backend-free.
 *
 * @param RenderingRuntime& runtime Runtime to attach to
 * @param void* context Host context installed together with the hook
 * @return bool Whether the runtime accepted every attachment
 */
using RuntimeBackendAttachment = bool (*)(RenderingRuntime& runtime, void* context);

/**
 * @note ThreadSafety: Every public method locks the runtime mutex; the object is published through
 * the process registry and never destroyed while a token is live.
 * One rendering runtime: borrowed device bootstrap, fixed budgets and the lifecycle state machine.
 * Business managers are attached in later cards; until then operations that need them report
 * OPERATION_FAILED instead of pretending to have executed GPU work.
 */
class RenderingRuntime {
public:
    static constexpr std::uint64_t m_library_owner_token = 1u;
    static constexpr std::uint32_t m_registry_capacity = 64u;

    /**
     * @return NativeObjectRegistry<RenderingRuntime>& Process-level runtime registry
     */
    [[nodiscard]] static NativeObjectRegistry<RenderingRuntime>& getRuntimeRegistry();

    /**
     * @return std::size_t Number of runtime slots the registry still holds
     */
    [[nodiscard]] static std::size_t getLiveRuntimeCount();

    /**
     * @return NativeObjectRegistry<FrameResourceTable>& Frame tables published by this process
     */
    [[nodiscard]] static NativeObjectRegistry<FrameResourceTable>& getTableRegistry();

    /**
     * @return NativeObjectRegistry<ExecutionTicket>& Accepted executions of this process
     */
    [[nodiscard]] static NativeObjectRegistry<ExecutionTicket>& getTicketRegistry();

    /**
     * @note ThreadSafety: Owner thread only, before the first realize call.
     * Attaches the resource manager that realizes frame tables. Without one every realize request
     * reports OPERATION_FAILED instead of pretending to have allocated backings.
     *
     * @param std::unique_ptr<VulkanResourceManager> resourceManager Manager to adopt
     */
    void attachResourceManager(std::unique_ptr<VulkanResourceManager> resourceManager);

    /**
     * @return VulkanResourceManager* Attached manager, or null when the device backend is absent
     */
    [[nodiscard]] VulkanResourceManager* getResourceManager() const noexcept;

    /**
     * @note ThreadSafety: Owner thread only, before the first realize call.
     * Attaches the executor that performs the upload work of a realized frame. Without one, a
     * realize request that declares uploads reports OPERATION_FAILED instead of claiming the bytes
     * reached the GPU.
     *
     * @param std::unique_ptr<UploadExecutor> uploadExecutor Executor to adopt
     */
    void attachUploadExecutor(std::unique_ptr<UploadExecutor> uploadExecutor);

    /**
     * @note ThreadSafety: Owner thread only, before the first enqueue call.
     * Attaches the factory that builds the recording/submission backend of one execution. Without
     * one, enqueue reports OPERATION_FAILED instead of accepting work it cannot execute.
     *
     * @param std::unique_ptr<ExecutionBackendFactory> factory Factory to adopt
     */
    void attachExecutionBackendFactory(std::unique_ptr<ExecutionBackendFactory> factory);

    /**
     * @note ThreadSafety: Owner thread only, before the first poll that must return pixels.
     * Attaches the reader of named frame outputs. Without one, a readback request reports that
     * readback cannot run instead of returning zero bytes.
     *
     * @param std::unique_ptr<FrameOutputReader> frameOutputReader Reader to adopt
     */
    void attachFrameOutputReader(std::unique_ptr<FrameOutputReader> frameOutputReader);

    /**
     * @note ThreadSafety: Owner thread only, right after create and before the first realize.
     * Keeps the device chain alive for exactly as long as this runtime: the attached managers
     * borrow it, so it must outlive them and the host must not destroy it early.
     *
     * @param std::unique_ptr<RuntimeDeviceOwner> deviceOwner Owner to adopt
     */
    void retainDeviceOwner(std::unique_ptr<RuntimeDeviceOwner> deviceOwner);

    /**
     * @return RuntimeDeviceOwner* Attached device chain, or null when create had no device
     */
    [[nodiscard]] RuntimeDeviceOwner* getDeviceOwner() const noexcept;

    /**
     * @return FrameOutputReader* Attached reader, or null when readback cannot run
     */
    [[nodiscard]] FrameOutputReader* getFrameOutputReader() const noexcept;

    /**
     * @return ExecutionBackendFactory* Attached factory, or null when execution cannot run
     */
    [[nodiscard]] ExecutionBackendFactory* getExecutionBackendFactory() const noexcept;

    /**
     * @return UploadExecutor* Attached executor, or null when uploads cannot run
     */
    [[nodiscard]] UploadExecutor* getUploadExecutor() const noexcept;

    /**
     * @note ThreadSafety: Process-wide flag; irreversible.
     * Refuses every further runtime creation, so a library can be unloaded safely once live
     * runtimes were drained and destroyed.
     */
    static void beginLibraryShutdown();

    /**
     * @note ThreadSafety: Process-wide; install before creating runtimes.
     * Installs the backend provider that verifies device capabilities during create. A null
     * provider removes it and is used by tests to isolate cases.
     *
     * @param std::unique_ptr<DeviceCapabilityProvider> provider Provider to adopt
     */
    static void installCapabilityProvider(std::unique_ptr<DeviceCapabilityProvider> provider);

    /**
     * @return DeviceCapabilityProvider* Installed provider, or null when no device backend is
     *         attached
     */
    [[nodiscard]] static DeviceCapabilityProvider* getCapabilityProvider() noexcept;

    /**
     * @note ThreadSafety: Process-wide; install before creating runtimes.
     * Installs the hook that attaches device backends to every runtime created afterwards. A null
     * attachment is removed by installing nullptr and leaves runtimes backend-free, which is what
     * device-free tests rely on.
     *
     * @param RuntimeBackendAttachment attachment Hook to install, or null to remove it
     * @param void* context Host context handed back to the hook
     */
    static void installBackendAttachment(RuntimeBackendAttachment attachment,
                                         void* context) noexcept;

    /**
     * @return RuntimeBackendAttachment Installed hook, or null when none is installed
     */
    [[nodiscard]] static RuntimeBackendAttachment getBackendAttachment() noexcept;

    /**
     * @return void* Context installed together with the backend hook
     */
    [[nodiscard]] static void* getBackendAttachmentContext() noexcept;

    /**
     * @return bool Whether library shutdown was requested
     */
    [[nodiscard]] static bool isLibraryShuttingDown() noexcept;

    /**
     * @param RuntimeCreate create Borrowed device bootstrap of the runtime
     * @param RuntimeLimits limits Fixed budgets of the runtime
     * @return std::expected<std::shared_ptr<RenderingRuntime>, std::string_view> Published
     *         runtime, or a stable reason when the bootstrap or its budgets are invalid
     */
    [[nodiscard]] static std::expected<std::shared_ptr<RenderingRuntime>, std::string_view> create(
        const RuntimeCreate& create, const RuntimeLimits& limits);

    [[nodiscard]] std::uint64_t getRuntimeToken() const noexcept;
    [[nodiscard]] std::uint64_t getDeviceGeneration() const noexcept;
    [[nodiscard]] RuntimeState getState() const;
    [[nodiscard]] bool isOwnerThread() const;
    [[nodiscard]] const RuntimeCreate& getCreate() const noexcept;
    [[nodiscard]] const RuntimeLimits& getLimits() const noexcept;

    /**
     * @return bool Whether verified device capabilities were attached at creation
     */
    [[nodiscard]] bool hasDeviceCapabilities() const noexcept;

    /**
     * @return const DeviceCapabilityFacts& Verified capabilities captured at creation
     * @throws std::logic_error When no capabilities were attached
     */
    [[nodiscard]] const DeviceCapabilityFacts& getDeviceCapabilities() const;

    /**
     * @note ThreadSafety: Owner thread; call once, right after the device backend was attached.
     * Retains capabilities that only became verifiable once a real device was attached, so a create
     * that ran before the device was wired still publishes them to the host.
     *
     * @param DeviceCapabilityFacts capabilities Verified facts of that device
     * @throws std::logic_error When capabilities were already retained
     */
    void retainDeviceCapabilities(DeviceCapabilityFacts capabilities);

    /**
     * @return bool Whether the runtime entered the draining state from OPEN
     */
    bool beginDrain();

    /**
     * @param std::uint64_t timeoutNanoseconds Bounded wait budget
     * @return std::expected<bool, std::string_view> Whether the runtime is safe to destroy
     */
    [[nodiscard]] std::expected<bool, std::string_view> drain(
        std::uint64_t timeoutNanoseconds);

    /**
     * @return bool Whether this call consumed the single owner reference and closed the runtime
     */
    bool close();

    /**
     * @note ThreadSafety: Locks the runtime; a device-lost runtime can still be cleaned up.
     * Marks the runtime terminal for submission. The state never returns to OPEN.
     */
    void markDeviceLost();

private:
    RenderingRuntime(const RuntimeCreate& create, const RuntimeLimits& limits,
                     std::optional<DeviceCapabilityFacts> capabilities);

    mutable std::mutex m_state_mutex;
    RuntimeState m_state = RuntimeState::OPEN;
    std::thread::id m_owner_thread;
    RuntimeCreate m_create;
    RuntimeLimits m_limits;
    std::uint64_t m_runtime_token = 0u;
    std::unique_ptr<VulkanResourceManager> m_resource_manager;
    std::optional<DeviceCapabilityFacts> m_capabilities;
    std::unique_ptr<UploadExecutor> m_upload_executor;
    std::unique_ptr<ExecutionBackendFactory> m_execution_backend_factory;
    std::unique_ptr<FrameOutputReader> m_frame_output_reader;
    std::unique_ptr<RuntimeDeviceOwner> m_device_owner;
};

} // namespace BarriEww::Rendering::Interoperability
