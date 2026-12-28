package com.silospace.engine.fake.service.context.providers;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.IInterface;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.app.BActivityThread;
import com.silospace.engine.core.device.DeviceProfile;
import com.silospace.engine.core.device.DeviceProfileManager;
import com.silospace.engine.fake.hook.ClassInvocationStub;
import com.silospace.engine.utils.AttributionSourceUtils;
import com.silospace.engine.utils.Slog;

/**
 * Intercepts system providers ("settings", "media", "telephony").
 *
 * For "settings" calls/queries/writes, provides per-clone isolation matching
 * c.apk's SettingsProviderProxy:
 * - Spoofs android_id, Huawei/Honor pps_oaid / pps_track_limit, Bluetooth MAC/name,
 *   device_name, adb_enabled, development_settings_enabled, user_setup_complete.
 * - Isolates third-party tracking SDK Settings keys (Baidu, NetEase, Tencent MTA/TPNS,
 *   Shumei, TalkingData, 360, Moku, etc.) per clone user so clones never leak or share
 *   host device tracking IDs.
 * - Captures guest PUT/DELETE/insert/update Settings mutations in per-user isolated
 *   SharedPreferences and guards SecurityExceptions cleanly.
 */
public class SystemProviderStub extends ClassInvocationStub implements BContentProvider {
    private static final String TAG = "SystemProviderStub";
    private static final String PREFS_PREFIX = "silospace_settings_iso_";

    private static final Set<String> ISOLATED_TRACKING_KEYS = new HashSet<>(Arrays.asList(
            "dxCRMxhQkdGePGnp",
            "mqBRboGZkQPcAkyk",
            "key_mqs_uuid",
            "360DC_DeviceId_IMEI",
            "mrzd_user_id",
            "mrzd_token",
            "mokuDeviceId",
            "com.baidu.deviceid",
            "com.baidu.deviceid.v2",
            "bd_setting_i",
            "ntes_tech_imei",
            "com.netease.push.devid",
            "FmDeviceID",
            "td-client-id-3",
            "sys_setting_tes_guid",
            "com.tencent.tpnsWatchdogPort",
            "k_w_o_d_out_dtt"
    ));

    private IInterface mBase;

    @Override
    public IInterface wrapper(IInterface contentProviderProxy, String appPkg) {
        if (contentProviderProxy != null && Proxy.isProxyClass(contentProviderProxy.getClass())
                && Proxy.getInvocationHandler(contentProviderProxy) instanceof SystemProviderStub) {
            return contentProviderProxy;
        }
        mBase = contentProviderProxy;
        injectHook();
        return (IInterface) getProxyInvocation();
    }

