#pragma once

#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"

#include <cstddef>
#include <expected>
#include <string_view>
#include <vector>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable after construction; safe to share across threads.
 * Validated realize request whose payload bytes are owned by the Native side. Every span points
 * into one of the owned byte vectors, so the Java input arena may be closed immediately after the
 * downcall returns.
 */
struct OwnedFrameRealizationInput {
    RenderingPlanSections m_plan;
    RenderingResourceSections m_resources;
    RenderingMaterialSections m_materials;
    std::vector<std::byte> m_plan_data_bytes;
    std::vector<std::byte> m_resource_data_bytes;
    std::vector<std::byte> m_material_data_bytes;

    /**
     * @param RenderingRequestView request Decoded request envelope
     * @return std::expected<OwnedFrameRealizationInput, std::string_view> Deep-copied input, or the
     *         first stable reason the sections are invalid
     */
    [[nodiscard]] static std::expected<OwnedFrameRealizationInput, std::string_view> copyFrom(
        const RenderingRequestView& request) {
        const auto plan = RenderingRequestDecoder::decodeRenderingPlan(request);
        if (!plan.has_value()) {
            return std::unexpected(plan.error());
        }
        const auto resources = RenderingRequestDecoder::decodeResourceSections(request);
        if (!resources.has_value()) {
            return std::unexpected(resources.error());
        }
        const auto materials = RenderingRequestDecoder::decodeMaterialSections(request);
        if (!materials.has_value()) {
            return std::unexpected(materials.error());
        }
        OwnedFrameRealizationInput ownedInput;
        ownedInput.m_plan = plan.value();
        ownedInput.m_resources = resources.value();
        ownedInput.m_materials = materials.value();
        ownedInput.m_plan_data_bytes.assign(ownedInput.m_plan.m_data_bytes.begin(),
                                            ownedInput.m_plan.m_data_bytes.end());
        ownedInput.m_resource_data_bytes.assign(ownedInput.m_resources.m_data_bytes.begin(),
                                                ownedInput.m_resources.m_data_bytes.end());
        ownedInput.m_material_data_bytes.assign(ownedInput.m_materials.m_data_bytes.begin(),
                                                ownedInput.m_materials.m_data_bytes.end());
        ownedInput.m_plan.m_data_bytes =
            std::span<const std::byte>(ownedInput.m_plan_data_bytes.data(),
                                       ownedInput.m_plan_data_bytes.size());
        ownedInput.m_resources.m_data_bytes =
            std::span<const std::byte>(ownedInput.m_resource_data_bytes.data(),
                                       ownedInput.m_resource_data_bytes.size());
        ownedInput.m_materials.m_data_bytes =
            std::span<const std::byte>(ownedInput.m_material_data_bytes.data(),
                                       ownedInput.m_material_data_bytes.size());
        return ownedInput;
    }
};

} // namespace BarriEww::Rendering::Interoperability
