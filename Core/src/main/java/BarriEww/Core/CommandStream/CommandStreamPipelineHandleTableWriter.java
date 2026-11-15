package BarriEww.Core.CommandStream;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/**
 * @note ThreadSafety: Not thread-safe. One writer assembles one table on the single
 *       bake thread; never share an instance across threads.
 * Writes one PipelineHandleTable section (schema v0.1, mirrored by the native
 * CommandStreamPipelineHandleTableValidator): an 8-byte header (entryCount, zero
 * reserved flags) followed by fixed 16-byte entries {pipelineKindValue u32,
 * shaderModuleSlot u32, pushConstantByteSize u32, reservedFlags u32}. The v0.1
 * pipeline layout is push constants only (resources travel as buffer device
 * addresses, PushBufferDeviceAddress); the entry point is the fixed convention
 * "main". Whether shaderModuleSlot actually exists in the shader table is checked at
 * native materialization, where both tables first meet (ADR-0002 D5 layering).
 *
 * @warning MemoryOwnership: writeTo() borrows the caller's target segment
 *          (Arena-owned, §6.3); the writer never allocates or frees native memory.
 */
public final class CommandStreamPipelineHandleTableWriter {

    private static final ValueLayout.OfInt m_unaligned_little_endian_integer_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    /** Vulkan's guaranteed minimum for maxPushConstantsSize bounds the schema. */
    private static final int m_maximum_push_constant_byte_size = 128;

    /** One collected compute pipeline description. */
    private static final class PendingPipelineEntry {
        private final int m_shader_module_slot;
        private final int m_push_constant_byte_size;

        public PendingPipelineEntry(int shaderModuleSlot, int pushConstantByteSize) {
            m_shader_module_slot = shaderModuleSlot;
            m_push_constant_byte_size = pushConstantByteSize;
        }

        public int shaderModuleSlot() {
            return m_shader_module_slot;
        }

        public int pushConstantByteSize() {
            return m_push_constant_byte_size;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof PendingPipelineEntry otherValue)) {
                return false;
            }
            return java.util.Objects.equals(m_shader_module_slot, otherValue.m_shader_module_slot) && java.util.Objects.equals(m_push_constant_byte_size, otherValue.m_push_constant_byte_size);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(m_shader_module_slot, m_push_constant_byte_size);
        }

        @Override
        public String toString() {
            return "PendingPipelineEntry[" + "shaderModuleSlot=" + m_shader_module_slot + ", " + "pushConstantByteSize=" + m_push_constant_byte_size + "]";
        }
    }

    private final List<PendingPipelineEntry> m_pending_entries = new ArrayList<>();

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Registers one COMPUTE pipeline description and returns its slot number.
     *
     * @param int shaderModuleSlot Slot into the module's ShaderModuleTable; must be
     *        non-negative (existence is verified at native materialization)
     * @param int pushConstantByteSize Size of the push constant range at offset 0;
     *        must be a non-negative multiple of 4, at most 128 (0 means no range)
     * @return int The slot number streams use in BindComputePipeline
     * @throws IllegalArgumentException When any argument violates the schema rules
     */
    public int addComputePipeline(int shaderModuleSlot, int pushConstantByteSize) {
        if (shaderModuleSlot < 0) {
            throw new IllegalArgumentException(
                    "CommandStreamPipelineHandleTableWriter: negative shaderModuleSlot "
                            + shaderModuleSlot);
        }
        if (pushConstantByteSize < 0 || pushConstantByteSize % 4 != 0
                || pushConstantByteSize > m_maximum_push_constant_byte_size) {
            throw new IllegalArgumentException(
                    "CommandStreamPipelineHandleTableWriter: pushConstantByteSize "
                            + pushConstantByteSize
                            + " must be a multiple of 4 in [0, 128]");
        }
        m_pending_entries.add(new PendingPipelineEntry(shaderModuleSlot, pushConstantByteSize));
        return m_pending_entries.size() - 1;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * The exact byte size the next writeTo() will emit.
     *
     * @return long Header plus 16 bytes per entry; always a multiple of 8
     */
    public long requiredByteSize() {
        return 8L + 16L * m_pending_entries.size();
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Emits the complete table into targetSegment. The writer keeps no emission state,
     * so writeTo may be called again.
     *
     * @param MemorySegment targetSegment Destination; must be at least
     *        requiredByteSize() bytes
     * @return long The emitted byte size (equal to requiredByteSize())
     * @throws IllegalArgumentException When targetSegment is smaller than
     *         requiredByteSize()
     * @warning MemoryOwnership: targetSegment is borrowed; see the class note.
     */
    public long writeTo(MemorySegment targetSegment) {
        long totalByteSize = requiredByteSize();
        if (targetSegment.byteSize() < totalByteSize) {
            throw new IllegalArgumentException(
                    "CommandStreamPipelineHandleTableWriter: target segment holds "
                            + targetSegment.byteSize() + " bytes but the table needs "
                            + totalByteSize);
        }

        targetSegment.set(m_unaligned_little_endian_integer_layout, 0, m_pending_entries.size());
        targetSegment.set(m_unaligned_little_endian_integer_layout, 4, 0);

        long entryOffset = 8;
        for (PendingPipelineEntry pendingEntry : m_pending_entries) {
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset,
                    CommandStreamPipelineKind.COMPUTE.rawPipelineKindValue());
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset + 4,
                    pendingEntry.shaderModuleSlot());
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset + 8,
                    pendingEntry.pushConstantByteSize());
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset + 12, 0);
            entryOffset += 16;
        }
        return totalByteSize;
    }
}
