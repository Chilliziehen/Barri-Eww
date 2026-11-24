#include "BarriEww/Vulkan/VulkanSlotResolver.hpp"
#include "BarriEww/Rendering/Interoperability/FrameResourceTable.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstdint>
#include <optional>
#include <span>
#include <vector>

using namespace BarriEww;
using namespace BarriEww::Rendering;
using namespace BarriEww::Rendering::Interoperability;

namespace {

class FakeBackingAccess final : public VulkanBackingAccess {
public:
    std::optional<VulkanBufferHandles> getBuffer(
        std::uint64_t backingIdentifier) const noexcept override {
        if (backingIdentifier != m_buffer_backing_identifier) {
            return std::nullopt;
        }
        VulkanBufferHandles handles;
        handles.m_buffer = reinterpret_cast<VkBuffer>(static_cast<std::uintptr_t>(77u));
        handles.m_byte_size = 4096u;
        return handles;
    }

    std::optional<VulkanImageHandles> getImage(
        std::uint64_t backingIdentifier) const noexcept override {
        if (backingIdentifier != m_image_backing_identifier) {
            return std::nullopt;
        }
        VulkanImageHandles handles;
        handles.m_image = reinterpret_cast<VkImage>(static_cast<std::uintptr_t>(88u));
        return handles;
    }

    std::uint64_t m_buffer_backing_identifier = 1u;
    std::uint64_t m_image_backing_identifier = 2u;
};

Foundation::ResourceHandle makeBufferHandle() {
    return Foundation::ResourceHandle{5u, 1u, 4u, Foundation::ResourceKind::BUFFER};
}

Foundation::ResourceHandle makeImageHandle() {
    return Foundation::ResourceHandle{5u, 3u, 9u, Foundation::ResourceKind::IMAGE};
}

FrameResourceEntry makeEntry(const Foundation::ResourceHandle& handle,
                             std::uint64_t backingIdentifier) {
    FrameResourceEntry entry;
    entry.m_resource_handle = handle;
    entry.m_backing_identifier = backingIdentifier;
    entry.m_backing_generation = 1u;
    entry.m_table_entry_identifier = 1u;
    return entry;
}

RenderingResourceSections makeResourceSections() {
    RenderingResourceSections resources;
    ResourceRequestDescription bufferRequest;
    bufferRequest.m_resource_handle = makeBufferHandle();
    bufferRequest.m_description_kind = 2u;
    bufferRequest.m_description_index = 0u;
    resources.m_requests.push_back(bufferRequest);
    ResourceRequestDescription imageRequest;
    imageRequest.m_resource_handle = makeImageHandle();
    imageRequest.m_description_kind = 1u;
    imageRequest.m_description_index = 0u;
    resources.m_requests.push_back(imageRequest);
    BufferDescription bufferDescription;
    bufferDescription.m_byte_size = 4096u;
    bufferDescription.m_alignment = 256u;
    bufferDescription.m_usage_mask = 256u;
    bufferDescription.m_memory_kind = CommandStreamBufferMemoryKind::HostVisiblePersistentMapped;
    resources.m_buffer_descriptions.push_back(bufferDescription);
    ImageDescription imageDescription;
    imageDescription.m_format = 1u;
    imageDescription.m_width = 320u;
    imageDescription.m_height = 240u;
    imageDescription.m_depth = 1u;
    imageDescription.m_mipmap_level_count = 1u;
    imageDescription.m_layer_count = 1u;
    imageDescription.m_sample_count = 1u;
    imageDescription.m_dimension = Resources::ImageDimension::TWO_DIMENSIONAL;
    imageDescription.m_usage_mask = 1u | 2u;
    resources.m_image_descriptions.push_back(imageDescription);
    return resources;
}

ResourceSlot makeBufferSlot() {
    ResourceSlot slot;
    slot.m_resource_handle = makeBufferHandle();
    slot.m_resource_range = Foundation::ResourceRange{
        Foundation::ResourceRangeKind::BUFFER_BYTES, 0u, 0u, 0u, 0u, 0u, 16u, 16u};
    slot.m_view_format = 0u;
    slot.m_view_kind = 1u;
    slot.m_table_entry_identifier = 300u;
    return slot;
}

ResourceSlot makeImageSlot() {
    ResourceSlot slot;
    slot.m_resource_handle = makeImageHandle();
    slot.m_resource_range = Foundation::ResourceRange{
        Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES, 1u, 0u, 1u, 0u, 1u, 0u, 0u};
    slot.m_view_format = 1u;
    slot.m_view_kind = 3u;
    slot.m_table_entry_identifier = 301u;
    return slot;
}

} // namespace

