package top.niunaijun.blackbox.core.env;

import android.app.AppOpsManager;
import android.content.Context;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.app.BActivityThread;
import top.niunaijun.blackbox.utils.Slog;

/**
 * Multi-process-safe policy bridge between SwiftSpace UI (SpacePermissionPolicyStore,
 * IsolationPolicyStore) and :Bcore runtime hooks (IPermissionManagerProxy, IAppOpsManagerProxy,
 * IActivityManagerProxy, IPackageManagerProxy, IClipboardManagerProxy, ILocationManagerProxy).
 *
 * Uses an atomic JSON file inside the host's filesDir cached by mtime so guest processes
 * read consistent per-clone policies with near-zero Binder overhead.
 */
public final class SpacePolicyBridge {
    private static final String TAG = "SpacePolicyBridge";
    private static final String FILE_NAME = "swiftspace_space_policy.json";

    private static final Object LOCK = new Object();
    private static long sLastModified = -1L;
    private static long sLastLength = -1L;
    private static boolean sStrictIsolation = true;
    private static boolean sClipboardGuard = false;
    private static Map<String, Set<String>> sDeniedByClone = Collections.emptyMap();

    private static final Map<Integer, String> OP_CODE_TO_PERM = new HashMap<>();

    static {
        initOpMap();
    }

    private SpacePolicyBridge() {}

    private static void initOpMap() {
        registerOp("android:camera", "android.permission.CAMERA");
        registerOp("android:record_audio", "android.permission.RECORD_AUDIO");
        registerOp("android:fine_location", "android.permission.ACCESS_FINE_LOCATION");
        registerOp("android:coarse_location", "android.permission.ACCESS_COARSE_LOCATION");
        registerOp("android:read_contacts", "android.permission.READ_CONTACTS");
        registerOp("android:read_external_storage", "android.permission.READ_EXTERNAL_STORAGE");
        registerOp("android:write_external_storage", "android.permission.WRITE_EXTERNAL_STORAGE");
        registerOp("android:read_media_images", "android.permission.READ_EXTERNAL_STORAGE");
        registerOp("android:read_media_video", "android.permission.READ_EXTERNAL_STORAGE");
        registerOp("android:read_media_audio", "android.permission.READ_EXTERNAL_STORAGE");
    }

