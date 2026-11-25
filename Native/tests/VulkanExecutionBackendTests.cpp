#include "BarriEww/Vulkan/VulkanExecutionBackend.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstdint>
#include <expected>
#include <string_view>
#include <unordered_map>
#include <vector>

using namespace BarriEww;
using namespace BarriEww::Rendering;

namespace {

class FakeCommandBackend final : public VulkanCommandBackend {
    [[nodiscard]] VkDevice logicalDevice() const noexcept override {
        return VK_NULL_HANDLE;
    }

public:
    struct BatchFailureGuard {
        bool m_fail_begin = false;
        bool m_fail_submit = false;
        bool m_fail_fence = false;
    };

    std::expected<VkCommandPool, std::string_view> createPool(
        std::uint32_t queueFamilyIndex, VkCommandPoolCreateFlags flags) override {
        (void) flags;
        m_queue_family_index = queueFamilyIndex;
        ++m_create_pool_count;
        return reinterpret_cast<VkCommandPool>(static_cast<std::uintptr_t>(1u));
    }

    std::expected<VkCommandBuffer, std::string_view> allocateBuffer(
        VkCommandPool pool, VkCommandBufferLevel level) override {
        (void) pool;
        (void) level;
        ++m_allocate_count;
        return reinterpret_cast<VkCommandBuffer>(
            static_cast<std::uintptr_t>(100u + m_allocate_count));
    }

    std::expected<void, std::string_view> beginBuffer(
        VkCommandBuffer buffer, VkCommandBufferUsageFlags usage) override {
        (void) buffer;
        (void) usage;
        if (m_guard.m_fail_begin) {
            return std::unexpected("fake begin failure");
        }
        ++m_begin_count;
        return {};
    }

    std::expected<void, std::string_view> endBuffer(VkCommandBuffer buffer) override {
        (void) buffer;
        ++m_end_count;
        return {};
    }

    std::expected<VkFence, std::string_view> createFence() override {
        if (m_guard.m_fail_fence) {
            return std::unexpected("fake fence failure");
        }
        ++m_fence_count;
        return reinterpret_cast<VkFence>(static_cast<std::uintptr_t>(200u + m_fence_count));
    }

    std::expected<void, std::string_view> submit(VkCommandBuffer buffer, VkQueue queue,
                                                 VkFence fence) override {
        (void) buffer;
        (void) queue;
        if (m_guard.m_fail_submit) {
            return std::unexpected("fake submit failure");
        }
        ++m_submit_count;
        m_last_submitted_fence = fence;
        return {};
    }

    std::expected<void, std::string_view> waitFence(
        VkFence fence, std::uint64_t timeoutNanoseconds) override {
        (void) fence;
        (void) timeoutNanoseconds;
        return {};
    }

    std::expected<bool, std::string_view> getFenceStatus(VkFence fence) override {
        const auto statusIterator = m_fence_status.find(fence);
        if (statusIterator == m_fence_status.end()) {
            return false;
        }
        return statusIterator->second;
    }

    void destroyFence(VkFence fence) noexcept override {
        ++m_destroy_fence_count;
        m_fence_status.erase(fence);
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
    std::uint32_t m_free_buffer_count = 0u;
    std::uint32_t m_destroy_fence_count = 0u;
    std::uint32_t m_destroy_pool_count = 0u;
    VkFence m_last_submitted_fence = VK_NULL_HANDLE;
    BatchFailureGuard m_guard;
    std::unordered_map<VkFence, bool> m_fence_status;
};

class FakeBatchRecorder final : public BatchCommandRecorder {
public:
    explicit FakeBatchRecorder(bool isFailing = false) : m_is_failing(isFailing) {
    }

    std::expected<void, std::string_view> recordBatch(
        std::uint64_t batchIdentifier, VkCommandBuffer commandBuffer) override {
        (void) commandBuffer;
        ++m_record_count;
        m_recorded_batches.push_back(batchIdentifier);
        if (m_is_failing) {
            return std::unexpected("fake record failure");
        }
        return std::expected<void, std::string_view>{};
    }

