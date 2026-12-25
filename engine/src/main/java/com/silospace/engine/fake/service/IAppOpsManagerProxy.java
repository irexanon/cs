package com.silospace.engine.fake.service;

import android.app.AppOpsManager;
import android.content.Context;
import android.os.IBinder;

import java.lang.reflect.Method;

import black.android.app.BRAppOpsManager;
import black.android.os.BRServiceManager;
import black.com.android.internal.app.BRIAppOpsServiceStub;
import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.app.BActivityThread;
import com.silospace.engine.core.policy.VirtualPermissionManager;
import com.silospace.engine.fake.hook.BinderInvocationStub;
import com.silospace.engine.fake.hook.MethodHook;
import com.silospace.engine.fake.hook.ProxyMethod;
import com.silospace.engine.utils.MethodParameterUtils;
import com.silospace.engine.utils.Slog;


public class IAppOpsManagerProxy extends BinderInvocationStub {
    public IAppOpsManagerProxy() {
        super(BRServiceManager.get().getService(Context.APP_OPS_SERVICE));
    }

    @Override
    protected Object getWho() {
        IBinder call = BRServiceManager.get().getService(Context.APP_OPS_SERVICE);
        return BRIAppOpsServiceStub.get().asInterface(call);
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        if (BRAppOpsManager.get(null)._check_mService() != null) {
            AppOpsManager appOpsManager = (AppOpsManager) CloneSpaceCore.getContext().getSystemService(Context.APP_OPS_SERVICE);
            try {
                BRAppOpsManager.get(appOpsManager)._set_mService(getProxyInvocation());
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        replaceSystemService(Context.APP_OPS_SERVICE);
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        String methodName = method.getName();
        
        
        
        if (methodName.startsWith("check") || 
            methodName.startsWith("note") || 
            methodName.startsWith("start")) {
            if (isVirtuallyDeniedOp(args)) {
                Slog.d(TAG, "AppOps invoke: Denying virtually revoked op for " + methodName);
                return modeValue(method, args, AppOpsManager.MODE_IGNORED);
            }
            Slog.d(TAG, "AppOps invoke: Bypassing system for " + methodName + ", allowing operation");
            return modeValue(method, args, AppOpsManager.MODE_ALLOWED);
        }
        
        
        if (methodName.startsWith("finish")) {
            Slog.d(TAG, "AppOps invoke: Bypassing system for " + methodName);
            return guardReturn(method, null, "IAppOpsManagerProxy.invoke");
        }
        
        
        try {
            MethodParameterUtils.replaceFirstAppPkg(args);
            MethodParameterUtils.replaceLastUid(args);
            return guardReturn(method, super.invoke(proxy, method, args), "IAppOpsManagerProxy.invoke");
        } catch (SecurityException e) {
            
            Slog.w(TAG, "AppOps invoke: SecurityException caught for " + methodName + ", allowing operation", e);
            return allowedValue(method, args);
        } catch (Exception e) {
            Slog.e(TAG, "AppOps invoke: Error in method " + methodName, e);
            
            return allowedValue(method, args);
        }
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @ProxyMethod("noteProxyOperation")
    public static class NoteProxyOperation extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return AppOpsManager.MODE_ALLOWED;
        }
    }

    @ProxyMethod("checkPackage")
    public static class CheckPackage extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            
            return AppOpsManager.MODE_ALLOWED;
        }
    }

    @ProxyMethod("checkOperation")
    public static class CheckOperation extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            
            
            Slog.d(TAG, "AppOps CheckOperation: Bypassing system check, allowing operation");
            return AppOpsManager.MODE_ALLOWED;
        }
    }

    
    @ProxyMethod("checkOperationForDevice")
    public static class CheckOperationForDevice extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            
            Slog.d(TAG, "AppOps CheckOperationForDevice: Bypassing system check, allowing operation");
            return AppOpsManager.MODE_ALLOWED;
        }
    }

    @ProxyMethod("noteOperation")
    public static class NoteOperation extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            
            Slog.d(TAG, "AppOps NoteOperation: Bypassing system check, allowing operation");
            return AppOpsManager.MODE_ALLOWED;
        }
    }

    @ProxyMethod("checkOpNoThrow")
    public static class CheckOpNoThrow extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            
            Slog.d(TAG, "AppOps CheckOpNoThrow: Bypassing system check, allowing operation");
            return AppOpsManager.MODE_ALLOWED;
        }
    }

    
    @ProxyMethod("startOp")
    public static class StartOp extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            
            Slog.d(TAG, "AppOps StartOp: Bypassing system check, allowing operation");
            return AppOpsManager.MODE_ALLOWED;
        }
    }

    @ProxyMethod("startOpNoThrow")
    public static class StartOpNoThrow extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            
            Slog.d(TAG, "AppOps StartOpNoThrow: Bypassing system check, allowing operation");
            return AppOpsManager.MODE_ALLOWED;
        }
    }

    
    @ProxyMethod("finishOp")
    public static class FinishOp extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                int op = (int) args[0];
                String name = getOpPublicName(op);
                if (name != null && isMediaStorageOrAudioOp(name)) {
                    Slog.d(TAG, "AppOps FinishOp: Finishing operation: " + name);
                }
            } catch (Throwable ignored) {
            }
            return null;
        }
    }

    
    @ProxyMethod("noteOp")
    public static class NoteOp extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                int op = (int) args[0];
                String name = getOpPublicName(op);
                if (name != null && (name.contains("RECORD_AUDIO") || name.contains("AUDIO") || name.contains("MICROPHONE"))) {
                    Slog.d(TAG, "AppOps NoteOp: Allowing RECORD_AUDIO operation: " + name);
                    return AppOpsManager.MODE_ALLOWED;
                }
            } catch (Throwable ignored) {
            }
            return method.invoke(who, args);
        }
    }

    
    @ProxyMethod("noteOpNoThrow")
    public static class NoteOpNoThrow extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                int op = (int) args[0];
                String name = getOpPublicName(op);
                if (name != null && (name.contains("RECORD_AUDIO") || name.contains("AUDIO") || name.contains("MICROPHONE"))) {
                    Slog.d(TAG, "AppOps NoteOpNoThrow: Allowing RECORD_AUDIO operation: " + name);
                    return AppOpsManager.MODE_ALLOWED;
                }
            } catch (Throwable ignored) {
            }
            return method.invoke(who, args);
        }
    }

    private static boolean isMediaStorageOrAudioOp(String opPublicNameOrStr) {
        if (opPublicNameOrStr == null) return false;
        
        String n = opPublicNameOrStr.toUpperCase();
        return n.contains("READ_MEDIA")
                || n.contains("READ_EXTERNAL_STORAGE")
                || n.contains("RECORD_AUDIO")
                || n.contains("CAPTURE_AUDIO_OUTPUT")
                || n.contains("MODIFY_AUDIO_SETTINGS")
                || n.contains("AUDIO")
                || n.contains("MICROPHONE")
                || n.contains("FOREGROUND_SERVICE")
                || n.contains("SYSTEM_ALERT_WINDOW")
                || n.contains("WRITE_SETTINGS")
                || n.contains("ACCESS_FINE_LOCATION")
                || n.contains("ACCESS_COARSE_LOCATION")
                || n.contains("CAMERA")
                || n.contains("BODY_SENSORS")
                || n.contains("BLUETOOTH_SCAN")
                || n.contains("BLUETOOTH_CONNECT")
                || n.contains("BLUETOOTH_ADVERTISE")
                || n.contains("NEARBY_WIFI_DEVICES")
                || n.contains("POST_NOTIFICATIONS");
    }

    private static String getOpPublicName(int op) {
        try {
            
            java.lang.reflect.Method m = AppOpsManager.class.getMethod("opToPublicName", int.class);
            Object name = m.invoke(null, op);
            return name != null ? name.toString() : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isVirtuallyDeniedOp(Object[] args) {
        if (args == null || args.length == 0) return false;
        try {
            String guestPkg = BActivityThread.getAppPackageName();
            if (guestPkg == null || guestPkg.isEmpty()) return false;
            String opName = null;
            if (args[0] instanceof Integer) {
                opName = getOpPublicName((Integer) args[0]);
            } else if (args[0] instanceof String) {
                opName = (String) args[0];
            }
            if (opName == null) return false;
            String perm = VirtualPermissionManager.mapAppOpToPermission(opName);
            if (perm == null) return false;
            return VirtualPermissionManager.isExplicitlyDenied(
                    BActivityThread.getUserId(), guestPkg, perm);
        } catch (Throwable ignored) {
            return false;
        }
    }

    // MODE_ALLOWED is an int mode; boolean check/note variants mean
    // "allowed" as true, and guardReturn would convert Integer 0 to
    // false (denied) if it were passed through blindly.
    private static Object allowedValue(Method method, Object[] args) {
        return modeValue(method, args, AppOpsManager.MODE_ALLOWED);
    }

    private static Object modeValue(Method method, Object[] args, int opMode) {
        if (method.getReturnType() == boolean.class) {
            return opMode == AppOpsManager.MODE_ALLOWED;
        }
        if (method.getReturnType().getName().endsWith("SyncNotedAppOp")) {
            return newSyncNotedAppOp(method, args, opMode);
        }
        if (!method.getReturnType().isPrimitive()) {
            if (java.util.List.class.isAssignableFrom(method.getReturnType())) {
                return new java.util.ArrayList<>();
            }
            return null;
        }
        return guardReturn(method, opMode,
                "IAppOpsManagerProxy.modeValue");
    }

    private static volatile boolean sSyncOpBreadcrumbDone;

    private static Object newSyncNotedAppOp(Method method, Object[] args, int opMode) {
        Class<?> type = method.getReturnType();
        int op = 0;
        String pkg = null;
        String tag = null;
        boolean sawOp = false;
        if (args != null) {
            java.util.List<String> strings = new java.util.ArrayList<>();
            for (Object arg : args) {
                if (arg instanceof Integer && !sawOp) {
                    op = (Integer) arg;
                    sawOp = true;
                } else if (arg instanceof String) {
                    strings.add((String) arg);
                } else if (arg != null && arg.getClass().getName()
                        .endsWith("AttributionSource")) {
                    tag = invokeStringGetter(arg, "getAttributionTag");
                    pkg = invokeStringGetter(arg, "getPackageName");
                }
            }
            if (pkg == null && strings.size() >= 1) pkg = strings.get(0);
            if (tag == null && strings.size() >= 2) tag = strings.get(1);
        }
        if (op < 0 || op > 1000) op = 0;
        if (pkg == null) {
            try {
                pkg = CloneSpaceCore.getAppConfig() != null
                        ? CloneSpaceCore.getAppConfig().packageName
                        : CloneSpaceCore.getContext().getPackageName();
            } catch (Throwable ignored) {
                pkg = "android";
            }
        }

        Object result = syncOpFromParcel(type, opMode, op, tag, pkg);
        String via = "parcel";
        if (result == null) {
            result = syncOpFromDeclaredCtor(type, opMode, op, tag, pkg);
            via = "declared-ctor";
        }
        if (result == null) {
            result = syncOpFromPublicCtor(type, opMode, op, tag);
            via = "public-ctor";
        }
        if (!sSyncOpBreadcrumbDone) {
            sSyncOpBreadcrumbDone = true;
            try {
                com.silospace.engine.core.log.CloneLog.breadcrumb(
                        "avail SyncNotedAppOp " + method.getName() + " op=" + op
                                + " -> " + (result != null ? via : "FAILED null"));
            } catch (Throwable ignored) {
            }
        }
        return result;
    }

    private static String invokeStringGetter(Object target, String name) {
        try {
            Object value = target.getClass().getMethod(name).invoke(target);
            return value instanceof String ? (String) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object syncOpFromParcel(Class<?> type, int opMode, int op, String tag, String pkg) {
        android.os.Parcel parcel = null;
        try {
            Object creator = type.getField("CREATOR").get(null);
            if (creator == null) return null;
            parcel = android.os.Parcel.obtain();
            byte flg = 0;
            if (tag != null) flg |= 0x4;
            if (pkg != null) flg |= 0x8;
            parcel.writeByte(flg);
            parcel.writeInt(opMode);
            parcel.writeInt(op);
            if (tag != null) parcel.writeString(tag);
            if (pkg != null) parcel.writeString(pkg);
            parcel.setDataPosition(0);
            Method create = creator.getClass().getMethod(
                    "createFromParcel", android.os.Parcel.class);
            Object result = create.invoke(creator, parcel);
            return type.isInstance(result) ? result : null;
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (parcel != null) parcel.recycle();
        }
    }

    private static Object syncOpFromDeclaredCtor(Class<?> type, int opMode, int op, String tag, String pkg) {
        try {
            java.lang.reflect.Constructor<?> ctor = type.getDeclaredConstructor(
                    int.class, int.class, String.class, String.class);
            ctor.setAccessible(true);
            return ctor.newInstance(opMode, op, tag, pkg);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object syncOpFromPublicCtor(Class<?> type, int opMode, int op, String tag) {
        try {
            Object result = type.getConstructor(int.class, String.class)
                    .newInstance(op, tag);
            try {
                java.lang.reflect.Field mode = type.getDeclaredField("mOpMode");
                mode.setAccessible(true);
                mode.setInt(result, opMode);
            } catch (Throwable ignored) {
            }
            return result;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
