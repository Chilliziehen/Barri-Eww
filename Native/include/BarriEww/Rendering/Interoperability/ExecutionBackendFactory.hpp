#pragma once

#include "BarriEww/Rendering/Interoperability/ExecutionCoordinator.hpp"

#include <cstdint>
#include <expected>
#include <memory>
#include <string_view>
#include <vector>

#include "BarriEww/Rendering/Interoperability/FrameResourceTable.hpp"

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Everything the factory may need: the batch identifiers, plus the realized frame table and the
 * enqueue sections when the caller has them. Null pointers mean the dependency is absent, which the
 * backend reports instead of recording nothing.
 */
struct ExecutionBackendCreateRequest {
    std::vector<std::uint64_t> m_batch_identifiers;
    std::shared_ptr<const FrameResourceTable> m_frame_table;
    std::shared_ptr<const RenderingEnqueueSections> m_enqueue;
};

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
     * @param ExecutionBackendCreateRequest& request Batches and optional frame/enqueue records
     * @return std::expected<std::unique_ptr<ExecutionBackend>, std::string_view> Backend, or a
     *         stable reason when this runtime cannot execute
     */
    [[nodiscard]] virtual std::expected<std::unique_ptr<ExecutionBackend>, std::string_view>
    create(const ExecutionBackendCreateRequest& request) = 0;
};

} // namespace BarriEww::Rendering::Interoperability
