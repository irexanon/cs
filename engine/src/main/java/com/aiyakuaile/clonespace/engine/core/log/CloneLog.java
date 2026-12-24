package com.aiyakuaile.clonespace.engine.core.log;

import android.os.Build;
import android.os.Process;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.aiyakuaile.clonespace.engine.core.device.DeviceProfileManager;
import com.aiyakuaile.clonespace.engine.core.env.BEnvironment;
import com.aiyakuaile.clonespace.engine.entity.AppConfig;
import com.aiyakuaile.clonespace.engine.utils.FileUtils;
import com.aiyakuaile.clonespace.engine.utils.Slog;

/**
 * Per-clone log storage framework, bound to space + package.
 *
 * Layout under the host-private {@code clonespace/logs/} directory:
 * <pre>
 * logs/&lt;userId&gt;/&lt;package&gt;/sessions/&lt;yyyyMMdd-HHmmss&gt;.log
 * logs/&lt;userId&gt;/&lt;package&gt;/current.session   (name of the live session file)
 * logs/&lt;userId&gt;/&lt;package&gt;/pids              (guest pid registry)
 * </pre>
 * Every launch of a clone (host launchApk, or a guest main process
 * starting with no live session) creates a NEW session file with a
 * metadata header. Crash records are appended into the current session;
 * the runtime logcat snapshot is finalized into the current session
 * when the viewer opens (clone running) — the snapshot section is
 * replaced, not duplicated. Retention: last {@link #MAX_SESSIONS}
 * sessions and {@link #MAX_APP_BYTES} per clone, oldest deleted first,
 * the current session is never pruned.
 *
 * Logs never leave the device unless the user explicitly shares them.
 */
public class CloneLog {
    private static final String TAG = "CloneLog";
    private static final long MAX_SESSION_BYTES = 1024 * 1024;
    private static final int MAX_SESSIONS = 20;
    private static final long MAX_APP_BYTES = 10L * 1024 * 1024;
    /** A session created this recently is reused by the guest process start. */
    private static final long SESSION_REUSE_WINDOW_MS = 90_000;
    private static final Object LOCK = new Object();

    private static final String SNAPSHOT_BEGIN = "---- logcat snapshot ";
    private static final String SNAPSHOT_END = "---- end snapshot ----";

    // Breadcrumb identity for the guest process this code runs in.
    // Hooks inject before initProcess knows the clone, so early stages
    // are buffered and flushed into the session at onProcessStart.
    private static volatile int sCrumbUserId = -1;
    private static volatile String sCrumbPackage;
    private static final List<String> sPendingCrumbs = new ArrayList<>();

    private CloneLog() {
    }

    /** One saved log session of a clone. */
    public static class SessionInfo {
        public final String fileName;
        public final File file;
        public final long startTimeMillis;
        public final long sizeBytes;
        public final boolean hasCrash;
        public final boolean current;

        SessionInfo(String fileName, File file, long startTimeMillis, long sizeBytes,
                    boolean hasCrash, boolean current) {
            this.fileName = fileName;
            this.file = file;
            this.startTimeMillis = startTimeMillis;
            this.sizeBytes = sizeBytes;
            this.hasCrash = hasCrash;
            this.current = current;
        }
    }

    /** Aggregate size/count for cleanup UI. */
    public static class LogStats {
        public final long sizeBytes;
        public final int sessionCount;
        public final int appCount;

        LogStats(long sizeBytes, int sessionCount, int appCount) {
            this.sizeBytes = sizeBytes;
            this.sessionCount = sessionCount;
            this.appCount = appCount;
        }
    }

    /** Stats factory for host-side aggregation incl. shell logs. */
    public static LogStats logStats(long sizeBytes, int sessionCount, int appCount) {
        return new LogStats(sizeBytes, sessionCount, appCount);
    }

    /** Row factory for sessions listed through a shell log provider. */
    public static SessionInfo sessionInfo(String fileName, long startTimeMillis,
                                          long sizeBytes, boolean hasCrash,
                                          boolean current) {
        return new SessionInfo(fileName, new File(fileName), startTimeMillis,
                sizeBytes, hasCrash, current);
    }

    // ---- file locations -------------------------------------------------

    public static File getSpaceLogsDir(int userId) {
        return new File(BEnvironment.getLogsDir(), String.valueOf(userId));
    }

