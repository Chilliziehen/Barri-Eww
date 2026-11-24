package BarriEww.Core.Rendering.Resources;

import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Materials.MaterialRepresentationRequest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Coordination-thread only; one builder per execution. It collects candidate
 * requirements during Prepare and publishes one immutable batch on finish.
 * Collects the physical requirement closure of one execution: one entry per canonical leaf,
 * declared uploads with builder-issued identities, and material representations.
 */
public final class ResourceRequestBuilder implements AutoCloseable {
    private final ExecutionIdentity m_execution_identity;
    private final RenderingLimits m_rendering_limits;
    private final LinkedHashMap<ResourceHandle, ResourceRequestEntry> m_entries =
            new LinkedHashMap<>();
    private final ArrayList<ResourceUpload> m_uploads = new ArrayList<>();
    private final ArrayList<MaterialRepresentationRequest> m_material_requests = new ArrayList<>();
    private final LinkedHashSet<Long> m_issued_upload_identifiers = new LinkedHashSet<>();
    private final LinkedHashSet<Long> m_sealed_upload_passes = new LinkedHashSet<>();
    private final LinkedHashSet<Long> m_selection_identifiers = new LinkedHashSet<>();
    private long m_next_upload_identifier = 1L;
    private long m_total_upload_byte_count;
    private boolean m_is_finished;

    /**
     * @param ExecutionIdentity executionIdentity Execution the batch belongs to
     * @param RenderingLimits renderingLimits Per-execution budgets
     * @throws NullPointerException When an argument is null
     */
    public ResourceRequestBuilder(ExecutionIdentity executionIdentity,
                                  RenderingLimits renderingLimits) {
        m_execution_identity = Objects.requireNonNull(executionIdentity, "executionIdentity");
        m_rendering_limits = Objects.requireNonNull(renderingLimits, "renderingLimits");
    }

    /**
     * @return ExecutionIdentity Execution this batch belongs to
     */
    public ExecutionIdentity getExecutionIdentity() {
        return m_execution_identity;
    }

    /**
     * @return long Fresh upload identity for this execution
     * @throws RenderingOperationException When the builder is finished or the identity space is
     *         exhausted
     */
    public long allocateUploadIdentifier() throws RenderingOperationException {
        requireOpen();
        if (m_next_upload_identifier == Long.MAX_VALUE) {
            throw failure(RenderingErrorCode.BUDGET_EXCEEDED, "allocateUploadIdentifier",
                    "upload identity space is exhausted");
        }
        long uploadIdentifier = m_next_upload_identifier;
        m_next_upload_identifier = m_next_upload_identifier + 1L;
        m_issued_upload_identifiers.add(uploadIdentifier);
        return uploadIdentifier;
    }

    /**
     * @param ResourceRequestEntry resourceRequestEntry Requirement of one canonical leaf
     * @throws RenderingOperationException When the builder is finished, an entry with different
     *         semantics already exists, or the entry count would exceed its budget
     */
    public void addResource(ResourceRequestEntry resourceRequestEntry)
            throws RenderingOperationException {
        requireOpen();
        Objects.requireNonNull(resourceRequestEntry, "resourceRequestEntry");
        ResourceRequestEntry existingEntry =
                m_entries.get(resourceRequestEntry.getResourceHandle());
        if (existingEntry != null) {
            if (!isSameRequirement(existingEntry, resourceRequestEntry)) {
                throw failure(RenderingErrorCode.INVALID_ARGUMENT, "addResource",
                        "duplicate handle with different requirement: "
                                + resourceRequestEntry.getResourceHandle());
            }
            return;
        }
        if (m_entries.size() >= m_rendering_limits.getMaximumResourceCount()) {
            throw failure(RenderingErrorCode.BUDGET_EXCEEDED, "addResource",
                    "resource entry count exceeds the budget");
        }
        m_entries.put(resourceRequestEntry.getResourceHandle(), resourceRequestEntry);
    }

