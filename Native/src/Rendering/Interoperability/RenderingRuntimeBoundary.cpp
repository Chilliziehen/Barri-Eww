#include "BarriEww/Rendering/Interoperability/RenderingRuntimeBoundary.hpp"

#include "BarriEww/Rendering/Interoperability/OwnedExecutionInput.hpp"
#include "BarriEww/Rendering/Interoperability/OwnedFrameRealizationInput.hpp"
#include "BarriEww/Rendering/Interoperability/RealizationConsistency.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingResponseEncoder.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRuntime.hpp"
#include "BarriEww/Rendering/Interoperability/UploadPlan.hpp"
#include "BarriEww/Rendering/Interoperability/VulkanResourceManager.hpp"
#include "BarriEww/Vulkan/UploadExecutor.hpp"

#include <cstddef>
#include <memory>
#include <span>
#include <string>

namespace BarriEww::Rendering::Interoperability {
namespace {

constexpr std::uint32_t m_failure_phase_validation = 1u;
constexpr std::uint32_t m_failure_phase_realization = 2u;
constexpr std::uint32_t m_failure_phase_shutdown = 8u;
constexpr std::uint64_t m_default_drain_timeout_nanoseconds = 1000000000u;
constexpr std::uint64_t m_upload_timeout_nanoseconds = 5000000000u;

FailureContextDescription makeFailure(std::uint32_t phase) {
    FailureContextDescription failure;
    failure.m_error_code = 1u;
    failure.m_phase = phase;
    return failure;
}

std::uint32_t writeSuccessResponse(void* responseBytes, std::uint64_t responseCapacity,
                                   std::uint64_t runtimeToken, std::uint64_t requestSequence,
                                   std::uint32_t executionState, std::uint64_t flags,
                                   std::string operationName, std::string detail,
                                   std::uint64_t subjectToken) noexcept {
    if (responseBytes == nullptr) {
        return RenderingProtocol::m_operation_status_invalid_argument;
    }
    ResponseDescription description;
    description.m_operation_status = RenderingProtocol::m_operation_status_success;
    description.m_request_sequence = requestSequence;
    description.m_runtime_token = runtimeToken;
    description.m_subject_token = subjectToken;
    description.m_execution_state = executionState;
    description.m_flags = flags;
    description.m_operation_name = std::move(operationName);
    description.m_detail = std::move(detail);
    ExecutionProgressDescription progress;
    progress.m_state = executionState;
    description.m_progress = progress;
    const std::uint64_t requiredByteCount =
        RenderingResponseEncoder::requiredResponseBytes(description);
    const auto written = RenderingResponseEncoder::writeResponse(
        description, std::span<std::byte>(static_cast<std::byte*>(responseBytes),
                                         static_cast<std::size_t>(responseCapacity)));
    if (!written.has_value()) {
        return RenderingProtocol::m_operation_status_budget_exceeded;
    }
    if (requiredByteCount > responseCapacity) {
        return RenderingProtocol::m_operation_status_buffer_too_small;
    }
    return RenderingProtocol::m_operation_status_success;
}

std::uint32_t writeFailureResponse(void* responseBytes, std::uint64_t responseCapacity,
                                   std::uint64_t runtimeToken, std::uint64_t requestSequence,
                                   std::uint32_t operationStatus, std::uint32_t phase,
                                   std::string operationName, std::string detail) noexcept {
    if (responseBytes == nullptr) {
        return operationStatus;
    }
    ResponseDescription description;
    description.m_operation_status = operationStatus;
    description.m_request_sequence = requestSequence;
    description.m_runtime_token = runtimeToken;
    description.m_error_code = 1u;
    description.m_failure = makeFailure(phase);
    description.m_operation_name = std::move(operationName);
    description.m_detail = std::move(detail);
    const std::uint64_t requiredByteCount =
        RenderingResponseEncoder::requiredResponseBytes(description);
    const auto written = RenderingResponseEncoder::writeResponse(
        description, std::span<std::byte>(static_cast<std::byte*>(responseBytes),
                                         static_cast<std::size_t>(responseCapacity)));
    if (!written.has_value()) {
        return RenderingProtocol::m_operation_status_budget_exceeded;
    }
    if (requiredByteCount > responseCapacity) {
        return RenderingProtocol::m_operation_status_buffer_too_small;
    }
    return operationStatus;
}

std::shared_ptr<RenderingRuntime> acquireRuntime(std::uint64_t runtimeToken) {
    const auto acquired = RenderingRuntime::getRuntimeRegistry().acquire(
        runtimeToken, RenderingRuntime::m_library_owner_token);
    if (!acquired.has_value()) {
        return nullptr;
    }
    return acquired.value();
}

std::uint32_t writeStaleRuntime(void* responseBytes, std::uint64_t responseCapacity,
                                std::uint64_t runtimeToken, std::string operationName) noexcept {
    return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                RenderingProtocol::m_operation_status_stale_handle,
                                m_failure_phase_validation, std::move(operationName),
                                "runtime token is stale or unknown");
}

} // namespace

