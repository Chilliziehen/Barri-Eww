package BarriEww.Core.Interoperability;

import java.nio.file.Path;

/**
 * @note ThreadSafety: Immutable checked exception; safe to inspect from any thread.
 * Reports failure to load the explicit Native FFM library or resolve its Version 1 symbol.
 */
public final class NativeLibraryLoadingException extends Exception {
    private final Path m_native_library_path;
    private final String m_native_symbol_name;

    /**
     * Creates a checked library-loading failure with complete lookup context.
     *
     * @param String message Human-readable failure description
     * @param Path nativeLibraryPath Absolute native shared-library path
     * @param String nativeSymbolName Required Version 1 symbol name
     * @param Throwable cause Underlying FFM loading or lookup failure
     */
    public NativeLibraryLoadingException(String message, Path nativeLibraryPath,
                                         String nativeSymbolName, Throwable cause) {
        super(message, cause);
        m_native_library_path = nativeLibraryPath;
        m_native_symbol_name = nativeSymbolName;
    }

    /** Returns the absolute native shared-library path. */
    public Path nativeLibraryPath() {
        return m_native_library_path;
    }

    /** Returns the required Version 1 native symbol name. */
    public String nativeSymbolName() {
        return m_native_symbol_name;
    }
}
