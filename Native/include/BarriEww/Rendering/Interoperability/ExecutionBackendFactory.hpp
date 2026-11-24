#pragma once

#include "BarriEww/Rendering/Interoperability/ExecutionCoordinator.hpp"

#include <cstdint>
#include <expected>
#include <memory>
#include <string_view>
#include <vector>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Installed once per runtime; create runs on the owner thread.
 * Creates the backend that records and submits one execution. The production factory wraps the
 * Vulkan command path; tests install a fake factory to drive the whole enqueue/poll/submit protocol
 * without a GPU.
 */
class ExecutionBackendFactory {
public:
    virtual ~ExecutionBackendFactory() = default;

    /**
     * @param std::vector<std::uint64_t> batchIdentifiers Batches of this execution
     * @return std::expected<std::unique_ptr<ExecutionBackend>, std::string_view> Backend, or a
     *         stable reason when this runtime cannot execute
     */
    [[nodiscard]] virtual std::expected<std::unique_ptr<ExecutionBackend>, std::string_view>
    create(std::vector<std::uint64_t> batchIdentifiers) = 0;
};

} // namespace BarriEww::Rendering::Interoperability