    public static File getAppLogsDir(int userId, String packageName) {
        return new File(getSpaceLogsDir(userId), sanitize(packageName));
    }

    public static File getSessionsDir(int userId, String packageName) {
        return new File(getAppLogsDir(userId, packageName), "sessions");
    }

    private static File getCurrentPointerFile(int userId, String packageName) {
        return new File(getAppLogsDir(userId, packageName), "current.session");
    }

    private static File getPidFile(int userId, String packageName) {
        return new File(getAppLogsDir(userId, packageName), "pids");
    }

    private static String sanitize(String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            return "unknown";
        }
        return packageName.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    // ---- session lifecycle ----------------------------------------------

    /**
     * Start a new log session for this clone. Called by the host on every
     * user launch (CloneSpaceCore.launchApk) and by the guest when its
     * main process starts without a live session.
     */
    public static File startSession(int userId, String packageName, String appVersion) {
        synchronized (LOCK) {
            try {
                migrateLegacyLocked(userId, packageName);
                File dir = getSessionsDir(userId, packageName);
                FileUtils.mkdirs(dir);
                String base = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
                        .format(new Date());
                File file = new File(dir, base + ".log");
                int suffix = 1;
                while (file.exists()) {
                    file = new File(dir, base + "-" + (suffix++) + ".log");
                }
                StringBuilder header = new StringBuilder();
                header.append("# CloneSpace log session\n");
                header.append("# start: ").append(timestamp()).append('\n');
                header.append("# space: ").append(userId + 1)
                        .append(" (userId=").append(userId).append(")\n");
                header.append("# package: ").append(packageName).append('\n');
                String hostVersion = hostVersion();
                if (hostVersion != null) {
                    header.append("# host version: ").append(hostVersion).append('\n');
                }
                if (appVersion != null && !appVersion.isEmpty()) {
                    header.append("# app version: ").append(appVersion).append('\n');
                }
                try {
                    header.append("# device profile: ")
                            .append(DeviceProfileManager.getOrCreate(userId).displayModel())
                            .append(" / Android ").append(Build.VERSION.RELEASE).append('\n');
                } catch (Throwable ignored) {
                }
                header.append('\n');
                writeText(file, header.toString(), false);
                writeText(getCurrentPointerFile(userId, packageName), file.getName(), false);
                pruneLocked(userId, packageName);
                return file;
            } catch (Throwable e) {
                Slog.w(TAG, "startSession failed", e);
                return null;
            }
        }
    }

