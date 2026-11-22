#pragma once

#include "BarriEww/Rendering/Bindings/RenderingBindingsVocabulary.hpp"
#include "BarriEww/Rendering/Interoperability/PlanWindow.hpp"

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one BindingLayout32 record: identity, interface version, binding window and
 * push constant contract.
 */
struct BindingLayout {
    std::uint64_t m_layout_identifier = 0u;
    std::uint64_t m_interface_version = 0u;
    PlanWindow m_binding_window;
    std::uint32_t m_push_constant_byte_count = 0u;
    std::uint32_t m_push_constant_stage_mask = 0u;

    /**
     * @return bool Whether the identity and the push constant stage bits are coherent
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        constexpr std::uint32_t definedStageBits =
            Bindings::m_stage_vertex | Bindings::m_stage_fragment | Bindings::m_stage_compute;
        return m_layout_identifier != 0u && m_interface_version != 0u
            && (m_push_constant_stage_mask & ~definedStageBits) == 0u
            && (m_push_constant_byte_count != 0u || m_push_constant_stage_mask == 0u);
    }
};

} // namespace BarriEww::Rendering::Interoperability
