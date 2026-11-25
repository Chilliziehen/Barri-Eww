#include "BarriEww/Vulkan/VulkanBatchCommandRecorder.hpp"

#include "BarriEww/Rendering/Interoperability/RenderingCommandStream.hpp"
#include "BarriEww/Vulkan/RenderingCommandDispatcher.hpp"

namespace BarriEww {

VulkanBatchCommandRecorder::VulkanBatchCommandRecorder(
    const VulkanBatchCommandRecorderInput& recorderInput)
    : m_recorder_input(recorderInput) {
}

VulkanBatchCommandRecorder::~VulkanBatchCommandRecorder() {
    releaseMaterializedObjects();
}

std::expected<void, std::string_view> VulkanBatchCommandRecorder::materializeBindings() {
    const auto& materials = m_recorder_input.m_frame_table.getMaterials();
    if (!materials) {
        if (!m_recorder_input.m_enqueue.m_binding_slots.empty()) {
            return std::unexpected("frame table retained no material sections");
        }
        return std::expected<void, std::string_view>{};
    }
    for (const Rendering::Interoperability::SlotSelection& slot :
         m_recorder_input.m_enqueue.m_binding_slots) {
        if (slot.m_plan_identifier >= materials->m_binding_layouts.size()) {
            return std::unexpected("binding slot names a layout outside the frame table");
        }
        const Rendering::Interoperability::BindingLayout& layout =
            materials->m_binding_layouts[static_cast<std::size_t>(slot.m_plan_identifier)];
        std::vector<VulkanDescriptorBindingInput> bindingInputs;
        bindingInputs.reserve(layout.m_binding_window.m_item_count);
        for (std::uint32_t bindingOffset = 0u;
             bindingOffset < layout.m_binding_window.m_item_count; ++bindingOffset) {
            const Rendering::Interoperability::LayoutBinding& layoutBinding =
                materials->m_layout_bindings[layout.m_binding_window.m_first_index
                    + bindingOffset];
            VulkanDescriptorBindingInput bindingInput;
            bindingInput.m_set_number = layoutBinding.m_set_number;
            bindingInput.m_binding_number = layoutBinding.m_binding_number;
            bindingInput.m_descriptor_kind = layoutBinding.m_descriptor_kind;
            bindingInput.m_descriptor_count = layoutBinding.m_descriptor_count;
            bindingInput.m_stage_mask = layoutBinding.m_stage_mask;
            bindingInputs.push_back(bindingInput);
        }
        auto descriptorSet = m_recorder_input.m_descriptor_allocator.allocate(
            bindingInputs, layout.m_push_constant_byte_count);
        if (!descriptorSet.has_value()) {
            return std::unexpected(descriptorSet.error());
        }
        m_descriptor_sets.push_back(descriptorSet.value());
        m_recorder_input.m_slot_objects.registerBinding(slot.m_selection_identifier,
                                                         descriptorSet.value().m_set);
        m_recorder_input.m_slot_objects.registerSetLayout(
            slot.m_plan_identifier, descriptorSet.value().m_layout);
    }
    return std::expected<void, std::string_view>{};
}

std::expected<void, std::string_view> VulkanBatchCommandRecorder::materializePipelines() {
    const auto& materials = m_recorder_input.m_frame_table.getMaterials();
    const std::vector<std::byte>& dataBytes =
        m_recorder_input.m_frame_table.getMaterialDataBytes();
    for (const Rendering::Interoperability::SlotSelection& slot :
         m_recorder_input.m_enqueue.m_pipeline_slots) {
        if (!materials) {
            return std::unexpected("pipeline slots need retained material sections");
        }
        const std::uint64_t pipelineIndex = slot.m_plan_identifier;
        if (pipelineIndex >= materials->m_pipelines.size()) {
            return std::unexpected("pipeline slot names a pipeline outside the frame table");
        }
        const Rendering::Interoperability::Pipeline& pipeline =
            materials->m_pipelines[static_cast<std::size_t>(pipelineIndex)];
        if (pipeline.m_layout_index >= materials->m_binding_layouts.size()) {
            return std::unexpected("pipeline layout index leaves the binding layout table");
        }
        const VkDescriptorSetLayout setLayout =
            m_recorder_input.m_slot_objects.findSetLayout(pipeline.m_layout_index);
        if (setLayout == VK_NULL_HANDLE) {
            return std::unexpected(
                "pipeline needs its binding layout descriptor set first");
        }
        const auto blobOf = [&materials, &dataBytes](
                                std::uint32_t blobIndex,
                                std::span<const std::byte>& blob) -> bool {
            if (blobIndex >= materials->m_shader_blobs.size()) {
                return false;
            }
            const Rendering::Interoperability::ShaderBlob& shaderBlob =
                materials->m_shader_blobs[blobIndex];
            if (shaderBlob.m_blob_relative_offset > dataBytes.size()
                || shaderBlob.m_byte_count
                    > dataBytes.size() - shaderBlob.m_blob_relative_offset) {
                return false;
            }
            blob = std::span<const std::byte>(
                dataBytes.data() + shaderBlob.m_blob_relative_offset,
                static_cast<std::size_t>(shaderBlob.m_byte_count));
            return true;
        };
        std::span<const std::byte> vertexBlob;
        std::span<const std::byte> fragmentBlob;
        if (!blobOf(pipeline.m_vertex_shader_blob_index, vertexBlob)
            || !blobOf(pipeline.m_fragment_shader_blob_index, fragmentBlob)) {
            return std::unexpected("pipeline shader blob is outside the retained data bytes");
        }
        const Rendering::Interoperability::BindingLayout& bindingLayout =
            materials->m_binding_layouts[static_cast<std::size_t>(pipeline.m_layout_index)];
        auto pipelineLayout = m_recorder_input.m_pipeline_allocator.createLayout(
            setLayout, bindingLayout.m_push_constant_byte_count,
            bindingLayout.m_push_constant_stage_mask);
        if (!pipelineLayout.has_value()) {
            return std::unexpected(pipelineLayout.error());
        }
        VulkanGraphicsPipelineRequest request;
        request.m_layout = pipelineLayout.value();
        request.m_topology_code = static_cast<std::uint32_t>(pipeline.m_topology);
        request.m_cull_mode_code = static_cast<std::uint32_t>(pipeline.m_cull_mode);
        request.m_front_face_code = static_cast<std::uint32_t>(pipeline.m_front_face);
        request.m_depth_compare_code = static_cast<std::uint32_t>(pipeline.m_depth_compare);
        request.m_depth_test_enabled = pipeline.m_depth_test_enabled;
        request.m_depth_write_enabled = pipeline.m_depth_write_enabled;
        request.m_sample_count = pipeline.m_sample_count;
        request.m_depth_format = pipeline.m_depth_format == 0u
            ? VK_FORMAT_UNDEFINED
            : static_cast<VkFormat>(pipeline.m_depth_format);
        request.m_color_format_count = pipeline.m_color_attachment_count;
        for (std::uint32_t colorIndex = 0u;
             colorIndex < pipeline.m_color_attachment_count; ++colorIndex) {
            request.m_color_formats[colorIndex] =
                static_cast<VkFormat>(pipeline.m_color_formats[colorIndex]);
        }
        request.m_blend_preset_code =
            pipeline.m_color_attachment_count == 0u ? 0u : pipeline.m_blend_modes.front();
        request.m_dynamic_state_mask = pipeline.m_dynamic_state_mask;
        auto handles = m_recorder_input.m_pipeline_allocator.createGraphicsPipeline(
            reinterpret_cast<const std::uint32_t*>(vertexBlob.data()),
            vertexBlob.size() / sizeof(std::uint32_t),
            reinterpret_cast<const std::uint32_t*>(fragmentBlob.data()),
            fragmentBlob.size() / sizeof(std::uint32_t), request);
        if (!handles.has_value()) {
            m_recorder_input.m_pipeline_allocator.destroyLayout(pipelineLayout.value());
            return std::unexpected(handles.error());
        }
        handles->m_layout = pipelineLayout.value();
        m_pipelines.push_back(handles.value());
        m_recorder_input.m_slot_objects.registerPipeline(
            slot.m_selection_identifier, handles.value().m_pipeline, pipelineLayout.value());
    }
    return std::expected<void, std::string_view>{};
}

std::expected<void, std::string_view> VulkanBatchCommandRecorder::recordBatch(
    std::uint64_t batchIdentifier, VkCommandBuffer commandBuffer) {
    (void) batchIdentifier;
    (void) commandBuffer;
    if (!m_is_materialized) {
        const auto bindingResult = materializeBindings();
        if (!bindingResult.has_value()) {
            releaseMaterializedObjects();
            return std::unexpected(bindingResult.error());
        }
        const auto pipelineResult = materializePipelines();
        if (!pipelineResult.has_value()) {
            releaseMaterializedObjects();
            return std::unexpected(pipelineResult.error());
        }
        m_is_materialized = true;
    }
    std::vector<std::uint64_t> clearedScopes;
    const auto& commandBytes = m_recorder_input.m_enqueue.m_command_bytes;
    VulkanSlotObjects& slotObjects = m_recorder_input.m_slot_objects;
    for (const Rendering::Interoperability::RenderTask& task :
         m_recorder_input.m_enqueue.m_render_tasks) {
        if (task.m_batch_identifier != batchIdentifier
            || task.m_command_stream_index == 0xFFFFFFFFu) {
            continue;
        }
        if (task.m_command_stream_index >= m_recorder_input.m_enqueue.m_command_streams.size()) {
            return std::unexpected("task command stream index leaves its table");
        }
        const Rendering::Interoperability::CommandStream& stream =
            m_recorder_input.m_enqueue.m_command_streams[task.m_command_stream_index];
        const std::span<const std::byte> streamBytes(
            commandBytes.data() + stream.m_command_blob_relative_offset,
            static_cast<std::size_t>(stream.m_byte_count));
        const auto commands =
            Rendering::Interoperability::RenderingCommandStreamParser::parse(streamBytes);
        if (!commands.has_value()) {
            return std::unexpected(commands.error());
        }
        const VulkanSlotResolver resolver(m_recorder_input.m_backing_access,
                                          m_recorder_input.m_frame_table.getEntries(),
                                          m_recorder_input.m_resources, &slotObjects);
        RenderingCommandBindingState bindingState;
        for (const Rendering::Interoperability::SlotSelection& slot :
             m_recorder_input.m_enqueue.m_pipeline_slots) {
            const auto pipelineLayout = resolver.resolvePipelineLayout(slot);
            if (pipelineLayout.has_value()) {
                bindingState.m_graphics_pipeline_layout = pipelineLayout.value();
                break;
            }
        }
        for (const Rendering::Interoperability::SlotSelection& slot :
             m_recorder_input.m_enqueue.m_binding_slots) {
            const auto descriptorSet = resolver.resolveBinding(slot);
            if (descriptorSet.has_value()) {
                bindingState.m_graphics_descriptor_set = descriptorSet.value();
                break;
            }
        }
        std::unique_ptr<RenderingCommandSink> ownedSink;
        RenderingCommandSink* sink = m_recorder_input.m_sink;
        if (m_recorder_input.m_sink_factory != nullptr) {
            ownedSink = m_recorder_input.m_sink_factory->create(commandBuffer);
            if (!ownedSink) {
                return std::unexpected("command sink factory returned no sink");
            }
            sink = ownedSink.get();
        }
        if (sink == nullptr) {
            return std::unexpected("command recording needs a sink or a sink factory");
        }
        const auto clearResult = clearScopeIfNeeded(task.m_scope_identifier, *sink,
                                                    clearedScopes);
        if (!clearResult.has_value()) {
            return std::unexpected(clearResult.error());
        }
        RenderingCommandDispatcher dispatcher(
            resolver, m_recorder_input.m_enqueue.m_resource_slots, bindingState, *sink);
        const auto dispatchResult = dispatcher.dispatch(commands.value());
        if (!dispatchResult.has_value()) {
            return std::unexpected(dispatchResult.error());
        }
    }
    return std::expected<void, std::string_view>{};
}

void VulkanBatchCommandRecorder::releaseMaterializedObjects() noexcept {
    for (VulkanPipelineHandles& handles : m_pipelines) {
        m_recorder_input.m_pipeline_allocator.release(handles);
    }
    m_pipelines.clear();
    for (VulkanDescriptorSetHandles& handles : m_descriptor_sets) {
        m_recorder_input.m_descriptor_allocator.release(handles);
    }
    m_descriptor_sets.clear();
    m_is_materialized = false;
}

std::size_t VulkanBatchCommandRecorder::getMaterializedBindingCount() const noexcept {
    return m_descriptor_sets.size();
}


std::expected<void, std::string_view> VulkanBatchCommandRecorder::clearScopeIfNeeded(
    std::uint64_t scopeIdentifier, RenderingCommandSink& sink,
    std::vector<std::uint64_t>& clearedScopes) {
    if (scopeIdentifier == 0u) {
        return std::expected<void, std::string_view>{};
    }
    for (const std::uint64_t clearedScope : clearedScopes) {
        if (clearedScope == scopeIdentifier) {
            return std::expected<void, std::string_view>{};
        }
    }
    const Rendering::Interoperability::RenderingScopeDescription* scope =
        m_recorder_input.m_frame_table.findScope(scopeIdentifier);
    if (scope == nullptr) {
        return std::unexpected("task names a rendering scope the frame does not carry");
    }
    const auto& attachments = m_recorder_input.m_frame_table.getPassAttachments();
    if (scope->m_attachment_window.m_first_index > attachments.size()
        || scope->m_attachment_window.m_item_count
            > attachments.size() - scope->m_attachment_window.m_first_index) {
        return std::unexpected("rendering scope attachment window leaves the frame");
    }
    for (std::uint32_t attachmentOffset = 0u;
         attachmentOffset < scope->m_attachment_window.m_item_count; ++attachmentOffset) {
        const Rendering::Interoperability::PassAttachmentDescription& attachment =
            attachments[scope->m_attachment_window.m_first_index + attachmentOffset];
        if (attachment.m_load_policy != Rendering::Graph::AttachmentLoadPolicy::CLEAR) {
            continue;
        }
        const Rendering::Interoperability::FrameResourceEntry* entry = nullptr;
        for (const Rendering::Interoperability::FrameResourceEntry& candidate :
             m_recorder_input.m_frame_table.getEntries()) {
            if (candidate.m_resource_handle == attachment.m_resource_handle) {
                entry = &candidate;
                break;
            }
        }
        if (entry == nullptr) {
            return std::unexpected("clear attachment is not part of the frame table");
        }
        const std::optional<VulkanImageHandles> imageHandles =
            m_recorder_input.m_backing_access.getImage(entry->m_backing_identifier);
        if (!imageHandles.has_value()) {
            return std::unexpected("clear attachment has no image backing");
        }
        if (attachment.m_attachment_slot
            == Rendering::Interoperability::PassAttachmentDescription::m_depth_stencil_slot) {
            VkImageAspectFlags aspectFlags = 0u;
            if ((attachment.m_resource_range.m_aspect_mask & 2u) != 0u) {
                aspectFlags |= VK_IMAGE_ASPECT_DEPTH_BIT;
            }
            if ((attachment.m_resource_range.m_aspect_mask & 4u) != 0u) {
                aspectFlags |= VK_IMAGE_ASPECT_STENCIL_BIT;
            }
            if (aspectFlags == 0u) {
                return std::unexpected("clear attachment range has no depth/stencil aspect");
            }
            sink.cmdClearDepthStencilImage(
                imageHandles->m_image, VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL,
                attachment.m_clear_values[0], attachment.m_clear_stencil, aspectFlags,
                attachment.m_resource_range.m_base_mipmap_level,
                attachment.m_resource_range.m_mipmap_level_count,
                attachment.m_resource_range.m_base_array_layer,
                attachment.m_resource_range.m_array_layer_count);
        } else {
            if ((attachment.m_resource_range.m_aspect_mask & 1u) == 0u) {
                return std::unexpected("clear attachment range has no colour aspect");
            }
            sink.cmdClearColorImage(
                imageHandles->m_image, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
                attachment.m_clear_values.data(), VK_IMAGE_ASPECT_COLOR_BIT,
                attachment.m_resource_range.m_base_mipmap_level,
                attachment.m_resource_range.m_mipmap_level_count,
                attachment.m_resource_range.m_base_array_layer,
                attachment.m_resource_range.m_array_layer_count);
        }
    }
    clearedScopes.push_back(scopeIdentifier);
    return std::expected<void, std::string_view>{};
}

} // namespace BarriEww
