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

    private RenderingProtocolRecordLayout() {
    }
}
