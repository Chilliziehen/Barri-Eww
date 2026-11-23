#pragma once

#include "BarriEww/CommandStream/CommandStreamImageFormat.hpp"
#include "BarriEww/Rendering/Interoperability/DeviceCapabilityProvider.hpp"
#include "BarriEww/Vulkan/VulkanCapabilityMapping.hpp"

#include <cstdint>
#include <expected>
#include <string_view>
#include <vector>

namespace BarriEww {

/**
 * @note ThreadSafety: Stateless query; run it on the creating thread before the runtime exists.
 * Production capability provider. It builds a borrowed VulkanContext from the create request
 * handles, reads the physical-device limits and features, probes the neutral format catalog and
 * reports only what the device actually verified. The caller must install it only when the handles
 * handed to create are real device objects; fixture handles must use a fake provider instead.
 */
class VulkanDeviceCapabilityProvider final
    : public Rendering::Interoperability::DeviceCapabilityProvider {
public:
    [[nodiscard]] std::expected<Rendering::Interoperability::DeviceCapabilityFacts,
                                std::string_view>
    query(const Rendering::Interoperability::RuntimeCreate& create) override;

    /**
     * @param VkPhysicalDevice physicalDevice Borrowed physical device
     * @param CommandStreamImageFormat imageFormat Neutral format to probe
     * @param VkFormatFeatureFlags features Optimal-tiling features of that format
     * @param std::uint32_t supportedSampleCounts Sample counts already verified by the caller
     * @param bool isComparisonSampled Whether comparison sampling was verified
     * @return Rendering::Interoperability::FormatCapabilitiesDescription Neutral row
     */
    [[nodiscard]] static Rendering::Interoperability::FormatCapabilitiesDescription
    makeFormatCapabilities(CommandStreamImageFormat imageFormat, VkFormatFeatureFlags features,
                           std::uint32_t supportedSampleCounts, bool isComparisonSampled) noexcept;
};

} // namespace BarriEww
