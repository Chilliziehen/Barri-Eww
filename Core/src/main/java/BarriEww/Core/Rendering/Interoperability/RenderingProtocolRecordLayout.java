package BarriEww.Core.Rendering.Interoperability;

/**
 * @note ThreadSafety: Immutable constant table; safe to share across threads.
 * Fixed strides and field offsets of the 0.2 rendering request records. Every offset is relative
 * to the start of one record row; the constants mirror the tables of the protocol design and are
 * the single source both the writer and the layout tests read.
 */
public final class RenderingProtocolRecordLayout {
    /** Byte size of one ExecutionIdentity32 nested record. */
    public static final int m_execution_identity_byte_size = 32;
    /** Byte size of one ResourceHandle32 nested record. */
    public static final int m_resource_handle_byte_size = 32;
    /** Byte size of one ResourceRange40 nested record. */
    public static final int m_resource_range_byte_size = 40;
    /** Byte size of one CompletionToken24 nested record. */
    public static final int m_completion_token_byte_size = 24;

    /** Stride of the PLANNED_PASSES section. */
    public static final int m_planned_pass_stride = 64;
    /** Stride of the RENDERING_SCOPES section. */
    public static final int m_rendering_scope_stride = 48;
    /** Stride of the PASS_ATTACHMENTS section. */
    public static final int m_pass_attachment_stride = 128;
    /** Stride of the PLANNED_RESOURCE_USES section. */
    public static final int m_planned_resource_use_stride = 128;
    /** Stride of the SYNCHRONIZATION_REQUIREMENTS section. */
    public static final int m_synchronization_requirement_stride = 128;
    /** Stride of the GRAPH_OUTPUTS section. */
    public static final int m_graph_output_stride = 96;
    /** Stride of the RESOURCE_LIFETIMES section. */
    public static final int m_resource_lifetime_stride = 64;
    /** Stride of the IDENTIFIERS section. */
    public static final int m_identifier_stride = 8;

    /** Offset of the pass identity inside a planned pass row. */
    public static final int m_planned_pass_identifier_offset = 0;
    /** Offset of the definition order inside a planned pass row. */
    public static final int m_planned_pass_stable_order_index_offset = 8;
    /** Offset of the execution domain inside a planned pass row. */
    public static final int m_planned_pass_domain_offset = 12;
    /** Offset of the flag word inside a planned pass row. */
    public static final int m_planned_pass_flags_offset = 16;
    /** Offset of the first rendering scope index inside a planned pass row. */
    public static final int m_planned_pass_first_scope_offset = 20;
    /** Offset of the first resource use index inside a planned pass row. */
    public static final int m_planned_pass_first_use_offset = 24;
    /** Offset of the resource use count inside a planned pass row. */
    public static final int m_planned_pass_use_count_offset = 28;
    /** Offset of the first predecessor identifier index inside a planned pass row. */
    public static final int m_planned_pass_first_predecessor_offset = 32;
    /** Offset of the predecessor count inside a planned pass row. */
    public static final int m_planned_pass_predecessor_count_offset = 36;
    /** Offset of the first synchronization index inside a planned pass row. */
    public static final int m_planned_pass_first_synchronization_offset = 40;
    /** Offset of the synchronization count inside a planned pass row. */
    public static final int m_planned_pass_synchronization_count_offset = 44;
    /** Offset of the topological order inside a planned pass row. */
    public static final int m_planned_pass_execution_order_index_offset = 48;
    /** Offset of the rendering scope count inside a planned pass row. */
    public static final int m_planned_pass_scope_count_offset = 52;
    /** Offset of the reserved words inside a planned pass row. */
    public static final int m_planned_pass_reserved_offset = 56;

    /** Offset of the pass identity inside a rendering scope row. */
    public static final int m_rendering_scope_pass_identifier_offset = 0;
    /** Offset of the scope identity inside a rendering scope row. */
    public static final int m_rendering_scope_identifier_offset = 8;
    /** Offset of the render area x origin inside a rendering scope row. */
    public static final int m_rendering_scope_area_x_offset = 16;
    /** Offset of the render area y origin inside a rendering scope row. */
    public static final int m_rendering_scope_area_y_offset = 20;
    /** Offset of the render area width inside a rendering scope row. */
    public static final int m_rendering_scope_area_width_offset = 24;
    /** Offset of the render area height inside a rendering scope row. */
    public static final int m_rendering_scope_area_height_offset = 28;
    /** Offset of the first attachment index inside a rendering scope row. */
    public static final int m_rendering_scope_first_attachment_offset = 32;
    /** Offset of the attachment count inside a rendering scope row. */
    public static final int m_rendering_scope_attachment_count_offset = 36;
    /** Offset of the flag word inside a rendering scope row. */
    public static final int m_rendering_scope_flags_offset = 40;
    /** Offset of the reserved words inside a rendering scope row. */
    public static final int m_rendering_scope_reserved_offset = 44;

