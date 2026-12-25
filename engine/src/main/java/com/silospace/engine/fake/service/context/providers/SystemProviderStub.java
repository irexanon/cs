package com.silospace.engine.fake.service.context.providers;

import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.IInterface;

import java.lang.reflect.Method;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import black.android.content.BRAttributionSource;
import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.core.device.DeviceProfile;
import com.silospace.engine.core.device.DeviceProfileManager;
import com.silospace.engine.fake.hook.ClassInvocationStub;
import com.silospace.engine.utils.compat.ContextCompat;


public class SystemProviderStub extends ClassInvocationStub implements BContentProvider {
    private static final String GSF_GSERVICES_AUTHORITY = "com.google.android.gsf.gservices";

    private static final Set<String> ISOLATED_TRACKING_KEYS = new HashSet<>(Arrays.asList(
            "com.baidu.deviceid",
            "com.baidu.deviceid.v2",
            "bd_setting_i",
            "com.shumei.deviceid",
            "com.shumei.seq",
            "__MTA_DEVICE_INFO__",
            "dxCRMxhQkdGePGnp",
            "360DC_DeviceId_IMEI",
            "FmDeviceID",
            "com.netease.push.devid",
            "mqBRboGZkQPcAkyk",
            "com.eg.android.AlipayGphone.utdid",
            "utdid",
            "umeng_device_id"
    ));

    private static final Map<String, String> sIsolatedKeyStore = new ConcurrentHashMap<>();

    private IInterface mBase;

    @Override
    public IInterface wrapper(IInterface contentProviderProxy, String appPkg) {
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
        if ("asBinder".equals(method.getName())) {
            return guardReturn(method, method.invoke(mBase, args), "SystemProviderStub.invoke");
        }

        String methodName = method.getName();

        if ("call".equals(methodName)) {
            if (isAndroidIdCall(args)) {
                Bundle bundle = new Bundle();
                bundle.putString("value", DeviceProfileManager.current().androidId);
                return guardReturn(method, bundle, "SystemProviderStub.invoke");
            }

            String spoofedSetting = resolveSpoofedSettingsCall(args);
            if (spoofedSetting != null) {
                Bundle bundle = new Bundle();
                bundle.putString("value", spoofedSetting);
                return guardReturn(method, bundle, "SystemProviderStub.spoofedSetting");
            }

            SettingsCallInfo trackingCall = parseTrackingSettingsCall(args);
            if (trackingCall != null) {
                String storeKey = trackingStoreKey(trackingCall.key);
                if (trackingCall.isPut) {
                    if (trackingCall.putValue != null) {
                        sIsolatedKeyStore.put(storeKey, trackingCall.putValue);
                    }
                    return guardReturn(method, new Bundle(), "SystemProviderStub.trackingPut");
                } else {
                    String val = sIsolatedKeyStore.get(storeKey);
                    if (val == null) {
                        val = deriveIsolatedSdkId(trackingCall.key);
                        sIsolatedKeyStore.put(storeKey, val);
                    }
                    Bundle bundle = new Bundle();
                    bundle.putString("value", val);
                    return guardReturn(method, bundle, "SystemProviderStub.trackingGet");
                }
            }

            if (args != null) {
                Class<?> attributionSourceClass = BRAttributionSource.getRealClass();
                for (Object arg : args) {
                    if (arg != null && attributionSourceClass != null &&
                            arg.getClass().getName().equals(attributionSourceClass.getName())) {
                        ContextCompat.fixAttributionSourceState(arg, CloneSpaceCore.getHostUid());
                    }
                }
            }
            return guardReturn(method, method.invoke(mBase, args), "SystemProviderStub.invoke");
        }

        if ("query".equals(methodName)) {
            if (isGsfGservicesQuery(args)) {
                MatrixCursor cursor = buildGsfGservicesCursor(args);
                if (cursor != null) {
                    return guardReturn(method, cursor, "SystemProviderStub.gsfQuery");
                }
            }
            if (isAndroidIdQuery(args)) {
                MatrixCursor cursor = new MatrixCursor(new String[]{"name", "value"});
                cursor.addRow(new Object[]{"android_id", DeviceProfileManager.current().androidId});
                return guardReturn(method, cursor, "SystemProviderStub.invoke");
            }
            String[] spoofedUri = resolveSpoofedSettingsQuery(args);
            if (spoofedUri != null) {
                MatrixCursor cursor = new MatrixCursor(new String[]{"name", "value"});
                cursor.addRow(new Object[]{spoofedUri[0], spoofedUri[1]});
                return guardReturn(method, cursor, "SystemProviderStub.spoofedQuery");
            }
            String uriIsolatedKey = extractIsolatedUriKey(args);
            if (uriIsolatedKey != null) {
                String storeKey = trackingStoreKey(uriIsolatedKey);
                String val = sIsolatedKeyStore.get(storeKey);
                if (val == null) {
                    val = deriveIsolatedSdkId(uriIsolatedKey);
                    sIsolatedKeyStore.put(storeKey, val);
                }
                MatrixCursor cursor = new MatrixCursor(new String[]{"name", "value"});
                cursor.addRow(new Object[]{uriIsolatedKey, val});
                return guardReturn(method, cursor, "SystemProviderStub.trackingQuery");
            }
        }

        if (("insert".equals(methodName) || "update".equals(methodName))
                && extractIsolatedUriKey(args) != null) {
            return guardReturn(method, "insert".equals(methodName) ? findFirstUri(args) : 1,
                    "SystemProviderStub.trackingWrite");
        }

        if (args != null && args.length > 0) {
            Object arg = args[0];
            if (arg instanceof String) {
                String guestPkg = null;
                try {
                    guestPkg = CloneSpaceCore.getAppPackageName();
                } catch (Throwable ignored) {
                }
                if (guestPkg != null && guestPkg.equals(arg)) {
                    args[0] = CloneSpaceCore.getHostPkg();
                }
            } else if (arg != null) {
                Class<?> attrSourceClass = BRAttributionSource.getRealClass();
                if (attrSourceClass != null && arg.getClass().getName().equals(attrSourceClass.getName())) {
                    ContextCompat.fixAttributionSourceState(arg, CloneSpaceCore.getHostUid());
                }
            }
        }
        return guardReturn(method, method.invoke(mBase, args), "SystemProviderStub.invoke");
    }

