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

    static constexpr std::uint32_t m_section_runtime_create = 1u;
    static constexpr std::uint32_t m_section_runtime_limits = 2u;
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
    static constexpr std::uint32_t m_section_material_requests = 26u;
    static constexpr std::uint32_t m_section_material_textures = 27u;
    static constexpr std::uint32_t m_section_samplers = 28u;
    static constexpr std::uint32_t m_section_binding_layouts = 29u;
    static constexpr std::uint32_t m_section_layout_bindings = 30u;
    static constexpr std::uint32_t m_section_pipelines = 31u;
    static constexpr std::uint32_t m_section_shader_blobs = 32u;
    static constexpr std::uint32_t m_section_render_tasks = 40u;
    static constexpr std::uint32_t m_section_submission_batches = 41u;
    static constexpr std::uint32_t m_section_execution_dependencies = 42u;
    static constexpr std::uint32_t m_section_use_indices = 43u;
    static constexpr std::uint32_t m_section_command_streams = 44u;
    static constexpr std::uint32_t m_section_command_bytes = 45u;
    static constexpr std::uint32_t m_section_resource_slots = 46u;
    static constexpr std::uint32_t m_section_binding_slots = 47u;
    static constexpr std::uint32_t m_section_pipeline_slots = 48u;
    static constexpr std::uint32_t m_section_table_module_bytes = 49u;
    static constexpr std::uint32_t m_section_readback_request = 64u;
    static constexpr std::uint32_t m_section_data_bytes = 33u;

    static constexpr std::uint32_t m_runtime_create_stride = 128u;
    static constexpr std::uint32_t m_runtime_limits_stride = 128u;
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
    static constexpr std::uint32_t m_material_request_stride = 128u;
    static constexpr std::uint32_t m_material_texture_stride = 96u;
    static constexpr std::uint32_t m_sampler_stride = 64u;
    static constexpr std::uint32_t m_binding_layout_stride = 32u;
    static constexpr std::uint32_t m_layout_binding_stride = 32u;
    static constexpr std::uint32_t m_pipeline_stride = 160u;
    static constexpr std::uint32_t m_shader_blob_stride = 32u;
    static constexpr std::uint32_t m_render_task_stride = 96u;
    static constexpr std::uint32_t m_submission_batch_stride = 64u;
    static constexpr std::uint32_t m_execution_dependency_stride = 24u;
    static constexpr std::uint32_t m_use_index_stride = 4u;
    static constexpr std::uint32_t m_command_stream_stride = 16u;
    static constexpr std::uint32_t m_resource_slot_stride = 96u;
    static constexpr std::uint32_t m_slot_selection_stride = 16u;
    static constexpr std::uint32_t m_readback_request_stride = 48u;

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


    static constexpr std::uint32_t m_material_request_selection_offset = 0u;
    static constexpr std::uint32_t m_material_request_parameter_handle_offset = 8u;
    static constexpr std::uint32_t m_material_request_parameter_range_offset = 40u;
    static constexpr std::uint32_t m_material_request_shader_version_offset = 80u;
    static constexpr std::uint32_t m_material_request_interface_version_offset = 88u;
    static constexpr std::uint32_t m_material_request_first_texture_offset = 96u;
    static constexpr std::uint32_t m_material_request_texture_count_offset = 100u;
    static constexpr std::uint32_t m_material_request_binding_layout_index_offset = 104u;
    static constexpr std::uint32_t m_material_request_pipeline_index_offset = 108u;
    static constexpr std::uint32_t m_material_request_reserved_offset = 112u;

    static constexpr std::uint32_t m_material_texture_channel_offset = 0u;
    static constexpr std::uint32_t m_material_texture_handle_offset = 8u;
    static constexpr std::uint32_t m_material_texture_range_offset = 40u;
    static constexpr std::uint32_t m_material_texture_sampler_index_offset = 80u;
    static constexpr std::uint32_t m_material_texture_layout_binding_offset = 84u;
    static constexpr std::uint32_t m_material_texture_view_kind_offset = 88u;
    static constexpr std::uint32_t m_material_texture_element_index_offset = 92u;

    static constexpr std::uint32_t m_sampler_min_filter_offset = 0u;
    static constexpr std::uint32_t m_sampler_mag_filter_offset = 4u;
    static constexpr std::uint32_t m_sampler_mipmap_mode_offset = 8u;
    static constexpr std::uint32_t m_sampler_address_u_offset = 12u;
    static constexpr std::uint32_t m_sampler_address_v_offset = 16u;
    static constexpr std::uint32_t m_sampler_address_w_offset = 20u;
    static constexpr std::uint32_t m_sampler_compare_enabled_offset = 24u;
    static constexpr std::uint32_t m_sampler_compare_operation_offset = 28u;
    static constexpr std::uint32_t m_sampler_minimum_level_offset = 32u;
    static constexpr std::uint32_t m_sampler_maximum_level_offset = 36u;
    static constexpr std::uint32_t m_sampler_level_bias_offset = 40u;
    static constexpr std::uint32_t m_sampler_maximum_anisotropy_offset = 44u;
    static constexpr std::uint32_t m_sampler_anisotropy_enabled_offset = 48u;
    static constexpr std::uint32_t m_sampler_border_color_offset = 52u;
    static constexpr std::uint32_t m_sampler_reserved_offset = 56u;

    static constexpr std::uint32_t m_binding_layout_identifier_offset = 0u;
    static constexpr std::uint32_t m_binding_layout_interface_version_offset = 8u;
    static constexpr std::uint32_t m_binding_layout_first_binding_offset = 16u;
    static constexpr std::uint32_t m_binding_layout_binding_count_offset = 20u;
    static constexpr std::uint32_t m_binding_layout_push_constant_size_offset = 24u;
    static constexpr std::uint32_t m_binding_layout_push_constant_stage_mask_offset = 28u;

    static constexpr std::uint32_t m_layout_binding_set_offset = 0u;
    static constexpr std::uint32_t m_layout_binding_binding_offset = 4u;
    static constexpr std::uint32_t m_layout_binding_descriptor_kind_offset = 8u;
    static constexpr std::uint32_t m_layout_binding_descriptor_count_offset = 12u;
    static constexpr std::uint32_t m_layout_binding_stage_mask_offset = 16u;
    static constexpr std::uint32_t m_layout_binding_frequency_offset = 20u;
    static constexpr std::uint32_t m_layout_binding_flags_offset = 24u;
    static constexpr std::uint32_t m_layout_binding_reserved_offset = 28u;

    static constexpr std::uint32_t m_pipeline_identifier_offset = 0u;
    static constexpr std::uint32_t m_pipeline_shader_version_offset = 8u;
    static constexpr std::uint32_t m_pipeline_layout_index_offset = 16u;
    static constexpr std::uint32_t m_pipeline_kind_offset = 20u;
    static constexpr std::uint32_t m_pipeline_vertex_blob_offset = 24u;
    static constexpr std::uint32_t m_pipeline_fragment_blob_offset = 28u;
    static constexpr std::uint32_t m_pipeline_compute_blob_offset = 32u;
    static constexpr std::uint32_t m_pipeline_topology_offset = 36u;
    static constexpr std::uint32_t m_pipeline_cull_mode_offset = 40u;
    static constexpr std::uint32_t m_pipeline_front_face_offset = 44u;
    static constexpr std::uint32_t m_pipeline_depth_test_offset = 48u;
    static constexpr std::uint32_t m_pipeline_depth_write_offset = 52u;
    static constexpr std::uint32_t m_pipeline_depth_compare_offset = 56u;
    static constexpr std::uint32_t m_pipeline_sample_count_offset = 60u;
    static constexpr std::uint32_t m_pipeline_color_count_offset = 64u;
    static constexpr std::uint32_t m_pipeline_depth_format_offset = 68u;
    static constexpr std::uint32_t m_pipeline_stencil_format_offset = 72u;
    static constexpr std::uint32_t m_pipeline_dynamic_state_mask_offset = 76u;
    static constexpr std::uint32_t m_pipeline_color_formats_offset = 80u;
    static constexpr std::uint32_t m_pipeline_blend_modes_offset = 112u;
    static constexpr std::uint32_t m_pipeline_vertex_interface_offset = 144u;
    static constexpr std::uint32_t m_pipeline_reserved_offset = 148u;

    static constexpr std::uint32_t m_shader_blob_blob_offset_offset = 0u;
    static constexpr std::uint32_t m_shader_blob_byte_count_offset = 8u;
    static constexpr std::uint32_t m_shader_blob_content_version_offset = 16u;
    static constexpr std::uint32_t m_shader_blob_stage_offset = 24u;
    static constexpr std::uint32_t m_shader_blob_reserved_offset = 28u;

    static constexpr std::uint32_t m_runtime_create_instance_handle_offset = 0u;
    static constexpr std::uint32_t m_runtime_create_physical_device_offset = 8u;
    static constexpr std::uint32_t m_runtime_create_logical_device_offset = 16u;
    static constexpr std::uint32_t m_runtime_create_graphics_queue_offset = 24u;
    static constexpr std::uint32_t m_runtime_create_present_queue_offset = 32u;
    static constexpr std::uint32_t m_runtime_create_surface_offset = 40u;
    static constexpr std::uint32_t m_runtime_create_device_generation_offset = 48u;
    static constexpr std::uint32_t m_runtime_create_host_owner_generation_offset = 56u;
    static constexpr std::uint32_t m_runtime_create_graphics_queue_family_offset = 64u;
    static constexpr std::uint32_t m_runtime_create_present_queue_family_offset = 68u;
    static constexpr std::uint32_t m_runtime_create_worker_count_offset = 72u;
    static constexpr std::uint32_t m_runtime_create_queue_capacity_offset = 76u;
    static constexpr std::uint32_t m_runtime_create_frames_in_flight_offset = 80u;
    static constexpr std::uint32_t m_runtime_create_api_version_offset = 84u;
    static constexpr std::uint32_t m_runtime_create_maximum_tasks_offset = 88u;
    static constexpr std::uint32_t m_runtime_create_maximum_input_bytes_offset = 96u;
    static constexpr std::uint32_t m_runtime_create_maximum_resource_count_offset = 104u;
    static constexpr std::uint32_t m_runtime_create_capability_mask_offset = 112u;
    static constexpr std::uint32_t m_runtime_create_shutdown_timeout_offset = 120u;

    static constexpr std::uint32_t m_runtime_limits_first_offset = 0u;
    static constexpr std::uint32_t m_runtime_limits_maximum_receipt_count_offset = 96u;
    static constexpr std::uint32_t m_runtime_limits_maximum_descriptor_count_offset = 104u;
    static constexpr std::uint32_t m_runtime_limits_maximum_barrier_count_offset = 112u;
    static constexpr std::uint32_t m_runtime_limits_reserved_offset = 120u;

    static constexpr std::uint32_t m_render_task_identifier_offset = 0u;
    static constexpr std::uint32_t m_render_task_pass_identifier_offset = 8u;
    static constexpr std::uint32_t m_render_task_batch_identifier_offset = 16u;
    static constexpr std::uint32_t m_render_task_execution_order_key_offset = 24u;
    static constexpr std::uint32_t m_render_task_scope_identifier_offset = 32u;
    static constexpr std::uint32_t m_render_task_command_stream_index_offset = 40u;
    static constexpr std::uint32_t m_render_task_kind_offset = 44u;
    static constexpr std::uint32_t m_render_task_first_use_offset = 48u;
    static constexpr std::uint32_t m_render_task_use_count_offset = 52u;
    static constexpr std::uint32_t m_render_task_first_dependency_offset = 56u;
    static constexpr std::uint32_t m_render_task_dependency_count_offset = 60u;
    static constexpr std::uint32_t m_render_task_flags_offset = 64u;
    static constexpr std::uint32_t m_render_task_first_upload_offset = 68u;
    static constexpr std::uint32_t m_render_task_upload_count_offset = 72u;
    static constexpr std::uint32_t m_render_task_reserved_offset = 76u;

    static constexpr std::uint32_t m_submission_batch_identifier_offset = 0u;
    static constexpr std::uint32_t m_submission_batch_pass_identifier_offset = 8u;
    static constexpr std::uint32_t m_submission_batch_stable_order_index_offset = 16u;
    static constexpr std::uint32_t m_submission_batch_first_task_offset = 20u;
    static constexpr std::uint32_t m_submission_batch_task_count_offset = 24u;
    static constexpr std::uint32_t m_submission_batch_first_predecessor_offset = 28u;
    static constexpr std::uint32_t m_submission_batch_predecessor_count_offset = 32u;
    static constexpr std::uint32_t m_submission_batch_first_use_offset = 36u;
    static constexpr std::uint32_t m_submission_batch_use_count_offset = 40u;
    static constexpr std::uint32_t m_submission_batch_flags_offset = 44u;
    static constexpr std::uint32_t m_submission_batch_reserved_offset = 48u;

    static constexpr std::uint32_t m_execution_dependency_ticket_offset = 0u;
    static constexpr std::uint32_t m_execution_dependency_predecessor_batch_offset = 8u;
    static constexpr std::uint32_t m_execution_dependency_dependent_batch_offset = 16u;

    static constexpr std::uint32_t m_command_stream_blob_offset_offset = 0u;
    static constexpr std::uint32_t m_command_stream_byte_count_offset = 8u;

    static constexpr std::uint32_t m_resource_slot_handle_offset = 0u;
    static constexpr std::uint32_t m_resource_slot_range_offset = 32u;
    static constexpr std::uint32_t m_resource_slot_view_format_offset = 72u;
    static constexpr std::uint32_t m_resource_slot_view_kind_offset = 76u;
    static constexpr std::uint32_t m_resource_slot_table_entry_offset = 80u;
    static constexpr std::uint32_t m_resource_slot_reserved_offset = 88u;

    static constexpr std::uint32_t m_slot_selection_identifier_offset = 0u;
    static constexpr std::uint32_t m_slot_plan_identifier_offset = 8u;

    static constexpr std::uint32_t m_readback_request_name_offset_offset = 0u;
    static constexpr std::uint32_t m_readback_request_name_byte_count_offset = 8u;
    static constexpr std::uint32_t m_readback_request_name_reserved_offset = 12u;
    static constexpr std::uint32_t m_readback_request_byte_offset_offset = 16u;
    static constexpr std::uint32_t m_readback_request_byte_count_offset = 24u;
    static constexpr std::uint32_t m_readback_request_reserved_offset = 28u;

    static constexpr std::uint32_t m_output_name_maximum_byte_count = 256u;

    static constexpr std::uint32_t m_response_magic = 0x4F524542u; // "BERO" little-endian
    static constexpr std::uint32_t m_response_header_byte_size = 96u;
    static constexpr std::uint64_t m_no_error_byte_offset = 0xFFFFFFFFFFFFFFFFull;

    static constexpr std::uint32_t m_operation_status_success = 0u;
    static constexpr std::uint32_t m_operation_status_invalid_argument = 1u;
    static constexpr std::uint32_t m_operation_status_unsupported_version = 2u;
    static constexpr std::uint32_t m_operation_status_stale_handle = 3u;
    static constexpr std::uint32_t m_operation_status_budget_exceeded = 4u;
    static constexpr std::uint32_t m_operation_status_operation_failed = 5u;
    static constexpr std::uint32_t m_operation_status_buffer_too_small = 6u;
    static constexpr std::uint32_t m_operation_status_not_ready = 7u;
    static constexpr std::uint32_t m_operation_status_device_lost = 8u;
    static constexpr std::uint32_t m_operation_status_internal_failure = 9u;

    static constexpr std::uint32_t m_section_resolved_resources = 100u;
    static constexpr std::uint32_t m_section_resolved_materials = 101u;
    static constexpr std::uint32_t m_section_execution_progress = 102u;
    static constexpr std::uint32_t m_section_submission_receipts = 103u;
    static constexpr std::uint32_t m_section_submitted_resource_uses = 104u;
    static constexpr std::uint32_t m_section_failure_context = 105u;
    static constexpr std::uint32_t m_section_detail_text = 106u;
    static constexpr std::uint32_t m_section_presentation_outcome = 107u;
    static constexpr std::uint32_t m_section_device_capabilities = 108u;
    static constexpr std::uint32_t m_section_format_capabilities = 109u;

    static constexpr std::uint32_t m_execution_progress_stride = 64u;
    static constexpr std::uint32_t m_failure_context_stride = 64u;
    static constexpr std::uint32_t m_resolved_resource_stride = 112u;
    static constexpr std::uint32_t m_resolved_material_stride = 48u;
    static constexpr std::uint32_t m_submission_receipt_stride = 96u;
    static constexpr std::uint32_t m_submitted_resource_use_stride = 96u;
    static constexpr std::uint32_t m_presentation_outcome_stride = 32u;
    static constexpr std::uint32_t m_device_capabilities_stride = 128u;
    static constexpr std::uint32_t m_format_capabilities_stride = 32u;

    static constexpr std::uint32_t m_response_magic_offset = 0u;
    static constexpr std::uint32_t m_response_major_version_offset = 4u;
    static constexpr std::uint32_t m_response_minor_version_offset = 6u;
    static constexpr std::uint32_t m_response_header_byte_size_offset = 8u;
    static constexpr std::uint32_t m_response_operation_status_offset = 12u;
    static constexpr std::uint32_t m_response_total_byte_size_offset = 16u;
    static constexpr std::uint32_t m_response_request_sequence_offset = 24u;
    static constexpr std::uint32_t m_response_runtime_token_offset = 32u;
    static constexpr std::uint32_t m_response_subject_token_offset = 40u;
    static constexpr std::uint32_t m_response_error_code_offset = 48u;
    static constexpr std::uint32_t m_response_native_result_offset = 52u;
    static constexpr std::uint32_t m_response_error_byte_offset_offset = 56u;
    static constexpr std::uint32_t m_response_directory_offset_offset = 64u;
    static constexpr std::uint32_t m_response_section_count_offset = 72u;
    static constexpr std::uint32_t m_response_execution_state_offset = 76u;
    static constexpr std::uint32_t m_response_last_receipt_sequence_offset = 80u;
    static constexpr std::uint32_t m_response_flags_offset = 88u;

    static constexpr std::uint32_t m_execution_progress_state_offset = 0u;
    static constexpr std::uint32_t m_execution_progress_recorded_count_offset = 4u;
    static constexpr std::uint32_t m_execution_progress_terminal_count_offset = 8u;
    static constexpr std::uint32_t m_execution_progress_total_count_offset = 12u;
    static constexpr std::uint32_t m_execution_progress_first_receipt_offset = 16u;
    static constexpr std::uint32_t m_execution_progress_last_receipt_offset = 24u;
    static constexpr std::uint32_t m_execution_progress_returned_count_offset = 32u;
    static constexpr std::uint32_t m_execution_progress_required_bytes_offset = 36u;
    static constexpr std::uint32_t m_execution_progress_flags_offset = 40u;
    static constexpr std::uint32_t m_execution_progress_reserved_offset = 48u;

    static constexpr std::uint32_t m_failure_context_error_code_offset = 0u;
    static constexpr std::uint32_t m_failure_context_phase_offset = 4u;
    static constexpr std::uint32_t m_failure_context_pass_identifier_offset = 8u;
    static constexpr std::uint32_t m_failure_context_command_index_offset = 16u;
    static constexpr std::uint32_t m_failure_context_native_result_offset = 24u;
    static constexpr std::uint32_t m_failure_context_reserved_offset = 28u;
    static constexpr std::uint32_t m_failure_context_resource_handle_offset = 32u;

    static constexpr std::uint32_t m_detail_text_maximum_byte_count = 4096u;
    static constexpr std::uint32_t m_operation_name_maximum_byte_count = 128u;

    static constexpr std::uint32_t m_device_capabilities_device_generation_offset = 0u;
    static constexpr std::uint32_t m_device_capabilities_graphics_queue_offset = 8u;
    static constexpr std::uint32_t m_device_capabilities_maximum_image_dimension_offset = 12u;
    static constexpr std::uint32_t m_device_capabilities_queue_operation_bits_offset = 16u;
    static constexpr std::uint32_t m_device_capabilities_maximum_color_attachments_offset = 24u;
    static constexpr std::uint32_t m_device_capabilities_reserved_low_offset = 28u;
    static constexpr std::uint32_t m_device_capabilities_maximum_storage_range_offset = 32u;
    static constexpr std::uint32_t m_device_capabilities_uniform_alignment_offset = 40u;
    static constexpr std::uint32_t m_device_capabilities_storage_alignment_offset = 48u;
    static constexpr std::uint32_t m_device_capabilities_feature_mask_offset = 56u;
    static constexpr std::uint32_t m_device_capabilities_first_format_offset = 64u;
    static constexpr std::uint32_t m_device_capabilities_format_count_offset = 68u;
    static constexpr std::uint32_t m_device_capabilities_reserved_high_offset = 72u;

    static constexpr std::uint32_t m_format_capabilities_format_code_offset = 0u;
    static constexpr std::uint32_t m_format_capabilities_sample_bits_offset = 4u;
    static constexpr std::uint32_t m_format_capabilities_usage_bits_offset = 8u;
    static constexpr std::uint32_t m_format_capabilities_filterable_offset = 16u;
    static constexpr std::uint32_t m_format_capabilities_comparison_sampled_offset = 20u;
    static constexpr std::uint32_t m_format_capabilities_reserved_offset = 24u;

    static constexpr std::uint32_t m_resolved_resource_handle_offset = 0u;
    static constexpr std::uint32_t m_resolved_resource_range_offset = 32u;
    static constexpr std::uint32_t m_resolved_resource_backing_identifier_offset = 72u;
    static constexpr std::uint32_t m_resolved_resource_backing_generation_offset = 80u;
    static constexpr std::uint32_t m_resolved_resource_capability_mask_offset = 88u;
    static constexpr std::uint32_t m_resolved_resource_table_entry_offset = 96u;
    static constexpr std::uint32_t m_resolved_resource_reserved_offset = 104u;

    static constexpr std::uint32_t m_resolved_material_selection_offset = 0u;
    static constexpr std::uint32_t m_resolved_material_binding_plan_offset = 8u;
    static constexpr std::uint32_t m_resolved_material_pipeline_identifier_offset = 16u;
    static constexpr std::uint32_t m_resolved_material_parameter_entry_offset = 24u;
    static constexpr std::uint32_t m_resolved_material_interface_version_offset = 32u;
    static constexpr std::uint32_t m_resolved_material_binding_index_offset = 40u;
    static constexpr std::uint32_t m_resolved_material_reserved_offset = 44u;

    static constexpr std::uint32_t m_submission_receipt_sequence_offset = 0u;
    static constexpr std::uint32_t m_submission_receipt_batch_identifier_offset = 8u;
    static constexpr std::uint32_t m_submission_receipt_completion_token_offset = 16u;
    static constexpr std::uint32_t m_submission_receipt_execution_identity_offset = 40u;
    static constexpr std::uint32_t m_submission_receipt_first_use_offset = 72u;
    static constexpr std::uint32_t m_submission_receipt_use_count_offset = 76u;
    static constexpr std::uint32_t m_submission_receipt_reserved_offset = 80u;

    static constexpr std::uint32_t m_submitted_use_handle_offset = 0u;
    static constexpr std::uint32_t m_submitted_use_range_offset = 32u;
    static constexpr std::uint32_t m_submitted_use_access_mode_offset = 72u;
    static constexpr std::uint32_t m_submitted_use_reserved_offset = 76u;
    static constexpr std::uint32_t m_submitted_use_backing_identifier_offset = 80u;
    static constexpr std::uint32_t m_submitted_use_backing_generation_offset = 88u;

    static constexpr std::uint32_t m_presentation_outcome_state_offset = 0u;
    static constexpr std::uint32_t m_presentation_outcome_submission_accepted_offset = 4u;
    static constexpr std::uint32_t m_presentation_outcome_present_result_offset = 8u;
    static constexpr std::uint32_t m_presentation_outcome_submit_result_offset = 12u;
    static constexpr std::uint32_t m_presentation_outcome_host_generation_offset = 16u;
    static constexpr std::uint32_t m_presentation_outcome_frame_sequence_offset = 24u;
};

} // namespace BarriEww::Rendering::Interoperability