std::uint32_t RenderingRuntimeBoundary::createRenderingRuntime(
    const void* requestBytes, std::uint64_t requestByteCount, void* responseBytes,
    std::uint64_t responseCapacity) noexcept {
    if (requestBytes == nullptr || requestByteCount == 0u || responseBytes == nullptr) {
        return RenderingProtocol::m_operation_status_invalid_argument;
    }
    const std::span<const std::byte> borrowedRequest(static_cast<const std::byte*>(requestBytes),
                                                     static_cast<std::size_t>(requestByteCount));
    const auto view = RenderingRequestDecoder::decode(borrowedRequest);
    if (!view.has_value()) {
        return writeFailureResponse(responseBytes, responseCapacity, 0u, 0u,
                                    RenderingProtocol::m_operation_status_invalid_argument,
                                    m_failure_phase_validation, "createRenderingRuntime",
                                    std::string(view.error()));
    }
    const auto createSections = RenderingRequestDecoder::decodeCreateSections(view.value());
    if (!createSections.has_value()) {
        return writeFailureResponse(responseBytes, responseCapacity, 0u,
                                    view->getRequestSequence(),
                                    RenderingProtocol::m_operation_status_invalid_argument,
                                    m_failure_phase_validation, "createRenderingRuntime",
                                    std::string(createSections.error()));
    }
    const auto runtime = RenderingRuntime::create(createSections->m_create,
                                                  createSections->m_limits);
    if (!runtime.has_value()) {
        return writeFailureResponse(responseBytes, responseCapacity, 0u,
                                    view->getRequestSequence(),
                                    RenderingProtocol::m_operation_status_operation_failed,
                                    m_failure_phase_validation, "createRenderingRuntime",
                                    std::string(runtime.error()));
    }
    ResponseDescription description;
    description.m_operation_status = RenderingProtocol::m_operation_status_success;
    description.m_request_sequence = view->getRequestSequence();
    description.m_runtime_token = runtime.value()->getRuntimeToken();
    description.m_subject_token = runtime.value()->getRuntimeToken();
    description.m_operation_name = "createRenderingRuntime";
    description.m_detail = "ok";
    ExecutionProgressDescription progress;
    description.m_progress = progress;
    if (runtime.value()->hasDeviceCapabilities()) {
        description.m_device_capabilities =
            runtime.value()->getDeviceCapabilities().m_device;
        description.m_format_capabilities =
            runtime.value()->getDeviceCapabilities().m_formats;
    }
    const std::uint64_t requiredByteCount =
        RenderingResponseEncoder::requiredResponseBytes(description);
    if (requiredByteCount > responseCapacity) {
        runtime.value()->beginDrain();
        return RenderingProtocol::m_operation_status_buffer_too_small;
    }
    const auto written = RenderingResponseEncoder::writeResponse(
        description, std::span<std::byte>(static_cast<std::byte*>(responseBytes),
                                          static_cast<std::size_t>(responseCapacity)));
    if (!written.has_value()) {
        return RenderingProtocol::m_operation_status_budget_exceeded;
    }
    return RenderingProtocol::m_operation_status_success;
}