    /** Offset of the pass identity inside a pass attachment row. */
    public static final int m_pass_attachment_pass_identifier_offset = 0;
    /** Offset of the resource handle inside a pass attachment row. */
    public static final int m_pass_attachment_handle_offset = 8;
    /** Offset of the resource range inside a pass attachment row. */
    public static final int m_pass_attachment_range_offset = 40;
    /** Offset of the attachment slot inside a pass attachment row. */
    public static final int m_pass_attachment_slot_offset = 80;
    /** Offset of the load policy inside a pass attachment row. */
    public static final int m_pass_attachment_load_policy_offset = 84;
    /** Offset of the store policy inside a pass attachment row. */
    public static final int m_pass_attachment_store_policy_offset = 88;
    /** Offset of the write coverage inside a pass attachment row. */
    public static final int m_pass_attachment_write_coverage_offset = 92;
    /** Offset of the first clear value inside a pass attachment row. */
    public static final int m_pass_attachment_clear_values_offset = 96;
    /** Offset of the rendering scope identity inside a pass attachment row. */
    public static final int m_pass_attachment_scope_identifier_offset = 112;
    /** Offset of the stencil clear value inside a pass attachment row. */
    public static final int m_pass_attachment_clear_stencil_offset = 120;
    /** Offset of the flag word inside a pass attachment row. */
    public static final int m_pass_attachment_flags_offset = 124;

    /** Offset of the pass identity inside a planned resource use row. */
    public static final int m_planned_use_pass_identifier_offset = 0;
    /** Offset of the resource handle inside a planned resource use row. */
    public static final int m_planned_use_handle_offset = 8;
    /** Offset of the resource range inside a planned resource use row. */
    public static final int m_planned_use_range_offset = 40;
    /** Offset of the access mode inside a planned resource use row. */
    public static final int m_planned_use_access_mode_offset = 80;
    /** Offset of the initialization action inside a planned resource use row. */
    public static final int m_planned_use_initialization_action_offset = 84;
    /** Offset of the write coverage inside a planned resource use row. */
    public static final int m_planned_use_write_coverage_offset = 88;
    /** Offset of the store policy inside a planned resource use row. */
    public static final int m_planned_use_store_policy_offset = 92;
    /** Offset of the read usage mask inside a planned resource use row. */
    public static final int m_planned_use_read_usage_mask_offset = 96;
    /** Offset of the write usage mask inside a planned resource use row. */
    public static final int m_planned_use_write_usage_mask_offset = 104;
    /** Offset of the reserved words inside a planned resource use row. */
    public static final int m_planned_use_reserved_offset = 112;

    /** Offset of the source pass identity inside a synchronization row. */
    public static final int m_synchronization_source_pass_offset = 0;
    /** Offset of the destination pass identity inside a synchronization row. */
    public static final int m_synchronization_destination_pass_offset = 8;
    /** Offset of the resource handle inside a synchronization row. */
    public static final int m_synchronization_handle_offset = 16;
    /** Offset of the resource range inside a synchronization row. */
    public static final int m_synchronization_range_offset = 48;
    /** Offset of the source usage mask inside a synchronization row. */
    public static final int m_synchronization_source_usage_mask_offset = 88;
    /** Offset of the destination usage mask inside a synchronization row. */
    public static final int m_synchronization_destination_usage_mask_offset = 96;
    /** Offset of the hazard mask inside a synchronization row. */
    public static final int m_synchronization_hazard_mask_offset = 104;
    /** Offset of the reserved words inside a synchronization row. */
    public static final int m_synchronization_reserved_offset = 108;

    /** Offset of the resource handle inside a graph output row. */
    public static final int m_graph_output_handle_offset = 0;
    /** Offset of the resource range inside a graph output row. */
    public static final int m_graph_output_range_offset = 32;
    /** Offset of the output name offset inside a graph output row. */
    public static final int m_graph_output_name_offset = 72;
    /** Offset of the output name byte count inside a graph output row. */
    public static final int m_graph_output_name_byte_count_offset = 80;
    /** Offset of the output kind inside a graph output row. */
    public static final int m_graph_output_kind_offset = 84;
    /** Offset of the required final usage inside a graph output row. */
    public static final int m_graph_output_final_usage_offset = 88;
    /** Offset of the reserved words inside a graph output row. */
    public static final int m_graph_output_reserved_offset = 92;

