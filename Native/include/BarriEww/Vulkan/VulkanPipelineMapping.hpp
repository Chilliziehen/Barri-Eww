#pragma once

#include "BarriEww/CommandStream/CommandStreamCompareOperation.hpp"
#include "BarriEww/CommandStream/CommandStreamCullMode.hpp"
#include "BarriEww/CommandStream/CommandStreamFrontFace.hpp"
#include "BarriEww/CommandStream/CommandStreamPrimitiveTopology.hpp"
#include "BarriEww/Rendering/Bindings/RenderingBindingsVocabulary.hpp"

#include <array>
#include <cstdint>
#include <optional>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Pure functions; safe to call from any thread.
 * Maps the neutral pipeline state onto Vulkan enums. Unsupported values are rejected instead of
 * approximated, and the blend mapping only produces the documented presets.
 */
[[nodiscard]] std::optional<VkPrimitiveTopology> mapPrimitiveTopology(
    CommandStreamPrimitiveTopology topology) noexcept;

[[nodiscard]] std::optional<VkCullModeFlags> mapCullMode(
    CommandStreamCullMode cullMode) noexcept;

[[nodiscard]] std::optional<VkFrontFace> mapFrontFace(
    CommandStreamFrontFace frontFace) noexcept;

[[nodiscard]] std::optional<VkCompareOp> mapCompareOperation(
    CommandStreamCompareOperation compareOperation) noexcept;

/**
 * @param Rendering::Bindings::PipelineBlendPreset blendPreset Neutral preset
 * @param VkPipelineColorBlendAttachmentState& attachment Receives the state
 * @return bool Whether the preset is encodable
 */
[[nodiscard]] bool buildColorBlendAttachment(
    Rendering::Bindings::PipelineBlendPreset blendPreset,
    VkPipelineColorBlendAttachmentState& attachment) noexcept;

/**
 * @param std::uint32_t dynamicStateMask Neutral bits (VIEWPORT/SCISSOR)
 * @param std::array<VkDynamicState, 2>& dynamicStates Receives the states
 * @return std::uint32_t Number of states written; zero when the mask has unknown bits
 */
[[nodiscard]] std::uint32_t buildDynamicStates(std::uint32_t dynamicStateMask,
                                               std::array<VkDynamicState, 2>& dynamicStates) noexcept;

} // namespace BarriEww
