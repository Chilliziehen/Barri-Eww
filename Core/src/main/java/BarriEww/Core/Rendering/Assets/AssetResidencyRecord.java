package BarriEww.Core.Rendering.Assets;

import BarriEww.Core.Rendering.Foundation.CompletionToken;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Coordination-thread mutable record; guarded by its owning system.
 * Residency bookkeeping of one resource handle and content version: required ranges, submitted
 * ranges and the real producer tokens that proved it.
 */
public final class AssetResidencyRecord {
    private final ResourceHandle m_resource_handle;
    private final long m_content_version;
    private final List<ResourceRange> m_required_ranges = new ArrayList<>();
    private final List<ResourceRange> m_submitted_ranges = new ArrayList<>();
    private final List<CompletionToken> m_producer_completions = new ArrayList<>();
    private AssetResidencyState m_state = AssetResidencyState.UNSCHEDULED;
    private ExecutionIdentity m_upload_execution;
    private RenderingFailure m_failure;

    /**
     * @param ResourceHandle resourceHandle Canonical leaf
     * @param long contentVersion Content version these ranges belong to; positive
     * @param List<ResourceRange> requiredRanges Ranges the complete content needs
     * @throws IllegalArgumentException When the version is not positive
     */
    public AssetResidencyRecord(ResourceHandle resourceHandle, long contentVersion,
                                List<ResourceRange> requiredRanges) {
        if (contentVersion <= 0L) {
            throw new IllegalArgumentException(
                    "contentVersion must be positive: " + contentVersion);
        }
        m_resource_handle = Objects.requireNonNull(resourceHandle, "resourceHandle");
        m_content_version = contentVersion;
        m_required_ranges.addAll(Objects.requireNonNull(requiredRanges, "requiredRanges"));
    }

    /**
     * @return ResourceHandle Canonical leaf
     */
    public ResourceHandle getResourceHandle() {
        return m_resource_handle;
    }

    /**
     * @return long Content version
     */
    public long getContentVersion() {
        return m_content_version;
    }

    /**
     * @return AssetResidencyState Current residency state
     */
    public AssetResidencyState getState() {
        return m_state;
    }

    /**
     * @return ExecutionIdentity Execution that declared the upload, or null
     */
    public ExecutionIdentity getUploadExecution() {
        return m_upload_execution;
    }

    /**
     * @return List<ResourceRange> Immutable required ranges
     */
    public List<ResourceRange> getRequiredRanges() {
        return List.copyOf(m_required_ranges);
    }

    /**
     * @return List<ResourceRange> Immutable submitted ranges
     */
    public List<ResourceRange> getSubmittedRanges() {
        return List.copyOf(m_submitted_ranges);
    }

    /**
     * @return List<CompletionToken> Immutable producer completions
     */
    public List<CompletionToken> getProducerCompletions() {
        return List.copyOf(m_producer_completions);
    }

    /**
     * @return RenderingFailure Failure that stopped residency, or null
     */
    public RenderingFailure getFailure() {
        return m_failure;
    }

    /**
     * @param ExecutionIdentity executionIdentity Execution that declared the upload
     * @throws IllegalStateException When the record is already submitted or completed
     */
    public void markPrepared(ExecutionIdentity executionIdentity) {
        if (m_state == AssetResidencyState.SUBMITTED || m_state == AssetResidencyState.COMPLETED) {
            throw new IllegalStateException("Residency is already submitted or completed");
        }
        m_upload_execution = Objects.requireNonNull(executionIdentity, "executionIdentity");
        m_state = AssetResidencyState.PREPARED;
    }

    /**
     * @param List<ResourceRange> submittedRanges Ranges covered by an accepted submission
     * @param CompletionToken producerCompletion Real accepted completion token
     */
    public void acceptSubmittedRanges(List<ResourceRange> submittedRanges,
                                      CompletionToken producerCompletion) {
        m_submitted_ranges.addAll(Objects.requireNonNull(submittedRanges, "submittedRanges"));
        CompletionToken checkedCompletion = Objects.requireNonNull(producerCompletion,
                "producerCompletion");
        if (!m_producer_completions.contains(checkedCompletion)) {
            m_producer_completions.add(checkedCompletion);
        }
        m_state = isFullySubmitted() ? AssetResidencyState.SUBMITTED
                : AssetResidencyState.PREPARED;
    }

    /**
     * @param List<CompletionToken> completionTokens Tokens the runtime confirmed complete
     * @throws IllegalStateException When the record was not fully submitted yet
     */
    public void markCompleted(List<CompletionToken> completionTokens) {
        Objects.requireNonNull(completionTokens, "completionTokens");
        if (m_state != AssetResidencyState.SUBMITTED) {
            throw new IllegalStateException(
                    "Only fully submitted residency can complete");
        }
        if (!m_producer_completions.containsAll(completionTokens)) {
            throw new IllegalArgumentException(
                    "Completion list contains tokens this record never recorded");
        }
        m_state = AssetResidencyState.COMPLETED;
    }

    /**
     * @param RenderingFailure failure Structured failure
     */
    public void markFailed(RenderingFailure failure) {
        m_failure = Objects.requireNonNull(failure, "failure");
        m_state = AssetResidencyState.FAILED;
    }

    /**
     * @return boolean Whether every required range has an accepted submission
     */
    public boolean isFullySubmitted() {
        for (ResourceRange requiredRange : m_required_ranges) {
            List<ResourceRange> uncoveredRanges = new ArrayList<>();
            uncoveredRanges.add(requiredRange);
            for (ResourceRange submittedRange : m_submitted_ranges) {
                List<ResourceRange> remainingRanges = new ArrayList<>();
                for (ResourceRange uncoveredRange : uncoveredRanges) {
                    remainingRanges.addAll(uncoveredRange.subtract(submittedRange));
                }
                uncoveredRanges = remainingRanges;
            }
            if (!uncoveredRanges.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /**
     * @param ExecutionIdentity executionIdentity Execution whose unsent candidates are dropped
     */
    public void cancelUnsubmittedExecution(ExecutionIdentity executionIdentity) {
        if (m_upload_execution == null || !m_upload_execution.equals(executionIdentity)) {
            return;
        }
        if (m_state == AssetResidencyState.PREPARED && m_submitted_ranges.isEmpty()) {
            m_upload_execution = null;
            m_state = AssetResidencyState.UNSCHEDULED;
        }
    }
}
