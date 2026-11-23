#pragma once

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one CommandStream16 record: a slice of the COMMAND_BYTES section.
 */
struct CommandStream {
    std::uint64_t m_command_blob_relative_offset = 0u;
    std::uint64_t m_byte_count = 0u;

    /**
     * @return bool Whether the slice is non-empty
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        return m_byte_count != 0u;
    }
};

} // namespace BarriEww::Rendering::Interoperability
