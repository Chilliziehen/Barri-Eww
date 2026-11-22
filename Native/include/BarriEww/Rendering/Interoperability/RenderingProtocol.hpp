#pragma once

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable constant table; safe to share across threads.
 * Section codes, strides and fixed record offsets of the 0.2 rendering request envelope. Every
 * value mirrors the protocol tables and is used by the decoder instead of ad-hoc literals.
 */
struct RenderingProtocol {
    static constexpr std::uint32_t m_request_magic = 0x54524542u; // "BERT" little-endian
    static constexpr std::uint16_t m_major_version = 1u;
    static constexpr std::uint16_t m_minor_version = 0u;
    static constexpr std::uint32_t m_header_byte_size = 96u;
    static constexpr std::uint32_t m_section_entry_byte_size = 32u;

    static constexpr std::uint32_t m_section_planned_passes = 10u;
    static constexpr std::uint32_t m_section_planned_resource_uses = 11u;
    static constexpr std::uint32_t m_section_synchronization_requirements = 12u;
    static constexpr std::uint32_t m_section_graph_outputs = 13u;
    static constexpr std::uint32_t m_section_resource_lifetimes = 14u;
    static constexpr std::uint32_t m_section_identifiers = 15u;
    static constexpr std::uint32_t m_section_pass_attachments = 16u;
    static constexpr std::uint32_t m_section_rendering_scopes = 17u;
    static constexpr std::uint32_t m_section_resource_requests = 20u;
    static constexpr std::uint32_t m_section_image_descriptions = 21u;
    static constexpr std::uint32_t m_section_buffer_descriptions = 22u;
    static constexpr std::uint32_t m_section_resource_ranges = 23u;
    static constexpr std::uint32_t m_section_completion_tokens = 24u;
    static constexpr std::uint32_t m_section_resource_uploads = 25u;
    static constexpr std::uint32_t m_section_data_bytes = 33u;

    static constexpr std::uint32_t m_planned_pass_stride = 64u;
    static constexpr std::uint32_t m_rendering_scope_stride = 48u;
    static constexpr std::uint32_t m_pass_attachment_stride = 128u;
    static constexpr std::uint32_t m_planned_resource_use_stride = 128u;
    static constexpr std::uint32_t m_synchronization_requirement_stride = 128u;
    static constexpr std::uint32_t m_graph_output_stride = 96u;
    static constexpr std::uint32_t m_resource_lifetime_stride = 64u;
    static constexpr std::uint32_t m_identifier_stride = 8u;
    static constexpr std::uint32_t m_resource_request_stride = 96u;
    static constexpr std::uint32_t m_image_description_stride = 64u;
    static constexpr std::uint32_t m_buffer_description_stride = 32u;
    static constexpr std::uint32_t m_resource_range_stride = 40u;
    static constexpr std::uint32_t m_completion_token_stride = 24u;
    static constexpr std::uint32_t m_resource_upload_stride = 128u;

    static constexpr std::uint32_t m_resource_handle_byte_size = 32u;
    static constexpr std::uint32_t m_resource_range_byte_size = 40u;

    static constexpr std::uint32_t m_resource_handle_registry_offset = 0u;
    static constexpr std::uint32_t m_resource_handle_slot_offset = 8u;
    static constexpr std::uint32_t m_resource_handle_kind_offset = 12u;
    static constexpr std::uint32_t m_resource_handle_generation_offset = 16u;
    static constexpr std::uint32_t m_resource_handle_reserved_offset = 24u;

    static constexpr std::uint32_t m_resource_range_kind_offset = 0u;
    static constexpr std::uint32_t m_resource_range_aspect_mask_offset = 4u;
    static constexpr std::uint32_t m_resource_range_base_mip_offset = 8u;
    static constexpr std::uint32_t m_resource_range_mip_count_offset = 12u;
    static constexpr std::uint32_t m_resource_range_base_layer_offset = 16u;
    static constexpr std::uint32_t m_resource_range_layer_count_offset = 20u;
    static constexpr std::uint32_t m_resource_range_byte_offset_offset = 24u;
    static constexpr std::uint32_t m_resource_range_byte_length_offset = 32u;

