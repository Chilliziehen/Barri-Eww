#pragma once

#include "BarriEww/Rendering/Foundation/RenderingLimits.hpp"
#include "BarriEww/Rendering/Interoperability/NativeObjectRegistry.hpp"
#include "BarriEww/Rendering/Interoperability/RuntimeCreate.hpp"
#include "BarriEww/Rendering/Interoperability/RuntimeLimits.hpp"
#include "BarriEww/Rendering/Interoperability/RuntimeState.hpp"

#include <atomic>
#include <cstddef>
#include <cstdint>
#include <expected>
#include <memory>
#include <mutex>
#include <string_view>
#include <thread>

namespace BarriEww::Rendering::Interoperability {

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
     * @note ThreadSafety: Process-wide flag; irreversible.
     * Refuses every further runtime creation, so a library can be unloaded safely once live
     * runtimes were drained and destroyed.
     */
    static void beginLibraryShutdown();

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
    RenderingRuntime(const RuntimeCreate& create, const RuntimeLimits& limits);

    mutable std::mutex m_state_mutex;
    RuntimeState m_state = RuntimeState::OPEN;
    std::thread::id m_owner_thread;
    RuntimeCreate m_create;
    RuntimeLimits m_limits;
    std::uint64_t m_runtime_token = 0u;
};

} // namespace BarriEww::Rendering::Interoperability
