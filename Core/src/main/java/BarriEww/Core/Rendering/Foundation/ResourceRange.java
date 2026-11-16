package BarriEww.Core.Rendering.Foundation;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Half-open range of one resource. Buffer ranges are byte intervals; image ranges are boxes over
 * aspect, mip level and array layer. A range never names a resource and never owns memory.
 */
public final class ResourceRange {
    private static final int m_all_image_aspect_mask = ImageAspect.COLOR.getAspectMask()
            | ImageAspect.DEPTH.getAspectMask() | ImageAspect.STENCIL.getAspectMask();

    private final ResourceRangeKind m_range_kind;
    private final long m_byte_offset;
    private final long m_byte_count;
    private final int m_aspect_mask;
    private final int m_base_mip_level;
    private final int m_mip_level_count;
    private final int m_base_array_layer;
    private final int m_array_layer_count;

    private ResourceRange(ResourceRangeKind rangeKind, long byteOffset, long byteCount,
                          int aspectMask, int baseMipLevel, int mipLevelCount,
                          int baseArrayLayer, int arrayLayerCount) {
        m_range_kind = rangeKind;
        m_byte_offset = byteOffset;
        m_byte_count = byteCount;
        m_aspect_mask = aspectMask;
        m_base_mip_level = baseMipLevel;
        m_mip_level_count = mipLevelCount;
        m_base_array_layer = baseArrayLayer;
        m_array_layer_count = arrayLayerCount;
    }

    /**
     * @param long byteOffset First byte of the range; must not be negative
     * @param long byteCount Number of bytes; must be positive
     * @return ResourceRange Buffer byte range
     * @throws IllegalArgumentException When the offset is negative or the count is not positive
     */
    public static ResourceRange createBufferRange(long byteOffset, long byteCount) {
        if (byteOffset < 0L) {
            throw new IllegalArgumentException("byteOffset must not be negative: " + byteOffset);
        }
        if (byteCount <= 0L) {
            throw new IllegalArgumentException("byteCount must be positive: " + byteCount);
        }
        CheckedArithmetic.addByteCounts(byteOffset, byteCount);
        return new ResourceRange(ResourceRangeKind.BUFFER_BYTE, byteOffset, byteCount, 0, 0, 0, 0,
                0);
    }

    /**
     * @param int aspectMask Non-zero subset of image aspect masks
     * @param int baseMipLevel First mip level; must not be negative
     * @param int mipLevelCount Number of mip levels; must be positive
     * @param int baseArrayLayer First array layer; must not be negative
     * @param int arrayLayerCount Number of array layers; must be positive
     * @return ResourceRange Image subresource range
     * @throws IllegalArgumentException When a field is outside its domain
     */
    public static ResourceRange createImageRange(int aspectMask, int baseMipLevel,
                                                 int mipLevelCount, int baseArrayLayer,
                                                 int arrayLayerCount) {
        if (aspectMask == 0 || (aspectMask & ~m_all_image_aspect_mask) != 0) {
            throw new IllegalArgumentException("Invalid image aspect mask: " + aspectMask);
        }
        if (baseMipLevel < 0 || mipLevelCount <= 0) {
            throw new IllegalArgumentException("Invalid mip range: base=" + baseMipLevel
                    + ", count=" + mipLevelCount);
        }
        if (baseArrayLayer < 0 || arrayLayerCount <= 0) {
            throw new IllegalArgumentException("Invalid array layer range: base="
                    + baseArrayLayer + ", count=" + arrayLayerCount);
        }
        CheckedArithmetic.addByteCounts(baseMipLevel, mipLevelCount);
        CheckedArithmetic.addByteCounts(baseArrayLayer, arrayLayerCount);
        return new ResourceRange(ResourceRangeKind.IMAGE_SUBRESOURCE, 0L, 0L, aspectMask,
                baseMipLevel, mipLevelCount, baseArrayLayer, arrayLayerCount);
    }

    /**
     * @return ResourceRangeKind Coordinate system of this range
     */
    public ResourceRangeKind getRangeKind() {
        return m_range_kind;
    }

    /**
     * @return long First byte of a buffer range
     * @throws IllegalStateException When this range is not a buffer range
     */
    public long getByteOffset() {
        requireKind(ResourceRangeKind.BUFFER_BYTE);
        return m_byte_offset;
    }

