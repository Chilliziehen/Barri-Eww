package BarriEww.Core.Rendering.Interoperability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * @note ThreadSafety: JUnit creates a fresh instance per test method; no shared state.
 * Verifies the built-in composite modules are shipped and are real SPIR-V.
 */
class BuiltinCompositeShadersTests {

    /** SPIR-V magic number, little endian, as the first word of every module. */
    private static final long m_spirv_magic = 0x07230203L;

    private static long firstWord(byte[] moduleBytes) {
        return (moduleBytes[0] & 0xFFL) | (moduleBytes[1] & 0xFFL) << 8
                | (moduleBytes[2] & 0xFFL) << 16 | (moduleBytes[3] & 0xFFL) << 24;
    }

    @Test
    void bothModulesAreShippedAsSpirv() {
        byte[] vertexModule = BuiltinCompositeShaders.vertexModule();
        byte[] fragmentModule = BuiltinCompositeShaders.fragmentModule();

        assertEquals(m_spirv_magic, firstWord(vertexModule));
        assertEquals(m_spirv_magic, firstWord(fragmentModule));
        assertEquals(0, vertexModule.length % 4);
        assertEquals(0, fragmentModule.length % 4);
        assertTrue(vertexModule.length > 128);
        assertTrue(fragmentModule.length > 128);
    }

    @Test
    void missingResourceIsReportedInsteadOfReturningEmptyBytes() {
        assertThrows(IllegalStateException.class,
                () -> BuiltinCompositeShaders.readResource("BarriEww/Core/Shaders/Absent.spv"));
    }
}
