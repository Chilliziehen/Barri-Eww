package BarriEww.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * @note ThreadSafety: Methods synchronize on the registry; closing happens on Minecraft's render
 * thread during surface or device teardown.
 * Process-level list of hosts whose surface may already be gone when the Vulkan device is destroyed.
 * The device-close hook uses it as a fallback so a native runtime is never left alive across device
 * destruction; every host close is idempotent.
 */
public final class RenderingRuntimeHostRegistry {
    private static final List<RenderingRuntimeHost> m_hosts = new ArrayList<>();

    private RenderingRuntimeHostRegistry() {
    }

    /**
     * @param RenderingRuntimeHost host Host to track until it is closed
     */
    public static void register(RenderingRuntimeHost host) {
        synchronized (m_hosts) {
            m_hosts.add(host);
        }
    }

    /**
     * @param RenderingRuntimeHost host Host that closed itself
     */
    public static void unregister(RenderingRuntimeHost host) {
        synchronized (m_hosts) {
            m_hosts.remove(host);
        }
    }

    /**
     * @return int Number of hosts still tracked
     */
    public static int getRegisteredCount() {
        synchronized (m_hosts) {
            return m_hosts.size();
        }
    }

    /**
     * @note ThreadSafety: Called at Vulkan device close HEAD, before Minecraft destroys the device.
     * Closes every tracked host so no native runtime outlives the device it borrowed.
     *
     * @return int Number of hosts closed by this call
     */
    public static int closeAll() {
        final List<RenderingRuntimeHost> hostsToClose;
        synchronized (m_hosts) {
            hostsToClose = new ArrayList<>(m_hosts);
            m_hosts.clear();
        }
        for (RenderingRuntimeHost host : hostsToClose) {
            host.close();
        }
        return hostsToClose.size();
    }

    /**
     * @note ThreadSafety: Test-only reset; never used by the game path.
     */
    static void clearForTest() {
        synchronized (m_hosts) {
            m_hosts.clear();
        }
    }
}
