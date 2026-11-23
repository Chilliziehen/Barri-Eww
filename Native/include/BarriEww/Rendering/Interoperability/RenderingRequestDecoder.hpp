#pragma once

#include "BarriEww/Rendering/Foundation/CompletionToken.hpp"
#include "BarriEww/Rendering/Foundation/ResourceRange.hpp"
#include "BarriEww/Rendering/Interoperability/BufferDescription.hpp"
#include "BarriEww/Rendering/Interoperability/GraphOutputDeclaration.hpp"
#include "BarriEww/Rendering/Interoperability/ImageDescription.hpp"
#include "BarriEww/Rendering/Interoperability/BindingLayout.hpp"
#include "BarriEww/Rendering/Interoperability/LayoutBinding.hpp"
#include "BarriEww/Rendering/Interoperability/MaterialRequest.hpp"
#include "BarriEww/Rendering/Interoperability/MaterialTexture.hpp"
#include "BarriEww/Rendering/Interoperability/Pipeline.hpp"
#include "BarriEww/Rendering/Interoperability/Sampler.hpp"
#include "BarriEww/Rendering/Interoperability/ShaderBlob.hpp"
#include "BarriEww/Rendering/Interoperability/PassAttachmentDescription.hpp"
#include "BarriEww/Rendering/Interoperability/PlannedPassDescription.hpp"
#include "BarriEww/Rendering/Interoperability/PlannedResourceUse.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingProtocol.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingScopeDescription.hpp"
#include "BarriEww/Rendering/Interoperability/ResourceLifetime.hpp"
#include "BarriEww/Rendering/Interoperability/ResourceRequest.hpp"
#include "BarriEww/Rendering/Interoperability/ResourceUpload.hpp"
#include "BarriEww/Rendering/Interoperability/RuntimeCreate.hpp"
#include "BarriEww/Rendering/Interoperability/CommandStream.hpp"
#include "BarriEww/Rendering/Interoperability/ExecutionDependency.hpp"
#include "BarriEww/Rendering/Interoperability/ReadbackRequest.hpp"
#include "BarriEww/Rendering/Interoperability/RenderTask.hpp"
#include "BarriEww/Rendering/Interoperability/ResourceSlot.hpp"
#include "BarriEww/Rendering/Interoperability/RuntimeLimits.hpp"
#include "BarriEww/Rendering/Interoperability/SlotSelection.hpp"
#include "BarriEww/Rendering/Interoperability/SubmissionBatch.hpp"
#include "BarriEww/Rendering/Interoperability/SynchronizationRequirement.hpp"

#include <cstddef>
#include <cstdint>
#include <expected>
#include <optional>
#include <span>
#include <string_view>
#include <vector>

namespace BarriEww::Rendering::Interoperability {

/** One directory entry of the 0.2 request envelope. */
struct RenderingSectionEntry {
    std::uint32_t m_type = 0u;
    std::uint32_t m_stride = 0u;
    std::uint64_t m_byte_offset = 0u;
    std::uint64_t m_element_count = 0u;
    std::uint64_t m_byte_size = 0u;
};

/**
 * @note ThreadSafety: Immutable view over borrowed request bytes; the caller keeps them alive.
 * Decoded header and directory of one 0.2 rendering request envelope. Section payloads are returned
 * as borrowed spans that must not outlive the request buffer.
 */
class RenderingRequestView {
public:
    static constexpr std::uint32_t m_magic = RenderingProtocol::m_request_magic;
    static constexpr std::uint16_t m_major_version = RenderingProtocol::m_major_version;
    static constexpr std::uint16_t m_minor_version = RenderingProtocol::m_minor_version;
    static constexpr std::uint32_t m_header_byte_size = RenderingProtocol::m_header_byte_size;

    RenderingRequestView(std::span<const std::byte> request_bytes,
                         std::uint32_t operation_code, std::uint64_t request_sequence,
                         std::uint64_t graph_identifier, std::uint64_t definition_revision,
                         std::uint64_t execution_sequence, std::uint64_t view_identifier,
                         std::uint64_t frame_table_token,
                         std::vector<RenderingSectionEntry> sections)
        : m_request_bytes(request_bytes),
          m_operation_code(operation_code),
          m_request_sequence(request_sequence),
          m_graph_identifier(graph_identifier),
          m_definition_revision(definition_revision),
          m_execution_sequence(execution_sequence),
          m_view_identifier(view_identifier),
          m_frame_table_token(frame_table_token),
          m_sections(std::move(sections)) {}

