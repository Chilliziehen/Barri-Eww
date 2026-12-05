#pragma once

#include "BarriEww/Rendering/Foundation/ResourceHandle.hpp"
#include "BarriEww/Rendering/Foundation/ResourceRange.hpp"
#include "BarriEww/Rendering/Graph/RenderingVocabulary.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"

#include <cstdint>
#include <functional>
#include <memory>
#include <string>
#include <utility>
#include <vector>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One named graph output of a realized frame: the name a caller uses for a readback, the leaf it
 * addresses and the hand-off kind. It never exposes a backend handle.
 */
struct FrameOutputEntry {
    std::string m_output_name;
    Foundation::ResourceHandle m_resource_handle;
    Foundation::ResourceRange m_resource_range;
    Graph::GraphOutputKind m_output_kind = Graph::GraphOutputKind::PRESENTATION;
    /* Base-mip extent and texel size of an image output; zero for a buffer output. The readback
       step needs them to copy exactly the exported subresource. */
    std::uint32_t m_width = 0u;
    std::uint32_t m_height = 0u;
    std::uint32_t m_depth = 0u;
    std::uint32_t m_texel_byte_size = 0u;
};

/**
 * @note ThreadSafety: Immutable after publication; safe to share across threads.
 * One resolved frame resource: the logical handle, the range it covers and the physical backing
 * identity the driver assigned. It never exposes a backend handle.
 */
struct FrameResourceEntry {
    Foundation::ResourceHandle m_resource_handle;
    Foundation::ResourceRange m_resource_range;
    std::uint64_t m_backing_identifier = 0u;
    std::uint64_t m_backing_generation = 0u;
    std::uint64_t m_capability_mask = 0u;
    std::uint64_t m_table_entry_identifier = 0u;
    /* Neutral format code an image was realized under; zero for a buffer. The realize input is
       gone by enqueue, so a sampled view's format can only come from here. Kept last so the
       positional initializers of the resolved identity keep their meaning. */
    std::uint32_t m_format = 0u;
};

/**
 * @note ThreadSafety: Entries are immutable after publication; ownership transfers to the table
 * registry and the backings are destroyed when the table owner reference is released.
 * Published frame table: every requested resource resolved to a physical backing, plus the
 * bookkeeping the release path needs to destroy exactly those backings.
 */
class FrameResourceTable {
public:
    FrameResourceTable(std::uint64_t tableToken, std::vector<FrameResourceEntry> entries,
                       std::function<void(FrameResourceTable&)> releaseCallback = {})
        : m_table_token(tableToken),
          m_entries(std::move(entries)),
          m_release_callback(std::move(releaseCallback)) {
    }

    /**
     * @note ThreadSafety: Runs when the last reference dies; the runtime must still be alive.
     */
    ~FrameResourceTable() {
        if (m_release_callback) {
            m_release_callback(*this);
        }
    }

    FrameResourceTable(const FrameResourceTable&) = delete;
    FrameResourceTable& operator=(const FrameResourceTable&) = delete;

    [[nodiscard]] std::uint64_t getTableToken() const noexcept { return m_table_token; }
    [[nodiscard]] const std::vector<FrameResourceEntry>& getEntries() const noexcept {
        return m_entries;
    }

    /**
     * @note ThreadSafety: Set once before publication.
     * Material, binding, pipeline and shader records the frame was realized with, plus their owned
     * data bytes, so enqueue can materialize descriptor sets and pipelines without the realize
     * input. Null means the frame was realized without material sections.
     *
     * @param std::shared_ptr<const RenderingMaterialSections> materials Retained sections
     * @param std::vector<std::byte> materialDataBytes Owned DATA_BYTES of those sections
     */
    void retainMaterialSections(std::shared_ptr<const RenderingMaterialSections> materials,
                                std::vector<std::byte> materialDataBytes) {
        m_materials = std::move(materials);
        m_material_data_bytes = std::move(materialDataBytes);
    }

    [[nodiscard]] const std::shared_ptr<const RenderingMaterialSections>& getMaterials()
        const noexcept {
        return m_materials;
    }

    [[nodiscard]] const std::vector<std::byte>& getMaterialDataBytes() const noexcept {
        return m_material_data_bytes;
    }

    /**
     * @note ThreadSafety: Set once before publication.
     * Named outputs of the realized plan, so a readback request can resolve its output name to a
     * frame resource without the realize input.
     *
     * @param std::vector<FrameOutputEntry> outputs Resolved named outputs
     */
    void retainOutputs(std::vector<FrameOutputEntry> outputs) {
        m_outputs = std::move(outputs);
    }

    [[nodiscard]] const std::vector<FrameOutputEntry>& getOutputs() const noexcept {
        return m_outputs;
    }

    /**
     * @note ThreadSafety: Set once before publication.
     * Rendering scopes and their attachments, so the recorder can honour a clear/load contract
     * without the realize input.
     *
     * @param std::vector<RenderingScopeDescription> scopes Frozen scopes of the plan
     * @param std::vector<PassAttachmentDescription> attachments Their attachment rows
     */
    void retainRenderScopes(std::vector<RenderingScopeDescription> scopes,
                            std::vector<PassAttachmentDescription> attachments) {
        m_render_scopes = std::move(scopes);
        m_pass_attachments = std::move(attachments);
    }

    [[nodiscard]] const std::vector<RenderingScopeDescription>& getRenderScopes() const noexcept {
        return m_render_scopes;
    }

    [[nodiscard]] const std::vector<PassAttachmentDescription>& getPassAttachments()
        const noexcept {
        return m_pass_attachments;
    }

    /**
     * @param std::uint64_t scopeIdentifier Scope to resolve
     * @return const RenderingScopeDescription* Scope, or null when the frame has none
     */
    [[nodiscard]] const RenderingScopeDescription* findScope(std::uint64_t scopeIdentifier)
        const noexcept {
        for (const RenderingScopeDescription& scope : m_render_scopes) {
            if (scope.m_scope_identifier == scopeIdentifier) {
                return &scope;
            }
        }
        return nullptr;
    }

    /**
     * @param const std::string& outputName Named output to resolve
     * @return const FrameOutputEntry* Entry, or null when the name is not a realized output
     */
    [[nodiscard]] const FrameOutputEntry* findOutput(const std::string& outputName)
        const noexcept {
        for (const FrameOutputEntry& output : m_outputs) {
            if (output.m_output_name == outputName) {
                return &output;
            }
        }
        return nullptr;
    }

private:
    std::uint64_t m_table_token;
    std::vector<FrameResourceEntry> m_entries;
    std::function<void(FrameResourceTable&)> m_release_callback;
    std::shared_ptr<const RenderingMaterialSections> m_materials;
    std::vector<std::byte> m_material_data_bytes;
    std::vector<FrameOutputEntry> m_outputs;
    std::vector<RenderingScopeDescription> m_render_scopes;
    std::vector<PassAttachmentDescription> m_pass_attachments;
};

} // namespace BarriEww::Rendering::Interoperability
