#include "BarriEww/Rendering/Interoperability/ExecutionBackendFactory.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingProtocol.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRuntime.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRuntimeBoundary.hpp"

#include <catch2/catch_test_macros.hpp>

#include <array>
#include <cstddef>
#include <cstdint>
#include <fstream>
#include <memory>
#include <optional>
#include <span>
#include <string>
#include <vector>

using namespace BarriEww::Rendering;
using namespace BarriEww::Rendering::Interoperability;

namespace {

class FakeExecutionBackend final : public ExecutionBackend {
public:
    enum class FailurePoint : std::uint8_t {
        NONE = 0,
        RECORD = 1,
        SUBMIT_FIRST = 2,
        SUBMIT_SECOND = 3
    };

    explicit FakeExecutionBackend(FailurePoint failurePoint = FailurePoint::NONE)
        : m_failure_point(failurePoint) {
    }

    std::expected<void, std::string_view> record() override {
        if (m_failure_point == FailurePoint::RECORD) {
            return std::unexpected("fake record failure");
        }
        return std::expected<void, std::string_view>{};
    }

    std::expected<Foundation::CompletionToken, std::string_view> submit(
        std::uint64_t batchIdentifier, std::uint64_t receiptSequence) override {
        (void) batchIdentifier;
        const bool shouldFail = (m_failure_point == FailurePoint::SUBMIT_FIRST
                                     && receiptSequence == 1u)
            || (m_failure_point == FailurePoint::SUBMIT_SECOND && receiptSequence == 2u);
        if (shouldFail) {
            return std::unexpected("fake submit failure");
        }
        Foundation::CompletionToken token;
        token.m_device_generation = 7u;
        token.m_submission_sequence = receiptSequence;
        return token;
    }

    bool isComplete(const Foundation::CompletionToken& completionToken) const override {
        for (const std::uint64_t sequence : m_completed_sequences) {
            if (completionToken.m_submission_sequence == sequence) {
                return true;
            }
        }
        return false;
    }

    void completeAll() {
        m_completed_sequences = {1u, 2u, 3u};
    }

private:
    FailurePoint m_failure_point;
    std::vector<std::uint64_t> m_completed_sequences;
};

class FakeExecutionBackendFactory final : public ExecutionBackendFactory {
public:
    explicit FakeExecutionBackendFactory(
        FakeExecutionBackend::FailurePoint failurePoint = FakeExecutionBackend::FailurePoint::NONE)
        : m_failure_point(failurePoint) {
    }

    std::expected<std::unique_ptr<ExecutionBackend>, std::string_view> create(
        const ExecutionBackendCreateRequest& request) override {
        ++m_create_count;
        m_batch_identifiers = request.m_batch_identifiers;
        m_lastBackend = new FakeExecutionBackend(m_failure_point);
        return std::unique_ptr<ExecutionBackend>(m_lastBackend);
    }

