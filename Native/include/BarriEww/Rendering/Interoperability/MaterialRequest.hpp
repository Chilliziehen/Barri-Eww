#pragma once

#include "BarriEww/Rendering/Foundation/ResourceHandle.hpp"
#include "BarriEww/Rendering/Foundation/ResourceRange.hpp"
#include "BarriEww/Rendering/Interoperability/PlanWindow.hpp"

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one MaterialRequest128 record: selection identity, parameter block, versions
 * and the indices into the texture, layout and pipeline tables of the same request.
 */
struct MaterialRequest {
    std::uint64_t m_selection_identifier = 0u;
    Foundation::ResourceHandle m_parameter_handle;
    Foundation::ResourceRange m_parameter_range;
    std::uint64_t m_shader_version = 0u;
    std::uint64_t m_interface_version = 0u;
    PlanWindow m_texture_window;
    std::uint32_t m_binding_layout_index = 0u;
    std::uint32_t m_pipeline_index = 0u;

    /**
     * @return bool Whether the identity, versions and parameter block are coherent
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        return m_selection_identifier != 0u && m_shader_version != 0u
            && m_interface_version != 0u && m_parameter_handle.isValid()
            && m_parameter_range.isValid()
            && m_parameter_range.m_kind == Foundation::ResourceRangeKind::BUFFER_BYTES;
    }
};

} // namespace BarriEww::Rendering::Interoperability
