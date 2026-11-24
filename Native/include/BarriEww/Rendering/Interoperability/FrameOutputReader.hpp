#pragma once

#include "BarriEww/Rendering/Interoperability/FrameResourceTable.hpp"

#include <cstddef>
#include <cstdint>
#include <expected>
#include <string_view>
#include <vector>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Owned by one runtime and used on the owner thread; one read at a time.
 * Reads back one named output of a realized frame. The explicit TRANSFER readback pass of the graph
 * has already copied the image into the host-readable buffer, so a reader only has to map that
 * buffer and copy the requested window; an output that is not a host-readable buffer is reported
 * rather than silently copied from the wrong place.
 */
class FrameOutputReader {
public:
    virtual ~FrameOutputReader() = default;

    /**
     * @param FrameResourceTable& table Frame table that owns the output backings
     * @param FrameOutputEntry& output Named output to read
     * @param std::uint64_t byteOffset Offset inside the declared output range
     * @param std::uint32_t byteCount Bytes to copy; positive
     * @param std::uint64_t timeoutNanoseconds Bounded wait budget
     * @return std::expected<std::vector<std::byte>, std::string_view> Owned bytes, or a stable
     *         reason
     */
    [[nodiscard]] virtual std::expected<std::vector<std::byte>, std::string_view> read(
        const FrameResourceTable& table, const FrameOutputEntry& output,
        std::uint64_t byteOffset, std::uint32_t byteCount,
        std::uint64_t timeoutNanoseconds) = 0;
};

} // namespace BarriEww::Rendering::Interoperability
