#pragma once

#include "BarriEww/Rendering/Interoperability/FrameOutputReader.hpp"
#include "BarriEww/Vulkan/VulkanBackingAccess.hpp"

#include <cstdint>
#include <expected>
#include <string_view>
#include <vector>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Owned by one runtime and used on the owner thread; the device and the backing
 * access must outlive it.
 * Production reader of a named buffer output. It maps the backing memory of that buffer, flushes
 * the range (a no-op on coherent memory), copies the requested window and unmaps, so the caller
 * receives owned bytes and never a mapped address.
 */
class VulkanFrameOutputReader final
    : public Rendering::Interoperability::FrameOutputReader {
public:
    /**
     * @param VkDevice logicalDevice Borrowed device that owns the backings
     * @param const VulkanBackingAccess& backingAccess Backing lookup of the frame tables
     */
    VulkanFrameOutputReader(VkDevice logicalDevice, const VulkanBackingAccess& backingAccess);

    [[nodiscard]] std::expected<std::vector<std::byte>, std::string_view> read(
        const Rendering::Interoperability::FrameResourceTable& table,
        const Rendering::Interoperability::FrameOutputEntry& output, std::uint64_t byteOffset,
        std::uint32_t byteCount, std::uint64_t timeoutNanoseconds) override;

private:
    VkDevice m_logical_device;
    const VulkanBackingAccess& m_backing_access;
};

} // namespace BarriEww
