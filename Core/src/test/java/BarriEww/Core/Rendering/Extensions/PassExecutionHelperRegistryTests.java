package BarriEww.Core.Rendering.Extensions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import org.junit.jupiter.api.Test;

/** Unit tests for helper registration, leases and retirement behaviour. */
class PassExecutionHelperRegistryTests {

    private static PassExecutionHelper createHelper(String typeIdentifier, long revision) {
        return new PassExecutionHelper() {
            @Override
            public String getHelperTypeIdentifier() {
                return typeIdentifier;
            }

            @Override
            public long getImplementationRevision() {
                return revision;
            }

            @Override
            public void validatePreparedConfiguration(
                    PreparedDrawerConfiguration configuration) {
                if (configuration.getImplementationRevision() != revision) {
                    throw new IllegalStateException("configuration revision mismatch");
                }
            }
        };
    }

    private static PassExecutionHelperFactory createFactory(String typeIdentifier,
                                                             long revision) {
        return () -> createHelper(typeIdentifier, revision);
    }

    private static PreparedDrawerConfiguration createConfiguration(String typeIdentifier,
                                                                   long revision) {
        return new PreparedDrawerConfiguration() {
            @Override
            public String getDrawerTypeIdentifier() {
                return typeIdentifier;
            }

            @Override
            public long getImplementationRevision() {
                return revision;
            }

            @Override
            public void validateImmutableSnapshot() {
            }
        };
    }

    @Test
    void registrationAcquisitionAndCloseAreBalanced() throws RenderingOperationException {
        PassExecutionHelperRegistry registry = new PassExecutionHelperRegistry();
        registry.register("dev.barrieww.geometry", 1L, 2, createFactory("dev.barrieww.geometry",
                1L));

        HelperRegistrationLease lease = registry.acquire("dev.barrieww.geometry", 1L, 2);
        assertEquals("dev.barrieww.geometry", lease.getHelper().getHelperTypeIdentifier());
        assertEquals(1, registry.getLiveLeaseCount("dev.barrieww.geometry"));
        assertTrue(lease.isOpen());

        lease.close();
        lease.close();
        assertFalse(lease.isOpen());
        assertEquals(0, registry.getLiveLeaseCount("dev.barrieww.geometry"));
        assertTrue(registry.isRegistered("dev.barrieww.geometry"));

        registry.close();
        registry.close();
        assertTrue(registry.isClosed());
        assertFalse(registry.isRegistered("dev.barrieww.geometry"));
        assertThrows(RenderingOperationException.class,
                () -> registry.register("dev.barrieww.other", 1L, 1,
                        createFactory("dev.barrieww.other", 1L)));
        assertThrows(RenderingOperationException.class,
                () -> registry.acquire("dev.barrieww.geometry", 1L, 2));
    }

    @Test
    void duplicateAndInvalidRegistrationsAreRejected() {
        PassExecutionHelperRegistry registry = new PassExecutionHelperRegistry();
        assertThrows(RenderingOperationException.class,
                () -> registry.register(" ", 1L, 1, createFactory("x", 1L)));
        assertThrows(RenderingOperationException.class,
                () -> registry.register("dev.barrieww.geometry", 0L, 1,
                        createFactory("dev.barrieww.geometry", 1L)));
        assertThrows(RenderingOperationException.class,
                () -> registry.register("dev.barrieww.geometry", 1L, 0,
                        createFactory("dev.barrieww.geometry", 1L)));
        try {
            registry.register("dev.barrieww.geometry", 1L, 1,
                    createFactory("dev.barrieww.geometry", 1L));
        } catch (RenderingOperationException unexpectedFailure) {
            throw new AssertionError(unexpectedFailure);
        }
        RenderingOperationException duplicateFailure = assertThrows(
                RenderingOperationException.class,
                () -> registry.register("dev.barrieww.geometry", 1L, 1,
                        createFactory("dev.barrieww.geometry", 1L)));
        assertEquals(RenderingErrorCode.INVALID_ARGUMENT,
                duplicateFailure.getFailure().getErrorCode());
    }

