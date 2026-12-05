#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRuntime.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRuntimeBoundary.hpp"
#include "BarriEww/Rendering/Interoperability/VulkanResourceManager.hpp"
#include "BarriEww/Vulkan/UploadExecutor.hpp"

#include <catch2/catch_test_macros.hpp>

#include <array>
#include <cstddef>
#include <cstdint>
#include <fstream>
#include <memory>
#include <span>
#include <string>
#include <vector>

using namespace BarriEww;
using namespace BarriEww::Rendering;
using namespace BarriEww::Rendering::Interoperability;

namespace {

class CountingDriver final : public ResourceDriver {
public:
    std::expected<DriverBacking, std::string_view> createBuffer(
        const BufferAllocationRequest& request) override {
        (void) request;
        ++m_create_count;
        return makeBacking();
    }

    std::expected<DriverBacking, std::string_view> createImage(
        const ImageAllocationRequest& request) override {
        (void) request;
        ++m_create_count;
        return makeBacking();
    }

    void destroyBacking(std::uint64_t backingIdentifier) noexcept override {
        (void) backingIdentifier;
        ++m_destroy_count;
    }

    std::uint32_t m_create_count = 0u;
    std::uint32_t m_destroy_count = 0u;

private:
    DriverBacking makeBacking() {
        DriverBacking backing;
        backing.m_backing_identifier = m_next_backing_identifier++;
        backing.m_backing_generation = 1u;
        return backing;
    }

    std::uint64_t m_next_backing_identifier = 1u;
};

class FakeUploadExecutor final : public UploadExecutor {
public:
    explicit FakeUploadExecutor(bool isFailing = false) : m_is_failing(isFailing) {
    }

    std::expected<void, std::string_view> execute(
        const UploadPlan& uploadPlan,
        std::span<const FrameResourceEntry> entries, std::span<const std::byte> dataBytes,
        std::uint64_t timeoutNanoseconds) override {
        ++m_execute_count;
        m_operation_count = uploadPlan.m_operations.size();
        m_entry_count = entries.size();
        m_data_byte_count = dataBytes.size();
        m_timeout_nanoseconds = timeoutNanoseconds;
        if (m_is_failing) {
            return std::unexpected("fake upload failure");
        }
        return std::expected<void, std::string_view>{};
    }

    std::uint32_t m_execute_count = 0u;
    std::size_t m_operation_count = 0u;
    std::size_t m_entry_count = 0u;
    std::size_t m_data_byte_count = 0u;
    std::uint64_t m_timeout_nanoseconds = 0u;

private:
    bool m_is_failing;
};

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

std::uint64_t createRuntimeWithDriver(CountingDriver& driver) {
    const std::vector<std::byte> createRequest = readFixture("RuntimeCreateRequestVersionOne.bin");
    std::array<std::byte, 1024> createResponseBuffer{};
    REQUIRE(RenderingRuntimeBoundary::createRenderingRuntime(
                createRequest.data(), createRequest.size(), createResponseBuffer.data(),
                createResponseBuffer.size())
            == RenderingProtocol::m_operation_status_success);
    const std::uint64_t runtimeToken =
        readUint64(std::span<const std::byte>(createResponseBuffer.data(),
                                             createResponseBuffer.size()), 32u);
    REQUIRE(runtimeToken != 0u);
    const auto runtime = RenderingRuntime::getRuntimeRegistry().acquire(
        runtimeToken, RenderingRuntime::m_library_owner_token);
    REQUIRE(runtime.has_value());
    runtime.value()->attachResourceManager(std::make_unique<VulkanResourceManager>(driver));
    return runtimeToken;
}

std::uint32_t realize(std::uint64_t runtimeToken, std::vector<std::byte>& responseBuffer) {
    const std::vector<std::byte> realizeRequest =
        readFixture("FrameRealizationRequestVersionOne.bin");
    return RenderingRuntimeBoundary::realizeRenderingFrame(
        runtimeToken, realizeRequest.data(), realizeRequest.size(), responseBuffer.data(),
        responseBuffer.size());
}

void destroyRuntime(std::uint64_t runtimeToken) {
    std::array<std::byte, 512> destroyResponseBuffer{};
    RenderingRuntimeBoundary::destroyRenderingRuntime(
        runtimeToken, destroyResponseBuffer.data(), destroyResponseBuffer.size());
}

/* Owner order: the frame table goes before the runtime that realized it. A table left registered
   would run its release callback, and with it the runtime's resource manager, after both died. */
void releaseFrameTable(std::uint64_t runtimeToken, std::span<const std::byte> realizeResponse) {
    std::array<std::byte, 512> releaseResponseBuffer{};
    REQUIRE(RenderingRuntimeBoundary::releaseRenderingFrameResources(
                runtimeToken, readUint64(realizeResponse, 40u), releaseResponseBuffer.data(),
                releaseResponseBuffer.size())
            == RenderingProtocol::m_operation_status_success);
}

} // namespace

