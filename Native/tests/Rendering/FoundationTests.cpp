#include "BarriEww/Rendering/Foundation/AccessMode.hpp"
#include "BarriEww/Rendering/Foundation/CheckedArithmetic.hpp"
#include "BarriEww/Rendering/Foundation/CompletionToken.hpp"
#include "BarriEww/Rendering/Foundation/DeviceCapabilities.hpp"
#include "BarriEww/Rendering/Foundation/ExecutionIdentity.hpp"
#include "BarriEww/Rendering/Foundation/ExecutionIdentityHash.hpp"
#include "BarriEww/Rendering/Foundation/RenderingErrorCode.hpp"
#include "BarriEww/Rendering/Foundation/RenderingFailure.hpp"
#include "BarriEww/Rendering/Foundation/RenderingLimits.hpp"
#include "BarriEww/Rendering/Foundation/ResourceHandle.hpp"
#include "BarriEww/Rendering/Foundation/ResourceHandleHash.hpp"
#include "BarriEww/Rendering/Foundation/ResourceKind.hpp"

#include <catch2/catch_test_macros.hpp>

#include <unordered_map>

using namespace BarriEww::Rendering::Foundation;

TEST_CASE("Foundation resource kinds use explicit protocol codes") {
    REQUIRE(resourceKindProtocolCode(ResourceKind::IMAGE) == 1u);
    REQUIRE(resourceKindProtocolCode(ResourceKind::BUFFER) == 2u);
    REQUIRE(resourceKindProtocolCode(ResourceKind::MATERIAL) == 3u);
    REQUIRE(resourceKindProtocolCode(ResourceKind::MESH) == 4u);

    for (std::uint8_t protocolCode = 1u; protocolCode <= 4u; ++protocolCode) {
        const auto resourceKind = resourceKindFromProtocolCode(protocolCode);
        REQUIRE(resourceKind.has_value());
        REQUIRE(resourceKindProtocolCode(*resourceKind) == protocolCode);
    }
    REQUIRE_FALSE(resourceKindFromProtocolCode(0u).has_value());
    REQUIRE_FALSE(resourceKindFromProtocolCode(5u).has_value());
}

TEST_CASE("Foundation resource handles compare every identity field") {
    const ResourceHandle firstHandle{1u, 3u, 7u, ResourceKind::IMAGE};
    const ResourceHandle sameHandle{1u, 3u, 7u, ResourceKind::IMAGE};
    const ResourceHandle otherRegistry{2u, 3u, 7u, ResourceKind::IMAGE};
    const ResourceHandle otherKind{1u, 3u, 7u, ResourceKind::BUFFER};

    REQUIRE(firstHandle.isValid());
    REQUIRE(firstHandle == sameHandle);
    REQUIRE_FALSE(firstHandle != sameHandle);
    REQUIRE(firstHandle != otherRegistry);
    REQUIRE(firstHandle != otherKind);
    REQUIRE_FALSE(ResourceHandle{}.isValid());
}

TEST_CASE("Foundation resource handle hashing distinguishes identity fields") {
    const ResourceHandleHash handleHash;
    const std::size_t firstHash = handleHash(ResourceHandle{1u, 3u, 7u, ResourceKind::IMAGE});
    const std::size_t otherRegistryHash =
        handleHash(ResourceHandle{2u, 3u, 7u, ResourceKind::IMAGE});
    REQUIRE(firstHash != otherRegistryHash);

    std::unordered_map<ResourceHandle, int, ResourceHandleHash> handleMap;
    handleMap[ResourceHandle{1u, 3u, 7u, ResourceKind::IMAGE}] = 11;
    handleMap[ResourceHandle{1u, 3u, 8u, ResourceKind::IMAGE}] = 12;
    REQUIRE(handleMap.size() == 2u);
    REQUIRE(handleMap[ResourceHandle{1u, 3u, 7u, ResourceKind::IMAGE}] == 11);
}

