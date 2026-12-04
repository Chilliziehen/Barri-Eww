#include "BarriEww/Vulkan/RenderingCommandDispatcher.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstddef>
#include <cstdint>
#include <optional>
#include <span>
#include <string_view>
#include <vector>

using namespace BarriEww;
using BarriEww::Rendering::Foundation::ResourceHandle;
using BarriEww::Rendering::Foundation::ResourceKind;
using BarriEww::Rendering::Foundation::ResourceRange;
using BarriEww::Rendering::Interoperability::FrameResourceEntry;
using BarriEww::Rendering::Interoperability::ImageDescription;
using BarriEww::RenderingCommandDispatcher;
using BarriEww::RenderingCommandSink;
using BarriEww::RenderingCommandBindingState;
using BarriEww::Rendering::Interoperability::RenderingCommandLayout;
using BarriEww::Rendering::Interoperability::RenderingCommandStreamParser;
using BarriEww::Rendering::Interoperability::RenderingCommandView;
using BarriEww::Rendering::Interoperability::RenderingResourceSections;
using BarriEww::Rendering::Interoperability::ResourceRequestDescription;
using BarriEww::Rendering::Interoperability::ResourceSlot;

namespace {

class FakeSlotResolverAccess final : public VulkanBackingAccess {
public:
    std::optional<VulkanBufferHandles> getBuffer(
        std::uint64_t backingIdentifier) const noexcept override {
        if (backingIdentifier != 1u) {
            return std::nullopt;
        }
        VulkanBufferHandles handles;
        handles.m_buffer = reinterpret_cast<VkBuffer>(static_cast<std::uintptr_t>(11u));
        handles.m_byte_size = 4096u;
        return handles;
    }

    std::optional<VulkanImageHandles> getImage(
        std::uint64_t backingIdentifier) const noexcept override {
        if (backingIdentifier != 2u) {
            return std::nullopt;
        }
        VulkanImageHandles handles;
        handles.m_image = reinterpret_cast<VkImage>(static_cast<std::uintptr_t>(22u));
        return handles;
    }
};

class FakeCommandSink final : public RenderingCommandSink {
public:
    void cmdTransitionImageLayout(VkImage image, VkImageLayout oldLayout,
                                  VkImageLayout newLayout, VkImageAspectFlags aspectMask,
                                  std::uint32_t baseMipLevel, std::uint32_t mipLevelCount,
                                  std::uint32_t baseArrayLayer,
                                  std::uint32_t arrayLayerCount) noexcept override {
        (void) image;
        (void) aspectMask;
        (void) baseMipLevel;
        (void) mipLevelCount;
        (void) baseArrayLayer;
        (void) arrayLayerCount;
        ++m_transition_count;
        m_last_old_layout = oldLayout;
        m_last_new_layout = newLayout;
    }

    void cmdBeginRendering(const VkRenderingInfo& renderingInfo) noexcept override {
        (void) renderingInfo;
        ++m_begin_rendering_count;
    }

    void cmdEndRendering() noexcept override {
        ++m_end_rendering_count;
    }

    std::uint32_t m_begin_rendering_count = 0u;
    std::uint32_t m_transition_count = 0u;
    VkImageLayout m_last_old_layout = VK_IMAGE_LAYOUT_UNDEFINED;
    VkImageLayout m_last_new_layout = VK_IMAGE_LAYOUT_UNDEFINED;
    std::uint32_t m_end_rendering_count = 0u;

    void cmdClearDepthStencilImage(VkImage image, VkImageLayout imageLayout, float depth,
                                   std::uint32_t stencil, VkImageAspectFlags aspectMask,
                                   std::uint32_t baseMipLevel, std::uint32_t mipLevelCount,
                                   std::uint32_t baseArrayLayer,
                                   std::uint32_t arrayLayerCount) noexcept override {
        m_clear_count++;
        m_last_image = image;
        m_last_layout = imageLayout;
        m_last_depth = depth;
        m_last_stencil = stencil;
        m_last_aspect_mask = aspectMask;
        m_last_base_mip = baseMipLevel;
        m_last_mip_count = mipLevelCount;
        m_last_base_layer = baseArrayLayer;
        m_last_layer_count = arrayLayerCount;
    }


    void cmdCopyImage(VkImage sourceImage, VkImageLayout sourceLayout, VkImage destinationImage,
                      VkImageLayout destinationLayout, VkImageAspectFlags aspectMask,
                      std::uint32_t sourceMipLevel, std::uint32_t sourceBaseArrayLayer,
                      std::uint32_t destinationMipLevel, std::uint32_t destinationBaseArrayLayer,
                      std::uint32_t layerCount, VkExtent3D extent) noexcept override {
        ++m_copy_image_count;
        m_last_copy_source = sourceImage;
        m_last_copy_destination = destinationImage;
        m_last_copy_source_layout = sourceLayout;
        m_last_copy_destination_layout = destinationLayout;
        m_last_copy_extent = extent;
    }


