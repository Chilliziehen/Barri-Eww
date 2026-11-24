#include "BarriEww/Rendering/Interoperability/RenderingProtocol.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRuntimeBoundary.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRuntime.hpp"
#include "BarriEww/Rendering/Interoperability/RuntimeState.hpp"

#include <catch2/catch_test_macros.hpp>

#include <array>
#include <cstddef>
#include <cstdint>
#include <fstream>
#include <span>
#include <string>
#include <thread>
#include <vector>

using namespace BarriEww;
using namespace BarriEww::Rendering;
using namespace BarriEww::Rendering::Interoperability;

namespace {

std::vector<std::byte> readFixture(const char* fileName) {
    const std::string absoluteFilePath =
        std::string(BARRIEWW_TEST_DATA_DIRECTORY) + "/RenderingProtocol/" + fileName;
    std::ifstream fileStream(absoluteFilePath, std::ios::binary | std::ios::ate);
    REQUIRE(fileStream.is_open());
    const std::streamsize fileByteCount = fileStream.tellg();
    fileStream.seekg(0);
    std::vector<std::byte> fileBytes(static_cast<std::size_t>(fileByteCount));
    fileStream.read(reinterpret_cast<char*>(fileBytes.data()), fileByteCount);
    return fileBytes;
}

std::uint32_t readUint32(std::span<const std::byte> bytes, std::size_t offset) {
    std::uint32_t value = 0u;
    for (std::size_t byteIndex = 0u; byteIndex < 4u; ++byteIndex) {
        value |= std::to_integer<std::uint32_t>(bytes[offset + byteIndex]) << (8u * byteIndex);
    }
    return value;
}

std::uint64_t readUint64(std::span<const std::byte> bytes, std::size_t offset) {
    std::uint64_t value = 0u;
    for (std::size_t byteIndex = 0u; byteIndex < 8u; ++byteIndex) {
        value |= std::to_integer<std::uint64_t>(bytes[offset + byteIndex]) << (8u * byteIndex);
    }
    return value;
}

std::span<const std::byte> asSpan(const std::vector<std::byte>& bytes) {
    return std::span<const std::byte>(bytes.data(), bytes.size());
}

RuntimeCreate makeTestRuntimeCreate() {
    RuntimeCreate create;
    create.m_instance_handle = 1u;
    create.m_physical_device_handle = 2u;
    create.m_logical_device_handle = 3u;
    create.m_graphics_queue_handle = 4u;
    create.m_device_generation = 7u;
    create.m_host_owner_generation = 8u;
    create.m_worker_count = 1u;
    create.m_queue_capacity = 4u;
    create.m_maximum_frames_in_flight = 2u;
    create.m_enabled_api_version = 14u;
    create.m_maximum_tasks_per_execution = 8u;
    create.m_maximum_input_bytes = 65536u;
    create.m_maximum_resource_count = 16u;
    create.m_shutdown_timeout_nanoseconds = 1000000u;
    return create;
}

RuntimeLimits makeTestRuntimeLimits() {
    RuntimeLimits limits;
    limits.m_foundation_limits = {4u, 16u, 32u, 2u, 8u, 65536u, 65536u, 2u, 1u, 2u, 1u, 65536u};
    limits.m_maximum_receipt_count = 8u;
    limits.m_maximum_descriptor_count = 32u;
    limits.m_maximum_barrier_count = 16u;
    return limits;
}

} // namespace

namespace {

struct AttachmentProbe {
    std::uint64_t m_call_count = 0u;
    std::uint64_t m_seen_runtime_token = 0u;
    bool m_accept = true;
};

bool probeAttachment(RenderingRuntime& runtime, void* context) {
    auto* probe = static_cast<AttachmentProbe*>(context);
    if (probe == nullptr) {
        return false;
    }
    ++probe->m_call_count;
    probe->m_seen_runtime_token = runtime.getRuntimeToken();
    return probe->m_accept;
}

struct BackendAttachmentGuard {
    BackendAttachmentGuard(RuntimeBackendAttachment attachment, void* context) {
        RenderingRuntime::installBackendAttachment(attachment, context);
    }

