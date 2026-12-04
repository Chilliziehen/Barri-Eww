#include "BarriEww/Vulkan/VulkanBatchCommandRecorder.hpp"

#include "BarriEww/Vulkan/VulkanFormatMapping.hpp"

#include "BarriEww/Rendering/Interoperability/RenderingCommandStream.hpp"
#include "BarriEww/Vulkan/RenderingCommandDispatcher.hpp"

namespace BarriEww {

namespace {

/**
 * @brief Binding slots name their layout by identity: the wire requires both slot identities to be
 *        positive, so a positional reading of the plan identifier could never address a table row.
 * @param materials Material sections the frame table retained
 * @param layoutIdentifier Plan identifier of the slot
 * @return const Rendering::Interoperability::BindingLayout* The named layout, or nullptr
 */
const Rendering::Interoperability::BindingLayout* findBindingLayout(
    const Rendering::Interoperability::RenderingMaterialSections& materials,
    std::uint64_t layoutIdentifier) noexcept {
    for (const Rendering::Interoperability::BindingLayout& layout : materials.m_binding_layouts) {
        if (layout.m_layout_identifier == layoutIdentifier) {
            return &layout;
        }
    }
    return nullptr;
}

/**
 * @brief Pipeline slots name their pipeline by identity, for the same reason as the layouts.
 * @param materials Material sections the frame table retained
 * @param pipelineIdentifier Plan identifier of the slot
 * @return const Rendering::Interoperability::Pipeline* The named pipeline, or nullptr
 */
const Rendering::Interoperability::Pipeline* findPipeline(
    const Rendering::Interoperability::RenderingMaterialSections& materials,
    std::uint64_t pipelineIdentifier) noexcept {
    for (const Rendering::Interoperability::Pipeline& pipeline : materials.m_pipelines) {
        if (pipeline.m_pipeline_identifier == pipelineIdentifier) {
            return &pipeline;
        }
    }
    return nullptr;
}

/**
 * @brief Finds the layout binding a material texture writes into, by its binding number.
 * @param materials Material sections the frame table retained
 * @param layout Binding layout the descriptor set was built from
 * @param bindingNumber Binding number the texture names
 * @return const Rendering::Interoperability::LayoutBinding* The named binding, or nullptr
 */
const Rendering::Interoperability::LayoutBinding* findLayoutBinding(
    const Rendering::Interoperability::RenderingMaterialSections& materials,
    const Rendering::Interoperability::BindingLayout& layout,
    std::uint32_t bindingNumber) noexcept {
    for (std::uint32_t bindingOffset = 0u; bindingOffset < layout.m_binding_window.m_item_count;
         ++bindingOffset) {
        const Rendering::Interoperability::LayoutBinding& layoutBinding =
            materials.m_layout_bindings[layout.m_binding_window.m_first_index + bindingOffset];
        if (layoutBinding.m_binding_number == bindingNumber) {
            return &layoutBinding;
        }
    }
    return nullptr;
}

} // namespace

VulkanBatchCommandRecorder::VulkanBatchCommandRecorder(
    const VulkanBatchCommandRecorderInput& recorderInput)
    : m_recorder_input(recorderInput) {
}

VulkanBatchCommandRecorder::~VulkanBatchCommandRecorder() {
    releaseMaterializedObjects();
    releaseRetainedAttachmentViews();
}

void VulkanBatchCommandRecorder::releaseRetainedAttachmentViews() noexcept {
    if (m_retained_view_factory == nullptr) {
        m_retained_attachment_views.clear();
        return;
    }
    for (const VkImageView createdView : m_retained_attachment_views) {
        m_retained_view_factory->destroyImageView(createdView);
    }
    m_retained_attachment_views.clear();
    m_retained_view_factory = nullptr;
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
        const Rendering::Interoperability::BindingLayout* namedLayout =
            findBindingLayout(*materials, slot.m_plan_identifier);
        if (namedLayout == nullptr) {
            return std::unexpected("binding slot names a layout outside the frame table");
        }
        const Rendering::Interoperability::BindingLayout& layout = *namedLayout;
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
        /* Pipelines find their set layout through the layout identity their index resolves to. */
        m_recorder_input.m_slot_objects.registerSetLayout(
            layout.m_layout_identifier, descriptorSet.value().m_layout);
        const auto textureResult =
            materializeTextures(*materials, slot.m_selection_identifier,
                                descriptorSet.value().m_set, layout);
        if (!textureResult.has_value()) {
            return textureResult;
        }
    }
    return std::expected<void, std::string_view>{};
}