    void cmdBindGraphicsPipeline(VkPipeline pipeline) noexcept override {
        ++m_pipeline_bind_count;
        m_last_pipeline = pipeline;
    }

    void cmdSetViewport(float x, float y, float width, float height, float minDepth,
                        float maxDepth) noexcept override {
        ++m_viewport_count;
        m_last_viewport = VkViewport{x, y, width, height, minDepth, maxDepth};
    }

    void cmdSetScissor(std::int32_t offsetX, std::int32_t offsetY, std::uint32_t width,
                       std::uint32_t height) noexcept override {
        ++m_scissor_count;
        m_last_scissor = VkRect2D{VkOffset2D{offsetX, offsetY}, VkExtent2D{width, height}};
    }

    void cmdDraw(std::uint32_t vertexCount, std::uint32_t instanceCount,
                 std::uint32_t firstVertex, std::uint32_t firstInstance) noexcept override {
        ++m_draw_count;
        m_last_draw_vertex_count = vertexCount;
        m_last_draw_instance_count = instanceCount;
    }

    void cmdClearColorImage(VkImage image, VkImageLayout imageLayout, const float* clearColor,
                            VkImageAspectFlags aspectMask, std::uint32_t baseMipLevel,
                            std::uint32_t mipLevelCount, std::uint32_t baseArrayLayer,
                            std::uint32_t arrayLayerCount) noexcept override {
        (void) image;
        (void) imageLayout;
        (void) clearColor;
        (void) aspectMask;
        (void) baseMipLevel;
        (void) mipLevelCount;
        (void) baseArrayLayer;
        (void) arrayLayerCount;
    }

    void cmdPushConstants(VkPipelineLayout pipelineLayout, VkShaderStageFlags stageMask,
                          std::uint32_t offset,
                          std::span<const std::byte> data) noexcept override {
        m_push_count++;
        m_last_pipeline_layout = pipelineLayout;
        m_last_stage_mask = stageMask;
        m_last_push_offset = offset;
        m_last_push_byte_count = data.size();
    }

    void cmdBindDescriptorSets(VkPipelineBindPoint bindPoint, VkPipelineLayout pipelineLayout,
                               VkDescriptorSet descriptorSet, std::uint32_t firstSet,
                               std::span<const std::uint32_t> dynamicOffsets) noexcept override {
        m_bind_count++;
        m_last_bind_point = bindPoint;
        m_last_bound_layout = pipelineLayout;
        m_last_descriptor_set = descriptorSet;
        m_last_first_set = firstSet;
        m_last_dynamic_offsets.assign(dynamicOffsets.begin(), dynamicOffsets.end());
    }

    std::uint32_t m_clear_count = 0u;
    VkImage m_last_image = VK_NULL_HANDLE;
    VkImageLayout m_last_layout = VK_IMAGE_LAYOUT_UNDEFINED;
    float m_last_depth = 0.0f;
    std::uint32_t m_last_stencil = 0u;
    VkImageAspectFlags m_last_aspect_mask = 0u;
    std::uint32_t m_last_base_mip = 0u;
    std::uint32_t m_last_mip_count = 0u;
    std::uint32_t m_last_base_layer = 0u;
    std::uint32_t m_last_layer_count = 0u;
    std::uint32_t m_push_count = 0u;
    VkPipelineLayout m_last_pipeline_layout = VK_NULL_HANDLE;
    VkShaderStageFlags m_last_stage_mask = 0u;
    std::uint32_t m_last_push_offset = 0u;
    std::size_t m_last_push_byte_count = 0u;
    std::uint32_t m_bind_count = 0u;
    VkPipelineBindPoint m_last_bind_point = VK_PIPELINE_BIND_POINT_GRAPHICS;
    VkPipelineLayout m_last_bound_layout = VK_NULL_HANDLE;
    VkDescriptorSet m_last_descriptor_set = VK_NULL_HANDLE;
    std::uint32_t m_last_first_set = 0u;
    std::vector<std::uint32_t> m_last_dynamic_offsets;
    std::uint32_t m_copy_image_count = 0u;
    std::uint32_t m_pipeline_bind_count = 0u;
    VkPipeline m_last_pipeline = VK_NULL_HANDLE;
    std::uint32_t m_viewport_count = 0u;
    VkViewport m_last_viewport{};
    std::uint32_t m_scissor_count = 0u;
    VkRect2D m_last_scissor{};
    std::uint32_t m_draw_count = 0u;
    std::uint32_t m_last_draw_vertex_count = 0u;
    std::uint32_t m_last_draw_instance_count = 0u;