    static constexpr std::uint32_t m_planned_pass_identifier_offset = 0u;
    static constexpr std::uint32_t m_planned_pass_stable_order_index_offset = 8u;
    static constexpr std::uint32_t m_planned_pass_domain_offset = 12u;
    static constexpr std::uint32_t m_planned_pass_flags_offset = 16u;
    static constexpr std::uint32_t m_planned_pass_first_scope_offset = 20u;
    static constexpr std::uint32_t m_planned_pass_first_use_offset = 24u;
    static constexpr std::uint32_t m_planned_pass_use_count_offset = 28u;
    static constexpr std::uint32_t m_planned_pass_first_predecessor_offset = 32u;
    static constexpr std::uint32_t m_planned_pass_predecessor_count_offset = 36u;
    static constexpr std::uint32_t m_planned_pass_first_synchronization_offset = 40u;
    static constexpr std::uint32_t m_planned_pass_synchronization_count_offset = 44u;
    static constexpr std::uint32_t m_planned_pass_execution_order_index_offset = 48u;
    static constexpr std::uint32_t m_planned_pass_scope_count_offset = 52u;
    static constexpr std::uint32_t m_planned_pass_reserved_offset = 56u;

    static constexpr std::uint32_t m_rendering_scope_pass_identifier_offset = 0u;
    static constexpr std::uint32_t m_rendering_scope_identifier_offset = 8u;
    static constexpr std::uint32_t m_rendering_scope_area_x_offset = 16u;
    static constexpr std::uint32_t m_rendering_scope_area_y_offset = 20u;
    static constexpr std::uint32_t m_rendering_scope_area_width_offset = 24u;
    static constexpr std::uint32_t m_rendering_scope_area_height_offset = 28u;
    static constexpr std::uint32_t m_rendering_scope_first_attachment_offset = 32u;
    static constexpr std::uint32_t m_rendering_scope_attachment_count_offset = 36u;
    static constexpr std::uint32_t m_rendering_scope_flags_offset = 40u;
    static constexpr std::uint32_t m_rendering_scope_reserved_offset = 44u;

    static constexpr std::uint32_t m_pass_attachment_pass_identifier_offset = 0u;
    static constexpr std::uint32_t m_pass_attachment_handle_offset = 8u;
    static constexpr std::uint32_t m_pass_attachment_range_offset = 40u;
    static constexpr std::uint32_t m_pass_attachment_slot_offset = 80u;
    static constexpr std::uint32_t m_pass_attachment_load_policy_offset = 84u;
    static constexpr std::uint32_t m_pass_attachment_store_policy_offset = 88u;
    static constexpr std::uint32_t m_pass_attachment_write_coverage_offset = 92u;
    static constexpr std::uint32_t m_pass_attachment_clear_values_offset = 96u;
    static constexpr std::uint32_t m_pass_attachment_scope_identifier_offset = 112u;
    static constexpr std::uint32_t m_pass_attachment_clear_stencil_offset = 120u;
    static constexpr std::uint32_t m_pass_attachment_flags_offset = 124u;

    static constexpr std::uint32_t m_planned_use_pass_identifier_offset = 0u;
    static constexpr std::uint32_t m_planned_use_handle_offset = 8u;
    static constexpr std::uint32_t m_planned_use_range_offset = 40u;
    static constexpr std::uint32_t m_planned_use_access_mode_offset = 80u;
    static constexpr std::uint32_t m_planned_use_initialization_action_offset = 84u;
    static constexpr std::uint32_t m_planned_use_write_coverage_offset = 88u;
    static constexpr std::uint32_t m_planned_use_store_policy_offset = 92u;
    static constexpr std::uint32_t m_planned_use_read_usage_mask_offset = 96u;
    static constexpr std::uint32_t m_planned_use_write_usage_mask_offset = 104u;
    static constexpr std::uint32_t m_planned_use_reserved_offset = 112u;

    static constexpr std::uint32_t m_synchronization_source_pass_offset = 0u;
    static constexpr std::uint32_t m_synchronization_destination_pass_offset = 8u;
    static constexpr std::uint32_t m_synchronization_handle_offset = 16u;
    static constexpr std::uint32_t m_synchronization_range_offset = 48u;
    static constexpr std::uint32_t m_synchronization_source_usage_mask_offset = 88u;
    static constexpr std::uint32_t m_synchronization_destination_usage_mask_offset = 96u;
    static constexpr std::uint32_t m_synchronization_hazard_mask_offset = 104u;
    static constexpr std::uint32_t m_synchronization_reserved_offset = 108u;

