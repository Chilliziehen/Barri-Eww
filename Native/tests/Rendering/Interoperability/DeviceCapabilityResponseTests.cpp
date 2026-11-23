#include "BarriEww/Rendering/Interoperability/DeviceCapabilityProvider.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingProtocol.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRuntime.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRuntimeBoundary.hpp"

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

class FakeCapabilityProvider final : public DeviceCapabilityProvider {
public:
    explicit FakeCapabilityProvider(bool isFailing = false) : m_is_failing(isFailing) {
    }

    std::expected<DeviceCapabilityFacts, std::string_view> query(
        const RuntimeCreate& create) override {
        ++m_query_count;
        if (m_is_failing) {
            return std::unexpected("fake capability query failure");
        }
        DeviceCapabilityFacts facts;
        facts.m_device.m_device_generation = create.m_device_generation;
        facts.m_device.m_graphics_queue_identifier = 1u;
        facts.m_device.m_maximum_image_dimension = 16384u;
        facts.m_device.m_graphics_queue_operation_bits = 7u;
        facts.m_device.m_maximum_color_attachment_count = 8u;
        facts.m_device.m_maximum_storage_buffer_range = 1ull << 30u;
        facts.m_device.m_uniform_buffer_offset_alignment = 256u;
        facts.m_device.m_storage_buffer_offset_alignment = 16u;
        facts.m_device.m_enabled_feature_mask = 3u;
        facts.m_device.m_first_format = 0u;
        facts.m_device.m_format_count = 2u;
        FormatCapabilitiesDescription colorFormat;
        colorFormat.m_format_code = 1u;
        colorFormat.m_supported_sample_count_bits = 1u | 2u | 4u;
        colorFormat.m_supported_usage_bits = 1u | 2u;
        colorFormat.m_is_filterable = true;
        facts.m_formats.push_back(colorFormat);
        FormatCapabilitiesDescription depthFormat;
        depthFormat.m_format_code = 5u;
        depthFormat.m_supported_sample_count_bits = 1u;
        depthFormat.m_supported_usage_bits = 4u;
        depthFormat.m_is_comparison_sampled = true;
        facts.m_formats.push_back(depthFormat);
        return facts;
    }

    std::uint32_t m_query_count = 0u;

private:
    bool m_is_failing;
};

class CapabilityProviderGuard {
public:
    explicit CapabilityProviderGuard(std::unique_ptr<DeviceCapabilityProvider> provider) {
        RenderingRuntime::installCapabilityProvider(std::move(provider));
    }

    ~CapabilityProviderGuard() {
        RenderingRuntime::installCapabilityProvider(nullptr);
    }

    CapabilityProviderGuard(const CapabilityProviderGuard&) = delete;
    CapabilityProviderGuard& operator=(const CapabilityProviderGuard&) = delete;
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

std::size_t findSectionPayloadOffset(std::span<const std::byte> response,
                                     std::uint32_t sectionType) {
    const std::uint32_t sectionCount = readUint32(response, 72u);
    for (std::uint32_t sectionIndex = 0u; sectionIndex < sectionCount; ++sectionIndex) {
        const std::size_t entryOffset = 96u + std::size_t{sectionIndex} * 32u;
        if (readUint32(response, entryOffset) == sectionType) {
            return static_cast<std::size_t>(readUint64(response, entryOffset + 8u));
        }
    }
    return 0u;
}

} // namespace