    /**
     * @return long Byte count of a buffer range
     * @throws IllegalStateException When this range is not a buffer range
     */
    public long getByteCount() {
        requireKind(ResourceRangeKind.BUFFER_BYTE);
        return m_byte_count;
    }

    /**
     * @return int Aspect mask of an image range
     * @throws IllegalStateException When this range is not an image range
     */
    public int getAspectMask() {
        requireKind(ResourceRangeKind.IMAGE_SUBRESOURCE);
        return m_aspect_mask;
    }

    /**
     * @return int First mip level of an image range
     * @throws IllegalStateException When this range is not an image range
     */
    public int getBaseMipLevel() {
        requireKind(ResourceRangeKind.IMAGE_SUBRESOURCE);
        return m_base_mip_level;
    }

    /**
     * @return int Mip level count of an image range
     * @throws IllegalStateException When this range is not an image range
     */
    public int getMipLevelCount() {
        requireKind(ResourceRangeKind.IMAGE_SUBRESOURCE);
        return m_mip_level_count;
    }

    /**
     * @return int First array layer of an image range
     * @throws IllegalStateException When this range is not an image range
     */
    public int getBaseArrayLayer() {
        requireKind(ResourceRangeKind.IMAGE_SUBRESOURCE);
        return m_base_array_layer;
    }

    /**
     * @return int Array layer count of an image range
     * @throws IllegalStateException When this range is not an image range
     */
    public int getArrayLayerCount() {
        requireKind(ResourceRangeKind.IMAGE_SUBRESOURCE);
        return m_array_layer_count;
    }

    /**
     * @param ResourceRange parentRange Buffer range the slice lives in
     * @param long relativeByteOffset Slice offset inside the parent range; non-negative
     * @param long byteCount Slice length; positive
     * @return ResourceRange Absolute byte range composed with checked arithmetic
     * @throws IllegalArgumentException When the parent is not a buffer or the slice leaves it
     */
    public static ResourceRange createDerivedBufferRange(ResourceRange parentRange,
                                                         long relativeByteOffset,
                                                         long byteCount) {
        if (parentRange == null
                || parentRange.getRangeKind() != ResourceRangeKind.BUFFER_BYTE) {
            throw new IllegalArgumentException("Derived slices need a buffer parent range");
        }
        if (relativeByteOffset < 0L || byteCount <= 0L) {
            throw new IllegalArgumentException("Derived slice offset must be non-negative and its"
                    + " length positive");
        }
        CheckedArithmetic.requireContainedRange(parentRange.getByteCount(), relativeByteOffset,
                byteCount);
        long absoluteOffset = CheckedArithmetic.addByteCounts(parentRange.getByteOffset(),
                relativeByteOffset);
        return createBufferRange(absoluteOffset, byteCount);
    }

    /**
     * @param ResourceRange parentRange Image range the sub-box lives in
     * @param int relativeBaseMipLevel Mip offset inside the parent; non-negative
     * @param int mipLevelCount Sub-box mip count; positive
     * @param int relativeBaseArrayLayer Array layer offset inside the parent; non-negative
     * @param int arrayLayerCount Sub-box layer count; positive
     * @return ResourceRange Absolute image subresource range composed with checked arithmetic
     * @throws IllegalArgumentException When the parent is not an image or the box leaves it
     */
    public static ResourceRange createDerivedImageRange(ResourceRange parentRange,
                                                        int relativeBaseMipLevel,
                                                        int mipLevelCount,
                                                        int relativeBaseArrayLayer,
                                                        int arrayLayerCount) {
        if (parentRange == null
                || parentRange.getRangeKind() != ResourceRangeKind.IMAGE_SUBRESOURCE) {
            throw new IllegalArgumentException("Derived boxes need an image parent range");
        }
        if (relativeBaseMipLevel < 0 || mipLevelCount <= 0 || relativeBaseArrayLayer < 0
                || arrayLayerCount <= 0) {
            throw new IllegalArgumentException("Derived box offsets must be non-negative and its"
                    + " counts positive");
        }
        CheckedArithmetic.requireContainedRange(parentRange.getMipLevelCount(),
                relativeBaseMipLevel, mipLevelCount);
        CheckedArithmetic.requireContainedRange(parentRange.getArrayLayerCount(),
                relativeBaseArrayLayer, arrayLayerCount);
        int absoluteBaseMipLevel = CheckedArithmetic.requireIntegerCount(
                CheckedArithmetic.addByteCounts(parentRange.getBaseMipLevel(),
                        relativeBaseMipLevel));
        int absoluteBaseArrayLayer = CheckedArithmetic.requireIntegerCount(
                CheckedArithmetic.addByteCounts(parentRange.getBaseArrayLayer(),
                        relativeBaseArrayLayer));
        return createImageRange(parentRange.getAspectMask(), absoluteBaseMipLevel, mipLevelCount,
                absoluteBaseArrayLayer, arrayLayerCount);
    }

