package BarriEww.Core.Rendering.Materials;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Material vocabulary of the render graph. Wire encoding is mapped explicitly by the new protocol;
 * declaration order is never a protocol value.
 */
public enum MaterialParameterType {
    FLOAT,
    SIGNED_INTEGER,
    UNSIGNED_INTEGER,
    FLOAT_VECTOR_TWO,
    FLOAT_VECTOR_THREE,
    FLOAT_VECTOR_FOUR,
    FLOAT_MATRIX_FOUR
}