    /** Offset of the resource handle inside a resource lifetime row. */
    public static final int m_resource_lifetime_handle_offset = 0;
    /** Offset of the first execution order index inside a resource lifetime row. */
    public static final int m_resource_lifetime_first_index_offset = 32;
    /** Offset of the last execution order index inside a resource lifetime row. */
    public static final int m_resource_lifetime_last_index_offset = 36;
    /** Offset of the required usage mask inside a resource lifetime row. */
    public static final int m_resource_lifetime_required_usage_mask_offset = 40;
    /** Offset of the flag word inside a resource lifetime row. */
    public static final int m_resource_lifetime_flags_offset = 48;
    /** Offset of the reserved words inside a resource lifetime row. */
    public static final int m_resource_lifetime_reserved_offset = 52;

    /** Offset of the registry identity inside a resource handle record. */
    public static final int m_resource_handle_registry_offset = 0;
    /** Offset of the slot index inside a resource handle record. */
    public static final int m_resource_handle_slot_offset = 8;
    /** Offset of the resource kind inside a resource handle record. */
    public static final int m_resource_handle_kind_offset = 12;
    /** Offset of the slot generation inside a resource handle record. */
    public static final int m_resource_handle_generation_offset = 16;
    /** Offset of the reserved words inside a resource handle record. */
    public static final int m_resource_handle_reserved_offset = 24;

    /** Offset of the range kind inside a resource range record. */
    public static final int m_resource_range_kind_offset = 0;
    /** Offset of the aspect mask inside a resource range record. */
    public static final int m_resource_range_aspect_mask_offset = 4;
    /** Offset of the base mip level inside a resource range record. */
    public static final int m_resource_range_base_mip_offset = 8;
    /** Offset of the mip level count inside a resource range record. */
    public static final int m_resource_range_mip_count_offset = 12;
    /** Offset of the base array layer inside a resource range record. */
    public static final int m_resource_range_base_layer_offset = 16;
    /** Offset of the array layer count inside a resource range record. */
    public static final int m_resource_range_layer_count_offset = 20;
    /** Offset of the byte offset inside a resource range record. */
    public static final int m_resource_range_byte_offset_offset = 24;
    /** Offset of the byte length inside a resource range record. */
    public static final int m_resource_range_byte_length_offset = 32;

    /** Offset of the device generation inside a completion token record. */
    public static final int m_completion_token_device_generation_offset = 0;
    /** Offset of the queue identifier inside a completion token record. */
    public static final int m_completion_token_queue_identifier_offset = 8;
    /** Offset of the reserved words inside a completion token record. */
    public static final int m_completion_token_reserved_offset = 12;
    /** Offset of the submission sequence inside a completion token record. */
    public static final int m_completion_token_submission_sequence_offset = 16;

    /** Stride of the RESOURCE_REQUESTS section. */
    public static final int m_resource_request_stride = 96;
    /** Stride of the IMAGE_DESCRIPTIONS section. */
    public static final int m_image_description_stride = 64;
    /** Stride of the BUFFER_DESCRIPTIONS section. */
    public static final int m_buffer_description_stride = 32;
    /** Stride of the RESOURCE_UPLOADS section. */
    public static final int m_resource_upload_stride = 128;

    /** Offset of the resource handle inside a resource request row. */
    public static final int m_resource_request_handle_offset = 0;
    /** Offset of the description revision inside a resource request row. */
    public static final int m_resource_request_description_revision_offset = 32;
    /** Offset of the content version inside a resource request row. */
    public static final int m_resource_request_content_version_offset = 40;
    /** Offset of the description kind inside a resource request row. */
    public static final int m_resource_request_description_kind_offset = 48;
    /** Offset of the ownership inside a resource request row. */
    public static final int m_resource_request_ownership_offset = 52;
    /** Offset of the description index inside a resource request row. */
    public static final int m_resource_request_description_index_offset = 56;
    /** Offset of the first initial range index inside a resource request row. */
    public static final int m_resource_request_first_range_offset = 64;
    /** Offset of the initial range count inside a resource request row. */
    public static final int m_resource_request_range_count_offset = 68;
    /** Offset of the first producer completion index inside a resource request row. */
    public static final int m_resource_request_first_completion_offset = 72;
    /** Offset of the producer completion count inside a resource request row. */
    public static final int m_resource_request_completion_count_offset = 76;
    /** Offset of the external registration token inside a resource request row. */
    public static final int m_resource_request_external_token_offset = 80;
    /** Offset of the reserved words inside a resource request row. */
    public static final int m_resource_request_reserved_offset = 88;

