package BarriEww.Core.Rendering.Assets;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Observable load state of one asset version. It never claims that GPU residency completed.
 */
public enum AssetLoadState {
    UNREQUESTED,
    QUEUED,
    LOADING,
    WAITING_DEPENDENCIES,
    PUBLISHED,
    RELOADING,
    FAILED,
    RELEASE_REQUESTED
}
