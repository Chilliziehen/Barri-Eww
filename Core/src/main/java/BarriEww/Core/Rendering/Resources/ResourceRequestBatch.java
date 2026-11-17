package BarriEww.Core.Rendering.Resources;

import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Materials.MaterialRepresentationRequest;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Immutable value; safe to publish to realization.
 * Complete physical requirement closure of one execution: one entry per canonical leaf, its
 * uploads and the material representations that reference them.
 */
public final class ResourceRequestBatch {
    private final ExecutionIdentity m_execution_identity;
    private final List<ResourceRequestEntry> m_entries;
    private final List<ResourceUpload> m_uploads;
    private final List<MaterialRepresentationRequest> m_material_requests;

    /**
     * @param ExecutionIdentity executionIdentity Execution the batch belongs to
     * @param List<ResourceRequestEntry> entries One entry per canonical leaf
     * @param List<ResourceUpload> uploads Uploads whose targets and producers are covered
     * @param List<MaterialRepresentationRequest> materialRequests Material representations
     * @throws IllegalArgumentException When a handle repeats, an upload targets an unknown leaf,
     *         or a material parameter leaf is missing
     */
    public ResourceRequestBatch(ExecutionIdentity executionIdentity,
                                List<ResourceRequestEntry> entries,
                                List<ResourceUpload> uploads,
                                List<MaterialRepresentationRequest> materialRequests) {
        m_execution_identity = Objects.requireNonNull(executionIdentity, "executionIdentity");
        m_entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
        m_uploads = List.copyOf(Objects.requireNonNull(uploads, "uploads"));
        m_material_requests = List.copyOf(
                Objects.requireNonNull(materialRequests, "materialRequests"));
        Set<BarriEww.Core.Rendering.Foundation.ResourceHandle> observedHandles =
                new LinkedHashSet<>();
        for (ResourceRequestEntry entry : m_entries) {
            if (!observedHandles.add(entry.getResourceHandle())) {
                throw new IllegalArgumentException(
                        "Duplicate resource entry: " + entry.getResourceHandle());
            }
        }
        for (ResourceUpload upload : m_uploads) {
            if (!observedHandles.contains(upload.getTargetHandle())) {
                throw new IllegalArgumentException(
                        "Upload target has no request entry: " + upload.getTargetHandle());
            }
        }
        for (MaterialRepresentationRequest materialRequest : m_material_requests) {
            if (!observedHandles.contains(materialRequest.getParameterHandle())) {
                throw new IllegalArgumentException(
                        "Material parameter leaf has no request entry: "
                                + materialRequest.getParameterHandle());
            }
        }
    }

    /**
     * @return ExecutionIdentity Execution the batch belongs to
     */
    public ExecutionIdentity getExecutionIdentity() {
        return m_execution_identity;
    }

    /**
     * @return List<ResourceRequestEntry> Immutable entries
     */
    public List<ResourceRequestEntry> getEntries() {
        return m_entries;
    }

    /**
     * @return List<ResourceUpload> Immutable uploads
     */
    public List<ResourceUpload> getUploads() {
        return m_uploads;
    }

    /**
     * @return List<MaterialRepresentationRequest> Immutable material representations
     */
    public List<MaterialRepresentationRequest> getMaterialRequests() {
        return m_material_requests;
    }

    /**
     * @param BarriEww.Core.Rendering.Foundation.ResourceHandle resourceHandle Handle to test
     * @return boolean Whether the batch carries an entry for that handle
     */
    public boolean containsEntry(BarriEww.Core.Rendering.Foundation.ResourceHandle resourceHandle) {
        for (ResourceRequestEntry entry : m_entries) {
            if (entry.getResourceHandle().equals(resourceHandle)) {
                return true;
            }
        }
        return false;
    }
}
