package BarriEww.Core.Rendering.Extensions;

import BarriEww.Core.Rendering.Foundation.CloseableLease;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * @note ThreadSafety: One lease is owned by one execution; closing it twice is idempotent.
 * Keeps one helper alive. The registry is told only when the last lease of a retired registration
 * closes, so a reload never unloads an implementation that an execution still uses.
 */
public final class HelperRegistrationLease implements CloseableLease {
    private final PassExecutionHelper m_helper;
    private final HelperRegistration m_registration;
    private final Consumer<HelperRegistration> m_release_action;
    private boolean m_is_open = true;

    HelperRegistrationLease(PassExecutionHelper helper, HelperRegistration registration,
                            Consumer<HelperRegistration> releaseAction) {
        m_helper = Objects.requireNonNull(helper, "helper");
        m_registration = Objects.requireNonNull(registration, "registration");
        m_release_action = Objects.requireNonNull(releaseAction, "releaseAction");
    }

    /**
     * @return PassExecutionHelper Helper owned by this lease
     */
    public PassExecutionHelper getHelper() {
        return m_helper;
    }

    /**
     * @return String Registered type identifier
     */
    public String getTypeIdentifier() {
        return m_registration.getTypeIdentifier();
    }

    /**
     * @return long Registered implementation revision
     */
    public long getImplementationRevision() {
        return m_registration.getImplementationRevision();
    }

    /**
     * @return int Registered configuration schema version
     */
    public int getConfigurationSchemaVersion() {
        return m_registration.getConfigurationSchemaVersion();
    }

    /**
     * @return boolean Whether this lease still holds its helper
     */
    @Override
    public boolean isOpen() {
        return m_is_open;
    }

    /**
     * @note ThreadSafety: Idempotent; the second call releases nothing.
     * Releases the helper and, when the registration is retired, lets the registry drop it.
     */
    @Override
    public void close() {
        if (!m_is_open) {
            return;
        }
        m_is_open = false;
        m_release_action.accept(m_registration);
    }
}