    ~BackendAttachmentGuard() {
        RenderingRuntime::installBackendAttachment(nullptr, nullptr);
    }
};

std::uint64_t createRuntimeThroughBoundary() {
    const std::vector<std::byte> createRequest = readFixture("RuntimeCreateRequestVersionOne.bin");
    std::array<std::byte, 1024> responseBuffer{};
    REQUIRE(RenderingRuntimeBoundary::createRenderingRuntime(
                createRequest.data(), createRequest.size(), responseBuffer.data(),
                responseBuffer.size())
            == RenderingProtocol::m_operation_status_success);
    return readUint64(std::span<const std::byte>(responseBuffer.data(), responseBuffer.size()), 32u);
}

void destroyRuntimeThroughBoundary(std::uint64_t runtimeToken) {
    std::array<std::byte, 512> responseBuffer{};
    REQUIRE(RenderingRuntimeBoundary::destroyRenderingRuntime(
                runtimeToken, responseBuffer.data(), responseBuffer.size())
            == RenderingProtocol::m_operation_status_success);
}

} // namespace

TEST_CASE("Runtime creation runs the installed backend attachment") {
    RenderingRuntime::getRuntimeRegistry().collectUnreferenced();
    const std::size_t baselineCount = RenderingRuntime::getLiveRuntimeCount();
    AttachmentProbe probe;
    BackendAttachmentGuard attachmentGuard(probeAttachment, &probe);

    const std::uint64_t runtimeToken = createRuntimeThroughBoundary();
    REQUIRE(probe.m_call_count == 1u);
    REQUIRE(probe.m_seen_runtime_token == runtimeToken);
    REQUIRE(RenderingRuntime::getRuntimeRegistry()
                .acquire(runtimeToken, RenderingRuntime::m_library_owner_token)
                .has_value());

    destroyRuntimeThroughBoundary(runtimeToken);
    RenderingRuntime::getRuntimeRegistry().collectUnreferenced();
    REQUIRE(RenderingRuntime::getLiveRuntimeCount() == baselineCount);
}

TEST_CASE("Rejected backend attachment publishes no runtime") {
    RenderingRuntime::getRuntimeRegistry().collectUnreferenced();
    const std::size_t baselineCount = RenderingRuntime::getLiveRuntimeCount();
    AttachmentProbe probe;
    probe.m_accept = false;
    BackendAttachmentGuard attachmentGuard(probeAttachment, &probe);

    const std::vector<std::byte> createRequest = readFixture("RuntimeCreateRequestVersionOne.bin");
    std::array<std::byte, 1024> responseBuffer{};
    REQUIRE(RenderingRuntimeBoundary::createRenderingRuntime(
                createRequest.data(), createRequest.size(), responseBuffer.data(),
                responseBuffer.size())
            == RenderingProtocol::m_operation_status_operation_failed);
    REQUIRE(probe.m_call_count == 1u);
    REQUIRE(probe.m_seen_runtime_token != 0u);
    REQUIRE(readUint32(std::span<const std::byte>(responseBuffer.data(), responseBuffer.size()),
                       12u)
            == RenderingProtocol::m_operation_status_operation_failed);

    RenderingRuntime::getRuntimeRegistry().collectUnreferenced();
    REQUIRE_FALSE(RenderingRuntime::getRuntimeRegistry()
                      .acquire(probe.m_seen_runtime_token,
                               RenderingRuntime::m_library_owner_token)
                      .has_value());
    REQUIRE(RenderingRuntime::getLiveRuntimeCount() == baselineCount);
}

TEST_CASE("Runtime creation without a backend attachment stays device-free") {
    RenderingRuntime::getRuntimeRegistry().collectUnreferenced();
    const std::size_t baselineCount = RenderingRuntime::getLiveRuntimeCount();
    REQUIRE(RenderingRuntime::getBackendAttachment() == nullptr);
    REQUIRE(RenderingRuntime::getBackendAttachmentContext() == nullptr);

    const std::uint64_t runtimeToken = createRuntimeThroughBoundary();
    auto acquired = RenderingRuntime::getRuntimeRegistry().acquire(
        runtimeToken, RenderingRuntime::m_library_owner_token);
    REQUIRE(acquired.has_value());
    REQUIRE(acquired.value()->getResourceManager() == nullptr);
    REQUIRE(acquired.value()->getUploadExecutor() == nullptr);
    REQUIRE(acquired.value()->getExecutionBackendFactory() == nullptr);
    acquired.value().reset();

    destroyRuntimeThroughBoundary(runtimeToken);
    RenderingRuntime::getRuntimeRegistry().collectUnreferenced();
    REQUIRE(RenderingRuntime::getLiveRuntimeCount() == baselineCount);
}

