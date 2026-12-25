package com.silospace.engine.utils;

import java.util.Arrays;
import java.util.HashSet;

import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.app.BActivityThread;

public class MethodParameterUtils {

    public static <T> T getFirstParam(Object[] args, Class<T> tClass) {
        if (args == null) {
            return null;
        }
        int index = ArrayUtils.indexOfFirst(args, tClass);
        if (index != -1) {
            return (T) args[index];
        }
        return null;
    }

    public static String replaceFirstAppPkg(Object[] args) {
        if (args == null) {
            return null;
        }
        for (int i = 0; i < args.length; i++) {
            if (args[i] instanceof String) {
                String value = (String) args[i];
                if (CloneSpaceCore.get().isInstalled(value, CloneSpaceCore.getUserId())) {
                    args[i] = CloneSpaceCore.getHostPkg();
                    return value;
                }
            }
        }
        return null;
    }

    public static void replaceAllAppPkg(Object[] args) {
        if (args == null) {
            return;
        }
        try {
            for (int i = 0; i < args.length; i++) {
                if (args[i] == null)
                    continue;
                if (args[i] instanceof String) {
                    String value = (String) args[i];
                    if (CloneSpaceCore.get().isInstalled(value, CloneSpaceCore.getUserId())) {
                        args[i] = CloneSpaceCore.getHostPkg();
                    }
                }
            }
        } catch (Throwable ignored) {
            // Fail open: a failed rewrite must never break the guest call.
        }
    }

    /**
     * Rewrite only string args equal to the current guest package.
     * No IPC (isInstalled is a cross-process call) and no guessing: safe to
     * run on every call of hot services (audio/connectivity/media router)
     * during guest startup.
     */
    public static void replaceGuestPkg(Object[] args) {
        if (args == null) {
            return;
        }
        try {
            String guestPkg = CloneSpaceCore.getAppPackageName();
            String hostPkg = CloneSpaceCore.getHostPkg();
            if (guestPkg == null || hostPkg == null || guestPkg.equals(hostPkg)) {
                return;
            }
            for (int i = 0; i < args.length; i++) {
                if (guestPkg.equals(args[i])) {
                    args[i] = hostPkg;
                }
            }
        } catch (Throwable ignored) {
            // Fail open.
        }
    }

    /**
     * Rewrites any Android 12+ AttributionSource argument (and its nested getNext() chain)
     * carrying the guest identity so system services see a UID-consistent host AttributionSource.
     */
    public static void fixAttributionSources(Object[] args) {
        if (args == null || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) {
            return;
        }
        try {
            String hostPkg = CloneSpaceCore.getHostPkg();
            int hostUid = CloneSpaceCore.getHostUid();
            if (hostPkg == null) {
                return;
            }
            for (int i = 0; i < args.length; i++) {
                if (args[i] instanceof android.content.AttributionSource) {
                    args[i] = fixAttributionSource((android.content.AttributionSource) args[i], hostUid, hostPkg);
                }
            }
        } catch (Throwable ignored) {
            // Fail open.
        }
    }

