#include "BarriEww/Rendering/Interoperability/RenderingRuntimeBoundary.hpp"

#include "BarriEww/Rendering/Interoperability/OwnedExecutionInput.hpp"
#include "BarriEww/Rendering/Interoperability/OwnedFrameRealizationInput.hpp"
#include "BarriEww/Rendering/Interoperability/RealizationConsistency.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingResponseEncoder.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRuntime.hpp"
#include "BarriEww/Rendering/Interoperability/ExecutionBackendFactory.hpp"
#include "BarriEww/Rendering/Interoperability/ExecutionTicket.hpp"
#include "BarriEww/Rendering/Interoperability/UploadPlan.hpp"
#include "BarriEww/Rendering/Interoperability/VulkanResourceManager.hpp"
#include "BarriEww/Vulkan/UploadExecutor.hpp"
#include "BarriEww/Vulkan/VulkanDeviceCapabilityProvider.hpp"
#include "BarriEww/Vulkan/VulkanDeviceRuntimeBinding.hpp"

#include <cstddef>
#include <memory>
#include <span>
#include <string>

namespace BarriEww::Rendering::Interoperability {
namespace {

constexpr std::uint32_t m_failure_phase_validation = 1u;
constexpr std::uint32_t m_failure_phase_realization = 2u;
constexpr std::uint32_t m_failure_phase_recording = 3u;
constexpr std::uint32_t m_failure_phase_submission = 4u;
constexpr std::uint32_t m_failure_phase_retirement = 6u;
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

namespace {

std::uint32_t writeProgressResponse(void* responseBytes, std::uint64_t responseCapacity,
                                    std::uint64_t runtimeToken, std::uint64_t requestSequence,
                                    std::uint32_t operationStatus,
                                    const ExecutionCoordinator& coordinator,
                                    std::uint64_t afterReceiptSequence,
                                    std::uint64_t subjectToken,
                                    const std::vector<std::byte>* readbackBytes = nullptr)
    noexcept {
    if (responseBytes == nullptr) {
        return RenderingProtocol::m_operation_status_invalid_argument;
    }
    ResponseDescription description;
    description.m_operation_status = operationStatus;
    description.m_request_sequence = requestSequence;
    description.m_runtime_token = runtimeToken;
    description.m_subject_token = subjectToken;
    description.m_execution_state = static_cast<std::uint32_t>(coordinator.getState());
    description.m_last_receipt_sequence = coordinator.getLastReceiptSequence();
    description.m_operation_name = "pollRenderingExecution";
    description.m_detail = "ok";
    for (const SubmissionReceiptEntry& receipt : coordinator.getReceipts()) {
        if (receipt.m_receipt_sequence <= afterReceiptSequence) {
            continue;
        }
        SubmissionReceiptDescription wireReceipt;
        wireReceipt.m_receipt_sequence = receipt.m_receipt_sequence;
        wireReceipt.m_batch_identifier = receipt.m_batch_identifier;
        wireReceipt.m_completion_token = receipt.m_completion_token;
        wireReceipt.m_execution_identity = receipt.m_execution_identity;
        wireReceipt.m_use_window = receipt.m_use_window;
        description.m_submission_receipts.push_back(wireReceipt);
    }
    ExecutionProgressDescription progress;
    progress.m_state = static_cast<std::uint32_t>(coordinator.getState());
    progress.m_total_task_count = coordinator.getTotalBatchCount();
    progress.m_first_available_receipt_sequence =
        coordinator.getReceipts().empty() ? 0u : coordinator.getReceipts().front().m_receipt_sequence;
    progress.m_last_available_receipt_sequence = coordinator.getLastReceiptSequence();
    progress.m_returned_receipt_count =
        static_cast<std::uint32_t>(description.m_submission_receipts.size());
    description.m_progress = progress;
    if (readbackBytes != nullptr) {
        description.m_readback_bytes = *readbackBytes;
    }
    const std::uint64_t requiredByteCount =
        RenderingResponseEncoder::requiredResponseBytes(description);
    if (requiredByteCount > responseCapacity) {
        ResponseDescription truncationNotice;
        truncationNotice.m_operation_status =
            RenderingProtocol::m_operation_status_buffer_too_small;
        truncationNotice.m_request_sequence = requestSequence;
        truncationNotice.m_runtime_token = runtimeToken;
        truncationNotice.m_subject_token = subjectToken;
        truncationNotice.m_operation_name = "pollRenderingExecution";
        truncationNotice.m_detail = "response buffer is too small";
        ExecutionProgressDescription noticeProgress = progress;
        noticeProgress.m_returned_receipt_count = 0u;
        noticeProgress.m_required_response_byte_count =
            static_cast<std::uint32_t>(requiredByteCount);
        truncationNotice.m_progress = noticeProgress;
        const auto writtenNotice = RenderingResponseEncoder::writeResponse(
            truncationNotice, std::span<std::byte>(static_cast<std::byte*>(responseBytes),
                                                   static_cast<std::size_t>(responseCapacity)));
        if (!writtenNotice.has_value()) {
            return RenderingProtocol::m_operation_status_budget_exceeded;
        }
        return RenderingProtocol::m_operation_status_buffer_too_small;
    }
    progress.m_required_response_byte_count = static_cast<std::uint32_t>(requiredByteCount);
    description.m_progress = progress;
    const auto written = RenderingResponseEncoder::writeResponse(
        description, std::span<std::byte>(static_cast<std::byte*>(responseBytes),
                                          static_cast<std::size_t>(responseCapacity)));
    if (!written.has_value()) {
        return RenderingProtocol::m_operation_status_budget_exceeded;
    }
    return operationStatus;
}

std::shared_ptr<ExecutionTicket> acquireTicket(std::uint64_t ticketToken,
                                               std::uint64_t runtimeToken) {
    const auto acquired = RenderingRuntime::getTicketRegistry().acquire(ticketToken,
                                                                       runtimeToken);
    if (!acquired.has_value()) {
        return nullptr;
    }
    return acquired.value();
}

} // namespace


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

std::uint32_t RenderingRuntimeBoundary::attachVulkanDevice(
    std::uint64_t runtimeToken, std::uint64_t physicalDevice, std::uint64_t logicalDevice,
    std::uint64_t graphicsQueue, std::uint32_t graphicsQueueFamily, void* responseBytes,
    std::uint64_t responseCapacity) noexcept {
    const std::shared_ptr<RenderingRuntime> runtime = acquireRuntime(runtimeToken);
    if (runtime == nullptr) {
        return writeStaleRuntime(responseBytes, responseCapacity, runtimeToken,
                                 "attachVulkanDevice");
    }
    auto deviceBinding = VulkanDeviceRuntimeBinding::create(
        reinterpret_cast<VkPhysicalDevice>(physicalDevice),
        reinterpret_cast<VkDevice>(logicalDevice), reinterpret_cast<VkQueue>(graphicsQueue),
        graphicsQueueFamily, runtime->getDeviceGeneration());
    if (!deviceBinding.has_value()) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                    RenderingProtocol::m_operation_status_invalid_argument,
                                    m_failure_phase_validation, "attachVulkanDevice",
                                    std::string(deviceBinding.error()));
    }
    if (!deviceBinding.value()->attachTo(*runtime)) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                    RenderingProtocol::m_operation_status_operation_failed,
                                    m_failure_phase_validation, "attachVulkanDevice",
                                    "the runtime rejected a device backend");
    }
    runtime->retainDeviceOwner(std::move(deviceBinding.value()));
    /* The create request may carry placeholder bootstrap handles; only the attach arguments are
       guaranteed to be real device objects, so capabilities are queried from those. A query that
       cannot verify them (fixture handles) leaves the attach successful without capabilities
       instead of inventing values. */
    if (!runtime->hasDeviceCapabilities()) {
        const auto verifiedCapabilities = VulkanDeviceCapabilityProvider::queryPhysicalDevice(
            reinterpret_cast<VkPhysicalDevice>(static_cast<std::uintptr_t>(physicalDevice)),
            runtime->getDeviceGeneration());
        if (verifiedCapabilities.has_value()) {
            runtime->retainDeviceCapabilities(verifiedCapabilities.value());
        }
    }
    if (runtime->hasDeviceCapabilities()) {
        ResponseDescription description;
        description.m_operation_status = RenderingProtocol::m_operation_status_success;
        description.m_runtime_token = runtimeToken;
        description.m_subject_token = runtimeToken;
        description.m_execution_state = static_cast<std::uint32_t>(runtime->getState());
        description.m_operation_name = "attachVulkanDevice";
        description.m_detail = "ok";
        description.m_device_capabilities = runtime->getDeviceCapabilities().m_device;
        description.m_format_capabilities = runtime->getDeviceCapabilities().m_formats;
        ExecutionProgressDescription progress;
        progress.m_state = static_cast<std::uint32_t>(runtime->getState());
        description.m_progress = progress;
        const std::uint64_t requiredByteCount =
            RenderingResponseEncoder::requiredResponseBytes(description);
        if (requiredByteCount > responseCapacity) {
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
    return writeSuccessResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                static_cast<std::uint32_t>(runtime->getState()), 0u,
                                "attachVulkanDevice", "ok", runtimeToken);
}

