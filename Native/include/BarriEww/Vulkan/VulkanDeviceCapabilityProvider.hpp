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
     * @note ThreadSafety: Stateless query on the owner thread.
     * Queries verified facts from a physical device directly, which is what a host can offer once
     * it attached a real device: a create request may still carry placeholder bootstrap handles.
     * Physical-device limits and features need no instance dispatch.
     *
     * @param VkPhysicalDevice physicalDevice Borrowed real physical device
     * @param std::uint64_t deviceGeneration Generation the facts describe
     * @return std::expected<DeviceCapabilityFacts, std::string_view> Verified facts, or a stable
     *         reason they could not be read
     */
    [[nodiscard]] static std::expected<Rendering::Interoperability::DeviceCapabilityFacts,
                                       std::string_view>
    queryPhysicalDevice(VkPhysicalDevice physicalDevice, std::uint64_t deviceGeneration);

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
