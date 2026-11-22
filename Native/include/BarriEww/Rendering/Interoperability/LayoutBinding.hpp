#pragma once

#include "BarriEww/Rendering/Bindings/RenderingBindingsVocabulary.hpp"

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one LayoutBinding32 record: set, binding, descriptor kind and stage mask.
 */
struct LayoutBinding {
    std::uint32_t m_set_number = 0u;
    std::uint32_t m_binding_number = 0u;
    Bindings::DescriptorKind m_descriptor_kind = Bindings::DescriptorKind::SAMPLER;
    std::uint32_t m_descriptor_count = 0u;
    std::uint32_t m_stage_mask = 0u;
    Bindings::BindingFrequency m_frequency = Bindings::BindingFrequency::DEVICE;
    bool m_is_optional = false;

    /**
     * @return bool Whether the binding carries a positive array and defined stage bits
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        constexpr std::uint32_t definedStageBits =
            Bindings::m_stage_vertex | Bindings::m_stage_fragment | Bindings::m_stage_compute;
        return m_descriptor_count != 0u && m_stage_mask != 0u
            && (m_stage_mask & ~definedStageBits) == 0u;
    }
};

} // namespace BarriEww::Rendering::Interoperability
