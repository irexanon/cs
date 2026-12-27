package top.niunaijun.blackbox.fake.service;

import android.content.Context;
import android.os.IBinder;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import black.android.os.BRServiceManager;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.app.BActivityThread;
import top.niunaijun.blackbox.fake.hook.BinderInvocationStub;
import top.niunaijun.blackbox.utils.AttributionSourceUtils;
import top.niunaijun.blackbox.utils.Slog;

public class INsdManagerProxy extends BinderInvocationStub {
    public static final String TAG = "INsdManagerProxy";

    public INsdManagerProxy() {
        super(BRServiceManager.get().getService(Context.NSD_SERVICE));
    }

    @Override
    protected Object getWho() {
        try {
            IBinder binder = BRServiceManager.get().getService(Context.NSD_SERVICE);
            if (binder == null) {
                return null;
            }
            Class<?> stubClass = Class.forName("android.net.nsd.INsdManager$Stub");
            Method asInterface = stubClass.getMethod("asInterface", IBinder.class);
            return asInterface.invoke(null, binder);
        } catch (Throwable e) {
            Slog.d(TAG, "getWho error: " + e.getMessage());
            return null;
        }
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        if (BRServiceManager.get().getService(Context.NSD_SERVICE) != null) {
            replaceSystemService(Context.NSD_SERVICE);
        }
    }

    @Override
    public boolean isBadEnv() {
        IBinder binder = BRServiceManager.get().getService(Context.NSD_SERVICE);
        return binder != null && binder != this;
    }

    private static void rewriteCallingIdentity(String methodName, Object[] args) {
        if (args == null) {
            return;
        }
        String hostPkg = BlackBoxCore.getHostPkg();
        String appPkg = null;
        int userId = 0;
        try {
            appPkg = BActivityThread.getAppPackageName();
            userId = BActivityThread.getUserId();
        } catch (Throwable ignored) {
        }
        if (hostPkg != null && !hostPkg.isEmpty()) {
            boolean isConnect = "connect".equals(methodName);
            for (int i = 0; i < args.length; i++) {
                Object arg = args[i];
                if (arg instanceof String) {
                    String s = (String) arg;
                    if (hostPkg.equals(s)) {
                        continue;
                    }
                    boolean shouldRewrite = (isConnect && s.contains("."))
                            || (appPkg != null && appPkg.equals(s))
                            || top.niunaijun.blackbox.core.GmsCore.isGoogleAppOrService(s);
                    if (!shouldRewrite && s.contains(".")) {
                        try {
                            shouldRewrite = BlackBoxCore.get().isInstalled(s, userId)
                                    || (userId != 0 && BlackBoxCore.get().isInstalled(s, 0));
                        } catch (Throwable ignored) {
                        }
                    }
                    if (shouldRewrite) {
                        args[i] = hostPkg;
                    }
                }
            }
        }
        AttributionSourceUtils.fixAttributionSourceInArgs(args);
    }

    private static Object safeDefault(Method method) {
        Class<?> rt = method.getReturnType();
        if (rt == void.class || rt == Void.class) return null;
        if (rt == boolean.class || rt == Boolean.class) return false;
        if (rt == int.class || rt == Integer.class) return 0;
        if (rt == long.class || rt == Long.class) return 0L;
        if (rt == float.class || rt == Float.class) return 0f;
        if (rt == double.class || rt == Double.class) return 0d;
        if (rt == short.class || rt == Short.class) return (short) 0;
        if (rt == byte.class || rt == Byte.class) return (byte) 0;
        if (rt == char.class || rt == Character.class) return (char) 0;
        return null;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        rewriteCallingIdentity(method.getName(), args);
        try {
            return super.invoke(proxy, method, args);
        } catch (SecurityException e) {
            Slog.w(TAG, "INsdManager SecurityException in " + method.getName() + ": " + e.getMessage());
            return safeDefault(method);
        } catch (InvocationTargetException e) {
            Throwable target = e.getTargetException();
            if (target instanceof SecurityException) {
                Slog.w(TAG, "INsdManager wrapped SecurityException in " + method.getName() + ": " + target.getMessage());
                return safeDefault(method);
            }
            throw target != null ? target : e;
        }
    }
}
