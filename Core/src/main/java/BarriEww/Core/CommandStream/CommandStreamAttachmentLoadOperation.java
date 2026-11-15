package BarriEww.Core.CommandStream;

/**
 * @note ThreadSafety: Enum constants are immutable; fully thread-safe.
 * Backend-neutral attachment load operations of the RenderingTemplateTable schema
 * (v0.1), mirroring the C++ side (CommandStreamAttachmentLoadOperation.hpp). The native
 * recorder maps them onto the concrete API's load operation.
 */
public enum CommandStreamAttachmentLoadOperation {
    LOAD(0),
    CLEAR(1),
    DONT_CARE(2);

    private final int m_raw_load_op_value;

    CommandStreamAttachmentLoadOperation(int rawLoadOperationValue) {
        this.m_raw_load_op_value = rawLoadOperationValue;
    }

    /**
     * @note ThreadSafety: Thread-safe (immutable value read).
     * The raw 32-bit load operation value as written on the wire.
     *
     * @return int The load operation value
     */
    public int rawLoadOperationValue() {
        return m_raw_load_op_value;
    }
}
