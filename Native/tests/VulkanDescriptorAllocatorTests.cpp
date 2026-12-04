#include "BarriEww/Vulkan/VulkanDescriptorAllocator.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstdint>
#include <expected>
#include <span>
#include <string_view>
#include <vector>

using namespace BarriEww;
using namespace BarriEww::Rendering;

namespace {

class FakeDescriptorBackend final : public VulkanDescriptorBackend {
public:
    enum class FailurePoint : std::uint8_t {
        NONE = 0,
        LAYOUT = 1,
        POOL = 2,
        SET = 3
    };

    explicit FakeDescriptorBackend(FailurePoint failurePoint = FailurePoint::NONE)
        : m_failure_point(failurePoint) {
    }

    std::expected<VkDescriptorSetLayout, std::string_view> createSetLayout(
        const VkDescriptorSetLayoutCreateInfo& createInfo) override {
        m_last_binding_count = createInfo.bindingCount;
        if (createInfo.bindingCount > 0u && createInfo.pBindings != nullptr) {
            for (std::uint32_t bindingIndex = 0u; bindingIndex < createInfo.bindingCount;
                 ++bindingIndex) {
                m_last_binding_types.push_back(createInfo.pBindings[bindingIndex].descriptorType);
                m_last_binding_counts.push_back(
                    createInfo.pBindings[bindingIndex].descriptorCount);
            }
        }
        if (m_failure_point == FailurePoint::LAYOUT) {
            return std::unexpected("fake layout failure");
        }
        ++m_layout_count;
        return reinterpret_cast<VkDescriptorSetLayout>(
            static_cast<std::uintptr_t>(1u));
    }

    std::expected<VkDescriptorPool, std::string_view> createPool(
        const VkDescriptorPoolCreateInfo& createInfo) override {
        m_last_max_sets = createInfo.maxSets;
        m_last_pool_size_count = createInfo.poolSizeCount;
        if (createInfo.poolSizeCount > 0u && createInfo.pPoolSizes != nullptr) {
            for (std::uint32_t sizeIndex = 0u; sizeIndex < createInfo.poolSizeCount;
                 ++sizeIndex) {
                m_last_pool_descriptor_counts.push_back(
                    createInfo.pPoolSizes[sizeIndex].descriptorCount);
            }
        }
        if (m_failure_point == FailurePoint::POOL) {
            return std::unexpected("fake pool failure");
        }
        ++m_pool_count;
        return reinterpret_cast<VkDescriptorPool>(static_cast<std::uintptr_t>(2u));
    }

    std::expected<VkDescriptorSet, std::string_view> allocateSet(
        VkDescriptorPool pool, VkDescriptorSetLayout setLayout) override {
        (void) pool;
        (void) setLayout;
        if (m_failure_point == FailurePoint::SET) {
            return std::unexpected("fake set failure");
        }
        ++m_set_count;
        return reinterpret_cast<VkDescriptorSet>(static_cast<std::uintptr_t>(3u));
    }

    void destroyPool(VkDescriptorPool pool) noexcept override {
        (void) pool;
        ++m_destroy_pool_count;
    }

    void updateDescriptorSets(std::span<const VkWriteDescriptorSet> writes) override {
        for (const VkWriteDescriptorSet& write : writes) {
            m_last_write = write;
            if (write.pImageInfo != nullptr && write.descriptorCount > 0u) {
                m_last_image_info = *write.pImageInfo;
            }
        }
        m_write_count += static_cast<std::uint32_t>(writes.size());
    }

    void destroySetLayout(VkDescriptorSetLayout setLayout) noexcept override {
        (void) setLayout;
        ++m_destroy_layout_count;
    }

    std::uint32_t m_write_count = 0u;
    VkWriteDescriptorSet m_last_write{};
    VkDescriptorImageInfo m_last_image_info{};

