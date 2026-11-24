#include "BarriEww/Vulkan/VulkanBatchCommandRecorder.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstdint>
#include <expected>
#include <optional>
#include <span>
#include <string_view>
#include <vector>

using namespace BarriEww;
using namespace BarriEww::Rendering;
using BarriEww::Rendering::Interoperability::BindingLayout;
using BarriEww::Rendering::Interoperability::FrameResourceTable;
using BarriEww::Rendering::Interoperability::LayoutBinding;
using BarriEww::Rendering::Interoperability::PlanWindow;
using BarriEww::Rendering::Interoperability::RenderingEnqueueSections;
using BarriEww::Rendering::Interoperability::RenderingMaterialSections;
using BarriEww::Rendering::Interoperability::RenderingResourceSections;
using BarriEww::Rendering::Interoperability::SlotSelection;

namespace {

class FakeDescriptorBackend final : public VulkanDescriptorBackend {
public:
    explicit FakeDescriptorBackend(bool isFailing = false) : m_is_failing(isFailing) {
    }

    std::expected<VkDescriptorSetLayout, std::string_view> createSetLayout(
        const VkDescriptorSetLayoutCreateInfo& createInfo) override {
        m_last_binding_count = createInfo.bindingCount;
        if (m_is_failing) {
            return std::unexpected("fake layout failure");
        }
        return reinterpret_cast<VkDescriptorSetLayout>(
            static_cast<std::uintptr_t>(1u));
    }

    std::expected<VkDescriptorPool, std::string_view> createPool(
        const VkDescriptorPoolCreateInfo& createInfo) override {
        (void) createInfo;
        return reinterpret_cast<VkDescriptorPool>(static_cast<std::uintptr_t>(2u));
    }

    std::expected<VkDescriptorSet, std::string_view> allocateSet(
        VkDescriptorPool pool, VkDescriptorSetLayout setLayout) override {
        (void) pool;
        (void) setLayout;
        return reinterpret_cast<VkDescriptorSet>(static_cast<std::uintptr_t>(3u));
    }

    void destroyPool(VkDescriptorPool pool) noexcept override {
        (void) pool;
        ++m_destroy_pool_count;
    }

    void destroySetLayout(VkDescriptorSetLayout setLayout) noexcept override {
        (void) setLayout;
        ++m_destroy_layout_count;
    }

    std::uint32_t m_last_binding_count = 0u;
    std::uint32_t m_destroy_pool_count = 0u;
    std::uint32_t m_destroy_layout_count = 0u;

private:
    bool m_is_failing;
};

class FakeBackingAccess final : public VulkanBackingAccess {
public:
    std::optional<VulkanBufferHandles> getBuffer(
        std::uint64_t backingIdentifier) const noexcept override {
        (void) backingIdentifier;
        return std::nullopt;
    }

    std::optional<VulkanImageHandles> getImage(
        std::uint64_t backingIdentifier) const noexcept override {
        (void) backingIdentifier;
        return std::nullopt;
    }
};

class FakeCommandSink final : public RenderingCommandSink {
public:
    void cmdClearDepthStencilImage(VkImage, VkImageLayout, float, std::uint32_t,
                                   VkImageAspectFlags, std::uint32_t, std::uint32_t,
                                   std::uint32_t, std::uint32_t) noexcept override {
        ++m_clear_count;
    }

    void cmdPushConstants(VkPipelineLayout, VkShaderStageFlags, std::uint32_t,
                          std::span<const std::byte>) noexcept override {
    }

    void cmdBindDescriptorSets(VkPipelineBindPoint, VkDescriptorSet, std::uint32_t,
                               std::span<const std::uint32_t>) noexcept override {
    }

    std::uint32_t m_clear_count = 0u;
};

RenderingMaterialSections makeMaterialSections() {
    RenderingMaterialSections materials;
    BindingLayout layout;
    layout.m_layout_identifier = 9u;
    layout.m_interface_version = 2u;
    layout.m_binding_window = PlanWindow{0u, 1u};
    layout.m_push_constant_byte_count = 64u;
    layout.m_push_constant_stage_mask = 3u;
    materials.m_binding_layouts.push_back(layout);
    LayoutBinding layoutBinding;
    layoutBinding.m_set_number = 0u;
    layoutBinding.m_binding_number = 7u;
    layoutBinding.m_descriptor_kind = Bindings::DescriptorKind::COMBINED_IMAGE_SAMPLER;
    layoutBinding.m_descriptor_count = 1u;
    layoutBinding.m_stage_mask = Bindings::m_stage_fragment;
    layoutBinding.m_frequency = Bindings::BindingFrequency::MATERIAL;
    materials.m_layout_bindings.push_back(layoutBinding);
    return materials;
}

} // namespace