    /** Offset of the image format inside an image description row. */
    public static final int m_image_description_format_offset = 0;
    /** Offset of the image width inside an image description row. */
    public static final int m_image_description_width_offset = 4;
    /** Offset of the image height inside an image description row. */
    public static final int m_image_description_height_offset = 8;
    /** Offset of the image depth inside an image description row. */
    public static final int m_image_description_depth_offset = 12;
    /** Offset of the mipmap level count inside an image description row. */
    public static final int m_image_description_mip_count_offset = 16;
    /** Offset of the array layer count inside an image description row. */
    public static final int m_image_description_layer_count_offset = 20;
    /** Offset of the sample count inside an image description row. */
    public static final int m_image_description_sample_count_offset = 24;
    /** Offset of the image dimension inside an image description row. */
    public static final int m_image_description_dimension_offset = 28;
    /** Offset of the usage mask inside an image description row. */
    public static final int m_image_description_usage_mask_offset = 32;
    /** Offset of the reserved words inside an image description row. */
    public static final int m_image_description_reserved_offset = 40;

    /** Offset of the buffer byte size inside a buffer description row. */
    public static final int m_buffer_description_byte_size_offset = 0;
    /** Offset of the buffer alignment inside a buffer description row. */
    public static final int m_buffer_description_alignment_offset = 8;
    /** Offset of the usage mask inside a buffer description row. */
    public static final int m_buffer_description_usage_mask_offset = 16;
    /** Offset of the memory kind inside a buffer description row. */
    public static final int m_buffer_description_memory_kind_offset = 24;
    /** Offset of the reserved words inside a buffer description row. */
    public static final int m_buffer_description_reserved_offset = 28;

    /** Offset of the target handle inside a resource upload row. */
    public static final int m_resource_upload_target_handle_offset = 0;
    /** Offset of the target range inside a resource upload row. */
    public static final int m_resource_upload_target_range_offset = 32;
    /** Offset of the upload kind inside a resource upload row. */
    public static final int m_resource_upload_kind_offset = 72;
    /** Offset of the reserved words inside a resource upload row. */
    public static final int m_resource_upload_reserved_offset = 76;
    /** Offset of the blob offset inside a resource upload row. */
    public static final int m_resource_upload_blob_offset_offset = 80;
    /** Offset of the byte count inside a resource upload row. */
    public static final int m_resource_upload_byte_count_offset = 88;
    /** Offset of the row pitch inside a resource upload row. */
    public static final int m_resource_upload_row_pitch_offset = 96;
    /** Offset of the image pitch inside a resource upload row. */
    public static final int m_resource_upload_image_pitch_offset = 104;
    /** Offset of the declared pass identity inside a resource upload row. */
    public static final int m_resource_upload_declared_pass_offset = 112;
    /** Offset of the upload identity inside a resource upload row. */
    public static final int m_resource_upload_identifier_offset = 120;

    /** Stride of the MATERIAL_REQUESTS section. */
    public static final int m_material_request_stride = 128;
    /** Stride of the MATERIAL_TEXTURES section. */
    public static final int m_material_texture_stride = 96;
    /** Stride of the SAMPLERS section. */
    public static final int m_sampler_stride = 64;
    /** Stride of the BINDING_LAYOUTS section. */
    public static final int m_binding_layout_stride = 32;
    /** Stride of the LAYOUT_BINDINGS section. */
    public static final int m_layout_binding_stride = 32;
    /** Stride of the PIPELINES section. */
    public static final int m_pipeline_stride = 160;
    /** Stride of the SHADER_BLOBS section. */
    public static final int m_shader_blob_stride = 32;