TEST_CASE("Runtime creation rolls back when the registry is exhausted") {
    const std::size_t baselineCount = RenderingRuntime::getLiveRuntimeCount();
    std::vector<std::shared_ptr<RenderingRuntime>> createdRuntimes;
    const RuntimeCreate create = makeTestRuntimeCreate();
    const RuntimeLimits limits = makeTestRuntimeLimits();

    for (std::uint32_t attemptIndex = 0u;
         attemptIndex < RenderingRuntime::m_registry_capacity + 2u; ++attemptIndex) {
        auto runtime = RenderingRuntime::create(create, limits);
        if (!runtime.has_value()) {
            break;
        }
        createdRuntimes.push_back(runtime.value());
    }
    REQUIRE(createdRuntimes.size()
            == RenderingRuntime::m_registry_capacity - baselineCount);
    REQUIRE(RenderingRuntime::getLiveRuntimeCount() == RenderingRuntime::m_registry_capacity);

    auto rejected = RenderingRuntime::create(create, limits);
    REQUIRE_FALSE(rejected.has_value());
    REQUIRE(RenderingRuntime::getLiveRuntimeCount() == RenderingRuntime::m_registry_capacity);

    for (const std::shared_ptr<RenderingRuntime>& runtime : createdRuntimes) {
        REQUIRE(runtime->close());
    }
    createdRuntimes.clear();
    RenderingRuntime::getRuntimeRegistry().collectUnreferenced();
    REQUIRE(RenderingRuntime::getLiveRuntimeCount() == baselineCount);
}

TEST_CASE("Runtime boundary creates, drains and destroys one runtime token") {
    const std::vector<std::byte> createRequest = readFixture("RuntimeCreateRequestVersionOne.bin");
    std::array<std::byte, 1024> responseBuffer{};

    const std::uint32_t createStatus = RenderingRuntimeBoundary::createRenderingRuntime(
        createRequest.data(), createRequest.size(), responseBuffer.data(), responseBuffer.size());
    REQUIRE(createStatus == RenderingProtocol::m_operation_status_success);

    const std::span<const std::byte> createResponse(responseBuffer.data(),
                                                    responseBuffer.size());
    REQUIRE(readUint32(createResponse, 0u) == RenderingProtocol::m_response_magic);
    REQUIRE(readUint32(createResponse, 12u) == RenderingProtocol::m_operation_status_success);
    const std::uint64_t runtimeToken = readUint64(createResponse, 32u);
    REQUIRE(runtimeToken != 0u);
    REQUIRE(readUint64(createResponse, 40u) == runtimeToken);
    REQUIRE(readUint32(createResponse, 72u) >= 2u);

    const std::vector<std::byte> realizeRequest =
        readFixture("FrameRealizationRequestVersionOne.bin");
    std::array<std::byte, 1024> realizeResponseBuffer{};
    const std::uint32_t realizeStatus = RenderingRuntimeBoundary::realizeRenderingFrame(
        runtimeToken, realizeRequest.data(), realizeRequest.size(), realizeResponseBuffer.data(),
        realizeResponseBuffer.size());
    REQUIRE(realizeStatus == RenderingProtocol::m_operation_status_operation_failed);
    REQUIRE(readUint32(std::span<const std::byte>(realizeResponseBuffer.data(),
                                                  realizeResponseBuffer.size()), 12u)
            == RenderingProtocol::m_operation_status_operation_failed);

    const std::vector<std::byte> enqueueRequest =
        readFixture("FrameEnqueueRequestVersionOne.bin");
    std::array<std::byte, 1024> enqueueResponseBuffer{};
    REQUIRE(RenderingRuntimeBoundary::enqueueRenderingFrame(
                runtimeToken, enqueueRequest.data(), enqueueRequest.size(),
                enqueueResponseBuffer.data(), enqueueResponseBuffer.size())
            == RenderingProtocol::m_operation_status_operation_failed);

    std::array<std::byte, 512> drainResponseBuffer{};
    REQUIRE(RenderingRuntimeBoundary::drainRenderingRuntime(
                runtimeToken, 1000000u, drainResponseBuffer.data(), drainResponseBuffer.size())
            == RenderingProtocol::m_operation_status_success);
    const std::span<const std::byte> drainResponse(drainResponseBuffer.data(),
                                                   drainResponseBuffer.size());
    REQUIRE(readUint32(drainResponse, 76u) == static_cast<std::uint32_t>(RuntimeState::DRAINING));
    REQUIRE(readUint64(drainResponse, 88u) == 1u);

    std::array<std::byte, 512> destroyResponseBuffer{};
    REQUIRE(RenderingRuntimeBoundary::destroyRenderingRuntime(
                runtimeToken, destroyResponseBuffer.data(), destroyResponseBuffer.size())
            == RenderingProtocol::m_operation_status_success);
    REQUIRE(readUint32(std::span<const std::byte>(destroyResponseBuffer.data(),
                                                  destroyResponseBuffer.size()), 76u)
            == static_cast<std::uint32_t>(RuntimeState::CLOSED));

    std::array<std::byte, 512> secondDestroyBuffer{};
    REQUIRE(RenderingRuntimeBoundary::destroyRenderingRuntime(
                runtimeToken, secondDestroyBuffer.data(), secondDestroyBuffer.size())
            == RenderingProtocol::m_operation_status_stale_handle);
}