    /**
     * @param ResourceRange other Range to test
     * @return boolean Whether the two ranges share at least one coordinate
     * @throws IllegalArgumentException When the kinds differ
     */
    public boolean overlaps(ResourceRange other) {
        requireSameKind(other);
        if (m_range_kind == ResourceRangeKind.BUFFER_BYTE) {
            return m_byte_offset < other.m_byte_offset + other.m_byte_count
                    && other.m_byte_offset < m_byte_offset + m_byte_count;
        }
        return (m_aspect_mask & other.m_aspect_mask) != 0
                && m_base_mip_level < other.m_base_mip_level + other.m_mip_level_count
                && other.m_base_mip_level < m_base_mip_level + m_mip_level_count
                && m_base_array_layer < other.m_base_array_layer + other.m_array_layer_count
                && other.m_base_array_layer < m_base_array_layer + m_array_layer_count;
    }

    /**
     * @param ResourceRange other Range that may lie inside this range
     * @return boolean Whether every coordinate of other is inside this range
     * @throws IllegalArgumentException When the kinds differ
     */
    public boolean contains(ResourceRange other) {
        requireSameKind(other);
        if (m_range_kind == ResourceRangeKind.BUFFER_BYTE) {
            return other.m_byte_offset >= m_byte_offset
                    && other.m_byte_offset + other.m_byte_count <= m_byte_offset + m_byte_count;
        }
        return (other.m_aspect_mask & ~m_aspect_mask) == 0
                && other.m_base_mip_level >= m_base_mip_level
                && other.m_base_mip_level + other.m_mip_level_count
                        <= m_base_mip_level + m_mip_level_count
                && other.m_base_array_layer >= m_base_array_layer
                && other.m_base_array_layer + other.m_array_layer_count
                        <= m_base_array_layer + m_array_layer_count;
    }

    /**
     * @param ResourceRange other Range to intersect with
     * @return Optional<ResourceRange> Overlap, or empty when the ranges are disjoint
     * @throws IllegalArgumentException When the kinds differ
     */
    public Optional<ResourceRange> intersection(ResourceRange other) {
        requireSameKind(other);
        if (!overlaps(other)) {
            return Optional.empty();
        }
        if (m_range_kind == ResourceRangeKind.BUFFER_BYTE) {
            long intersectionOffset = Math.max(m_byte_offset, other.m_byte_offset);
            long intersectionEnd = Math.min(m_byte_offset + m_byte_count,
                    other.m_byte_offset + other.m_byte_count);
            return Optional.of(createBufferRange(intersectionOffset,
                    intersectionEnd - intersectionOffset));
        }
        int intersectionAspects = m_aspect_mask & other.m_aspect_mask;
        int intersectionBaseMip = Math.max(m_base_mip_level, other.m_base_mip_level);
        int intersectionMipEnd = Math.min(m_base_mip_level + m_mip_level_count,
                other.m_base_mip_level + other.m_mip_level_count);
        int intersectionBaseLayer = Math.max(m_base_array_layer, other.m_base_array_layer);
        int intersectionLayerEnd = Math.min(m_base_array_layer + m_array_layer_count,
                other.m_base_array_layer + other.m_array_layer_count);
        return Optional.of(createImageRange(intersectionAspects, intersectionBaseMip,
                intersectionMipEnd - intersectionBaseMip, intersectionBaseLayer,
                intersectionLayerEnd - intersectionBaseLayer));
    }

