#pragma once

#include "BarriEww/Rendering/Interoperability/FrameResourceTable.hpp"
#include "BarriEww/Rendering/Interoperability/UploadPlan.hpp"

#include <cstddef>
#include <cstdint>
#include <expected>
#include <span>
#include <string_view>

namespace BarriEww {

/**
 * @note ThreadSafety: Owned by one runtime and used on the owner thread; one execution at a time.
 * Executes an upload plan against a published frame table. The production executor records into a
 * one-shot command buffer and waits on a fence; tests inject a fake executor to verify the realize
 * flow without a GPU.
 */
class UploadExecutor {
public:
    virtual ~UploadExecutor() = default;

    /**
     * @param UploadPlan& uploadPlan Plan to execute
     * @param std::span<const FrameResourceEntry> entries Frame table entries
     * @param std::span<const std::byte> dataBytes Owned payload bytes
     * @param std::uint64_t timeoutNanoseconds Bounded wait budget
     * @return std::expected<void, std::string_view> Success, or the first failing step
     */
    [[nodiscard]] virtual std::expected<void, std::string_view> execute(
        const Rendering::Interoperability::UploadPlan& uploadPlan,
        std::span<const Rendering::Interoperability::FrameResourceEntry> entries,
        std::span<const std::byte> dataBytes, std::uint64_t timeoutNanoseconds) = 0;
};

} // namespace BarriEww