TEST_CASE("Runtime boundary rejects malformed requests and foreign tokens") {
    const std::vector<std::byte> createRequest = readFixture("RuntimeCreateRequestVersionOne.bin");
    std::array<std::byte, 1024> responseBuffer{};

    REQUIRE(RenderingRuntimeBoundary::createRenderingRuntime(
                createRequest.data(), 64u, responseBuffer.data(), responseBuffer.size())
            == RenderingProtocol::m_operation_status_invalid_argument);

    std::array<std::byte, 96> shortResponseBuffer{};
    REQUIRE(RenderingRuntimeBoundary::createRenderingRuntime(
                createRequest.data(), createRequest.size(), shortResponseBuffer.data(),
                shortResponseBuffer.size())
            == RenderingProtocol::m_operation_status_buffer_too_small);

    REQUIRE(RenderingRuntimeBoundary::createRenderingRuntime(
                createRequest.data(), createRequest.size(), responseBuffer.data(),
                responseBuffer.size())
            == RenderingProtocol::m_operation_status_success);
    const std::uint64_t runtimeToken =
        readUint64(std::span<const std::byte>(responseBuffer.data(), responseBuffer.size()), 32u);

    std::array<std::byte, 512> staleResponseBuffer{};
    REQUIRE(RenderingRuntimeBoundary::realizeRenderingFrame(
                runtimeToken ^ (1ull << 32u), createRequest.data(), createRequest.size(),
                staleResponseBuffer.data(), staleResponseBuffer.size())
            == RenderingProtocol::m_operation_status_stale_handle);
    REQUIRE(RenderingRuntimeBoundary::drainRenderingRuntime(
                0u, 1000000u, staleResponseBuffer.data(), staleResponseBuffer.size())
            == RenderingProtocol::m_operation_status_stale_handle);

    std::uint32_t otherThreadStatus = RenderingProtocol::m_operation_status_success;
    std::thread workerThread([&otherThreadStatus, runtimeToken, &staleResponseBuffer]() {
        otherThreadStatus = RenderingRuntimeBoundary::drainRenderingRuntime(
            runtimeToken, 1000000u, staleResponseBuffer.data(), staleResponseBuffer.size());
    });
    workerThread.join();
    REQUIRE(otherThreadStatus == RenderingProtocol::m_operation_status_invalid_argument);

    std::array<std::byte, 256> destroyResponseBuffer{};
    REQUIRE(RenderingRuntimeBoundary::destroyRenderingRuntime(
                runtimeToken, destroyResponseBuffer.data(), destroyResponseBuffer.size())
            == RenderingProtocol::m_operation_status_success);
}