    /**
     * @param ResourceRange other Range to remove from this range
     * @return List<ResourceRange> Remaining coordinates as disjoint boxes; at most five boxes
     * @throws IllegalArgumentException When the kinds differ
     */
    public List<ResourceRange> subtract(ResourceRange other) {
        requireSameKind(other);
        Optional<ResourceRange> overlapOptional = intersection(other);
        if (overlapOptional.isEmpty()) {
            return List.of(this);
        }
        ResourceRange overlap = overlapOptional.get();
        List<ResourceRange> remainders = new ArrayList<>(5);
        if (m_range_kind == ResourceRangeKind.BUFFER_BYTE) {
            long rangeEnd = m_byte_offset + m_byte_count;
            long overlapEnd = overlap.m_byte_offset + overlap.m_byte_count;
            if (m_byte_offset < overlap.m_byte_offset) {
                remainders.add(createBufferRange(m_byte_offset,
                        overlap.m_byte_offset - m_byte_offset));
            }
            if (overlapEnd < rangeEnd) {
                remainders.add(createBufferRange(overlapEnd, rangeEnd - overlapEnd));
            }
            return List.copyOf(remainders);
        }
        int remainingAspects = m_aspect_mask & ~overlap.m_aspect_mask;
        if (remainingAspects != 0) {
            remainders.add(createImageRange(remainingAspects, overlap.m_base_mip_level,
                    overlap.m_mip_level_count, overlap.m_base_array_layer,
                    overlap.m_array_layer_count));
        }
        int mipEnd = m_base_mip_level + m_mip_level_count;
        int overlapMipEnd = overlap.m_base_mip_level + overlap.m_mip_level_count;
        if (m_base_mip_level < overlap.m_base_mip_level) {
            remainders.add(createImageRange(m_aspect_mask, m_base_mip_level,
                    overlap.m_base_mip_level - m_base_mip_level, m_base_array_layer,
                    m_array_layer_count));
        }
        if (overlapMipEnd < mipEnd) {
            remainders.add(createImageRange(m_aspect_mask, overlapMipEnd, mipEnd - overlapMipEnd,
                    m_base_array_layer, m_array_layer_count));
        }
        int layerEnd = m_base_array_layer + m_array_layer_count;
        int overlapLayerEnd = overlap.m_base_array_layer + overlap.m_array_layer_count;
        if (m_base_array_layer < overlap.m_base_array_layer) {
            remainders.add(createImageRange(m_aspect_mask, overlap.m_base_mip_level,
                    overlap.m_mip_level_count, m_base_array_layer,
                    overlap.m_base_array_layer - m_base_array_layer));
        }
        if (overlapLayerEnd < layerEnd) {
            remainders.add(createImageRange(m_aspect_mask, overlap.m_base_mip_level,
                    overlap.m_mip_level_count, overlapLayerEnd, layerEnd - overlapLayerEnd));
        }
        return List.copyOf(remainders);
    }

    private void requireKind(ResourceRangeKind rangeKind) {
        if (m_range_kind != rangeKind) {
            throw new IllegalStateException("Range is " + m_range_kind + " not " + rangeKind);
        }
    }

    private void requireSameKind(ResourceRange other) {
        if (other == null || other.m_range_kind != m_range_kind) {
            throw new IllegalArgumentException("Ranges must share one range kind");
        }
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ResourceRange otherRange)) {
            return false;
        }
        return m_range_kind == otherRange.m_range_kind
                && m_byte_offset == otherRange.m_byte_offset
                && m_byte_count == otherRange.m_byte_count
                && m_aspect_mask == otherRange.m_aspect_mask
                && m_base_mip_level == otherRange.m_base_mip_level
                && m_mip_level_count == otherRange.m_mip_level_count
                && m_base_array_layer == otherRange.m_base_array_layer
                && m_array_layer_count == otherRange.m_array_layer_count;
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(m_range_kind, m_byte_offset, m_byte_count, m_aspect_mask,
                m_base_mip_level, m_mip_level_count, m_base_array_layer, m_array_layer_count);
    }

    @Override
    public String toString() {
        if (m_range_kind == ResourceRangeKind.BUFFER_BYTE) {
            return "ResourceRange[buffer offset=" + m_byte_offset + ", count=" + m_byte_count
                    + "]";
        }
        return "ResourceRange[image aspects=" + m_aspect_mask + ", mip=" + m_base_mip_level
                + "+" + m_mip_level_count + ", layer=" + m_base_array_layer + "+"
                + m_array_layer_count + "]";
    }
}