    /** Offset of the selection identity inside a material request row. */
    public static final int m_material_request_selection_offset = 0;
    /** Offset of the parameter handle inside a material request row. */
    public static final int m_material_request_parameter_handle_offset = 8;
    /** Offset of the parameter range inside a material request row. */
    public static final int m_material_request_parameter_range_offset = 40;
    /** Offset of the shader version inside a material request row. */
    public static final int m_material_request_shader_version_offset = 80;
    /** Offset of the interface version inside a material request row. */
    public static final int m_material_request_interface_version_offset = 88;
    /** Offset of the first texture index inside a material request row. */
    public static final int m_material_request_first_texture_offset = 96;
    /** Offset of the texture count inside a material request row. */
    public static final int m_material_request_texture_count_offset = 100;
    /** Offset of the binding layout index inside a material request row. */
    public static final int m_material_request_binding_layout_index_offset = 104;
    /** Offset of the pipeline index inside a material request row. */
    public static final int m_material_request_pipeline_index_offset = 108;
    /** Offset of the reserved words inside a material request row. */
    public static final int m_material_request_reserved_offset = 112;

    /** Offset of the channel identity inside a material texture row. */
    public static final int m_material_texture_channel_offset = 0;
    /** Offset of the texture handle inside a material texture row. */
    public static final int m_material_texture_handle_offset = 8;
    /** Offset of the texture range inside a material texture row. */
    public static final int m_material_texture_range_offset = 40;
    /** Offset of the sampler index inside a material texture row. */
    public static final int m_material_texture_sampler_index_offset = 80;
    /** Offset of the layout binding number inside a material texture row. */
    public static final int m_material_texture_layout_binding_offset = 84;
    /** Offset of the view kind inside a material texture row. */
    public static final int m_material_texture_view_kind_offset = 88;
    /** Offset of the element index inside a material texture row. */
    public static final int m_material_texture_element_index_offset = 92;

    /** Offset of the minification filter inside a sampler row. */
    public static final int m_sampler_min_filter_offset = 0;
    /** Offset of the magnification filter inside a sampler row. */
    public static final int m_sampler_mag_filter_offset = 4;
    /** Offset of the mipmap mode inside a sampler row. */
    public static final int m_sampler_mipmap_mode_offset = 8;
    /** Offset of the horizontal address mode inside a sampler row. */
    public static final int m_sampler_address_u_offset = 12;
    /** Offset of the vertical address mode inside a sampler row. */
    public static final int m_sampler_address_v_offset = 16;
    /** Offset of the depth address mode inside a sampler row. */
    public static final int m_sampler_address_w_offset = 20;
    /** Offset of the comparison switch inside a sampler row. */
    public static final int m_sampler_compare_enabled_offset = 24;
    /** Offset of the comparison operation inside a sampler row. */
    public static final int m_sampler_compare_operation_offset = 28;
    /** Offset of the minimum level of detail inside a sampler row. */
    public static final int m_sampler_minimum_level_offset = 32;
    /** Offset of the maximum level of detail inside a sampler row. */
    public static final int m_sampler_maximum_level_offset = 36;
    /** Offset of the level of detail bias inside a sampler row. */
    public static final int m_sampler_level_bias_offset = 40;
    /** Offset of the maximum anisotropy inside a sampler row. */
    public static final int m_sampler_maximum_anisotropy_offset = 44;
    /** Offset of the anisotropy switch inside a sampler row. */
    public static final int m_sampler_anisotropy_enabled_offset = 48;
    /** Offset of the border colour inside a sampler row. */
    public static final int m_sampler_border_color_offset = 52;
    /** Offset of the reserved words inside a sampler row. */
    public static final int m_sampler_reserved_offset = 56;

    /** Offset of the layout identity inside a binding layout row. */
    public static final int m_binding_layout_identifier_offset = 0;
    /** Offset of the interface version inside a binding layout row. */
    public static final int m_binding_layout_interface_version_offset = 8;
    /** Offset of the first binding index inside a binding layout row. */
    public static final int m_binding_layout_first_binding_offset = 16;
    /** Offset of the binding count inside a binding layout row. */
    public static final int m_binding_layout_binding_count_offset = 20;
    /** Offset of the push constant byte count inside a binding layout row. */
    public static final int m_binding_layout_push_constant_size_offset = 24;
    /** Offset of the push constant stage mask inside a binding layout row. */
    public static final int m_binding_layout_push_constant_stage_mask_offset = 28;

    /** Offset of the set number inside a layout binding row. */
    public static final int m_layout_binding_set_offset = 0;
    /** Offset of the binding number inside a layout binding row. */
    public static final int m_layout_binding_binding_offset = 4;
    /** Offset of the descriptor kind inside a layout binding row. */
    public static final int m_layout_binding_descriptor_kind_offset = 8;
    /** Offset of the descriptor count inside a layout binding row. */
    public static final int m_layout_binding_descriptor_count_offset = 12;
    /** Offset of the stage mask inside a layout binding row. */
    public static final int m_layout_binding_stage_mask_offset = 16;
    /** Offset of the frequency domain inside a layout binding row. */
    public static final int m_layout_binding_frequency_offset = 20;
    /** Offset of the flag word inside a layout binding row. */
    public static final int m_layout_binding_flags_offset = 24;
    /** Offset of the reserved words inside a layout binding row. */
    public static final int m_layout_binding_reserved_offset = 28;