TEST_CASE("Batch recorder materializes descriptor sets from retained layouts") {
    FakeDescriptorBackend descriptorBackend;
    VulkanDescriptorAllocator descriptorAllocator(descriptorBackend);
    FakeBackingAccess backingAccess;
    FakeCommandSink sink;
    VulkanSlotObjects slotObjects;
    RenderingResourceSections resources;
    RenderingEnqueueSections enqueue;
    SlotSelection bindingSlot;
    bindingSlot.m_selection_identifier = 400u;
    bindingSlot.m_plan_identifier = 0u;
    enqueue.m_binding_slots.push_back(bindingSlot);
    FrameResourceTable table(1u, {});
    table.retainMaterialSections(std::make_shared<const RenderingMaterialSections>(
                                     makeMaterialSections()),
                                 {});
    const VulkanBatchCommandRecorderInput recorderInput{table, resources, enqueue, backingAccess,
                                                        descriptorAllocator, slotObjects, sink};
    VulkanBatchCommandRecorder recorder(recorderInput);

    const auto recordResult = recorder.recordBatch(200u, VK_NULL_HANDLE);

    REQUIRE(recorder.getMaterializedBindingCount() == 1u);
    REQUIRE(descriptorBackend.m_last_binding_count == 1u);
    REQUIRE(slotObjects.m_descriptor_sets.at(400u)
            == reinterpret_cast<VkDescriptorSet>(static_cast<std::uintptr_t>(3u)));
    REQUIRE_FALSE(recordResult.has_value());
    REQUIRE(recordResult.error() == std::string_view(
        "command recording needs the pipeline materialization step, which is not implemented yet"));
}

TEST_CASE("Batch recorder reports missing material sections and allocation failures") {
    SECTION("binding slots without retained sections") {
        FakeDescriptorBackend descriptorBackend;
        VulkanDescriptorAllocator descriptorAllocator(descriptorBackend);
        FakeBackingAccess backingAccess;
        FakeCommandSink sink;
        VulkanSlotObjects slotObjects;
        RenderingResourceSections resources;
        RenderingEnqueueSections enqueue;
        SlotSelection bindingSlot;
        bindingSlot.m_selection_identifier = 400u;
        enqueue.m_binding_slots.push_back(bindingSlot);
        FrameResourceTable table(1u, {});
        const VulkanBatchCommandRecorderInput recorderInput{
            table, resources, enqueue, backingAccess, descriptorAllocator, slotObjects, sink};
        VulkanBatchCommandRecorder recorder(recorderInput);
        const auto recordResult = recorder.recordBatch(200u, VK_NULL_HANDLE);
        REQUIRE_FALSE(recordResult.has_value());
        REQUIRE(recordResult.error() == std::string_view(
            "frame table retained no material sections"));
        REQUIRE(recorder.getMaterializedBindingCount() == 0u);
    }
    SECTION("descriptor allocation fails and nothing is leaked") {
        FakeDescriptorBackend descriptorBackend(/*isFailing=*/true);
        VulkanDescriptorAllocator descriptorAllocator(descriptorBackend);
        FakeBackingAccess backingAccess;
        FakeCommandSink sink;
        VulkanSlotObjects slotObjects;
        RenderingResourceSections resources;
        RenderingEnqueueSections enqueue;
        SlotSelection bindingSlot;
        bindingSlot.m_selection_identifier = 400u;
        enqueue.m_binding_slots.push_back(bindingSlot);
        FrameResourceTable table(1u, {});
        table.retainMaterialSections(std::make_shared<const RenderingMaterialSections>(
                                         makeMaterialSections()),
                                     {});
        const VulkanBatchCommandRecorderInput recorderInput{
            table, resources, enqueue, backingAccess, descriptorAllocator, slotObjects, sink};
        VulkanBatchCommandRecorder recorder(recorderInput);
        const auto recordResult = recorder.recordBatch(200u, VK_NULL_HANDLE);
        REQUIRE_FALSE(recordResult.has_value());
        REQUIRE(recorder.getMaterializedBindingCount() == 0u);
        REQUIRE(slotObjects.m_descriptor_sets.empty());
        REQUIRE(descriptorBackend.m_destroy_layout_count == 0u);
    }
}
