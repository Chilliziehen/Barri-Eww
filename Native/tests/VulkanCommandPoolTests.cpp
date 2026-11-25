#include "BarriEww/Vulkan/VulkanCommandPool.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstdint>
#include <expected>
#include <string_view>
#include <vector>

using namespace BarriEww;

namespace {

class FakeCommandBackend final : public VulkanCommandBackend {
    [[nodiscard]] VkDevice logicalDevice() const noexcept override {
        return VK_NULL_HANDLE;
    }

public:
    enum class FailurePoint : std::uint8_t {
        NONE = 0,
        CREATE_POOL = 1,
        ALLOCATE = 2,
        BEGIN = 3,
        END = 4,
        FENCE = 5,
        SUBMIT = 6,
        WAIT = 7
    };

    explicit FakeCommandBackend(FailurePoint failurePoint = FailurePoint::NONE)
        : m_failure_point(failurePoint) {
    }

    std::expected<VkCommandPool, std::string_view> createPool(
        std::uint32_t queueFamilyIndex, VkCommandPoolCreateFlags flags) override {
        (void) flags;
        m_queue_family_index = queueFamilyIndex;
        if (m_failure_point == FailurePoint::CREATE_POOL) {
            return std::unexpected("fake pool failure");
        }
        ++m_create_pool_count;
        return reinterpret_cast<VkCommandPool>(static_cast<std::uintptr_t>(1u));
    }

    std::expected<VkCommandBuffer, std::string_view> allocateBuffer(
        VkCommandPool pool, VkCommandBufferLevel level) override {
        (void) pool;
        (void) level;
        if (m_failure_point == FailurePoint::ALLOCATE) {
            return std::unexpected("fake allocate failure");
        }
        ++m_allocate_count;
        return reinterpret_cast<VkCommandBuffer>(static_cast<std::uintptr_t>(2u));
    }

    std::expected<void, std::string_view> beginBuffer(
        VkCommandBuffer buffer, VkCommandBufferUsageFlags usage) override {
        (void) buffer;
        (void) usage;
        if (m_failure_point == FailurePoint::BEGIN) {
            return std::unexpected("fake begin failure");
        }
        ++m_begin_count;
        return {};
    }

    std::expected<void, std::string_view> endBuffer(VkCommandBuffer buffer) override {
        (void) buffer;
        if (m_failure_point == FailurePoint::END) {
            return std::unexpected("fake end failure");
        }
        ++m_end_count;
        return {};
    }

    std::expected<VkFence, std::string_view> createFence() override {
        if (m_failure_point == FailurePoint::FENCE) {
            return std::unexpected("fake fence failure");
        }
        ++m_fence_count;
        return reinterpret_cast<VkFence>(static_cast<std::uintptr_t>(3u));
    }

    std::expected<void, std::string_view> submit(
        VkCommandBuffer buffer, VkQueue queue, VkFence fence) override {
        (void) buffer;
        (void) queue;
        (void) fence;
        if (m_failure_point == FailurePoint::SUBMIT) {
            return std::unexpected("fake submit failure");
        }
        ++m_submit_count;
        return {};
    }

    std::expected<void, std::string_view> waitFence(
        VkFence fence, std::uint64_t timeoutNanoseconds) override {
        (void) fence;
        (void) timeoutNanoseconds;
        if (m_failure_point == FailurePoint::WAIT) {
            return std::unexpected("fake wait failure");
        }
        ++m_wait_count;
        return {};
    }

    std::expected<bool, std::string_view> getFenceStatus(VkFence fence) override {
        (void) fence;
        return m_is_fence_signalled;
    }

    void destroyFence(VkFence fence) noexcept override {
        (void) fence;
        ++m_destroy_fence_count;
    }

    void freeBuffer(VkCommandPool pool, VkCommandBuffer buffer) noexcept override {
        (void) pool;
        (void) buffer;
        ++m_free_buffer_count;
    }

    void destroyPool(VkCommandPool pool) noexcept override {
        (void) pool;
        ++m_destroy_pool_count;
    }

    std::uint32_t m_queue_family_index = 99u;
    std::uint32_t m_create_pool_count = 0u;
    std::uint32_t m_allocate_count = 0u;
    std::uint32_t m_begin_count = 0u;
    std::uint32_t m_end_count = 0u;
    std::uint32_t m_fence_count = 0u;
    std::uint32_t m_submit_count = 0u;
    std::uint32_t m_wait_count = 0u;
    std::uint32_t m_destroy_fence_count = 0u;
    std::uint32_t m_free_buffer_count = 0u;
    std::uint32_t m_destroy_pool_count = 0u;
    bool m_is_fence_signalled = false;

private:
    FailurePoint m_failure_point;
};

} // namespace