    /** Offset of the pipeline identity inside a pipeline row. */
    public static final int m_pipeline_identifier_offset = 0;
    /** Offset of the shader version inside a pipeline row. */
    public static final int m_pipeline_shader_version_offset = 8;
    /** Offset of the layout index inside a pipeline row. */
    public static final int m_pipeline_layout_index_offset = 16;
    /** Offset of the pipeline kind inside a pipeline row. */
    public static final int m_pipeline_kind_offset = 20;
    /** Offset of the vertex shader blob index inside a pipeline row. */
    public static final int m_pipeline_vertex_blob_offset = 24;
    /** Offset of the fragment shader blob index inside a pipeline row. */
    public static final int m_pipeline_fragment_blob_offset = 28;
    /** Offset of the compute shader blob index inside a pipeline row. */
    public static final int m_pipeline_compute_blob_offset = 32;
    /** Offset of the primitive topology inside a pipeline row. */
    public static final int m_pipeline_topology_offset = 36;
    /** Offset of the cull mode inside a pipeline row. */
    public static final int m_pipeline_cull_mode_offset = 40;
    /** Offset of the front face inside a pipeline row. */
    public static final int m_pipeline_front_face_offset = 44;
    /** Offset of the depth test switch inside a pipeline row. */
    public static final int m_pipeline_depth_test_offset = 48;
    /** Offset of the depth write switch inside a pipeline row. */
    public static final int m_pipeline_depth_write_offset = 52;
    /** Offset of the depth comparison inside a pipeline row. */
    public static final int m_pipeline_depth_compare_offset = 56;
    /** Offset of the sample count inside a pipeline row. */
    public static final int m_pipeline_sample_count_offset = 60;
    /** Offset of the color attachment count inside a pipeline row. */
    public static final int m_pipeline_color_count_offset = 64;
    /** Offset of the depth format inside a pipeline row. */
    public static final int m_pipeline_depth_format_offset = 68;
    /** Offset of the stencil format inside a pipeline row. */
    public static final int m_pipeline_stencil_format_offset = 72;
    /** Offset of the dynamic state mask inside a pipeline row. */
    public static final int m_pipeline_dynamic_state_mask_offset = 76;
    /** Offset of the color format array inside a pipeline row. */
    public static final int m_pipeline_color_formats_offset = 80;
    /** Offset of the blend mode array inside a pipeline row. */
    public static final int m_pipeline_blend_modes_offset = 112;
    /** Offset of the vertex interface inside a pipeline row. */
    public static final int m_pipeline_vertex_interface_offset = 144;
    /** Offset of the reserved words inside a pipeline row. */
    public static final int m_pipeline_reserved_offset = 148;

    /** Offset of the blob offset inside a shader blob row. */
    public static final int m_shader_blob_blob_offset_offset = 0;
    /** Offset of the byte count inside a shader blob row. */
    public static final int m_shader_blob_byte_count_offset = 8;
    /** Offset of the content version inside a shader blob row. */
    public static final int m_shader_blob_content_version_offset = 16;
    /** Offset of the stage inside a shader blob row. */
    public static final int m_shader_blob_stage_offset = 24;
    /** Offset of the reserved words inside a shader blob row. */
    public static final int m_shader_blob_reserved_offset = 28;

    /** Stride of the RUNTIME_CREATE section. */
    public static final int m_runtime_create_stride = 128;
    /** Stride of the RUNTIME_LIMITS section. */
    public static final int m_runtime_limits_stride = 128;