    [[nodiscard]] std::uint32_t getOperationCode() const noexcept { return m_operation_code; }
    [[nodiscard]] std::uint64_t getRequestSequence() const noexcept { return m_request_sequence; }
    [[nodiscard]] std::uint64_t getGraphIdentifier() const noexcept { return m_graph_identifier; }
    [[nodiscard]] std::uint64_t getDefinitionRevision() const noexcept {
        return m_definition_revision;
    }
    [[nodiscard]] std::uint64_t getExecutionSequence() const noexcept {
        return m_execution_sequence;
    }
    [[nodiscard]] std::uint64_t getViewIdentifier() const noexcept { return m_view_identifier; }
    [[nodiscard]] std::uint64_t getFrameTableToken() const noexcept { return m_frame_table_token; }
    [[nodiscard]] const std::vector<RenderingSectionEntry>& getSections() const noexcept {
        return m_sections;
    }

    /**
     * @param std::uint32_t section_type Registered section code to find
     * @return std::optional<RenderingSectionEntry> Entry, or nullopt when the section is absent
     */
    [[nodiscard]] std::optional<RenderingSectionEntry> findSection(
        std::uint32_t section_type) const noexcept {
        for (const RenderingSectionEntry& section : m_sections) {
            if (section.m_type == section_type) {
                return section;
            }
        }
        return std::nullopt;
    }

    /**
     * @param RenderingSectionEntry section Entry to address
     * @return std::span<const std::byte> Borrowed payload bytes of that entry
     */
    [[nodiscard]] std::span<const std::byte> payloadOf(
        const RenderingSectionEntry& section) const noexcept {
        return m_request_bytes.subspan(static_cast<std::size_t>(section.m_byte_offset),
                                       static_cast<std::size_t>(section.m_byte_size));
    }

private:
    std::span<const std::byte> m_request_bytes;
    std::uint32_t m_operation_code;
    std::uint64_t m_request_sequence;
    std::uint64_t m_graph_identifier;
    std::uint64_t m_definition_revision;
    std::uint64_t m_execution_sequence;
    std::uint64_t m_view_identifier;
    std::uint64_t m_frame_table_token;
    std::vector<RenderingSectionEntry> m_sections;
};

/**
 * @note ThreadSafety: Immutable value over borrowed request bytes; the caller keeps them alive.
 * Validated plan records of one realize request. Every window, identifier and name has already been
 * checked against the section it references, so consumers never re-derive indices.
 */
struct RenderingPlanSections {
    std::vector<std::uint64_t> m_identifiers;
    std::vector<PlannedPassDescription> m_planned_passes;
    std::vector<RenderingScopeDescription> m_rendering_scopes;
    std::vector<PassAttachmentDescription> m_pass_attachments;
    std::vector<PlannedResourceUse> m_planned_resource_uses;
    std::vector<SynchronizationRequirement> m_synchronization_requirements;
    std::vector<GraphOutputDeclaration> m_graph_outputs;
    std::vector<ResourceLifetime> m_resource_lifetimes;
    std::span<const std::byte> m_data_bytes;
};

/**
 * @note ThreadSafety: Immutable value over borrowed request bytes; the caller keeps them alive.
 * Validated resource records of one realize request: requests, their descriptions, the initial
 * ranges, producer tokens and uploads, with every window and index already cross-checked.
 */
struct RenderingResourceSections {
    std::vector<ResourceRequestDescription> m_requests;
    std::vector<ImageDescription> m_image_descriptions;
    std::vector<BufferDescription> m_buffer_descriptions;
    std::vector<Foundation::ResourceRange> m_ranges;
    std::vector<Foundation::CompletionToken> m_completion_tokens;
    std::vector<ResourceUpload> m_uploads;
    std::span<const std::byte> m_data_bytes;
};

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated bootstrap records of one create request: the borrowed handles and the budgets the
 * runtime is created with.
 */
struct RenderingCreateSections {
    RuntimeCreate m_create;
    RuntimeLimits m_limits;
};

/**
 * @note ThreadSafety: Immutable value over borrowed request bytes; the caller keeps them alive.
 * Validated enqueue records of one execution: tasks, batches, dependencies, command streams and
 * the frame table slots they bind. Every window, index and blob bound has already been checked.
 */
struct RenderingEnqueueSections {
    std::vector<RenderTask> m_render_tasks;
    std::vector<SubmissionBatch> m_submission_batches;
    std::vector<ExecutionDependency> m_dependencies;
    std::vector<std::uint32_t> m_use_indices;
    std::vector<CommandStream> m_command_streams;
    std::vector<ResourceSlot> m_resource_slots;
    std::vector<SlotSelection> m_binding_slots;
    std::vector<SlotSelection> m_pipeline_slots;
    std::span<const std::byte> m_command_bytes;
    std::span<const std::byte> m_table_module_bytes;
    std::span<const std::byte> m_identifiers;
};

/**
 * @note ThreadSafety: Immutable value over borrowed request bytes; the caller keeps them alive.
 * Validated material, binding and pipeline records of one realize request, with their cross-table
 * indices and shader blob bounds already checked.
 */
struct RenderingMaterialSections {
    std::vector<MaterialRequest> m_material_requests;
    std::vector<MaterialTexture> m_material_textures;
    std::vector<Sampler> m_samplers;
    std::vector<BindingLayout> m_binding_layouts;
    std::vector<LayoutBinding> m_layout_bindings;
    std::vector<Pipeline> m_pipelines;
    std::vector<ShaderBlob> m_shader_blobs;
    std::span<const std::byte> m_data_bytes;
};

/**
 * @note ThreadSafety: Stateless; parses borrowed bytes on the calling thread.
 * Decodes and validates the 0.2 request envelope and its plan records. Every structural rule of the
 * protocol is checked before any section payload is exposed.
 */
class RenderingRequestDecoder {
public:
    /**
     * @param std::span<const std::byte> request_bytes Borrowed request bytes
     * @return std::expected<RenderingRequestView, std::string_view> Decoded view or a stable reason
     */
    [[nodiscard]] static std::expected<RenderingRequestView, std::string_view> decode(
        std::span<const std::byte> request_bytes) noexcept;

