package top.niunaijun.blackbox.core.env;

import android.os.Build;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import top.niunaijun.blackbox.core.NativeCore;

/**
 * Lightweight, lock-free telemetry registry tracking Java binder/proxy hook health
 * and native JNI hook initialization status for crash logs and Self-Check reports.
 */
public final class EngineHealthRegistry {
    private static final AtomicInteger sInstalledCount = new AtomicInteger(0);
    private static final AtomicInteger sRecoveredCount = new AtomicInteger(0);
    private static final AtomicInteger sFailedCount = new AtomicInteger(0);
    private static final ConcurrentHashMap<String, String> sFailures = new ConcurrentHashMap<>();

    private EngineHealthRegistry() {
    }

    public static void reset() {
        sInstalledCount.set(0);
        sRecoveredCount.set(0);
        sFailedCount.set(0);
        sFailures.clear();
    }

    public static void recordInstalled(String hookName) {
        if (hookName == null) return;
        sInstalledCount.incrementAndGet();
        sFailures.remove(hookName);
    }

    public static void recordRecovered(String hookName) {
        if (hookName == null) return;
        sRecoveredCount.incrementAndGet();
        sFailures.remove(hookName);
    }

    public static void recordFailed(String hookName, String reason) {
        String key = (hookName == null || hookName.isEmpty()) ? "unknown_hook" : hookName;
        String detail = (reason == null || reason.isEmpty()) ? "unknown_error" : reason;
        sFailedCount.incrementAndGet();
        sFailures.put(key, detail);
    }

    public static int getInstalledCount() {
        return sInstalledCount.get();
    }

    public static int getRecoveredCount() {
        return sRecoveredCount.get();
    }

    public static int getFailedCount() {
        return sFailedCount.get();
    }

    public static Map<String, String> getFailures() {
        return Collections.unmodifiableMap(new TreeMap<>(sFailures));
    }

    public static String getNativeJniHookStatus() {
        try {
            String status = NativeCore.getJniHookStatus();
            return (status == null || status.isEmpty()) ? "unknown" : status;
        } catch (Throwable ignored) {
            return "unavailable";
        }
    }

    public static String formatSummary() {
        return "hooks_ok=" + sInstalledCount.get()
                + " recovered=" + sRecoveredCount.get()
                + " failed=" + sFailedCount.get()
                + " jni=" + getNativeJniHookStatus();
    }

    public static String toDiagnosticReport() {
        StringBuilder sb = new StringBuilder();
        sb.append("api: ").append(Build.VERSION.SDK_INT)
                .append(" (Android ").append(Build.VERSION.RELEASE).append(")\n");
        sb.append("native_jni_hook: ").append(getNativeJniHookStatus()).append('\n');
        sb.append("hooks_installed: ").append(sInstalledCount.get()).append('\n');
        sb.append("hooks_recovered: ").append(sRecoveredCount.get()).append('\n');
        sb.append("hooks_failed: ").append(sFailedCount.get());
        Map<String, String> failures = getFailures();
        if (!failures.isEmpty()) {
            sb.append("\nfailed_details:");
            for (Map.Entry<String, String> entry : failures.entrySet()) {
                sb.append("\n  - ").append(entry.getKey()).append(": ").append(entry.getValue());
            }
        }
        return sb.toString();
    }
}