    std::uint32_t m_layout_count = 0u;
    std::uint32_t m_pool_count = 0u;
    std::uint32_t m_set_count = 0u;
    std::uint32_t m_destroy_pool_count = 0u;
    std::uint32_t m_destroy_layout_count = 0u;
    std::uint32_t m_last_binding_count = 0u;
    std::uint32_t m_last_max_sets = 0u;
    std::uint32_t m_last_pool_size_count = 0u;
    std::vector<VkDescriptorType> m_last_binding_types;
    std::vector<std::uint32_t> m_last_binding_counts;
    std::vector<std::uint32_t> m_last_pool_descriptor_counts;

private:
    FailurePoint m_failure_point;
};

VulkanDescriptorBindingInput makeCombinedImageSamplerBinding() {
    VulkanDescriptorBindingInput binding;
    binding.m_set_number = 0u;
    binding.m_binding_number = 7u;
    binding.m_descriptor_kind = Bindings::DescriptorKind::COMBINED_IMAGE_SAMPLER;
    binding.m_descriptor_count = 2u;
    binding.m_stage_mask = Bindings::m_stage_fragment;
    return binding;
}

VulkanDescriptorBindingInput makeUniformBufferBinding() {
    VulkanDescriptorBindingInput binding;
    binding.m_set_number = 0u;
    binding.m_binding_number = 8u;
    binding.m_descriptor_kind = Bindings::DescriptorKind::UNIFORM_BUFFER;
    binding.m_descriptor_count = 1u;
    binding.m_stage_mask = Bindings::m_stage_vertex | Bindings::m_stage_fragment;
    return binding;
}

} // namespace

TEST_CASE("Descriptor mapping translates kinds stages and bindings") {
    REQUIRE(mapDescriptorType(Bindings::DescriptorKind::SAMPLER).value()
            == VK_DESCRIPTOR_TYPE_SAMPLER);
    REQUIRE(mapDescriptorType(Bindings::DescriptorKind::COMBINED_IMAGE_SAMPLER).value()
            == VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER);
    REQUIRE(mapDescriptorType(Bindings::DescriptorKind::SAMPLED_IMAGE).value()
            == VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE);
    REQUIRE(mapDescriptorType(Bindings::DescriptorKind::STORAGE_IMAGE).value()
            == VK_DESCRIPTOR_TYPE_STORAGE_IMAGE);
    REQUIRE(mapDescriptorType(Bindings::DescriptorKind::UNIFORM_BUFFER).value()
            == VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER);
    REQUIRE(mapDescriptorType(Bindings::DescriptorKind::STORAGE_BUFFER).value()
            == VK_DESCRIPTOR_TYPE_STORAGE_BUFFER);

    REQUIRE(mapDescriptorStageMask(Bindings::m_stage_vertex | Bindings::m_stage_fragment).value()
            == (VK_SHADER_STAGE_VERTEX_BIT | VK_SHADER_STAGE_FRAGMENT_BIT));
    REQUIRE(mapDescriptorStageMask(Bindings::m_stage_compute).value()
            == VK_SHADER_STAGE_COMPUTE_BIT);
    REQUIRE_FALSE(mapDescriptorStageMask(0u).has_value());
    REQUIRE_FALSE(mapDescriptorStageMask(1u << 8u).has_value());

    const auto layoutBinding = buildDescriptorSetLayoutBinding(makeCombinedImageSamplerBinding());
    REQUIRE(layoutBinding.has_value());
    REQUIRE(layoutBinding->binding == 7u);
    REQUIRE(layoutBinding->descriptorType == VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER);
    REQUIRE(layoutBinding->descriptorCount == 2u);
    REQUIRE(layoutBinding->stageFlags == VK_SHADER_STAGE_FRAGMENT_BIT);

    VulkanDescriptorBindingInput zeroCount = makeUniformBufferBinding();
    zeroCount.m_descriptor_count = 0u;
    REQUIRE_FALSE(buildDescriptorSetLayoutBinding(zeroCount).has_value());

    const std::vector<VulkanDescriptorBindingInput> bindings{makeCombinedImageSamplerBinding(),
                                                            makeUniformBufferBinding()};
    REQUIRE(totalDescriptorCount(static_cast<std::uint32_t>(bindings.size()), bindings.data())
            == 3u);
}

