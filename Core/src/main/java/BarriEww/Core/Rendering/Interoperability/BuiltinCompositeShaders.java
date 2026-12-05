package BarriEww.Core.Rendering.Interoperability;

import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;

/**
 * @note ThreadSafety: Stateless; every call reads the class-path resource anew.
 * Built-in SPIR-V modules of the composite draw: a viewport-covering triangle that passes the
 * fragment UV, and a fragment module that samples the host frame and writes it back unchanged.
 * Reading through the host target's view format and writing into the surface's attachment format
 * is what reorders the bytes a BGRA surface needs from an RGBA host target; the shader must not
 * swap the channels again.
 */
public final class BuiltinCompositeShaders {
    /** Class-path resource of the vertex module. */
    public static final String m_vertex_resource_name =
            "BarriEww/Core/Shaders/FullscreenTriangleUv.vert.spv";
    /** Class-path resource of the fragment module. */
    public static final String m_fragment_resource_name =
            "BarriEww/Core/Shaders/SampledComposite.frag.spv";

    private BuiltinCompositeShaders() {
    }

    /**
     * @return byte[] Vertex SPIR-V module
     * @throws IllegalStateException When the module is missing from the class path
     */
    public static byte[] vertexModule() {
        return readResource(m_vertex_resource_name);
    }

    /**
     * @return byte[] Fragment SPIR-V module
     * @throws IllegalStateException When the module is missing from the class path
     */
    public static byte[] fragmentModule() {
        return readResource(m_fragment_resource_name);
    }

    /**
     * @param String resourceName Class-path resource of one SPIR-V module
     * @return byte[] Its bytes
     * @throws IllegalStateException When the resource is absent or empty
     */
    static byte[] readResource(String resourceName) {
        Objects.requireNonNull(resourceName, "resourceName");
        try (InputStream resourceStream = BuiltinCompositeShaders.class.getClassLoader()
                .getResourceAsStream(resourceName)) {
            if (resourceStream == null) {
                throw new IllegalStateException(
                        "built-in shader resource is missing: " + resourceName);
            }
            byte[] moduleBytes = resourceStream.readAllBytes();
            if (moduleBytes.length == 0) {
                throw new IllegalStateException(
                        "built-in shader resource is empty: " + resourceName);
            }
            return moduleBytes;
        } catch (IOException readFailure) {
            throw new IllegalStateException(
                    "built-in shader resource could not be read: " + resourceName, readFailure);
        }
    }
}
