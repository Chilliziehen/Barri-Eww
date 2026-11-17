package BarriEww.Core.Rendering.Scene;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One frozen scene light. Colour and intensity are non-negative and finite; the direction is
 * normalized. The shadow priority only orders budget decisions, never the light identity.
 */
public final class LightSnapshot {
    private final long m_light_identifier;
    private final LightKind m_light_kind;
    private final float m_position_x;
    private final float m_position_y;
    private final float m_position_z;
    private final float m_direction_x;
    private final float m_direction_y;
    private final float m_direction_z;
    private final float m_color_red;
    private final float m_color_green;
    private final float m_color_blue;
    private final float m_intensity;
    private final float m_range;
    private final float m_inner_cone_cosine;
    private final float m_outer_cone_cosine;
    private final boolean m_casts_shadow;
    private final int m_shadow_priority;
    private final long m_content_version;

    /**
     * @param long lightIdentifier Stable light identity; positive
     * @param LightKind lightKind Kind of light
     * @param float positionX World position x
     * @param float positionY World position y
     * @param float positionZ World position z
     * @param float directionX Direction x
     * @param float directionY Direction y
     * @param float directionZ Direction z
     * @param float colorRed Red channel; non-negative
     * @param float colorGreen Green channel; non-negative
     * @param float colorBlue Blue channel; non-negative
     * @param float intensity Intensity; non-negative
     * @param float range Range or shadow distance; positive for point and spot lights
     * @param float innerConeCosine Inner cone cosine; spot only
     * @param float outerConeCosine Outer cone cosine; spot only and not above the inner one
     * @param boolean castsShadow Whether the light casts shadows
     * @param int shadowPriority Budget ordering priority
     * @param long contentVersion Content version; positive
     * @throws IllegalArgumentException When a value is outside its domain
     */
    public LightSnapshot(long lightIdentifier, LightKind lightKind, float positionX,
                         float positionY, float positionZ, float directionX, float directionY,
                         float directionZ, float colorRed, float colorGreen, float colorBlue,
                         float intensity, float range, float innerConeCosine,
                         float outerConeCosine, boolean castsShadow, int shadowPriority,
                         long contentVersion) {
        if (lightIdentifier <= 0L || contentVersion <= 0L) {
            throw new IllegalArgumentException("Light identity and content version must be positive");
        }
        if (!Float.isFinite(positionX) || !Float.isFinite(positionY) || !Float.isFinite(positionZ)
                || !Float.isFinite(directionX) || !Float.isFinite(directionY)
                || !Float.isFinite(directionZ)) {
            throw new IllegalArgumentException("Light position and direction must be finite");
        }
        float directionLength = (float) Math.sqrt(directionX * directionX + directionY * directionY
                + directionZ * directionZ);
        if (directionLength == 0.0f) {
            throw new IllegalArgumentException("Light direction must not be a zero vector");
        }
        if (colorRed < 0.0f || colorGreen < 0.0f || colorBlue < 0.0f || intensity < 0.0f
                || !Float.isFinite(colorRed) || !Float.isFinite(colorGreen)
                || !Float.isFinite(colorBlue) || !Float.isFinite(intensity)) {
            throw new IllegalArgumentException("Light colour and intensity must be finite and"
                    + " non-negative");
        }
        Objects.requireNonNull(lightKind, "lightKind");
        if ((lightKind == LightKind.POINT || lightKind == LightKind.SPOT) && range <= 0.0f) {
            throw new IllegalArgumentException("Point and spot lights need a positive range");
        }
        if (lightKind == LightKind.SPOT) {
            if (innerConeCosine < -1.0f || innerConeCosine > 1.0f || outerConeCosine < -1.0f
                    || outerConeCosine > 1.0f || innerConeCosine < outerConeCosine) {
                throw new IllegalArgumentException(
                        "Spot cone cosines must lie in [-1, 1] with inner >= outer");
            }
        }
        m_light_identifier = lightIdentifier;
        m_light_kind = lightKind;
        m_position_x = positionX;
        m_position_y = positionY;
        m_position_z = positionZ;
        m_direction_x = directionX / directionLength;
        m_direction_y = directionY / directionLength;
        m_direction_z = directionZ / directionLength;
        m_color_red = colorRed;
        m_color_green = colorGreen;
        m_color_blue = colorBlue;
        m_intensity = intensity;
        m_range = range;
        m_inner_cone_cosine = innerConeCosine;
        m_outer_cone_cosine = outerConeCosine;
        m_casts_shadow = castsShadow;
        m_shadow_priority = shadowPriority;
        m_content_version = contentVersion;
    }

    /**
     * @return long Stable light identity
     */
    public long getLightIdentifier() {
        return m_light_identifier;
    }

    /**
     * @return LightKind Kind of light
     */
    public LightKind getLightKind() {
        return m_light_kind;
    }

    /**
     * @return float World position x
     */
    public float getPositionX() {
        return m_position_x;
    }

    /**
     * @return float World position y
     */
    public float getPositionY() {
        return m_position_y;
    }

    /**
     * @return float World position z
     */
    public float getPositionZ() {
        return m_position_z;
    }

    /**
     * @return float Normalized direction x
     */
    public float getDirectionX() {
        return m_direction_x;
    }

    /**
     * @return float Normalized direction y
     */
    public float getDirectionY() {
        return m_direction_y;
    }

    /**
     * @return float Normalized direction z
     */
    public float getDirectionZ() {
        return m_direction_z;
    }

    /**
     * @return float Red channel
     */
    public float getColorRed() {
        return m_color_red;
    }

    /**
     * @return float Green channel
     */
    public float getColorGreen() {
        return m_color_green;
    }

    /**
     * @return float Blue channel
     */
    public float getColorBlue() {
        return m_color_blue;
    }

    /**
     * @return float Intensity
     */
    public float getIntensity() {
        return m_intensity;
    }

    /**
     * @return float Range or configured shadow distance
     */
    public float getRange() {
        return m_range;
    }

    /**
     * @return float Inner cone cosine
     */
    public float getInnerConeCosine() {
        return m_inner_cone_cosine;
    }

    /**
     * @return float Outer cone cosine
     */
    public float getOuterConeCosine() {
        return m_outer_cone_cosine;
    }

    /**
     * @return boolean Whether the light casts shadows
     */
    public boolean castsShadow() {
        return m_casts_shadow;
    }

    /**
     * @return int Budget ordering priority
     */
    public int getShadowPriority() {
        return m_shadow_priority;
    }

    /**
     * @return long Content version
     */
    public long getContentVersion() {
        return m_content_version;
    }

    /**
     * @param AxisAlignedBounds bounds Bounds to test conservatively
     * @return boolean Whether the light can affect those bounds; directional lights always can
     */
    public boolean affects(AxisAlignedBounds bounds) {
        Objects.requireNonNull(bounds, "bounds");
        if (m_light_kind == LightKind.DIRECTIONAL) {
            return true;
        }
        float nearestX = Math.max(bounds.getMinimumX(), Math.min(m_position_x,
                bounds.getMaximumX()));
        float nearestY = Math.max(bounds.getMinimumY(), Math.min(m_position_y,
                bounds.getMaximumY()));
        float nearestZ = Math.max(bounds.getMinimumZ(), Math.min(m_position_z,
                bounds.getMaximumZ()));
        float offsetX = nearestX - m_position_x;
        float offsetY = nearestY - m_position_y;
        float offsetZ = nearestZ - m_position_z;
        return offsetX * offsetX + offsetY * offsetY + offsetZ * offsetZ <= m_range * m_range;
    }
}
