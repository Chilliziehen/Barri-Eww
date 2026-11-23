package BarriEww.Core.Rendering.Interoperability;

/**
 * @note ThreadSafety: Immutable constant table; safe to share across threads.
 * Section codes and strides of the 0.2 rendering request envelope. Codes are explicit protocol
 * values; the enum never encodes order by declaration.
 */
public final class RenderingProtocolSection {
    public static final int m_runtime_create = 1;
    public static final int m_runtime_limits = 2;
    public static final int m_planned_passes = 10;
    public static final int m_planned_resource_uses = 11;
    public static final int m_synchronization_requirements = 12;
    public static final int m_graph_outputs = 13;
    public static final int m_resource_lifetimes = 14;
    public static final int m_identifiers = 15;
    public static final int m_pass_attachments = 16;
    public static final int m_rendering_scopes = 17;
    public static final int m_resource_requests = 20;
    public static final int m_image_descriptions = 21;
    public static final int m_buffer_descriptions = 22;
    public static final int m_resource_ranges = 23;
    public static final int m_completion_tokens = 24;
    public static final int m_resource_uploads = 25;
    public static final int m_material_requests = 26;
    public static final int m_material_textures = 27;
    public static final int m_samplers = 28;
    public static final int m_binding_layouts = 29;
    public static final int m_layout_bindings = 30;
    public static final int m_pipelines = 31;
    public static final int m_shader_blobs = 32;
    public static final int m_data_bytes = 33;
    public static final int m_render_tasks = 40;
    public static final int m_submission_batches = 41;
    public static final int m_execution_dependencies = 42;
    public static final int m_use_indices = 43;
    public static final int m_command_streams = 44;
    public static final int m_command_bytes = 45;
    public static final int m_resource_slots = 46;
    public static final int m_binding_slots = 47;
    public static final int m_pipeline_slots = 48;
    public static final int m_table_module_bytes = 49;
    public static final int m_readback_request = 64;

    private RenderingProtocolSection() {
    }

    /**
     * @param int sectionCode Section code to check
     * @return boolean Whether the code is registered in this version
     */
    public static boolean isRegistered(int sectionCode) {
        return switch (sectionCode) {
            case m_runtime_create, m_runtime_limits, m_planned_passes,
                 m_planned_resource_uses, m_synchronization_requirements, m_graph_outputs,
                 m_resource_lifetimes, m_identifiers, m_pass_attachments, m_rendering_scopes,
                 m_resource_requests, m_image_descriptions, m_buffer_descriptions,
                 m_resource_ranges, m_completion_tokens, m_resource_uploads,
                 m_material_requests, m_material_textures, m_samplers, m_binding_layouts,
                 m_layout_bindings, m_pipelines, m_shader_blobs, m_data_bytes,
                 m_render_tasks, m_submission_batches, m_execution_dependencies, m_use_indices,
                 m_command_streams, m_command_bytes, m_resource_slots, m_binding_slots,
                 m_pipeline_slots, m_table_module_bytes, m_readback_request -> true;
            default -> false;
        };
    }
}
