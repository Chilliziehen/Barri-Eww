#include "BarriEww/Vulkan/VulkanResourceDriver.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstdint>
#include <expected>
#include <string_view>

using namespace BarriEww;

namespace {

class FakeVulkanBufferAllocator final : public VulkanBufferAllocator {
public:
    enum class FailurePoint : std::uint8_t {
        NONE = 0,
        CREATE = 1,
        SELECT = 2,
        ALLOCATE = 3,
        BIND = 4
    };

    explicit FakeVulkanBufferAllocator(FailurePoint failurePoint = FailurePoint::NONE)
        : m_failure_point(failurePoint) {
    }

    std::expected<VkBuffer, std::string_view> createBuffer(
        const VkBufferCreateInfo& createInfo) override {
        if (m_failure_point == FailurePoint::CREATE) {
            return std::unexpected("fake create failure");
        }
        m_last_create_info = createInfo;
        ++m_create_count;
        return reinterpret_cast<VkBuffer>(static_cast<std::uintptr_t>(1u));
    }

    VkMemoryRequirements bufferMemoryRequirements(VkBuffer buffer) noexcept override {
        (void) buffer;
        VkMemoryRequirements requirements{};
        requirements.size = 256u;
        requirements.alignment = 256u;
        requirements.memoryTypeBits = 0b11u;
        return requirements;
    }

    std::expected<std::uint32_t, std::string_view> selectMemoryType(
        std::uint32_t typeBits, VkMemoryPropertyFlags requiredProperties) override {
        if (m_failure_point == FailurePoint::SELECT) {
            return std::unexpected("fake select failure");
        }
        (void) typeBits;
        (void) requiredProperties;
        return 0u;
    }

    std::expected<VkDeviceMemory, std::string_view> allocateMemory(
        std::uint64_t byteSize, std::uint32_t memoryTypeIndex) override {
        if (m_failure_point == FailurePoint::ALLOCATE) {
            return std::unexpected("fake allocate failure");
        }
        (void) byteSize;
        (void) memoryTypeIndex;
        ++m_allocate_count;
        return reinterpret_cast<VkDeviceMemory>(static_cast<std::uintptr_t>(2u));
    }

    std::expected<void, std::string_view> bindBufferMemory(
        VkBuffer buffer, VkDeviceMemory memory, std::uint64_t memoryOffset) override {
        if (m_failure_point == FailurePoint::BIND) {
            return std::unexpected("fake bind failure");
        }
        (void) buffer;
        (void) memory;
        (void) memoryOffset;
        ++m_bind_count;
        return std::expected<void, std::string_view>{};
    }

    void destroyBuffer(VkBuffer buffer) noexcept override {
        (void) buffer;
        ++m_destroy_count;
    }

    void freeMemory(VkDeviceMemory memory) noexcept override {
        (void) memory;
        ++m_free_count;
    }

    VkBufferCreateInfo m_last_create_info{};
    std::uint32_t m_create_count = 0u;
    std::uint32_t m_allocate_count = 0u;
    std::uint32_t m_bind_count = 0u;
    std::uint32_t m_destroy_count = 0u;
    std::uint32_t m_free_count = 0u;

private:
    FailurePoint m_failure_point;
};

Rendering::Interoperability::ResourceDriver::BufferAllocationRequest makeRequest() {
    Rendering::Interoperability::ResourceDriver::BufferAllocationRequest request;
    request.m_byte_size = 4096u;
    request.m_alignment = 256u;
    request.m_usage_mask = (1ull << 8u) | (1ull << 9u);
    request.m_memory_kind = 2u;
    return request;
}

} // namespace

TEST_CASE("Vulkan driver creates a bound buffer backing") {
    FakeVulkanBufferAllocator allocator;
    VulkanResourceDriver driver(allocator);

    const auto backing = driver.createBuffer(makeRequest());

    REQUIRE(backing.has_value());
    REQUIRE(backing->m_backing_identifier == 1u);
    REQUIRE(backing->m_backing_generation == 1u);
    REQUIRE(allocator.m_create_count == 1u);
    REQUIRE(allocator.m_allocate_count == 1u);
    REQUIRE(allocator.m_bind_count == 1u);
    REQUIRE(allocator.m_last_create_info.size == 4096u);
    REQUIRE(allocator.m_last_create_info.usage
            == (VK_BUFFER_USAGE_TRANSFER_DST_BIT | VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT));
    REQUIRE(driver.containsBacking(1u));

    driver.destroyBacking(1u);
    REQUIRE_FALSE(driver.containsBacking(1u));
    REQUIRE(allocator.m_destroy_count == 1u);
    REQUIRE(allocator.m_free_count == 1u);

    driver.destroyBacking(1u);
    REQUIRE(allocator.m_destroy_count == 1u);
}

TEST_CASE("Vulkan driver cleans up every buffer failure path") {
    SECTION("buffer creation fails") {
        FakeVulkanBufferAllocator allocator(FakeVulkanBufferAllocator::FailurePoint::CREATE);
        VulkanResourceDriver driver(allocator);
        REQUIRE_FALSE(driver.createBuffer(makeRequest()).has_value());
        REQUIRE(allocator.m_destroy_count == 0u);
        REQUIRE(allocator.m_free_count == 0u);
    }
    SECTION("memory type selection fails") {
        FakeVulkanBufferAllocator allocator(FakeVulkanBufferAllocator::FailurePoint::SELECT);
        VulkanResourceDriver driver(allocator);
        REQUIRE_FALSE(driver.createBuffer(makeRequest()).has_value());
        REQUIRE(allocator.m_destroy_count == 1u);
        REQUIRE(allocator.m_free_count == 0u);
    }
    SECTION("memory allocation fails") {
        FakeVulkanBufferAllocator allocator(FakeVulkanBufferAllocator::FailurePoint::ALLOCATE);
        VulkanResourceDriver driver(allocator);
        REQUIRE_FALSE(driver.createBuffer(makeRequest()).has_value());
        REQUIRE(allocator.m_destroy_count == 1u);
        REQUIRE(allocator.m_free_count == 0u);
    }
    SECTION("binding fails") {
        FakeVulkanBufferAllocator allocator(FakeVulkanBufferAllocator::FailurePoint::BIND);
        VulkanResourceDriver driver(allocator);
        REQUIRE_FALSE(driver.createBuffer(makeRequest()).has_value());
        REQUIRE(allocator.m_destroy_count == 1u);
        REQUIRE(allocator.m_free_count == 1u);
    }
}

TEST_CASE("Vulkan driver rejects unsupported neutral requests") {
    FakeVulkanBufferAllocator allocator;
    VulkanResourceDriver driver(allocator);

    Rendering::Interoperability::ResourceDriver::BufferAllocationRequest emptyUsage =
        makeRequest();
    emptyUsage.m_usage_mask = 0u;
    REQUIRE_FALSE(driver.createBuffer(emptyUsage).has_value());

    Rendering::Interoperability::ResourceDriver::BufferAllocationRequest unknownKind =
        makeRequest();
    unknownKind.m_memory_kind = 9u;
    REQUIRE_FALSE(driver.createBuffer(unknownKind).has_value());

    Rendering::Interoperability::ResourceDriver::BufferAllocationRequest zeroSize =
        makeRequest();
    zeroSize.m_byte_size = 0u;
    REQUIRE_FALSE(driver.createBuffer(zeroSize).has_value());
    REQUIRE(allocator.m_create_count == 0u);

    Rendering::Interoperability::ResourceDriver::ImageAllocationRequest imageRequest;
    REQUIRE_FALSE(driver.createImage(imageRequest).has_value());
}
