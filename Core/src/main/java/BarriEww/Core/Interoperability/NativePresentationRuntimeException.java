package BarriEww.Core.Interoperability;

/**
 * @note ThreadSafety: Immutable checked exception; safe to inspect from any thread.
 * Reports an operation-level failure of the Native presentation runtime FFM boundary
 * (invalid argument, unsupported surface, Vulkan failure or contained internal failure).
 */
public final class NativePresentationRuntimeException extends Exception {
    private final String m_native_symbol_name;
    private final int m_operation_result_code;
    private final int m_vulkan_result;

    /**
     * Creates an operation-level presentation runtime failure.
     *
     * @param String message Human-readable failure description
     * @param String nativeSymbolName Invoked Version 1 native symbol
     * @param int operationResultCode Native operation result value
     * @param int vulkanResult Raw VkResult where a Vulkan call was involved, otherwise 0
     */
    public NativePresentationRuntimeException(String message, String nativeSymbolName,
                                              int operationResultCode, int vulkanResult) {
        super(message);
        m_native_symbol_name = nativeSymbolName;
        m_operation_result_code = operationResultCode;
        m_vulkan_result = vulkanResult;
    }

    /** Returns the invoked Version 1 native symbol name. */
    public String nativeSymbolName() {
        return m_native_symbol_name;
    }

    /** Returns the native operation result value. */
    public int operationResultCode() {
        return m_operation_result_code;
    }

    /** Returns the raw VkResult, or 0 when no Vulkan call was involved. */
    public int vulkanResult() {
        return m_vulkan_result;
    }
}
