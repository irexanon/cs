package top.niunaijun.blackbox;

import org.junit.Before;
import org.junit.Test;

import java.io.File;

import top.niunaijun.blackbox.core.env.EngineHealthRegistry;
import top.niunaijun.blackbox.core.env.SpacePolicyBridge;
import top.niunaijun.blackbox.utils.LogSender;
import top.niunaijun.blackbox.utils.compat.BuildCompat;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class EngineContractsTest {

    @Before
    public void setUp() {
        EngineHealthRegistry.reset();
    }

    @Test
    public void buildCompat_isAtLeast_handlesReleaseAndPreviewApis() {
        assertFalse(BuildCompat.isAtLeast(32, 0, 33));
        assertTrue(BuildCompat.isAtLeast(32, 1, 33));
        assertTrue(BuildCompat.isAtLeast(33, 0, 33));

        // API 33 must NOT satisfy Android 14 (U = 34)
        assertFalse(BuildCompat.isAtLeast(33, 0, 34));
        assertTrue(BuildCompat.isAtLeast(33, 1, 34));
        assertTrue(BuildCompat.isAtLeast(34, 0, 34));

        // Android 15 (V = 35) and Android 16 (Baklava = 36)
        assertFalse(BuildCompat.isAtLeast(34, 0, 35));
        assertTrue(BuildCompat.isAtLeast(35, 0, 35));
        assertFalse(BuildCompat.isAtLeast(35, 0, 36));
        assertTrue(BuildCompat.isAtLeast(35, 1, 36));
        assertTrue(BuildCompat.isAtLeast(36, 0, 36));
    }

    @Test
    public void spacePolicyBridge_canonicalPermission_normalizesSubPermissions() {
        assertEquals(
                "android.permission.CAMERA",
                SpacePolicyBridge.canonicalPermission("android.permission.CAMERA")
        );
        assertEquals(
                "android.permission.RECORD_AUDIO",
                SpacePolicyBridge.canonicalPermission("android.permission.RECORD_AUDIO")
        );
        assertEquals(
                "android.permission.ACCESS_FINE_LOCATION",
                SpacePolicyBridge.canonicalPermission("android.permission.ACCESS_COARSE_LOCATION")
        );
        assertEquals(
                "android.permission.ACCESS_FINE_LOCATION",
                SpacePolicyBridge.canonicalPermission("android.permission.ACCESS_BACKGROUND_LOCATION")
        );
        assertEquals(
                "android.permission.READ_CONTACTS",
                SpacePolicyBridge.canonicalPermission("android.permission.WRITE_CONTACTS")
        );
        assertEquals(
                "android.permission.READ_EXTERNAL_STORAGE",
                SpacePolicyBridge.canonicalPermission("android.permission.READ_MEDIA_IMAGES")
        );
        assertEquals(
                "android.permission.READ_EXTERNAL_STORAGE",
                SpacePolicyBridge.canonicalPermission("android.permission.READ_MEDIA_VIDEO")
        );
        assertEquals(
                "android.permission.READ_EXTERNAL_STORAGE",
                SpacePolicyBridge.canonicalPermission("android.permission.READ_MEDIA_AUDIO")
        );
        assertNull(SpacePolicyBridge.canonicalPermission(null));
        assertNull(SpacePolicyBridge.canonicalPermission("android.permission.INTERNET"));
    }

    @Test
    public void engineHealthRegistry_tracksCountsAndClearsRecoveredFailures() {
        EngineHealthRegistry.recordInstalled("IActivityManagerProxy");
        EngineHealthRegistry.recordInstalled("IPackageManagerProxy");
        EngineHealthRegistry.recordFailed("WebViewProxy", "ClassNotFoundException");
        assertEquals(2, EngineHealthRegistry.getInstalledCount());
        assertEquals(1, EngineHealthRegistry.getFailedCount());
        assertEquals("ClassNotFoundException", EngineHealthRegistry.getFailures().get("WebViewProxy"));

        EngineHealthRegistry.recordRecovered("WebViewProxy");
        assertEquals(1, EngineHealthRegistry.getRecoveredCount());
        assertTrue(EngineHealthRegistry.getFailures().isEmpty());

        String summary = EngineHealthRegistry.formatSummary();
        assertTrue(summary.contains("hooks_ok=2"));
        assertTrue(summary.contains("recovered=1"));
        assertTrue(summary.contains("failed=1"));
        assertTrue(summary.contains("jni="));

        String report = EngineHealthRegistry.toDiagnosticReport();
        assertTrue(report.contains("hooks_installed: 2"));
        assertTrue(report.contains("hooks_recovered: 1"));
        assertTrue(report.contains("native_jni_hook:"));
    }

    @Test
    public void logSender_remoteEndpointIsDisabled() {
        String result = LogSender.send("123456", new File("/nonexistent.log"), "test");
        assertEquals(LogSender.DISABLED_MESSAGE, result);
    }
}
