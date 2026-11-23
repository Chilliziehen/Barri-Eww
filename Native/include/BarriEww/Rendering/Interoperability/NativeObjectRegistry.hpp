#pragma once

#include <cstdint>
#include <expected>
#include <memory>
#include <mutex>
#include <string_view>
#include <utility>
#include <vector>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Every public method locks the registry mutex; returned shared_ptr values may
 * be used freely afterwards.
 * Process-level capacity registry of runtime, table, ticket and presentation objects. A token packs
 * the one-based slot index in the low 32 bits and the slot generation in the high 32 bits, so a
 * released and reused slot is never mistaken for its previous lifetime. Tokens are capabilities,
 * never addresses, and must not be persisted as asset identity.
 *
 * @tparam ObjectType Registered object type; the template parameter is deliberately a type, never a
 *         local variable name.
 */
template <typename ObjectType>
class NativeObjectRegistry {
public:
    static constexpr std::uint32_t m_maximum_slot_index = 0xFFFFFFFEu;
    static constexpr std::uint32_t m_maximum_generation = 0x7FFFFFFFu;

    /**
     * @param std::uint32_t capacity Maximum number of live slots
     */
    explicit NativeObjectRegistry(std::uint32_t capacity) : m_capacity(capacity) {
        m_entries.reserve(capacity);
    }

    /**
     * @param std::shared_ptr<ObjectType> object Object the registry keeps alive
     * @param std::uint64_t ownerRuntimeToken Runtime that owns the external reference; non-zero
     * @return std::expected<std::uint64_t, std::string_view> New token, or a stable reason
     */
    [[nodiscard]] std::expected<std::uint64_t, std::string_view> insert(
        std::shared_ptr<ObjectType> object, std::uint64_t ownerRuntimeToken) {
        if (object == nullptr || ownerRuntimeToken == 0u) {
            return std::unexpected("registry inserts need an object and an owner runtime");
        }
        const std::lock_guard<std::mutex> registryLock(m_registry_mutex);
        std::uint32_t slotIndex = 0u;
        if (!m_free_indices.empty()) {
            slotIndex = m_free_indices.back();
            m_free_indices.pop_back();
            Entry& entry = m_entries[slotIndex];
            entry.m_object = std::move(object);
            entry.m_owner_runtime_token = ownerRuntimeToken;
            entry.m_is_owner_reference_live = true;
            return encodeToken(slotIndex, entry.m_generation);
        }
        if (m_entries.size() >= m_capacity) {
            return std::unexpected("registry capacity is exhausted");
        }
        slotIndex = static_cast<std::uint32_t>(m_entries.size());
        Entry entry;
        entry.m_generation = 1u;
        entry.m_object = std::move(object);
        entry.m_owner_runtime_token = ownerRuntimeToken;
        entry.m_is_owner_reference_live = true;
        m_entries.push_back(std::move(entry));
        return encodeToken(slotIndex, m_entries.back().m_generation);
    }

    /**
     * @param std::uint64_t token Token to resolve
     * @param std::uint64_t expectedOwnerRuntimeToken Runtime that must own the token
     * @return std::expected<std::shared_ptr<ObjectType>, std::string_view> Live object, or a stable
     *         reason when the token is stale, quarantined or belongs to another runtime
     */
    [[nodiscard]] std::expected<std::shared_ptr<ObjectType>, std::string_view> acquire(
        std::uint64_t token, std::uint64_t expectedOwnerRuntimeToken) const {
        std::uint32_t slotIndex = 0u;
        std::uint32_t generation = 0u;
        if (!decodeToken(token, slotIndex, generation)) {
            return std::unexpected("token is outside the capability domain");
        }
        if (expectedOwnerRuntimeToken == 0u) {
            return std::unexpected("acquire needs the expected owner runtime");
        }
        const std::lock_guard<std::mutex> registryLock(m_registry_mutex);
        if (slotIndex >= m_entries.size()) {
            return std::unexpected("token names an unknown slot");
        }
        const Entry& entry = m_entries[slotIndex];
        if (entry.m_is_quarantined) {
            return std::unexpected("token belongs to a quarantined generation");
        }
        if (entry.m_generation != generation) {
            return std::unexpected("token generation is stale");
        }
        if (entry.m_object == nullptr || !entry.m_is_owner_reference_live) {
            return std::unexpected("token has no live owner reference");
        }
        if (entry.m_owner_runtime_token != expectedOwnerRuntimeToken) {
            return std::unexpected("token belongs to another runtime");
        }
        return entry.m_object;
    }

