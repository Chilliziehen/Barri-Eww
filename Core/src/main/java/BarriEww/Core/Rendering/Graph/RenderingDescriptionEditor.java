package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Extensions.PreparedDrawerConfiguration;
import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Coordination-thread only and valid for one Prepare of one pass. Every mutator
 * fails after finish.
 * Single writer of one prepared pass: it copies the definition template, accepts dynamic accesses,
 * outputs and rendering scopes, and publishes exactly one immutable result.
 */
public final class RenderingDescriptionEditor {
    private final GraphPreparationTransaction m_transaction;
    private final RenderPassNode m_pass_node;
    private final ArrayList<ResourceAccess> m_read_resources;
    private final ArrayList<ResourceAccess> m_write_resources;
    private PassAttachmentConfiguration m_attachment_configuration;
    private final ArrayList<GraphOutputDeclaration> m_output_declarations = new ArrayList<>();
    private final LinkedHashMap<Long, PreparedRenderingScope> m_rendering_scopes =
            new LinkedHashMap<>();
    private boolean m_is_finished;
    private PreparedPass m_result;

    RenderingDescriptionEditor(GraphPreparationTransaction transaction, RenderPassNode passNode) {
        m_transaction = Objects.requireNonNull(transaction, "transaction");
        m_pass_node = Objects.requireNonNull(passNode, "passNode");
        RenderingDescription renderingDescription = passNode.getRenderingDescription();
        m_read_resources = new ArrayList<>(renderingDescription.getReadResources());
        m_write_resources = new ArrayList<>(renderingDescription.getWriteResources());
        m_attachment_configuration = renderingDescription.getAttachmentConfiguration();
        if (m_attachment_configuration != null && m_attachment_configuration.hasAttachments()) {
            m_rendering_scopes.put(passNode.getPassIdentifier(), new PreparedRenderingScope(
                    passNode.getPassIdentifier(), m_attachment_configuration));
        }
    }

    /**
     * @param ResourceAccess resourceAccess Access to declare for this pass
     * @throws GraphValidationException When the editor is no longer writable
     */
    public void addAccess(ResourceAccess resourceAccess) throws GraphValidationException {
        assertWritable();
        Objects.requireNonNull(resourceAccess, "resourceAccess");
        if (resourceAccess.getAccessMode().includesRead()) {
            m_read_resources.add(resourceAccess);
        }
        if (resourceAccess.getAccessMode().includesWrite()) {
            m_write_resources.add(resourceAccess);
        }
    }

    /**
     * @throws GraphValidationException When the editor is no longer writable
     */
    public void clearAccesses() throws GraphValidationException {
        assertWritable();
        m_read_resources.clear();
        m_write_resources.clear();
    }

    /**
     * @param GraphOutputDeclaration outputDeclaration Dynamic output of this pass
     * @throws GraphValidationException When the editor is no longer writable or the name repeats
     */
    public void addOutputDeclaration(GraphOutputDeclaration outputDeclaration)
            throws GraphValidationException {
        assertWritable();
        if (outputDeclaration == null) {
            throw validationFailure(RenderingErrorCode.INVALID_ARGUMENT,
                    "addOutputDeclaration", "output declaration must not be null");
        }
        for (GraphOutputDeclaration existingOutput : m_output_declarations) {
            if (existingOutput.getOutputName().equals(outputDeclaration.getOutputName())) {
                throw validationFailure(RenderingErrorCode.INVALID_ARGUMENT,
                        "addOutputDeclaration", "duplicate output name "
                                + outputDeclaration.getOutputName());
            }
        }
        m_output_declarations.add(outputDeclaration);
    }

    /**
     * @param PassAttachmentConfiguration attachmentConfiguration Replacement default scope, or null
     * @throws GraphValidationException When the editor is no longer writable
     */
    public void setAttachments(PassAttachmentConfiguration attachmentConfiguration)
            throws GraphValidationException {
        assertWritable();
        m_attachment_configuration = attachmentConfiguration;
        if (attachmentConfiguration != null && attachmentConfiguration.hasAttachments()) {
            m_rendering_scopes.put(m_pass_node.getPassIdentifier(), new PreparedRenderingScope(
                    m_pass_node.getPassIdentifier(), attachmentConfiguration));
        } else {
            m_rendering_scopes.remove(m_pass_node.getPassIdentifier());
        }
    }

