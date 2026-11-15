package BarriEww.Core.CommandStream;

/**
 * @note ThreadSafety: Immutable constants only; fully thread-safe.
 * Backend-neutral buffer usage bits of the BufferHandleTable schema (v0.1), mirroring
 * the C++ side (CommandStreamBufferUsage.hpp). Entries carry an OR-mask of these; the
 * native loader maps them onto the concrete API's usage flags at creation time.
 */
public final class CommandStreamBufferUsage {

    public static final int m_transfer_source = 0x1;
    public static final int m_transfer_destination = 0x2;
    public static final int m_vertex = 0x4;
    public static final int m_index = 0x8;
    public static final int m_uniform = 0x10;
    public static final int m_storage = 0x20;
    public static final int m_indirect = 0x40;
    /** The buffer's device address may be queried and pushed (Vulkan: bufferDeviceAddress). */
    public static final int m_device_address = 0x80;

    /** OR-mask of every usage bit assigned in the v0.1 schema. */
    public static final int m_all_known_usage_flags = 0xFF;

    private CommandStreamBufferUsage() {
        // Constants holder; never instantiated.
    }
}
