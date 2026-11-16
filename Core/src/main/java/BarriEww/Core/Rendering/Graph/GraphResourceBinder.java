package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Resources.CanonicalResourceReference;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Resources.LogicalResourceSnapshot;
import BarriEww.Core.Rendering.Resources.ResourceDescription;
import BarriEww.Core.Rendering.Resources.ResourceVersionReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * @note ThreadSafety: Immutable binder; every validation call reads one immutable snapshot and
 * never consults the registry's latest state.
 * Binds declared graph references to canonical leaves of one execution snapshot. Both a direct leaf
 * and a typed collection member resolve through the same canonicalization, so a shared texture can
 * never acquire two identities.
 */
public final class GraphResourceBinder {
    private final LogicalResourceSnapshot m_resource_snapshot;

    /**
     * @param LogicalResourceSnapshot resourceSnapshot Snapshot captured for this execution
     */
    public GraphResourceBinder(LogicalResourceSnapshot resourceSnapshot) {
        m_resource_snapshot = Objects.requireNonNull(resourceSnapshot, "resourceSnapshot");
    }

    /**
     * @return LogicalResourceSnapshot Snapshot this binder resolves against
     */
    public LogicalResourceSnapshot getResourceSnapshot() {
        return m_resource_snapshot;
    }

    /**
     * @param ResourceReference resourceReference Leaf reference to bind
     * @param String sourceDescription Non-blank access label used by diagnostics
     * @return CanonicalResourceReference Canonical leaf and validated range
     * @throws GraphValidationException When the reference is a collection or the range is invalid
     */
    public CanonicalResourceReference bindReference(ResourceReference resourceReference,
                                                    String sourceDescription)
            throws GraphValidationException {
        Objects.requireNonNull(resourceReference, "resourceReference");
        if (resourceReference.getReferenceKind() != ResourceReferenceKind.LEAF) {
            throw validationFailure(RenderingErrorCode.TYPE_MISMATCH, null, 0L,
                    "bindReference", sourceDescription
                            + " must be a leaf reference, not a collection");
        }
        try {
            return m_resource_snapshot.canonicalize(resourceReference.getResourceHandle(),
                    resourceReference.getRange());
        } catch (RenderingOperationException renderingFailure) {
            throw rewrap(renderingFailure, 0L, "bindReference", sourceDescription);
        } catch (IllegalArgumentException rangeFailure) {
            throw validationFailure(RenderingErrorCode.INVALID_RANGE,
                    resourceReference.getResourceHandle(), 0L, "bindReference",
                    sourceDescription + ": " + rangeFailure.getMessage());
        }
    }

    /**
     * @param ResourceReference resourceReference Leaf or collection reference to bind
     * @param GraphDefinition graphDefinition Definition that owns the collection
     * @param String sourceDescription Non-blank access label used by diagnostics
     * @return List<CanonicalResourceReference> Canonical members in deterministic order
     * @throws GraphValidationException When a collection, node or member key cannot be resolved
     */
    public List<CanonicalResourceReference> bindReferenceMembers(
            ResourceReference resourceReference, GraphDefinition graphDefinition,
            String sourceDescription) throws GraphValidationException {
        Objects.requireNonNull(resourceReference, "resourceReference");
        Objects.requireNonNull(graphDefinition, "graphDefinition");
        if (resourceReference.getReferenceKind() == ResourceReferenceKind.LEAF) {
            List<CanonicalResourceReference> singleMember = new ArrayList<>(1);
            singleMember.add(bindReference(resourceReference, sourceDescription));
            return List.copyOf(singleMember);
        }
        ResourceNode resourceNode = findResourceNode(graphDefinition,
                resourceReference.getResourceNodeIdentifier(), sourceDescription);
        List<String> requestedKeys = resourceReference.getMemberKeys();
        List<CanonicalResourceReference> boundMembers = new ArrayList<>();
        if (requestedKeys.isEmpty()) {
            for (ResourceMember member : resourceNode.getMembers()) {
                boundMembers.add(bindMember(member, sourceDescription));
            }
        } else {
            LinkedHashSet<String> pendingKeys = new LinkedHashSet<>(requestedKeys);
            for (ResourceMember member : resourceNode.getMembers()) {
                if (pendingKeys.remove(member.getMemberKey())) {
                    boundMembers.add(bindMember(member, sourceDescription));
                }
            }
            if (!pendingKeys.isEmpty()) {
                throw validationFailure(RenderingErrorCode.STALE_HANDLE, null,
                        resourceNode.getResourceNodeIdentifier(), "bindReferenceMembers",
                        sourceDescription + " requests unknown member keys " + pendingKeys);
            }
        }
        boundMembers.sort(Comparator
                .comparing((CanonicalResourceReference reference) -> reference.getResourceHandle()
                        .getRegistryIdentifier())
                .thenComparingInt(reference -> reference.getResourceHandle().getSlotIndex())
                .thenComparingLong(reference -> reference.getResourceHandle().getSlotGeneration())
                .thenComparing(reference -> reference.getRange().toString()));
        return List.copyOf(boundMembers);
    }