    private static void registerOp(String opStr, String permission) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                Method m = AppOpsManager.class.getMethod("strOpToOp", String.class);
                Object val = m.invoke(null, opStr);
                if (val instanceof Integer) {
                    OP_CODE_TO_PERM.put((Integer) val, permission);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /** Maps a runtime AppOps integer code or op string to the corresponding managed Android permission. */
    public static String mapOpToPermission(int opCode) {
        return OP_CODE_TO_PERM.get(opCode);
    }

    /** Normalizes sub-permissions (e.g. COARSE_LOCATION, READ_MEDIA_*) onto the Space Details toggle keys. */
    public static String canonicalPermission(String permission) {
        if (permission == null) return null;
        switch (permission) {
            case "android.permission.CAMERA":
                return "android.permission.CAMERA";
            case "android.permission.RECORD_AUDIO":
                return "android.permission.RECORD_AUDIO";
            case "android.permission.ACCESS_FINE_LOCATION":
            case "android.permission.ACCESS_COARSE_LOCATION":
            case "android.permission.ACCESS_BACKGROUND_LOCATION":
                return "android.permission.ACCESS_FINE_LOCATION";
            case "android.permission.READ_CONTACTS":
            case "android.permission.WRITE_CONTACTS":
                return "android.permission.READ_CONTACTS";
            case "android.permission.READ_EXTERNAL_STORAGE":
            case "android.permission.WRITE_EXTERNAL_STORAGE":
            case "android.permission.READ_MEDIA_IMAGES":
            case "android.permission.READ_MEDIA_VIDEO":
            case "android.permission.READ_MEDIA_AUDIO":
                return "android.permission.READ_EXTERNAL_STORAGE";
            default:
                return null;
        }
    }

    private static File policyFile(Context context) {
        Context ctx = context;
        if (ctx == null) {
            try {
                ctx = BlackBoxCore.getContext();
            } catch (Throwable ignored) {
            }
        }
        if (ctx == null) return null;
        return new File(ctx.getFilesDir(), FILE_NAME);
    }

    private static String cloneKey(int userId, String pkg) {
        return "u" + userId + ":" + (pkg == null ? "" : pkg);
    }

    private static void reloadIfChanged(Context context) {
        File f = policyFile(context);
        if (f == null || !f.exists()) {
            sLastModified = 0L;
            sLastLength = 0L;
            sStrictIsolation = true;
            sClipboardGuard = false;
            sDeniedByClone = Collections.emptyMap();
            return;
        }
        long mod = f.lastModified();
        long len = f.length();
        if (mod == sLastModified && len == sLastLength) {
            return;
        }
        try {
            JSONObject root = readJsonFile(f);
            sStrictIsolation = root.optBoolean("strictIsolation", true);
            sClipboardGuard = root.optBoolean("clipboardGuard", false);
            Map<String, Set<String>> map = new HashMap<>();
            JSONObject deniedObj = root.optJSONObject("denied");
            if (deniedObj != null) {
                Iterator<String> keys = deniedObj.keys();
                while (keys.hasNext()) {
                    String k = keys.next();
                    JSONArray arr = deniedObj.optJSONArray(k);
                    if (arr == null || arr.length() == 0) continue;
                    Set<String> set = new HashSet<>();
                    for (int i = 0; i < arr.length(); i++) {
                        String p = arr.optString(i, null);
                        if (p != null && !p.isEmpty()) set.add(p);
                    }
                    if (!set.isEmpty()) map.put(k, set);
                }
            }
            sDeniedByClone = map;
            sLastModified = mod;
            sLastLength = len;
        } catch (Throwable t) {
            Slog.w(TAG, "Failed to reload policy file: " + t.getMessage());
        }
    }

    public static boolean isPermissionDenied(int userId, String pkg, String permission) {
        if (pkg == null || pkg.isEmpty() || permission == null) return false;
        String canonical = canonicalPermission(permission);
        if (canonical == null) return false;
        synchronized (LOCK) {
            reloadIfChanged(null);
            Set<String> denied = sDeniedByClone.get(cloneKey(userId, pkg));
            return denied != null && denied.contains(canonical);
        }
    }

    public static boolean isPermissionDeniedForCurrentApp(String permission) {
        String pkg = null;
        int userId = 0;
        try {
            pkg = BActivityThread.getAppPackageName();
            userId = BActivityThread.getUserId();
        } catch (Throwable ignored) {
            return false;
        }
        if (pkg == null || pkg.isEmpty()) return false;
        return isPermissionDenied(userId, pkg, permission);
    }

    public static boolean isStrictIsolationEnabled() {
        synchronized (LOCK) {
            reloadIfChanged(null);
            return sStrictIsolation;
        }
    }

    public static boolean isClipboardGuardEnabled() {
        synchronized (LOCK) {
            reloadIfChanged(null);
            return sClipboardGuard;
        }
    }

    public static void setPermissionAllowed(Context context, int userId, String pkg, String permission, boolean allowed) {
        String canonical = canonicalPermission(permission);
        if (canonical == null) canonical = permission;
        synchronized (LOCK) {
            try {
                File f = policyFile(context);
                if (f == null) return;
                JSONObject root = f.exists() ? readJsonFile(f) : new JSONObject();
                JSONObject deniedObj = root.optJSONObject("denied");
                if (deniedObj == null) {
                    deniedObj = new JSONObject();
                    root.put("denied", deniedObj);
                }
                String k = cloneKey(userId, pkg);
                Set<String> set = new HashSet<>();
                JSONArray existing = deniedObj.optJSONArray(k);
                if (existing != null) {
                    for (int i = 0; i < existing.length(); i++) {
                        String p = existing.optString(i, null);
                        if (p != null && !p.isEmpty()) set.add(p);
                    }
                }
                if (allowed) {
                    set.remove(canonical);
                } else {
                    set.add(canonical);
                }
                if (set.isEmpty()) {
                    deniedObj.remove(k);
                } else {
                    JSONArray out = new JSONArray();
                    for (String p : set) out.put(p);
                    deniedObj.put(k, out);
                }
                writeJsonFileAtomic(f, root);
                sLastModified = -1L;
                reloadIfChanged(context);
            } catch (Throwable t) {
                Slog.w(TAG, "Failed to update permission policy: " + t.getMessage());
            }
        }
    }

    public static void clearClonePolicies(Context context, int userId, String pkg) {
        synchronized (LOCK) {
            try {
                File f = policyFile(context);
                if (f == null || !f.exists()) return;
                JSONObject root = readJsonFile(f);
                JSONObject deniedObj = root.optJSONObject("denied");
                if (deniedObj == null) return;
                deniedObj.remove(cloneKey(userId, pkg));
                writeJsonFileAtomic(f, root);
                sLastModified = -1L;
                reloadIfChanged(context);
            } catch (Throwable t) {
                Slog.w(TAG, "Failed to clear clone policy: " + t.getMessage());
            }
        }
    }

    public static void setStrictIsolation(Context context, boolean enabled) {
        updateFlag(context, "strictIsolation", enabled);
    }

    public static void setClipboardGuard(Context context, boolean enabled) {
        updateFlag(context, "clipboardGuard", enabled);
    }

    private static void updateFlag(Context context, String key, boolean value) {
        synchronized (LOCK) {
            try {
                File f = policyFile(context);
                if (f == null) return;
                JSONObject root = f.exists() ? readJsonFile(f) : new JSONObject();
                root.put(key, value);
                writeJsonFileAtomic(f, root);
                sLastModified = -1L;
                reloadIfChanged(context);
            } catch (Throwable t) {
                Slog.w(TAG, "Failed to update flag " + key + ": " + t.getMessage());
            }
        }
    }

    private static JSONObject readJsonFile(File f) throws Exception {
        try (FileInputStream in = new FileInputStream(f);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) >= 0) {
                out.write(buf, 0, n);
            }
            String text = out.toString(StandardCharsets.UTF_8.name());
            return text.isEmpty() ? new JSONObject() : new JSONObject(text);
        }
    }

    private static void writeJsonFileAtomic(File f, JSONObject root) throws Exception {
        File parent = f.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        File tmp = new File(parent, FILE_NAME + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(root.toString().getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
        if (!tmp.renameTo(f)) {
            try (FileOutputStream out = new FileOutputStream(f)) {
                out.write(root.toString().getBytes(StandardCharsets.UTF_8));
                out.flush();
            }
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }
}
