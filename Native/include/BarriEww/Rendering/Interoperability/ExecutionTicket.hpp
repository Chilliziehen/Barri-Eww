#pragma once

#include "BarriEww/Rendering/Interoperability/ExecutionCoordinator.hpp"
#include "BarriEww/Rendering/Interoperability/FrameResourceTable.hpp"

#include <cstddef>
#include <cstdint>
#include <memory>
#include <string>
#include <utility>
#include <vector>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Explicit readback request of one execution: the named output and the byte window inside it.
 */
struct FrameReadbackRequest {
    std::string m_output_name;
    std::uint64_t m_byte_offset = 0u;
    std::uint32_t m_byte_count = 0u;
};

/**
 * @note ThreadSafety: Owner thread only; the registry publishes it once recording succeeded.
 * One accepted execution. The ticket owns the backend before the coordinator, so the backend stays
 * alive while the coordinator references it; destruction order guarantees the coordinator goes
 * first.
 */
class ExecutionTicket {
public:
    ExecutionTicket(std::unique_ptr<ExecutionBackend> backend,
                    const Foundation::ExecutionIdentity& identity,
                    std::vector<std::uint64_t> batchIdentifiers, std::uint64_t ticketToken)
        : m_backend(std::move(backend)),
          m_coordinator(std::make_unique<ExecutionCoordinator>(
              ticketToken, identity, std::move(batchIdentifiers), *m_backend)),
          m_identity(identity) {
    }

    [[nodiscard]] ExecutionCoordinator& getCoordinator() const noexcept {
        return *m_coordinator;
    }

    [[nodiscard]] const Foundation::ExecutionIdentity& getIdentity() const noexcept {
        return m_identity;
    }

    /**
     * @note ThreadSafety: Owner thread, before the first poll.
     * The execution must keep its frame table to resolve a readback output after completion.
     *
     * @param std::shared_ptr<const FrameResourceTable> frameTable Frame table of this execution
     */
    void retainFrameTable(std::shared_ptr<const FrameResourceTable> frameTable) {
        m_frame_table = std::move(frameTable);
    }

    [[nodiscard]] const std::shared_ptr<const FrameResourceTable>& getFrameTable()
        const noexcept {
        return m_frame_table;
    }

    /**
     * @param FrameReadbackRequest request Validated readback request; declares the intent only
     */
    void setReadbackRequest(FrameReadbackRequest request) {
        m_readback_request = std::move(request);
    }

    [[nodiscard]] bool hasReadbackRequest() const noexcept {
        return m_readback_request.m_byte_count != 0u;
    }

    [[nodiscard]] const FrameReadbackRequest& getReadbackRequest() const noexcept {
        return m_readback_request;
    }

    /**
     * @param std::vector<std::byte> bytes Owned readback bytes
     */
    void storeReadbackBytes(std::vector<std::byte> bytes) {
        m_readback_bytes = std::move(bytes);
        m_readback_failure.clear();
        m_is_readback_fetched = true;
    }

    /**
     * @param std::string_view reason Stable reason readback could not run
     */
    void storeReadbackFailure(std::string_view reason) {
        m_readback_bytes.clear();
        m_readback_failure.assign(reason);
        m_is_readback_fetched = true;
    }

    [[nodiscard]] bool isReadbackFetched() const noexcept {
        return m_is_readback_fetched;
    }

    [[nodiscard]] const std::vector<std::byte>& getReadbackBytes() const noexcept {
        return m_readback_bytes;
    }

    [[nodiscard]] const std::string& getReadbackFailure() const noexcept {
        return m_readback_failure;
    }

private:
    std::unique_ptr<ExecutionBackend> m_backend;
    std::unique_ptr<ExecutionCoordinator> m_coordinator;
    Foundation::ExecutionIdentity m_identity;
    std::shared_ptr<const FrameResourceTable> m_frame_table;
    FrameReadbackRequest m_readback_request;
    std::vector<std::byte> m_readback_bytes;
    std::string m_readback_failure;
    bool m_is_readback_fetched = false;
};

} // namespace BarriEww::Rendering::Interoperability
