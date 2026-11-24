#pragma once

#include "BarriEww/Rendering/Interoperability/FrameResourceTable.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"
#include "BarriEww/Rendering/Interoperability/ResourceDriver.hpp"

#include <cstdint>
#include <expected>
#include <memory>
#include <string_view>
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
    ResourceDriver& m_driver;
    std::uint64_t m_next_backing_identifier = 1u;
    std::uint64_t m_next_table_entry_identifier = 1u;
};

} // namespace BarriEww::Rendering::Interoperability
