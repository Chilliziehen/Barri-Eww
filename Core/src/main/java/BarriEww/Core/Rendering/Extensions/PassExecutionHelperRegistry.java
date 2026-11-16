package BarriEww.Core.Rendering.Extensions;

import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * @note ThreadSafety: Coordination-thread only. Registration, acquisition, retirement and close
 * must run on the thread that constructed the registry; leases are closed by their owners.
 * Owns trusted helper factories keyed by type identifier, implementation revision and
 * configuration schema version. A retired registration stops accepting new leases but keeps the
 * implementation loaded until its last lease closes.
 */
public final class PassExecutionHelperRegistry {
    private static final int m_maximum_type_identifier_length = 128;

    private final Thread m_owner_thread;
    private final Map<String, HelperRegistration> m_registrations = new LinkedHashMap<>();
    private boolean m_is_closed;

    /**
     * @note ThreadSafety: Construction is single-threaded; the instance is bound to that thread.
     * Creates an empty registry owned by the calling coordination thread.
     */
    public PassExecutionHelperRegistry() {
        m_owner_thread = Thread.currentThread();
    }

    /**
     * @param String typeIdentifier Stable reverse-domain helper type identifier
     * @param long implementationRevision Implementation revision; positive
     * @param int configurationSchemaVersion Configuration schema version; positive
     * @param PassExecutionHelperFactory factory Factory that creates one helper per execution
     * @throws RenderingOperationException When the identifier, revisions or duplicate registration
     *         are rejected
     */
    public void register(String typeIdentifier, long implementationRevision,
                         int configurationSchemaVersion, PassExecutionHelperFactory factory)
            throws RenderingOperationException {
        requireCoordinationThread();
        if (m_is_closed) {
            throw registrationFailure(RenderingErrorCode.STALE_HANDLE, typeIdentifier,
                    "register", "registry is closed");
        }
        if (typeIdentifier == null || typeIdentifier.isBlank()
                || typeIdentifier.length() > m_maximum_type_identifier_length) {
            throw registrationFailure(RenderingErrorCode.INVALID_ARGUMENT, typeIdentifier,
                    "register", "type identifier is blank or exceeds its budget");
        }
        if (implementationRevision <= 0L || configurationSchemaVersion <= 0) {
            throw registrationFailure(RenderingErrorCode.INVALID_ARGUMENT, typeIdentifier,
                    "register", "revision and schema version must be positive");
        }
        Objects.requireNonNull(factory, "factory");
        if (m_registrations.containsKey(typeIdentifier)) {
            throw registrationFailure(RenderingErrorCode.INVALID_ARGUMENT, typeIdentifier,
                    "register", "a helper with this type identifier is already registered");
        }
        m_registrations.put(typeIdentifier,
                new HelperRegistration(typeIdentifier, implementationRevision,
                        configurationSchemaVersion, factory));
    }

    /**
     * @param String typeIdentifier Registered type identifier
     * @param long implementationRevision Registered implementation revision
     * @param int configurationSchemaVersion Registered configuration schema version
     * @return HelperRegistrationLease Lease owning one freshly created helper
     * @throws RenderingOperationException When the key is unknown, retired, or the factory fails
     */
    public HelperRegistrationLease acquire(String typeIdentifier, long implementationRevision,
                                           int configurationSchemaVersion)
            throws RenderingOperationException {
        requireCoordinationThread();
        if (m_is_closed) {
            throw registrationFailure(RenderingErrorCode.STALE_HANDLE, typeIdentifier, "acquire",
                    "registry is closed");
        }
        HelperRegistration registration = m_registrations.get(typeIdentifier);
        if (registration == null
                || !registration.matches(typeIdentifier, implementationRevision,
                        configurationSchemaVersion)) {
            throw registrationFailure(RenderingErrorCode.STALE_HANDLE, typeIdentifier, "acquire",
                    "no registration matches the requested revision and schema");
        }
        if (registration.isRetired()) {
            throw registrationFailure(RenderingErrorCode.STALE_HANDLE, typeIdentifier, "acquire",
                    "registration is retired");
        }
        PassExecutionHelper helper = registration.getFactory().createHelper();
        if (helper == null) {
            throw registrationFailure(RenderingErrorCode.INTERNAL_FAILURE, typeIdentifier,
                    "acquire", "factory returned no helper");
        }
        if (!typeIdentifier.equals(helper.getHelperTypeIdentifier())) {
            throw registrationFailure(RenderingErrorCode.TYPE_MISMATCH, typeIdentifier, "acquire",
                    "factory returned a helper of another type");
        }
        registration.retain();
        return new HelperRegistrationLease(helper, registration, this::releaseLease);
    }

    /**
     * @param String typeIdentifier Type identifier to retire
     * @throws RenderingOperationException When the identifier is unknown
     */
    public void retire(String typeIdentifier) throws RenderingOperationException {
        requireCoordinationThread();
        HelperRegistration registration = m_registrations.get(typeIdentifier);
        if (registration == null) {
            throw registrationFailure(RenderingErrorCode.STALE_HANDLE, typeIdentifier, "retire",
                    "no registration uses this type identifier");
        }
        registration.markRetired();
        removeWhenDrained(registration);
    }

    /**
     * @param String typeIdentifier Registered type identifier
     * @return int Live leases currently held for that registration
     */
    public int getLiveLeaseCount(String typeIdentifier) {
        HelperRegistration registration = m_registrations.get(typeIdentifier);
        return registration == null ? 0 : registration.getLiveLeaseCount();
    }

    /**
     * @param String typeIdentifier Registered type identifier
     * @return boolean Whether the registration still accepts new leases
     */
    public boolean isRegistered(String typeIdentifier) {
        HelperRegistration registration = m_registrations.get(typeIdentifier);
        return registration != null && !registration.isRetired();
    }

    /**
     * @return boolean Whether the registry refuses further registrations and leases
     */
    public boolean isClosed() {
        return m_is_closed;
    }

    /**
     * @note ThreadSafety: Idempotent on the coordination thread.
     * Refuses new work. Live leases keep their helpers; the registry clears its map only when no
     * lease remains, so an implementation is never unloaded while an execution still uses it.
     */
    public void close() {
        requireCoordinationThread();
        if (m_is_closed) {
            return;
        }
        m_is_closed = true;
        for (HelperRegistration registration : m_registrations.values()) {
            registration.markRetired();
        }
        m_registrations.values().removeIf(registration ->
                registration.getLiveLeaseCount() == 0);
    }

    private void releaseLease(HelperRegistration registration) {
        boolean isDrained = registration.release();
        if (isDrained) {
            removeWhenDrained(registration);
        }
    }

    private void removeWhenDrained(HelperRegistration registration) {
        if (registration.isRetired() && registration.getLiveLeaseCount() == 0) {
            registration.markRemoved();
            m_registrations.remove(registration.getTypeIdentifier());
        }
    }

    private void requireCoordinationThread() {
        if (Thread.currentThread() != m_owner_thread) {
            throw new IllegalStateException(
                    "Helper registry operations must run on the coordination thread");
        }
    }

    private RenderingOperationException registrationFailure(RenderingErrorCode errorCode,
                                                             String typeIdentifier,
                                                             String operationName,
                                                             String detail) {
        return new RenderingOperationException(new RenderingFailure(errorCode, null, 0L, null,
                operationName, typeIdentifier == null ? detail
                        : typeIdentifier + ": " + detail, null));
    }
}
