#pragma once

#include "BarriEww/Rendering/Interoperability/RenderingCommandStream.hpp"
#include "BarriEww/Vulkan/RenderingCommandSink.hpp"
#include "BarriEww/Vulkan/VulkanSlotResolver.hpp"

#include <cstdint>
#include <expected>
#include <span>
#include <string_view>

namespace BarriEww {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * State the dispatcher may use. Null handles mean the dependency is not bound yet, which makes the
 * dependent command fail explicitly instead of being skipped.
 */
struct RenderingCommandBindingState {
    VkPipelineLayout m_graphics_pipeline_layout = VK_NULL_HANDLE;
    VkPipelineLayout m_compute_pipeline_layout = VK_NULL_HANDLE;
    VkDescriptorSet m_graphics_descriptor_set = VK_NULL_HANDLE;
    VkDescriptorSet m_compute_descriptor_set = VK_NULL_HANDLE;
};

/**
 * @note ThreadSafety: Owned by the recording thread; dispatches one command list per call.
 * Dispatches parsed 0.2 commands to the sink. ClearDepthStencilImage is fully dispatchable: the
 * slot index is resolved through RESOURCE_SLOTS, the view must be a depth format and the aspect
 * mask must be legal. PushConstants fails with a stable reason while no pipeline layout is bound,
 * and BindResourceBindings resolves its slot index through the batch's binding slots and needs a
 * bound pipeline layout, so a missing dependency never silently drops a command.
 */
class RenderingCommandDispatcher {
public:
    RenderingCommandDispatcher(const VulkanSlotResolver& slotResolver,
                               std::span<const Rendering::Interoperability::ResourceSlot> slots,
                               const RenderingCommandBindingState& bindingState,
                               RenderingCommandSink& sink,
                               std::span<const Rendering::Interoperability::SlotSelection>
                                   pipelineSlots = {},
                               std::span<const Rendering::Interoperability::SlotSelection>
                                   bindingSlots = {})
        : m_slot_resolver(slotResolver),
          m_slots(slots),
          m_binding_state(bindingState),
          m_sink(sink),
          m_pipeline_slots(pipelineSlots),
          m_binding_slots(bindingSlots) {
    }

    /**
     * @param std::span<const Rendering::Interoperability::RenderingCommandView> commands Parsed
     *        commands in stream order
     * @return std::expected<void, std::string_view> Success, or the first failing command reason
     */
    [[nodiscard]] std::expected<void, std::string_view> dispatch(
        std::span<const Rendering::Interoperability::RenderingCommandView> commands);

private:
    [[nodiscard]] std::expected<void, std::string_view> dispatchClearDepthStencil(
        const Rendering::Interoperability::RenderingCommandView& command);

    /**
     * @param Rendering::Interoperability::RenderingCommandView& command Parsed copy-image command
     * @return std::expected<void, std::string_view> Success, or the first failing validation reason
     */
    [[nodiscard]] std::expected<void, std::string_view> dispatchBindGraphicsPipeline(
        const Rendering::Interoperability::RenderingCommandView& command);

    [[nodiscard]] std::expected<void, std::string_view> dispatchSetViewport(
        const Rendering::Interoperability::RenderingCommandView& command);

    [[nodiscard]] std::expected<void, std::string_view> dispatchSetScissor(
        const Rendering::Interoperability::RenderingCommandView& command);

    [[nodiscard]] std::expected<void, std::string_view> dispatchDraw(
        const Rendering::Interoperability::RenderingCommandView& command);

    [[nodiscard]] std::expected<void, std::string_view> dispatchCopyImage(
        const Rendering::Interoperability::RenderingCommandView& command);

    [[nodiscard]] std::expected<void, std::string_view> dispatchPushConstants(
        const Rendering::Interoperability::RenderingCommandView& command);

    [[nodiscard]] std::expected<void, std::string_view> dispatchBindResourceBindings(
        const Rendering::Interoperability::RenderingCommandView& command);

    const VulkanSlotResolver& m_slot_resolver;
    std::span<const Rendering::Interoperability::ResourceSlot> m_slots;
    const RenderingCommandBindingState& m_binding_state;
    RenderingCommandSink& m_sink;
    std::span<const Rendering::Interoperability::SlotSelection> m_pipeline_slots;
    std::span<const Rendering::Interoperability::SlotSelection> m_binding_slots;
};

} // namespace BarriEww