std::uint32_t RenderingRuntimeBoundary::realizeRenderingFrame(
    std::uint64_t runtimeToken, const void* requestBytes, std::uint64_t requestByteCount,
    void* responseBytes, std::uint64_t responseCapacity) noexcept {
    const std::shared_ptr<RenderingRuntime> runtime = acquireRuntime(runtimeToken);
    if (runtime == nullptr) {
        return writeStaleRuntime(responseBytes, responseCapacity, runtimeToken,
                                 "realizeRenderingFrame");
    }
    if (requestBytes == nullptr || requestByteCount == 0u) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                    RenderingProtocol::m_operation_status_invalid_argument,
                                    m_failure_phase_validation, "realizeRenderingFrame",
                                    "request bytes are required");
    }
    const std::span<const std::byte> borrowedRequest(static_cast<const std::byte*>(requestBytes),
                                                     static_cast<std::size_t>(requestByteCount));
    const auto view = RenderingRequestDecoder::decode(borrowedRequest);
    if (!view.has_value()) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                    RenderingProtocol::m_operation_status_invalid_argument,
                                    m_failure_phase_validation, "realizeRenderingFrame",
                                    std::string(view.error()));
    }
    const auto ownedInput = OwnedFrameRealizationInput::copyFrom(view.value());
    if (!ownedInput.has_value()) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                    view->getRequestSequence(),
                                    RenderingProtocol::m_operation_status_invalid_argument,
                                    m_failure_phase_validation, "realizeRenderingFrame",
                                    std::string(ownedInput.error()));
    }
    const std::optional<std::string_view> consistencyFailure = validateRealizationConsistency(
        ownedInput->m_plan, ownedInput->m_resources, ownedInput->m_materials);
    if (consistencyFailure.has_value()) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                    view->getRequestSequence(),
                                    RenderingProtocol::m_operation_status_invalid_argument,
                                    m_failure_phase_validation, "realizeRenderingFrame",
                                    std::string(consistencyFailure.value()));
    }
    VulkanResourceManager* resourceManager = runtime->getResourceManager();
    if (resourceManager == nullptr) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                    view->getRequestSequence(),
                                    RenderingProtocol::m_operation_status_operation_failed,
                                    m_failure_phase_realization, "realizeRenderingFrame",
                                    "no resource driver is attached to this runtime");
    }
    auto realizedTable = resourceManager->realize(ownedInput->m_resources);
    if (!realizedTable.has_value()) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                    view->getRequestSequence(),
                                    RenderingProtocol::m_operation_status_operation_failed,
                                    m_failure_phase_realization, "realizeRenderingFrame",
                                    std::string(realizedTable.error()));
    }
    std::shared_ptr<FrameResourceTable> table = realizedTable.value();
    realizedTable->reset();
    const auto insertedTable = RenderingRuntime::getTableRegistry().insert(table, runtimeToken);
    if (!insertedTable.has_value()) {
        table.reset();
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                    view->getRequestSequence(),
                                    RenderingProtocol::m_operation_status_operation_failed,
                                    m_failure_phase_realization, "realizeRenderingFrame",
                                    std::string(insertedTable.error()));
    }
    if (!ownedInput->m_resources.m_uploads.empty()) {
        UploadExecutor* uploadExecutor = runtime->getUploadExecutor();
        if (uploadExecutor == nullptr) {
            RenderingRuntime::getTableRegistry().releaseOwner(insertedTable.value(),
                                                              runtimeToken);
            table.reset();
            RenderingRuntime::getTableRegistry().collectUnreferenced();
            return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                        view->getRequestSequence(),
                                        RenderingProtocol::m_operation_status_operation_failed,
                                        m_failure_phase_realization, "realizeRenderingFrame",
                                        "no upload executor is attached to this runtime");
        }
        const auto uploadPlan = buildUploadPlan(ownedInput->m_resources);
        if (!uploadPlan.has_value()) {
            RenderingRuntime::getTableRegistry().releaseOwner(insertedTable.value(),
                                                              runtimeToken);
            table.reset();
            RenderingRuntime::getTableRegistry().collectUnreferenced();
            return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                        view->getRequestSequence(),
                                        RenderingProtocol::m_operation_status_invalid_argument,
                                        m_failure_phase_realization, "realizeRenderingFrame",
                                        std::string(uploadPlan.error()));
        }
        const auto uploadResult = uploadExecutor->execute(
            uploadPlan.value(), table->getEntries(),
            std::span<const std::byte>(ownedInput->m_resource_data_bytes),
            m_upload_timeout_nanoseconds);
        if (!uploadResult.has_value()) {
            RenderingRuntime::getTableRegistry().releaseOwner(insertedTable.value(),
                                                              runtimeToken);
            table.reset();
            RenderingRuntime::getTableRegistry().collectUnreferenced();
            return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                        view->getRequestSequence(),
                                        RenderingProtocol::m_operation_status_operation_failed,
                                        m_failure_phase_realization, "realizeRenderingFrame",
                                        std::string(uploadResult.error()));
        }
    }
    if (responseBytes == nullptr) {
        return RenderingProtocol::m_operation_status_invalid_argument;
    }
    ResponseDescription description;
    description.m_operation_status = RenderingProtocol::m_operation_status_success;
    description.m_request_sequence = view->getRequestSequence();
    description.m_runtime_token = runtimeToken;
    description.m_subject_token = insertedTable.value();
    description.m_operation_name = "realizeRenderingFrame";
    description.m_detail = "ok";
    ExecutionProgressDescription progress;
    description.m_progress = progress;
    for (const FrameResourceEntry& entry : table->getEntries()) {
        ResolvedResourceDescription resolvedResource;
        resolvedResource.m_resource_handle = entry.m_resource_handle;
        resolvedResource.m_resource_range = entry.m_resource_range;
        resolvedResource.m_backing_identifier = entry.m_backing_identifier;
        resolvedResource.m_backing_generation = entry.m_backing_generation;
        resolvedResource.m_capability_mask = entry.m_capability_mask;
        resolvedResource.m_table_entry_identifier = entry.m_table_entry_identifier;
        description.m_resolved_resources.push_back(resolvedResource);
    }
    const std::uint64_t requiredByteCount =
        RenderingResponseEncoder::requiredResponseBytes(description);
    if (requiredByteCount > responseCapacity) {
        RenderingRuntime::getTableRegistry().releaseOwner(insertedTable.value(), runtimeToken);
        table.reset();
        RenderingRuntime::getTableRegistry().collectUnreferenced();
        return RenderingProtocol::m_operation_status_buffer_too_small;
    }
    const auto written = RenderingResponseEncoder::writeResponse(
        description, std::span<std::byte>(static_cast<std::byte*>(responseBytes),
                                          static_cast<std::size_t>(responseCapacity)));
    if (!written.has_value()) {
        return RenderingProtocol::m_operation_status_budget_exceeded;
    }
    return RenderingProtocol::m_operation_status_success;
}

