#pragma once

#include <cstdint>
#include <optional>

namespace BarriEww::Rendering::Bindings {

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Descriptor kinds of the material binding vocabulary, with explicit protocol values.
 */
enum class DescriptorKind : std::uint8_t {
    SAMPLER = 1,
    COMBINED_IMAGE_SAMPLER = 2,
    SAMPLED_IMAGE = 3,
    STORAGE_IMAGE = 4,
    UNIFORM_BUFFER = 5,
    STORAGE_BUFFER = 6
};

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * How often one binding domain is refreshed.
 */
enum class BindingFrequency : std::uint8_t {
    DEVICE = 1,
    FRAME = 2,
    PASS = 3,
    MATERIAL = 4,
    OBJECT = 5
};

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Sampler filters and mipmap modes.
 */
enum class SamplerFilter : std::uint8_t {
    NEAREST = 1,
    LINEAR = 2
};

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Sampler address modes of every axis.
 */
enum class SamplerAddressMode : std::uint8_t {
    REPEAT = 1,
    MIRRORED_REPEAT = 2,
    CLAMP_TO_EDGE = 3,
    CLAMP_TO_BORDER = 4
};

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Border colour used by a clamp-to-border sampler.
 */
enum class SamplerBorderColor : std::uint8_t {
    TRANSPARENT_BLACK = 1,
    OPAQUE_BLACK = 2,
    OPAQUE_WHITE = 3
};

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Complete blend presets; only these states are encodable in the baseline protocol.
 */
enum class PipelineBlendPreset : std::uint8_t {
    DISABLED = 0,
    STRAIGHT_ALPHA = 1,
    PREMULTIPLIED_ALPHA = 2,
    ADDITIVE = 3
};

/** Stage bit of the vertex shader. */
inline constexpr std::uint32_t m_stage_vertex = 1u;
/** Stage bit of the fragment shader. */
inline constexpr std::uint32_t m_stage_fragment = 2u;
/** Stage bit of the compute shader. */
inline constexpr std::uint32_t m_stage_compute = 4u;

/** Flag bit of an optional layout binding. */
inline constexpr std::uint32_t m_layout_binding_flag_optional = 1u;

/** Dynamic state bit of the viewport. */
inline constexpr std::uint32_t m_dynamic_state_viewport = 1u;
/** Dynamic state bit of the scissor rectangle. */
inline constexpr std::uint32_t m_dynamic_state_scissor = 2u;

/** Pipeline kind of a graphics pipeline. */
inline constexpr std::uint32_t m_pipeline_kind_graphics = 1u;
/** Pipeline kind of a compute pipeline. */
inline constexpr std::uint32_t m_pipeline_kind_compute = 2u;

/** Vertex interface that reads vertices through stored addresses. */
inline constexpr std::uint32_t m_vertex_interface_vertex_pulling = 1u;

/** View kind of a buffer view. */
inline constexpr std::uint32_t m_view_kind_buffer = 1u;
/** View kind of a one-dimensional image view. */
inline constexpr std::uint32_t m_view_kind_image_one_dimensional = 2u;
/** View kind of a two-dimensional image view. */
inline constexpr std::uint32_t m_view_kind_image_two_dimensional = 3u;
/** View kind of a three-dimensional image view. */
inline constexpr std::uint32_t m_view_kind_image_three_dimensional = 4u;
/** View kind of a two-dimensional array view. */
inline constexpr std::uint32_t m_view_kind_image_two_dimensional_array = 5u;
/** View kind of a cube view. */
inline constexpr std::uint32_t m_view_kind_cube = 6u;
/** View kind of a cube array view. */
inline constexpr std::uint32_t m_view_kind_cube_array = 7u;

/**
 * @param std::uint32_t protocolCode Wire value decoded from a request
 * @return std::optional<DescriptorKind> Matching kind, or nullopt when unknown
 */
[[nodiscard]] constexpr std::optional<DescriptorKind> descriptorKindFromProtocolCode(
    std::uint32_t protocolCode) noexcept {
    switch (protocolCode) {
        case 1: return DescriptorKind::SAMPLER;
        case 2: return DescriptorKind::COMBINED_IMAGE_SAMPLER;
        case 3: return DescriptorKind::SAMPLED_IMAGE;
        case 4: return DescriptorKind::STORAGE_IMAGE;
        case 5: return DescriptorKind::UNIFORM_BUFFER;
        case 6: return DescriptorKind::STORAGE_BUFFER;
        default: return std::nullopt;
    }
}

/**
 * @param std::uint32_t protocolCode Wire value decoded from a request
 * @return std::optional<BindingFrequency> Matching domain, or nullopt when unknown
 */
[[nodiscard]] constexpr std::optional<BindingFrequency> bindingFrequencyFromProtocolCode(
    std::uint32_t protocolCode) noexcept {
    switch (protocolCode) {
        case 1: return BindingFrequency::DEVICE;
        case 2: return BindingFrequency::FRAME;
        case 3: return BindingFrequency::PASS;
        case 4: return BindingFrequency::MATERIAL;
        case 5: return BindingFrequency::OBJECT;
        default: return std::nullopt;
    }
}

/**
 * @param std::uint32_t protocolCode Wire value decoded from a request
 * @return std::optional<SamplerFilter> Matching filter, or nullopt when unknown
 */
[[nodiscard]] constexpr std::optional<SamplerFilter> samplerFilterFromProtocolCode(
    std::uint32_t protocolCode) noexcept {
    switch (protocolCode) {
        case 1: return SamplerFilter::NEAREST;
        case 2: return SamplerFilter::LINEAR;
        default: return std::nullopt;
    }
}

/**
 * @param std::uint32_t protocolCode Wire value decoded from a request
 * @return std::optional<SamplerAddressMode> Matching mode, or nullopt when unknown
 */
[[nodiscard]] constexpr std::optional<SamplerAddressMode> samplerAddressModeFromProtocolCode(
    std::uint32_t protocolCode) noexcept {
    switch (protocolCode) {
        case 1: return SamplerAddressMode::REPEAT;
        case 2: return SamplerAddressMode::MIRRORED_REPEAT;
        case 3: return SamplerAddressMode::CLAMP_TO_EDGE;
        case 4: return SamplerAddressMode::CLAMP_TO_BORDER;
        default: return std::nullopt;
    }
}

/**
 * @param std::uint32_t protocolCode Wire value decoded from a request
 * @return std::optional<SamplerBorderColor> Matching colour, or nullopt when unknown
 */
[[nodiscard]] constexpr std::optional<SamplerBorderColor> samplerBorderColorFromProtocolCode(
    std::uint32_t protocolCode) noexcept {
    switch (protocolCode) {
        case 1: return SamplerBorderColor::TRANSPARENT_BLACK;
        case 2: return SamplerBorderColor::OPAQUE_BLACK;
        case 3: return SamplerBorderColor::OPAQUE_WHITE;
        default: return std::nullopt;
    }
}

/**
 * @param std::uint32_t protocolCode Wire value decoded from a request
 * @return std::optional<PipelineBlendPreset> Matching preset, or nullopt when unknown
 */
[[nodiscard]] constexpr std::optional<PipelineBlendPreset> pipelineBlendPresetFromProtocolCode(
    std::uint32_t protocolCode) noexcept {
    switch (protocolCode) {
        case 0: return PipelineBlendPreset::DISABLED;
        case 1: return PipelineBlendPreset::STRAIGHT_ALPHA;
        case 2: return PipelineBlendPreset::PREMULTIPLIED_ALPHA;
        case 3: return PipelineBlendPreset::ADDITIVE;
        default: return std::nullopt;
    }
}

} // namespace BarriEww::Rendering::Bindings