    std::uint32_t m_record_count = 0u;
    std::vector<std::uint64_t> m_recorded_batches;

private:
    bool m_is_failing;
};

} // namespace

TEST_CASE("Execution backend records one buffer per batch and submits them independently") {
    FakeCommandBackend commandBackend;
    VulkanExecutionBackend executionBackend(commandBackend, VK_NULL_HANDLE, 0u, 7u,
                                            {100u, 101u});
    auto fakeRecorder = std::make_unique<FakeBatchRecorder>();
    FakeBatchRecorder* recorderObserver = fakeRecorder.get();
    executionBackend.attachCommandRecorder(std::move(fakeRecorder));

    REQUIRE(executionBackend.record().has_value());
    REQUIRE(recorderObserver->m_recorded_batches == std::vector<std::uint64_t>{100u, 101u});
    REQUIRE(commandBackend.m_allocate_count == 2u);
    REQUIRE(commandBackend.m_begin_count == 2u);
    REQUIRE(commandBackend.m_end_count == 2u);
    REQUIRE(executionBackend.getRecordedBatchCount() == 2u);

    const auto firstToken = executionBackend.submit(100u, 1u);
    REQUIRE(firstToken.has_value());
    REQUIRE(firstToken->m_device_generation == 7u);
    REQUIRE(firstToken->m_submission_sequence == 1u);
    const auto secondToken = executionBackend.submit(101u, 2u);
    REQUIRE(secondToken.has_value());
    REQUIRE(commandBackend.m_submit_count == 2u);
    REQUIRE(executionBackend.getOutstandingFenceCount() == 2u);

    REQUIRE_FALSE(executionBackend.isComplete(firstToken.value()));
    const VkFence firstFence =
        reinterpret_cast<VkFence>(static_cast<std::uintptr_t>(201u));
    commandBackend.m_fence_status[firstFence] = true;
    REQUIRE(executionBackend.isComplete(firstToken.value()));
    REQUIRE_FALSE(executionBackend.isComplete(secondToken.value()));
}

TEST_CASE("Execution backend refuses to record without a command recorder") {
    FakeCommandBackend commandBackend;
    VulkanExecutionBackend executionBackend(commandBackend, VK_NULL_HANDLE, 0u, 7u, {100u});

    REQUIRE_FALSE(executionBackend.record().has_value());
    REQUIRE(commandBackend.m_allocate_count == 0u);
}

TEST_CASE("Execution backend releases buffers on recording failure") {
    FakeCommandBackend commandBackend;
    VulkanExecutionBackend executionBackend(commandBackend, VK_NULL_HANDLE, 0u, 7u,
                                            {100u, 101u});
    executionBackend.attachCommandRecorder(std::make_unique<FakeBatchRecorder>(true));

    REQUIRE_FALSE(executionBackend.record().has_value());
    REQUIRE(commandBackend.m_allocate_count == 1u);
    REQUIRE(commandBackend.m_free_buffer_count == 1u);
    REQUIRE(executionBackend.getRecordedBatchCount() == 0u);
}

TEST_CASE("Execution backend cleans up fences when submission fails or is unknown") {
    SECTION("unknown batch") {
        FakeCommandBackend commandBackend;
        VulkanExecutionBackend executionBackend(commandBackend, VK_NULL_HANDLE, 0u, 7u, {100u});
        executionBackend.attachCommandRecorder(std::make_unique<FakeBatchRecorder>());
        REQUIRE(executionBackend.record().has_value());
        REQUIRE_FALSE(executionBackend.submit(999u, 1u).has_value());
        REQUIRE(commandBackend.m_fence_count == 0u);
    }
    SECTION("submit fails") {
        FakeCommandBackend commandBackend;
        commandBackend.m_guard.m_fail_submit = true;
        VulkanExecutionBackend executionBackend(commandBackend, VK_NULL_HANDLE, 0u, 7u, {100u});
        executionBackend.attachCommandRecorder(std::make_unique<FakeBatchRecorder>());
        REQUIRE(executionBackend.record().has_value());
        REQUIRE_FALSE(executionBackend.submit(100u, 1u).has_value());
        REQUIRE(commandBackend.m_destroy_fence_count == 1u);
        REQUIRE(executionBackend.getOutstandingFenceCount() == 0u);
    }
    SECTION("fence creation fails") {
        FakeCommandBackend commandBackend;
        commandBackend.m_guard.m_fail_fence = true;
        VulkanExecutionBackend executionBackend(commandBackend, VK_NULL_HANDLE, 0u, 7u, {100u});
        executionBackend.attachCommandRecorder(std::make_unique<FakeBatchRecorder>());
        REQUIRE(executionBackend.record().has_value());
        REQUIRE_FALSE(executionBackend.submit(100u, 1u).has_value());
        REQUIRE(commandBackend.m_submit_count == 0u);
        REQUIRE(executionBackend.getOutstandingFenceCount() == 0u);
    }
}