    @Test
    void acquireRejectsUnknownRevisionAndForeignHelperTypes() throws RenderingOperationException {
        PassExecutionHelperRegistry registry = new PassExecutionHelperRegistry();
        registry.register("dev.barrieww.geometry", 2L, 1, createFactory("dev.barrieww.geometry",
                2L));
        registry.register("dev.barrieww.liar", 1L, 1,
                () -> createHelper("dev.barrieww.geometry", 1L));

        RenderingOperationException unknownKeyFailure = assertThrows(
                RenderingOperationException.class,
                () -> registry.acquire("dev.barrieww.geometry", 1L, 1));
        assertEquals(RenderingErrorCode.STALE_HANDLE, unknownKeyFailure.getFailure().getErrorCode());
        assertThrows(RenderingOperationException.class,
                () -> registry.acquire("dev.barrieww.missing", 1L, 1));

        RenderingOperationException typeMismatchFailure = assertThrows(
                RenderingOperationException.class,
                () -> registry.acquire("dev.barrieww.liar", 1L, 1));
        assertEquals(RenderingErrorCode.TYPE_MISMATCH,
                typeMismatchFailure.getFailure().getErrorCode());
        assertEquals(0, registry.getLiveLeaseCount("dev.barrieww.liar"));
    }

    @Test
    void failingFactoryDoesNotCountALease() throws RenderingOperationException {
        PassExecutionHelperRegistry registry = new PassExecutionHelperRegistry();
        registry.register("dev.barrieww.thrower", 1L, 1, () -> {
            throw new RenderingOperationException(new RenderingFailure(
                    RenderingErrorCode.INTERNAL_FAILURE, null, 0L, null, "createHelper",
                    "factory failure", null));
        });

        assertThrows(RenderingOperationException.class,
                () -> registry.acquire("dev.barrieww.thrower", 1L, 1));
        assertEquals(0, registry.getLiveLeaseCount("dev.barrieww.thrower"));

        registry.register("dev.barrieww.empty", 1L, 1, () -> null);
        RenderingOperationException nullHelperFailure = assertThrows(
                RenderingOperationException.class,
                () -> registry.acquire("dev.barrieww.empty", 1L, 1));
        assertEquals(RenderingErrorCode.INTERNAL_FAILURE,
                nullHelperFailure.getFailure().getErrorCode());
    }

    @Test
    void retiringKeepsExistingLeaseAliveUntilItCloses() throws RenderingOperationException {
        PassExecutionHelperRegistry registry = new PassExecutionHelperRegistry();
        registry.register("dev.barrieww.shadow", 1L, 1, createFactory("dev.barrieww.shadow", 1L));
        HelperRegistrationLease lease = registry.acquire("dev.barrieww.shadow", 1L, 1);

        registry.retire("dev.barrieww.shadow");
        assertFalse(registry.isRegistered("dev.barrieww.shadow"));
        assertThrows(RenderingOperationException.class,
                () -> registry.acquire("dev.barrieww.shadow", 1L, 1));
        assertEquals("dev.barrieww.shadow", lease.getHelper().getHelperTypeIdentifier());

        lease.close();
        assertEquals(0, registry.getLiveLeaseCount("dev.barrieww.shadow"));
        assertThrows(RenderingOperationException.class, () -> registry.retire("dev.barrieww.shadow"));
    }

    @Test
    void registryOperationsRejectForeignThreads() throws RenderingOperationException {
        PassExecutionHelperRegistry registry = new PassExecutionHelperRegistry();
        registry.register("dev.barrieww.geometry", 1L, 1, createFactory("dev.barrieww.geometry",
                1L));
        Throwable[] capturedFailure = new Throwable[1];
        Thread otherThread = new Thread(() -> {
            try {
                registry.acquire("dev.barrieww.geometry", 1L, 1);
            } catch (Throwable failure) {
                capturedFailure[0] = failure;
            }
        });
        otherThread.start();
        try {
            otherThread.join();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        assertTrue(capturedFailure[0] instanceof IllegalStateException);

        PreparedDrawerConfiguration configuration = createConfiguration("dev.barrieww.geometry",
                1L);
        HelperRegistrationLease lease = registry.acquire("dev.barrieww.geometry", 1L, 1);
        lease.getHelper().validatePreparedConfiguration(configuration);
        lease.close();
        assertThrows(IllegalStateException.class,
                () -> lease.getHelper().validatePreparedConfiguration(
                        createConfiguration("dev.barrieww.geometry", 9L)));
    }
}