    /**
     * @param RenderingRequestView request Decoded envelope
     * @return std::expected<RenderingPlanSections, std::string_view> Validated plan records, or a
     *         stable reason when a section, a window or a cross reference is invalid
     */
    [[nodiscard]] static std::expected<RenderingPlanSections, std::string_view> decodeRenderingPlan(
        const RenderingRequestView& request) noexcept;

    /**
     * @param RenderingRequestView request Decoded envelope
     * @return std::expected<RenderingResourceSections, std::string_view> Validated resource
     *         records, or a stable reason when an index, a range or an upload is invalid
     */
    [[nodiscard]] static std::expected<RenderingResourceSections, std::string_view>
    decodeResourceSections(const RenderingRequestView& request) noexcept;

    /**
     * @param RenderingRequestView request Decoded envelope
     * @return std::expected<RenderingMaterialSections, std::string_view> Validated material
     *         records, or a stable reason when an index, a code or a blob is invalid
     */
    [[nodiscard]] static std::expected<RenderingMaterialSections, std::string_view>
    decodeMaterialSections(const RenderingRequestView& request) noexcept;

    /**
     * @param RenderingRequestView request Decoded envelope
     * @return std::expected<RenderingCreateSections, std::string_view> Validated create records, or
     *         a stable reason when a budget, a handle or a capability bit is invalid
     */
    [[nodiscard]] static std::expected<RenderingCreateSections, std::string_view>
    decodeCreateSections(const RenderingRequestView& request) noexcept;

    /**
     * @param RenderingRequestView request Decoded envelope
     * @return std::expected<RenderingEnqueueSections, std::string_view> Validated enqueue records,
     *         or a stable reason when a window, an index or a blob bound is invalid
     */
    [[nodiscard]] static std::expected<RenderingEnqueueSections, std::string_view>
    decodeEnqueueSections(const RenderingRequestView& request) noexcept;

    /**
     * @param RenderingRequestView request Decoded envelope
     * @return std::expected<ReadbackRequest, std::string_view> Validated readback request, or a
     *         stable reason when the name or the byte range is invalid
     */
    [[nodiscard]] static std::expected<ReadbackRequest, std::string_view> decodeReadbackRequest(
        const RenderingRequestView& request) noexcept;
};

} // namespace BarriEww::Rendering::Interoperability