TEST_CASE("Create response carries verified device and format capabilities") {
    CapabilityProviderGuard providerGuard(std::make_unique<FakeCapabilityProvider>());
    const std::vector<std::byte> createRequest = readFixture("RuntimeCreateRequestVersionOne.bin");
    std::array<std::byte, 4096> responseBuffer{};

    const std::uint32_t createStatus = RenderingRuntimeBoundary::createRenderingRuntime(
        createRequest.data(), createRequest.size(), responseBuffer.data(), responseBuffer.size());
    REQUIRE(createStatus == RenderingProtocol::m_operation_status_success);

    const std::span<const std::byte> response(responseBuffer.data(), responseBuffer.size());
    const std::uint64_t runtimeToken = readUint64(response, 32u);
    REQUIRE(runtimeToken != 0u);
    const std::size_t capabilitiesOffset =
        findSectionPayloadOffset(response, RenderingProtocol::m_section_device_capabilities);
    REQUIRE(capabilitiesOffset != 0u);
    REQUIRE(readUint64(response, capabilitiesOffset) == 7u);
    REQUIRE(readUint32(response, capabilitiesOffset + 12u) == 16384u);
    REQUIRE(readUint64(response, capabilitiesOffset + 16u) == 7u);
    REQUIRE(readUint64(response, capabilitiesOffset + 56u) == 3u);
    REQUIRE(readUint32(response, capabilitiesOffset + 68u) == 2u);

    const std::size_t formatsOffset =
        findSectionPayloadOffset(response, RenderingProtocol::m_section_format_capabilities);
    REQUIRE(formatsOffset != 0u);
    REQUIRE(readUint32(response, formatsOffset) == 1u);
    REQUIRE(readUint32(response, formatsOffset + 4u) == (1u | 2u | 4u));
    REQUIRE(readUint32(response, formatsOffset + 16u) == 1u);
    REQUIRE(readUint32(response, formatsOffset + 32u) == 5u);

    const auto runtime = RenderingRuntime::getRuntimeRegistry().acquire(
        runtimeToken, RenderingRuntime::m_library_owner_token);
    REQUIRE(runtime.has_value());
    REQUIRE(runtime.value()->hasDeviceCapabilities());
    REQUIRE(runtime.value()->getDeviceCapabilities().m_formats.size() == 2u);

    std::array<std::byte, 512> destroyResponseBuffer{};
    REQUIRE(RenderingRuntimeBoundary::destroyRenderingRuntime(
                runtimeToken, destroyResponseBuffer.data(), destroyResponseBuffer.size())
            == RenderingProtocol::m_operation_status_success);
}

TEST_CASE("Create is refused when the capability provider cannot verify the device") {
    CapabilityProviderGuard providerGuard(
        std::make_unique<FakeCapabilityProvider>(/*isFailing=*/true));
    const std::vector<std::byte> createRequest = readFixture("RuntimeCreateRequestVersionOne.bin");
    std::array<std::byte, 4096> responseBuffer{};
    const std::size_t liveRuntimeCountBefore = RenderingRuntime::getLiveRuntimeCount();

    const std::uint32_t createStatus = RenderingRuntimeBoundary::createRenderingRuntime(
        createRequest.data(), createRequest.size(), responseBuffer.data(), responseBuffer.size());

    REQUIRE(createStatus == RenderingProtocol::m_operation_status_operation_failed);
    REQUIRE(RenderingRuntime::getLiveRuntimeCount() == liveRuntimeCountBefore);
    const std::span<const std::byte> response(responseBuffer.data(), responseBuffer.size());
    REQUIRE(readUint64(response, 32u) == 0u);
}

TEST_CASE("Create without a provider still succeeds and reports no capabilities") {
    CapabilityProviderGuard providerGuard(nullptr);
    const std::vector<std::byte> createRequest = readFixture("RuntimeCreateRequestVersionOne.bin");
    std::array<std::byte, 4096> responseBuffer{};

    REQUIRE(RenderingRuntimeBoundary::createRenderingRuntime(
                createRequest.data(), createRequest.size(), responseBuffer.data(),
                responseBuffer.size())
            == RenderingProtocol::m_operation_status_success);
    const std::span<const std::byte> response(responseBuffer.data(), responseBuffer.size());
    REQUIRE(findSectionPayloadOffset(response,
                RenderingProtocol::m_section_device_capabilities) == 0u);
    const std::uint64_t runtimeToken = readUint64(response, 32u);
    REQUIRE(runtimeToken != 0u);

    std::array<std::byte, 512> destroyResponseBuffer{};
    REQUIRE(RenderingRuntimeBoundary::destroyRenderingRuntime(
                runtimeToken, destroyResponseBuffer.data(), destroyResponseBuffer.size())
            == RenderingProtocol::m_operation_status_success);
}
