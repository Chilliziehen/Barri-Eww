#pragma once

#include "BarriEww/Rendering/Foundation/RenderingLimits.hpp"

#include <cstdint>
#include <span>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Borrowed value; the caller keeps the registry alive for the call.
 * Read-only context a decoder needs to resolve tokens and enforce budgets. It never owns an
 * object and never outlives the downcall.
 */
class RuntimeValidationContext {
public:
    RuntimeValidationContext(std::uint64_t runtimeToken, std::uint64_t deviceGeneration,
                             const Foundation::RenderingLimits& limits) noexcept
        : m_runtime_token(runtimeToken), m_device_generation(deviceGeneration), m_limits(limits) {
    }

    [[nodiscard]] std::uint64_t getRuntimeToken() const noexcept { return m_runtime_token; }
    [[nodiscard]] std::uint64_t getDeviceGeneration() const noexcept {
        return m_device_generation;
    }
    [[nodiscard]] const Foundation::RenderingLimits& getLimits() const noexcept {
        return m_limits;
    }
    [[nodiscard]] std::uint64_t getMaximumInputBytes() const noexcept {
        return m_limits.m_maximum_upload_byte_count;
    }

private:
    std::uint64_t m_runtime_token;
    std::uint64_t m_device_generation;
    const Foundation::RenderingLimits& m_limits;
};

} // namespace BarriEww::Rendering::Interoperability
