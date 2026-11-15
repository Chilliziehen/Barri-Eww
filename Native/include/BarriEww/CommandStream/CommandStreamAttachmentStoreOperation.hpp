#pragma once

#include <cstdint>

namespace BarriEww {

/**
 * @note ThreadSafety: Enumerations and the constexpr predicate below are stateless and
 *       fully thread-safe.
 * @brief Backend-neutral attachment store operations of the RenderingTemplateTable
 *        schema (v0.1). The recorder maps them onto the concrete API (Vulkan:
 *        VkAttachmentStoreOp). Store keeps the rendered contents; DontCare may discard
 *        them.
 */
enum class CommandStreamAttachmentStoreOperation : std::uint32_t {
    Store = 0,
    DontCare = 1,
};

/**
 * @note ThreadSafety: Thread-safe (pure constant expression).
 * @brief Whether the raw value names an assigned store operation.
 * @param rawStoreOperationValue The raw store operation value read from an attachment record.
 * @return bool True when the value is assigned in the v0.1 schema.
 */
[[nodiscard]] constexpr bool
isAssignedCommandStreamAttachmentStoreOperation(std::uint32_t rawStoreOperationValue) noexcept {
    return rawStoreOperationValue <= 1u;
}

} // namespace BarriEww