    /** Offset of the instance handle inside a runtime create row. */
    public static final int m_runtime_create_instance_handle_offset = 0;
    /** Offset of the physical device handle inside a runtime create row. */
    public static final int m_runtime_create_physical_device_offset = 8;
    /** Offset of the logical device handle inside a runtime create row. */
    public static final int m_runtime_create_logical_device_offset = 16;
    /** Offset of the graphics queue handle inside a runtime create row. */
    public static final int m_runtime_create_graphics_queue_offset = 24;
    /** Offset of the present queue handle inside a runtime create row. */
    public static final int m_runtime_create_present_queue_offset = 32;
    /** Offset of the surface handle inside a runtime create row. */
    public static final int m_runtime_create_surface_offset = 40;
    /** Offset of the device generation inside a runtime create row. */
    public static final int m_runtime_create_device_generation_offset = 48;
    /** Offset of the host owner generation inside a runtime create row. */
    public static final int m_runtime_create_host_owner_generation_offset = 56;
    /** Offset of the graphics queue family inside a runtime create row. */
    public static final int m_runtime_create_graphics_queue_family_offset = 64;
    /** Offset of the present queue family inside a runtime create row. */
    public static final int m_runtime_create_present_queue_family_offset = 68;
    /** Offset of the worker count inside a runtime create row. */
    public static final int m_runtime_create_worker_count_offset = 72;
    /** Offset of the queue capacity inside a runtime create row. */
    public static final int m_runtime_create_queue_capacity_offset = 76;
    /** Offset of the frames in flight inside a runtime create row. */
    public static final int m_runtime_create_frames_in_flight_offset = 80;
    /** Offset of the enabled API version inside a runtime create row. */
    public static final int m_runtime_create_api_version_offset = 84;
    /** Offset of the maximum tasks per execution inside a runtime create row. */
    public static final int m_runtime_create_maximum_tasks_offset = 88;
    /** Offset of the maximum input bytes inside a runtime create row. */
    public static final int m_runtime_create_maximum_input_bytes_offset = 96;
    /** Offset of the maximum resource count inside a runtime create row. */
    public static final int m_runtime_create_maximum_resource_count_offset = 104;
    /** Offset of the enabled capability mask inside a runtime create row. */
    public static final int m_runtime_create_capability_mask_offset = 112;
    /** Offset of the shutdown timeout inside a runtime create row. */
    public static final int m_runtime_create_shutdown_timeout_offset = 120;

    /** Offset of the first runtime limit inside a runtime limits row. */
    public static final int m_runtime_limits_first_offset = 0;
    /** Offset of the maximum receipt count inside a runtime limits row. */
    public static final int m_runtime_limits_maximum_receipt_count_offset = 96;
    /** Offset of the maximum descriptor count inside a runtime limits row. */
    public static final int m_runtime_limits_maximum_descriptor_count_offset = 104;
    /** Offset of the maximum barrier count inside a runtime limits row. */
    public static final int m_runtime_limits_maximum_barrier_count_offset = 112;
    /** Offset of the reserved words inside a runtime limits row. */
    public static final int m_runtime_limits_reserved_offset = 120;

    /** Stride of the RENDER_TASKS section. */
    public static final int m_render_task_stride = 96;
    /** Stride of the SUBMISSION_BATCHES section. */
    public static final int m_submission_batch_stride = 64;
    /** Stride of the EXECUTION_DEPENDENCIES section. */
    public static final int m_execution_dependency_stride = 24;
    /** Stride of the USE_INDICES section. */
    public static final int m_use_index_stride = 4;
    /** Stride of the COMMAND_STREAMS section. */
    public static final int m_command_stream_stride = 16;
    /** Stride of the COMMAND_BYTES section. */
    public static final int m_command_byte_stride = 1;
    /** Stride of the RESOURCE_SLOTS section. */
    public static final int m_resource_slot_stride = 96;
    /** Stride of the BINDING_SLOTS section. */
    public static final int m_binding_slot_stride = 16;
    /** Stride of the READBACK_REQUEST section. */
    public static final int m_readback_request_stride = 48;

    /** Offset of the output name offset inside a readback request row. */
    public static final int m_readback_request_name_offset_offset = 0;
    /** Offset of the output name byte count inside a readback request row. */
    public static final int m_readback_request_name_byte_count_offset = 8;
    /** Offset of the reserved words inside a readback request row. */
    public static final int m_readback_request_name_reserved_offset = 12;
    /** Offset of the byte offset inside a readback request row. */
    public static final int m_readback_request_byte_offset_offset = 16;
    /** Offset of the byte count inside a readback request row. */
    public static final int m_readback_request_byte_count_offset = 24;
    /** Offset of the reserved words inside a readback request row. */
    public static final int m_readback_request_reserved_offset = 28;

    /** Stride of the PIPELINE_SLOTS section. */
    public static final int m_pipeline_slot_stride = 16;