    private static final class SettingsCallInfo {
        final boolean isPut;
        final String key;
        final String putValue;

        SettingsCallInfo(boolean isPut, String key, String putValue) {
            this.isPut = isPut;
            this.key = key;
            this.putValue = putValue;
        }
    }

    private static boolean isIsolatedTrackingKey(String key) {
        if (key == null || key.isEmpty()) {
            return false;
        }
        return ISOLATED_TRACKING_KEYS.contains(key)
                || key.startsWith("com.baidu.")
                || key.startsWith("com.shumei.")
                || key.startsWith("bd_setting");
    }

    private static SettingsCallInfo parseTrackingSettingsCall(Object[] args) {
        if (args == null) return null;
        for (int i = 0; i < args.length - 1; i++) {
            if (!(args[i] instanceof String)) continue;
            String op = (String) args[i];
            boolean isGet = op.startsWith("GET_system") || op.startsWith("GET_secure") || op.startsWith("GET_global");
            boolean isPut = op.startsWith("PUT_system") || op.startsWith("PUT_secure") || op.startsWith("PUT_global");
            if (!isGet && !isPut) continue;
            Object next = args[i + 1];
            if (!(next instanceof String)) continue;
            String key = (String) next;
            if (!isIsolatedTrackingKey(key)) return null;
            String putVal = null;
            if (isPut) {
                for (int j = i + 2; j < args.length; j++) {
                    if (args[j] instanceof Bundle) {
                        putVal = ((Bundle) args[j]).getString("value");
                        break;
                    }
                }
            }
            return new SettingsCallInfo(isPut, key, putVal);
        }
        return null;
    }

    private static String trackingStoreKey(String key) {
        int userId = CloneSpaceCore.getUserId();
        String pkg = CloneSpaceCore.getAppPackageName();
        return userId + ":" + (pkg == null ? "" : pkg) + ":" + key;
    }

    private static String deriveIsolatedSdkId(String key) {
        DeviceProfile profile = DeviceProfileManager.current();
        String seed = CloneSpaceCore.getUserId() + "|" + CloneSpaceCore.getAppPackageName()
                + "|" + profile.androidId + "|" + key;
        return sha256Hex(seed).substring(0, 32).toUpperCase(Locale.US);
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format(Locale.US, "%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Throwable e) {
            return Integer.toHexString(input.hashCode());
        }
    }

    private static Uri findFirstUri(Object[] args) {
        if (args == null) return null;
        for (Object arg : args) {
            if (arg instanceof Uri) {
                return (Uri) arg;
            }
        }
        return null;
    }

    private static boolean isGsfGservicesQuery(Object[] args) {
        Uri uri = findFirstUri(args);
        return uri != null && GSF_GSERVICES_AUTHORITY.equals(uri.getAuthority());
    }

