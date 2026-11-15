#pragma once

#include <cstddef>
#include <cstdint>

namespace BarriEww {

/**
 * @note ThreadSafety: Plain value type; no internal synchronization.
 * @brief One 16-byte PipelineHandleTable entry (schema v0.1, compute pipelines). The
 *        entry point is the fixed convention "main" (our compiler emits it), and the
 *        v0.1 pipeline layout is push constants only — resources are reached through
 *        buffer device addresses pushed at record time (PushBufferDeviceAddress) or,
 *        later, the bindless heap; classic per-pipeline descriptor set layouts are
 *        deliberately absent. Layout is the wire format, pinned below (ADR-0002 D1).
 */
struct CommandStreamPipelineHandleTableEntry {
    std::uint32_t m_pipelineKindValue;
    std::uint32_t m_shaderModuleSlot;
    std::uint32_t m_pushConstantByteSize;
    std::uint32_t m_reservedFlags;
};

static_assert(sizeof(CommandStreamPipelineHandleTableEntry) == 16u,
              "PipelineHandleTable entries must be exactly 16 bytes (schema v0.1)");
static_assert(offsetof(CommandStreamPipelineHandleTableEntry, m_shaderModuleSlot) == 4u);
static_assert(offsetof(CommandStreamPipelineHandleTableEntry, m_pushConstantByteSize) == 8u);
static_assert(offsetof(CommandStreamPipelineHandleTableEntry, m_reservedFlags) == 12u);

} // namespace BarriEww
