package BarriEww.Core.Rendering.Graph;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Kind of scheduling edge between live passes. The first three are memory hazards; the last three
 * connect the execution entry/exit and are not fake completed GPU passes.
 */
public enum HazardKind {
    READ_AFTER_WRITE,
    WRITE_AFTER_READ,
    WRITE_AFTER_WRITE,
    STATE_TRANSITION,
    EXTERNAL_ENTRY,
    OUTPUT_EXIT
}