    private static MatrixCursor buildGsfGservicesCursor(Object[] args) {
        String[] selectionArgs = null;
        if (args != null) {
            for (Object arg : args) {
                if (arg instanceof String[]) {
                    String[] candidate = (String[]) arg;
                    for (String s : candidate) {
                        if ("android_id".equals(s) || "device_country".equals(s)) {
                            selectionArgs = candidate;
                            break;
                        }
                    }
                    if (selectionArgs != null) {
                        break;
                    }
                } else if (arg instanceof Bundle) {
                    Bundle queryBundle = (Bundle) arg;
                    String[] candidate = queryBundle.getStringArray(
                            android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS);
                    if (candidate != null) {
                        for (String s : candidate) {
                            if ("android_id".equals(s) || "device_country".equals(s)) {
                                selectionArgs = candidate;
                                break;
                            }
                        }
                        if (selectionArgs != null) {
                            break;
                        }
                    }
                }
            }
        }
        if (selectionArgs == null) {
            return null;
        }
        DeviceProfile profile = DeviceProfileManager.current();
        MatrixCursor cursor = new MatrixCursor(new String[]{"name", "value"});
        for (String key : selectionArgs) {
            if ("android_id".equals(key)) {
                cursor.addRow(new Object[]{"android_id", gsfDecimalId(profile.androidId)});
            } else if ("device_country".equals(key)) {
                String iso = (profile.simCountryIso != null && !profile.simCountryIso.isEmpty())
                        ? profile.simCountryIso : "us";
                cursor.addRow(new Object[]{"device_country", iso});
            }
        }
        return cursor.getCount() > 0 ? cursor : null;
    }

    private static String gsfDecimalId(String androidId) {
        String hex = sha256Hex("gsf:" + (androidId == null ? "" : androidId)).substring(0, 15);
        long value = new BigInteger(hex, 16).longValue() & Long.MAX_VALUE;
        if (value == 0L) value = 1L;
        return String.valueOf(value);
    }

    private static String extractIsolatedUriKey(Object[] args) {
        Uri uri = findFirstUri(args);
        if (uri == null) return null;
        String path = uri.getPath();
        if (path == null) return null;
        int slash = path.lastIndexOf('/');
        String leaf = slash >= 0 ? path.substring(slash + 1) : path;
        return isIsolatedTrackingKey(leaf) ? leaf : null;
    }

    private boolean isAndroidIdCall(Object[] args) {
        if (args == null) return false;
        boolean secureGet = false;
        boolean androidId = false;
        for (Object arg : args) {
            if (arg instanceof String) {
                String value = (String) arg;
                if ("android_id".equals(value)) {
                    androidId = true;
                } else if (value.startsWith("GET_secure") || value.startsWith("GET_ssaid")) {
                    secureGet = true;
                }
            }
        }
        return secureGet && androidId;
    }

    private static String spoofedValueForKey(String key) {
        if (key == null) return null;
        if ("bluetooth_address".equals(key)) {
            String bt = DeviceProfileManager.current().bluetoothMac;
            return (bt != null && !bt.isEmpty()) ? bt : "02:00:00:00:00:00";
        }
        boolean hideRoot = false;
        try {
            hideRoot = CloneSpaceCore.get().isHideRoot();
        } catch (Throwable ignored) {
        }
        if (hideRoot) {
            if ("adb_enabled".equals(key)
                    || "adb_wifi_enabled".equals(key)
                    || "development_settings_enabled".equals(key)
                    || "mock_location".equals(key)) {
                return "0";
            }
        }
        return null;
    }

    private static String resolveSpoofedSettingsCall(Object[] args) {
        if (args == null) return null;
        for (int i = 0; i < args.length - 1; i++) {
            if (!(args[i] instanceof String)) continue;
            String op = (String) args[i];
            if (!op.startsWith("GET_secure") && !op.startsWith("GET_global") && !op.startsWith("GET_system")) {
                continue;
            }
            if (args[i + 1] instanceof String) {
                String val = spoofedValueForKey((String) args[i + 1]);
                if (val != null) {
                    return val;
                }
            }
        }
        return null;
    }

    private static String[] resolveSpoofedSettingsQuery(Object[] args) {
        Uri uri = findFirstUri(args);
        if (uri == null || !"settings".equals(uri.getAuthority())) {
            return null;
        }
        String path = uri.getPath();
        if (path == null) return null;
        int slash = path.lastIndexOf('/');
        String leaf = slash >= 0 ? path.substring(slash + 1) : path;
        String val = spoofedValueForKey(leaf);
        return val != null ? new String[]{leaf, val} : null;
    }

    private boolean isAndroidIdQuery(Object[] args) {
        if (args == null) return false;
        for (Object arg : args) {
            if (arg instanceof Uri) {
                String path = ((Uri) arg).getPath();
                if (path != null && path.endsWith("/secure/android_id")) {
                    return true;
                }
            }
        }
        return false;
    }
}