    VkImage m_last_copy_source = VK_NULL_HANDLE;
    VkImage m_last_copy_destination = VK_NULL_HANDLE;
    VkImageLayout m_last_copy_source_layout = VK_IMAGE_LAYOUT_UNDEFINED;
    VkImageLayout m_last_copy_destination_layout = VK_IMAGE_LAYOUT_UNDEFINED;
    VkExtent3D m_last_copy_extent{};
};

void writeUint16(std::vector<std::byte>& bytes, std::size_t offset, std::uint16_t value) {
    bytes[offset] = static_cast<std::byte>(value & 0xFFu);
    bytes[offset + 1u] = static_cast<std::byte>((value >> 8u) & 0xFFu);
}

void writeUint32(std::vector<std::byte>& bytes, std::size_t offset, std::uint32_t value) {
    for (std::size_t byteIndex = 0u; byteIndex < 4u; ++byteIndex) {
        bytes[offset + byteIndex] =
            static_cast<std::byte>((value >> (8u * byteIndex)) & 0xFFu);
    }
}

RenderingResourceSections makeResources() {
    RenderingResourceSections resources;
    ResourceRequestDescription imageRequest;
    imageRequest.m_resource_handle = ResourceHandle{5u, 3u, 9u, ResourceKind::IMAGE};
    imageRequest.m_description_kind = 1u;
    imageRequest.m_description_index = 0u;
    resources.m_requests.push_back(imageRequest);
    ImageDescription imageDescription;
    imageDescription.m_format = 5u;
    imageDescription.m_width = 320u;
    imageDescription.m_height = 240u;
    imageDescription.m_depth = 1u;
    imageDescription.m_mipmap_level_count = 1u;
    imageDescription.m_layer_count = 1u;
    imageDescription.m_sample_count = 1u;
    imageDescription.m_dimension = BarriEww::Rendering::Resources::ImageDimension::TWO_DIMENSIONAL;
    imageDescription.m_usage_mask = 4u | 256u;
    resources.m_image_descriptions.push_back(imageDescription);
    return resources;
}

ResourceSlot makeDepthSlot(std::uint32_t viewFormat = 5u) {
    ResourceSlot slot;
    slot.m_resource_handle = ResourceHandle{5u, 3u, 9u, ResourceKind::IMAGE};
    slot.m_resource_range = ResourceRange{BarriEww::Rendering::Foundation::ResourceRangeKind::
                                              IMAGE_SUBRESOURCES,
                                          2u, 0u, 1u, 0u, 1u, 0u, 0u};
    slot.m_view_format = viewFormat;
    slot.m_view_kind = 3u;
    slot.m_table_entry_identifier = 1u;
    return slot;
}

std::vector<RenderingCommandView> parseCommands(const std::vector<std::byte>& stream,
                                               std::size_t streamByteCount) {
    const auto commands = RenderingCommandStreamParser::parse(
        std::span<const std::byte>(stream.data(), streamByteCount));
    REQUIRE(commands.has_value());
    return commands.value();
}

std::vector<std::byte> buildClearCommand(std::uint32_t slotIndex, std::uint32_t aspectMask,
                                         std::uint32_t mipCount) {
    std::vector<std::byte> stream(48u, std::byte{0});
    writeUint16(stream, 0u, RenderingCommandLayout::m_opcode_clear_depth_stencil_image);
    writeUint32(stream, 4u, 48u);
    writeUint32(stream, 8u, slotIndex);
    writeUint32(stream, 12u, 7u);
    writeUint32(stream, 16u, 0x3F800000u);
    writeUint32(stream, 20u, 3u);
    writeUint32(stream, 24u, aspectMask);
    writeUint32(stream, 32u, mipCount);
    writeUint32(stream, 40u, 1u);
    return stream;
}

} // namespace

