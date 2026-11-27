#pragma once

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable constant table; safe to share across threads.
 * Layout of one 0.2 command inside COMMAND_BYTES. The 0.2 stream keeps the original command header
 * (opcode u16@0, reserved u16@2, byteSize u32@4) and the original eight-byte alignment rule: a
 * command occupies align8(byteSize) bytes, payload fields start at offset 8 and offsets are relative
 * to the command start.
 */
struct RenderingCommandLayout {
    static constexpr std::uint32_t m_header_byte_size = 8u;
    static constexpr std::uint32_t m_alignment = 8u;

    /** Opcode of the first-time push-constant command. */
    static constexpr std::uint16_t m_opcode_push_constants = 0x0005u;
    /** Opcode of the 0.2 resource-binding command. */
    static constexpr std::uint16_t m_opcode_bind_resource_bindings = 0x0009u;
    /** Opcode of the first-time depth/stencil clear command. */
    static constexpr std::uint16_t m_opcode_clear_depth_stencil_image = 0x0044u;
    /** Opcode of the graphics-pipeline bind command. */
    static constexpr std::uint16_t m_opcode_bind_graphics_pipeline = 0x0001u;
    /** Opcode of the viewport command. */
    static constexpr std::uint16_t m_opcode_set_viewport = 0x0006u;
    /** Opcode of the scissor command. */
    static constexpr std::uint16_t m_opcode_set_scissor = 0x0007u;
    /** Opcode of the indexed-less draw command. */
    static constexpr std::uint16_t m_opcode_draw = 0x0010u;

    static constexpr std::uint32_t m_bind_graphics_pipeline_byte_size = 16u;
    static constexpr std::uint32_t m_bind_graphics_pipeline_slot_offset = 8u;

    static constexpr std::uint32_t m_set_viewport_byte_size = 32u;
    static constexpr std::uint32_t m_set_viewport_x_offset = 8u;
    static constexpr std::uint32_t m_set_viewport_y_offset = 12u;
    static constexpr std::uint32_t m_set_viewport_width_offset = 16u;
    static constexpr std::uint32_t m_set_viewport_height_offset = 20u;
    static constexpr std::uint32_t m_set_viewport_min_depth_offset = 24u;
    static constexpr std::uint32_t m_set_viewport_max_depth_offset = 28u;

    static constexpr std::uint32_t m_set_scissor_byte_size = 24u;
    static constexpr std::uint32_t m_set_scissor_x_offset = 8u;
    static constexpr std::uint32_t m_set_scissor_y_offset = 12u;
    static constexpr std::uint32_t m_set_scissor_width_offset = 16u;
    static constexpr std::uint32_t m_set_scissor_height_offset = 20u;

    static constexpr std::uint32_t m_draw_byte_size = 24u;
    static constexpr std::uint32_t m_draw_vertex_count_offset = 8u;
    static constexpr std::uint32_t m_draw_instance_count_offset = 12u;
    static constexpr std::uint32_t m_draw_first_vertex_offset = 16u;
    static constexpr std::uint32_t m_draw_first_instance_offset = 20u;

    /** Opcode of the whole-image copy command (source image to destination image). */
    static constexpr std::uint16_t m_opcode_copy_image = 0x0041u;
    /** Fixed byte size of one copy-image command. */
    static constexpr std::uint32_t m_copy_image_byte_size = 64u;

    static constexpr std::uint32_t m_copy_image_source_slot_offset = 8u;
    static constexpr std::uint32_t m_copy_image_destination_slot_offset = 12u;
    static constexpr std::uint32_t m_copy_image_source_layout_offset = 16u;
    static constexpr std::uint32_t m_copy_image_destination_layout_offset = 20u;
    static constexpr std::uint32_t m_copy_image_aspect_offset = 24u;
    static constexpr std::uint32_t m_copy_image_source_mip_offset = 28u;
    static constexpr std::uint32_t m_copy_image_source_layer_offset = 32u;
    static constexpr std::uint32_t m_copy_image_destination_mip_offset = 36u;
    static constexpr std::uint32_t m_copy_image_destination_layer_offset = 40u;
    static constexpr std::uint32_t m_copy_image_layer_count_offset = 44u;
    static constexpr std::uint32_t m_copy_image_width_offset = 48u;
    static constexpr std::uint32_t m_copy_image_height_offset = 52u;
    static constexpr std::uint32_t m_copy_image_depth_offset = 56u;

    static constexpr std::uint32_t m_push_constants_offset_field_offset = 8u;
    static constexpr std::uint32_t m_push_constants_stage_mask_offset = 12u;
    static constexpr std::uint32_t m_push_constants_byte_count_offset = 16u;
    static constexpr std::uint32_t m_push_constants_reserved_offset = 20u;
    static constexpr std::uint32_t m_push_constants_data_offset = 24u;

    static constexpr std::uint32_t m_bind_bindings_slot_offset = 8u;
    static constexpr std::uint32_t m_bind_bindings_bind_point_offset = 12u;
    static constexpr std::uint32_t m_bind_bindings_first_set_offset = 16u;
    static constexpr std::uint32_t m_bind_bindings_dynamic_offset_count_offset = 20u;
    static constexpr std::uint32_t m_bind_bindings_dynamic_offsets_offset = 24u;

    static constexpr std::uint32_t m_clear_depth_image_slot_offset = 8u;
    static constexpr std::uint32_t m_clear_depth_layout_offset = 12u;
    static constexpr std::uint32_t m_clear_depth_depth_value_offset = 16u;
    static constexpr std::uint32_t m_clear_depth_stencil_value_offset = 20u;
    static constexpr std::uint32_t m_clear_depth_aspect_mask_offset = 24u;
    static constexpr std::uint32_t m_clear_depth_base_mip_offset = 28u;
    static constexpr std::uint32_t m_clear_depth_mip_count_offset = 32u;
    static constexpr std::uint32_t m_clear_depth_base_layer_offset = 36u;
    static constexpr std::uint32_t m_clear_depth_layer_count_offset = 40u;
    static constexpr std::uint32_t m_clear_depth_reserved_offset = 44u;
    static constexpr std::uint32_t m_clear_depth_minimum_byte_size = 48u;

    /** Bind point of a graphics binding command. */
    static constexpr std::uint32_t m_bind_point_graphics = 1u;
    /** Bind point of a compute binding command. */
    static constexpr std::uint32_t m_bind_point_compute = 2u;

    /**
     * @param std::uint32_t byteSize Command byte size to align
     * @return std::uint32_t Aligned command span
     */
    [[nodiscard]] static constexpr std::uint32_t alignToEight(std::uint32_t byteSize) noexcept {
        return (byteSize + 7u) & ~7u;
    }
};

} // namespace BarriEww::Rendering::Interoperability
