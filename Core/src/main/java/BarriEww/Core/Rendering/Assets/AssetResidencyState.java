package BarriEww.Core.Rendering.Assets;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Business mirror of native residency for one asset content version. It never becomes a second
 * physical allocation or completion authority.
 */
public enum AssetResidencyState {
    UNSCHEDULED,
    PREPARED,
    SUBMITTED,
    COMPLETED,
    FAILED
}
