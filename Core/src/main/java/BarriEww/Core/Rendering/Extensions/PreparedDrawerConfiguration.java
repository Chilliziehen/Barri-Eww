package BarriEww.Core.Rendering.Extensions;

/**
 * @note ThreadSafety: Implementations must be immutable snapshots; the registry reads them from
 * preparation and task-building code without further synchronization.
 * Immutable configuration produced by one trusted helper for one pass. Implementations expose their
 * identity so a reload cannot mix an old configuration with a new implementation.
 */
public interface PreparedDrawerConfiguration {

    /**
     * @return String Stable reverse-domain drawer type identifier
     */
    String getDrawerTypeIdentifier();

    /**
     * @return long Implementation revision that produced this configuration
     */
    long getImplementationRevision();

    /**
     * @note ThreadSafety: Must not mutate the configuration; called during Prepare only.
     * Verifies that the snapshot is complete and internally consistent.
     *
     * @throws IllegalStateException When the snapshot is incomplete or was built for another
     *         configuration version
     */
    void validateImmutableSnapshot();
}
