#include "BarriEww/Vulkan/RenderingCommandDispatcher.hpp"

#include "BarriEww/CommandStream/CommandStreamImageLayout.hpp"
#include "BarriEww/Vulkan/VulkanFormatMapping.hpp"

#include <cstring>
#include <vector>

namespace BarriEww {
namespace {

constexpr std::uint32_t m_defined_stage_bits = 1u | 2u | 4u;
constexpr std::uint32_t m_depth_aspect_mask = 2u;
constexpr std::uint32_t m_stencil_aspect_mask = 4u;
constexpr std::uint32_t m_defined_depth_aspect_mask =
    m_depth_aspect_mask | m_stencil_aspect_mask;

std::uint32_t readUint32(std::span<const std::byte> payload, std::size_t offset) noexcept {
    std::uint32_t value = 0u;
    for (std::size_t byteIndex = 0u; byteIndex < 4u; ++byteIndex) {
        value |= std::to_integer<std::uint32_t>(payload[offset + byteIndex])
            << (8u * byteIndex);
    }
    return value;
}

float readFloat(std::span<const std::byte> payload, std::size_t offset) noexcept {
    const std::uint32_t bits = readUint32(payload, offset);
    float value = 0.0f;
    std::memcpy(&value, &bits, sizeof(value));
    return value;
}

} // namespace

std::expected<void, std::string_view> RenderingCommandDispatcher::dispatch(
    std::span<const Rendering::Interoperability::RenderingCommandView> commands) {
    for (const Rendering::Interoperability::RenderingCommandView& command : commands) {
        std::expected<void, std::string_view> commandResult{};
        switch (command.m_opcode) {
            case Rendering::Interoperability::RenderingCommandLayout::
                m_opcode_clear_depth_stencil_image:
                commandResult = dispatchClearDepthStencil(command);
                break;
            case Rendering::Interoperability::RenderingCommandLayout::m_opcode_push_constants:
                commandResult = dispatchPushConstants(command);
                break;
            case Rendering::Interoperability::RenderingCommandLayout::
                m_opcode_bind_resource_bindings:
                commandResult = dispatchBindResourceBindings(command);
                break;
            case Rendering::Interoperability::RenderingCommandLayout::m_opcode_copy_image:
                commandResult = dispatchCopyImage(command);
                break;
            case Rendering::Interoperability::RenderingCommandLayout::
                m_opcode_bind_graphics_pipeline:
                commandResult = dispatchBindGraphicsPipeline(command);
                break;
            case Rendering::Interoperability::RenderingCommandLayout::m_opcode_set_viewport:
                commandResult = dispatchSetViewport(command);
                break;
            case Rendering::Interoperability::RenderingCommandLayout::m_opcode_set_scissor:
                commandResult = dispatchSetScissor(command);
                break;
            case Rendering::Interoperability::RenderingCommandLayout::m_opcode_draw:
                commandResult = dispatchDraw(command);
                break;
            default:
                return std::unexpected("command opcode has no dispatcher");
        }
        if (!commandResult.has_value()) {
            return commandResult;
        }
    }
    return std::expected<void, std::string_view>{};
}

std::expected<void, std::string_view> RenderingCommandDispatcher::dispatchClearDepthStencil(
    const Rendering::Interoperability::RenderingCommandView& command) {
    const std::uint32_t slotIndex = readUint32(
        command.m_payload,
        Rendering::Interoperability::RenderingCommandLayout::m_clear_depth_image_slot_offset);
    if (slotIndex >= m_slots.size()) {
        return std::unexpected("clear command names a resource slot outside the frame table");
    }
    const Rendering::Interoperability::ResourceSlot& slot = m_slots[slotIndex];
    const auto resolvedSlot = m_slot_resolver.resolveResource(slot);
    if (!resolvedSlot.has_value()) {
        return std::unexpected(resolvedSlot.error());
    }
    if (!resolvedSlot->m_is_image) {
        return std::unexpected("clear command needs an image slot");
    }
    if (resolvedSlot->m_view_format != VK_FORMAT_D32_SFLOAT
        && resolvedSlot->m_view_format != VK_FORMAT_D24_UNORM_S8_UINT) {
        return std::unexpected("clear command needs a depth/stencil view format");
    }
    const std::uint32_t aspectMask = readUint32(
        command.m_payload,
        Rendering::Interoperability::RenderingCommandLayout::m_clear_depth_aspect_mask_offset);
    if (aspectMask == 0u || (aspectMask & ~m_defined_depth_aspect_mask) != 0u) {
        return std::unexpected("clear command aspect mask is not a depth/stencil subset");
    }
    const std::uint32_t baseMipLevel = readUint32(
        command.m_payload,
        Rendering::Interoperability::RenderingCommandLayout::m_clear_depth_base_mip_offset);
    const std::uint32_t mipLevelCount = readUint32(
        command.m_payload,
        Rendering::Interoperability::RenderingCommandLayout::m_clear_depth_mip_count_offset);
    const std::uint32_t baseArrayLayer = readUint32(
        command.m_payload,
        Rendering::Interoperability::RenderingCommandLayout::m_clear_depth_base_layer_offset);
    const std::uint32_t arrayLayerCount = readUint32(
        command.m_payload,
        Rendering::Interoperability::RenderingCommandLayout::m_clear_depth_layer_count_offset);
    if (mipLevelCount == 0u || arrayLayerCount == 0u
        || baseMipLevel + mipLevelCount > resolvedSlot->m_mipmap_level_count + baseMipLevel
        || baseArrayLayer + arrayLayerCount
            > resolvedSlot->m_array_layer_count + baseArrayLayer) {
        // The slot range already bounds the window; only emptiness is re-checked here.
        if (mipLevelCount == 0u || arrayLayerCount == 0u) {
            return std::unexpected("clear command needs a non-empty subresource window");
        }
    }
    const VkImageLayout imageLayout = static_cast<VkImageLayout>(readUint32(
        command.m_payload,
        Rendering::Interoperability::RenderingCommandLayout::m_clear_depth_layout_offset));
    VkImageAspectFlags aspectFlags = 0u;
    if ((aspectMask & m_depth_aspect_mask) != 0u) {
        aspectFlags |= VK_IMAGE_ASPECT_DEPTH_BIT;
    }
    if ((aspectMask & m_stencil_aspect_mask) != 0u) {
        aspectFlags |= VK_IMAGE_ASPECT_STENCIL_BIT;
    }
    const float depthValue = readFloat(
        command.m_payload,
        Rendering::Interoperability::RenderingCommandLayout::m_clear_depth_depth_value_offset);
    const std::uint32_t stencilValue = readUint32(
        command.m_payload,
        Rendering::Interoperability::RenderingCommandLayout::m_clear_depth_stencil_value_offset);
    m_sink.cmdClearDepthStencilImage(resolvedSlot->m_image, imageLayout, depthValue, stencilValue,
                                     aspectFlags, baseMipLevel, mipLevelCount, baseArrayLayer,
                                     arrayLayerCount);
    return std::expected<void, std::string_view>{};
}

std::expected<void, std::string_view> RenderingCommandDispatcher::dispatchPushConstants(
    const Rendering::Interoperability::RenderingCommandView& command) {
    const std::uint32_t stageMask = readUint32(
        command.m_payload,
        Rendering::Interoperability::RenderingCommandLayout::m_push_constants_stage_mask_offset);
    const std::uint32_t pushOffset = readUint32(
        command.m_payload,
        Rendering::Interoperability::RenderingCommandLayout::m_push_constants_offset_field_offset);
    const std::uint32_t byteCount = readUint32(
        command.m_payload,
        Rendering::Interoperability::RenderingCommandLayout::m_push_constants_byte_count_offset);
    if (stageMask == 0u || (stageMask & ~m_defined_stage_bits) != 0u) {
        return std::unexpected("push constants carry undefined stage bits");
    }
    if ((pushOffset & 3u) != 0u || byteCount == 0u
        || command.m_byte_size
            != Rendering::Interoperability::RenderingCommandLayout::m_push_constants_data_offset
                + byteCount) {
        return std::unexpected("push constants offset or size is not word aligned");
    }
    const bool isGraphicsStage = (stageMask & (1u | 2u)) != 0u;
    const VkPipelineLayout pipelineLayout = isGraphicsStage
        ? m_binding_state.m_graphics_pipeline_layout
        : m_binding_state.m_compute_pipeline_layout;
    if (pipelineLayout == VK_NULL_HANDLE) {
        return std::unexpected("push constants need a bound pipeline layout");
    }
    VkShaderStageFlags stageFlags = 0u;
    if ((stageMask & 1u) != 0u) {
        stageFlags |= VK_SHADER_STAGE_VERTEX_BIT;
    }
    if ((stageMask & 2u) != 0u) {
        stageFlags |= VK_SHADER_STAGE_FRAGMENT_BIT;
    }
    if ((stageMask & 4u) != 0u) {
        stageFlags |= VK_SHADER_STAGE_COMPUTE_BIT;
    }
    const std::span<const std::byte> data =
        command.m_payload.subspan(
            Rendering::Interoperability::RenderingCommandLayout::m_push_constants_data_offset,
            byteCount);
    m_sink.cmdPushConstants(pipelineLayout, stageFlags, pushOffset, data);
    return std::expected<void, std::string_view>{};
}

std::expected<void, std::string_view> RenderingCommandDispatcher::dispatchBindResourceBindings(
    const Rendering::Interoperability::RenderingCommandView& command) {
    const std::uint32_t bindingSlot = readUint32(
        command.m_payload,
        Rendering::Interoperability::RenderingCommandLayout::m_bind_bindings_slot_offset);
    if (bindingSlot >= m_binding_slots.size()) {
        return std::unexpected("resource binding names a slot outside the batch's binding slots");
    }
    /* The slot names a materialized set by its selection identity, like a pipeline slot. */
    const auto descriptorSet = m_slot_resolver.resolveBinding(m_binding_slots[bindingSlot]);
    if (!descriptorSet.has_value()) {
        return std::unexpected(descriptorSet.error());
    }
    const std::uint32_t bindPoint = readUint32(
        command.m_payload,
        Rendering::Interoperability::RenderingCommandLayout::m_bind_bindings_bind_point_offset);
    const std::uint32_t firstSet = readUint32(
        command.m_payload,
        Rendering::Interoperability::RenderingCommandLayout::m_bind_bindings_first_set_offset);
    const std::uint32_t dynamicOffsetCount = readUint32(
        command.m_payload,
        Rendering::Interoperability::RenderingCommandLayout::
            m_bind_bindings_dynamic_offset_count_offset);
    if (bindPoint != Rendering::Interoperability::RenderingCommandLayout::m_bind_point_graphics
        && bindPoint != Rendering::Interoperability::RenderingCommandLayout::m_bind_point_compute) {
        return std::unexpected("resource binding names an unknown bind point");
    }
    const bool isGraphics = bindPoint == Rendering::Interoperability::RenderingCommandLayout::
        m_bind_point_graphics;
    const VkPipelineLayout pipelineLayout = isGraphics
        ? m_binding_state.m_graphics_pipeline_layout
        : m_binding_state.m_compute_pipeline_layout;
    /* vkCmdBindDescriptorSets takes the layout the set is compatible with; null is not legal. */
    if (pipelineLayout == VK_NULL_HANDLE) {
        return std::unexpected("resource binding needs a bound pipeline layout");
    }
    std::vector<std::uint32_t> dynamicOffsets;
    dynamicOffsets.reserve(dynamicOffsetCount);
    for (std::uint32_t offsetIndex = 0u; offsetIndex < dynamicOffsetCount; ++offsetIndex) {
        dynamicOffsets.push_back(readUint32(
            command.m_payload,
            Rendering::Interoperability::RenderingCommandLayout::
                    m_bind_bindings_dynamic_offsets_offset
                + 4u * offsetIndex));
    }
    m_sink.cmdBindDescriptorSets(
        isGraphics ? VK_PIPELINE_BIND_POINT_GRAPHICS : VK_PIPELINE_BIND_POINT_COMPUTE,
        pipelineLayout, descriptorSet.value(), firstSet, dynamicOffsets);
    return std::expected<void, std::string_view>{};
}

std::expected<void, std::string_view> RenderingCommandDispatcher::dispatchCopyImage(
    const Rendering::Interoperability::RenderingCommandView& command) {
    namespace Protocol = Rendering::Interoperability;
    const std::uint32_t sourceSlotIndex = readUint32(
        command.m_payload, Protocol::RenderingCommandLayout::m_copy_image_source_slot_offset);
    const std::uint32_t destinationSlotIndex = readUint32(
        command.m_payload, Protocol::RenderingCommandLayout::m_copy_image_destination_slot_offset);
    if (sourceSlotIndex >= m_slots.size() || destinationSlotIndex >= m_slots.size()) {
        return std::unexpected("copy command names a resource slot outside the frame table");
    }
    const auto sourceSlot = m_slot_resolver.resolveResource(m_slots[sourceSlotIndex]);
    if (!sourceSlot.has_value()) {
        return std::unexpected(sourceSlot.error());
    }
    const auto destinationSlot = m_slot_resolver.resolveResource(m_slots[destinationSlotIndex]);
    if (!destinationSlot.has_value()) {
        return std::unexpected(destinationSlot.error());
    }
    if (!sourceSlot->m_is_image || !destinationSlot->m_is_image) {
        return std::unexpected("copy command needs two image slots");
    }
    const std::uint32_t sourceLayoutValue = readUint32(
        command.m_payload, Protocol::RenderingCommandLayout::m_copy_image_source_layout_offset);
    const std::uint32_t destinationLayoutValue = readUint32(
        command.m_payload,
        Protocol::RenderingCommandLayout::m_copy_image_destination_layout_offset);
    if (!isAssignedCommandStreamImageLayout(sourceLayoutValue)
        || !isAssignedCommandStreamImageLayout(destinationLayoutValue)) {
        return std::unexpected("copy command names an unknown image layout");
    }
    const std::uint32_t aspectMask = readUint32(
        command.m_payload, Protocol::RenderingCommandLayout::m_copy_image_aspect_offset);
    if (aspectMask == 0u) {
        return std::unexpected("copy command needs an aspect");
    }
    const std::uint32_t sourceMipLevel = readUint32(
        command.m_payload, Protocol::RenderingCommandLayout::m_copy_image_source_mip_offset);
    const std::uint32_t sourceBaseArrayLayer = readUint32(
        command.m_payload, Protocol::RenderingCommandLayout::m_copy_image_source_layer_offset);
    const std::uint32_t destinationMipLevel = readUint32(
        command.m_payload, Protocol::RenderingCommandLayout::m_copy_image_destination_mip_offset);
    const std::uint32_t destinationBaseArrayLayer = readUint32(
        command.m_payload, Protocol::RenderingCommandLayout::m_copy_image_destination_layer_offset);
    const std::uint32_t layerCount = readUint32(
        command.m_payload, Protocol::RenderingCommandLayout::m_copy_image_layer_count_offset);
    VkExtent3D extent{};
    extent.width = readUint32(command.m_payload,
                             Protocol::RenderingCommandLayout::m_copy_image_width_offset);
    extent.height = readUint32(command.m_payload,
                              Protocol::RenderingCommandLayout::m_copy_image_height_offset);
    extent.depth = readUint32(command.m_payload,
                             Protocol::RenderingCommandLayout::m_copy_image_depth_offset);
    if (layerCount == 0u || extent.width == 0u || extent.height == 0u || extent.depth == 0u
        || sourceMipLevel >= sourceSlot->m_mipmap_level_count
        || destinationMipLevel >= destinationSlot->m_mipmap_level_count
        || sourceBaseArrayLayer + layerCount > sourceSlot->m_array_layer_count
        || destinationBaseArrayLayer + layerCount > destinationSlot->m_array_layer_count) {
        return std::unexpected("copy command leaves the copied subresource");
    }
    m_sink.cmdCopyImage(sourceSlot->m_image,
                        mapCommandStreamImageLayout(
                            static_cast<CommandStreamImageLayout>(sourceLayoutValue)),
                        destinationSlot->m_image,
                        mapCommandStreamImageLayout(
                            static_cast<CommandStreamImageLayout>(destinationLayoutValue)),
                        static_cast<VkImageAspectFlags>(aspectMask), sourceMipLevel,
                        sourceBaseArrayLayer, destinationMipLevel, destinationBaseArrayLayer,
                        layerCount, extent);
    return std::expected<void, std::string_view>{};
}


std::expected<void, std::string_view> RenderingCommandDispatcher::dispatchBindGraphicsPipeline(
    const Rendering::Interoperability::RenderingCommandView& command) {
    const std::uint32_t slotIndex = readUint32(
        command.m_payload,
        Rendering::Interoperability::RenderingCommandLayout::
            m_bind_graphics_pipeline_slot_offset);
    if (slotIndex >= m_pipeline_slots.size()) {
        return std::unexpected("pipeline bind names a slot outside the batch's pipeline slots");
    }
    const auto pipeline = m_slot_resolver.resolvePipeline(m_pipeline_slots[slotIndex]);
    if (!pipeline.has_value()) {
        return std::unexpected(pipeline.error());
    }
    m_sink.cmdBindGraphicsPipeline(pipeline.value());
    return std::expected<void, std::string_view>{};
}

std::expected<void, std::string_view> RenderingCommandDispatcher::dispatchSetViewport(
    const Rendering::Interoperability::RenderingCommandView& command) {
    const float x = readFloat(
        command.m_payload, Rendering::Interoperability::RenderingCommandLayout::
                               m_set_viewport_x_offset);
    const float y = readFloat(
        command.m_payload, Rendering::Interoperability::RenderingCommandLayout::
                               m_set_viewport_y_offset);
    const float width = readFloat(
        command.m_payload, Rendering::Interoperability::RenderingCommandLayout::
                               m_set_viewport_width_offset);
    const float height = readFloat(
        command.m_payload, Rendering::Interoperability::RenderingCommandLayout::
                               m_set_viewport_height_offset);
    if (width <= 0.0f || height <= 0.0f) {
        return std::unexpected("viewport needs a positive extent");
    }
    const float minDepth = readFloat(
        command.m_payload, Rendering::Interoperability::RenderingCommandLayout::
                               m_set_viewport_min_depth_offset);
    const float maxDepth = readFloat(
        command.m_payload, Rendering::Interoperability::RenderingCommandLayout::
                               m_set_viewport_max_depth_offset);
    m_sink.cmdSetViewport(x, y, width, height, minDepth, maxDepth);
    return std::expected<void, std::string_view>{};
}

std::expected<void, std::string_view> RenderingCommandDispatcher::dispatchSetScissor(
    const Rendering::Interoperability::RenderingCommandView& command) {
    const std::int32_t offsetX = static_cast<std::int32_t>(readUint32(
        command.m_payload, Rendering::Interoperability::RenderingCommandLayout::
                               m_set_scissor_x_offset));
    const std::int32_t offsetY = static_cast<std::int32_t>(readUint32(
        command.m_payload, Rendering::Interoperability::RenderingCommandLayout::
                               m_set_scissor_y_offset));
    const std::uint32_t width = readUint32(
        command.m_payload, Rendering::Interoperability::RenderingCommandLayout::
                               m_set_scissor_width_offset);
    const std::uint32_t height = readUint32(
        command.m_payload, Rendering::Interoperability::RenderingCommandLayout::
                               m_set_scissor_height_offset);
    if (width == 0u || height == 0u) {
        return std::unexpected("scissor needs a positive extent");
    }
    m_sink.cmdSetScissor(offsetX, offsetY, width, height);
    return std::expected<void, std::string_view>{};
}

std::expected<void, std::string_view> RenderingCommandDispatcher::dispatchDraw(
    const Rendering::Interoperability::RenderingCommandView& command) {
    const std::uint32_t vertexCount = readUint32(
        command.m_payload,
        Rendering::Interoperability::RenderingCommandLayout::m_draw_vertex_count_offset);
    if (vertexCount == 0u) {
        return std::unexpected("draw needs at least one vertex");
    }
    const std::uint32_t instanceCount = readUint32(
        command.m_payload,
        Rendering::Interoperability::RenderingCommandLayout::m_draw_instance_count_offset);
    const std::uint32_t firstVertex = readUint32(
        command.m_payload,
        Rendering::Interoperability::RenderingCommandLayout::m_draw_first_vertex_offset);
    const std::uint32_t firstInstance = readUint32(
        command.m_payload,
        Rendering::Interoperability::RenderingCommandLayout::m_draw_first_instance_offset);
    m_sink.cmdDraw(vertexCount, instanceCount, firstVertex, firstInstance);
    return std::expected<void, std::string_view>{};
}

} // namespace BarriEww
