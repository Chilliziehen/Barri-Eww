#pragma once

#include <cstdint>
#include <optional>

namespace BarriEww::Rendering::Graph {

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Logical work kind of one pass. Values are explicit protocol codes.
 */
enum class PassExecutionDomain : std::uint8_t {
    GRAPHICS = 1,
    COMPUTE = 2,
    TRANSFER = 3
};

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Load behaviour of one attachment slot on scope entry.
 */
enum class AttachmentLoadPolicy : std::uint8_t {
    LOAD = 1,
    CLEAR = 2,
    DISCARD = 3
};

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Whether results of one resource stay readable after the pass.
 */
enum class ResourceStorePolicy : std::uint8_t {
    STORE = 1,
    DISCARD = 2
};

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * How much of a declared range a writer is guaranteed to define.
 */
enum class WriteCoverage : std::uint8_t {
    FULL_RANGE = 1,
    PRESERVE_UNWRITTEN = 2,
    NO_DEFINED_CONTENT = 3
};

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Initialization a pass declares for the ranges it writes.
 */
enum class InitializationAction : std::uint8_t {
    NONE = 1,
    CLEAR = 2,
    DISCARD = 3
};

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Hazard bits covered by one synchronization requirement.
 */
enum class HazardKind : std::uint8_t {
    READ_AFTER_WRITE = 1,
    WRITE_AFTER_READ = 2,
    WRITE_AFTER_WRITE = 4,
    STATE_TRANSITION = 8,
    EXTERNAL_ENTRY = 16,
    OUTPUT_EXIT = 32
};

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Hand-off kind of one graph output declaration.
 */
enum class GraphOutputKind : std::uint8_t {
    PRESENTATION = 1,
    PERSISTENT = 2,
    READBACK = 3,
    EXTERNAL_EXPORT = 4
};

/** Union of every defined hazard bit. */
inline constexpr std::uint32_t m_all_hazard_bits =
    static_cast<std::uint32_t>(HazardKind::READ_AFTER_WRITE)
    | static_cast<std::uint32_t>(HazardKind::WRITE_AFTER_READ)
    | static_cast<std::uint32_t>(HazardKind::WRITE_AFTER_WRITE)
    | static_cast<std::uint32_t>(HazardKind::STATE_TRANSITION)
    | static_cast<std::uint32_t>(HazardKind::EXTERNAL_ENTRY)
    | static_cast<std::uint32_t>(HazardKind::OUTPUT_EXIT);

/** Flag bit of a planned pass with side effects outside the graph. */
inline constexpr std::uint32_t m_planned_pass_flag_side_effect = 1u;
/** Flag bit of a planned pass whose output must stay retained. */
inline constexpr std::uint32_t m_planned_pass_flag_retained_output = 2u;
/** Flag bit of a read-only depth/stencil attachment. */
inline constexpr std::uint32_t m_attachment_flag_read_only = 1u;
/** Flag bit of a lifetime whose backing belongs to the host. */
inline constexpr std::uint32_t m_lifetime_flag_externally_owned = 1u;
/** Flag bit of a lifetime exported as a graph output. */
inline constexpr std::uint32_t m_lifetime_flag_exported = 2u;

/**
 * @param std::uint32_t protocolCode Wire value decoded from a request
 * @return std::optional<PassExecutionDomain> Matching domain, or nullopt when unknown
 */
[[nodiscard]] constexpr std::optional<PassExecutionDomain> passExecutionDomainFromProtocolCode(
    std::uint32_t protocolCode) noexcept {
    switch (protocolCode) {
        case 1: return PassExecutionDomain::GRAPHICS;
        case 2: return PassExecutionDomain::COMPUTE;
        case 3: return PassExecutionDomain::TRANSFER;
        default: return std::nullopt;
    }
}

/**
 * @param std::uint32_t protocolCode Wire value decoded from a request
 * @return std::optional<AttachmentLoadPolicy> Matching policy, or nullopt when unknown
 */
[[nodiscard]] constexpr std::optional<AttachmentLoadPolicy> attachmentLoadPolicyFromProtocolCode(
    std::uint32_t protocolCode) noexcept {
    switch (protocolCode) {
        case 1: return AttachmentLoadPolicy::LOAD;
        case 2: return AttachmentLoadPolicy::CLEAR;
        case 3: return AttachmentLoadPolicy::DISCARD;
        default: return std::nullopt;
    }
}

/**
 * @param std::uint32_t protocolCode Wire value decoded from a request
 * @return std::optional<ResourceStorePolicy> Matching policy, or nullopt when unknown
 */
[[nodiscard]] constexpr std::optional<ResourceStorePolicy> resourceStorePolicyFromProtocolCode(
    std::uint32_t protocolCode) noexcept {
    switch (protocolCode) {
        case 1: return ResourceStorePolicy::STORE;
        case 2: return ResourceStorePolicy::DISCARD;
        default: return std::nullopt;
    }
}

/**
 * @param std::uint32_t protocolCode Wire value decoded from a request
 * @return std::optional<WriteCoverage> Matching coverage, or nullopt when unknown
 */
[[nodiscard]] constexpr std::optional<WriteCoverage> writeCoverageFromProtocolCode(
    std::uint32_t protocolCode) noexcept {
    switch (protocolCode) {
        case 1: return WriteCoverage::FULL_RANGE;
        case 2: return WriteCoverage::PRESERVE_UNWRITTEN;
        case 3: return WriteCoverage::NO_DEFINED_CONTENT;
        default: return std::nullopt;
    }
}

/**
 * @param std::uint32_t protocolCode Wire value decoded from a request
 * @return std::optional<InitializationAction> Matching action, or nullopt when unknown
 */
[[nodiscard]] constexpr std::optional<InitializationAction>
initializationActionFromProtocolCode(std::uint32_t protocolCode) noexcept {
    switch (protocolCode) {
        case 1: return InitializationAction::NONE;
        case 2: return InitializationAction::CLEAR;
        case 3: return InitializationAction::DISCARD;
        default: return std::nullopt;
    }
}

/**
 * @param std::uint32_t protocolCode Wire value decoded from a request
 * @return std::optional<GraphOutputKind> Matching kind, or nullopt when unknown
 */
[[nodiscard]] constexpr std::optional<GraphOutputKind> graphOutputKindFromProtocolCode(
    std::uint32_t protocolCode) noexcept {
    switch (protocolCode) {
        case 1: return GraphOutputKind::PRESENTATION;
        case 2: return GraphOutputKind::PERSISTENT;
        case 3: return GraphOutputKind::READBACK;
        case 4: return GraphOutputKind::EXTERNAL_EXPORT;
        default: return std::nullopt;
    }
}

} // namespace BarriEww::Rendering::Graph