    std::uint32_t m_create_count = 0u;
    std::vector<std::uint64_t> m_batch_identifiers;
    FakeExecutionBackend* m_lastBackend = nullptr;

private:
    FakeExecutionBackend::FailurePoint m_failure_point;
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

std::uint64_t createRuntime() {
    const std::vector<std::byte> createRequest = readFixture("RuntimeCreateRequestVersionOne.bin");
    std::array<std::byte, 1024> createResponseBuffer{};
    REQUIRE(RenderingRuntimeBoundary::createRenderingRuntime(
                createRequest.data(), createRequest.size(), createResponseBuffer.data(),
                createResponseBuffer.size())
            == RenderingProtocol::m_operation_status_success);
    return readUint64(std::span<const std::byte>(createResponseBuffer.data(),
                                                 createResponseBuffer.size()), 32u);
}

FakeExecutionBackendFactory* attachFactory(
    std::uint64_t runtimeToken,
    FakeExecutionBackend::FailurePoint failurePoint = FakeExecutionBackend::FailurePoint::NONE) {
    const auto runtime = RenderingRuntime::getRuntimeRegistry().acquire(
        runtimeToken, RenderingRuntime::m_library_owner_token);
    REQUIRE(runtime.has_value());
    auto* factory = new FakeExecutionBackendFactory(failurePoint);
    runtime.value()->attachExecutionBackendFactory(
        std::unique_ptr<ExecutionBackendFactory>(factory));
    return factory;
}

void destroyRuntime(std::uint64_t runtimeToken) {
    std::array<std::byte, 512> destroyResponseBuffer{};
    RenderingRuntimeBoundary::destroyRenderingRuntime(
        runtimeToken, destroyResponseBuffer.data(), destroyResponseBuffer.size());
}

std::uint32_t enqueue(std::uint64_t runtimeToken, std::vector<std::byte>& responseBuffer) {
    const std::vector<std::byte> enqueueRequest =
        readFixture("FrameEnqueueRequestVersionOne.bin");
    return RenderingRuntimeBoundary::enqueueRenderingFrame(
        runtimeToken, enqueueRequest.data(), enqueueRequest.size(), responseBuffer.data(),
        responseBuffer.size());
}

} // namespace

TEST_CASE("Boundary enqueues with a fake backend and closes the poll/submit loop") {
    const std::uint64_t runtimeToken = createRuntime();
    FakeExecutionBackendFactory* factory = attachFactory(runtimeToken);

    std::vector<std::byte> enqueueResponse(4096u, std::byte{0});
    REQUIRE(enqueue(runtimeToken, enqueueResponse)
            == RenderingProtocol::m_operation_status_success);
    const std::span<const std::byte> enqueueView(enqueueResponse.data(), enqueueResponse.size());
    const std::uint64_t ticketToken = readUint64(enqueueView, 40u);
    REQUIRE(ticketToken != 0u);
    REQUIRE(factory->m_create_count == 1u);
    REQUIRE(factory->m_batch_identifiers == std::vector<std::uint64_t>{200u});
    REQUIRE(readUint32(enqueueView, 76u) == static_cast<std::uint32_t>(ExecutionState::READY));

    std::vector<std::byte> submitResponse(4096u, std::byte{0});
    REQUIRE(RenderingRuntimeBoundary::submitReadyRenderingExecution(
                runtimeToken, ticketToken, 0u, submitResponse.data(), submitResponse.size())
            == RenderingProtocol::m_operation_status_success);
    const std::span<const std::byte> submitView(submitResponse.data(), submitResponse.size());
    REQUIRE(readUint32(submitView, 76u) == static_cast<std::uint32_t>(ExecutionState::SUBMITTED));
    const std::size_t receiptsOffset =
        findSectionPayloadOffset(submitView, RenderingProtocol::m_section_submission_receipts);
    REQUIRE(receiptsOffset != 0u);
    REQUIRE(readUint64(submitView, receiptsOffset) == 1u);
    REQUIRE(readUint64(submitView, receiptsOffset + 8u) == 200u);

    std::vector<std::byte> pollResponse(4096u, std::byte{0});
    REQUIRE(RenderingRuntimeBoundary::pollRenderingExecution(
                runtimeToken, ticketToken, 0u, pollResponse.data(), pollResponse.size())
            == RenderingProtocol::m_operation_status_success);
    REQUIRE(readUint32(std::span<const std::byte>(pollResponse.data(), pollResponse.size()), 76u)
            == static_cast<std::uint32_t>(ExecutionState::SUBMITTED));

    factory->m_lastBackend->completeAll();
    std::vector<std::byte> completedResponse(4096u, std::byte{0});
    REQUIRE(RenderingRuntimeBoundary::pollRenderingExecution(
                runtimeToken, ticketToken, 0u, completedResponse.data(),
                completedResponse.size())
            == RenderingProtocol::m_operation_status_success);
    REQUIRE(readUint32(std::span<const std::byte>(completedResponse.data(),
                                                  completedResponse.size()), 76u)
            == static_cast<std::uint32_t>(ExecutionState::COMPLETED));

    std::array<std::byte, 512> releaseResponseBuffer{};
    REQUIRE(RenderingRuntimeBoundary::releaseRenderingExecution(
                runtimeToken, ticketToken, releaseResponseBuffer.data(),
                releaseResponseBuffer.size())
            == RenderingProtocol::m_operation_status_success);
    std::array<std::byte, 512> secondReleaseBuffer{};
    REQUIRE(RenderingRuntimeBoundary::releaseRenderingExecution(
                runtimeToken, ticketToken, secondReleaseBuffer.data(), secondReleaseBuffer.size())
            == RenderingProtocol::m_operation_status_stale_handle);

    destroyRuntime(runtimeToken);
}

TEST_CASE("Boundary reports failures through the protocol without losing receipts") {
    SECTION("no backend factory") {
        const std::uint64_t runtimeToken = createRuntime();
        std::vector<std::byte> enqueueResponse(4096u, std::byte{0});
        REQUIRE(enqueue(runtimeToken, enqueueResponse)
                == RenderingProtocol::m_operation_status_operation_failed);
        destroyRuntime(runtimeToken);
    }
    SECTION("recording fails") {
        const std::uint64_t runtimeToken = createRuntime();
        FakeExecutionBackendFactory* factory =
            attachFactory(runtimeToken, FakeExecutionBackend::FailurePoint::RECORD);
        std::vector<std::byte> enqueueResponse(4096u, std::byte{0});
        REQUIRE(enqueue(runtimeToken, enqueueResponse)
                == RenderingProtocol::m_operation_status_operation_failed);
        const std::span<const std::byte> response(enqueueResponse.data(), enqueueResponse.size());
        REQUIRE(readUint64(response, 40u) == 0u);
        destroyRuntime(runtimeToken);
    }
    SECTION("submit before ready is NOT_READY") {
        const std::uint64_t runtimeToken = createRuntime();
        FakeExecutionBackendFactory* factory = attachFactory(runtimeToken);
        std::vector<std::byte> enqueueResponse(4096u, std::byte{0});
        REQUIRE(enqueue(runtimeToken, enqueueResponse)
                == RenderingProtocol::m_operation_status_success);
        const std::uint64_t ticketToken =
            readUint64(std::span<const std::byte>(enqueueResponse.data(),
                                                  enqueueResponse.size()), 40u);

        std::vector<std::byte> submitResponse(4096u, std::byte{0});
        REQUIRE(RenderingRuntimeBoundary::submitReadyRenderingExecution(
                    runtimeToken, ticketToken, 0u, submitResponse.data(), submitResponse.size())
                == RenderingProtocol::m_operation_status_success);
        std::vector<std::byte> secondSubmitResponse(4096u, std::byte{0});
        REQUIRE(RenderingRuntimeBoundary::submitReadyRenderingExecution(
                    runtimeToken, ticketToken, 0u, secondSubmitResponse.data(),
                    secondSubmitResponse.size())
                == RenderingProtocol::m_operation_status_not_ready);
        destroyRuntime(runtimeToken);
    }
    SECTION("unknown ticket is STALE_HANDLE") {
        const std::uint64_t runtimeToken = createRuntime();
        FakeExecutionBackendFactory* factory = attachFactory(runtimeToken);
        std::vector<std::byte> pollResponse(2048u, std::byte{0});
        REQUIRE(RenderingRuntimeBoundary::pollRenderingExecution(
                    runtimeToken, 0xDEADBEEFull, 0u, pollResponse.data(), pollResponse.size())
                == RenderingProtocol::m_operation_status_stale_handle);
        destroyRuntime(runtimeToken);
    }
}

TEST_CASE("Boundary cancel keeps receipts") {
    const std::uint64_t runtimeToken = createRuntime();
    FakeExecutionBackendFactory* factory = attachFactory(runtimeToken);
    std::vector<std::byte> enqueueResponse(4096u, std::byte{0});
    REQUIRE(enqueue(runtimeToken, enqueueResponse)
            == RenderingProtocol::m_operation_status_success);
    const std::uint64_t ticketToken =
        readUint64(std::span<const std::byte>(enqueueResponse.data(), enqueueResponse.size()), 40u);
    std::vector<std::byte> submitResponse(4096u, std::byte{0});
    REQUIRE(RenderingRuntimeBoundary::submitReadyRenderingExecution(
                runtimeToken, ticketToken, 0u, submitResponse.data(), submitResponse.size())
            == RenderingProtocol::m_operation_status_success);

    std::vector<std::byte> cancelResponse(4096u, std::byte{0});
    REQUIRE(RenderingRuntimeBoundary::cancelRenderingExecution(
                runtimeToken, ticketToken, cancelResponse.data(), cancelResponse.size())
            == RenderingProtocol::m_operation_status_success);
    const std::span<const std::byte> cancelView(cancelResponse.data(), cancelResponse.size());
    REQUIRE(readUint32(cancelView, 76u) == static_cast<std::uint32_t>(ExecutionState::CANCELLED));
    REQUIRE(findSectionPayloadOffset(cancelView,
                RenderingProtocol::m_section_submission_receipts) != 0u);
    destroyRuntime(runtimeToken);
}
