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

class FakeResourceDriver final : public ResourceDriver {
public:
    explicit FakeResourceDriver(std::uint32_t failAtCreationIndex = 0u)
        : m_fail_at_creation_index(failAtCreationIndex) {
    }

    std::expected<DriverBacking, std::string_view> createBuffer(
        const BufferAllocationRequest& request) override {
        (void) request;
        ++m_create_buffer_count;
        return allocate();
    }

    std::expected<DriverBacking, std::string_view> createImage(
        const ImageAllocationRequest& request) override {
        (void) request;
        ++m_create_image_count;
        return allocate();
    }

    void destroyBacking(std::uint64_t backingIdentifier) noexcept override {
        (void) backingIdentifier;
        ++m_destroy_count;
    }

    std::uint32_t m_create_buffer_count = 0u;
    std::uint32_t m_create_image_count = 0u;
    std::uint32_t m_destroy_count = 0u;

private:
    std::expected<DriverBacking, std::string_view> allocate() {
        const std::uint32_t creationIndex =
            m_create_buffer_count + m_create_image_count;
        if (m_fail_at_creation_index != 0u && creationIndex == m_fail_at_creation_index) {
            return std::unexpected("fake driver refused the allocation");
        }
        DriverBacking backing;
        backing.m_backing_identifier = m_next_backing_identifier++;
        backing.m_backing_generation = 1u;
        backing.m_capability_mask = 3u;
        return backing;
    }

    std::uint32_t m_fail_at_creation_index = 0u;
    std::uint64_t m_next_backing_identifier = 1u;
};

