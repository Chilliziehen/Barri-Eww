#include "BarriEww/Vulkan/VulkanDescriptorMapping.hpp"

namespace BarriEww {

std::optional<VkDescriptorType> mapDescriptorType(
    Rendering::Bindings::DescriptorKind descriptorKind) noexcept {
    switch (descriptorKind) {
        case Rendering::Bindings::DescriptorKind::SAMPLER: return VK_DESCRIPTOR_TYPE_SAMPLER;
        case Rendering::Bindings::DescriptorKind::COMBINED_IMAGE_SAMPLER:
            return VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
        case Rendering::Bindings::DescriptorKind::SAMPLED_IMAGE:
            return VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE;
        case Rendering::Bindings::DescriptorKind::STORAGE_IMAGE:
            return VK_DESCRIPTOR_TYPE_STORAGE_IMAGE;
        case Rendering::Bindings::DescriptorKind::UNIFORM_BUFFER:
            return VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER;
        case Rendering::Bindings::DescriptorKind::STORAGE_BUFFER:
            return VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
        default: return std::nullopt;
    }
}

std::optional<VkShaderStageFlags> mapDescriptorStageMask(std::uint32_t stageMask) noexcept {
    constexpr std::uint32_t definedStageBits =
        Rendering::Bindings::m_stage_vertex | Rendering::Bindings::m_stage_fragment | Rendering::Bindings::m_stage_compute;
    if (stageMask == 0u || (stageMask & ~definedStageBits) != 0u) {
        return std::nullopt;
    }
    VkShaderStageFlags stageFlags = 0u;
    if ((stageMask & Rendering::Bindings::m_stage_vertex) != 0u) {
        stageFlags |= VK_SHADER_STAGE_VERTEX_BIT;
    }
    if ((stageMask & Rendering::Bindings::m_stage_fragment) != 0u) {
        stageFlags |= VK_SHADER_STAGE_FRAGMENT_BIT;
    }
    if ((stageMask & Rendering::Bindings::m_stage_compute) != 0u) {
        stageFlags |= VK_SHADER_STAGE_COMPUTE_BIT;
    }
    return stageFlags;
}

std::optional<VkDescriptorSetLayoutBinding> buildDescriptorSetLayoutBinding(
    const VulkanDescriptorBindingInput& input) noexcept {
    if (input.m_descriptor_count == 0u) {
        return std::nullopt;
    }
    const std::optional<VkDescriptorType> descriptorType =
        mapDescriptorType(input.m_descriptor_kind);
    const std::optional<VkShaderStageFlags> stageFlags =
        mapDescriptorStageMask(input.m_stage_mask);
    if (!descriptorType.has_value() || !stageFlags.has_value()) {
        return std::nullopt;
    }
    VkDescriptorSetLayoutBinding layoutBinding{};
    layoutBinding.binding = input.m_binding_number;
    layoutBinding.descriptorType = descriptorType.value();
    layoutBinding.descriptorCount = input.m_descriptor_count;
    layoutBinding.stageFlags = stageFlags.value();
    layoutBinding.pImmutableSamplers = nullptr;
    return layoutBinding;
}

std::uint32_t totalDescriptorCount(std::uint32_t bindingCount,
                                   const VulkanDescriptorBindingInput* inputs) noexcept {
    std::uint32_t descriptorCount = 0u;
    for (std::uint32_t bindingIndex = 0u; bindingIndex < bindingCount; ++bindingIndex) {
        descriptorCount += inputs[bindingIndex].m_descriptor_count;
    }
    return descriptorCount;
}

} // namespace BarriEww