TEST_CASE("Realize runs the attached upload executor before reporting success") {
    CountingDriver driver;
    const std::uint64_t runtimeToken = createRuntimeWithDriver(driver);
    const auto runtime = RenderingRuntime::getRuntimeRegistry().acquire(
        runtimeToken, RenderingRuntime::m_library_owner_token);
    REQUIRE(runtime.has_value());
    runtime.value()->attachUploadExecutor(std::make_unique<FakeUploadExecutor>());

    std::vector<std::byte> realizeResponse(4096u, std::byte{0});
    REQUIRE(realize(runtimeToken, realizeResponse)
            == RenderingProtocol::m_operation_status_success);
    const std::span<const std::byte> response(realizeResponse.data(), realizeResponse.size());
    REQUIRE(readUint64(response, 40u) != 0u);
    REQUIRE(driver.m_create_count == 2u);
    REQUIRE(driver.m_destroy_count == 0u);

    releaseFrameTable(runtimeToken, response);
    /* The fixture's buffer request is PERSISTENT: the table releases only the transient image. */
    REQUIRE(driver.m_destroy_count == 1u);
    destroyRuntime(runtimeToken);
}

TEST_CASE("Realize releases the frame table when the upload executor fails") {
    CountingDriver driver;
    const std::uint64_t runtimeToken = createRuntimeWithDriver(driver);
    const auto runtime = RenderingRuntime::getRuntimeRegistry().acquire(
        runtimeToken, RenderingRuntime::m_library_owner_token);
    REQUIRE(runtime.has_value());
    runtime.value()->attachUploadExecutor(
        std::make_unique<FakeUploadExecutor>(/*isFailing=*/true));

    std::vector<std::byte> realizeResponse(4096u, std::byte{0});
    REQUIRE(realize(runtimeToken, realizeResponse)
            == RenderingProtocol::m_operation_status_operation_failed);
    /* The fixture's buffer request is PERSISTENT: only the transient image is destroyed here. */
    REQUIRE(driver.m_destroy_count == 1u);

    destroyRuntime(runtimeToken);
}

TEST_CASE("Realize refuses uploads when no upload executor is attached") {
    CountingDriver driver;
    const std::uint64_t runtimeToken = createRuntimeWithDriver(driver);

    std::vector<std::byte> realizeResponse(4096u, std::byte{0});
    REQUIRE(realize(runtimeToken, realizeResponse)
            == RenderingProtocol::m_operation_status_operation_failed);
    /* The fixture's buffer request is PERSISTENT: only the transient image is destroyed here. */
    REQUIRE(driver.m_destroy_count == 1u);

    destroyRuntime(runtimeToken);
}

TEST_CASE("Upload executor receives the plan, entries and payload") {
    CountingDriver driver;
    const std::uint64_t runtimeToken = createRuntimeWithDriver(driver);
    const auto runtime = RenderingRuntime::getRuntimeRegistry().acquire(
        runtimeToken, RenderingRuntime::m_library_owner_token);
    REQUIRE(runtime.has_value());
    auto fakeExecutor = std::make_unique<FakeUploadExecutor>();
    FakeUploadExecutor* executorObserver = fakeExecutor.get();
    runtime.value()->attachUploadExecutor(std::move(fakeExecutor));

    std::vector<std::byte> realizeResponse(4096u, std::byte{0});
    REQUIRE(realize(runtimeToken, realizeResponse)
            == RenderingProtocol::m_operation_status_success);

    REQUIRE(executorObserver->m_execute_count == 1u);
    REQUIRE(executorObserver->m_operation_count == 1u);
    REQUIRE(executorObserver->m_entry_count == 2u);
    REQUIRE(executorObserver->m_data_byte_count == 88u);
    REQUIRE(executorObserver->m_timeout_nanoseconds != 0u);

    releaseFrameTable(runtimeToken, std::span<const std::byte>(realizeResponse.data(),
                                                              realizeResponse.size()));
    destroyRuntime(runtimeToken);
}