    /**
     * @param ResourceHandle resourceHandle Published leaf handle
     * @return ResourceVersionReference Exact description and content versions
     * @throws GraphValidationException When the handle is not part of the snapshot
     */
    public ResourceVersionReference bindVersions(ResourceHandle resourceHandle)
            throws GraphValidationException {
        try {
            return new ResourceVersionReference(resourceHandle,
                    m_resource_snapshot.getDescriptionRevision(resourceHandle),
                    m_resource_snapshot.getContentVersion(resourceHandle));
        } catch (RenderingOperationException renderingFailure) {
            throw rewrap(renderingFailure, 0L, "bindVersions", "version lookup");
        }
    }

    /**
     * @param ResourceHandle resourceHandle Composite or leaf handle to expand
     * @return List<ResourceHandle> Canonical leaves after dependency expansion
     * @throws GraphValidationException When expansion exceeds its depth or leaf budget
     */
    public List<ResourceHandle> bindLeaves(ResourceHandle resourceHandle)
            throws GraphValidationException {
        try {
            return m_resource_snapshot.enumerateLeaves(resourceHandle);
        } catch (RenderingOperationException renderingFailure) {
            throw rewrap(renderingFailure, 0L, "bindLeaves", "leaf expansion");
        }
    }

    /**
     * @param RenderingDescription renderingDescription Declared accesses of one pass
     * @param GraphDefinition graphDefinition Definition that owns referenced collections
     * @throws GraphValidationException When any declared access cannot be bound
     */
    public void validateAccesses(RenderingDescription renderingDescription,
                                 GraphDefinition graphDefinition) throws GraphValidationException {
        Objects.requireNonNull(renderingDescription, "renderingDescription");
        for (ResourceAccess readAccess : renderingDescription.getReadResources()) {
            bindReferenceMembers(readAccess.getResourceReference(), graphDefinition,
                    readAccess.getSourceDescription());
        }
        for (ResourceAccess writeAccess : renderingDescription.getWriteResources()) {
            bindReferenceMembers(writeAccess.getResourceReference(), graphDefinition,
                    writeAccess.getSourceDescription());
        }
    }

    /**
     * @param ResourceHandle resourceHandle Leaf handle to describe
     * @return ResourceDescription Published description
     * @throws GraphValidationException When the handle is not part of the snapshot
     */
    public ResourceDescription bindDescription(ResourceHandle resourceHandle)
            throws GraphValidationException {
        try {
            return m_resource_snapshot.getDescription(resourceHandle);
        } catch (RenderingOperationException renderingFailure) {
            throw rewrap(renderingFailure, 0L, "bindDescription", "description lookup");
        }
    }

    private CanonicalResourceReference bindMember(ResourceMember member, String sourceDescription)
            throws GraphValidationException {
        try {
            return m_resource_snapshot.canonicalize(member.getResourceHandle(), member.getRange());
        } catch (RenderingOperationException renderingFailure) {
            throw rewrap(renderingFailure, 0L, "bindReferenceMembers", sourceDescription);
        } catch (IllegalArgumentException rangeFailure) {
            throw validationFailure(RenderingErrorCode.INVALID_RANGE, member.getResourceHandle(),
                    0L, "bindReferenceMembers",
                    sourceDescription + ": " + rangeFailure.getMessage());
        }
    }

    private ResourceNode findResourceNode(GraphDefinition graphDefinition,
                                          long resourceNodeIdentifier, String sourceDescription)
            throws GraphValidationException {
        for (ResourceNode resourceNode : graphDefinition.getResourceNodes()) {
            if (resourceNode.getResourceNodeIdentifier() == resourceNodeIdentifier) {
                return resourceNode;
            }
        }
        throw validationFailure(RenderingErrorCode.STALE_HANDLE, null, resourceNodeIdentifier,
                "bindReferenceMembers",
                sourceDescription + " references an unknown resource node");
    }

    private GraphValidationException rewrap(RenderingOperationException renderingFailure,
                                            long passIdentifier, String operationName,
                                            String sourceDescription) {
        RenderingFailure originalFailure = renderingFailure.getFailure();
        return new GraphValidationException(new RenderingFailure(originalFailure.getErrorCode(),
                m_resource_snapshot.getExecutionIdentity(), passIdentifier,
                originalFailure.getResourceHandle(), operationName,
                sourceDescription + ": " + originalFailure.getDetail(),
                originalFailure.getCause()));
    }

    private GraphValidationException validationFailure(RenderingErrorCode errorCode,
                                                       ResourceHandle resourceHandle,
                                                       long passIdentifier, String operationName,
                                                       String detail) {
        return new GraphValidationException(new RenderingFailure(errorCode,
                m_resource_snapshot.getExecutionIdentity(), passIdentifier, resourceHandle,
                operationName, detail, null));
    }
}
