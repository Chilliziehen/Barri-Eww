package BarriEww.Core.Rendering.Scene;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Axis-aligned bounding box. Boundaries are closed: touching boxes intersect. Transforming a box
 * transforms all eight corners, never only the minimum and maximum, because rotation can swap them.
 */
public final class AxisAlignedBounds {
    private final float m_minimum_x;
    private final float m_minimum_y;
    private final float m_minimum_z;
    private final float m_maximum_x;
    private final float m_maximum_y;
    private final float m_maximum_z;

    /**
     * @param float minimumX Minimum x; finite
     * @param float minimumY Minimum y; finite
     * @param float minimumZ Minimum z; finite
     * @param float maximumX Maximum x; finite and not below the minimum
     * @param float maximumY Maximum y; finite and not below the minimum
     * @param float maximumZ Maximum z; finite and not below the minimum
     * @throws IllegalArgumentException When a value is not finite or the box is inverted
     */
    public AxisAlignedBounds(float minimumX, float minimumY, float minimumZ, float maximumX,
                             float maximumY, float maximumZ) {
        if (!Float.isFinite(minimumX) || !Float.isFinite(minimumY) || !Float.isFinite(minimumZ)
                || !Float.isFinite(maximumX) || !Float.isFinite(maximumY)
                || !Float.isFinite(maximumZ)) {
            throw new IllegalArgumentException("Bounds values must be finite");
        }
        if (minimumX > maximumX || minimumY > maximumY || minimumZ > maximumZ) {
            throw new IllegalArgumentException("Bounds minimum must not exceed the maximum");
        }
        m_minimum_x = minimumX;
        m_minimum_y = minimumY;
        m_minimum_z = minimumZ;
        m_maximum_x = maximumX;
        m_maximum_y = maximumY;
        m_maximum_z = maximumZ;
    }

    /**
     * @return float Minimum x
     */
    public float getMinimumX() {
        return m_minimum_x;
    }

    /**
     * @return float Minimum y
     */
    public float getMinimumY() {
        return m_minimum_y;
    }

    /**
     * @return float Minimum z
     */
    public float getMinimumZ() {
        return m_minimum_z;
    }

    /**
     * @return float Maximum x
     */
    public float getMaximumX() {
        return m_maximum_x;
    }

    /**
     * @return float Maximum y
     */
    public float getMaximumY() {
        return m_maximum_y;
    }

    /**
     * @return float Maximum z
     */
    public float getMaximumZ() {
        return m_maximum_z;
    }

    /**
     * @param AxisAlignedBounds otherBounds Box to test
     * @return boolean Whether the two closed boxes overlap on every axis
     */
    public boolean intersects(AxisAlignedBounds otherBounds) {
        Objects.requireNonNull(otherBounds, "otherBounds");
        return m_minimum_x <= otherBounds.m_maximum_x
                && otherBounds.m_minimum_x <= m_maximum_x
                && m_minimum_y <= otherBounds.m_maximum_y
                && otherBounds.m_minimum_y <= m_maximum_y
                && m_minimum_z <= otherBounds.m_maximum_z
                && otherBounds.m_minimum_z <= m_maximum_z;
    }

    /**
     * @param MatrixFourByFour objectToWorld Transform applied to the box
     * @return AxisAlignedBounds Bounds of the eight transformed corners
     */
    public AxisAlignedBounds transform(MatrixFourByFour objectToWorld) {
        Objects.requireNonNull(objectToWorld, "objectToWorld");
        float transformedMinimumX = Float.POSITIVE_INFINITY;
        float transformedMinimumY = Float.POSITIVE_INFINITY;
        float transformedMinimumZ = Float.POSITIVE_INFINITY;
        float transformedMaximumX = Float.NEGATIVE_INFINITY;
        float transformedMaximumY = Float.NEGATIVE_INFINITY;
        float transformedMaximumZ = Float.NEGATIVE_INFINITY;
        for (int cornerIndex = 0; cornerIndex < 8; cornerIndex++) {
            float cornerX = (cornerIndex & 1) == 0 ? m_minimum_x : m_maximum_x;
            float cornerY = (cornerIndex & 2) == 0 ? m_minimum_y : m_maximum_y;
            float cornerZ = (cornerIndex & 4) == 0 ? m_minimum_z : m_maximum_z;
            float[] transformedCorner = objectToWorld.transformPoint(cornerX, cornerY, cornerZ);
            transformedMinimumX = Math.min(transformedMinimumX, transformedCorner[0]);
            transformedMaximumX = Math.max(transformedMaximumX, transformedCorner[0]);
            transformedMinimumY = Math.min(transformedMinimumY, transformedCorner[1]);
            transformedMaximumY = Math.max(transformedMaximumY, transformedCorner[1]);
            transformedMinimumZ = Math.min(transformedMinimumZ, transformedCorner[2]);
            transformedMaximumZ = Math.max(transformedMaximumZ, transformedCorner[2]);
        }
        return new AxisAlignedBounds(transformedMinimumX, transformedMinimumY,
                transformedMinimumZ, transformedMaximumX, transformedMaximumY,
                transformedMaximumZ);
    }

    @Override
    public String toString() {
        return "AxisAlignedBounds[min=(" + m_minimum_x + ", " + m_minimum_y + ", " + m_minimum_z
                + "), max=(" + m_maximum_x + ", " + m_maximum_y + ", " + m_maximum_z + ")]";
    }
}
