package com.aiyakuaile.clonespace.shell;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Binder;
import android.os.ParcelFileDescriptor;

import com.aiyakuaile.clonespace.engine.core.log.CloneLog;

import java.io.File;
import java.io.FileNotFoundException;
import java.security.MessageDigest;
import java.util.List;

/**
 * Read-only log channel from a shell clone back to the host app.
 *
 * Shell logs were unreachable: CloneLog writes under the current
 * app's private clonespace/logs/, and a shell is its own uid, so
 * sessions (clone + in-shell GMS) existed but the host could not
 * read them and the home menu hid the entry. This provider exposes
 * list/read/delete for the shell's virtual user 0 sessions.
 *
 * Auth: shells are re-signed with the independent key, so signature
 * permissions cannot work. The caller must be the host package AND
 * carry the host release certificate fingerprint (pinned below),
 * which a same-name impostor on a host-less device cannot forge.
 */
public class ShellLogProvider extends ContentProvider {

    private static final String HOST_PACKAGE = "com.aiyakuaile.clonespace";
    private static final String HOST_CERT_SHA256 =
            "45B6C482CDAFB53CF8434A822738513E533203A14AAC96E405AA547CA781958F";

    @Override
    public boolean onCreate() {
        return true;
    }

    private void enforceHostCaller() {
        int uid = Binder.getCallingUid();
        if (uid == android.os.Process.myUid()) return;
        PackageManager pm = getContext().getPackageManager();
        String[] pkgs = pm.getPackagesForUid(uid);
        boolean ok = false;
        if (pkgs != null) {
            for (String pkg : pkgs) {
                if (HOST_PACKAGE.equals(pkg) && certMatches(pm, pkg)) {
                    ok = true;
                    break;
                }
            }
        }
        if (!ok) {
            throw new SecurityException("shell logs are host-only");
        }
    }

    private boolean certMatches(PackageManager pm, String pkg) {
        try {
            PackageInfo pi = pm.getPackageInfo(pkg,
                    PackageManager.GET_SIGNING_CERTIFICATES);
            if (pi.signingInfo == null) return false;
            Signature[] sigs = pi.signingInfo.getApkContentsSigners();
            if (sigs == null) return false;
            for (Signature sig : sigs) {
                byte[] digest = MessageDigest.getInstance("SHA-256")
                        .digest(sig.toByteArray());
                StringBuilder hex = new StringBuilder();
                for (byte b : digest) hex.append(String.format("%02X", b));
                if (HOST_CERT_SHA256.equals(hex.toString())) return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private String segment(Uri uri, int index) {
        List<String> parts = uri.getPathSegments();
        return index < parts.size() ? parts.get(index) : null;
    }

    private String safePackage(Uri uri) {
        String pkg = segment(uri, 1);
        if (pkg == null || !pkg.matches("[A-Za-z0-9._-]+")
                || pkg.contains("..")) {
            throw new SecurityException("bad package");
        }
        return pkg;
    }

    private String safeFile(Uri uri) {
        String file = segment(uri, 2);
        if (file == null || !file.matches("[A-Za-z0-9._-]+\\.log")
                || file.contains("..")) {
            throw new SecurityException("bad file");
        }
        return file;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        enforceHostCaller();
        String pkg = safePackage(uri);
        MatrixCursor cursor = new MatrixCursor(new String[]{
                "package", "fileName", "startTime", "size", "hasCrash", "current"});
        for (CloneLog.SessionInfo s : CloneLog.listSessions(0, pkg)) {
            cursor.addRow(new Object[]{pkg, s.fileName, s.startTimeMillis,
                    s.sizeBytes, s.hasCrash ? 1 : 0, s.current ? 1 : 0});
        }
        return cursor;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode)
            throws FileNotFoundException {
        enforceHostCaller();
        if (!"r".equals(mode)) throw new SecurityException("read-only");
        String pkg = safePackage(uri);
        String fileName = safeFile(uri);
        File dir = CloneLog.getSessionsDir(0, pkg);
        File file = new File(dir, fileName);
        try {
            if (!file.getCanonicalPath().startsWith(
                    dir.getCanonicalPath() + File.separator)) {
                throw new SecurityException("path escape");
            }
        } catch (java.io.IOException e) {
            throw new FileNotFoundException(fileName);
        }
        return ParcelFileDescriptor.open(file,
                ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        enforceHostCaller();
        if ("clear".equals(segment(uri, 0))) {
            return CloneLog.clearAllLogs().sessionCount;
        }
        return CloneLog.deleteSession(0, safePackage(uri), safeFile(uri)) ? 1 : 0;
    }

    @Override
    public String getType(Uri uri) {
        return "text/plain";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new SecurityException("read-only");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection,
                      String[] selectionArgs) {
        throw new SecurityException("read-only");
    }
}
