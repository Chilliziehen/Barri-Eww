package BarriEww.Core.Rendering.Scene;

import java.util.Arrays;
import java.util.Comparator;

/**
 * @note ThreadSafety: Stateless; safe to share across threads.
 * Orders opaque packets for batching and transparent packets back to front. Sorting only fixes the
 * task order; the order in which workers finish never changes it.
 */
public final class DrawPacketSorter {
    private static final Comparator<DrawPacket> m_opaque_comparator =
            Comparator.comparingLong(DrawPacket::getPipelineCompatibilityKey)
                    .thenComparingLong(DrawPacket::getMaterialSelectionIdentifier)
                    .thenComparingLong(packet -> packet.getGeometryHandle().getSlotIndex())
                    .thenComparingLong(DrawPacket::getStableOrderKey);
    private static final Comparator<DrawPacket> m_transparent_comparator =
            Comparator.comparingDouble(DrawPacket::getViewDepth).reversed()
                    .thenComparingLong(DrawPacket::getStableOrderKey);

    /**
     * @param DrawPacket[] packets Packet array owned by the caller
     * @param int packetCount Number of valid entries at the front of the array
     * @throws IllegalArgumentException When the count is negative or exceeds the array length
     */
    public void sortOpaque(DrawPacket[] packets, int packetCount) {
        requireValidCount(packets, packetCount);
        Arrays.sort(packets, 0, packetCount, m_opaque_comparator);
    }

    /**
     * @param DrawPacket[] packets Packet array owned by the caller
     * @param int packetCount Number of valid entries at the front of the array
     * @throws IllegalArgumentException When a depth is not finite or the count is invalid
     */
    public void sortTransparent(DrawPacket[] packets, int packetCount) {
        requireValidCount(packets, packetCount);
        for (int packetIndex = 0; packetIndex < packetCount; packetIndex++) {
            if (!Float.isFinite(packets[packetIndex].getViewDepth())) {
                throw new IllegalArgumentException(
                        "Transparent ordering needs finite depths");
            }
        }
        Arrays.sort(packets, 0, packetCount, m_transparent_comparator);
    }

    private void requireValidCount(DrawPacket[] packets, int packetCount) {
        if (packets == null) {
            throw new IllegalArgumentException("packets must not be null");
        }
        if (packetCount < 0 || packetCount > packets.length) {
            throw new IllegalArgumentException("packetCount is out of range: " + packetCount);
        }
    }
}