    @androidx.annotation.RequiresApi(api = android.os.Build.VERSION_CODES.S)
    private static android.content.AttributionSource fixAttributionSource(
            android.content.AttributionSource src, int hostUid, String hostPkg) {
        if (src == null) return null;
        android.content.AttributionSource next = src.getNext();
        android.content.AttributionSource fixedNext = next != null
                ? fixAttributionSource(next, hostUid, hostPkg)
                : null;
        boolean needsSelf = !hostPkg.equals(src.getPackageName()) || src.getUid() != hostUid;
        boolean nextChanged = fixedNext != next;
        if (!needsSelf && !nextChanged) {
            return src;
        }
        android.content.AttributionSource.Builder builder =
                new android.content.AttributionSource.Builder(hostUid)
                        .setPackageName(hostPkg);
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            try {
                java.lang.reflect.Method setPid = builder.getClass().getMethod("setPid", int.class);
                setPid.invoke(builder, android.os.Process.myPid());
            } catch (Throwable ignored) {
            }
            try {
                java.lang.reflect.Method getDeviceId = src.getClass().getMethod("getDeviceId");
                Object devId = getDeviceId.invoke(src);
                if (devId instanceof Integer) {
                    java.lang.reflect.Method setDeviceId = builder.getClass().getMethod("setDeviceId", int.class);
                    setDeviceId.invoke(builder, (Integer) devId);
                }
            } catch (Throwable ignored) {
            }
        }
        if (src.getAttributionTag() != null) {
            builder.setAttributionTag(src.getAttributionTag());
        }
        if (fixedNext != null) {
            builder.setNext(fixedNext);
        }
        return builder.build();
    }

    public static void replaceFirstUid(Object[] args) {
        if (args == null)
            return;
        for (int i = 0; i < args.length; i++) {
            if (args[i] instanceof Integer) {
                int uid = (int) args[i];
                if (uid == CloneSpaceCore.getBUid()) {
                    args[i] = CloneSpaceCore.getHostUid();
                }
            }
        }
    }

    public static void replaceLastUid(Object[] args) {
        int index = ArrayUtils.indexOfLast(args, Integer.class);
        if (index != -1) {
            int uid = (int) args[index];
            if (uid == CloneSpaceCore.getBUid()) {
                args[index] = CloneSpaceCore.getHostUid();
            }
        }
    }

    public static String replaceLastAppPkg(Object[] args) {
        int index = ArrayUtils.indexOfLast(args, String.class);
        if (index != -1) {
            String pkg = (String) args[index];
            if (CloneSpaceCore.get().isInstalled(pkg, CloneSpaceCore.getUserId())) {
                args[index] = CloneSpaceCore.getHostPkg();
            }
            return pkg;
        }
        return null;
    }

    public static String replaceSequenceAppPkg(Object[] args, int sequence) {
        int index = ArrayUtils.indexOf(args, String.class, sequence);
        if (index != -1) {
            String pkg = (String) args[index];
            if (CloneSpaceCore.get().isInstalled(pkg, CloneSpaceCore.getUserId())) {
                args[index] = CloneSpaceCore.getHostPkg();
            }
            return pkg;
        }
        return null;
    }

    public static int getParamsIndex(Class[] args, Class<?> type) {
        for (int i = 0; i < args.length; i++) {
            Class obj = args[i];
            if (obj.equals(type)) {
                return i;
            }
        }
        return -1;
    }

    public static int getIndex(Object[] args, Class<?> type) {
        return getIndex(args, type, 0);
    }

    public static int getIndex(Object[] args, Class<?> type, int start) {
        for (int i = start; i < args.length; i++) {
            Object obj = args[i];
            if (obj != null && obj.getClass() == type) {
                return i;
            }
            if (type.isInstance(obj)) {
                return i;
            }
        }
        return -1;
    }

    public static Class<?>[] getAllInterface(Class clazz) {
        HashSet<Class<?>> classes = new HashSet<>();
        getAllInterfaces(clazz, classes);
        Class<?>[] result = new Class[classes.size()];
        classes.toArray(result);
        return result;
    }


    public static void getAllInterfaces(Class clazz, HashSet<Class<?>> interfaceCollection) {
        Class<?>[] classes = clazz.getInterfaces();
        if (classes.length != 0) {
            interfaceCollection.addAll(Arrays.asList(classes));
        }
        if (clazz.getSuperclass() != Object.class) {
            getAllInterfaces(clazz.getSuperclass(), interfaceCollection);
        }
    }

    public static int toInt(Object obj) {
        // Null-safe: hook args include nullable slots (e.g. resolvedType);
        // a wrong index or null must never crash the guest.
        if (obj instanceof Number) {
            return ((Number) obj).intValue();
        }
        return 0;
    }

    public static long toLong(Object obj) {
        if (obj instanceof Number) {
            return ((Number) obj).longValue();
        }
        return 0L;
    }
}
