#pragma once

#include "BarriEww/Rendering/Interoperability/RenderingResponseEncoder.hpp"
#include "BarriEww/Rendering/Interoperability/RuntimeCreate.hpp"

#include <cstdint>
#include <expected>
#include <string_view>
#include <vector>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Device facts the host managed to verify for the handles carried by a create request.
 */
struct DeviceCapabilityFacts {
    DeviceCapabilitiesDescription m_device;
    std::vector<FormatCapabilitiesDescription> m_formats;
};

/**
 * @note ThreadSafety: One instance is installed once; query runs on the creating thread.
 * Backend seam of capability verification. The production provider builds the Vulkan context from
 * the borrowed create handles, reads the physical-device limits and features and reports only what
 * it could verify; tests install a fake provider because fixture handles are not real devices.
 */
class DeviceCapabilityProvider {
public:
    virtual ~DeviceCapabilityProvider() = default;

    /**
     * @param RuntimeCreate& create Borrowed bootstrap of the runtime being created
     * @return std::expected<DeviceCapabilityFacts, std::string_view> Verified facts, or a stable
     *         reason that prevents the runtime from being published
     */
    [[nodiscard]] virtual std::expected<DeviceCapabilityFacts, std::string_view> query(
        const RuntimeCreate& create) = 0;
};

} // namespace BarriEww::Rendering::Interoperability