TEST_CASE("Slot resolver maps resource slots onto backend objects") {
    FakeBackingAccess backingAccess;
    const RenderingResourceSections resources = makeResourceSections();
    const std::vector<FrameResourceEntry> entries{makeEntry(makeBufferHandle(), 1u),
                                                  makeEntry(makeImageHandle(), 2u)};
    const VulkanSlotResolver resolver(backingAccess, entries, resources);

    const auto bufferSlot = resolver.resolveResource(makeBufferSlot());
    REQUIRE(bufferSlot.has_value());
    REQUIRE_FALSE(bufferSlot->m_is_image);
    REQUIRE(bufferSlot->m_buffer
            == reinterpret_cast<VkBuffer>(static_cast<std::uintptr_t>(77u)));
    REQUIRE(bufferSlot->m_byte_offset == 16u);
    REQUIRE(bufferSlot->m_byte_length == 16u);
    REQUIRE(bufferSlot->m_table_entry_identifier == 300u);

    const auto imageSlot = resolver.resolveResource(makeImageSlot());
    REQUIRE(imageSlot.has_value());
    REQUIRE(imageSlot->m_is_image);
    REQUIRE(imageSlot->m_image
            == reinterpret_cast<VkImage>(static_cast<std::uintptr_t>(88u)));
    REQUIRE(imageSlot->m_view_format == VK_FORMAT_R8G8B8A8_UNORM);
    REQUIRE(imageSlot->m_mipmap_level_count == 1u);
    REQUIRE(imageSlot->m_array_layer_count == 1u);
}

TEST_CASE("Slot resolver rejects stale handles and missing backings") {
    FakeBackingAccess backingAccess;
    const RenderingResourceSections resources = makeResourceSections();
    const std::vector<FrameResourceEntry> entries{makeEntry(makeBufferHandle(), 1u),
                                                  makeEntry(makeImageHandle(), 2u)};
    const VulkanSlotResolver resolver(backingAccess, entries, resources);

    SECTION("handle outside the frame table") {
        ResourceSlot slot = makeBufferSlot();
        slot.m_resource_handle = Foundation::ResourceHandle{5u, 9u, 4u,
                                                            Foundation::ResourceKind::BUFFER};
        REQUIRE_FALSE(resolver.resolveResource(slot).has_value());
    }
    SECTION("backing was destroyed") {
        FakeBackingAccess staleAccess;
        staleAccess.m_buffer_backing_identifier = 42u;
        const VulkanSlotResolver staleResolver(staleAccess, entries, resources);
        REQUIRE_FALSE(staleResolver.resolveResource(makeBufferSlot()).has_value());
    }
    SECTION("image slot without a view format") {
        ResourceSlot slot = makeImageSlot();
        slot.m_view_format = 0u;
        REQUIRE_FALSE(resolver.resolveResource(slot).has_value());
    }
    SECTION("image slot names a buffer handle") {
        ResourceSlot slot = makeImageSlot();
        slot.m_resource_handle = makeBufferHandle();
        REQUIRE_FALSE(resolver.resolveResource(slot).has_value());
    }
}

TEST_CASE("Slot resolver resolves bindings and pipelines from materialized objects") {
    FakeBackingAccess backingAccess;
    const RenderingResourceSections resources = makeResourceSections();
    const std::vector<FrameResourceEntry> entries;
    SlotSelection selection;
    selection.m_selection_identifier = 400u;
    selection.m_plan_identifier = 401u;

    SECTION("without a materialized table every lookup fails") {
        const VulkanSlotResolver resolver(backingAccess, entries, resources);
        REQUIRE_FALSE(resolver.resolveBinding(selection).has_value());
        REQUIRE_FALSE(resolver.resolvePipeline(selection).has_value());
        REQUIRE_FALSE(resolver.resolvePipelineLayout(selection).has_value());
    }
    SECTION("with materialized objects every lookup succeeds") {
        VulkanSlotObjects slotObjects;
        slotObjects.registerBinding(
            400u, reinterpret_cast<VkDescriptorSet>(static_cast<std::uintptr_t>(55u)));
        slotObjects.registerPipeline(
            400u, reinterpret_cast<VkPipeline>(static_cast<std::uintptr_t>(66u)),
            reinterpret_cast<VkPipelineLayout>(static_cast<std::uintptr_t>(67u)));
        const VulkanSlotResolver resolver(backingAccess, entries, resources, &slotObjects);

        REQUIRE(resolver.resolveBinding(selection).value()
                == reinterpret_cast<VkDescriptorSet>(static_cast<std::uintptr_t>(55u)));
        REQUIRE(resolver.resolvePipeline(selection).value()
                == reinterpret_cast<VkPipeline>(static_cast<std::uintptr_t>(66u)));
        REQUIRE(resolver.resolvePipelineLayout(selection).value()
                == reinterpret_cast<VkPipelineLayout>(static_cast<std::uintptr_t>(67u)));
    }
    SECTION("unknown identifiers stay unresolved") {
        VulkanSlotObjects slotObjects;
        const VulkanSlotResolver resolver(backingAccess, entries, resources, &slotObjects);
        REQUIRE_FALSE(resolver.resolveBinding(selection).has_value());
        REQUIRE_FALSE(resolver.resolvePipeline(selection).has_value());
    }
}