std::uint32_t RenderingRuntimeBoundary::enqueueRenderingFrame(
    std::uint64_t runtimeToken, const void* requestBytes, std::uint64_t requestByteCount,
    void* responseBytes, std::uint64_t responseCapacity) noexcept {
    const std::shared_ptr<RenderingRuntime> runtime = acquireRuntime(runtimeToken);
    if (runtime == nullptr) {
        return writeStaleRuntime(responseBytes, responseCapacity, runtimeToken,
                                 "enqueueRenderingFrame");
    }
    if (requestBytes == nullptr || requestByteCount == 0u) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                    RenderingProtocol::m_operation_status_invalid_argument,
                                    m_failure_phase_validation, "enqueueRenderingFrame",
                                    "request bytes are required");
    }
    const std::span<const std::byte> borrowedRequest(static_cast<const std::byte*>(requestBytes),
                                                     static_cast<std::size_t>(requestByteCount));
    const auto view = RenderingRequestDecoder::decode(borrowedRequest);
    if (!view.has_value()) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                    RenderingProtocol::m_operation_status_invalid_argument,
                                    m_failure_phase_validation, "enqueueRenderingFrame",
                                    std::string(view.error()));
    }
    const auto ownedInput = OwnedExecutionInput::copyFrom(view.value());
    if (!ownedInput.has_value()) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                    view->getRequestSequence(),
                                    RenderingProtocol::m_operation_status_invalid_argument,
                                    m_failure_phase_validation, "enqueueRenderingFrame",
                                    std::string(ownedInput.error()));
    }
    // The task scheduler and submission coordinator land with X04.
    return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                view->getRequestSequence(),
                                RenderingProtocol::m_operation_status_operation_failed,
                                m_failure_phase_validation, "enqueueRenderingFrame",
                                "submission coordinator is not wired yet");
}