    static constexpr std::uint32_t m_graph_output_handle_offset = 0u;
    static constexpr std::uint32_t m_graph_output_range_offset = 32u;
    static constexpr std::uint32_t m_graph_output_name_offset = 72u;
    static constexpr std::uint32_t m_graph_output_name_byte_count_offset = 80u;
    static constexpr std::uint32_t m_graph_output_kind_offset = 84u;
    static constexpr std::uint32_t m_graph_output_final_usage_offset = 88u;
    static constexpr std::uint32_t m_graph_output_reserved_offset = 92u;

    static constexpr std::uint32_t m_resource_lifetime_handle_offset = 0u;
    static constexpr std::uint32_t m_resource_lifetime_first_index_offset = 32u;
    static constexpr std::uint32_t m_resource_lifetime_last_index_offset = 36u;
    static constexpr std::uint32_t m_resource_lifetime_required_usage_mask_offset = 40u;
    static constexpr std::uint32_t m_resource_lifetime_flags_offset = 48u;
    static constexpr std::uint32_t m_resource_lifetime_reserved_offset = 52u;

    static constexpr std::uint32_t m_resource_request_handle_offset = 0u;
    static constexpr std::uint32_t m_resource_request_description_revision_offset = 32u;
    static constexpr std::uint32_t m_resource_request_content_version_offset = 40u;
    static constexpr std::uint32_t m_resource_request_description_kind_offset = 48u;
    static constexpr std::uint32_t m_resource_request_ownership_offset = 52u;
    static constexpr std::uint32_t m_resource_request_description_index_offset = 56u;
    static constexpr std::uint32_t m_resource_request_first_range_offset = 64u;
    static constexpr std::uint32_t m_resource_request_range_count_offset = 68u;
    static constexpr std::uint32_t m_resource_request_first_completion_offset = 72u;
    static constexpr std::uint32_t m_resource_request_completion_count_offset = 76u;
    static constexpr std::uint32_t m_resource_request_external_token_offset = 80u;
    static constexpr std::uint32_t m_resource_request_reserved_offset = 88u;

    static constexpr std::uint32_t m_image_description_format_offset = 0u;
    static constexpr std::uint32_t m_image_description_width_offset = 4u;
    static constexpr std::uint32_t m_image_description_height_offset = 8u;
    static constexpr std::uint32_t m_image_description_depth_offset = 12u;
    static constexpr std::uint32_t m_image_description_mip_count_offset = 16u;
    static constexpr std::uint32_t m_image_description_layer_count_offset = 20u;
    static constexpr std::uint32_t m_image_description_sample_count_offset = 24u;
    static constexpr std::uint32_t m_image_description_dimension_offset = 28u;
    static constexpr std::uint32_t m_image_description_usage_mask_offset = 32u;
    static constexpr std::uint32_t m_image_description_reserved_offset = 40u;

    static constexpr std::uint32_t m_buffer_description_byte_size_offset = 0u;
    static constexpr std::uint32_t m_buffer_description_alignment_offset = 8u;
    static constexpr std::uint32_t m_buffer_description_usage_mask_offset = 16u;
    static constexpr std::uint32_t m_buffer_description_memory_kind_offset = 24u;
    static constexpr std::uint32_t m_buffer_description_reserved_offset = 28u;

    static constexpr std::uint32_t m_completion_token_device_generation_offset = 0u;
    static constexpr std::uint32_t m_completion_token_queue_identifier_offset = 8u;
    static constexpr std::uint32_t m_completion_token_reserved_offset = 12u;
    static constexpr std::uint32_t m_completion_token_submission_sequence_offset = 16u;

    static constexpr std::uint32_t m_resource_upload_target_handle_offset = 0u;
    static constexpr std::uint32_t m_resource_upload_target_range_offset = 32u;
    static constexpr std::uint32_t m_resource_upload_kind_offset = 72u;
    static constexpr std::uint32_t m_resource_upload_reserved_offset = 76u;
    static constexpr std::uint32_t m_resource_upload_blob_offset_offset = 80u;
    static constexpr std::uint32_t m_resource_upload_byte_count_offset = 88u;
    static constexpr std::uint32_t m_resource_upload_row_pitch_offset = 96u;
    static constexpr std::uint32_t m_resource_upload_image_pitch_offset = 104u;
    static constexpr std::uint32_t m_resource_upload_declared_pass_offset = 112u;
    static constexpr std::uint32_t m_resource_upload_identifier_offset = 120u;

    static constexpr std::uint32_t m_output_name_maximum_byte_count = 256u;
};

} // namespace BarriEww::Rendering::Interoperability