class NoopUploadExecutor final : public UploadExecutor {
public:
    std::expected<void, std::string_view> execute(
        const Rendering::Interoperability::UploadPlan& uploadPlan,
        std::span<const Rendering::Interoperability::FrameResourceEntry> entries,
        std::span<const std::byte> dataBytes,
        std::uint64_t timeoutNanoseconds) override {
        (void) uploadPlan;
        (void) entries;
        (void) dataBytes;
        (void) timeoutNanoseconds;
        return std::expected<void, std::string_view>{};
    }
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

std::span<const std::byte> asSpan(const std::vector<std::byte>& bytes) {
    return std::span<const std::byte>(bytes.data(), bytes.size());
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

RenderingResourceSections decodeResources() {
    const std::vector<std::byte> bytes = readFixture("FrameRealizationRequestVersionOne.bin");
    const auto view = RenderingRequestDecoder::decode(asSpan(bytes));
    REQUIRE(view.has_value());
    const auto resources = RenderingRequestDecoder::decodeResourceSections(view.value());
    REQUIRE(resources.has_value());
    return resources.value();
}

} // namespace

TEST_CASE("Resource manager allocates one backing per request and releases them") {
    FakeResourceDriver driver;
    VulkanResourceManager manager(driver);
    const RenderingResourceSections resources = decodeResources();

    const auto table = manager.realize(resources);

    REQUIRE(table.has_value());
    REQUIRE(table.value()->getEntries().size() == 2u);
    REQUIRE(driver.m_create_image_count == 1u);
    REQUIRE(driver.m_create_buffer_count == 1u);
    REQUIRE(table.value()->getEntries()[0].m_backing_identifier == 1u);
    REQUIRE(table.value()->getEntries()[1].m_backing_identifier == 2u);
    REQUIRE(table.value()->getEntries()[0].m_capability_mask == 3u);
    /* An entry keeps the neutral format it was realized under; a buffer keeps zero. */
    REQUIRE(table.value()->getEntries()[0].m_format
            == resources.m_image_descriptions[resources.m_requests[0].m_description_index]
                  .m_format);
    REQUIRE(table.value()->getEntries()[1].m_format == 0u);

    /* The fixture's buffer request is PERSISTENT, so it outlives the table and is destroyed with the
       manager instead. */
    manager.releaseTable(*table.value());
    REQUIRE(driver.m_destroy_count == 1u);
}

TEST_CASE("Resource manager keeps a persistent backing across tables") {
    FakeResourceDriver driver;
    VulkanResourceManager manager(driver);
    const RenderingResourceSections resources = decodeResources();

    const auto firstTable = manager.realize(resources);
    REQUIRE(firstTable.has_value());
    const auto secondTable = manager.realize(resources);
    REQUIRE(secondTable.has_value());

    /* The persistent buffer keeps its identity; the transient image is allocated again. */
    REQUIRE(firstTable.value()->getEntries()[1].m_backing_identifier
            == secondTable.value()->getEntries()[1].m_backing_identifier);
    REQUIRE(firstTable.value()->getEntries()[0].m_backing_identifier
            != secondTable.value()->getEntries()[0].m_backing_identifier);
    REQUIRE(driver.m_create_buffer_count == 1u);
    REQUIRE(driver.m_create_image_count == 2u);
}

TEST_CASE("Resource manager rolls back every backing when an allocation fails") {
    SECTION("first allocation fails") {
        FakeResourceDriver driver(1u);
        VulkanResourceManager manager(driver);
        const RenderingResourceSections resources = decodeResources();
        REQUIRE_FALSE(manager.realize(resources).has_value());
        REQUIRE(driver.m_destroy_count == 0u);
    }
    SECTION("second allocation fails") {
        FakeResourceDriver driver(2u);
        VulkanResourceManager manager(driver);
        const RenderingResourceSections resources = decodeResources();
        REQUIRE_FALSE(manager.realize(resources).has_value());
        REQUIRE(driver.m_destroy_count == 1u);
    }
}

TEST_CASE("Boundary realizes a frame table and releases it exactly once") {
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
    FakeResourceDriver driver;
    runtime.value()->attachResourceManager(std::make_unique<VulkanResourceManager>(driver));
    runtime.value()->attachUploadExecutor(std::make_unique<NoopUploadExecutor>());

    const std::vector<std::byte> realizeRequest =
        readFixture("FrameRealizationRequestVersionOne.bin");
    std::vector<std::byte> realizeResponse(4096u, std::byte{0});
    REQUIRE(RenderingRuntimeBoundary::realizeRenderingFrame(
                runtimeToken, realizeRequest.data(), realizeRequest.size(),
                realizeResponse.data(), realizeResponse.size())
            == RenderingProtocol::m_operation_status_success);
    const std::span<const std::byte> realizeResponseSpan(realizeResponse.data(),
                                                         realizeResponse.size());
    const std::uint64_t frameTableToken = readUint64(realizeResponseSpan, 40u);
    REQUIRE(frameTableToken != 0u);
    REQUIRE(readUint32(realizeResponseSpan, 96u) == 100u);
    REQUIRE(driver.m_create_image_count == 1u);
    REQUIRE(driver.m_create_buffer_count == 1u);

    std::array<std::byte, 512> releaseResponseBuffer{};
    REQUIRE(RenderingRuntimeBoundary::releaseRenderingFrameResources(
                runtimeToken, frameTableToken, releaseResponseBuffer.data(),
                releaseResponseBuffer.size())
            == RenderingProtocol::m_operation_status_success);
    /* The persistent buffer outlives its table; only the transient image is destroyed here. */
    REQUIRE(driver.m_destroy_count == 1u);

    std::array<std::byte, 512> secondReleaseBuffer{};
    REQUIRE(RenderingRuntimeBoundary::releaseRenderingFrameResources(
                runtimeToken, frameTableToken, secondReleaseBuffer.data(),
                secondReleaseBuffer.size())
            == RenderingProtocol::m_operation_status_stale_handle);

    std::array<std::byte, 512> destroyResponseBuffer{};
    REQUIRE(RenderingRuntimeBoundary::destroyRenderingRuntime(
                runtimeToken, destroyResponseBuffer.data(), destroyResponseBuffer.size())
            == RenderingProtocol::m_operation_status_success);
}

TEST_CASE("Boundary refuses realize without an attached resource driver") {
    const std::vector<std::byte> createRequest = readFixture("RuntimeCreateRequestVersionOne.bin");
    std::array<std::byte, 1024> createResponseBuffer{};
    REQUIRE(RenderingRuntimeBoundary::createRenderingRuntime(
                createRequest.data(), createRequest.size(), createResponseBuffer.data(),
                createResponseBuffer.size())
            == RenderingProtocol::m_operation_status_success);
    const std::uint64_t runtimeToken =
        readUint64(std::span<const std::byte>(createResponseBuffer.data(),
                                             createResponseBuffer.size()), 32u);

    const std::vector<std::byte> realizeRequest =
        readFixture("FrameRealizationRequestVersionOne.bin");
    std::vector<std::byte> realizeResponse(4096u, std::byte{0});
    REQUIRE(RenderingRuntimeBoundary::realizeRenderingFrame(
                runtimeToken, realizeRequest.data(), realizeRequest.size(),
                realizeResponse.data(), realizeResponse.size())
            == RenderingProtocol::m_operation_status_operation_failed);

    std::array<std::byte, 512> destroyResponseBuffer{};
    REQUIRE(RenderingRuntimeBoundary::destroyRenderingRuntime(
                runtimeToken, destroyResponseBuffer.data(), destroyResponseBuffer.size())
            == RenderingProtocol::m_operation_status_success);
}

TEST_CASE("Frame table retains material sections and their data bytes") {
    FakeResourceDriver driver;
    VulkanResourceManager manager(driver);
    const RenderingResourceSections resources = decodeResources();
    auto materials = std::make_shared<RenderingMaterialSections>();
    const std::vector<std::byte> materialDataBytes{std::byte{0x11}, std::byte{0x22}};

    const auto table = manager.realize(resources, materials, materialDataBytes);

    REQUIRE(table.has_value());
    REQUIRE(table.value()->getMaterials() == materials);
    REQUIRE(table.value()->getMaterialDataBytes()
            == std::vector<std::byte>{std::byte{0x11}, std::byte{0x22}});
    manager.releaseTable(*table.value());
}

TEST_CASE("Resource manager resolves a borrowed request to its imported backing") {
    FakeResourceDriver driver;
    VulkanResourceManager manager(driver);
    const RenderingResourceSections resources = decodeResources();

    VulkanResourceManager::ExternalBackingKey importKey;
    importKey.m_resource_kind = BarriEww::Rendering::Foundation::ResourceKind::IMAGE;
    importKey.m_format = 1u;
    importKey.m_width = 320u;
    importKey.m_height = 240u;
    ResourceDriver::DriverBacking importedBacking;
    importedBacking.m_backing_identifier = 500u;
    importedBacking.m_backing_generation = 2u;
    REQUIRE(manager.importExternalBacking(77u, importKey, importedBacking));
    /* The same token cannot be registered twice. */
    REQUIRE_FALSE(manager.importExternalBacking(77u, importKey, importedBacking));

    RenderingResourceSections borrowedResources = resources;
    borrowedResources.m_requests[0].m_ownership =
        BarriEww::Rendering::Resources::ResourceOwnership::BORROWED;
    borrowedResources.m_requests[0].m_external_registration_token = 77u;
    const auto table = manager.realize(borrowedResources);

    if (!table.has_value()) {
        UNSCOPED_INFO("realize error: " << table.error());
    }
    REQUIRE(table.has_value());
    REQUIRE(table.value()->getEntries()[0].m_backing_identifier == 500u);
    /* A borrowed entry carries its format too: the host image is sampled or drawn into later. */
    REQUIRE(table.value()->getEntries()[0].m_format == 1u);
    /* The colour is host-imported and the fixture's buffer is persistent, so releasing the table
       destroys neither backing. */
    manager.releaseTable(*table.value());
    REQUIRE(driver.m_destroy_count == 0u);
    REQUIRE(manager.releasePersistentBackings() == 1u);
    REQUIRE(driver.m_destroy_count == 1u);
}

TEST_CASE("Resource manager rejects borrowed requests it cannot resolve") {
    FakeResourceDriver driver;
    VulkanResourceManager manager(driver);
    RenderingResourceSections resources = decodeResources();
    resources.m_requests[0].m_ownership =
        BarriEww::Rendering::Resources::ResourceOwnership::BORROWED;
    resources.m_requests[0].m_external_registration_token = 1234u;
    const auto table = manager.realize(resources);
    REQUIRE_FALSE(table.has_value());
    REQUIRE(table.error() == "borrowed resource has no external registration");

    VulkanResourceManager::ExternalBackingKey wrongKey;
    wrongKey.m_resource_kind = BarriEww::Rendering::Foundation::ResourceKind::IMAGE;
    wrongKey.m_format = 7u;
    wrongKey.m_width = 8u;
    wrongKey.m_height = 8u;
    ResourceDriver::DriverBacking importedBacking;
    importedBacking.m_backing_identifier = 501u;
    REQUIRE(manager.importExternalBacking(1234u, wrongKey, importedBacking));
    const auto mismatched = manager.realize(resources);
    REQUIRE_FALSE(mismatched.has_value());
    REQUIRE(mismatched.error() == "imported resource description differs from its registration");
}
