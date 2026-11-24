#include "BarriEww/Vulkan/VulkanPipelineMapping.hpp"

namespace BarriEww {

std::optional<VkPrimitiveTopology> mapPrimitiveTopology(
    CommandStreamPrimitiveTopology topology) noexcept {
    switch (topology) {
        case CommandStreamPrimitiveTopology::PointList: return VK_PRIMITIVE_TOPOLOGY_POINT_LIST;
        case CommandStreamPrimitiveTopology::LineList: return VK_PRIMITIVE_TOPOLOGY_LINE_LIST;
        case CommandStreamPrimitiveTopology::LineStrip: return VK_PRIMITIVE_TOPOLOGY_LINE_STRIP;
        case CommandStreamPrimitiveTopology::TriangleList:
            return VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST;
        case CommandStreamPrimitiveTopology::TriangleStrip:
            return VK_PRIMITIVE_TOPOLOGY_TRIANGLE_STRIP;
        default: return std::nullopt;
    }
}

std::optional<VkCullModeFlags> mapCullMode(CommandStreamCullMode cullMode) noexcept {
    switch (cullMode) {
        case CommandStreamCullMode::None: return VK_CULL_MODE_NONE;
        case CommandStreamCullMode::Front: return VK_CULL_MODE_FRONT_BIT;
        case CommandStreamCullMode::Back: return VK_CULL_MODE_BACK_BIT;
        case CommandStreamCullMode::FrontAndBack: return VK_CULL_MODE_FRONT_AND_BACK;
        default: return std::nullopt;
    }
}

std::optional<VkFrontFace> mapFrontFace(CommandStreamFrontFace frontFace) noexcept {
    switch (frontFace) {
        case CommandStreamFrontFace::CounterClockwise: return VK_FRONT_FACE_COUNTER_CLOCKWISE;
        case CommandStreamFrontFace::Clockwise: return VK_FRONT_FACE_CLOCKWISE;
        default: return std::nullopt;
    }
}

std::optional<VkCompareOp> mapCompareOperation(
    CommandStreamCompareOperation compareOperation) noexcept {
    switch (compareOperation) {
        case CommandStreamCompareOperation::Never: return VK_COMPARE_OP_NEVER;
        case CommandStreamCompareOperation::Less: return VK_COMPARE_OP_LESS;
        case CommandStreamCompareOperation::Equal: return VK_COMPARE_OP_EQUAL;
        case CommandStreamCompareOperation::LessOrEqual: return VK_COMPARE_OP_LESS_OR_EQUAL;
        case CommandStreamCompareOperation::Greater: return VK_COMPARE_OP_GREATER;
        case CommandStreamCompareOperation::NotEqual: return VK_COMPARE_OP_NOT_EQUAL;
        case CommandStreamCompareOperation::GreaterOrEqual:
            return VK_COMPARE_OP_GREATER_OR_EQUAL;
        case CommandStreamCompareOperation::Always: return VK_COMPARE_OP_ALWAYS;
        default: return std::nullopt;
    }
}

bool buildColorBlendAttachment(Rendering::Bindings::PipelineBlendPreset blendPreset,
                               VkPipelineColorBlendAttachmentState& attachment) noexcept {
    attachment = VkPipelineColorBlendAttachmentState{};
    attachment.colorWriteMask = VK_COLOR_COMPONENT_R_BIT | VK_COLOR_COMPONENT_G_BIT
        | VK_COLOR_COMPONENT_B_BIT | VK_COLOR_COMPONENT_A_BIT;
    switch (blendPreset) {
        case Rendering::Bindings::PipelineBlendPreset::DISABLED:
            attachment.blendEnable = VK_FALSE;
            return true;
        case Rendering::Bindings::PipelineBlendPreset::STRAIGHT_ALPHA:
            attachment.blendEnable = VK_TRUE;
            attachment.srcColorBlendFactor = VK_BLEND_FACTOR_SRC_ALPHA;
            attachment.dstColorBlendFactor = VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA;
            attachment.colorBlendOp = VK_BLEND_OP_ADD;
            attachment.srcAlphaBlendFactor = VK_BLEND_FACTOR_ONE;
            attachment.dstAlphaBlendFactor = VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA;
            attachment.alphaBlendOp = VK_BLEND_OP_ADD;
            return true;
        case Rendering::Bindings::PipelineBlendPreset::PREMULTIPLIED_ALPHA:
            attachment.blendEnable = VK_TRUE;
            attachment.srcColorBlendFactor = VK_BLEND_FACTOR_ONE;
            attachment.dstColorBlendFactor = VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA;
            attachment.colorBlendOp = VK_BLEND_OP_ADD;
            attachment.srcAlphaBlendFactor = VK_BLEND_FACTOR_ONE;
            attachment.dstAlphaBlendFactor = VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA;
            attachment.alphaBlendOp = VK_BLEND_OP_ADD;
            return true;
        case Rendering::Bindings::PipelineBlendPreset::ADDITIVE:
            attachment.blendEnable = VK_TRUE;
            attachment.srcColorBlendFactor = VK_BLEND_FACTOR_ONE;
            attachment.dstColorBlendFactor = VK_BLEND_FACTOR_ONE;
            attachment.colorBlendOp = VK_BLEND_OP_ADD;
            attachment.srcAlphaBlendFactor = VK_BLEND_FACTOR_ONE;
            attachment.dstAlphaBlendFactor = VK_BLEND_FACTOR_ZERO;
            attachment.alphaBlendOp = VK_BLEND_OP_ADD;
            return true;
        default: return false;
    }
}

std::uint32_t buildDynamicStates(std::uint32_t dynamicStateMask,
                                 std::array<VkDynamicState, 2>& dynamicStates) noexcept {
    constexpr std::uint32_t definedBits =
        Rendering::Bindings::m_dynamic_state_viewport
        | Rendering::Bindings::m_dynamic_state_scissor;
    if ((dynamicStateMask & ~definedBits) != 0u) {
        return 0u;
    }
    std::uint32_t stateCount = 0u;
    if ((dynamicStateMask & Rendering::Bindings::m_dynamic_state_viewport) != 0u) {
        dynamicStates[stateCount++] = VK_DYNAMIC_STATE_VIEWPORT;
    }
    if ((dynamicStateMask & Rendering::Bindings::m_dynamic_state_scissor) != 0u) {
        dynamicStates[stateCount++] = VK_DYNAMIC_STATE_SCISSOR;
    }
    return stateCount;
}

} // namespace BarriEww
