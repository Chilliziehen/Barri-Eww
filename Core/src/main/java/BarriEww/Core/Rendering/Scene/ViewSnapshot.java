package BarriEww.Core.Rendering.Scene;

import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Camera and projection facts of one frozen scene. World-to-clip is precomputed once because the
 * whole frame shares it.
 */
public final class ViewSnapshot {
    private final long m_view_identifier;
    private final long m_camera_generation;
    private final int m_width;
    private final int m_height;
    private final MatrixFourByFour m_world_to_view;
    private final MatrixFourByFour m_view_to_clip;
    private final MatrixFourByFour m_world_to_clip;
    private final MatrixFourByFour m_previous_world_to_clip;
    private final float m_jitter_x;
    private final float m_jitter_y;
    private final float m_previous_jitter_x;
    private final float m_previous_jitter_y;
    private final boolean m_is_camera_cut;
    private final ExecutionIdentity m_previous_transform_execution;

    /**
     * @param long viewIdentifier View identity; positive
     * @param long cameraGeneration Camera generation; positive
     * @param int width Viewport width in pixels; positive
     * @param int height Viewport height in pixels; positive
     * @param MatrixFourByFour worldToView World-to-view transform
     * @param MatrixFourByFour viewToClip View-to-clip transform
     * @param MatrixFourByFour previousWorldToClip Previous frame's world-to-clip transform
     * @param float jitterX Current jitter in pixels
     * @param float jitterY Current jitter in pixels
     * @param float previousJitterX Previous jitter in pixels
     * @param float previousJitterY Previous jitter in pixels
     * @param boolean isCameraCut Whether the camera cut since the previous execution
     * @param ExecutionIdentity previousTransformExecution Execution that produced the previous
     *        transforms, or null when none is available
     * @throws IllegalArgumentException When an identity or extent is not positive
     */
    public ViewSnapshot(long viewIdentifier, long cameraGeneration, int width, int height,
                        MatrixFourByFour worldToView, MatrixFourByFour viewToClip,
                        MatrixFourByFour previousWorldToClip, float jitterX, float jitterY,
                        float previousJitterX, float previousJitterY, boolean isCameraCut,
                        ExecutionIdentity previousTransformExecution) {
        if (viewIdentifier <= 0L || cameraGeneration <= 0L) {
            throw new IllegalArgumentException("View identity and camera generation must be positive");
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("View extent must be positive");
        }
        m_view_identifier = viewIdentifier;
        m_camera_generation = cameraGeneration;
        m_width = width;
        m_height = height;
        m_world_to_view = Objects.requireNonNull(worldToView, "worldToView");
        m_view_to_clip = Objects.requireNonNull(viewToClip, "viewToClip");
        m_world_to_clip = m_view_to_clip.multiply(m_world_to_view);
        m_previous_world_to_clip = Objects.requireNonNull(previousWorldToClip,
                "previousWorldToClip");
        m_jitter_x = jitterX;
        m_jitter_y = jitterY;
        m_previous_jitter_x = previousJitterX;
        m_previous_jitter_y = previousJitterY;
        m_is_camera_cut = isCameraCut;
        m_previous_transform_execution = previousTransformExecution;
    }

    /**
     * @return long View identity
     */
    public long getViewIdentifier() {
        return m_view_identifier;
    }

    /**
     * @return long Camera generation
     */
    public long getCameraGeneration() {
        return m_camera_generation;
    }

    /**
     * @return int Viewport width in pixels
     */
    public int getWidth() {
        return m_width;
    }

    /**
     * @return int Viewport height in pixels
     */
    public int getHeight() {
        return m_height;
    }

    /**
     * @return MatrixFourByFour World-to-view transform
     */
    public MatrixFourByFour getWorldToView() {
        return m_world_to_view;
    }

    /**
     * @return MatrixFourByFour View-to-clip transform
     */
    public MatrixFourByFour getViewToClip() {
        return m_view_to_clip;
    }

    /**
     * @return MatrixFourByFour Precomputed world-to-clip transform
     */
    public MatrixFourByFour getWorldToClip() {
        return m_world_to_clip;
    }

    /**
     * @return MatrixFourByFour Previous frame's world-to-clip transform
     */
    public MatrixFourByFour getPreviousWorldToClip() {
        return m_previous_world_to_clip;
    }

    /**
     * @return float Current jitter x in pixels
     */
    public float getJitterX() {
        return m_jitter_x;
    }

    /**
     * @return float Current jitter y in pixels
     */
    public float getJitterY() {
        return m_jitter_y;
    }

    /**
     * @return float Previous jitter x in pixels
     */
    public float getPreviousJitterX() {
        return m_previous_jitter_x;
    }

    /**
     * @return float Previous jitter y in pixels
     */
    public float getPreviousJitterY() {
        return m_previous_jitter_y;
    }

    /**
     * @return boolean Whether the camera cut since the previous execution
     */
    public boolean isCameraCut() {
        return m_is_camera_cut;
    }

    /**
     * @return ExecutionIdentity Execution that produced the previous transforms, or null
     */
    public ExecutionIdentity getPreviousTransformExecution() {
        return m_previous_transform_execution;
    }
}
