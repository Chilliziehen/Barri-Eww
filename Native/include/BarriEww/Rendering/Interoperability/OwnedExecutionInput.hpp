#pragma once

#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"

#include <cstddef>
#include <expected>
#include <string_view>
#include <vector>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable after construction; safe to share across threads.
 * Validated enqueue request whose command bytes, table module bytes and identifiers are owned by
 * the Native side. The Java input arena may be closed immediately after the downcall returns.
 */
struct OwnedExecutionInput {
    RenderingEnqueueSections m_enqueue;
    std::vector<std::byte> m_command_bytes;
    std::vector<std::byte> m_table_module_bytes;
    std::vector<std::byte> m_identifiers;

    /**
     * @param RenderingRequestView request Decoded request envelope
     * @return std::expected<OwnedExecutionInput, std::string_view> Deep-copied input, or the first
     *         stable reason the sections are invalid
     */
    [[nodiscard]] static std::expected<OwnedExecutionInput, std::string_view> copyFrom(
        const RenderingRequestView& request) {
        const auto enqueue = RenderingRequestDecoder::decodeEnqueueSections(request);
        if (!enqueue.has_value()) {
            return std::unexpected(enqueue.error());
        }
        OwnedExecutionInput ownedInput;
        ownedInput.m_enqueue = enqueue.value();
        ownedInput.m_command_bytes.assign(ownedInput.m_enqueue.m_command_bytes.begin(),
                                          ownedInput.m_enqueue.m_command_bytes.end());
        ownedInput.m_table_module_bytes.assign(
            ownedInput.m_enqueue.m_table_module_bytes.begin(),
            ownedInput.m_enqueue.m_table_module_bytes.end());
        ownedInput.m_identifiers.assign(ownedInput.m_enqueue.m_identifiers.begin(),
                                        ownedInput.m_enqueue.m_identifiers.end());
        ownedInput.m_enqueue.m_command_bytes =
            std::span<const std::byte>(ownedInput.m_command_bytes.data(),
                                       ownedInput.m_command_bytes.size());
        ownedInput.m_enqueue.m_table_module_bytes =
            std::span<const std::byte>(ownedInput.m_table_module_bytes.data(),
                                       ownedInput.m_table_module_bytes.size());
        ownedInput.m_enqueue.m_identifiers =
            std::span<const std::byte>(ownedInput.m_identifiers.data(),
                                       ownedInput.m_identifiers.size());
        return ownedInput;
    }
};

} // namespace BarriEww::Rendering::Interoperability