TEST_CASE("Command pool submits one recorded buffer and cleans up") {
    FakeCommandBackend backend;
    {
        VulkanCommandPool commandPool(backend, 0u,
                                      reinterpret_cast<VkQueue>(static_cast<std::uintptr_t>(9u)));

        const auto result = commandPool.execute(
            [](VkCommandBuffer buffer) {
                (void) buffer;
                return std::expected<void, std::string_view>{};
            },
            1000000u);

        REQUIRE(result.has_value());
        REQUIRE(backend.m_queue_family_index == 0u);
        REQUIRE(backend.m_create_pool_count == 1u);
        REQUIRE(backend.m_allocate_count == 1u);
        REQUIRE(backend.m_begin_count == 1u);
        REQUIRE(backend.m_end_count == 1u);
        REQUIRE(backend.m_fence_count == 1u);
        REQUIRE(backend.m_submit_count == 1u);
        REQUIRE(backend.m_wait_count == 1u);
        REQUIRE(backend.m_free_buffer_count == 1u);
        REQUIRE(commandPool.hasPool());
    }
    REQUIRE(backend.m_destroy_pool_count == 1u);
}

TEST_CASE("Command pool reuses its pool across submissions") {
    FakeCommandBackend backend;
    VulkanCommandPool commandPool(backend, 2u,
                                  reinterpret_cast<VkQueue>(static_cast<std::uintptr_t>(9u)));
    const auto recorder = [](VkCommandBuffer buffer) {
        (void) buffer;
        return std::expected<void, std::string_view>{};
    };

    REQUIRE(commandPool.execute(recorder, 1000u).has_value());
    REQUIRE(commandPool.execute(recorder, 1000u).has_value());

    REQUIRE(backend.m_create_pool_count == 1u);
    REQUIRE(backend.m_allocate_count == 2u);
    REQUIRE(backend.m_destroy_pool_count == 0u);
}

TEST_CASE("Command pool cleans up exactly what it created on every failure") {
    auto recorder = [](VkCommandBuffer buffer) {
        (void) buffer;
        return std::expected<void, std::string_view>{};
    };
    SECTION("pool creation fails") {
        FakeCommandBackend backend(FakeCommandBackend::FailurePoint::CREATE_POOL);
        VulkanCommandPool commandPool(backend, 0u, VK_NULL_HANDLE);
        REQUIRE_FALSE(commandPool.execute(recorder, 1000u).has_value());
        REQUIRE(backend.m_allocate_count == 0u);
        REQUIRE(backend.m_free_buffer_count == 0u);
    }
    SECTION("buffer allocation fails") {
        FakeCommandBackend backend(FakeCommandBackend::FailurePoint::ALLOCATE);
        VulkanCommandPool commandPool(backend, 0u, VK_NULL_HANDLE);
        REQUIRE_FALSE(commandPool.execute(recorder, 1000u).has_value());
        REQUIRE(backend.m_free_buffer_count == 0u);
    }
    SECTION("begin fails and frees the buffer") {
        FakeCommandBackend backend(FakeCommandBackend::FailurePoint::BEGIN);
        VulkanCommandPool commandPool(backend, 0u, VK_NULL_HANDLE);
        REQUIRE_FALSE(commandPool.execute(recorder, 1000u).has_value());
        REQUIRE(backend.m_free_buffer_count == 1u);
        REQUIRE(backend.m_submit_count == 0u);
    }
    SECTION("end fails and frees the buffer") {
        FakeCommandBackend backend(FakeCommandBackend::FailurePoint::END);
        VulkanCommandPool commandPool(backend, 0u, VK_NULL_HANDLE);
        REQUIRE_FALSE(commandPool.execute(recorder, 1000u).has_value());
        REQUIRE(backend.m_free_buffer_count == 1u);
        REQUIRE(backend.m_fence_count == 0u);
    }
    SECTION("fence creation fails") {
        FakeCommandBackend backend(FakeCommandBackend::FailurePoint::FENCE);
        VulkanCommandPool commandPool(backend, 0u, VK_NULL_HANDLE);
        REQUIRE_FALSE(commandPool.execute(recorder, 1000u).has_value());
        REQUIRE(backend.m_free_buffer_count == 1u);
        REQUIRE(backend.m_submit_count == 0u);
    }
    SECTION("submit fails and destroys the fence") {
        FakeCommandBackend backend(FakeCommandBackend::FailurePoint::SUBMIT);
        VulkanCommandPool commandPool(backend, 0u, VK_NULL_HANDLE);
        REQUIRE_FALSE(commandPool.execute(recorder, 1000u).has_value());
        REQUIRE(backend.m_destroy_fence_count == 1u);
        REQUIRE(backend.m_free_buffer_count == 1u);
    }
    SECTION("wait fails but still destroys fence and buffer") {
        FakeCommandBackend backend(FakeCommandBackend::FailurePoint::WAIT);
        VulkanCommandPool commandPool(backend, 0u, VK_NULL_HANDLE);
        REQUIRE_FALSE(commandPool.execute(recorder, 1000u).has_value());
        REQUIRE(backend.m_destroy_fence_count == 1u);
        REQUIRE(backend.m_free_buffer_count == 1u);
    }
    SECTION("recorder failure skips submission") {
        FakeCommandBackend backend;
        VulkanCommandPool commandPool(backend, 0u, VK_NULL_HANDLE);
        const auto result = commandPool.execute(
            [](VkCommandBuffer buffer) {
                (void) buffer;
                return std::unexpected("recorder refused");
            },
            1000u);
        REQUIRE_FALSE(result.has_value());
        REQUIRE(backend.m_submit_count == 0u);
        REQUIRE(backend.m_fence_count == 0u);
        REQUIRE(backend.m_free_buffer_count == 1u);
    }
}