    @Override
    protected Object getWho() {
        return mBase;
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {

    }

    @Override
    protected void onBindMethod() {

    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        String methodName = method.getName();
        if ("asBinder".equals(methodName)) {
            return guardReturn(method, method.invoke(mBase, args), "SystemProviderStub.invoke");
        }

        if ("call".equals(methodName)) {
            Object handled = handleSettingsCall(args);
            if (handled != null) {
                return guardReturn(method, handled, "SystemProviderStub.call");
            }
            sanitizeArgs(args, true);
            return invokeSafe(method, args, "call");
        }

        if ("query".equals(methodName)) {
            Object handled = handleSettingsQuery(args);
            if (handled != null) {
                return guardReturn(method, handled, "SystemProviderStub.query");
            }
        } else if ("insert".equals(methodName) || "update".equals(methodName)) {
            Object handled = handleSettingsWrite(methodName, args);
            if (handled != null) {
                return guardReturn(method, handled, "SystemProviderStub." + methodName);
            }
        }

        sanitizeArgs(args, false);
        return invokeSafe(method, args, methodName);
    }

    private Object invokeSafe(Method method, Object[] args, String methodName) throws Throwable {
        try {
            return guardReturn(method, method.invoke(mBase, args), "SystemProviderStub.invoke");
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            if (cause instanceof SecurityException) {
                Slog.w(TAG, "Guarded SecurityException in " + methodName + ": " + cause.getMessage());
                return guardReturn(method, safeDefault(methodName, method.getReturnType()), "SystemProviderStub.failSoft");
            }
            throw cause;
        }
    }

    private Object safeDefault(String methodName, Class<?> returnType) {
        if ("call".equals(methodName) || returnType == Bundle.class) {
            return new Bundle();
        }
        if ("update".equals(methodName) || "delete".equals(methodName) || "bulkInsert".equals(methodName)) {
            return 0;
        }
        return null;
    }

    private void sanitizeArgs(Object[] args, boolean isCall) {
        if (args == null || args.length == 0) return;
        String guestPkg = null;
        String hostPkg = null;
        try {
            guestPkg = CloneSpaceCore.getAppPackageName();
            hostPkg = CloneSpaceCore.getHostPkg();
        } catch (Throwable ignored) {
        }
        if (hostPkg != null && args[0] instanceof String) {
            String first = (String) args[0];
            if (isCall) {
                if (!first.equals(hostPkg) && (first.equals(guestPkg) || !isSystemProviderAuthority(first))) {
                    args[0] = hostPkg;
                }
            } else if (guestPkg != null && !guestPkg.equals(hostPkg) && guestPkg.equals(first)) {
                args[0] = hostPkg;
            }
        }
        AttributionSourceUtils.fixAttributionSourceInArgs(args);
    }

    private static boolean isSystemProviderAuthority(String authority) {
        if (authority == null) return false;
        return authority.equals("settings")
                || authority.equals("media")
                || authority.equals("downloads")
                || authority.equals("contacts")
                || authority.equals("call_log")
                || authority.equals("telephony")
                || authority.equals("calendar")
                || authority.equals("browser")
                || authority.equals("user_dictionary")
                || authority.equals("applications")
                || authority.startsWith("com.android.")
                || authority.startsWith("android.");
    }

    /**
     * Handles SettingsProvider `call` operations across API 24-36 signatures by
     * scanning args for the Settings call method token (`GET_*`, `PUT_*`, `DELETE_*`).
     */
    private Bundle handleSettingsCall(Object[] args) {
        if (args == null || args.length < 2) return null;

        int opIndex = -1;
        String op = null;
        for (int i = 0; i < args.length; i++) {
            if (args[i] instanceof String) {
                String s = (String) args[i];
                if (isSettingsOp(s)) {
                    opIndex = i;
                    op = s;
                    break;
                }
            }
        }
        if (op == null) return null;

        String key = (opIndex + 1 < args.length && args[opIndex + 1] instanceof String)
                ? (String) args[opIndex + 1]
                : null;
        if (key == null || key.isEmpty()) return null;

        String table = extractTableFromOp(op);

        if (op.startsWith("GET_")) {
            String spoofed = resolveSpoofedValue(table, key);
            if (spoofed != null) {
                Bundle b = new Bundle();
                b.putString("value", spoofed);
                return b;
            }

            SharedPreferences sp = getIsolatedPrefs();
            String prefKey = table + ":" + key;
            if (isIsolatedTrackingKey(key)) {
                Bundle b = new Bundle();
                if (sp != null && sp.contains(prefKey)) {
                    b.putString("value", sp.getString(prefKey, null));
                }
                return b;
            }
            if (sp != null && sp.contains(prefKey)) {
                Bundle b = new Bundle();
                b.putString("value", sp.getString(prefKey, null));
                return b;
            }
            return null;
        }

        if (op.startsWith("PUT_")) {
            String value = null;
            for (int i = opIndex + 2; i < args.length; i++) {
                if (args[i] instanceof Bundle) {
                    value = ((Bundle) args[i]).getString("value");
                    break;
                }
            }
            SharedPreferences sp = getIsolatedPrefs();
            if (sp != null) {
                if (value == null) {
                    sp.edit().remove(table + ":" + key).apply();
                } else {
                    sp.edit().putString(table + ":" + key, value).apply();
                }
            }
            return new Bundle();
        }

        if (op.startsWith("DELETE_")) {
            SharedPreferences sp = getIsolatedPrefs();
            if (sp != null) {
                sp.edit().remove(table + ":" + key).apply();
            }
            return new Bundle();
        }

        return null;
    }

    private Object handleSettingsQuery(Object[] args) {
        if (args == null) return null;
        Uri uri = findUri(args);
        if (uri == null || !"settings".equals(uri.getAuthority())) return null;

        String path = uri.getPath();
        if (path == null) return null;
        String[] segments = path.split("/");
        // Expected: "", "secure", "android_id" (length >= 3)
        if (segments.length < 3) return null;
        String table = segments[1];
        String key = segments[2];
        if (key == null || key.isEmpty()) return null;

        String spoofed = resolveSpoofedValue(table, key);
        if (spoofed != null) {
            MatrixCursor cursor = new MatrixCursor(new String[]{"name", "value"});
            cursor.addRow(new Object[]{key, spoofed});
            return cursor;
        }

        SharedPreferences sp = getIsolatedPrefs();
        String prefKey = table + ":" + key;
        if (isIsolatedTrackingKey(key)) {
            MatrixCursor cursor = new MatrixCursor(new String[]{"name", "value"});
            if (sp != null && sp.contains(prefKey)) {
                cursor.addRow(new Object[]{key, sp.getString(prefKey, null)});
            }
            return cursor;
        }
        if (sp != null && sp.contains(prefKey)) {
            MatrixCursor cursor = new MatrixCursor(new String[]{"name", "value"});
            cursor.addRow(new Object[]{key, sp.getString(prefKey, null)});
            return cursor;
        }
        return null;
    }

    private Object handleSettingsWrite(String methodName, Object[] args) {
        if (args == null) return null;
        Uri uri = findUri(args);
        if (uri == null || !"settings".equals(uri.getAuthority())) return null;

        ContentValues cv = null;
        for (Object arg : args) {
            if (arg instanceof ContentValues) {
                cv = (ContentValues) arg;
                break;
            }
        }
        if (cv == null) return null;

        String name = cv.getAsString("name");
        String value = cv.getAsString("value");
        if (name == null || name.isEmpty()) return null;

        String path = uri.getPath();
        String table = "system";
        if (path != null) {
            if (path.contains("secure")) table = "secure";
            else if (path.contains("global")) table = "global";
        }

        SharedPreferences sp = getIsolatedPrefs();
        if (sp != null) {
            if (value == null) {
                sp.edit().remove(table + ":" + name).apply();
            } else {
                sp.edit().putString(table + ":" + name, value).apply();
            }
        }
        if ("insert".equals(methodName)) {
            return Uri.withAppendedPath(uri, name);
        }
        return 1;
    }

    private static boolean isSettingsOp(String s) {
        return s.startsWith("GET_secure")
                || s.startsWith("GET_system")
                || s.startsWith("GET_global")
                || s.startsWith("GET_ssaid")
                || s.startsWith("PUT_secure")
                || s.startsWith("PUT_system")
                || s.startsWith("PUT_global")
                || s.startsWith("DELETE_secure")
                || s.startsWith("DELETE_system")
                || s.startsWith("DELETE_global");
    }

    private static String extractTableFromOp(String op) {
        if (op.contains("secure") || op.contains("ssaid")) return "secure";
        if (op.contains("global")) return "global";
        return "system";
    }

    private static String resolveSpoofedValue(String table, String key) {
        DeviceProfile profile = null;
        try {
            profile = DeviceProfileManager.current();
        } catch (Throwable ignored) {
        }

        if ("android_id".equals(key) && "secure".equals(table)) {
            return profile != null && profile.androidId != null ? profile.androidId : "";
        }
        if ("pps_oaid".equals(key)) {
            return profile != null ? profile.effectiveOaid() : "";
        }
        if ("pps_oaid_digest".equals(key) || "pps_oaid_digest_pss".equals(key)) {
            return "";
        }
        if ("pps_track_limit".equals(key)) {
            return "0";
        }
        if ("bluetooth_address".equals(key)) {
            return profile != null ? profile.effectiveBluetoothMac() : "02:00:00:00:00:00";
        }
        if ("bluetooth_name".equals(key) || "device_name".equals(key)) {
            return profile != null ? profile.effectiveBluetoothName() : "Android";
        }
        if ("adb_enabled".equals(key) || "development_settings_enabled".equals(key)) {
            return "0";
        }
        if ("user_setup_complete".equals(key)) {
            return "1";
        }
        return null;
    }

    private static boolean isIsolatedTrackingKey(String key) {
        if (key == null) return false;
        if (ISOLATED_TRACKING_KEYS.contains(key)) return true;
        return key.startsWith("__MTA_DEVICE_INFO__") || key.startsWith("com.shumei.");
    }

    private static SharedPreferences getIsolatedPrefs() {
        try {
            Context ctx = CloneSpaceCore.getContext();
            if (ctx == null) return null;
            int userId = BActivityThread.getUserId();
            return ctx.getSharedPreferences(PREFS_PREFIX + userId, Context.MODE_PRIVATE);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Uri findUri(Object[] args) {
        for (Object arg : args) {
            if (arg instanceof Uri) {
                return (Uri) arg;
            }
        }
        return null;
    }
}
