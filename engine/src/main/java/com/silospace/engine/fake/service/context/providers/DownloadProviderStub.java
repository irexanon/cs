package com.silospace.engine.fake.service.context.providers;

import android.content.ContentValues;
import android.net.Uri;
import android.os.Bundle;
import android.os.IInterface;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.fake.hook.ClassInvocationStub;
import com.silospace.engine.utils.AttributionSourceUtils;
import com.silospace.engine.utils.Slog;

/**
 * Proxy for Android's {@code downloads} ContentProvider (matching c.apk's
 * DownloadProviderProxy).
 *
 * Cloned apps invoking DownloadManager pass their guest package name in
 * {@code notificationpackage} and occasionally {@code otheruid}, causing the
 * system DownloadProvider to reject the insert with a SecurityException
 * ("Invalid value for notificationpackage / otheruid"). Rewriting those
 * fields and aligning calling-package / AttributionSource to the host lets
 * downloads work cleanly inside clones.
 */
public class DownloadProviderStub extends ClassInvocationStub implements BContentProvider {
    private static final String TAG = "DownloadProviderStub";
    private static final String COL_NOTIFICATION_PACKAGE = "notificationpackage";
    private static final String COL_OTHER_UID = "otheruid";

    private IInterface mBase;
    private String mHostPkg;

    @Override
    public IInterface wrapper(IInterface contentProviderProxy, String appPkg) {
        mBase = contentProviderProxy;
        mHostPkg = appPkg != null ? appPkg : CloneSpaceCore.getHostPkg();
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
            return guardReturn(method, method.invoke(mBase, args), "DownloadProviderStub.asBinder");
        }

        if (args != null && args.length > 0) {
            rewriteCallingPackageAndAttribution(args);
            if ("insert".equals(methodName) || "bulkInsert".equals(methodName) || "update".equals(methodName)) {
                sanitizeDownloadContentValues(args);
            }
        }

        try {
            return guardReturn(method, method.invoke(mBase, args), "DownloadProviderStub.invoke");
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            if (cause instanceof SecurityException || isUidMismatch(cause)) {
                Slog.w(TAG, "Guarded error in downloads." + methodName + ": " + cause.getMessage());
                return guardReturn(method, safeDefault(methodName, method.getReturnType()), "DownloadProviderStub.failSoft");
            }
            throw cause;
        }
    }

    private void rewriteCallingPackageAndAttribution(Object[] args) {
        String guestPkg = null;
        try {
            guestPkg = CloneSpaceCore.getAppPackageName();
        } catch (Throwable ignored) {
        }
        String hostPkg = mHostPkg != null ? mHostPkg : CloneSpaceCore.getHostPkg();
        if (guestPkg != null && hostPkg != null && !guestPkg.equals(hostPkg)) {
            for (int i = 0; i < args.length; i++) {
                if (guestPkg.equals(args[i])) {
                    args[i] = hostPkg;
                }
            }
        }
        AttributionSourceUtils.fixAttributionSourceInArgs(args);
    }

    private void sanitizeDownloadContentValues(Object[] args) {
        String hostPkg = mHostPkg != null ? mHostPkg : CloneSpaceCore.getHostPkg();
        for (Object arg : args) {
            if (arg instanceof ContentValues) {
                sanitizeSingle((ContentValues) arg, hostPkg);
            } else if (arg instanceof ContentValues[]) {
                ContentValues[] arr = (ContentValues[]) arg;
                for (ContentValues cv : arr) {
                    if (cv != null) {
                        sanitizeSingle(cv, hostPkg);
                    }
                }
            }
        }
    }

    private static void sanitizeSingle(ContentValues cv, String hostPkg) {
        if (cv.containsKey(COL_NOTIFICATION_PACKAGE) && hostPkg != null) {
            cv.put(COL_NOTIFICATION_PACKAGE, hostPkg);
        }
        if (cv.containsKey(COL_OTHER_UID)) {
            cv.remove(COL_OTHER_UID);
        }
    }

    private static boolean isUidMismatch(Throwable cause) {
        String msg = cause != null ? cause.getMessage() : null;
        if (msg == null) return false;
        return msg.contains("doesn't match") || msg.contains("otheruid") || msg.contains("notificationpackage");
    }

    private static Object safeDefault(String methodName, Class<?> returnType) {
        if ("insert".equals(methodName)) {
            return Uri.parse("content://downloads/my_downloads/-1");
        }
        if ("bulkInsert".equals(methodName) || "update".equals(methodName) || "delete".equals(methodName)) {
            return 0;
        }
        if ("call".equals(methodName) || returnType == Bundle.class) {
            return new Bundle();
        }
        return null;
    }
}