std::uint32_t RenderingRuntimeBoundary::importExternalImage(
    std::uint64_t runtimeToken, std::uint64_t registrationToken, std::uint64_t imageHandle,
    std::uint32_t neutralFormat, std::uint32_t width, std::uint32_t height,
    std::uint32_t initialLayout, void* responseBytes, std::uint64_t responseCapacity) noexcept {
    const std::shared_ptr<RenderingRuntime> runtime = acquireRuntime(runtimeToken);
    if (runtime == nullptr) {
        return writeStaleRuntime(responseBytes, responseCapacity, runtimeToken,
                                 "importExternalImage");
    }
    VulkanResourceManager* resourceManager = runtime->getResourceManager();
    RuntimeDeviceOwner* deviceOwner = runtime->getDeviceOwner();
    if (resourceManager == nullptr || deviceOwner == nullptr) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                    RenderingProtocol::m_operation_status_operation_failed,
                                    m_failure_phase_validation, "importExternalImage",
                                    "runtime has no attached device backend to import through");
    }
    if (registrationToken == 0u || imageHandle == 0u || width == 0u || height == 0u) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                    RenderingProtocol::m_operation_status_invalid_argument,
                                    m_failure_phase_validation, "importExternalImage",
                                    "registration token, image handle and extent are required");
    }
    /* The aspect follows the neutral format the request will use: 5 is D32, 6 is D24S8. */
    const std::uint32_t aspectMask = neutralFormat == 5u ? 2u : (neutralFormat == 6u ? 6u : 1u);
    const auto backingIdentifier = deviceOwner->importExternalImage(
        static_cast<std::uintptr_t>(imageHandle), aspectMask, initialLayout);
    if (!backingIdentifier.has_value()) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                    RenderingProtocol::m_operation_status_operation_failed,
                                    m_failure_phase_validation, "importExternalImage",
                                    std::string(backingIdentifier.error()));
    }
    VulkanResourceManager::ExternalBackingKey importKey;
    importKey.m_resource_kind = Foundation::ResourceKind::IMAGE;
    importKey.m_format = neutralFormat;
    importKey.m_width = width;
    importKey.m_height = height;
    ResourceDriver::DriverBacking backing;
    backing.m_backing_identifier = backingIdentifier.value();
    backing.m_backing_generation = 1u;
    if (!resourceManager->importExternalBacking(registrationToken, importKey, backing)) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                    RenderingProtocol::m_operation_status_invalid_argument,
                                    m_failure_phase_validation, "importExternalImage",
                                    "registration token is already used");
    }
    return writeSuccessResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                static_cast<std::uint32_t>(runtime->getState()), 0u,
                                "importExternalImage", "ok", registrationToken);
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
    /* Material sections are optional; when the request carries none the table must stay without
       them, because a frame with an empty material table is not the same as one that never
       declared materials (the recorder distinguishes those two cases). */
    const bool hasMaterialSections = !ownedInput->m_materials.m_material_requests.empty();
    auto realizedTable = hasMaterialSections
        ? resourceManager->realize(ownedInput->m_resources,
              std::make_shared<const RenderingMaterialSections>(ownedInput->m_materials),
              std::span<const std::byte>(ownedInput->m_material_data_bytes))
        : resourceManager->realize(ownedInput->m_resources);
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
    {
        std::vector<FrameOutputEntry> outputEntries;
        outputEntries.reserve(ownedInput->m_plan.m_graph_outputs.size());
        for (const GraphOutputDeclaration& output : ownedInput->m_plan.m_graph_outputs) {
            const std::size_t nameOffset =
                static_cast<std::size_t>(output.m_output_name_offset);
            if (nameOffset > ownedInput->m_plan.m_data_bytes.size()
                || output.m_output_name_byte_count
                    > ownedInput->m_plan.m_data_bytes.size() - nameOffset) {
                continue;
            }
            FrameOutputEntry outputEntry{
                std::string(reinterpret_cast<const char*>(
                                ownedInput->m_plan.m_data_bytes.data() + nameOffset),
                            output.m_output_name_byte_count),
                output.m_resource_handle, output.m_resource_range, output.m_output_kind};
            if (output.m_resource_handle.m_resource_kind
                == Foundation::ResourceKind::IMAGE) {
                for (const ResourceRequestDescription& request :
                     ownedInput->m_resources.m_requests) {
                    if (!(request.m_resource_handle == output.m_resource_handle)) {
                        continue;
                    }
                    if (request.m_description_index
                        >= ownedInput->m_resources.m_image_descriptions.size()) {
                        break;
                    }
                    const ImageDescription& description =
                        ownedInput->m_resources.m_image_descriptions[
                            static_cast<std::size_t>(request.m_description_index)];
                    const auto format =
                        static_cast<CommandStreamImageFormat>(description.m_format);
                    outputEntry.m_width = description.m_width;
                    outputEntry.m_height = description.m_height;
                    outputEntry.m_depth = description.m_depth;
                    outputEntry.m_texel_byte_size =
                        commandStreamImageFormatTexelByteSize(format);
                    break;
                }
            }
            outputEntries.push_back(std::move(outputEntry));
        }
        table->retainOutputs(std::move(outputEntries));
        table->retainRenderScopes(ownedInput->m_plan.m_rendering_scopes,
                                  ownedInput->m_plan.m_pass_attachments);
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
    auto ownedInput = OwnedExecutionInput::copyFrom(view.value());
    if (!ownedInput.has_value()) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                    view->getRequestSequence(),
                                    RenderingProtocol::m_operation_status_invalid_argument,
                                    m_failure_phase_validation, "enqueueRenderingFrame",
                                    std::string(ownedInput.error()));
    }
    ExecutionBackendFactory* backendFactory = runtime->getExecutionBackendFactory();
    if (backendFactory == nullptr) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                    view->getRequestSequence(),
                                    RenderingProtocol::m_operation_status_operation_failed,
                                    m_failure_phase_recording, "enqueueRenderingFrame",
                                    "no execution backend factory is attached");
    }
    std::vector<std::uint64_t> batchIdentifiers;
    batchIdentifiers.reserve(ownedInput->m_enqueue.m_submission_batches.size());
    for (const SubmissionBatch& batch : ownedInput->m_enqueue.m_submission_batches) {
        batchIdentifiers.push_back(batch.m_batch_identifier);
    }
    std::shared_ptr<const FrameResourceTable> frameTable;
    const std::uint64_t frameTableToken = view->getFrameTableToken();
    if (frameTableToken != 0u) {
        const auto acquiredTable = RenderingRuntime::getTableRegistry().acquire(
            frameTableToken, runtimeToken);
        if (!acquiredTable.has_value()) {
            return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                        view->getRequestSequence(),
                                        RenderingProtocol::m_operation_status_invalid_argument,
                                        m_failure_phase_recording, "enqueueRenderingFrame",
                                        "frame table token is stale or unknown");
        }
        frameTable = acquiredTable.value();
    }
    std::optional<FrameReadbackRequest> readbackRequest;
    const bool hasReadbackSection =
        view->findSection(RenderingProtocol::m_section_readback_request).has_value();
    if (hasReadbackSection) {
        const auto decodedReadback =
            RenderingRequestDecoder::decodeReadbackRequest(view.value());
        if (!decodedReadback.has_value()) {
            return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                        view->getRequestSequence(),
                                        RenderingProtocol::m_operation_status_invalid_argument,
                                        m_failure_phase_validation, "enqueueRenderingFrame",
                                        std::string(decodedReadback.error()));
        }
        if (frameTable == nullptr) {
            return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                        view->getRequestSequence(),
                                        RenderingProtocol::m_operation_status_invalid_argument,
                                        m_failure_phase_validation, "enqueueRenderingFrame",
                                        "readback needs a realized frame table");
        }
        const std::uint64_t nameOffset = decodedReadback->m_output_name_blob_relative_offset;
        const std::uint32_t nameByteCount = decodedReadback->m_output_name_byte_count;
        std::span<const std::byte> enqueueDataBytes;
        const std::optional<RenderingSectionEntry> dataSection =
            view->findSection(RenderingProtocol::m_section_data_bytes);
        if (dataSection.has_value()) {
            enqueueDataBytes = view->payloadOf(dataSection.value());
        }
        if (nameOffset > enqueueDataBytes.size()
            || nameByteCount > enqueueDataBytes.size() - nameOffset) {
            return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                        view->getRequestSequence(),
                                        RenderingProtocol::m_operation_status_invalid_argument,
                                        m_failure_phase_validation, "enqueueRenderingFrame",
                                        "readback output name leaves the data section");
        }
        const std::string outputName(reinterpret_cast<const char*>(
                                         enqueueDataBytes.data() + nameOffset),
                                     nameByteCount);
        const FrameOutputEntry* namedOutput = frameTable->findOutput(outputName);
        if (namedOutput == nullptr) {
            return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                        view->getRequestSequence(),
                                        RenderingProtocol::m_operation_status_invalid_argument,
                                        m_failure_phase_validation, "enqueueRenderingFrame",
                                        "readback names an output the frame does not declare");
        }
        if (namedOutput->m_output_kind != Graph::GraphOutputKind::READBACK) {
            return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                        view->getRequestSequence(),
                                        RenderingProtocol::m_operation_status_invalid_argument,
                                        m_failure_phase_validation, "enqueueRenderingFrame",
                                        "readback names an output that is not a readback output");
        }
        if (decodedReadback->m_readback_byte_count == 0u) {
            return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                        view->getRequestSequence(),
                                        RenderingProtocol::m_operation_status_invalid_argument,
                                        m_failure_phase_validation, "enqueueRenderingFrame",
                                        "readback byte count must be positive");
        }
        readbackRequest = FrameReadbackRequest{outputName,
                                               decodedReadback->m_readback_byte_offset,
                                               decodedReadback->m_readback_byte_count};
    }
    /* The ticket keeps its own reference: the create request takes the factory's copy by move, and
       a readback after completion still has to resolve the named output. */
    const std::shared_ptr<const FrameResourceTable> retainedFrameTable = frameTable;
    ExecutionBackendCreateRequest createRequest;
    createRequest.m_batch_identifiers = batchIdentifiers;
    createRequest.m_frame_table = std::move(frameTable);
    createRequest.m_enqueue = std::make_shared<const RenderingEnqueueSections>(
        ownedInput->m_enqueue);
    auto backend = backendFactory->create(createRequest);
    if (!backend.has_value()) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                    view->getRequestSequence(),
                                    RenderingProtocol::m_operation_status_operation_failed,
                                    m_failure_phase_recording, "enqueueRenderingFrame",
                                    std::string(backend.error()));
    }
    const Foundation::ExecutionIdentity identity{
        view->getGraphIdentifier(), view->getDefinitionRevision(),
        view->getExecutionSequence(), view->getViewIdentifier()};
    auto ticket = std::make_shared<ExecutionTicket>(std::move(backend.value()), identity,
                                                   batchIdentifiers, 0u);
    ticket->retainFrameTable(retainedFrameTable);
    if (readbackRequest.has_value()) {
        ticket->setReadbackRequest(readbackRequest.value());
    }
    const auto insertedTicket = RenderingRuntime::getTicketRegistry().insert(ticket,
                                                                            runtimeToken);
    if (!insertedTicket.has_value()) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                    view->getRequestSequence(),
                                    RenderingProtocol::m_operation_status_operation_failed,
                                    m_failure_phase_recording, "enqueueRenderingFrame",
                                    std::string(insertedTicket.error()));
    }
    const auto recordResult = ticket->getCoordinator().record();
    if (!recordResult.has_value()) {
        RenderingRuntime::getTicketRegistry().releaseOwner(insertedTicket.value(),
                                                           runtimeToken);
        ticket.reset();
        RenderingRuntime::getTicketRegistry().collectUnreferenced();
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken,
                                    view->getRequestSequence(),
                                    RenderingProtocol::m_operation_status_operation_failed,
                                    m_failure_phase_recording, "enqueueRenderingFrame",
                                    std::string(recordResult.error()));
    }
    return writeProgressResponse(responseBytes, responseCapacity, runtimeToken,
                                 view->getRequestSequence(),
                                 RenderingProtocol::m_operation_status_success,
                                 ticket->getCoordinator(), 0u, insertedTicket.value());
}

