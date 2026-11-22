#pragma once

#include "BarriEww/Rendering/Foundation/ResourceHandle.hpp"
#include "BarriEww/Rendering/Foundation/ResourceRange.hpp"
#include "BarriEww/Rendering/Bindings/RenderingBindingsVocabulary.hpp"

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one MaterialTexture96 record: one texture channel of a material request.
 */
struct MaterialTexture {
    std::uint64_t m_channel_identifier = 0u;
    Foundation::ResourceHandle m_texture_handle;
    Foundation::ResourceRange m_texture_range;
    std::uint32_t m_sampler_index = 0u;
    std::uint32_t m_layout_binding_number = 0u;
    std::uint32_t m_view_kind = 0u;
    std::uint32_t m_element_index = 0u;

    /**
     * @return bool Whether the channel names an image subresource with a known view kind
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        if (m_channel_identifier == 0u || !m_texture_handle.isValid()) {
            return false;
        }
        if (m_view_kind == Bindings::m_view_kind_buffer) {
            return m_texture_handle.m_resource_kind == Foundation::ResourceKind::BUFFER
                && m_texture_range.isBufferRange();
        }
        return m_view_kind >= 2u && m_view_kind <= 7u
            && m_texture_handle.m_resource_kind == Foundation::ResourceKind::IMAGE
            && m_texture_range.isImageRange();
    }
};

} // namespace BarriEww::Rendering::Interoperability
