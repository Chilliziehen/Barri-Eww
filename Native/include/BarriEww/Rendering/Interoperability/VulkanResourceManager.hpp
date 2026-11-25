#pragma once

#include "BarriEww/Rendering/Interoperability/FrameResourceTable.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"
#include "BarriEww/Rendering/Interoperability/ResourceDriver.hpp"

#include <cstdint>
#include <expected>
#include <memory>
#include <string_view>
#include <utility>
#include <vector>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Owned by one runtime and used on its owner thread.
 * Realizes a validated realize request into physical backings through the attached driver: one
 * backing per requested resource, resolved entries with logical identity only, and a release path
 * that destroys exactly the backings this table created. Any allocation failure rolls back every
 * backing created so far.
 */
class VulkanResourceManager {
public:
    explicit VulkanResourceManager(ResourceDriver& driver) : m_driver(driver) {
    }

    /**
     * @note ThreadSafety: Owner thread; the driver must still be alive. Idempotent.
     * Destroys every backing that outlived the frames which used it. The owner calls this while
     * the driver is alive (the runtime does it on close), because the manager cannot know when the
     * driver dies.
     *
     * @return std::size_t Number of backings destroyed by this call
     */
    std::size_t releasePersistentBackings() noexcept;

    /**
     * @param RenderingResourceSections resources Validated resource sections
     * @return std::expected<std::shared_ptr<FrameResourceTable>, std::string_view> Published table
     *         candidate, or a stable reason after a full rollback
     */
    [[nodiscard]] std::expected<std::shared_ptr<FrameResourceTable>, std::string_view> realize(
        const RenderingResourceSections& resources);

    /**
     * @param RenderingResourceSections resources Validated resource sections
     * @param std::shared_ptr<const RenderingMaterialSections> materials Retained sections, or null
     * @param std::span<const std::byte> materialDataBytes DATA_BYTES of those sections
     * @return std::expected<std::shared_ptr<FrameResourceTable>, std::string_view> Published table
     *         candidate with the material sections attached
     */
    [[nodiscard]] std::expected<std::shared_ptr<FrameResourceTable>, std::string_view> realize(
        const RenderingResourceSections& resources,
        std::shared_ptr<const RenderingMaterialSections> materials,
        std::span<const std::byte> materialDataBytes);

    /**
     * @param FrameResourceTable& table Table whose backings are destroyed
     */
    void releaseTable(FrameResourceTable& table) noexcept;

private:
    /**
     * @note ThreadSafety: Owner thread only.
     * One backing whose identity outlives a single frame: a persistent or asset resource keeps the
     * same physical memory across executions, which is what lets a later frame load its contents.
     */
    struct StoredBacking {
        Foundation::ResourceHandle m_resource_handle;
        ResourceDriver::DriverBacking m_backing;
        std::uint64_t m_signature = 0u;
    };

    [[nodiscard]] StoredBacking* findStoredBacking(
        const Foundation::ResourceHandle& resourceHandle) noexcept;

    ResourceDriver& m_driver;
    std::uint64_t m_next_backing_identifier = 1u;
    std::uint64_t m_next_table_entry_identifier = 1u;
    std::vector<StoredBacking> m_stored_backings;
};

} // namespace BarriEww::Rendering::Interoperability
