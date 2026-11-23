#pragma once

#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"

#include <optional>
#include <string_view>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Pure function over immutable section records.
 * Checks that one realize request is internally consistent before any allocation happens: every
 * handle named by the plan, the materials, the uploads and the outputs must be requested, every
 * range must fit the resource description it names, and upload byte counts must match their target
 * ranges. The validator never allocates and never mutates its inputs.
 *
 * @param RenderingPlanSections plan Validated plan sections
 * @param RenderingResourceSections resources Validated resource sections
 * @param RenderingMaterialSections materials Validated material sections
 * @return std::optional<std::string_view> A stable reason, or nullopt when consistent
 */
[[nodiscard]] std::optional<std::string_view> validateRealizationConsistency(
    const RenderingPlanSections& plan, const RenderingResourceSections& resources,
    const RenderingMaterialSections& materials) noexcept;

} // namespace BarriEww::Rendering::Interoperability
