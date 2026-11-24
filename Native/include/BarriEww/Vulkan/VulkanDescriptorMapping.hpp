#pragma once

#include "BarriEww/Rendering/Bindings/RenderingBindingsVocabulary.hpp"

#include <cstdint>
#include <optional>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Pure functions; safe to call from any thread.
 * Maps one neutral descriptor kind onto VkDescriptorType. Unknown kinds are rejected instead of
 * guessed.
 *
 * @param Rendering::Bindings::DescriptorKind descriptorKind Neutral kind
 * @return std::optional<VkDescriptorType> Vulkan type, or nullopt when unsupported
 */
[[nodiscard]] std::optional<VkDescriptorType> mapDescriptorType(
    Rendering::Bindings::DescriptorKind descriptorKind) noexcept;

/**
 * @note ThreadSafety: Pure function; safe to call from any thread.
 * Maps the neutral stage mask onto VkShaderStageFlags. Ray stages are not part of the baseline and
 * are rejected.
 *
 * @param std::uint32_t stageMask Neutral stage bits
 * @return std::optional<VkShaderStageFlags> Vulkan stages, or nullopt when a bit is unknown
 */
[[nodiscard]] std::optional<VkShaderStageFlags> mapDescriptorStageMask(
    std::uint32_t stageMask) noexcept;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One neutral layout binding the allocator must encode.
 */
struct VulkanDescriptorBindingInput {
    std::uint32_t m_set_number = 0u;
    std::uint32_t m_binding_number = 0u;
    Rendering::Bindings::DescriptorKind m_descriptor_kind = Rendering::Bindings::DescriptorKind::SAMPLER;
    std::uint32_t m_descriptor_count = 0u;
    std::uint32_t m_stage_mask = 0u;
};

/**
 * @note ThreadSafety: Pure function; safe to call from any thread.
 * Builds one VkDescriptorSetLayoutBinding. A zero element count or an unknown kind/stage mask is
 * rejected.
 *
 * @param const VulkanDescriptorBindingInput& input Neutral binding
 * @return std::optional<VkDescriptorSetLayoutBinding> Vulkan binding, or nullopt
 */
[[nodiscard]] std::optional<VkDescriptorSetLayoutBinding> buildDescriptorSetLayoutBinding(
    const VulkanDescriptorBindingInput& input) noexcept;

/**
 * @note ThreadSafety: Pure function; safe to call from any thread.
 * Pool descriptor count for one layout: the sum of the element counts of its bindings.
 *
 * @param std::uint32_t bindingCount Number of bindings
 * @param const VulkanDescriptorBindingInput* inputs Binding inputs
 * @return std::uint32_t Total descriptor count
 */
[[nodiscard]] std::uint32_t totalDescriptorCount(std::uint32_t bindingCount,
                                                 const VulkanDescriptorBindingInput* inputs) noexcept;

} // namespace BarriEww
