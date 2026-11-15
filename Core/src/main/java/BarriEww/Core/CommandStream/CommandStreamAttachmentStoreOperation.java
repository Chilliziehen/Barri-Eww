package BarriEww.Core.CommandStream;

/**
 * @note ThreadSafety: Enum constants are immutable; fully thread-safe.
 * Backend-neutral attachment store operations of the RenderingTemplateTable schema
 * (v0.1), mirroring the C++ side (CommandStreamAttachmentStoreOperation.hpp). The native
 * recorder maps them onto the concrete API's store operation.
 */
public enum CommandStreamAttachmentStoreOperation {
    STORE(0),
    DONT_CARE(1);

    private final int m_raw_store_op_value;

    CommandStreamAttachmentStoreOperation(int rawStoreOperationValue) {
        this.m_raw_store_op_value = rawStoreOperationValue;
    }

    /**
     * @note ThreadSafety: Thread-safe (immutable value read).
     * The raw 32-bit store operation value as written on the wire.
     *
     * @return int The store operation value
     */
    public int rawStoreOperationValue() {
        return m_raw_store_op_value;
    }
}