    /**
     * @param PassAttachmentConfiguration attachmentConfiguration Attachment set of the new scope
     * @return long Freshly issued scope identity
     * @throws GraphValidationException When the configuration has no attachments or the editor is
     *         no longer writable
     */
    public long addRenderingScope(PassAttachmentConfiguration attachmentConfiguration)
            throws GraphValidationException {
        assertWritable();
        Objects.requireNonNull(attachmentConfiguration, "attachmentConfiguration");
        if (!attachmentConfiguration.hasAttachments()) {
            throw validationFailure(RenderingErrorCode.INVALID_ARGUMENT, "addRenderingScope",
                    "a rendering scope needs at least one attachment");
        }
        long scopeIdentifier = m_transaction.allocateRenderingScopeIdentifier(
                m_pass_node.getPassIdentifier());
        while (scopeIdentifier == m_pass_node.getPassIdentifier()
                || m_rendering_scopes.containsKey(scopeIdentifier)) {
            // The default scope uses the pass identity; never let an issued scope collide with it.
            scopeIdentifier = m_transaction.allocateRenderingScopeIdentifier(
                    m_pass_node.getPassIdentifier());
        }
        m_rendering_scopes.put(scopeIdentifier,
                new PreparedRenderingScope(scopeIdentifier, attachmentConfiguration));
        return scopeIdentifier;
    }

    /**
     * @param long resourceNodeIdentifier Collection to edit
     * @param List<ResourceMember> members Replacement members
     * @throws GraphValidationException When the pass is not the provider or the editor is closed
     */
    public void replaceResourceMembers(long resourceNodeIdentifier, List<ResourceMember> members)
            throws GraphValidationException {
        assertWritable();
        m_transaction.replaceResourceMembers(m_pass_node.getPassIdentifier(),
                resourceNodeIdentifier, members);
    }

    /**
     * @param long resourceNodeIdentifier Collection to read
     * @return ResourceNode Current immutable collection candidate
     * @throws GraphValidationException When the collection is unknown
     */
    public ResourceNode readResourceNode(long resourceNodeIdentifier)
            throws GraphValidationException {
        assertWritable();
        return m_transaction.readResourceNode(resourceNodeIdentifier);
    }

    /**
     * @param boolean isEnabled Whether the pass generates tasks
     * @param MaterialSelectionSnapshot materialSelectionSnapshot Material selections of this pass
     * @param List<PreparedDrawerConfiguration> drawerConfigurations Trusted drawer configurations
     * @param long estimatedTaskCount Estimated task count; not a hard bound
     * @return PreparedPass Published immutable result of this pass
     * @throws GraphValidationException When the editor is closed, the snapshot belongs to another
     *         execution, a drawer configuration is invalid, or a scope contradicts an access
     */
    public PreparedPass finish(boolean isEnabled,
                               MaterialSelectionSnapshot materialSelectionSnapshot,
                               List<PreparedDrawerConfiguration> drawerConfigurations,
                               long estimatedTaskCount) throws GraphValidationException {
        assertWritable();
        Objects.requireNonNull(materialSelectionSnapshot, "materialSelectionSnapshot");
        if (!materialSelectionSnapshot.getExecutionIdentity()
                .equals(m_transaction.getExecutionIdentity())) {
            throw validationFailure(RenderingErrorCode.INVALID_ARGUMENT, "finish",
                    "material selection snapshot belongs to another execution");
        }
        List<PreparedDrawerConfiguration> copiedConfigurations = List.copyOf(
                Objects.requireNonNull(drawerConfigurations, "drawerConfigurations"));
        for (PreparedDrawerConfiguration configuration : copiedConfigurations) {
            configuration.validateImmutableSnapshot();
        }
        List<ResourceAccess> mergedReadAccesses = new ArrayList<>(m_read_resources);
        List<ResourceAccess> mergedWriteAccesses = new ArrayList<>(m_write_resources);
        for (ResourceAccess materialAccess
                : materialSelectionSnapshot.getAccessDeclarations()) {
            if (materialAccess.getAccessMode().includesRead()) {
                mergedReadAccesses.add(materialAccess);
            }
            if (materialAccess.getAccessMode().includesWrite()) {
                mergedWriteAccesses.add(materialAccess);
            }
        }
        for (PreparedRenderingScope renderingScope : m_rendering_scopes.values()) {
            addAttachmentAccesses(renderingScope.getAttachmentConfiguration(), mergedReadAccesses,
                    mergedWriteAccesses);
        }
        RenderingDescription frozenDescription = new RenderingDescription(mergedReadAccesses,
                mergedWriteAccesses, m_pass_node.getRenderingDescription().getExecutionHelper(),
                m_attachment_configuration);
        List<PreparedRenderingScope> frozenScopes = List.copyOf(m_rendering_scopes.values());
        PreparedPass preparedPass = new PreparedPass(m_pass_node.getPassIdentifier(),
                m_transaction.getTransactionIdentifier(), isEnabled, frozenDescription,
                materialSelectionSnapshot, copiedConfigurations, estimatedTaskCount,
                m_output_declarations, frozenScopes);
        m_transaction.acceptPreparedPass(preparedPass);
        m_is_finished = true;
        m_result = preparedPass;
        return preparedPass;
    }

