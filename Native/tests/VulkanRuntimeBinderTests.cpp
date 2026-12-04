#include "BarriEww/Vulkan/VulkanRuntimeBinder.hpp"

#include <catch2/catch_test_macros.hpp>

#include <array>
#include <cstdint>
#include <expected>
#include <memory>
#include <optional>
#include <span>
#include <string_view>

using namespace BarriEww;
using namespace BarriEww::Rendering;
using namespace BarriEww::Rendering::Interoperability;

namespace {

class FakeBufferAllocator final : public VulkanBufferAllocator {
public:
    std::expected<VkBuffer, std::string_view> createBuffer(
        const VkBufferCreateInfo& createInfo) override {
        (void) createInfo;
        return VK_NULL_HANDLE;
    }
    VkMemoryRequirements bufferMemoryRequirements(VkBuffer buffer) noexcept override {
        (void) buffer;
        return VkMemoryRequirements{};
    }
    std::expected<std::uint32_t, std::string_view> selectMemoryType(
        std::uint32_t typeBits, VkMemoryPropertyFlags requiredProperties) override {
        (void) typeBits;
        (void) requiredProperties;
        return 0u;
    }
    std::expected<VkDeviceMemory, std::string_view> allocateMemory(
        std::uint64_t byteSize, std::uint32_t memoryTypeIndex) override {
        (void) byteSize;
        (void) memoryTypeIndex;
        return VK_NULL_HANDLE;
    }
    std::expected<void, std::string_view> bindBufferMemory(
        VkBuffer buffer, VkDeviceMemory memory, std::uint64_t memoryOffset) override {
        (void) buffer;
        (void) memory;
        (void) memoryOffset;
        return {};
    }
    void destroyBuffer(VkBuffer buffer) noexcept override { (void) buffer; }
    void freeMemory(VkDeviceMemory memory) noexcept override { (void) memory; }
};

class FakeImageAllocator final : public VulkanImageAllocator {
public:
    std::expected<VkImage, std::string_view> createImage(
        const VkImageCreateInfo& createInfo) override {
        (void) createInfo;
        return VK_NULL_HANDLE;
    }
    VkMemoryRequirements imageMemoryRequirements(VkImage image) noexcept override {
        (void) image;
        return VkMemoryRequirements{};
    }
    std::expected<std::uint32_t, std::string_view> selectMemoryType(
        std::uint32_t typeBits, VkMemoryPropertyFlags requiredProperties) override {
        (void) typeBits;
        (void) requiredProperties;
        return 0u;
    }
    std::expected<VkDeviceMemory, std::string_view> allocateMemory(
        std::uint64_t byteSize, std::uint32_t memoryTypeIndex) override {
        (void) byteSize;
        (void) memoryTypeIndex;
        return VK_NULL_HANDLE;
    }
    std::expected<void, std::string_view> bindImageMemory(
        VkImage image, VkDeviceMemory memory, std::uint64_t memoryOffset) override {
        (void) image;
        (void) memory;
        (void) memoryOffset;
        return {};
    }
    void destroyImage(VkImage image) noexcept override { (void) image; }
    void freeMemory(VkDeviceMemory memory) noexcept override { (void) memory; }
};

class FakeCommandBackend final : public VulkanCommandBackend {
    [[nodiscard]] VkDevice logicalDevice() const noexcept override {
        return VK_NULL_HANDLE;
    }

public:
    std::expected<VkCommandPool, std::string_view> createPool(
        std::uint32_t queueFamilyIndex, VkCommandPoolCreateFlags flags) override {
        (void) queueFamilyIndex;
        (void) flags;
        return VK_NULL_HANDLE;
    }
    std::expected<VkCommandBuffer, std::string_view> allocateBuffer(
        VkCommandPool pool, VkCommandBufferLevel level) override {
        (void) pool;
        (void) level;
        return VK_NULL_HANDLE;
    }
    std::expected<void, std::string_view> beginBuffer(
        VkCommandBuffer buffer, VkCommandBufferUsageFlags usage) override {
        (void) buffer;
        (void) usage;
        return {};
    }
    std::expected<void, std::string_view> endBuffer(VkCommandBuffer buffer) override {
        (void) buffer;
        return {};
    }
    std::expected<VkFence, std::string_view> createFence() override { return VK_NULL_HANDLE; }
    std::expected<void, std::string_view> submit(VkCommandBuffer buffer, VkQueue queue,
                                                 VkFence fence) override {
        (void) buffer;
        (void) queue;
        (void) fence;
        return {};
    }
    std::expected<void, std::string_view> waitFence(
        VkFence fence, std::uint64_t timeoutNanoseconds) override {
        (void) fence;
        (void) timeoutNanoseconds;
        return {};
    }
    std::expected<bool, std::string_view> getFenceStatus(VkFence fence) override {
        (void) fence;
        return true;
    }
    void destroyFence(VkFence fence) noexcept override { (void) fence; }
    void freeBuffer(VkCommandPool pool, VkCommandBuffer buffer) noexcept override {
        (void) pool;
        (void) buffer;
    }
    void destroyPool(VkCommandPool pool) noexcept override { (void) pool; }
};

class FakeUploadBackend final : public VulkanUploadBackend {
public:
    std::expected<VulkanStagingAllocation, std::string_view> createStaging(
        std::uint64_t byteSize) override {
        (void) byteSize;
        return std::unexpected("not used");
    }
    void writeStaging(const VulkanStagingAllocation& staging, std::uint64_t byteOffset,
                      const void* sourceBytes, std::uint64_t byteCount) noexcept override {
        (void) staging;
        (void) byteOffset;
        (void) sourceBytes;
        (void) byteCount;
    }
    void destroyStaging(const VulkanStagingAllocation& staging) noexcept override {
        (void) staging;
    }
    void cmdStagingBarrier(VkCommandBuffer commandBuffer, VkBuffer stagingBuffer) noexcept override {
        (void) commandBuffer;
        (void) stagingBuffer;
    }
    void cmdCopyBuffer(VkCommandBuffer commandBuffer, VkBuffer source, VkBuffer destination,
                       std::uint64_t sourceOffset, std::uint64_t destinationOffset,
                       std::uint64_t byteCount) noexcept override {
        (void) commandBuffer;
        (void) source;
        (void) destination;
        (void) sourceOffset;
        (void) destinationOffset;
        (void) byteCount;
    }
    void cmdCopyBufferToImage(VkCommandBuffer commandBuffer, VkBuffer source, VkImage destination,
                              std::uint64_t sourceOffset, std::uint32_t rowPitchBytes,
                              std::uint32_t texelByteSize, std::uint32_t imageHeight,
                              std::uint32_t width,
                              std::uint32_t height, std::uint32_t mipLevel,
                              std::uint32_t arrayLayer) noexcept override {
        (void) commandBuffer;
        (void) source;
        (void) destination;
        (void) sourceOffset;
        (void) rowPitchBytes;
        (void) texelByteSize;
        (void) imageHeight;
        (void) width;
        (void) height;
        (void) mipLevel;
        (void) arrayLayer;
    }
    void cmdImageBarrier(VkCommandBuffer commandBuffer, VkImage image, VkImageLayout oldLayout,
                         VkImageLayout newLayout, std::uint32_t aspectMask,
                         std::uint32_t mipLevel, std::uint32_t layerCount) noexcept override {
        (void) commandBuffer;
        (void) image;
        (void) oldLayout;
        (void) newLayout;
        (void) aspectMask;
        (void) mipLevel;
        (void) layerCount;
    }
};

class FakeDescriptorBackend final : public VulkanDescriptorBackend {
public:
    std::expected<VkDescriptorSetLayout, std::string_view> createSetLayout(
        const VkDescriptorSetLayoutCreateInfo& createInfo) override {
        (void) createInfo;
        return VK_NULL_HANDLE;
    }
    std::expected<VkDescriptorPool, std::string_view> createPool(
        const VkDescriptorPoolCreateInfo& createInfo) override {
        (void) createInfo;
        return VK_NULL_HANDLE;
    }
    std::expected<VkDescriptorSet, std::string_view> allocateSet(
        VkDescriptorPool pool, VkDescriptorSetLayout setLayout) override {
        (void) pool;
        (void) setLayout;
        return VK_NULL_HANDLE;
    }
    void destroyPool(VkDescriptorPool pool) noexcept override { (void) pool; }
    void updateDescriptorSets(std::span<const VkWriteDescriptorSet> writes) override {
        (void) writes;
    }
    void destroySetLayout(VkDescriptorSetLayout setLayout) noexcept override {
        (void) setLayout;
    }
};

class FakePipelineBackend final : public VulkanPipelineBackend {
public:
    std::expected<VkPipelineLayout, std::string_view> createPipelineLayout(
        const VkPipelineLayoutCreateInfo& createInfo) override {
        (void) createInfo;
        return VK_NULL_HANDLE;
    }
    std::expected<VkShaderModule, std::string_view> createShaderModule(
        const VkShaderModuleCreateInfo& createInfo) override {
        (void) createInfo;
        return VK_NULL_HANDLE;
    }
    std::expected<VkPipeline, std::string_view> createGraphicsPipeline(
        const VkGraphicsPipelineCreateInfo& createInfo) override {
        (void) createInfo;
        return VK_NULL_HANDLE;
    }
    void destroyPipeline(VkPipeline pipeline) noexcept override { (void) pipeline; }
    void destroyPipelineLayout(VkPipelineLayout pipelineLayout) noexcept override {
        (void) pipelineLayout;
    }
    void destroyShaderModule(VkShaderModule shaderModule) noexcept override {
        (void) shaderModule;
    }
};

class FakeSamplerBackend final : public VulkanSamplerBackend {
public:
    std::expected<VkSampler, std::string_view> createSampler(
        const VkSamplerCreateInfo& createInfo) override {
        (void) createInfo;
        return VK_NULL_HANDLE;
    }
    void destroySampler(VkSampler sampler) noexcept override { (void) sampler; }
};

std::shared_ptr<RenderingRuntime> makeRuntime() {
    RuntimeCreate create;
    create.m_instance_handle = 1u;
    create.m_physical_device_handle = 2u;
    create.m_logical_device_handle = 3u;
    create.m_graphics_queue_handle = 4u;
    create.m_device_generation = 7u;
    create.m_host_owner_generation = 8u;
    create.m_worker_count = 1u;
    create.m_queue_capacity = 2u;
    create.m_maximum_frames_in_flight = 2u;
    create.m_enabled_api_version = 14u;
    create.m_maximum_tasks_per_execution = 8u;
    create.m_maximum_input_bytes = 65536u;
    create.m_maximum_resource_count = 16u;
    create.m_shutdown_timeout_nanoseconds = 1000000u;
    RuntimeLimits limits;
    limits.m_foundation_limits = {4u, 16u, 32u, 2u, 8u, 65536u, 65536u, 2u, 1u, 2u, 1u, 65536u};
    limits.m_maximum_receipt_count = 8u;
    limits.m_maximum_descriptor_count = 32u;
    limits.m_maximum_barrier_count = 16u;
    const auto runtime = RenderingRuntime::create(create, limits);
    REQUIRE(runtime.has_value());
    return runtime.value();
}

} // namespace

TEST_CASE("Runtime binder attaches the whole Vulkan path") {
    FakeBufferAllocator bufferAllocator;
    FakeImageAllocator imageAllocator;
    FakeCommandBackend commandBackend;
    FakeUploadBackend uploadBackend;
    FakeDescriptorBackend descriptorBackend;
    FakeSamplerBackend samplerBackend;
    FakePipelineBackend pipelineBackend;
    {
        auto runtime = makeRuntime();
        VulkanRuntimeBinder binder(bufferAllocator, imageAllocator, commandBackend, uploadBackend,
                                   descriptorBackend, samplerBackend, pipelineBackend,
                                   VK_NULL_HANDLE, 0u, 7u);

        REQUIRE(binder.bind(*runtime));

        REQUIRE(runtime->getResourceManager() != nullptr);
        REQUIRE(runtime->getUploadExecutor() != nullptr);
        REQUIRE(runtime->getExecutionBackendFactory() != nullptr);
        REQUIRE(runtime->close());
    }
    RenderingRuntime::getRuntimeRegistry().collectUnreferenced();
}