    /**
     * Host (CloneSpace) versionName for the session header, so a stale
     * session from before an upgrade is recognisable in self-check
     * reports. Read through the real package manager; in a guest process
     * the host package is queried by name, never the spoofed identity.
     */
    private static String hostVersion() {
        try {
            // ActivityThread is a hidden API, absent from the SDK stub.
            Object appObj = Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null);
            if (!(appObj instanceof android.app.Application)) return null;
            android.app.Application app = (android.app.Application) appObj;
            return app.getPackageManager()
                    .getPackageInfo(app.getPackageName(), 0).versionName;
        } catch (Throwable e) {
            return null;
        }
    }

    /** Current session file, or null when none exists (yet). */
    public static File getCurrentSessionFile(int userId, String packageName) {
        synchronized (LOCK) {
            return currentSessionFileLocked(userId, packageName);
        }
    }

    private static File currentSessionFileLocked(int userId, String packageName) {
        String name = readFile(getCurrentPointerFile(userId, packageName)).trim();
        if (name.isEmpty() || name.contains("/") || name.contains("\\")) {
            return null;
        }
        File file = new File(getSessionsDir(userId, packageName), name);
        return file.exists() ? file : null;
    }

    private static File ensureSessionLocked(int userId, String packageName, String appVersion) {
        File current = currentSessionFileLocked(userId, packageName);
        if (current != null) {
            return current;
        }
        // startSession re-enters LOCK (synchronized is reentrant).
        return startSession(userId, packageName, appVersion);
    }

    // ---- guest side -----------------------------------------------------

    /**
     * Synchronous stage marker appended (and fsynced) to the current
     * session, so a guest that dies silently — native crash, system
     * kill, System.exit — still shows the last stage it reached.
     * Before the clone identity is known (hook injection runs before
     * initProcess) markers are buffered and flushed by onProcessStart.
     */
    public static void breadcrumb(String stage) {
        breadcrumb(stage, null);
    }

    public static void breadcrumb(String stage, Throwable error) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("---- stage ").append(timestamp())
                    .append(" pid=").append(Process.myPid())
                    .append(' ').append(stage).append(" ----\n");
            if (error != null) {
                StringWriter sw = new StringWriter();
                error.printStackTrace(new PrintWriter(sw));
                sb.append(sw);
            }
            synchronized (LOCK) {
                if (sCrumbPackage == null) {
                    if (sPendingCrumbs.size() < 64) {
                        sPendingCrumbs.add(sb.toString());
                    }
                    return;
                }
                File target = ensureSessionLocked(sCrumbUserId, sCrumbPackage, null);
                if (target != null) {
                    appendTextLocked(target, sb.toString());
                }
            }
        } catch (Throwable ignored) {
            // Breadcrumbs must never break guest startup.
        }
    }

    /**
     * Stage marker written by the server/host side for a specific clone
     * (process spawn, dedupe decision, guest death). Guest breadcrumbs
     * alone cannot distinguish "never spawned" from "died before init".
     */
    public static void serverBreadcrumb(int userId, String packageName, String stage) {
        if (packageName == null) return;
        try {
            synchronized (LOCK) {
                File target = currentSessionFileLocked(userId, packageName);
                if (target != null) {
                    appendTextLocked(target, "---- server " + timestamp()
                            + " pid=" + Process.myPid() + ' ' + stage + " ----\n");
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** True when the session header names a different host version. */
    private static boolean sessionHostVersionStale(File session) {
        try {
            String host = hostVersion();
            if (host == null || session == null) return false;
            byte[] buf = new byte[1024];
            int n;
            try (java.io.FileInputStream in = new java.io.FileInputStream(session)) {
                n = in.read(buf);
            }
            String head = n > 0 ? new String(buf, 0, n,
                    java.nio.charset.StandardCharsets.UTF_8) : "";
            int idx = head.indexOf("# host version: ");
            if (idx < 0) return true;
            int end = head.indexOf('\n', idx);
            String recorded = head.substring(idx + 16,
                    end < 0 ? head.length() : end).trim();
            return !host.equals(recorded);
        } catch (Throwable e) {
            return false;
        }
    }

    /** Called from BActivityThread.initProcess, earliest guest point. */
    public static void onProcessStart(AppConfig config) {
        if (config == null || config.packageName == null) {
            return;
        }
        try {
            synchronized (LOCK) {
                sCrumbUserId = config.userId;
                sCrumbPackage = config.packageName;
                boolean mainProcess = config.packageName.equals(config.processName);
                File current = currentSessionFileLocked(config.userId, config.packageName);
                boolean liveSession = current != null
                        && (System.currentTimeMillis() - current.lastModified()
                                < SESSION_REUSE_WINDOW_MS
                            || !getLivePidsLocked(config.userId, config.packageName).isEmpty());
                if (current != null && sessionHostVersionStale(current)) {
                    // Session opened by an older host build: its crashes
                    // say nothing about current code, and a long-lived
                    // service guest (GMS) keeps appending so the reuse
                    // window never expires. Rotate on upgrade.
                    liveSession = false;
                }
                if (!liveSession && (mainProcess || current == null
                        || sessionHostVersionStale(current))) {
                    // Opened through a path other than host launchApk
                    // (e.g. notification): this open gets its own session.
                    current = startSession(config.userId, config.packageName, null);
                }
                registerPidLocked(config.userId, config.packageName,
                        Process.myPid(), config.processName);
                File target = current != null ? current
                        : ensureSessionLocked(config.userId, config.packageName, null);
                if (target != null) {
                    appendTextLocked(target,
                            "---- process start " + timestamp()
                                    + " pid=" + Process.myPid()
                                    + " process=" + config.processName + " ----\n");
                    // Stages reached before identity was known (hooks).
                    for (String crumb : sPendingCrumbs) {
                        appendTextLocked(target, crumb);
                    }
                    sPendingCrumbs.clear();
                }
            }
        } catch (Throwable e) {
            Slog.w(TAG, "onProcessStart failed", e);
        }
    }

    public static void appendCrash(int userId, String packageName, String processName,
                                   String appVersion, Thread thread, Throwable error) {
        try {
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            pw.println("==== CRASH " + timestamp() + " ====");
            pw.println("package: " + packageName);
            pw.println("space: " + (userId + 1) + " (userId=" + userId + ")");
            pw.println("process: " + processName + " pid=" + Process.myPid());
            pw.println("thread: " + (thread == null ? "?" : thread.getName()));
            if (appVersion != null) {
                pw.println("app version: " + appVersion);
            }
            try {
                pw.println("device profile: " + DeviceProfileManager.getOrCreate(userId).displayModel()
                        + " / Android " + Build.VERSION.RELEASE);
            } catch (Throwable ignored) {
            }
            if (error != null) {
                error.printStackTrace(pw);
            }
            pw.println();
            pw.flush();
            synchronized (LOCK) {
                File target = ensureSessionLocked(userId, packageName, appVersion);
                if (target != null) {
                    appendTextLocked(target, sw.toString());
                }
            }
        } catch (Throwable e) {
            Slog.w(TAG, "appendCrash failed", e);
        }
    }

    private static void registerPidLocked(int userId, String packageName, int pid,
                                          String processName) {
        Map<Integer, String> entries = readPidEntries(userId, packageName);
        entries.put(pid, processName == null ? packageName : processName);
        entries.keySet().removeIf(p -> p != pid && !isAlive(p));
        writePidEntries(userId, packageName, entries);
    }

    // ---- host side ------------------------------------------------------

    /**
     * All registered pids, including dead ones (no pruning): evidence
     * of a silent death lives in logcat lines tagged with the dead pid
     * and in system-pid lines mentioning it.
     */
    public static List<Integer> getRegisteredPids(int userId, String packageName) {
        synchronized (LOCK) {
            return new ArrayList<>(readPidEntries(userId, packageName).keySet());
        }
    }

    /** Live pids of this clone's guest processes (prunes stale entries). */
    public static List<Integer> getLivePids(int userId, String packageName) {
        synchronized (LOCK) {
            return getLivePidsLocked(userId, packageName);
        }
    }

    private static List<Integer> getLivePidsLocked(int userId, String packageName) {
        Map<Integer, String> entries = readPidEntries(userId, packageName);
        List<Integer> live = new ArrayList<>();
        for (Integer pid : entries.keySet()) {
            if (isAlive(pid)) {
                live.add(pid);
            }
        }
        if (live.size() != entries.size()) {
            entries.keySet().retainAll(live);
            writePidEntries(userId, packageName, entries);
        }
        return live;
    }

    private static boolean isAlive(int pid) {
        // Guest processes share the host UID, so /proc/<pid> is readable.
        return pid > 0 && new File("/proc/" + pid).exists();
    }

    /**
     * Finalize a runtime logcat snapshot into the current session,
     * replacing the previous snapshot section instead of appending a
     * duplicate. Returns the session file written, or null.
     */
    public static File finalizeSnapshot(int userId, String packageName, String content) {
        synchronized (LOCK) {
            File target = ensureSessionLocked(userId, packageName, null);
            if (target == null) {
                return null;
            }
            String existing = readFile(target);
            int begin = existing.indexOf(SNAPSHOT_BEGIN);
            if (begin >= 0) {
                int end = existing.indexOf(SNAPSHOT_END, begin);
                if (end >= 0) {
                    existing = existing.substring(0, begin)
                            + existing.substring(end + SNAPSHOT_END.length());
                } else {
                    existing = existing.substring(0, begin);
                }
            }
            String snapshot = content == null ? "" : content;
            if (snapshot.length() > MAX_SESSION_BYTES) {
                snapshot = snapshot.substring(snapshot.length() - (int) MAX_SESSION_BYTES);
            }
            StringBuilder sb = new StringBuilder(existing);
            if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n') {
                sb.append('\n');
            }
            sb.append(SNAPSHOT_BEGIN).append(timestamp()).append(" ----\n");
            sb.append(snapshot);
            if (!snapshot.endsWith("\n")) {
                sb.append('\n');
            }
            sb.append(SNAPSHOT_END).append('\n');
            writeText(target, sb.toString(), false);
            pruneLocked(userId, packageName);
            return target;
        }
    }

    /** Sessions of one clone, newest first. */
    public static List<SessionInfo> listSessions(int userId, String packageName) {
        synchronized (LOCK) {
            migrateLegacyLocked(userId, packageName);
            List<SessionInfo> result = new ArrayList<>();
            File current = currentSessionFileLocked(userId, packageName);
            for (File file : sessionFilesLocked(userId, packageName)) {
                result.add(new SessionInfo(
                        file.getName(), file, parseStartTime(file),
                        file.length(), containsCrash(file),
                        current != null && file.getName().equals(current.getName())));
            }
            result.sort((a, b) -> Long.compare(b.startTimeMillis, a.startTimeMillis));
            return result;
        }
    }

    public static boolean deleteSession(int userId, String packageName, String fileName) {
        synchronized (LOCK) {
            if (fileName == null || fileName.contains("/") || fileName.contains("\\")
                    || !fileName.endsWith(".log")) {
                return false;
            }
            File file = new File(getSessionsDir(userId, packageName), fileName);
            boolean deleted = file.exists() && file.delete();
            File current = currentSessionFileLocked(userId, packageName);
            if (deleted && current == null) {
                // Deleted the current session: drop the stale pointer so
                // the next launch/crash starts a fresh session.
                deleteQuietly(getCurrentPointerFile(userId, packageName));
            }
            return deleted;
        }
    }

    /** All sessions of one clone (detail-page clear / legacy API). */
    public static void clearLogs(int userId, String packageName) {
        synchronized (LOCK) {
            for (File file : sessionFilesLocked(userId, packageName)) {
                deleteQuietly(file);
            }
            deleteQuietly(getCurrentPointerFile(userId, packageName));
            deleteLegacyLocked(userId, packageName);
        }
    }

    /** Uninstall: remove every log of this clone. */
    public static void deleteLogs(int userId, String packageName) {
        synchronized (LOCK) {
            deleteDirQuietly(getAppLogsDir(userId, packageName));
            deleteLegacyLocked(userId, packageName);
        }
    }

    /** Delete a whole space's logs (space deleted or user cleanup). */
    public static LogStats clearSpaceLogs(int userId) {
        synchronized (LOCK) {
            LogStats before = spaceStatsLocked(userId);
            clearSpaceLogsLocked(userId);
            return before;
        }
    }

    private static void clearSpaceLogsLocked(int userId) {
        // Keep each app's pid registry: a clone that is still running
        // must stay capturable, and its next crash/launch starts a
        // fresh session instead of resurrecting cleared logs.
        File[] appDirs = getSpaceLogsDir(userId).listFiles();
        if (appDirs != null) {
            for (File appDir : appDirs) {
                if (appDir.isDirectory()) {
                    deleteDirQuietly(new File(appDir, "sessions"));
                    deleteQuietly(new File(appDir, "current.session"));
                } else {
                    deleteQuietly(appDir);
                }
            }
        }
        for (File legacy : legacyFilesForSpaceLocked(userId)) {
            deleteQuietly(legacy);
        }
    }

    /** Delete every space's logs. */
    public static LogStats clearAllLogs() {
        synchronized (LOCK) {
            LogStats before = allStatsLocked();
            File root = BEnvironment.getLogsDir();
            File[] children = root.listFiles();
            if (children != null) {
                for (File child : children) {
                    if (child.isDirectory()) {
                        try {
                            clearSpaceLogsLocked(Integer.parseInt(child.getName()));
                        } catch (NumberFormatException ignored) {
                            deleteDirQuietly(child);
                        }
                    } else {
                        deleteQuietly(child);
                    }
                }
            }
            return before;
        }
    }

    public static LogStats spaceStats(int userId) {
        synchronized (LOCK) {
            return spaceStatsLocked(userId);
        }
    }

    public static LogStats allStats() {
        synchronized (LOCK) {
            return allStatsLocked();
        }
    }

    private static LogStats spaceStatsLocked(int userId) {
        // Only session content counts; pid registries / pointers are
        // bookkeeping and survive cleanup.
        long size = 0;
        int sessions = 0;
        int apps = 0;
        File[] appDirs = getSpaceLogsDir(userId).listFiles();
        if (appDirs != null) {
            for (File appDir : appDirs) {
                if (!appDir.isDirectory()) {
                    continue;
                }
                File[] files = new File(appDir, "sessions").listFiles(
                        (dir, name) -> name.endsWith(".log"));
                int count = files == null ? 0 : files.length;
                if (files != null) {
                    for (File file : files) {
                        size += file.length();
                    }
                }
                if (count > 0) {
                    apps++;
                    sessions += count;
                }
            }
        }
        for (File legacy : legacyFilesForSpaceLocked(userId)) {
            size += legacy.length();
        }
        return new LogStats(size, sessions, apps);
    }

    private static LogStats allStatsLocked() {
        long size = 0;
        int sessions = 0;
        int apps = 0;
        File[] spaceDirs = BEnvironment.getLogsDir().listFiles();
        if (spaceDirs != null) {
            for (File spaceDir : spaceDirs) {
                if (!spaceDir.isDirectory()) {
                    size += spaceDir.length();
                    continue;
                }
                try {
                    LogStats stats = spaceStatsLocked(Integer.parseInt(spaceDir.getName()));
                    size += stats.sizeBytes;
                    sessions += stats.sessionCount;
                    apps += stats.appCount;
                } catch (NumberFormatException ignored) {
                    size += dirSize(spaceDir);
                }
            }
        }
        return new LogStats(size, sessions, apps);
    }

    // ---- retention ------------------------------------------------------

    private static void pruneLocked(int userId, String packageName) {
        List<File> files = sessionFilesLocked(userId, packageName);
        if (files.size() <= MAX_SESSIONS && totalSize(files) <= MAX_APP_BYTES) {
            return;
        }
        files.sort(Comparator.comparingLong(CloneLog::parseStartTime));
        File current = currentSessionFileLocked(userId, packageName);
        long total = totalSize(files);
        int remaining = files.size();
        for (File file : files) {
            if (remaining <= MAX_SESSIONS && total <= MAX_APP_BYTES) {
                break;
            }
            if (current != null && file.getName().equals(current.getName())) {
                continue;
            }
            long len = file.length();
            if (file.delete()) {
                total -= len;
                remaining--;
            }
        }
    }

    private static long totalSize(List<File> files) {
        long total = 0;
        for (File file : files) {
            total += file.length();
        }
        return total;
    }

    private static List<File> sessionFilesLocked(int userId, String packageName) {
        File[] files = getSessionsDir(userId, packageName).listFiles(
                (dir, name) -> name.endsWith(".log"));
        List<File> result = new ArrayList<>();
        if (files != null) {
            Collections.addAll(result, files);
        }
        return result;
    }

    private static long parseStartTime(File file) {
        String name = file.getName();
        try {
            String stamp = name.substring(0, Math.min(15, name.length()));
            Date date = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).parse(stamp);
            if (date != null) {
                return date.getTime();
            }
        } catch (Exception ignored) {
        }
        return file.lastModified();
    }

    private static boolean containsCrash(File file) {
        // Sessions are capped, scanning is cheap and always accurate.
        return readFile(file).contains("==== CRASH");
    }

    // ---- legacy flat files (pre-session layout) -------------------------

    private static File legacyCrashFile(int userId, String packageName) {
        return new File(BEnvironment.getLogsDir(), userId + "_" + packageName + "_crash.log");
    }

    private static File legacyRuntimeFile(int userId, String packageName) {
        return new File(BEnvironment.getLogsDir(), userId + "_" + packageName + ".log");
    }

    private static File legacyPidFile(int userId, String packageName) {
        return new File(BEnvironment.getLogsDir(), userId + "_" + packageName + ".pids");
    }

    /** Fold pre-session flat logs into one session, once. */
    private static void migrateLegacyLocked(int userId, String packageName) {
        File crash = legacyCrashFile(userId, packageName);
        File runtime = legacyRuntimeFile(userId, packageName);
        if (!crash.exists() && !runtime.exists()) {
            deleteQuietly(legacyPidFile(userId, packageName));
            return;
        }
        File dir = getSessionsDir(userId, packageName);
        FileUtils.mkdirs(dir);
        String base = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
                .format(new Date(Math.max(crash.lastModified(), runtime.lastModified())));
        File file = new File(dir, base + ".log");
        int suffix = 1;
        while (file.exists()) {
            file = new File(dir, base + "-" + (suffix++) + ".log");
        }
        StringBuilder sb = new StringBuilder();
        sb.append("# CloneSpace log session (migrated)\n");
        sb.append("# space: ").append(userId + 1).append('\n');
        sb.append("# package: ").append(packageName).append("\n\n");
        sb.append(readFile(crash));
        sb.append(readFile(runtime));
        writeText(file, sb.toString(), false);
        deleteLegacyLocked(userId, packageName);
    }

    private static void deleteLegacyLocked(int userId, String packageName) {
        deleteQuietly(legacyCrashFile(userId, packageName));
        deleteQuietly(legacyRuntimeFile(userId, packageName));
        deleteQuietly(legacyPidFile(userId, packageName));
    }

    private static List<File> legacyFilesForSpaceLocked(int userId) {
        List<File> result = new ArrayList<>();
        File[] files = BEnvironment.getLogsDir().listFiles();
        if (files != null) {
            String prefix = userId + "_";
            for (File file : files) {
                if (file.isFile() && file.getName().startsWith(prefix)) {
                    result.add(file);
                }
            }
        }
        return result;
    }

    // ---- io helpers -----------------------------------------------------

    public static String readFile(File file) {
        if (file == null || !file.exists()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(file), StandardCharsets.UTF_8))) {
            char[] buf = new char[8192];
            int n;
            while ((n = reader.read(buf)) > 0) {
                sb.append(buf, 0, n);
            }
        } catch (IOException e) {
            Slog.w(TAG, "readFile failed: " + file, e);
        }
        return sb.toString();
    }

    private static Map<Integer, String> readPidEntries(int userId, String packageName) {
        Map<Integer, String> entries = new LinkedHashMap<>();
        // Fall back to the legacy pid file location for running clones
        // started before the session layout existed.
        File pidFile = getPidFile(userId, packageName);
        if (!pidFile.exists()) {
            pidFile = legacyPidFile(userId, packageName);
        }
        String content = readFile(pidFile);
        for (String line : content.split("\n")) {
            String[] parts = line.trim().split("\\s+", 2);
            if (parts.length == 0 || parts[0].isEmpty()) {
                continue;
            }
            try {
                entries.put(Integer.parseInt(parts[0]), parts.length > 1 ? parts[1] : packageName);
            } catch (NumberFormatException ignored) {
            }
        }
        return entries;
    }

    private static void writePidEntries(int userId, String packageName, Map<Integer, String> entries) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Integer, String> e : entries.entrySet()) {
            sb.append(e.getKey()).append(' ').append(e.getValue()).append('\n');
        }
        writeText(getPidFile(userId, packageName), sb.toString(), false);
    }

    private static void appendTextLocked(File file, String text) {
        if (file.length() > MAX_SESSION_BYTES) {
            // Keep the header + newest half so a chatty clone cannot
            // grow one session without bound.
            String content = readFile(file);
            int headerEnd = content.indexOf("\n\n");
            String header = headerEnd >= 0 ? content.substring(0, headerEnd + 2) : "";
            int keepFrom = Math.max(header.length(), content.length() / 2);
            int newline = content.indexOf('\n', keepFrom);
            if (newline >= 0) {
                keepFrom = newline + 1;
            }
            writeText(file, header + content.substring(keepFrom), false);
        }
        writeText(file, text, true);
    }

    private static void writeText(File file, String text, boolean append) {
        FileUtils.mkdirs(file.getParentFile());
        try (FileOutputStream out = new FileOutputStream(file, append)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.flush();
            if (append) {
                // Breadcrumb/crash appends must survive an immediate
                // silent process death.
                try {
                    out.getFD().sync();
                } catch (IOException ignored) {
                }
            }
        } catch (IOException e) {
            Slog.w(TAG, "writeText failed: " + file, e);
        }
    }

    private static long dirSize(File dir) {
        if (dir == null || !dir.exists()) {
            return 0;
        }
        if (dir.isFile()) {
            return dir.length();
        }
        long total = 0;
        File[] children = dir.listFiles();
        if (children != null) {
            for (File child : children) {
                total += dirSize(child);
            }
        }
        return total;
    }

    private static void deleteDirQuietly(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteDirQuietly(child);
                }
            }
        }
        deleteQuietly(file);
    }

    private static void deleteQuietly(File file) {
        if (file != null && file.exists() && !file.delete()) {
            Slog.w(TAG, "Failed to delete " + file);
        }
    }

    private static String timestamp() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date());
    }
}