    PreparedPass getFinishedResult() {
        if (!m_is_finished || m_result == null) {
            throw new IllegalStateException("The editor has no finished result");
        }
        return m_result;
    }

    private void addAttachmentAccesses(PassAttachmentConfiguration attachmentConfiguration,
                                       List<ResourceAccess> readAccesses,
                                       List<ResourceAccess> writeAccesses) {
        for (AttachmentConfiguration attachment : attachmentConfiguration.getColorAttachments()) {
            addAttachmentAccess(attachment, ResourceUsage.COLOR_ATTACHMENT, readAccesses,
                    writeAccesses);
        }
        attachmentConfiguration.getDepthStencilAttachment().ifPresent(depthAttachment ->
                addAttachmentAccess(depthAttachment, ResourceUsage.DEPTH_STENCIL_ATTACHMENT,
                        readAccesses, writeAccesses));
    }

    private void addAttachmentAccess(AttachmentConfiguration attachment,
                                     ResourceUsage attachmentUsage,
                                     List<ResourceAccess> readAccesses,
                                     List<ResourceAccess> writeAccesses) {
        ResourceAccess attachmentAccess;
        if (attachment.isReadOnly()) {
            attachmentAccess = new ResourceAccess(attachment.getResourceReference(),
                    AccessMode.READ, attachmentUsage, InitializationAction.NONE,
                    WriteCoverage.NO_DEFINED_CONTENT, attachment.getStorePolicy(),
                    "attachment scope");
            readAccesses.add(attachmentAccess);
            return;
        }
        switch (attachment.getLoadPolicy()) {
            case LOAD -> attachmentAccess = new ResourceAccess(attachment.getResourceReference(),
                    AccessMode.READ_WRITE, attachmentUsage, InitializationAction.NONE,
                    WriteCoverage.PRESERVE_UNWRITTEN, attachment.getStorePolicy(),
                    "attachment scope");
            case CLEAR -> attachmentAccess = new ResourceAccess(attachment.getResourceReference(),
                    AccessMode.WRITE, attachmentUsage, InitializationAction.CLEAR,
                    WriteCoverage.FULL_RANGE, attachment.getStorePolicy(), "attachment scope");
            default -> attachmentAccess = new ResourceAccess(attachment.getResourceReference(),
                    AccessMode.WRITE, attachmentUsage, InitializationAction.DISCARD,
                    attachment.getDrawWriteCoverage(), attachment.getStorePolicy(),
                    "attachment scope");
        }
        if (attachmentAccess.getAccessMode().includesRead()) {
            readAccesses.add(attachmentAccess);
        }
        writeAccesses.add(attachmentAccess);
    }

    private void assertWritable() throws GraphValidationException {
        if (m_is_finished) {
            throw validationFailure(RenderingErrorCode.INVALID_ARGUMENT, "editor",
                    "editor is already finished");
        }
        m_transaction.assertOwnerAndOpen(m_pass_node.getPassIdentifier());
    }

    private GraphValidationException validationFailure(RenderingErrorCode errorCode,
                                                       String operationName, String detail) {
        return new GraphValidationException(new RenderingFailure(errorCode,
                m_transaction.getExecutionIdentity(), m_pass_node.getPassIdentifier(), null,
                operationName, detail, null));
    }
}