TEST_CASE("Descriptor allocator creates a layout pool and set") {
    FakeDescriptorBackend backend;
    VulkanDescriptorAllocator allocator(backend);
    const std::vector<VulkanDescriptorBindingInput> bindings{makeCombinedImageSamplerBinding(),
                                                            makeUniformBufferBinding()};

    auto handles = allocator.allocate(bindings, 64u);

    REQUIRE(handles.has_value());
    REQUIRE(handles->m_layout
            == reinterpret_cast<VkDescriptorSetLayout>(static_cast<std::uintptr_t>(1u)));
    REQUIRE(handles->m_pool
            == reinterpret_cast<VkDescriptorPool>(static_cast<std::uintptr_t>(2u)));
    REQUIRE(handles->m_set
            == reinterpret_cast<VkDescriptorSet>(static_cast<std::uintptr_t>(3u)));
    REQUIRE(backend.m_last_binding_count == 2u);
    REQUIRE(backend.m_last_binding_types
            == std::vector<VkDescriptorType>{VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER,
                                             VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER});
    REQUIRE(backend.m_last_max_sets == 1u);
    REQUIRE(backend.m_last_pool_size_count == 2u);

    allocator.release(handles.value());
    REQUIRE(backend.m_destroy_pool_count == 1u);
    REQUIRE(backend.m_destroy_layout_count == 1u);
}

TEST_CASE("Descriptor allocator writes one combined image sampler into an allocated set") {
    FakeDescriptorBackend backend;
    VulkanDescriptorAllocator allocator(backend);
    const std::vector<VulkanDescriptorBindingInput> bindings{makeCombinedImageSamplerBinding()};
    auto handles = allocator.allocate(bindings, 0u);
    REQUIRE(handles.has_value());
    const VkSampler sampler = reinterpret_cast<VkSampler>(static_cast<std::uintptr_t>(70u));
    const VkImageView view = reinterpret_cast<VkImageView>(static_cast<std::uintptr_t>(71u));

    allocator.writeCombinedImageSampler(handles->m_set, 7u, 1u, sampler, view,
                                        VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);

    REQUIRE(backend.m_write_count == 1u);
    REQUIRE(backend.m_last_write.dstSet == handles->m_set);
    REQUIRE(backend.m_last_write.dstBinding == 7u);
    REQUIRE(backend.m_last_write.dstArrayElement == 1u);
    REQUIRE(backend.m_last_write.descriptorCount == 1u);
    REQUIRE(backend.m_last_write.descriptorType == VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER);
    REQUIRE(backend.m_last_image_info.sampler == sampler);
    REQUIRE(backend.m_last_image_info.imageView == view);
    REQUIRE(backend.m_last_image_info.imageLayout == VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
}

TEST_CASE("Descriptor allocator rolls back every failure path") {
    const std::vector<VulkanDescriptorBindingInput> bindings{makeCombinedImageSamplerBinding()};
    SECTION("layout creation fails") {
        FakeDescriptorBackend backend(FakeDescriptorBackend::FailurePoint::LAYOUT);
        VulkanDescriptorAllocator allocator(backend);
        REQUIRE_FALSE(allocator.allocate(bindings, 0u).has_value());
        REQUIRE(backend.m_destroy_layout_count == 0u);
        REQUIRE(backend.m_destroy_pool_count == 0u);
    }
    SECTION("pool creation fails") {
        FakeDescriptorBackend backend(FakeDescriptorBackend::FailurePoint::POOL);
        VulkanDescriptorAllocator allocator(backend);
        REQUIRE_FALSE(allocator.allocate(bindings, 0u).has_value());
        REQUIRE(backend.m_destroy_layout_count == 1u);
        REQUIRE(backend.m_destroy_pool_count == 0u);
    }
    SECTION("set allocation fails") {
        FakeDescriptorBackend backend(FakeDescriptorBackend::FailurePoint::SET);
        VulkanDescriptorAllocator allocator(backend);
        REQUIRE_FALSE(allocator.allocate(bindings, 0u).has_value());
        REQUIRE(backend.m_destroy_pool_count == 1u);
        REQUIRE(backend.m_destroy_layout_count == 1u);
    }
    SECTION("invalid bindings never reach the backend") {
        FakeDescriptorBackend backend;
        VulkanDescriptorAllocator allocator(backend);
        VulkanDescriptorBindingInput invalid = makeCombinedImageSamplerBinding();
        invalid.m_stage_mask = 0u;
        REQUIRE_FALSE(allocator.allocate(std::span<const VulkanDescriptorBindingInput>(
                                             &invalid, 1u), 0u)
                          .has_value());
        REQUIRE(backend.m_layout_count == 0u);
        REQUIRE_FALSE(allocator.allocate({}, 0u).has_value());
    }
}