TEST_CASE("Clear depth/stencil dispatch resolves the slot and forwards every field") {
    const FakeSlotResolverAccess backingAccess;
    const RenderingResourceSections resources = makeResources();
    const std::vector<FrameResourceEntry> entries{
        FrameResourceEntry{ResourceHandle{5u, 3u, 9u, ResourceKind::IMAGE},
                           ResourceRange{BarriEww::Rendering::Foundation::ResourceRangeKind::
                                             IMAGE_SUBRESOURCES,
                                         2u, 0u, 1u, 0u, 1u, 0u, 0u},
                           2u, 1u, 0u, 1u}};
    const VulkanSlotResolver resolver(backingAccess, entries, resources);
    const std::vector<ResourceSlot> slots{makeDepthSlot()};
    FakeCommandSink sink;
    RenderingCommandBindingState bindingState;
    RenderingCommandDispatcher dispatcher(resolver, slots, bindingState, sink);
    const std::vector<std::byte> stream = buildClearCommand(0u, 2u, 1u);
    const std::vector<RenderingCommandView> commands = parseCommands(stream, 48u);

    REQUIRE(dispatcher.dispatch(commands).has_value());
    REQUIRE(sink.m_clear_count == 1u);
    REQUIRE(sink.m_last_image == reinterpret_cast<VkImage>(static_cast<std::uintptr_t>(22u)));
    REQUIRE(sink.m_last_layout == VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
    REQUIRE(sink.m_last_depth == 1.0f);
    REQUIRE(sink.m_last_stencil == 3u);
    REQUIRE(sink.m_last_aspect_mask == VK_IMAGE_ASPECT_DEPTH_BIT);
    REQUIRE(sink.m_last_mip_count == 1u);
    REQUIRE(sink.m_last_layer_count == 1u);
}

TEST_CASE("Clear depth/stencil dispatch rejects illegal targets and windows") {
    const FakeSlotResolverAccess backingAccess;
    const RenderingResourceSections resources = makeResources();
    const std::vector<FrameResourceEntry> entries{
        FrameResourceEntry{ResourceHandle{5u, 3u, 9u, ResourceKind::IMAGE},
                           ResourceRange{BarriEww::Rendering::Foundation::ResourceRangeKind::
                                             IMAGE_SUBRESOURCES,
                                         2u, 0u, 1u, 0u, 1u, 0u, 0u},
                           2u, 1u, 0u, 1u}};
    const VulkanSlotResolver resolver(backingAccess, entries, resources);
    FakeCommandSink sink;
    RenderingCommandBindingState bindingState;
    const std::vector<std::byte> stream = buildClearCommand(0u, 2u, 1u);
    const std::vector<RenderingCommandView> commands = parseCommands(stream, 48u);

    SECTION("slot index outside the table") {
        const std::vector<ResourceSlot> slots;
        RenderingCommandDispatcher dispatcher(resolver, slots, bindingState, sink);
        REQUIRE_FALSE(dispatcher.dispatch(commands).has_value());
    }
    SECTION("color view format") {
        const std::vector<ResourceSlot> slots{makeDepthSlot(1u)};
        RenderingCommandDispatcher dispatcher(resolver, slots, bindingState, sink);
        REQUIRE_FALSE(dispatcher.dispatch(commands).has_value());
    }
    SECTION("empty aspect mask") {
        const std::vector<ResourceSlot> slots{makeDepthSlot()};
        RenderingCommandDispatcher dispatcher(resolver, slots, bindingState, sink);
        REQUIRE_FALSE(dispatcher.dispatch(parseCommands(buildClearCommand(0u, 0u, 1u), 48u))
                          .has_value());
    }
    SECTION("zero mip count") {
        const std::vector<ResourceSlot> slots{makeDepthSlot()};
        RenderingCommandDispatcher dispatcher(resolver, slots, bindingState, sink);
        REQUIRE_FALSE(dispatcher.dispatch(parseCommands(buildClearCommand(0u, 2u, 0u), 48u))
                          .has_value());
    }
}

TEST_CASE("Push constants fail explicitly while no pipeline layout is bound") {
    const FakeSlotResolverAccess backingAccess;
    const RenderingResourceSections resources;
    const std::vector<FrameResourceEntry> entries;
    const VulkanSlotResolver resolver(backingAccess, entries, resources);
    const std::vector<ResourceSlot> slots;
    FakeCommandSink sink;
    RenderingCommandBindingState bindingState;
    RenderingCommandDispatcher dispatcher(resolver, slots, bindingState, sink);

    std::vector<std::byte> stream(32u, std::byte{0});
    writeUint16(stream, 0u, RenderingCommandLayout::m_opcode_push_constants);
    writeUint32(stream, 4u, 32u);
    writeUint32(stream, 8u, 0u);
    writeUint32(stream, 12u, 1u);
    writeUint32(stream, 16u, 8u);
    const std::vector<RenderingCommandView> commands = parseCommands(stream, 32u);

    REQUIRE_FALSE(dispatcher.dispatch(commands).has_value());
    REQUIRE(sink.m_push_count == 0u);

    bindingState.m_graphics_pipeline_layout =
        reinterpret_cast<VkPipelineLayout>(static_cast<std::uintptr_t>(33u));
    REQUIRE(dispatcher.dispatch(commands).has_value());
    REQUIRE(sink.m_push_count == 1u);
    REQUIRE(sink.m_last_pipeline_layout
            == reinterpret_cast<VkPipelineLayout>(static_cast<std::uintptr_t>(33u)));
    REQUIRE(sink.m_last_stage_mask == VK_SHADER_STAGE_VERTEX_BIT);
    REQUIRE(sink.m_last_push_offset == 0u);
    REQUIRE(sink.m_last_push_byte_count == 8u);
}

TEST_CASE("Resource binding resolves the batch's binding slot and needs a pipeline layout") {
    const FakeSlotResolverAccess backingAccess;
    const RenderingResourceSections resources;
    const std::vector<FrameResourceEntry> entries;
    const std::vector<ResourceSlot> slots;
    FakeCommandSink sink;
    RenderingCommandBindingState bindingState;
    VulkanSlotObjects slotObjects;
    const VkDescriptorSet materializedSet =
        reinterpret_cast<VkDescriptorSet>(static_cast<std::uintptr_t>(44u));
    const VkPipelineLayout materializedLayout =
        reinterpret_cast<VkPipelineLayout>(static_cast<std::uintptr_t>(55u));

    std::vector<std::byte> stream(32u, std::byte{0});
    writeUint16(stream, 0u, RenderingCommandLayout::m_opcode_bind_resource_bindings);
    writeUint32(stream, 4u, 32u);
    writeUint32(stream, 8u, 0u);
    writeUint32(stream, 12u, RenderingCommandLayout::m_bind_point_graphics);
    writeUint32(stream, 16u, 0u);
    writeUint32(stream, 20u, 2u);
    writeUint32(stream, 24u, 64u);
    writeUint32(stream, 28u, 128u);
    const std::vector<RenderingCommandView> commands = parseCommands(stream, 32u);
    Rendering::Interoperability::SlotSelection bindingSlot;
    bindingSlot.m_selection_identifier = 400u;
    bindingSlot.m_plan_identifier = 9u;
    const std::vector<Rendering::Interoperability::SlotSelection> bindingSlots{bindingSlot};

    SECTION("no binding slot in the batch") {
        const VulkanSlotResolver resolver(backingAccess, entries, resources, &slotObjects);
        RenderingCommandDispatcher dispatcher(resolver, slots, bindingState, sink);
        const auto result = dispatcher.dispatch(commands);
        REQUIRE_FALSE(result.has_value());
        REQUIRE(result.error().find("outside the batch's binding slots")
                != std::string_view::npos);
        REQUIRE(sink.m_bind_count == 0u);
    }
    SECTION("binding slot present but not materialized") {
        const VulkanSlotResolver resolver(backingAccess, entries, resources, &slotObjects);
        RenderingCommandDispatcher dispatcher(resolver, slots, bindingState, sink, {}, bindingSlots);
        const auto result = dispatcher.dispatch(commands);
        REQUIRE_FALSE(result.has_value());
        REQUIRE(sink.m_bind_count == 0u);
    }
    SECTION("materialized slot without a bound pipeline layout") {
        slotObjects.registerBinding(400u, materializedSet);
        const VulkanSlotResolver resolver(backingAccess, entries, resources, &slotObjects);
        RenderingCommandDispatcher dispatcher(resolver, slots, bindingState, sink, {}, bindingSlots);
        const auto result = dispatcher.dispatch(commands);
        REQUIRE_FALSE(result.has_value());
        REQUIRE(result.error().find("pipeline layout") != std::string_view::npos);
        REQUIRE(sink.m_bind_count == 0u);
    }
    SECTION("materialized slot with a bound pipeline layout") {
        slotObjects.registerBinding(400u, materializedSet);
        bindingState.m_graphics_pipeline_layout = materializedLayout;
        const VulkanSlotResolver resolver(backingAccess, entries, resources, &slotObjects);
        RenderingCommandDispatcher dispatcher(resolver, slots, bindingState, sink, {}, bindingSlots);
        REQUIRE(dispatcher.dispatch(commands).has_value());
        REQUIRE(sink.m_bind_count == 1u);
        REQUIRE(sink.m_last_bind_point == VK_PIPELINE_BIND_POINT_GRAPHICS);
        /* The layout travels with the set: vkCmdBindDescriptorSets rejects a null layout. */
        REQUIRE(sink.m_last_bound_layout == materializedLayout);
        REQUIRE(sink.m_last_descriptor_set == materializedSet);
        REQUIRE(sink.m_last_dynamic_offsets == std::vector<std::uint32_t>{64u, 128u});
    }
    SECTION("a slot index past the batch's binding slots is refused even when materialized") {
        slotObjects.registerBinding(400u, materializedSet);
        bindingState.m_graphics_pipeline_layout = materializedLayout;
        std::vector<std::byte> strayStream = stream;
        writeUint32(strayStream, 8u, 7u);
        const VulkanSlotResolver resolver(backingAccess, entries, resources, &slotObjects);
        RenderingCommandDispatcher dispatcher(resolver, slots, bindingState, sink, {}, bindingSlots);
        const auto result = dispatcher.dispatch(parseCommands(strayStream, 32u));
        REQUIRE_FALSE(result.has_value());
        REQUIRE(sink.m_bind_count == 0u);
    }
}

namespace {

/** Builds one 64-byte copy-image command with the given fields. */
std::vector<std::byte> buildCopyImageCommand(std::uint32_t sourceSlot,
                                             std::uint32_t destinationSlot,
                                             std::uint32_t sourceLayout,
                                             std::uint32_t destinationLayout,
                                             std::uint32_t sourceMip, std::uint32_t layerCount,
                                             std::uint32_t width, std::uint32_t height) {
    std::vector<std::byte> stream(RenderingCommandLayout::m_copy_image_byte_size, std::byte{0});
    writeUint16(stream, 0u, RenderingCommandLayout::m_opcode_copy_image);
    writeUint32(stream, 4u, RenderingCommandLayout::m_copy_image_byte_size);
    writeUint32(stream, RenderingCommandLayout::m_copy_image_source_slot_offset, sourceSlot);
    writeUint32(stream, RenderingCommandLayout::m_copy_image_destination_slot_offset,
                destinationSlot);
    writeUint32(stream, RenderingCommandLayout::m_copy_image_source_layout_offset, sourceLayout);
    writeUint32(stream, RenderingCommandLayout::m_copy_image_destination_layout_offset,
                destinationLayout);
    writeUint32(stream, RenderingCommandLayout::m_copy_image_aspect_offset, 1u);
    writeUint32(stream, RenderingCommandLayout::m_copy_image_source_mip_offset, sourceMip);
    writeUint32(stream, RenderingCommandLayout::m_copy_image_source_layer_offset, 0u);
    writeUint32(stream, RenderingCommandLayout::m_copy_image_destination_mip_offset, 0u);
    writeUint32(stream, RenderingCommandLayout::m_copy_image_destination_layer_offset, 0u);
    writeUint32(stream, RenderingCommandLayout::m_copy_image_layer_count_offset, layerCount);
    writeUint32(stream, RenderingCommandLayout::m_copy_image_width_offset, width);
    writeUint32(stream, RenderingCommandLayout::m_copy_image_height_offset, height);
    writeUint32(stream, RenderingCommandLayout::m_copy_image_depth_offset, 1u);
    return stream;
}

} // namespace

TEST_CASE("Copy image dispatch resolves both slots and forwards the copied window") {
    const FakeSlotResolverAccess backingAccess;
    const RenderingResourceSections resources = makeResources();
    const std::vector<FrameResourceEntry> entries{
        FrameResourceEntry{ResourceHandle{5u, 3u, 9u, ResourceKind::IMAGE},
                           ResourceRange{BarriEww::Rendering::Foundation::ResourceRangeKind::
                                             IMAGE_SUBRESOURCES,
                                         2u, 0u, 1u, 0u, 1u, 0u, 0u},
                           2u, 1u, 0u, 1u}};
    const VulkanSlotResolver resolver(backingAccess, entries, resources);
    const std::vector<ResourceSlot> slots{makeDepthSlot(), makeDepthSlot()};
    FakeCommandSink sink;
    RenderingCommandBindingState bindingState;
    RenderingCommandDispatcher dispatcher(resolver, slots, bindingState, sink);
    const std::vector<std::byte> stream =
        buildCopyImageCommand(0u, 1u, 2u, 6u, 0u, 1u, 128u, 64u);
    const std::vector<RenderingCommandView> commands =
        parseCommands(stream, RenderingCommandLayout::m_copy_image_byte_size);

    REQUIRE(dispatcher.dispatch(commands).has_value());
    REQUIRE(sink.m_copy_image_count == 1u);
    /* The colour-attachment source keeps its declared layout outside the copy; the destination is
       written through transfer-destination. */
    REQUIRE(sink.m_last_copy_source_layout == VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
    REQUIRE(sink.m_last_copy_destination_layout == VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
    REQUIRE(sink.m_last_copy_extent.width == 128u);
    REQUIRE(sink.m_last_copy_extent.height == 64u);
    REQUIRE(sink.m_last_copy_extent.depth == 1u);
    REQUIRE(sink.m_last_copy_source ==
            reinterpret_cast<VkImage>(static_cast<std::uintptr_t>(22u)));
}

TEST_CASE("Copy image dispatch rejects malformed commands") {
    const FakeSlotResolverAccess backingAccess;
    const RenderingResourceSections resources = makeResources();
    const std::vector<FrameResourceEntry> entries{
        FrameResourceEntry{ResourceHandle{5u, 3u, 9u, ResourceKind::IMAGE},
                           ResourceRange{BarriEww::Rendering::Foundation::ResourceRangeKind::
                                             IMAGE_SUBRESOURCES,
                                         2u, 0u, 1u, 0u, 1u, 0u, 0u},
                           2u, 1u, 0u, 1u}};
    const VulkanSlotResolver resolver(backingAccess, entries, resources);
    const std::vector<ResourceSlot> slots{makeDepthSlot(), makeDepthSlot()};
    FakeCommandSink sink;
    RenderingCommandBindingState bindingState;
    RenderingCommandDispatcher dispatcher(resolver, slots, bindingState, sink);

    SECTION("slot outside the table") {
        const std::vector<std::byte> stream =
            buildCopyImageCommand(0u, 5u, 2u, 6u, 0u, 1u, 16u, 16u);
        REQUIRE_FALSE(dispatcher
                          .dispatch(parseCommands(stream,
                                                  RenderingCommandLayout::m_copy_image_byte_size))
                          .has_value());
    }
    SECTION("unknown destination layout") {
        const std::vector<std::byte> stream =
            buildCopyImageCommand(0u, 1u, 2u, 9u, 0u, 1u, 16u, 16u);
        REQUIRE_FALSE(dispatcher
                          .dispatch(parseCommands(stream,
                                                  RenderingCommandLayout::m_copy_image_byte_size))
                          .has_value());
    }
    SECTION("mip level outside the source") {
        const std::vector<std::byte> stream =
            buildCopyImageCommand(0u, 1u, 2u, 6u, 3u, 1u, 16u, 16u);
        REQUIRE_FALSE(dispatcher
                          .dispatch(parseCommands(stream,
                                                  RenderingCommandLayout::m_copy_image_byte_size))
                          .has_value());
    }
    SECTION("zero extent") {
        const std::vector<std::byte> stream =
            buildCopyImageCommand(0u, 1u, 2u, 6u, 0u, 1u, 0u, 16u);
        REQUIRE_FALSE(dispatcher
                          .dispatch(parseCommands(stream,
                                                  RenderingCommandLayout::m_copy_image_byte_size))
                          .has_value());
    }
    REQUIRE(sink.m_copy_image_count == 0u);
}

namespace {

std::vector<std::byte> buildViewportCommand(float width, float height) {
    std::vector<std::byte> stream(RenderingCommandLayout::m_set_viewport_byte_size, std::byte{0});
    writeUint16(stream, 0u, RenderingCommandLayout::m_opcode_set_viewport);
    writeUint32(stream, 4u, RenderingCommandLayout::m_set_viewport_byte_size);
    const auto writeFloat = [&](std::size_t offset, float value) {
        std::uint32_t rawValue = 0u;
        std::memcpy(&rawValue, &value, sizeof(rawValue));
        writeUint32(stream, offset, rawValue);
    };
    writeFloat(RenderingCommandLayout::m_set_viewport_x_offset, 4.0f);
    writeFloat(RenderingCommandLayout::m_set_viewport_y_offset, 8.0f);
    writeFloat(RenderingCommandLayout::m_set_viewport_width_offset, width);
    writeFloat(RenderingCommandLayout::m_set_viewport_height_offset, height);
    writeFloat(RenderingCommandLayout::m_set_viewport_min_depth_offset, 0.0f);
    writeFloat(RenderingCommandLayout::m_set_viewport_max_depth_offset, 1.0f);
    return stream;
}

std::vector<std::byte> buildScissorCommand(std::uint32_t width, std::uint32_t height) {
    std::vector<std::byte> stream(RenderingCommandLayout::m_set_scissor_byte_size, std::byte{0});
    writeUint16(stream, 0u, RenderingCommandLayout::m_opcode_set_scissor);
    writeUint32(stream, 4u, RenderingCommandLayout::m_set_scissor_byte_size);
    writeUint32(stream, RenderingCommandLayout::m_set_scissor_x_offset, 2u);
    writeUint32(stream, RenderingCommandLayout::m_set_scissor_y_offset, 3u);
    writeUint32(stream, RenderingCommandLayout::m_set_scissor_width_offset, width);
    writeUint32(stream, RenderingCommandLayout::m_set_scissor_height_offset, height);
    return stream;
}

std::vector<std::byte> buildDrawCommand(std::uint32_t vertexCount) {
    std::vector<std::byte> stream(RenderingCommandLayout::m_draw_byte_size, std::byte{0});
    writeUint16(stream, 0u, RenderingCommandLayout::m_opcode_draw);
    writeUint32(stream, 4u, RenderingCommandLayout::m_draw_byte_size);
    writeUint32(stream, RenderingCommandLayout::m_draw_vertex_count_offset, vertexCount);
    writeUint32(stream, RenderingCommandLayout::m_draw_instance_count_offset, 1u);
    writeUint32(stream, RenderingCommandLayout::m_draw_first_vertex_offset, 0u);
    writeUint32(stream, RenderingCommandLayout::m_draw_first_instance_offset, 0u);
    return stream;
}

} // namespace

TEST_CASE("Viewport, scissor and draw reach the sink") {
    const FakeSlotResolverAccess backingAccess;
    const RenderingResourceSections resources = makeResources();
    const std::vector<FrameResourceEntry> entries{
        FrameResourceEntry{ResourceHandle{5u, 3u, 9u, ResourceKind::IMAGE},
                           ResourceRange{BarriEww::Rendering::Foundation::ResourceRangeKind::
                                             IMAGE_SUBRESOURCES,
                                         2u, 0u, 1u, 0u, 1u, 0u, 0u},
                           2u, 1u, 0u, 1u}};
    const VulkanSlotResolver resolver(backingAccess, entries, resources);
    const std::vector<ResourceSlot> slots{makeDepthSlot()};
    FakeCommandSink sink;
    RenderingCommandBindingState bindingState;
    RenderingCommandDispatcher dispatcher(resolver, slots, bindingState, sink);

    REQUIRE(dispatcher.dispatch(parseCommands(buildViewportCommand(320.0f, 240.0f),
                                               RenderingCommandLayout::m_set_viewport_byte_size))
                .has_value());
    REQUIRE(dispatcher.dispatch(parseCommands(buildScissorCommand(320u, 240u),
                                               RenderingCommandLayout::m_set_scissor_byte_size))
                .has_value());
    REQUIRE(dispatcher
                .dispatch(parseCommands(buildDrawCommand(3u),
                                        RenderingCommandLayout::m_draw_byte_size))
                .has_value());

    REQUIRE(sink.m_viewport_count == 1u);
    REQUIRE(sink.m_last_viewport.width == 320.0f);
    REQUIRE(sink.m_last_viewport.height == 240.0f);
    REQUIRE(sink.m_last_viewport.maxDepth == 1.0f);
    REQUIRE(sink.m_scissor_count == 1u);
    REQUIRE(sink.m_last_scissor.extent.width == 320u);
    REQUIRE(sink.m_last_scissor.offset.x == 2);
    REQUIRE(sink.m_draw_count == 1u);
    REQUIRE(sink.m_last_draw_vertex_count == 3u);

    /* Zero extents and an empty draw are rejected before reaching the sink. */
    REQUIRE_FALSE(dispatcher
                      .dispatch(parseCommands(buildViewportCommand(0.0f, 240.0f),
                                              RenderingCommandLayout::m_set_viewport_byte_size))
                      .has_value());
    REQUIRE_FALSE(dispatcher
                      .dispatch(parseCommands(buildScissorCommand(0u, 240u),
                                              RenderingCommandLayout::m_set_scissor_byte_size))
                      .has_value());
    REQUIRE_FALSE(dispatcher
                      .dispatch(parseCommands(buildDrawCommand(0u),
                                              RenderingCommandLayout::m_draw_byte_size))
                      .has_value());
    REQUIRE(sink.m_draw_count == 1u);
}

TEST_CASE("Graphics pipeline binding resolves the batch's pipeline slot") {
    const FakeSlotResolverAccess backingAccess;
    const RenderingResourceSections resources = makeResources();
    const std::vector<FrameResourceEntry> entries{
        FrameResourceEntry{ResourceHandle{5u, 3u, 9u, ResourceKind::IMAGE},
                           ResourceRange{BarriEww::Rendering::Foundation::ResourceRangeKind::
                                             IMAGE_SUBRESOURCES,
                                         2u, 0u, 1u, 0u, 1u, 0u, 0u},
                           2u, 1u, 0u, 1u}};
    const VulkanSlotResolver resolver(backingAccess, entries, resources);
    const std::vector<ResourceSlot> slots{makeDepthSlot()};
    FakeCommandSink sink;
    RenderingCommandBindingState bindingState;
    std::vector<std::byte> stream(RenderingCommandLayout::m_bind_graphics_pipeline_byte_size,
                                  std::byte{0});
    writeUint16(stream, 0u, RenderingCommandLayout::m_opcode_bind_graphics_pipeline);
    writeUint32(stream, 4u, RenderingCommandLayout::m_bind_graphics_pipeline_byte_size);
    writeUint32(stream, RenderingCommandLayout::m_bind_graphics_pipeline_slot_offset, 0u);
    const std::vector<RenderingCommandView> commands = parseCommands(
        stream, RenderingCommandLayout::m_bind_graphics_pipeline_byte_size);

    SECTION("no pipeline slot in the batch") {
        RenderingCommandDispatcher dispatcher(resolver, slots, bindingState, sink);
        const auto result = dispatcher.dispatch(commands);
        REQUIRE_FALSE(result.has_value());
        REQUIRE(result.error().find("pipeline slots") != std::string_view::npos);
        REQUIRE(sink.m_pipeline_bind_count == 0u);
    }
    SECTION("pipeline slot present but not materialized") {
        Rendering::Interoperability::SlotSelection selection;
        selection.m_selection_identifier = 7u;
        const std::vector<Rendering::Interoperability::SlotSelection> pipelineSlots{selection};
        RenderingCommandDispatcher dispatcher(resolver, slots, bindingState, sink, pipelineSlots);
        const auto result = dispatcher.dispatch(commands);
        REQUIRE_FALSE(result.has_value());
        REQUIRE(sink.m_pipeline_bind_count == 0u);
    }
}
