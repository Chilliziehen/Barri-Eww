#pragma once

#include "BarriEww/Rendering/Interoperability/ExecutionCoordinator.hpp"

#include <cstdint>
#include <memory>
#include <utility>
#include <vector>

namespace BarriEww::Rendering::Interoperability {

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

private:
    std::unique_ptr<ExecutionBackend> m_backend;
    std::unique_ptr<ExecutionCoordinator> m_coordinator;
    Foundation::ExecutionIdentity m_identity;
};

} // namespace BarriEww::Rendering::Interoperability
