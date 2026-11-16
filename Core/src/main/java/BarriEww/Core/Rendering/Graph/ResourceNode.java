package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Logical definition snapshot of a symbolic resource collection. It owns no backing and removing
 * members only withdraws future demand; it never destroys textures used by older frames.
 */
public final class ResourceNode {
    private final long m_resource_node_identifier;
    private final long m_provider_pass_identifier;
    private final long m_definition_revision;
    private final List<ResourceMember> m_members;

    /**
     * @param long resourceNodeIdentifier Stable collection identity; positive
     * @param long providerPassIdentifier Pass allowed to edit it; zero for definition-time sets
     * @param long definitionRevision Revision of this member set; positive
     * @param List<ResourceMember> members Members with unique stable keys
     * @throws IllegalArgumentException When an identity is out of range or a key repeats
     */
    public ResourceNode(long resourceNodeIdentifier, long providerPassIdentifier,
                        long definitionRevision, List<ResourceMember> members) {
        if (resourceNodeIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "resourceNodeIdentifier must be positive: " + resourceNodeIdentifier);
        }
        if (providerPassIdentifier < 0L) {
            throw new IllegalArgumentException(
                    "providerPassIdentifier must not be negative: " + providerPassIdentifier);
        }
        if (definitionRevision <= 0L) {
            throw new IllegalArgumentException(
                    "definitionRevision must be positive: " + definitionRevision);
        }
        List<ResourceMember> copiedMembers = List.copyOf(
                Objects.requireNonNull(members, "members"));
        Set<String> observedKeys = new HashSet<>();
        for (ResourceMember member : copiedMembers) {
            if (!observedKeys.add(member.getMemberKey())) {
                throw new IllegalArgumentException("Duplicate member key: " + member.getMemberKey());
            }
        }
        m_resource_node_identifier = resourceNodeIdentifier;
        m_provider_pass_identifier = providerPassIdentifier;
        m_definition_revision = definitionRevision;
        m_members = copiedMembers;
    }

    /**
     * @return long Stable collection identity
     */
    public long getResourceNodeIdentifier() {
        return m_resource_node_identifier;
    }

    /**
     * @return long Pass allowed to edit this collection; zero for definition-time sets
     */
    public long getProviderPassIdentifier() {
        return m_provider_pass_identifier;
    }

    /**
     * @return long Revision of this member set
     */
    public long getDefinitionRevision() {
        return m_definition_revision;
    }

    /**
     * @return List<ResourceMember> Immutable member list
     */
    public List<ResourceMember> getMembers() {
        return m_members;
    }

    /**
     * @param String memberKey Stable key to look up
     * @return Optional<ResourceMember> Matching member, or empty
     */
    public Optional<ResourceMember> findMember(String memberKey) {
        for (ResourceMember member : m_members) {
            if (member.getMemberKey().equals(memberKey)) {
                return Optional.of(member);
            }
        }
        return Optional.empty();
    }

    /**
     * @param List<ResourceMember> members Replacement members
     * @param long issuedRevision Revision previously issued by the identity allocator
     * @return ResourceNode This instance when nothing changed, otherwise the new revision
     * @throws GraphValidationException When the revision does not advance
     */
    public ResourceNode withMembers(List<ResourceMember> members, long issuedRevision)
            throws GraphValidationException {
        List<ResourceMember> copiedMembers = List.copyOf(
                Objects.requireNonNull(members, "members"));
        if (copiedMembers.equals(m_members)) {
            return this;
        }
        if (issuedRevision <= m_definition_revision) {
            throw new GraphValidationException(new RenderingFailure(
                    RenderingErrorCode.BUDGET_EXCEEDED, null, m_provider_pass_identifier, null,
                    "ResourceNode.withMembers", "issued revision " + issuedRevision
                            + " must exceed " + m_definition_revision, null));
        }
        return new ResourceNode(m_resource_node_identifier, m_provider_pass_identifier,
                issuedRevision, copiedMembers);
    }

    @Override
    public String toString() {
        return "ResourceNode[id=" + m_resource_node_identifier + ", provider="
                + m_provider_pass_identifier + ", revision=" + m_definition_revision
                + ", members=" + m_members.size() + "]";
    }
}
