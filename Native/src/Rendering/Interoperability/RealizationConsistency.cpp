#include "BarriEww/Rendering/Interoperability/RealizationConsistency.hpp"

#include <cstddef>
#include <optional>

namespace BarriEww::Rendering::Interoperability {
namespace {

const ResourceRequestDescription* findRequest(const RenderingResourceSections& resources,
                                              const Foundation::ResourceHandle& handle) noexcept {
    for (const ResourceRequestDescription& request : resources.m_requests) {
        if (request.m_resource_handle == handle) {
            return &request;
        }
    }
    return nullptr;
}

bool rangeFitsDescription(const ResourceRequestDescription& request,
                          const RenderingResourceSections& resources,
                          const Foundation::ResourceRange& range) noexcept {
    const bool isImage =
        request.m_resource_handle.m_resource_kind == Foundation::ResourceKind::IMAGE;
    if (isImage != (range.m_kind == Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES)) {
        return false;
    }
    const std::size_t descriptionIndex = static_cast<std::size_t>(request.m_description_index);
    if (isImage) {
        const ImageDescription& description = resources.m_image_descriptions[descriptionIndex];
        return range.m_base_mipmap_level + range.m_mipmap_level_count
                <= description.m_mipmap_level_count
            && range.m_base_array_layer + range.m_array_layer_count
                <= description.m_layer_count;
    }
    const BufferDescription& description = resources.m_buffer_descriptions[descriptionIndex];
    return range.m_byte_length <= description.m_byte_size
        && range.m_byte_offset <= description.m_byte_size - range.m_byte_length;
}

std::optional<std::string_view> checkHandleRange(
    const RenderingResourceSections& resources, const Foundation::ResourceHandle& handle,
    const Foundation::ResourceRange& range) noexcept {
    const ResourceRequestDescription* request = findRequest(resources, handle);
    if (request == nullptr) {
        return "a plan record names a resource that was never requested";
    }
    if (!rangeFitsDescription(*request, resources, range)) {
        return "a plan range leaves its resource description";
    }
    return std::nullopt;
}

} // namespace

std::optional<std::string_view> validateRealizationConsistency(
    const RenderingPlanSections& plan, const RenderingResourceSections& resources,
    const RenderingMaterialSections& materials) noexcept {
    for (const PlannedResourceUse& use : plan.m_planned_resource_uses) {
        const auto rangeFailure =
            checkHandleRange(resources, use.m_resource_handle, use.m_resource_range);
        if (rangeFailure.has_value()) {
            return rangeFailure;
        }
    }
    for (const PassAttachmentDescription& attachment : plan.m_pass_attachments) {
        const ResourceRequestDescription* request =
            findRequest(resources, attachment.m_resource_handle);
        if (request == nullptr) {
            return "an attachment names a resource that was never requested";
        }
        if (request->m_resource_handle.m_resource_kind != Foundation::ResourceKind::IMAGE) {
            return "an attachment names a non-image resource";
        }
        if (!rangeFitsDescription(*request, resources, attachment.m_resource_range)) {
            return "an attachment range leaves its resource description";
        }
    }
    for (const SynchronizationRequirement& requirement :
         plan.m_synchronization_requirements) {
        const auto rangeFailure = checkHandleRange(resources, requirement.m_resource_handle,
                                                   requirement.m_resource_range);
        if (rangeFailure.has_value()) {
            return rangeFailure;
        }
    }
    for (const GraphOutputDeclaration& output : plan.m_graph_outputs) {
        const auto rangeFailure =
            checkHandleRange(resources, output.m_resource_handle, output.m_resource_range);
        if (rangeFailure.has_value()) {
            return rangeFailure;
        }
    }
    for (const ResourceLifetime& lifetime : plan.m_resource_lifetimes) {
        if (findRequest(resources, lifetime.m_resource_handle) == nullptr) {
            return "a lifetime names a resource that was never requested";
        }
    }
    for (const ResourceUpload& upload : resources.m_uploads) {
        const ResourceRequestDescription* request = findRequest(resources, upload.m_target_handle);
        if (request == nullptr) {
            return "an upload names a resource that was never requested";
        }
        if (!rangeFitsDescription(*request, resources, upload.m_target_range)) {
            return "an upload range leaves its resource description";
        }
    }
    for (const MaterialRequest& material : materials.m_material_requests) {
        const ResourceRequestDescription* parameterRequest =
            findRequest(resources, material.m_parameter_handle);
        if (parameterRequest == nullptr) {
            return "a material parameter names a resource that was never requested";
        }
        if (!rangeFitsDescription(*parameterRequest, resources,
                                  material.m_parameter_range)) {
            return "a material parameter range leaves its resource description";
        }
    }
    for (const MaterialRequest& material : materials.m_material_requests) {
        const std::uint32_t firstTexture = material.m_texture_window.m_first_index;
        const std::uint32_t textureCount = material.m_texture_window.m_item_count;
        for (std::uint32_t textureOffset = 0u; textureOffset < textureCount;
             ++textureOffset) {
            const MaterialTexture& texture =
                materials.m_material_textures[firstTexture + textureOffset];
            if (findRequest(resources, texture.m_texture_handle) == nullptr) {
                return "a material texture names a resource that was never requested";
            }
        }
    }
    return std::nullopt;
}

} // namespace BarriEww::Rendering::Interoperability
