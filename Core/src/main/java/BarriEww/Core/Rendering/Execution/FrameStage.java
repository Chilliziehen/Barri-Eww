package BarriEww.Core.Rendering.Execution;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Core-side work stage of one frame execution. Mapping to a Native execution state is an explicit
 * switch; ordinal order is never a mapping.
 */
public enum FrameStage {
    CREATED,
    PREPARING,
    FROZEN,
    PLANNED,
    RESOLVED,
    BUILDING_TASKS,
    WAITING_FOR_ENQUEUE_DEPENDENCIES,
    RECORDING,
    READY_TO_SUBMIT,
    WAITING_FOR_SUBMISSION_DEPENDENCIES,
    SUBMITTED,
    COMPLETED,
    CANCELLING_BEFORE_SUBMIT,
    FAILED_AFTER_SUBMIT,
    RETIRED,
    DEVICE_ISOLATED
}
