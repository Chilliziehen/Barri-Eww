#pragma once

#include "BarriEww/Rendering/Foundation/ResourceHandle.hpp"
#include "BarriEww/Rendering/Foundation/ResourceRange.hpp"
#include "BarriEww/Rendering/Graph/RenderingVocabulary.hpp"
#include "BarriEww/Rendering/Resources/ResourceUsage.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingProtocol.hpp"

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one GraphOutput96 record. The name stays in the DATA_BYTES section and is
 * addressed by a blob-relative offset and a byte count.
 */
struct GraphOutputDeclaration {
    Foundation::ResourceHandle m_resource_handle;
    Foundation::ResourceRange m_resource_range;
    std::uint64_t m_output_name_offset = 0u;
    std::uint32_t m_output_name_byte_count = 0u;
    Graph::GraphOutputKind m_output_kind = Graph::GraphOutputKind::PRESENTATION;
    std::uint32_t m_required_final_usage = 0u;

    /**
     * @return bool Whether the record names a bounded output with exactly one final usage bit
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        if (!m_resource_handle.isValid() || !m_resource_range.isValid()
            || m_output_name_byte_count == 0u
            || m_output_name_byte_count > RenderingProtocol::m_output_name_maximum_byte_count) {
            return false;
        }
        const bool hasSingleUsageBit = m_required_final_usage != 0u
            && (m_required_final_usage & (m_required_final_usage - 1u)) == 0u;
        return hasSingleUsageBit
            && Resources::isKnownUsageMask(m_required_final_usage);
    }
};

} // namespace BarriEww::Rendering::Interoperability
