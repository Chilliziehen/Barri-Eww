package BarriEww.Core.Rendering.Graph;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One complete rendering scope allowed by this execution. A pass may own several scopes, for
 * example one depth scope per shadow view; scopes never share GPU objects.
 */
public final class PreparedRenderingScope {
    private final long m_scope_identifier;
    private final PassAttachmentConfiguration m_attachment_configuration;

    /**
     * @param long scopeIdentifier Stable scope identity inside the pass; positive
     * @param PassAttachmentConfiguration attachmentConfiguration Configuration with at least one
     *        attachment
     * @throws IllegalArgumentException When the identity is not positive or the configuration has
     *         no attachment
     */
    public PreparedRenderingScope(long scopeIdentifier,
                                  PassAttachmentConfiguration attachmentConfiguration) {
        if (scopeIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "scopeIdentifier must be positive: " + scopeIdentifier);
        }
        Objects.requireNonNull(attachmentConfiguration, "attachmentConfiguration");
        if (!attachmentConfiguration.hasAttachments()) {
            throw new IllegalArgumentException(
                    "A prepared rendering scope needs at least one attachment");
        }
        m_scope_identifier = scopeIdentifier;
        m_attachment_configuration = attachmentConfiguration;
    }

    /**
     * @return long Stable scope identity inside the pass
     */
    public long getScopeIdentifier() {
        return m_scope_identifier;
    }

    /**
     * @return PassAttachmentConfiguration Immutable attachment configuration
     */
    public PassAttachmentConfiguration getAttachmentConfiguration() {
        return m_attachment_configuration;
    }
}