TEST_CASE("Foundation execution identities distinguish graph, revision, sequence and view") {
    const ExecutionIdentity identity{1u, 2u, 3u, 4u};

    REQUIRE(identity.isValid());
    REQUIRE(identity == ExecutionIdentity{1u, 2u, 3u, 4u});
    REQUIRE(identity != ExecutionIdentity{2u, 2u, 3u, 4u});
    REQUIRE(identity != ExecutionIdentity{1u, 3u, 3u, 4u});
    REQUIRE(identity != ExecutionIdentity{1u, 2u, 4u, 4u});
    REQUIRE(identity != ExecutionIdentity{1u, 2u, 3u, 5u});

    const ExecutionIdentityHash identityHash;
    REQUIRE(identityHash(identity) != identityHash(ExecutionIdentity{1u, 2u, 3u, 5u}));
}

TEST_CASE("Foundation completion tokens reject cross-domain comparison") {
    const CompletionToken earlierToken{1u, 0u, 5u};
    const CompletionToken laterToken{1u, 0u, 9u};
    const CompletionToken otherQueueToken{1u, 1u, 5u};
    const CompletionToken otherDeviceToken{2u, 0u, 5u};

    REQUIRE(earlierToken.isValid());
    REQUIRE_FALSE(CompletionToken{}.isValid());
    REQUIRE(earlierToken.isSameQueue(laterToken));
    REQUIRE_FALSE(earlierToken.isSameQueue(otherQueueToken));

    const auto forwardOrder = earlierToken.compareWithinQueue(laterToken);
    REQUIRE(forwardOrder.has_value());
    REQUIRE(*forwardOrder < 0);
    const auto backwardOrder = laterToken.compareWithinQueue(earlierToken);
    REQUIRE(backwardOrder.has_value());
    REQUIRE(*backwardOrder > 0);
    REQUIRE(earlierToken.compareWithinQueue(CompletionToken{1u, 0u, 5u}) == 0);
    REQUIRE_FALSE(earlierToken.compareWithinQueue(otherQueueToken).has_value());
    REQUIRE_FALSE(earlierToken.compareWithinQueue(otherDeviceToken).has_value());
}

TEST_CASE("Foundation error codes keep explicit protocol values") {
    REQUIRE(renderingErrorProtocolCode(RenderingErrorCode::INVALID_ARGUMENT) == 1u);
    REQUIRE(renderingErrorProtocolCode(RenderingErrorCode::NOT_READY) == 18u);
    REQUIRE(renderingErrorCodeFromProtocolCode(18u) == RenderingErrorCode::NOT_READY);
    REQUIRE_FALSE(renderingErrorCodeFromProtocolCode(0u).has_value());
    REQUIRE_FALSE(renderingErrorCodeFromProtocolCode(19u).has_value());

    REQUIRE(isRetryableBeforeSubmission(RenderingErrorCode::BUDGET_EXCEEDED));
    REQUIRE(isRetryableBeforeSubmission(RenderingErrorCode::ALLOCATION_FAILED));
    REQUIRE(isRetryableBeforeSubmission(RenderingErrorCode::PIPELINE_FAILED));
    REQUIRE_FALSE(isRetryableBeforeSubmission(RenderingErrorCode::NOT_READY));
    REQUIRE_FALSE(isRetryableBeforeSubmission(RenderingErrorCode::SUBMISSION_FAILED));
}

TEST_CASE("Foundation failures keep bounded diagnostics") {
    const RenderingFailure failure = RenderingFailure::create(
        RenderingErrorCode::INVALID_RANGE,
        ExecutionIdentity{4u, 5u, 6u, 0u}, 9u,
        ResourceHandle{1u, 2u, 3u, ResourceKind::IMAGE},
        "recordPass", std::string(400u, 'x'));

    REQUIRE(failure.operationName() == "recordPass");
    REQUIRE(failure.detail().size() == RenderingFailure::m_detail_capacity - 1u);
    const std::string diagnostic = failure.formatDiagnostic();
    REQUIRE(diagnostic.find("INVALID_RANGE") == std::string::npos);
    REQUIRE(diagnostic.find("recordPass") != std::string::npos);
    REQUIRE(diagnostic.find("pass=9") != std::string::npos);
}

TEST_CASE("Foundation limits expose development defaults") {
    const RenderingLimits limits = RenderingLimits::createDevelopmentDefaults();

    REQUIRE(limits.isValid());
    REQUIRE(limits.m_maximum_pass_count == 512u);
    REQUIRE(limits.m_maximum_resource_count == 65536u);
    REQUIRE(limits.m_maximum_in_flight_execution_count == 3u);
    REQUIRE(limits.m_maximum_retired_byte_count == 536870912u);
    REQUIRE_FALSE(RenderingLimits{}.isValid());
}