    /**
     * @param ResourceUpload resourceUpload Declared upload
     * @throws RenderingOperationException When the builder is finished, the identity was not issued
     *         here, it repeats, the producer pass is sealed, the target has no entry, or the byte
     *         budget would be exceeded
     */
    public void addUpload(ResourceUpload resourceUpload) throws RenderingOperationException {
        requireOpen();
        Objects.requireNonNull(resourceUpload, "resourceUpload");
        if (!m_issued_upload_identifiers.contains(resourceUpload.getUploadIdentifier())) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "addUpload",
                    "upload identity was not issued by this builder");
        }
        if (m_sealed_upload_passes.contains(resourceUpload.getDeclaredPassIdentifier())) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "addUpload",
                    "producer pass is already sealed");
        }
        if (!m_entries.containsKey(resourceUpload.getTargetHandle())) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "addUpload",
                    "upload target has no request entry");
        }
        if (m_uploads.stream().anyMatch(existingUpload ->
                existingUpload.getUploadIdentifier() == resourceUpload.getUploadIdentifier())) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "addUpload",
                    "upload identity repeats");
        }
        long byteCount = resourceUpload.getContentBytes().length;
        long updatedByteCount;
        try {
            updatedByteCount = Math.addExact(m_total_upload_byte_count, byteCount);
        } catch (ArithmeticException overflow) {
            throw failure(RenderingErrorCode.BUDGET_EXCEEDED, "addUpload",
                    "upload byte count overflows");
        }
        if (updatedByteCount > m_rendering_limits.getMaximumUploadByteCount()) {
            throw failure(RenderingErrorCode.BUDGET_EXCEEDED, "addUpload",
                    "upload byte budget is exhausted");
        }
        m_total_upload_byte_count = updatedByteCount;
        m_uploads.add(resourceUpload);
    }

    /**
     * @param MaterialRepresentationRequest materialRequest Material representation request
     * @throws RenderingOperationException When the builder is finished, a selection repeats, the
     *         parameter leaf has no entry, or the material count would exceed its budget
     */
    public void addMaterial(MaterialRepresentationRequest materialRequest)
            throws RenderingOperationException {
        requireOpen();
        Objects.requireNonNull(materialRequest, "materialRequest");
        if (!m_entries.containsKey(materialRequest.getParameterHandle())) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "addMaterial",
                    "material parameter leaf has no request entry");
        }
        if (!m_selection_identifiers.add(materialRequest.getSelectionIdentifier())) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "addMaterial",
                    "selection identifier repeats");
        }
        if (m_material_requests.size() >= m_rendering_limits.getMaximumResourceCount()) {
            throw failure(RenderingErrorCode.BUDGET_EXCEEDED, "addMaterial",
                    "material request count exceeds the budget");
        }
        m_material_requests.add(materialRequest);
    }

    /**
     * @param long passIdentifier Upload producer pass that no longer accepts uploads
     */
    public void sealUploadPass(long passIdentifier) {
        m_sealed_upload_passes.add(passIdentifier);
    }

    /**
     * @note ThreadSafety: Coordination thread; the returned list is an immutable snapshot.
     * Read-only candidates of one upload producer pass, in declaration order. The upload pass
     * helper reads them before sealing, so later additions can never change a sealed pass.
     *
     * @param long passIdentifier Upload producer pass
     * @return List<ResourceUpload> Immutable snapshot of that pass's uploads
     */
    public List<ResourceUpload> getUploadsForPass(long passIdentifier) {
        List<ResourceUpload> passUploads = new ArrayList<>();
        for (ResourceUpload upload : m_uploads) {
            if (upload.getDeclaredPassIdentifier() == passIdentifier) {
                passUploads.add(upload);
            }
        }
        return List.copyOf(passUploads);
    }

    /**
     * @param long passIdentifier Upload producer pass
     * @return boolean Whether that pass already stopped accepting uploads
     */
    public boolean isUploadPassSealed(long passIdentifier) {
        return m_sealed_upload_passes.contains(passIdentifier);
    }

    /**
     * @return boolean Whether the builder still accepts candidates
     */
    public boolean isFinished() {
        return m_is_finished;
    }

    /**
     * @return ResourceRequestBatch Immutable batch of every collected candidate
     * @throws RenderingOperationException When the builder is finished or already closed
     */
    public ResourceRequestBatch finish() throws RenderingOperationException {
        requireOpen();
        m_is_finished = true;
        return new ResourceRequestBatch(m_execution_identity, List.copyOf(m_entries.values()),
                List.copyOf(m_uploads), List.copyOf(m_material_requests));
    }

    /**
     * @note ThreadSafety: Idempotent on the coordination thread.
     * Discards unpublished candidates. Issued upload identities stay consumed.
     */
    @Override
    public void close() {
        m_is_finished = true;
        m_entries.clear();
        m_uploads.clear();
        m_material_requests.clear();
    }

    private boolean isSameRequirement(ResourceRequestEntry leftEntry,
                                      ResourceRequestEntry rightEntry) {
        return leftEntry.getDescriptionRevision() == rightEntry.getDescriptionRevision()
                && leftEntry.getContentVersion() == rightEntry.getContentVersion()
                && leftEntry.getDescription().equals(rightEntry.getDescription())
                && leftEntry.getInitialContentRanges().equals(rightEntry.getInitialContentRanges())
                && leftEntry.getProducerCompletions().equals(rightEntry.getProducerCompletions())
                && leftEntry.getExternalRegistrationIdentifier()
                        == rightEntry.getExternalRegistrationIdentifier();
    }

    private void requireOpen() throws RenderingOperationException {
        if (m_is_finished) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "builder",
                    "request builder is already finished or closed");
        }
    }

    private RenderingOperationException failure(RenderingErrorCode errorCode,
                                                String operationName, String detail) {
        return new RenderingOperationException(new RenderingFailure(errorCode,
                m_execution_identity, 0L, null, operationName, detail, null));
    }

    /**
     * @return Map<ResourceHandle, ResourceRequestEntry> Immutable view used by tests only
     */
    Map<ResourceHandle, ResourceRequestEntry> getCollectedEntries() {
        return Map.copyOf(m_entries);
    }

    /**
     * @return int Number of collected material requests
     */
    public int getMaterialRequestCount() {
        return m_material_requests.size();
    }

    /**
     * @return long Total uploaded bytes collected so far
     */
    public long getTotalUploadByteCount() {
        return m_total_upload_byte_count;
    }

    /**
     * @return Set<Long> Immutable upload identities issued by this builder
     */
    public Set<Long> getIssuedUploadIdentifiers() {
        return Set.copyOf(m_issued_upload_identifiers);
    }
}
