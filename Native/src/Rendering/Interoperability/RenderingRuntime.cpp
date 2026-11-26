#include "BarriEww/Rendering/Interoperability/RenderingRuntime.hpp"

#include <stdexcept>

namespace BarriEww::Rendering::Interoperability {

namespace {

std::atomic<bool>& libraryShutdownFlag() {
    static std::atomic<bool> isShuttingDown{false};
    return isShuttingDown;
}

std::unique_ptr<DeviceCapabilityProvider>& capabilityProviderSlot() {
    static std::unique_ptr<DeviceCapabilityProvider> provider;
    return provider;
}

struct BackendAttachmentSlot {
    RuntimeBackendAttachment m_attachment = nullptr;
    void* m_context = nullptr;
};

BackendAttachmentSlot& backendAttachmentSlot() {
    static BackendAttachmentSlot slot;
    return slot;
}

} // namespace

NativeObjectRegistry<RenderingRuntime>& RenderingRuntime::getRuntimeRegistry() {
    static NativeObjectRegistry<RenderingRuntime> registry(m_registry_capacity);
    return registry;
}

NativeObjectRegistry<FrameResourceTable>& RenderingRuntime::getTableRegistry() {
    static NativeObjectRegistry<FrameResourceTable> registry(m_registry_capacity * 4u);
    return registry;
}

void RenderingRuntime::attachResourceManager(
    std::unique_ptr<VulkanResourceManager> resourceManager) {
    m_resource_manager = std::move(resourceManager);
}

NativeObjectRegistry<ExecutionTicket>& RenderingRuntime::getTicketRegistry() {
    static NativeObjectRegistry<ExecutionTicket> registry(m_registry_capacity * 4u);
    return registry;
}

VulkanResourceManager* RenderingRuntime::getResourceManager() const noexcept {
    return m_resource_manager.get();
}

void RenderingRuntime::attachUploadExecutor(std::unique_ptr<UploadExecutor> uploadExecutor) {
    m_upload_executor = std::move(uploadExecutor);
}

UploadExecutor* RenderingRuntime::getUploadExecutor() const noexcept {
    return m_upload_executor.get();
}

void RenderingRuntime::attachExecutionBackendFactory(
    std::unique_ptr<ExecutionBackendFactory> factory) {
    m_execution_backend_factory = std::move(factory);
}

void RenderingRuntime::retainDeviceOwner(std::unique_ptr<RuntimeDeviceOwner> deviceOwner) {
    m_device_owner = std::move(deviceOwner);
}

RuntimeDeviceOwner* RenderingRuntime::getDeviceOwner() const noexcept {
    return m_device_owner.get();
}

void RenderingRuntime::attachFrameOutputReader(
    std::unique_ptr<FrameOutputReader> frameOutputReader) {
    m_frame_output_reader = std::move(frameOutputReader);
}

FrameOutputReader* RenderingRuntime::getFrameOutputReader() const noexcept {
    return m_frame_output_reader.get();
}

ExecutionBackendFactory* RenderingRuntime::getExecutionBackendFactory() const noexcept {
    return m_execution_backend_factory.get();
}

std::size_t RenderingRuntime::getLiveRuntimeCount() {
    return getRuntimeRegistry().size();
}

void RenderingRuntime::beginLibraryShutdown() {
    libraryShutdownFlag().store(true);
}

bool RenderingRuntime::isLibraryShuttingDown() noexcept {
    return libraryShutdownFlag().load();
}

RenderingRuntime::RenderingRuntime(const RuntimeCreate& create, const RuntimeLimits& limits,
                                   std::optional<DeviceCapabilityFacts> capabilities)
    : m_owner_thread(std::this_thread::get_id()),
      m_create(create),
      m_limits(limits),
      m_capabilities(std::move(capabilities)) {
}

void RenderingRuntime::installCapabilityProvider(
    std::unique_ptr<DeviceCapabilityProvider> provider) {
    capabilityProviderSlot() = std::move(provider);
}

DeviceCapabilityProvider* RenderingRuntime::getCapabilityProvider() noexcept {
    return capabilityProviderSlot().get();
}

void RenderingRuntime::installBackendAttachment(RuntimeBackendAttachment attachment,
                                                void* context) noexcept {
    backendAttachmentSlot().m_attachment = attachment;
    backendAttachmentSlot().m_context = attachment == nullptr ? nullptr : context;
}

RuntimeBackendAttachment RenderingRuntime::getBackendAttachment() noexcept {
    return backendAttachmentSlot().m_attachment;
}

void* RenderingRuntime::getBackendAttachmentContext() noexcept {
    return backendAttachmentSlot().m_context;
}

std::expected<std::shared_ptr<RenderingRuntime>, std::string_view> RenderingRuntime::create(
    const RuntimeCreate& create, const RuntimeLimits& limits) {
    if (isLibraryShuttingDown()) {
        return std::unexpected("library shutdown already started");
    }
    if (!create.isValid()) {
        return std::unexpected("runtime bootstrap is outside its domain");
    }
    if (!limits.isValid()) {
        return std::unexpected("runtime limits must all be positive");
    }
    if (limits.m_foundation_limits[1] != create.m_maximum_resource_count
        || limits.m_foundation_limits[4] != create.m_maximum_tasks_per_execution
        || limits.m_foundation_limits[7] != create.m_maximum_frames_in_flight) {
        return std::unexpected("task, resource and in-flight budgets must be identical");
    }
    std::optional<DeviceCapabilityFacts> capabilities;
    if (getCapabilityProvider() != nullptr) {
        auto queriedCapabilities = getCapabilityProvider()->query(create);
        if (!queriedCapabilities.has_value()) {
            return std::unexpected(queriedCapabilities.error());
        }
        capabilities = std::move(queriedCapabilities.value());
    }
    auto runtime =
        std::shared_ptr<RenderingRuntime>(new RenderingRuntime(create, limits,
                                                              std::move(capabilities)));
    const auto inserted = getRuntimeRegistry().insert(runtime, m_library_owner_token);
    if (!inserted.has_value()) {
        return std::unexpected(inserted.error());
    }
    runtime->m_runtime_token = inserted.value();
    const RuntimeBackendAttachment attachment = getBackendAttachment();
    if (attachment != nullptr && !attachment(*runtime, getBackendAttachmentContext())) {
        /* A host that cannot complete its device chain must not leave a half-wired runtime
           published; close the owner reference before reporting the failure. */
        runtime->close();
        return std::unexpected("runtime backend attachment rejected the runtime");
    }
    return runtime;
}

std::uint64_t RenderingRuntime::getRuntimeToken() const noexcept {
    return m_runtime_token;
}

std::uint64_t RenderingRuntime::getDeviceGeneration() const noexcept {
    return m_create.m_device_generation;
}

RuntimeState RenderingRuntime::getState() const {
    const std::lock_guard<std::mutex> stateLock(m_state_mutex);
    return m_state;
}

bool RenderingRuntime::isOwnerThread() const {
    return std::this_thread::get_id() == m_owner_thread;
}

const RuntimeCreate& RenderingRuntime::getCreate() const noexcept {
    return m_create;
}

const RuntimeLimits& RenderingRuntime::getLimits() const noexcept {
    return m_limits;
}

bool RenderingRuntime::hasDeviceCapabilities() const noexcept {
    return m_capabilities.has_value();
}

const DeviceCapabilityFacts& RenderingRuntime::getDeviceCapabilities() const {
    if (!m_capabilities.has_value()) {
        throw std::logic_error("runtime has no verified device capabilities");
    }
    return m_capabilities.value();
}

void RenderingRuntime::retainDeviceCapabilities(DeviceCapabilityFacts capabilities) {
    if (m_capabilities.has_value()) {
        throw std::logic_error("runtime already retained device capabilities");
    }
    m_capabilities = std::move(capabilities);
}

bool RenderingRuntime::beginDrain() {
    const std::lock_guard<std::mutex> stateLock(m_state_mutex);
    if (m_state != RuntimeState::OPEN) {
        return false;
    }
    m_state = RuntimeState::DRAINING;
    return true;
}

std::expected<bool, std::string_view> RenderingRuntime::drain(
    std::uint64_t timeoutNanoseconds) {
    if (!isOwnerThread()) {
        return std::unexpected("drain requires the creating thread");
    }
    if (timeoutNanoseconds == 0u) {
        return std::unexpected("drain needs a positive timeout budget");
    }
    const std::lock_guard<std::mutex> stateLock(m_state_mutex);
    if (m_state == RuntimeState::CLOSED) {
        return std::unexpected("runtime is already closed");
    }
    if (m_state == RuntimeState::DEVICE_LOST) {
        return true;
    }
    m_state = RuntimeState::DRAINING;
    // No CPU worker or GPU submission exists yet, so nothing can outlive this call.
    return true;
}

bool RenderingRuntime::close() {
    if (!isOwnerThread()) {
        return false;
    }
    {
        const std::lock_guard<std::mutex> stateLock(m_state_mutex);
        if (m_state == RuntimeState::CLOSED) {
            return false;
        }
        m_state = RuntimeState::CLOSED;
    }
    if (m_resource_manager != nullptr) {
        /* The runtime owns the manager, so it is the place that knows when the device chain is
           still alive: persistent backings must be destroyed here, not in the manager's destructor. */
        m_resource_manager->releasePersistentBackings();
    }
    return getRuntimeRegistry().releaseOwner(m_runtime_token, m_library_owner_token);
}

void RenderingRuntime::markDeviceLost() {
    const std::lock_guard<std::mutex> stateLock(m_state_mutex);
    if (m_state != RuntimeState::CLOSED) {
        m_state = RuntimeState::DEVICE_LOST;
    }
}

} // namespace BarriEww::Rendering::Interoperability