    /** Offset of the task identity inside a render task row. */
    public static final int m_render_task_identifier_offset = 0;
    /** Offset of the pass identity inside a render task row. */
    public static final int m_render_task_pass_identifier_offset = 8;
    /** Offset of the batch identity inside a render task row. */
    public static final int m_render_task_batch_identifier_offset = 16;
    /** Offset of the execution order key inside a render task row. */
    public static final int m_render_task_execution_order_key_offset = 24;
    /** Offset of the rendering scope identity inside a render task row. */
    public static final int m_render_task_scope_identifier_offset = 32;
    /** Offset of the command stream index inside a render task row. */
    public static final int m_render_task_command_stream_index_offset = 40;
    /** Offset of the task kind inside a render task row. */
    public static final int m_render_task_kind_offset = 44;
    /** Offset of the first use index inside a render task row. */
    public static final int m_render_task_first_use_offset = 48;
    /** Offset of the use count inside a render task row. */
    public static final int m_render_task_use_count_offset = 52;
    /** Offset of the first recording dependency index inside a render task row. */
    public static final int m_render_task_first_dependency_offset = 56;
    /** Offset of the recording dependency count inside a render task row. */
    public static final int m_render_task_dependency_count_offset = 60;
    /** Offset of the flag word inside a render task row. */
    public static final int m_render_task_flags_offset = 64;
    /** Offset of the first upload index inside a render task row. */
    public static final int m_render_task_first_upload_offset = 68;
    /** Offset of the upload count inside a render task row. */
    public static final int m_render_task_upload_count_offset = 72;
    /** Offset of the reserved words inside a render task row. */
    public static final int m_render_task_reserved_offset = 76;

    /** Offset of the batch identity inside a submission batch row. */
    public static final int m_submission_batch_identifier_offset = 0;
    /** Offset of the pass identity inside a submission batch row. */
    public static final int m_submission_batch_pass_identifier_offset = 8;
    /** Offset of the stable order index inside a submission batch row. */
    public static final int m_submission_batch_stable_order_index_offset = 16;
    /** Offset of the first task index inside a submission batch row. */
    public static final int m_submission_batch_first_task_offset = 20;
    /** Offset of the task count inside a submission batch row. */
    public static final int m_submission_batch_task_count_offset = 24;
    /** Offset of the first predecessor index inside a submission batch row. */
    public static final int m_submission_batch_first_predecessor_offset = 28;
    /** Offset of the predecessor count inside a submission batch row. */
    public static final int m_submission_batch_predecessor_count_offset = 32;
    /** Offset of the first use index inside a submission batch row. */
    public static final int m_submission_batch_first_use_offset = 36;
    /** Offset of the use count inside a submission batch row. */
    public static final int m_submission_batch_use_count_offset = 40;
    /** Offset of the flag word inside a submission batch row. */
    public static final int m_submission_batch_flags_offset = 44;
    /** Offset of the reserved words inside a submission batch row. */
    public static final int m_submission_batch_reserved_offset = 48;

    /** Offset of the predecessor ticket token inside an execution dependency row. */
    public static final int m_execution_dependency_ticket_offset = 0;
    /** Offset of the predecessor batch identity inside an execution dependency row. */
    public static final int m_execution_dependency_predecessor_batch_offset = 8;
    /** Offset of the dependent batch identity inside an execution dependency row. */
    public static final int m_execution_dependency_dependent_batch_offset = 16;

    /** Offset of the blob offset inside a command stream row. */
    public static final int m_command_stream_blob_offset_offset = 0;
    /** Offset of the byte count inside a command stream row. */
    public static final int m_command_stream_byte_count_offset = 8;

    /** Offset of the resource handle inside a resource slot row. */
    public static final int m_resource_slot_handle_offset = 0;
    /** Offset of the resource range inside a resource slot row. */
    public static final int m_resource_slot_range_offset = 32;
    /** Offset of the view format inside a resource slot row. */
    public static final int m_resource_slot_view_format_offset = 72;
    /** Offset of the view kind inside a resource slot row. */
    public static final int m_resource_slot_view_kind_offset = 76;
    /** Offset of the table entry identity inside a resource slot row. */
    public static final int m_resource_slot_table_entry_offset = 80;
    /** Offset of the reserved words inside a resource slot row. */
    public static final int m_resource_slot_reserved_offset = 88;

    /** Offset of the selection identity inside a binding or pipeline slot row. */
    public static final int m_slot_selection_identifier_offset = 0;
    /** Offset of the plan identity inside a binding or pipeline slot row. */
    public static final int m_slot_plan_identifier_offset = 8;

    private RenderingProtocolRecordLayout() {
    }
}
