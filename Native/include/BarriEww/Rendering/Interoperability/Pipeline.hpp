#pragma once

#include "BarriEww/CommandStream/CommandStreamCompareOperation.hpp"
#include "BarriEww/CommandStream/CommandStreamCullMode.hpp"
#include "BarriEww/CommandStream/CommandStreamFrontFace.hpp"
#include "BarriEww/CommandStream/CommandStreamImageFormat.hpp"
#include "BarriEww/CommandStream/CommandStreamPrimitiveTopology.hpp"
#include "BarriEww/Rendering/Bindings/RenderingBindingsVocabulary.hpp"

#include <array>
#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one Pipeline160 record. Unused shader blob indices keep the protocol's
 * UINT32_MAX sentinel, and unused color slots stay zero.
 */
struct Pipeline {
    static constexpr std::uint32_t m_unused_shader_blob_index = 0xFFFFFFFFu;

    std::uint64_t m_pipeline_identifier = 0u;
    std::uint64_t m_shader_version = 0u;
    std::uint32_t m_layout_index = 0u;
    std::uint32_t m_kind = Bindings::m_pipeline_kind_graphics;
    std::uint32_t m_vertex_shader_blob_index = m_unused_shader_blob_index;
    std::uint32_t m_fragment_shader_blob_index = m_unused_shader_blob_index;
    std::uint32_t m_compute_shader_blob_index = m_unused_shader_blob_index;
    CommandStreamPrimitiveTopology m_topology = CommandStreamPrimitiveTopology::TriangleList;
    CommandStreamCullMode m_cull_mode = CommandStreamCullMode::None;
    CommandStreamFrontFace m_front_face = CommandStreamFrontFace::CounterClockwise;
    bool m_depth_test_enabled = false;
    bool m_depth_write_enabled = false;
    CommandStreamCompareOperation m_depth_compare = CommandStreamCompareOperation::Always;
    std::uint32_t m_sample_count = 1u;
    std::uint32_t m_color_attachment_count = 0u;
    std::uint32_t m_depth_format = 0u;
    std::uint32_t m_stencil_format = 0u;
    std::uint32_t m_dynamic_state_mask = 0u;
    std::array<std::uint32_t, 8> m_color_formats{0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u};
    std::array<std::uint32_t, 8> m_blend_modes{0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u};
    std::uint32_t m_vertex_interface = Bindings::m_vertex_interface_vertex_pulling;

    /**
     * @return bool Whether the kind, blob sentinels and attachment tables are coherent
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        if (m_pipeline_identifier == 0u || m_shader_version == 0u
            || m_color_attachment_count > 8u) {
            return false;
        }
        if (m_sample_count != 1u && m_sample_count != 2u && m_sample_count != 4u
            && m_sample_count != 8u) {
            return false;
        }
        if ((m_dynamic_state_mask & ~(Bindings::m_dynamic_state_viewport
                | Bindings::m_dynamic_state_scissor)) != 0u) {
            return false;
        }
        if (m_vertex_interface != Bindings::m_vertex_interface_vertex_pulling) {
            return false;
        }
        const std::uint32_t definedStageBits =
            Bindings::m_stage_vertex | Bindings::m_stage_fragment | Bindings::m_stage_compute;
        if (m_kind == Bindings::m_pipeline_kind_graphics) {
            if (m_vertex_shader_blob_index == m_unused_shader_blob_index
                || m_compute_shader_blob_index != m_unused_shader_blob_index) {
                return false;
            }
        } else if (m_kind == Bindings::m_pipeline_kind_compute) {
            if (m_compute_shader_blob_index == m_unused_shader_blob_index
                || m_vertex_shader_blob_index != m_unused_shader_blob_index
                || m_fragment_shader_blob_index != m_unused_shader_blob_index) {
                return false;
            }
        } else {
            return false;
        }
        for (std::uint32_t slotIndex = 0u; slotIndex < 8u; ++slotIndex) {
            if (slotIndex < m_color_attachment_count) {
                if (!isAssignedCommandStreamImageFormat(m_color_formats[slotIndex])) {
                    return false;
                }
                if (!Bindings::pipelineBlendPresetFromProtocolCode(m_blend_modes[slotIndex])
                         .has_value()) {
                    return false;
                }
            } else if (m_color_formats[slotIndex] != 0u || m_blend_modes[slotIndex] != 0u) {
                return false;
            }
        }
        (void)definedStageBits;
        return true;
    }
};

} // namespace BarriEww::Rendering::Interoperability
