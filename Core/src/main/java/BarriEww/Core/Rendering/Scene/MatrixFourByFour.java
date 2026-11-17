package BarriEww.Core.Rendering.Scene;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Row-major four-by-four transform. It owns no GPU state and never stores a transpose flag; the
 * layout is fixed and documented so CPU and shader math cannot disagree.
 */
public final class MatrixFourByFour {
    private static final int m_element_count = 16;

    private final float[] m_values;

    /**
     * @param float[] values Sixteen row-major values; all finite
     * @throws IllegalArgumentException When the array length differs or a value is not finite
     */
    public MatrixFourByFour(float[] values) {
        Objects.requireNonNull(values, "values");
        if (values.length != m_element_count) {
            throw new IllegalArgumentException(
                    "A four-by-four matrix needs sixteen values: " + values.length);
        }
        float[] copiedValues = values.clone();
        for (float value : copiedValues) {
            if (!Float.isFinite(value)) {
                throw new IllegalArgumentException("Matrix values must be finite");
            }
        }
        m_values = copiedValues;
    }

    /**
     * @return MatrixFourByFour Identity transform
     */
    public static MatrixFourByFour createIdentity() {
        return new MatrixFourByFour(new float[] {
            1.0f, 0.0f, 0.0f, 0.0f,
            0.0f, 1.0f, 0.0f, 0.0f,
            0.0f, 0.0f, 1.0f, 0.0f,
            0.0f, 0.0f, 0.0f, 1.0f});
    }

    /**
     * @return float[] Defensive copy of the row-major values
     */
    public float[] getValues() {
        return m_values.clone();
    }

    /**
     * @param float x Input x
     * @param float y Input y
     * @param float z Input z
     * @return float[] Transformed point {x, y, z} after the perspective divide
     * @throws IllegalArgumentException When the resulting w is zero
     */
    public float[] transformPoint(float x, float y, float z) {
        float transformedX = m_values[0] * x + m_values[1] * y + m_values[2] * z + m_values[3];
        float transformedY = m_values[4] * x + m_values[5] * y + m_values[6] * z + m_values[7];
        float transformedZ = m_values[8] * x + m_values[9] * y + m_values[10] * z + m_values[11];
        float transformedW = m_values[12] * x + m_values[13] * y + m_values[14] * z + m_values[15];
        if (transformedW == 0.0f) {
            throw new IllegalArgumentException("Transformed point has zero w");
        }
        return new float[] {transformedX / transformedW, transformedY / transformedW,
                transformedZ / transformedW};
    }

    /**
     * @return MatrixFourByFour This transform multiplied by a translation on the right
     * @param float translationX Translation x
     * @param float translationY Translation y
     * @param float translationZ Translation z
     */
    public MatrixFourByFour withTranslation(float translationX, float translationY,
                                            float translationZ) {
        float[] translatedValues = m_values.clone();
        translatedValues[3] = m_values[0] * translationX + m_values[1] * translationY
                + m_values[2] * translationZ + m_values[3];
        translatedValues[7] = m_values[4] * translationX + m_values[5] * translationY
                + m_values[6] * translationZ + m_values[7];
        translatedValues[11] = m_values[8] * translationX + m_values[9] * translationY
                + m_values[10] * translationZ + m_values[11];
        translatedValues[15] = m_values[12] * translationX + m_values[13] * translationY
                + m_values[14] * translationZ + m_values[15];
        return new MatrixFourByFour(translatedValues);
    }
    /**
     * @param MatrixFourByFour rightTransform Transform applied first
     * @return MatrixFourByFour This transform multiplied by rightTransform
     */
    public MatrixFourByFour multiply(MatrixFourByFour rightTransform) {
        java.util.Objects.requireNonNull(rightTransform, "rightTransform");
        float[] rightValues = rightTransform.m_values;
        float[] productValues = new float[m_element_count];
        for (int rowIndex = 0; rowIndex < 4; rowIndex++) {
            for (int columnIndex = 0; columnIndex < 4; columnIndex++) {
                float accumulated = 0.0f;
                for (int innerIndex = 0; innerIndex < 4; innerIndex++) {
                    accumulated += m_values[rowIndex * 4 + innerIndex]
                            * rightValues[innerIndex * 4 + columnIndex];
                }
                productValues[rowIndex * 4 + columnIndex] = accumulated;
            }
        }
        return new MatrixFourByFour(productValues);
    }
}
