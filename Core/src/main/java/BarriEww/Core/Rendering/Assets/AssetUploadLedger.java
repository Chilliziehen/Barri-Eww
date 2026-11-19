package BarriEww.Core.Rendering.Assets;

import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; created before a candidate execution is accepted.
 * Exact per-execution map of uploaded resource content versions and their required ranges. Receipts
 * and cancellations use it to match versions without consulting the latest state.
 */
public final class AssetUploadLedger {
    private final ExecutionIdentity m_execution_identity;
    private final Map<ResourceHandle, Long> m_content_versions;
    private final Map<ResourceHandle, List<ResourceRange>> m_required_ranges;

    /**
     * @param ExecutionIdentity executionIdentity Execution the ledger belongs to
     * @param Map<ResourceHandle, Long> contentVersions Content version per handle
     * @param Map<ResourceHandle, List<ResourceRange>> requiredRanges Required ranges per handle
     * @throws IllegalArgumentException When a version is not positive or a handle lacks ranges
     */
    public AssetUploadLedger(ExecutionIdentity executionIdentity,
                             Map<ResourceHandle, Long> contentVersions,
                             Map<ResourceHandle, List<ResourceRange>> requiredRanges) {
        m_execution_identity = Objects.requireNonNull(executionIdentity, "executionIdentity");
        Map<ResourceHandle, Long> copiedVersions = Map.copyOf(
                Objects.requireNonNull(contentVersions, "contentVersions"));
        Map<ResourceHandle, List<ResourceRange>> copiedRanges = new LinkedHashMap<>();
        for (Map.Entry<ResourceHandle, Long> versionEntry : copiedVersions.entrySet()) {
            if (versionEntry.getValue() == null || versionEntry.getValue() <= 0L) {
                throw new IllegalArgumentException(
                        "Content versions must be positive");
            }
            List<ResourceRange> ranges = requiredRanges.get(versionEntry.getKey());
            if (ranges == null) {
                throw new IllegalArgumentException(
                        "Ledger handle has no required ranges: " + versionEntry.getKey());
            }
            copiedRanges.put(versionEntry.getKey(), List.copyOf(ranges));
        }
        m_content_versions = copiedVersions;
        m_required_ranges = Map.copyOf(copiedRanges);
    }

    /**
     * @return ExecutionIdentity Execution the ledger belongs to
     */
    public ExecutionIdentity getExecutionIdentity() {
        return m_execution_identity;
    }

    /**
     * @return Map<ResourceHandle, Long> Immutable content version per handle
     */
    public Map<ResourceHandle, Long> getContentVersions() {
        return m_content_versions;
    }

    /**
     * @return Map<ResourceHandle, List<ResourceRange>> Immutable required ranges per handle
     */
    public Map<ResourceHandle, List<ResourceRange>> getRequiredRanges() {
        return m_required_ranges;
    }

    /**
     * @param ResourceHandle resourceHandle Handle to look up
     * @return long Content version uploaded for that handle
     * @throws IllegalArgumentException When the ledger does not cover that handle
     */
    public long requireContentVersion(ResourceHandle resourceHandle) {
        Long contentVersion = m_content_versions.get(resourceHandle);
        if (contentVersion == null) {
            throw new IllegalArgumentException(
                    "Ledger does not cover handle " + resourceHandle);
        }
        return contentVersion;
    }
}