std::uint32_t RenderingRuntimeBoundary::pollRenderingExecution(
    std::uint64_t runtimeToken, std::uint64_t ticketToken, std::uint64_t afterReceiptSequence,
    void* responseBytes, std::uint64_t responseCapacity) noexcept {
    const std::shared_ptr<RenderingRuntime> runtime = acquireRuntime(runtimeToken);
    if (runtime == nullptr) {
        return writeStaleRuntime(responseBytes, responseCapacity, runtimeToken,
                                 "pollRenderingExecution");
    }
    const std::shared_ptr<ExecutionTicket> ticket = acquireTicket(ticketToken, runtimeToken);
    if (ticket == nullptr) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                    RenderingProtocol::m_operation_status_stale_handle,
                                    m_failure_phase_recording, "pollRenderingExecution",
                                    "execution ticket is stale or unknown");
    }
    ExecutionCoordinator& coordinator = ticket->getCoordinator();
    coordinator.poll();
    if (coordinator.getState() == ExecutionState::COMPLETED
        && ticket->hasReadbackRequest() && !ticket->isReadbackFetched()) {
        const FrameReadbackRequest& request = ticket->getReadbackRequest();
        FrameOutputReader* frameOutputReader = runtime->getFrameOutputReader();
        const std::shared_ptr<const FrameResourceTable>& frameTable = ticket->getFrameTable();
        const FrameOutputEntry* output =
            frameTable == nullptr ? nullptr : frameTable->findOutput(request.m_output_name);
        if (frameOutputReader == nullptr) {
            ticket->storeReadbackFailure("no frame output reader is attached to this runtime");
        } else if (output == nullptr) {
            ticket->storeReadbackFailure("readback output left the frame table");
        } else {
            const auto readbackBytes = frameOutputReader->read(
                *frameTable, *output, request.m_byte_offset, request.m_byte_count,
                m_upload_timeout_nanoseconds);
            if (!readbackBytes.has_value()) {
                ticket->storeReadbackFailure(readbackBytes.error());
            } else {
                ticket->storeReadbackBytes(readbackBytes.value());
            }
        }
    }
    if (ticket->hasReadbackRequest() && ticket->isReadbackFetched()
        && !ticket->getReadbackFailure().empty()) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                    RenderingProtocol::m_operation_status_operation_failed,
                                    m_failure_phase_retirement, "pollRenderingExecution",
                                    ticket->getReadbackFailure());
    }
    const std::vector<std::byte>* readbackBytes = nullptr;
    if (ticket->hasReadbackRequest() && ticket->isReadbackFetched()) {
        readbackBytes = &ticket->getReadbackBytes();
    }
    return writeProgressResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                 RenderingProtocol::m_operation_status_success, coordinator,
                                 afterReceiptSequence, ticketToken, readbackBytes);
}