std::expected<void, std::string_view> VulkanBatchCommandRecorder::materializeTextures(
    const Rendering::Interoperability::RenderingMaterialSections& materials,
    std::uint64_t selectionIdentifier, VkDescriptorSet descriptorSet,
    const Rendering::Interoperability::BindingLayout& layout) {
    for (const Rendering::Interoperability::MaterialRequest& request :
         materials.m_material_requests) {
        if (request.m_selection_identifier != selectionIdentifier) {
            continue;
        }
        for (std::uint32_t textureOffset = 0u;
             textureOffset < request.m_texture_window.m_item_count; ++textureOffset) {
            const Rendering::Interoperability::MaterialTexture& texture =
                materials.m_material_textures[request.m_texture_window.m_first_index
                                              + textureOffset];
            const Rendering::Interoperability::LayoutBinding* layoutBinding = findLayoutBinding(
                materials, layout, texture.m_layout_binding_number);
            if (layoutBinding == nullptr) {
                return std::unexpected("material texture names a binding the layout does not carry");
            }
            if (layoutBinding->m_descriptor_kind
                != Rendering::Bindings::DescriptorKind::COMBINED_IMAGE_SAMPLER) {
                return std::unexpected("material textures are only encodable as combined image "
                                       "samplers");
            }
            if (texture.m_element_index >= layoutBinding->m_descriptor_count) {
                return std::unexpected("material texture element leaves its binding");
            }
            /* The attachment factory makes two-dimensional views; other kinds need their own. */
            if (texture.m_view_kind != Rendering::Bindings::m_view_kind_image_two_dimensional) {
                return std::unexpected("material texture view kind is not two-dimensional");
            }
            if (texture.m_sampler_index >= materials.m_samplers.size()) {
                return std::unexpected("material texture names a sampler outside the frame table");
            }
            if (m_recorder_input.m_attachment_factory == nullptr
                || m_recorder_input.m_sampler_allocator == nullptr) {
                return std::unexpected("sampled textures need an attachment factory and a sampler "
                                       "allocator");
            }
            const Rendering::Interoperability::FrameResourceEntry* entry = nullptr;
            for (const Rendering::Interoperability::FrameResourceEntry& candidate :
                 m_recorder_input.m_frame_table.getEntries()) {
                if (candidate.m_resource_handle == texture.m_texture_handle) {
                    entry = &candidate;
                    break;
                }
            }
            if (entry == nullptr) {
                return std::unexpected("material texture names a resource outside the frame table");
            }
            std::uint32_t neutralFormat = 0u;
            for (const Rendering::Interoperability::ResourceRequestDescription& resourceRequest :
                 m_recorder_input.m_resources.m_requests) {
                if (resourceRequest.m_resource_handle == texture.m_texture_handle) {
                    /* Description kind 1 is an image; anything else cannot back a sampled texture. */
                    if (resourceRequest.m_description_kind != 1u
                        || resourceRequest.m_description_index
                            >= m_recorder_input.m_resources.m_image_descriptions.size()) {
                        return std::unexpected("material texture needs an image description");
                    }
                    neutralFormat =
                        m_recorder_input.m_resources.m_image_descriptions[
                            resourceRequest.m_description_index].m_format;
                    break;
                }
            }
            const auto imageHandles =
                m_recorder_input.m_backing_access.getImage(entry->m_backing_identifier);
            if (neutralFormat == 0u || !imageHandles.has_value()
                || imageHandles->m_image == VK_NULL_HANDLE) {
                return std::unexpected("material texture has no backing image");
            }
            const VkImageAspectFlags aspectMask = mapCommandStreamImageAspectMask(
                texture.m_texture_range.m_aspect_mask);
            const auto view = m_recorder_input.m_attachment_factory->createImageView(
                imageHandles->m_image, mapCommandStreamImageFormat(
                                           static_cast<CommandStreamImageFormat>(neutralFormat)),
                aspectMask, texture.m_texture_range.m_base_mipmap_level,
                texture.m_texture_range.m_mipmap_level_count,
                texture.m_texture_range.m_base_array_layer,
                texture.m_texture_range.m_array_layer_count);
            if (!view.has_value()) {
                return std::unexpected(view.error());
            }
            m_texture_views.push_back(view.value());
            const auto sampler = m_recorder_input.m_sampler_allocator->create(
                materials.m_samplers[texture.m_sampler_index]);
            if (!sampler.has_value()) {
                return std::unexpected(sampler.error());
            }
            m_samplers.push_back(sampler.value());
            m_recorder_input.m_descriptor_allocator.writeCombinedImageSampler(
                descriptorSet, texture.m_layout_binding_number, texture.m_element_index,
                sampler.value(), view.value(), VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
            SampledTexture sampledTexture;
            sampledTexture.m_image = imageHandles->m_image;
            sampledTexture.m_backing_identifier = entry->m_backing_identifier;
            sampledTexture.m_aspect_key = static_cast<std::uint32_t>(aspectMask);
            sampledTexture.m_aspect_mask = aspectMask;
            sampledTexture.m_base_mipmap_level = texture.m_texture_range.m_base_mipmap_level;
            sampledTexture.m_mipmap_level_count = texture.m_texture_range.m_mipmap_level_count;
            sampledTexture.m_base_array_layer = texture.m_texture_range.m_base_array_layer;
            sampledTexture.m_array_layer_count = texture.m_texture_range.m_array_layer_count;
            m_sampled_textures.push_back(sampledTexture);
        }
    }
    return std::expected<void, std::string_view>{};
}

std::expected<void, std::string_view> VulkanBatchCommandRecorder::transitionSampledTextures(
    RenderingCommandSink& sink, bool toShaderReadOnly) {
    VulkanImageStateCache& stateCache = m_recorder_input.m_state_cache != nullptr
        ? *m_recorder_input.m_state_cache
        : m_local_state_cache;
    for (SampledTexture& texture : m_sampled_textures) {
        const std::optional<VkImageLayout> trackedLayout =
            stateCache.find(texture.m_backing_identifier, texture.m_aspect_key);
        if (toShaderReadOnly) {
            /* An unknown layout cannot be moved from: guessing would either discard content or
               misdescribe the image to the driver. */
            if (!trackedLayout.has_value()) {
                return std::unexpected("sampled texture has no known layout");
            }
            texture.m_layout_before_batch = trackedLayout.value();
            if (trackedLayout.value() != VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL) {
                sink.cmdTransitionImageLayout(texture.m_image, trackedLayout.value(),
                                              VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
                                              texture.m_aspect_mask, texture.m_base_mipmap_level,
                                              texture.m_mipmap_level_count,
                                              texture.m_base_array_layer,
                                              texture.m_array_layer_count);
            }
            stateCache.record(texture.m_backing_identifier, texture.m_aspect_key,
                              VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
        } else {
            /* The host expects its image back in the layout it lent it in. */
            if (texture.m_layout_before_batch != VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL
                && texture.m_layout_before_batch != VK_IMAGE_LAYOUT_UNDEFINED) {
                sink.cmdTransitionImageLayout(texture.m_image,
                                              VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
                                              texture.m_layout_before_batch,
                                              texture.m_aspect_mask, texture.m_base_mipmap_level,
                                              texture.m_mipmap_level_count,
                                              texture.m_base_array_layer,
                                              texture.m_array_layer_count);
            }
            stateCache.record(texture.m_backing_identifier, texture.m_aspect_key,
                              texture.m_layout_before_batch);
        }
    }
    m_sampled_textures_entered = toShaderReadOnly;
    return std::expected<void, std::string_view>{};
}

void VulkanBatchCommandRecorder::restoreSampledTextureLayouts() noexcept {
    if (!m_sampled_textures_entered) {
        return;
    }
    VulkanImageStateCache& stateCache = m_recorder_input.m_state_cache != nullptr
        ? *m_recorder_input.m_state_cache
        : m_local_state_cache;
    for (const SampledTexture& texture : m_sampled_textures) {
        stateCache.record(texture.m_backing_identifier, texture.m_aspect_key,
                          texture.m_layout_before_batch);
    }
    m_sampled_textures_entered = false;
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
        const Rendering::Interoperability::Pipeline* namedPipeline =
            findPipeline(*materials, slot.m_plan_identifier);
        if (namedPipeline == nullptr) {
            return std::unexpected("pipeline slot names a pipeline outside the frame table");
        }
        const Rendering::Interoperability::Pipeline& pipeline = *namedPipeline;
        if (pipeline.m_layout_index >= materials->m_binding_layouts.size()) {
            return std::unexpected("pipeline layout index leaves the binding layout table");
        }
        const VkDescriptorSetLayout setLayout =
            m_recorder_input.m_slot_objects.findSetLayout(
                materials->m_binding_layouts[pipeline.m_layout_index].m_layout_identifier);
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
        /* Attachment formats travel as neutral codes; a raw cast would hand the device whatever
           VkFormat happens to carry that number (code 2 is a 4-bit packed format, not BGRA8). */
        request.m_depth_format = mapCommandStreamImageFormat(
            static_cast<CommandStreamImageFormat>(pipeline.m_depth_format));
        request.m_color_format_count = pipeline.m_color_attachment_count;
        for (std::uint32_t colorIndex = 0u;
             colorIndex < pipeline.m_color_attachment_count; ++colorIndex) {
            request.m_color_formats[colorIndex] = mapCommandStreamImageFormat(
                static_cast<CommandStreamImageFormat>(pipeline.m_color_formats[colorIndex]));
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
    std::vector<VkImageView> createdViews;
    std::unique_ptr<RenderingCommandSink> scopeSink;
    RenderingCommandSink* batchSink = m_recorder_input.m_sink;
    if (m_recorder_input.m_sink_factory != nullptr) {
        scopeSink = m_recorder_input.m_sink_factory->create(commandBuffer);
        if (!scopeSink) {
            return std::unexpected("command sink factory returned no sink");
        }
        batchSink = scopeSink.get();
    }
    if (batchSink == nullptr) {
        return std::unexpected("command recording needs a sink or a sink factory");
    }
    /* Sampled textures move outside the rendering instance: transitions of images the instance
       does not attach are only legal before it opens and after it closes. */
    const auto entered = transitionSampledTextures(*batchSink, true);
    if (!entered.has_value()) {
        return entered;
    }
    const auto recorded = recordBatchCommands(batchIdentifier, *batchSink, createdViews);
    if (!recorded.has_value()) {
        restoreSampledTextureLayouts();
        return recorded;
    }
    const auto left = transitionSampledTextures(*batchSink, false);
    if (!left.has_value()) {
        return left;
    }
    /* The recorded commands still reference these views. A backend that defers encoding work
       (MoltenVK) dereferences them while committing the command buffer, so ownership moves to the
       recorder and the views live until it is destroyed instead of dying with the record call. */
    m_retained_view_factory = m_recorder_input.m_attachment_factory;
    m_retained_attachment_views.insert(m_retained_attachment_views.end(), createdViews.begin(),
                                       createdViews.end());
    return std::expected<void, std::string_view>{};
}

std::expected<void, std::string_view> VulkanBatchCommandRecorder::recordBatchCommands(
    std::uint64_t batchIdentifier, RenderingCommandSink& batchSink,
    std::vector<VkImageView>& createdViews) {
    const auto& commandBytes = m_recorder_input.m_enqueue.m_command_bytes;
    auto renderingInstance = buildRenderingInstance(batchIdentifier, createdViews, batchSink);
    if (!renderingInstance.has_value()) {
        return std::unexpected(renderingInstance.error());
    }
    const bool hasRenderingInstance = renderingInstance->hasAttachments();
    if (hasRenderingInstance) {
        batchSink.cmdBeginRendering(renderingInstance->info());
    }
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
        RenderingCommandDispatcher dispatcher(
            resolver, m_recorder_input.m_enqueue.m_resource_slots, bindingState, batchSink,
            m_recorder_input.m_enqueue.m_pipeline_slots,
            m_recorder_input.m_enqueue.m_binding_slots);
        const auto dispatchResult = dispatcher.dispatch(commands.value());
        if (!dispatchResult.has_value()) {
            return std::unexpected(dispatchResult.error());
        }
    }
    if (hasRenderingInstance) {
        batchSink.cmdEndRendering();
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
    /* Views and samplers are only referenced by the sets just destroyed and by commands of a
       batch that is never submitted after a failure, so they go now. */
    if (m_recorder_input.m_attachment_factory != nullptr) {
        for (const VkImageView textureView : m_texture_views) {
            m_recorder_input.m_attachment_factory->destroyImageView(textureView);
        }
    }
    m_texture_views.clear();
    if (m_recorder_input.m_sampler_allocator != nullptr) {
        for (VkSampler sampler : m_samplers) {
            m_recorder_input.m_sampler_allocator->release(sampler);
        }
    }
    m_samplers.clear();
    m_sampled_textures.clear();
    m_sampled_textures_entered = false;
    /* The slot registrations pointed at the objects just released; leaving them would let a later
       bind resolve a destroyed set or pipeline. */
    VulkanSlotObjects& slotObjects = m_recorder_input.m_slot_objects;
    for (const Rendering::Interoperability::SlotSelection& slot :
         m_recorder_input.m_enqueue.m_pipeline_slots) {
        slotObjects.m_pipelines.erase(slot.m_selection_identifier);
        slotObjects.m_pipeline_layouts.erase(slot.m_selection_identifier);
    }
    for (const Rendering::Interoperability::SlotSelection& slot :
         m_recorder_input.m_enqueue.m_binding_slots) {
        slotObjects.m_descriptor_sets.erase(slot.m_selection_identifier);
    }
    slotObjects.m_set_layouts_by_plan.clear();
    m_is_materialized = false;
}

std::size_t VulkanBatchCommandRecorder::getMaterializedPipelineCount() const noexcept {
    return m_pipelines.size();
}

std::size_t VulkanBatchCommandRecorder::getMaterializedBindingCount() const noexcept {
    return m_descriptor_sets.size();
}

std::size_t VulkanBatchCommandRecorder::getMaterializedTextureCount() const noexcept {
    return m_sampled_textures.size();
}


std::expected<VulkanBatchCommandRecorder::RenderingInstance, std::string_view>
VulkanBatchCommandRecorder::buildRenderingInstance(std::uint64_t batchIdentifier,
                                                   std::vector<VkImageView>& createdViews,
                                                   RenderingCommandSink& sink) {
    RenderingInstance instance;
    const Rendering::Interoperability::SubmissionBatch* batch = nullptr;
    for (const Rendering::Interoperability::SubmissionBatch& candidate :
         m_recorder_input.m_enqueue.m_submission_batches) {
        if (candidate.m_batch_identifier == batchIdentifier) {
            batch = &candidate;
            break;
        }
    }
    if (batch == nullptr) {
        return std::unexpected("submission batch is not part of the enqueue request");
    }
    const Rendering::Interoperability::RenderingScopeDescription* scope = nullptr;
    for (const Rendering::Interoperability::RenderingScopeDescription& candidate :
         m_recorder_input.m_frame_table.getRenderScopes()) {
        if (candidate.m_pass_identifier != batch->m_pass_identifier) {
            continue;
        }
        if (scope != nullptr) {
            return std::unexpected("a pass owns more than one rendering scope; the 0.2 recorder "
                                   "supports one dynamic rendering instance per pass");
        }
        scope = &candidate;
    }
    if (scope == nullptr) {
        return instance;
    }
    if (m_recorder_input.m_attachment_factory == nullptr) {
        return std::unexpected("dynamic rendering needs a scope attachment factory");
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
        const Rendering::Interoperability::FrameResourceEntry* entry = nullptr;
        for (const Rendering::Interoperability::FrameResourceEntry& candidate :
             m_recorder_input.m_frame_table.getEntries()) {
            if (candidate.m_resource_handle == attachment.m_resource_handle) {
                entry = &candidate;
                break;
            }
        }
        if (entry == nullptr) {
            return std::unexpected("scope attachment is not part of the frame table");
        }
        VkFormat format = VK_FORMAT_UNDEFINED;
        for (const Rendering::Interoperability::ResourceSlot& slot :
             m_recorder_input.m_enqueue.m_resource_slots) {
            if (slot.m_resource_handle == attachment.m_resource_handle) {
                /* The slot carries the neutral format code, not a VkFormat value. */
                format = mapCommandStreamImageFormat(
                    static_cast<CommandStreamImageFormat>(slot.m_view_format));
                break;
            }
        }
        if (format == VK_FORMAT_UNDEFINED) {
            return std::unexpected("scope attachment has no resolvable view format");
        }
        const std::optional<VulkanImageHandles> imageHandles =
            m_recorder_input.m_backing_access.getImage(entry->m_backing_identifier);
        if (!imageHandles.has_value()) {
            return std::unexpected("scope attachment has no image backing");
        }
        const bool isDepth = attachment.isDepthStencilSlot();
        VkImageAspectFlags aspectFlags = 0u;
        if ((attachment.m_resource_range.m_aspect_mask & 1u) != 0u) {
            aspectFlags |= VK_IMAGE_ASPECT_COLOR_BIT;
        }
        if ((attachment.m_resource_range.m_aspect_mask & 2u) != 0u) {
            aspectFlags |= VK_IMAGE_ASPECT_DEPTH_BIT;
        }
        if ((attachment.m_resource_range.m_aspect_mask & 4u) != 0u) {
            aspectFlags |= VK_IMAGE_ASPECT_STENCIL_BIT;
        }
        if (aspectFlags == 0u) {
            return std::unexpected("scope attachment range has no usable aspect");
        }
        const auto createdView = m_recorder_input.m_attachment_factory->createImageView(
            imageHandles->m_image, format, aspectFlags,
            attachment.m_resource_range.m_base_mipmap_level,
            attachment.m_resource_range.m_mipmap_level_count,
            attachment.m_resource_range.m_base_array_layer,
            attachment.m_resource_range.m_array_layer_count);
        if (!createdView.has_value()) {
            return std::unexpected(createdView.error());
        }
        createdViews.push_back(createdView.value());
        const VkImageLayout attachmentLayout = attachment.isDepthStencilSlot()
            ? VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL
            : VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;
        VulkanImageStateCache& stateCache = m_recorder_input.m_state_cache != nullptr
            ? *m_recorder_input.m_state_cache
            : m_local_state_cache;
        const std::uint32_t aspectKey = static_cast<std::uint32_t>(aspectFlags);
        const std::optional<VkImageLayout> trackedLayout =
            stateCache.find(entry->m_backing_identifier, aspectKey);
        VkImageLayout sourceLayout = VK_IMAGE_LAYOUT_UNDEFINED;
        if (attachment.m_load_policy == Rendering::Graph::AttachmentLoadPolicy::LOAD) {
            /* Loading keeps the previous contents, so the transition must start from the layout
               the backing was last left in. */
            if (!trackedLayout.has_value()) {
                return std::unexpected(
                    "load-op attachment has no previous layout for this backing");
            }
            sourceLayout = trackedLayout.value();
        }
        if (sourceLayout != attachmentLayout) {
            sink.cmdTransitionImageLayout(imageHandles->m_image, sourceLayout, attachmentLayout,
                                          aspectFlags,
                                          attachment.m_resource_range.m_base_mipmap_level,
                                          attachment.m_resource_range.m_mipmap_level_count,
                                          attachment.m_resource_range.m_base_array_layer,
                                          attachment.m_resource_range.m_array_layer_count);
        }
        VkRenderingAttachmentInfo renderingAttachment{};
        renderingAttachment.sType = VK_STRUCTURE_TYPE_RENDERING_ATTACHMENT_INFO;
        renderingAttachment.imageView = createdView.value();
        renderingAttachment.imageLayout = attachmentLayout;
        renderingAttachment.resolveMode = VK_RESOLVE_MODE_NONE;
        renderingAttachment.loadOp = attachment.m_load_policy
                == Rendering::Graph::AttachmentLoadPolicy::CLEAR
            ? VK_ATTACHMENT_LOAD_OP_CLEAR
            : VK_ATTACHMENT_LOAD_OP_DONT_CARE;
        renderingAttachment.storeOp = attachment.m_store_policy
                == Rendering::Graph::ResourceStorePolicy::STORE
            ? VK_ATTACHMENT_STORE_OP_STORE
            : VK_ATTACHMENT_STORE_OP_DONT_CARE;
        stateCache.record(entry->m_backing_identifier, aspectKey,
                          attachment.m_store_policy == Rendering::Graph::ResourceStorePolicy::STORE
                              ? attachmentLayout
                              : VK_IMAGE_LAYOUT_UNDEFINED);
        if (isDepth) {
            renderingAttachment.clearValue.depthStencil.depth = attachment.m_clear_values[0];
            renderingAttachment.clearValue.depthStencil.stencil = attachment.m_clear_stencil;
            instance.m_depth_attachment = renderingAttachment;
            instance.m_has_depth_attachment = true;
        } else {
            for (std::uint32_t component = 0u; component < 4u; ++component) {
                renderingAttachment.clearValue.color.float32[component] =
                    attachment.m_clear_values[component];
            }
            instance.m_color_attachments.push_back(renderingAttachment);
        }
    }
    instance.m_info.sType = VK_STRUCTURE_TYPE_RENDERING_INFO;
    instance.m_info.renderArea = VkRect2D{{scope->m_area_x, scope->m_area_y},
                                          {scope->m_area_width, scope->m_area_height}};
    instance.m_info.layerCount = 1u;
    instance.m_info.colorAttachmentCount =
        static_cast<std::uint32_t>(instance.m_color_attachments.size());
    return instance;
}

} // namespace BarriEww