TEST_CASE("Foundation format capabilities check usage and sample bits") {
    const FormatCapabilities formatCapabilities{7, 0b0101u, 0b1010u, true, false};

    REQUIRE(formatCapabilities.supports(0b0100u, 0b0010u));
    REQUIRE(formatCapabilities.supports(0u, 0b0010u));
    REQUIRE_FALSE(formatCapabilities.supports(0b0010u, 0b0010u));
    REQUIRE_FALSE(formatCapabilities.supports(0u, 0b0011u));
    REQUIRE_FALSE(formatCapabilities.supports(0u, 0u));
}

TEST_CASE("Foundation device capabilities reject missing formats and stale devices") {
    DeviceCapabilities deviceCapabilities;
    deviceCapabilities.m_device_generation = 1u;
    deviceCapabilities.m_graphics_queue_operation_bits = 0b111u;
    deviceCapabilities.m_format_capabilities.emplace(
        7, FormatCapabilities{7, 0b11u, 0b10u, true, false});

    const auto formatResult = deviceCapabilities.requireFormat(7);
    REQUIRE(formatResult.has_value());
    const auto missingFormatResult = deviceCapabilities.requireFormat(99);
    REQUIRE_FALSE(missingFormatResult.has_value());
    REQUIRE(missingFormatResult.error().m_error_code
            == RenderingErrorCode::UNSUPPORTED_CAPABILITY);

    REQUIRE(deviceCapabilities.requireQueueOperations(0b001u).has_value());
    REQUIRE_FALSE(deviceCapabilities.requireQueueOperations(0b1000u).has_value());
    REQUIRE(deviceCapabilities.requireSameDevice(1u).has_value());
    REQUIRE_FALSE(deviceCapabilities.requireSameDevice(2u).has_value());
}

TEST_CASE("Foundation checked arithmetic rejects overflow and misalignment") {
    REQUIRE(addByteCounts(10u, 20u) == 30u);
    REQUIRE_FALSE(addByteCounts(UINT64_MAX, 1u).has_value());
    REQUIRE(multiplyByteCount(8u, 8u) == 64u);
    REQUIRE_FALSE(multiplyByteCount(UINT64_MAX, 2u).has_value());

    REQUIRE(alignByteOffset(0u, 16u) == 0u);
    REQUIRE(alignByteOffset(1u, 16u) == 16u);
    REQUIRE(alignByteOffset(16u, 16u) == 16u);
    REQUIRE_FALSE(alignByteOffset(1u, 3u).has_value());
    REQUIRE_FALSE(alignByteOffset(1u, 0u).has_value());
    REQUIRE_FALSE(alignByteOffset(UINT64_MAX, 16u).has_value());

    REQUIRE(requireContainedRange(100u, 0u, 100u).has_value());
    REQUIRE(requireContainedRange(100u, 100u, 0u).has_value());
    REQUIRE_FALSE(requireContainedRange(100u, 90u, 11u).has_value());
    REQUIRE_FALSE(requireContainedRange(100u, UINT64_MAX, 1u).has_value());

    REQUIRE(requireUint32Count(7u) == 7u);
    REQUIRE_FALSE(requireUint32Count(static_cast<std::uint64_t>(UINT32_MAX) + 1u).has_value());
}

TEST_CASE("Foundation access modes report read and write inclusion") {
    REQUIRE(accessModeProtocolCode(AccessMode::READ) == 1u);
    REQUIRE(accessModeProtocolCode(AccessMode::WRITE) == 2u);
    REQUIRE(accessModeProtocolCode(AccessMode::READ_WRITE) == 3u);
    REQUIRE(includesRead(AccessMode::READ));
    REQUIRE_FALSE(includesWrite(AccessMode::READ));
    REQUIRE_FALSE(includesRead(AccessMode::WRITE));
    REQUIRE(includesWrite(AccessMode::WRITE));
    REQUIRE(includesRead(AccessMode::READ_WRITE));
    REQUIRE(includesWrite(AccessMode::READ_WRITE));

    REQUIRE(accessModeFromProtocolCode(3u) == AccessMode::READ_WRITE);
    REQUIRE_FALSE(accessModeFromProtocolCode(0u).has_value());
    REQUIRE_FALSE(accessModeFromProtocolCode(4u).has_value());
}
