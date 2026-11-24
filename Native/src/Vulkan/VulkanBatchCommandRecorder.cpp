#include "BarriEww/Vulkan/VulkanBatchCommandRecorder.hpp"

#include "BarriEww/Rendering/Interoperability/RenderingCommandStream.hpp"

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
        m_is_materialized = true;
    }
    return std::unexpected(
        "command recording needs the pipeline materialization step, which is not implemented yet");
}

void VulkanBatchCommandRecorder::releaseMaterializedObjects() noexcept {
    for (VulkanDescriptorSetHandles& handles : m_descriptor_sets) {
        m_recorder_input.m_descriptor_allocator.release(handles);
    }
    m_descriptor_sets.clear();
    m_is_materialized = false;
}

std::size_t VulkanBatchCommandRecorder::getMaterializedBindingCount() const noexcept {
    return m_descriptor_sets.size();
}

} // namespace BarriEww
