#pragma once

#include <cstdint>
#include <expected>
#include <string_view>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Implementations are owned by one runtime and used on its owner thread.
 * Backend seam of the resource manager: it creates and destroys physical backings. The Vulkan
 * driver returns real device objects; tests inject a fake driver to observe allocation order and
 * inject failures without a GPU.
 */
class ResourceDriver {
public:
    virtual ~ResourceDriver() = default;

    /**
     * @param std::uint64_t byteSize Buffer size in bytes; positive
     * @param std::uint64_t alignment Required alignment; power of two
     * @param std::uint64_t usageMask Neutral usage mask of the buffer
     * @param std::uint32_t memoryKind Neutral memory placement code
     * @return std::expected<DriverBacking, std::string_view> Allocated backing identity
     */
    struct BufferAllocationRequest {
        std::uint64_t m_byte_size = 0u;
        std::uint64_t m_alignment = 0u;
        std::uint64_t m_usage_mask = 0u;
        std::uint32_t m_memory_kind = 0u;
    };

    /**
     * @note ThreadSafety: Immutable value; safe to share across threads.
     * Identity the driver assigned to one physical backing.
     */
    struct DriverBacking {
        std::uint64_t m_backing_identifier = 0u;
        std::uint64_t m_backing_generation = 0u;
        std::uint64_t m_capability_mask = 0u;
    };

    /**
     * @note ThreadSafety: Immutable value; safe to share across threads.
     * Neutral image description handed to the driver; the driver maps it to a backend format.
     */
    struct ImageAllocationRequest {
        std::uint32_t m_format = 0u;
        std::uint32_t m_width = 0u;
        std::uint32_t m_height = 0u;
        std::uint32_t m_depth = 0u;
        std::uint32_t m_mipmap_level_count = 0u;
        std::uint32_t m_layer_count = 0u;
        std::uint32_t m_sample_count = 0u;
        std::uint32_t m_dimension = 0u;
        std::uint64_t m_usage_mask = 0u;
    };

    [[nodiscard]] virtual std::expected<DriverBacking, std::string_view> createBuffer(
        const BufferAllocationRequest& request) = 0;

    [[nodiscard]] virtual std::expected<DriverBacking, std::string_view> createImage(
        const ImageAllocationRequest& request) = 0;

    /**
     * @param std::uint64_t backingIdentifier Backing to destroy
     */
    virtual void destroyBacking(std::uint64_t backingIdentifier) noexcept = 0;
};

} // namespace BarriEww::Rendering::Interoperability