std::uint32_t RenderingRuntimeBoundary::submitReadyRenderingExecution(
    std::uint64_t runtimeToken, std::uint64_t ticketToken,
    std::uint64_t presentationFrameToken, void* responseBytes,
    std::uint64_t responseCapacity) noexcept {
    (void) presentationFrameToken;
    const std::shared_ptr<RenderingRuntime> runtime = acquireRuntime(runtimeToken);
    if (runtime == nullptr) {
        return writeStaleRuntime(responseBytes, responseCapacity, runtimeToken,
                                 "submitReadyRenderingExecution");
    }
    const std::shared_ptr<ExecutionTicket> ticket = acquireTicket(ticketToken, runtimeToken);
    if (ticket == nullptr) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                    RenderingProtocol::m_operation_status_stale_handle,
                                    m_failure_phase_submission,
                                    "submitReadyRenderingExecution",
                                    "execution ticket is stale or unknown");
    }
    ExecutionCoordinator& coordinator = ticket->getCoordinator();
    if (coordinator.getState() != ExecutionState::READY) {
        return writeProgressResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                     RenderingProtocol::m_operation_status_not_ready,
                                     coordinator, 0u, ticketToken);
    }
    const auto submitResult = coordinator.submitReady(m_upload_timeout_nanoseconds);
    if (!submitResult.has_value()) {
        return writeProgressResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                     RenderingProtocol::m_operation_status_operation_failed,
                                     coordinator, 0u, ticketToken);
    }
    return writeProgressResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                 RenderingProtocol::m_operation_status_success, coordinator, 0u,
                                 ticketToken);
}

