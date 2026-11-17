package BarriEww.Core.Rendering.Scene;

import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import java.util.Objects;

/**
 * @note ThreadSafety: Stateless apart from immutable limits; safe to share across threads.
 * Conservative candidate collection and refinement for one frozen scene. It never selects objects
 * that are not candidates and never treats an uncertain bound as invisible.
 */
public final class VisibilitySelector {
    private final RenderingLimits m_rendering_limits;

    /**
     * @param RenderingLimits renderingLimits Per-execution budgets
     */
    public VisibilitySelector(RenderingLimits renderingLimits) {
        m_rendering_limits = Objects.requireNonNull(renderingLimits, "renderingLimits");
    }

    /**
     * @param SceneSnapshot sceneSnapshot Frozen scene to filter
     * @param long requiredVisibilityMask Mask an object must share; zero accepts every object
     * @param boolean requireShadowCaster Whether only shadow casters qualify
     * @return int[] Candidate object indices in frozen order
     * @throws IllegalArgumentException When the result would exceed the resource budget
     */
    public int[] collectCandidates(SceneSnapshot sceneSnapshot, long requiredVisibilityMask,
                                   boolean requireShadowCaster) {
        Objects.requireNonNull(sceneSnapshot, "sceneSnapshot");
        int[] candidateIndices = new int[Math.min(sceneSnapshot.getObjectCount(),
                m_rendering_limits.getMaximumResourceCount())];
        int candidateCount = 0;
        for (int objectIndex = 0; objectIndex < sceneSnapshot.getObjectCount(); objectIndex++) {
            RenderObjectSnapshot renderObject = sceneSnapshot.getObject(objectIndex);
            if (requiredVisibilityMask != 0L
                    && (renderObject.getVisibilityMask() & requiredVisibilityMask) == 0L) {
                continue;
            }
            if (requireShadowCaster && !renderObject.castsShadow()) {
                continue;
            }
            if (!intersectsView(renderObject.getWorldBounds(), sceneSnapshot.getViewSnapshot())) {
                continue;
            }
            if (candidateCount >= candidateIndices.length) {
                throw new IllegalArgumentException(
                        "Candidate budget is exhausted: " + candidateIndices.length);
            }
            candidateIndices[candidateCount] = objectIndex;
            candidateCount++;
        }
        int[] trimmedIndices = new int[candidateCount];
        System.arraycopy(candidateIndices, 0, trimmedIndices, 0, candidateCount);
        return trimmedIndices;
    }

    /**
     * @param SceneSnapshot sceneSnapshot Frozen scene the candidates belong to
     * @param int[] candidateObjectIndices Candidate indices produced by collection
     * @param ViewSnapshot viewSnapshot View used for refinement
     * @param int[] destinationIndices Caller-reserved output array
     * @return int Number of visible objects written to the destination
     * @throws IllegalArgumentException When the destination cannot hold the result
     */
    public int refineVisibleObjects(SceneSnapshot sceneSnapshot, int[] candidateObjectIndices,
                                    ViewSnapshot viewSnapshot, int[] destinationIndices) {
        Objects.requireNonNull(sceneSnapshot, "sceneSnapshot");
        Objects.requireNonNull(candidateObjectIndices, "candidateObjectIndices");
        Objects.requireNonNull(viewSnapshot, "viewSnapshot");
        Objects.requireNonNull(destinationIndices, "destinationIndices");
        int visibleCount = 0;
        for (int candidateIndex : candidateObjectIndices) {
            if (candidateIndex < 0 || candidateIndex >= sceneSnapshot.getObjectCount()) {
                throw new IllegalArgumentException(
                        "Candidate index is out of range: " + candidateIndex);
            }
            if (!intersectsView(sceneSnapshot.getObject(candidateIndex).getWorldBounds(),
                    viewSnapshot)) {
                continue;
            }
            if (visibleCount >= destinationIndices.length) {
                throw new IllegalArgumentException(
                        "Destination cannot hold the visible objects");
            }
            destinationIndices[visibleCount] = candidateIndex;
            visibleCount++;
        }
        return visibleCount;
    }

    /**
     * @param AxisAlignedBounds bounds Bounds to test conservatively
     * @param ViewSnapshot viewSnapshot View whose clip planes are extracted
     * @return boolean Whether the bounds may be visible; uncertain cases stay visible
     */
    public boolean intersectsView(AxisAlignedBounds bounds, ViewSnapshot viewSnapshot) {
        Objects.requireNonNull(bounds, "bounds");
        Objects.requireNonNull(viewSnapshot, "viewSnapshot");
        float[] clipValues = viewSnapshot.getWorldToClip().getValues();
        float[][] planes = {
            plane(clipValues, 0, 3, 1.0f),
            plane(clipValues, 0, 3, -1.0f),
            plane(clipValues, 1, 3, 1.0f),
            plane(clipValues, 1, 3, -1.0f),
            plane(clipValues, 2, 3, 1.0f),
            plane(clipValues, 2, 3, -1.0f)
        };
        for (float[] plane : planes) {
            boolean hasCornerInside = false;
            for (int cornerIndex = 0; cornerIndex < 8; cornerIndex++) {
                float cornerX = (cornerIndex & 1) == 0 ? bounds.getMinimumX()
                        : bounds.getMaximumX();
                float cornerY = (cornerIndex & 2) == 0 ? bounds.getMinimumY()
                        : bounds.getMaximumY();
                float cornerZ = (cornerIndex & 4) == 0 ? bounds.getMinimumZ()
                        : bounds.getMaximumZ();
                float distance = plane[0] * cornerX + plane[1] * cornerY + plane[2] * cornerZ
                        + plane[3];
                if (!Float.isFinite(distance) || distance >= 0.0f) {
                    hasCornerInside = true;
                    break;
                }
            }
            if (!hasCornerInside) {
                return false;
            }
        }
        return true;
    }

    private float[] plane(float[] clipValues, int rowIndex, int wRowIndex, float sign) {
        return new float[] {
            clipValues[wRowIndex * 4] + sign * clipValues[rowIndex * 4],
            clipValues[wRowIndex * 4 + 1] + sign * clipValues[rowIndex * 4 + 1],
            clipValues[wRowIndex * 4 + 2] + sign * clipValues[rowIndex * 4 + 2],
            clipValues[wRowIndex * 4 + 3] + sign * clipValues[rowIndex * 4 + 3]
        };
    }
}
