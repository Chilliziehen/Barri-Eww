#pragma once

#include <cstdint>

namespace BarriEww::Rendering::Foundation {

/**
 * @note ThreadSafety: Immutable value; valid while the device generation lives.
 * Enabled capabilities of one neutral format on the current logical device.
 */
struct FormatCapabilities {
    std::int32_t m_format_code = 0;
    std::uint64_t m_supported_usage_bits = 0u;
    std::uint32_t m_supported_sample_count_bits = 0u;
    bool m_is_filterable = false;
    bool m_is_comparison_sampled = false;

    /**
     * @param std::uint64_t requiredUsageBits Usage bits the caller needs
     * @param std::uint32_t sampleCount One required sample count bit
     * @return bool Whether every requested usage and that single sample bit are enabled
     */
    [[nodiscard]] constexpr bool supports(std::uint64_t requiredUsageBits,
                                          std::uint32_t sampleCount) const noexcept {
        if ((m_supported_usage_bits & requiredUsageBits) != requiredUsageBits) {
            return false;
        }
        const std::uint32_t singleSampleCountBit = sampleCount & (~sampleCount + 1u);
        if (singleSampleCountBit == 0u || (sampleCount & (sampleCount - 1u)) != 0u) {
            return false;
        }
        return (m_supported_sample_count_bits & singleSampleCountBit) != 0u;
    }
};

} // namespace BarriEww::Rendering::Foundation
