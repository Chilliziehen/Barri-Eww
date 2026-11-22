#pragma once

#include "BarriEww/CommandStream/CommandStreamCompareOperation.hpp"
#include "BarriEww/Rendering/Bindings/RenderingBindingsVocabulary.hpp"

#include <array>
#include <cmath>
#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one Sampler64 record with filters, address modes and level bounds.
 */
struct Sampler {
    Bindings::SamplerFilter m_min_filter = Bindings::SamplerFilter::NEAREST;
    Bindings::SamplerFilter m_mag_filter = Bindings::SamplerFilter::NEAREST;
    Bindings::SamplerFilter m_mipmap_mode = Bindings::SamplerFilter::NEAREST;
    Bindings::SamplerAddressMode m_address_u = Bindings::SamplerAddressMode::REPEAT;
    Bindings::SamplerAddressMode m_address_v = Bindings::SamplerAddressMode::REPEAT;
    Bindings::SamplerAddressMode m_address_w = Bindings::SamplerAddressMode::REPEAT;
    bool m_comparison_enabled = false;
    CommandStreamCompareOperation m_comparison_operation = CommandStreamCompareOperation::Never;
    float m_minimum_level = 0.0f;
    float m_maximum_level = 0.0f;
    float m_level_bias = 0.0f;
    float m_maximum_anisotropy = 1.0f;
    bool m_anisotropy_enabled = false;
    Bindings::SamplerBorderColor m_border_color = Bindings::SamplerBorderColor::TRANSPARENT_BLACK;

    /**
     * @return bool Whether the level bounds are finite, ordered and non-negative
     */
    [[nodiscard]] bool isValid() const noexcept {
        return std::isfinite(m_minimum_level) && std::isfinite(m_maximum_level)
            && std::isfinite(m_level_bias) && std::isfinite(m_maximum_anisotropy)
            && m_minimum_level <= m_maximum_level && m_maximum_anisotropy >= 1.0f;
    }
};

} // namespace BarriEww::Rendering::Interoperability
