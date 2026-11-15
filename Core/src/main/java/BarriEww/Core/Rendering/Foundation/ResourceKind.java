package BarriEww.Core.Rendering.Foundation;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Logical resource kinds addressable by the render graph. Shader assets are CPU-side assets and
 * are not graph leaves; acceleration structures receive their own kind when ray tracing lands.
 */
public enum ResourceKind {
    IMAGE(1),
    BUFFER(2),
    MATERIAL(3),
    MESH(4);

    private final int m_protocol_code;

    ResourceKind(int protocolCode) {
        m_protocol_code = protocolCode;
    }

    /**
     * @return int Explicit protocol value of this kind; never derived from ordinal order
     */
    public int getProtocolCode() {
        return m_protocol_code;
    }

    /**
     * @param int protocolCode Wire value decoded from a request or a native status
     * @return ResourceKind Matching kind
     * @throws IllegalArgumentException When the protocol code is unknown to this build
     */
    public static ResourceKind fromProtocolCode(int protocolCode) {
        return switch (protocolCode) {
            case 1 -> IMAGE;
            case 2 -> BUFFER;
            case 3 -> MATERIAL;
            case 4 -> MESH;
            default -> throw new IllegalArgumentException(
                    "Unknown resource kind protocol code: " + protocolCode);
        };
    }
}
