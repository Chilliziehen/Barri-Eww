package BarriEww.Core.Rendering.Execution;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Non-blocking outcome of one advancement attempt. WAITING is a normal result, never an exception,
 * and a lost device is never reported as COMPLETE.
 */
public enum FrameAdvanceStatus {
    PROGRESSED,
    WAITING,
    COMPLETE,
    CANCELLED,
    FAILED,
    DEVICE_LOST
}
