#include "BarriEww/Vulkan/VulkanResourceDriver.hpp"
#include "BarriEww/Vulkan/VulkanImageAllocator.hpp"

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

class FakeVulkanImageAllocator final : public VulkanImageAllocator {
public:
    enum class FailurePoint : std::uint8_t {
        NONE = 0,
        CREATE = 1,
        SELECT = 2,
        ALLOCATE = 3,
        BIND = 4
    };

    explicit FakeVulkanImageAllocator(FailurePoint failurePoint = FailurePoint::NONE)
        : m_failure_point(failurePoint) {
    }

    std::expected<VkImage, std::string_view> createImage(
        const VkImageCreateInfo& createInfo) override {
        if (m_failure_point == FailurePoint::CREATE) {
            return std::unexpected("fake image create failure");
        }
        m_last_create_info = createInfo;
        ++m_create_count;
        return reinterpret_cast<VkImage>(static_cast<std::uintptr_t>(3u));
    }

    VkMemoryRequirements imageMemoryRequirements(VkImage image) noexcept override {
        (void) image;
        VkMemoryRequirements requirements{};
        requirements.size = 4096u;
        requirements.alignment = 256u;
        requirements.memoryTypeBits = 0b1u;
        return requirements;
    }

    std::expected<std::uint32_t, std::string_view> selectMemoryType(
        std::uint32_t typeBits, VkMemoryPropertyFlags requiredProperties) override {
        if (m_failure_point == FailurePoint::SELECT) {
            return std::unexpected("fake image select failure");
        }
        (void) typeBits;
        (void) requiredProperties;
        return 0u;
    }

    std::expected<VkDeviceMemory, std::string_view> allocateMemory(
        std::uint64_t byteSize, std::uint32_t memoryTypeIndex) override {
        if (m_failure_point == FailurePoint::ALLOCATE) {
            return std::unexpected("fake image allocate failure");
        }
        (void) byteSize;
        (void) memoryTypeIndex;
        ++m_allocate_count;
        return reinterpret_cast<VkDeviceMemory>(static_cast<std::uintptr_t>(4u));
    }

    std::expected<void, std::string_view> bindImageMemory(
        VkImage image, VkDeviceMemory memory, std::uint64_t memoryOffset) override {
        if (m_failure_point == FailurePoint::BIND) {
            return std::unexpected("fake image bind failure");
        }
        (void) image;
        (void) memory;
        (void) memoryOffset;
        ++m_bind_count;
        return std::expected<void, std::string_view>{};
    }

    void destroyImage(VkImage image) noexcept override {
        (void) image;
        ++m_destroy_count;
    }

    void freeMemory(VkDeviceMemory memory) noexcept override {
        (void) memory;
        ++m_free_count;
    }

    VkImageCreateInfo m_last_create_info{};
    std::uint32_t m_create_count = 0u;
    std::uint32_t m_allocate_count = 0u;
    std::uint32_t m_bind_count = 0u;
    std::uint32_t m_destroy_count = 0u;
    std::uint32_t m_free_count = 0u;

private:
    FailurePoint m_failure_point;
};

Rendering::Interoperability::ResourceDriver::ImageAllocationRequest makeImageRequest() {
    Rendering::Interoperability::ResourceDriver::ImageAllocationRequest request;
    request.m_format = 1u;
    request.m_width = 320u;
    request.m_height = 240u;
    request.m_depth = 1u;
    request.m_mipmap_level_count = 1u;
    request.m_layer_count = 1u;
    request.m_sample_count = 1u;
    request.m_dimension = 2u;
    request.m_usage_mask = 1ull | 2ull;
    return request;
}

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

TEST_CASE("Vulkan driver creates a bound image backing") {
    FakeVulkanBufferAllocator bufferAllocator;
    FakeVulkanImageAllocator imageAllocator;
    VulkanResourceDriver driver(bufferAllocator, imageAllocator);

    const auto backing = driver.createImage(makeImageRequest());

    REQUIRE(backing.has_value());
    REQUIRE(backing->m_backing_identifier == 1u);
    REQUIRE(imageAllocator.m_create_count == 1u);
    REQUIRE(imageAllocator.m_allocate_count == 1u);
    REQUIRE(imageAllocator.m_bind_count == 1u);
    REQUIRE(imageAllocator.m_last_create_info.imageType == VK_IMAGE_TYPE_2D);
    REQUIRE(imageAllocator.m_last_create_info.extent.width == 320u);
    REQUIRE(driver.containsBacking(1u));

    driver.destroyBacking(1u);
    REQUIRE_FALSE(driver.containsBacking(1u));
    REQUIRE(imageAllocator.m_destroy_count == 1u);
    REQUIRE(imageAllocator.m_free_count == 1u);
}

TEST_CASE("Vulkan driver cleans up every image failure path") {
    SECTION("image creation fails") {
        FakeVulkanBufferAllocator bufferAllocator;
        FakeVulkanImageAllocator imageAllocator(FakeVulkanImageAllocator::FailurePoint::CREATE);
        VulkanResourceDriver driver(bufferAllocator, imageAllocator);
        REQUIRE_FALSE(driver.createImage(makeImageRequest()).has_value());
        REQUIRE(imageAllocator.m_destroy_count == 0u);
        REQUIRE(imageAllocator.m_free_count == 0u);
    }
    SECTION("memory type selection fails") {
        FakeVulkanBufferAllocator bufferAllocator;
        FakeVulkanImageAllocator imageAllocator(FakeVulkanImageAllocator::FailurePoint::SELECT);
        VulkanResourceDriver driver(bufferAllocator, imageAllocator);
        REQUIRE_FALSE(driver.createImage(makeImageRequest()).has_value());
        REQUIRE(imageAllocator.m_destroy_count == 1u);
        REQUIRE(imageAllocator.m_free_count == 0u);
    }
    SECTION("memory allocation fails") {
        FakeVulkanBufferAllocator bufferAllocator;
        FakeVulkanImageAllocator imageAllocator(
            FakeVulkanImageAllocator::FailurePoint::ALLOCATE);
        VulkanResourceDriver driver(bufferAllocator, imageAllocator);
        REQUIRE_FALSE(driver.createImage(makeImageRequest()).has_value());
        REQUIRE(imageAllocator.m_destroy_count == 1u);
        REQUIRE(imageAllocator.m_free_count == 0u);
    }
    SECTION("binding fails") {
        FakeVulkanBufferAllocator bufferAllocator;
        FakeVulkanImageAllocator imageAllocator(FakeVulkanImageAllocator::FailurePoint::BIND);
        VulkanResourceDriver driver(bufferAllocator, imageAllocator);
        REQUIRE_FALSE(driver.createImage(makeImageRequest()).has_value());
        REQUIRE(imageAllocator.m_destroy_count == 1u);
        REQUIRE(imageAllocator.m_free_count == 1u);
    }
    SECTION("presentation usage is not valid for owned images") {
        FakeVulkanBufferAllocator bufferAllocator;
        FakeVulkanImageAllocator imageAllocator;
        VulkanResourceDriver driver(bufferAllocator, imageAllocator);
        Rendering::Interoperability::ResourceDriver::ImageAllocationRequest request =
            makeImageRequest();
        request.m_usage_mask = 2048ull;
        REQUIRE_FALSE(driver.createImage(request).has_value());
        REQUIRE(imageAllocator.m_create_count == 0u);
    }
}
