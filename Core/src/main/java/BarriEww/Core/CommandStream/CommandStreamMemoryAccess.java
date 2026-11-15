package BarriEww.Core.CommandStream;

/**
 * @note ThreadSafety: Immutable constants only; fully thread-safe.
 * Synchronization2 memory access bits used in barrier records (v0.1 subset, additive
 * later). Values mirror Vulkan's VK_ACCESS_2_* bits; see CommandStreamPipelineStage
 * for the legacy-mapping rationale.
 */
public final class CommandStreamMemoryAccess {

    public static final long m_indirect_command_read = 0x1L;
    public static final long m_shader_read = 0x20L;
    public static final long m_shader_write = 0x40L;
    public static final long m_color_attachment_write = 0x100L;
    public static final long m_transfer_read = 0x800L;
    public static final long m_transfer_write = 0x1000L;

    private CommandStreamMemoryAccess() {
        // Constants holder; never instantiated.
    }
}