    /**
     * @param std::uint64_t token Token whose external owner reference is consumed
     * @param std::uint64_t expectedOwnerRuntimeToken Runtime that must own the token
     * @return bool Whether this call consumed the single owner reference
     */
    [[nodiscard]] bool releaseOwner(std::uint64_t token,
                                    std::uint64_t expectedOwnerRuntimeToken) {
        std::uint32_t slotIndex = 0u;
        std::uint32_t generation = 0u;
        if (!decodeToken(token, slotIndex, generation)) {
            return false;
        }
        const std::lock_guard<std::mutex> registryLock(m_registry_mutex);
        if (slotIndex >= m_entries.size()) {
            return false;
        }
        Entry& entry = m_entries[slotIndex];
        if (entry.m_is_quarantined || entry.m_generation != generation
            || entry.m_owner_runtime_token != expectedOwnerRuntimeToken
            || !entry.m_is_owner_reference_live) {
            return false;
        }
        entry.m_is_owner_reference_live = false;
        return true;
    }

    /**
     * @return std::size_t Number of live slots
     */
    [[nodiscard]] std::size_t size() const {
        const std::lock_guard<std::mutex> registryLock(m_registry_mutex);
        std::size_t liveSlotCount = 0u;
        for (const Entry& entry : m_entries) {
            if (entry.m_object != nullptr && !entry.m_is_quarantined) {
                ++liveSlotCount;
            }
        }
        return liveSlotCount;
    }

    /**
     * @note ThreadSafety: Locks the registry; runs on the owner thread.
     * Drops every entry whose object is only held by the registry and whose owner reference was
     * consumed, bumping its generation so old tokens stay stale.
     */
    void collectUnreferenced() {
        const std::lock_guard<std::mutex> registryLock(m_registry_mutex);
        for (std::uint32_t slotIndex = 0u; slotIndex < m_entries.size(); ++slotIndex) {
            Entry& entry = m_entries[slotIndex];
            if (entry.m_object == nullptr || entry.m_is_owner_reference_live
                || entry.m_is_quarantined) {
                continue;
            }
            if (entry.m_object.use_count() != 1L) {
                continue;
            }
            entry.m_object.reset();
            if (entry.m_generation >= m_maximum_generation) {
                entry.m_is_quarantined = true;
                continue;
            }
            ++entry.m_generation;
            m_free_indices.push_back(slotIndex);
        }
    }

    /**
     * @param std::uint64_t token Token whose slot generation is permanently quarantined
     * @return bool Whether the token named a live slot that is now quarantined
     */
    bool quarantineGeneration(std::uint64_t token) {
        std::uint32_t slotIndex = 0u;
        std::uint32_t generation = 0u;
        if (!decodeToken(token, slotIndex, generation)) {
            return false;
        }
        const std::lock_guard<std::mutex> registryLock(m_registry_mutex);
        if (slotIndex >= m_entries.size() || m_entries[slotIndex].m_generation != generation) {
            return false;
        }
        Entry& entry = m_entries[slotIndex];
        entry.m_object.reset();
        entry.m_is_owner_reference_live = false;
        entry.m_is_quarantined = true;
        return true;
    }

    /**
     * @param std::uint32_t slotIndex One-based slot decoded from a token
     * @param std::uint32_t generation Generation decoded from a token
     * @return std::uint64_t Packed token
     */
    [[nodiscard]] static constexpr std::uint64_t encodeToken(std::uint32_t slotIndex,
                                                            std::uint32_t generation) noexcept {
        return (static_cast<std::uint64_t>(generation) << 32u)
            | static_cast<std::uint64_t>(slotIndex + 1u);
    }

    /**
     * @param std::uint64_t token Token to split
     * @param std::uint32_t& slotIndex Receives the zero-based slot
     * @param std::uint32_t& generation Receives the generation
     * @return bool Whether the token is inside the capability domain
     */
    [[nodiscard]] static constexpr bool decodeToken(std::uint64_t token,
                                                    std::uint32_t& slotIndex,
                                                    std::uint32_t& generation) noexcept {
        const std::uint32_t lowWord = static_cast<std::uint32_t>(token & 0xFFFFFFFFu);
        const std::uint32_t highWord = static_cast<std::uint32_t>(token >> 32u);
        if (lowWord == 0u || highWord == 0u || highWord > m_maximum_generation) {
            return false;
        }
        slotIndex = lowWord - 1u;
        generation = highWord;
        return slotIndex <= m_maximum_slot_index;
    }

private:
    struct Entry {
        std::uint32_t m_generation = 1u;
        std::shared_ptr<ObjectType> m_object;
        std::uint64_t m_owner_runtime_token = 0u;
        bool m_is_owner_reference_live = false;
        bool m_is_quarantined = false;
    };

    std::vector<Entry> m_entries;
    std::vector<std::uint32_t> m_free_indices;
    mutable std::mutex m_registry_mutex;
    std::uint32_t m_capacity;
};

} // namespace BarriEww::Rendering::Interoperability
