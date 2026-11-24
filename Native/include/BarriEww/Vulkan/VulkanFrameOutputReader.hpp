#pragma once

#include "BarriEww/Rendering/Interoperability/FrameOutputReader.hpp"
#include "BarriEww/Vulkan/VulkanBackingAccess.hpp"
#include "BarriEww/Vulkan/VulkanCommandBackend.hpp"
#include "BarriEww/Vulkan/VulkanUploadBackend.hpp"

#include <cstdint>
#include <expected>
#include <string_view>
#include <vector>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Owned by one runtime and used on the owner thread; the device, the backing
 * access and the command/upload backends must outlive it.
 * Production reader of a named frame output. A buffer output is mapped directly; an image output is
 * copied into a host-visible staging allocation on the graphics queue, because the readback step is
 * exactly where an exported image becomes host bytes. The caller always receives owned bytes, never
 * a mapped address.
 */
class VulkanFrameOutputReader final
    : public Rendering::Interoperability::FrameOutputReader {
public:
    /**
     * @param VkDevice logicalDevice Borrowed device that owns the backings
     * @param const VulkanBackingAccess& backingAccess Backing lookup of the frame tables
     * @param VulkanCommandBackend& commandBackend Backend used for the readback submission
     * @param VulkanUploadBackend& uploadBackend Backend that provides the staging allocation
     * @param VkQueue queue Queue that executes the readback copy
     * @param std::uint32_t queueFamilyIndex Family index of that queue
     */
    VulkanFrameOutputReader(VkDevice logicalDevice, const VulkanBackingAccess& backingAccess,
                            VulkanCommandBackend& commandBackend,
                            VulkanUploadBackend& uploadBackend, VkQueue queue,
                            std::uint32_t queueFamilyIndex);

    [[nodiscard]] std::expected<std::vector<std::byte>, std::string_view> read(
        const Rendering::Interoperability::FrameResourceTable& table,
        const Rendering::Interoperability::FrameOutputEntry& output, std::uint64_t byteOffset,
        std::uint32_t byteCount, std::uint64_t timeoutNanoseconds) override;

private:
    [[nodiscard]] std::expected<std::vector<std::byte>, std::string_view> readBuffer(
        const Rendering::Interoperability::FrameOutputEntry& output,
        const Rendering::Interoperability::FrameResourceEntry& entry, std::uint64_t byteOffset,
        std::uint32_t byteCount);

    [[nodiscard]] std::expected<std::vector<std::byte>, std::string_view> readImage(
        const Rendering::Interoperability::FrameOutputEntry& output,
        const Rendering::Interoperability::FrameResourceEntry& entry, std::uint64_t byteOffset,
        std::uint32_t byteCount, std::uint64_t timeoutNanoseconds);

    VkDevice m_logical_device;
    const VulkanBackingAccess& m_backing_access;
    VulkanCommandBackend& m_command_backend;
    VulkanUploadBackend& m_upload_backend;
    VkQueue m_queue;
    std::uint32_t m_queue_family_index;
};

} // namespace BarriEww
