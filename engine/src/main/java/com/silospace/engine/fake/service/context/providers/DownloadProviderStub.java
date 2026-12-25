package com.silospace.engine.fake.service.context.providers;

import android.content.ContentValues;
import android.database.MatrixCursor;
import android.net.Uri;
import android.text.TextUtils;

import java.io.File;
import java.lang.reflect.Method;

import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.core.IOCore;
import com.silospace.engine.utils.FileUtils;
import com.silospace.engine.utils.Slog;

/**
 * Wraps the system DownloadProvider ("downloads" and "downloads.documents")
 * so DownloadManager.enqueue/query/remove calls from virtualized guests:
 * 1) align notificationpackage and AttributionSource with the host UID,
 * 2) translate file:// destination hint URIs into CloneSpace's host-accessible
 *    external directory and pre-create parent folders, and
 * 3) fail soft on cross-UID SecurityExceptions instead of crashing downloads.
 */
public class DownloadProviderStub extends ContentProviderStub {
    private static final String TAG = "DownloadProviderStub";

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        String methodName = method.getName();
        if ("insert".equals(methodName) || "bulkInsert".equals(methodName) || "update".equals(methodName)) {
            sanitizeArgs(args);
        }
        try {
            return super.invoke(proxy, method, args);
        } catch (SecurityException | IllegalArgumentException e) {
            Slog.w(TAG, "Fail-soft in DownloadProvider." + methodName + ": " + e.getMessage());
            if ("query".equals(methodName)) {
                return guardReturn(method, new MatrixCursor(new String[]{"_id", "status", "reason", "local_uri"}),
                        "DownloadProviderStub.queryFailSoft");
            }
            if ("update".equals(methodName) || "delete".equals(methodName) || "bulkInsert".equals(methodName)) {
                return guardReturn(method, 0, "DownloadProviderStub.writeFailSoft");
            }
            return guardReturn(method, null, "DownloadProviderStub.failSoft");
        }
    }

    private static void sanitizeArgs(Object[] args) {
        if (args == null) return;
        String hostPkg = CloneSpaceCore.getHostPkg();
        for (int i = 0; i < args.length; i++) {
            Object arg = args[i];
            if (arg instanceof ContentValues) {
                args[i] = sanitizeContentValues((ContentValues) arg, hostPkg);
            } else if (arg instanceof ContentValues[]) {
                ContentValues[] origArr = (ContentValues[]) arg;
                ContentValues[] copyArr = new ContentValues[origArr.length];
                for (int j = 0; j < origArr.length; j++) {
                    copyArr[j] = origArr[j] == null ? null : sanitizeContentValues(origArr[j], hostPkg);
                }
                args[i] = copyArr;
            }
        }
    }

    private static ContentValues sanitizeContentValues(ContentValues orig, String hostPkg) {
        ContentValues copy = new ContentValues(orig);
        if (!TextUtils.isEmpty(hostPkg) && copy.containsKey("notificationpackage")) {
            copy.put("notificationpackage", hostPkg);
        }
        if (copy.containsKey("otheruid")) {
            copy.remove("otheruid");
        }
        String hint = copy.getAsString("hint");
        if (!TextUtils.isEmpty(hint) && hint.startsWith("file://")) {
            try {
                Uri uri = Uri.parse(hint);
                String path = uri.getPath();
                if (!TextUtils.isEmpty(path)) {
                    String redirected = IOCore.get().redirectPath(path);
                    if (!TextUtils.isEmpty(redirected)) {
                        File destFile = new File(redirected);
                        File parent = destFile.getParentFile();
                        if (parent != null && !parent.exists()) {
                            FileUtils.mkdirs(parent);
                        }
                        if (!redirected.equals(path)) {
                            copy.put("hint", Uri.fromFile(destFile).toString());
                        }
                    }
                }
            } catch (Throwable t) {
                Slog.w(TAG, "Failed to translate download hint URI: " + hint, t);
            }
        }
        return copy;
    }
}
