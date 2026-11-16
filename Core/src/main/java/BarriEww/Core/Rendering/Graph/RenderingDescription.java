package BarriEww.Core.Rendering.Graph;

import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Declares the reads, the writes, the execution helper and the attachment template of one pass.
 * Resources are never hidden inside the helper reference.
 */
public final class RenderingDescription {
    private final List<ResourceAccess> m_read_resources;
    private final List<ResourceAccess> m_write_resources;
    private final HelperReference m_execution_helper;
    private final PassAttachmentConfiguration m_attachment_configuration;

    /**
     * @param List<ResourceAccess> readResources Accesses that include reads
     * @param List<ResourceAccess> writeResources Accesses that include writes
     * @param HelperReference executionHelper Trusted helper reference, or null for none
     * @param PassAttachmentConfiguration attachmentConfiguration Default scope template
     * @throws IllegalArgumentException When a list holds an access of the wrong mode
     */
    public RenderingDescription(List<ResourceAccess> readResources,
                                List<ResourceAccess> writeResources,
                                HelperReference executionHelper,
                                PassAttachmentConfiguration attachmentConfiguration) {
        List<ResourceAccess> copiedReadResources = List.copyOf(
                Objects.requireNonNull(readResources, "readResources"));
        List<ResourceAccess> copiedWriteResources = List.copyOf(
                Objects.requireNonNull(writeResources, "writeResources"));
        for (ResourceAccess readAccess : copiedReadResources) {
            if (!readAccess.getAccessMode().includesRead()) {
                throw new IllegalArgumentException(
                        "Read list holds an access without a read mode: " + readAccess);
            }
        }
        for (ResourceAccess writeAccess : copiedWriteResources) {
            if (!writeAccess.getAccessMode().includesWrite()) {
                throw new IllegalArgumentException(
                        "Write list holds an access without a write mode: " + writeAccess);
            }
        }
        m_read_resources = copiedReadResources;
        m_write_resources = copiedWriteResources;
        m_execution_helper = executionHelper;
        m_attachment_configuration = attachmentConfiguration;
    }

    /**
     * @return List<ResourceAccess> Immutable accesses that include reads
     */
    public List<ResourceAccess> getReadResources() {
        return m_read_resources;
    }

    /**
     * @return List<ResourceAccess> Immutable accesses that include writes
     */
    public List<ResourceAccess> getWriteResources() {
        return m_write_resources;
    }

    /**
     * @return HelperReference Trusted helper reference, or null
     */
    public HelperReference getExecutionHelper() {
        return m_execution_helper;
    }

    /**
     * @return PassAttachmentConfiguration Default scope template, or null
     */
    public PassAttachmentConfiguration getAttachmentConfiguration() {
        return m_attachment_configuration;
    }
}