std::uint32_t RenderingRuntimeBoundary::releaseRenderingFrameResources(
    std::uint64_t runtimeToken, std::uint64_t frameTableToken, void* responseBytes,
    std::uint64_t responseCapacity) noexcept {
    const std::shared_ptr<RenderingRuntime> runtime = acquireRuntime(runtimeToken);
    if (runtime == nullptr) {
        return writeStaleRuntime(responseBytes, responseCapacity, runtimeToken,
                                 "releaseRenderingFrameResources");
    }
    auto acquiredTable = RenderingRuntime::getTableRegistry().acquire(frameTableToken,
                                                                     runtimeToken);
    if (!acquiredTable.has_value()) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                    RenderingProtocol::m_operation_status_stale_handle,
                                    m_failure_phase_realization,
                                    "releaseRenderingFrameResources",
                                    "frame table token is stale or unknown");
    }
    if (!RenderingRuntime::getTableRegistry().releaseOwner(frameTableToken, runtimeToken)) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                    RenderingProtocol::m_operation_status_stale_handle,
                                    m_failure_phase_realization,
                                    "releaseRenderingFrameResources",
                                    "frame table owner reference was already consumed");
    }
    acquiredTable.value().reset();
    RenderingRuntime::getTableRegistry().collectUnreferenced();
    return writeSuccessResponse(responseBytes, responseCapacity, runtimeToken, 0u, 0u, 0u,
                                "releaseRenderingFrameResources", "ok", 0u);
}

std::uint32_t RenderingRuntimeBoundary::drainRenderingRuntime(
    std::uint64_t runtimeToken, std::uint64_t timeoutNanoseconds, void* responseBytes,
    std::uint64_t responseCapacity) noexcept {
    const std::shared_ptr<RenderingRuntime> runtime = acquireRuntime(runtimeToken);
    if (runtime == nullptr) {
        return writeStaleRuntime(responseBytes, responseCapacity, runtimeToken,
                                 "drainRenderingRuntime");
    }
    if (!runtime->isOwnerThread()) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                    RenderingProtocol::m_operation_status_invalid_argument,
                                    m_failure_phase_shutdown, "drainRenderingRuntime",
                                    "drain requires the creating thread");
    }
    const std::uint64_t effectiveTimeout =
        timeoutNanoseconds == 0u ? m_default_drain_timeout_nanoseconds : timeoutNanoseconds;
    const auto drained = runtime->drain(effectiveTimeout);
    if (!drained.has_value()) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                    RenderingProtocol::m_operation_status_operation_failed,
                                    m_failure_phase_shutdown, "drainRenderingRuntime",
                                    std::string(drained.error()));
    }
    return writeSuccessResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                static_cast<std::uint32_t>(RuntimeState::DRAINING), 1u,
                                "drainRenderingRuntime", "ok", 0u);
}

std::uint32_t RenderingRuntimeBoundary::destroyRenderingRuntime(
    std::uint64_t runtimeToken, void* responseBytes, std::uint64_t responseCapacity) noexcept {
    const std::shared_ptr<RenderingRuntime> runtime = acquireRuntime(runtimeToken);
    if (runtime == nullptr) {
        return writeStaleRuntime(responseBytes, responseCapacity, runtimeToken,
                                 "destroyRenderingRuntime");
    }
    if (!runtime->close()) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                    RenderingProtocol::m_operation_status_stale_handle,
                                    m_failure_phase_shutdown, "destroyRenderingRuntime",
                                    "runtime owner reference was already consumed");
    }
    return writeSuccessResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                static_cast<std::uint32_t>(RuntimeState::CLOSED), 0u,
                                "destroyRenderingRuntime", "ok", 0u);
}

} // namespace BarriEww::Rendering::Interoperability
