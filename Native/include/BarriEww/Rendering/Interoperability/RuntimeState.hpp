#pragma once

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Lifecycle of one rendering runtime. Every transition is serialized by the runtime state mutex,
 * and DEVICE_LOST is terminal for submission but still allows a bounded cleanup.
 */
enum class RuntimeState : std::uint8_t {
    OPEN = 1,
    DRAINING = 2,
    DEVICE_LOST = 3,
    CLOSED = 4
};

} // namespace BarriEww::Rendering::Interoperability