std::uint32_t RenderingRuntimeBoundary::cancelRenderingExecution(
    std::uint64_t runtimeToken, std::uint64_t ticketToken, void* responseBytes,
    std::uint64_t responseCapacity) noexcept {
    const std::shared_ptr<RenderingRuntime> runtime = acquireRuntime(runtimeToken);
    if (runtime == nullptr) {
        return writeStaleRuntime(responseBytes, responseCapacity, runtimeToken,
                                 "cancelRenderingExecution");
    }
    const std::shared_ptr<ExecutionTicket> ticket = acquireTicket(ticketToken, runtimeToken);
    if (ticket == nullptr) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                    RenderingProtocol::m_operation_status_stale_handle,
                                    m_failure_phase_submission, "cancelRenderingExecution",
                                    "execution ticket is stale or unknown");
    }
    const bool isCancelled = ticket->getCoordinator().cancel();
    return writeProgressResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                 isCancelled
                                     ? RenderingProtocol::m_operation_status_success
                                     : RenderingProtocol::m_operation_status_operation_failed,
                                 ticket->getCoordinator(), 0u, ticketToken);
}

std::uint32_t RenderingRuntimeBoundary::releaseRenderingExecution(
    std::uint64_t runtimeToken, std::uint64_t ticketToken, void* responseBytes,
    std::uint64_t responseCapacity) noexcept {
    const std::shared_ptr<RenderingRuntime> runtime = acquireRuntime(runtimeToken);
    if (runtime == nullptr) {
        return writeStaleRuntime(responseBytes, responseCapacity, runtimeToken,
                                 "releaseRenderingExecution");
    }
    const std::shared_ptr<ExecutionTicket> ticket = acquireTicket(ticketToken, runtimeToken);
    if (ticket == nullptr) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                    RenderingProtocol::m_operation_status_stale_handle,
                                    m_failure_phase_retirement, "releaseRenderingExecution",
                                    "execution ticket is stale or unknown");
    }
    ticket->getCoordinator().release();
    if (!RenderingRuntime::getTicketRegistry().releaseOwner(ticketToken, runtimeToken)) {
        return writeFailureResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                    RenderingProtocol::m_operation_status_stale_handle,
                                    m_failure_phase_retirement, "releaseRenderingExecution",
                                    "execution owner reference was already consumed");
    }
    RenderingRuntime::getTicketRegistry().collectUnreferenced();
    return writeSuccessResponse(responseBytes, responseCapacity, runtimeToken, 0u,
                                static_cast<std::uint32_t>(ExecutionState::RELEASED), 0u,
                                "releaseRenderingExecution", "ok", 0u);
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
