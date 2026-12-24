package com.aiyakuaile.clonespace.shell;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.widget.TextView;
import android.widget.Toast;

import com.aiyakuaile.clonespace.engine.CloneSpaceCore;
import com.aiyakuaile.clonespace.engine.core.GmsCore;
import com.aiyakuaile.clonespace.engine.entity.pm.InstallResult;
import com.aiyakuaile.clonespace.engine.utils.compat.CloneDisplayName;

/**
 * Launcher entry of a generated shell clone. Ensures the original app is
 * virtual-installed inside this shell (first launch, or after the
 * original was updated on the device), then launches it through the
 * engine and finishes; the clone's own task card is this shell's.
 */
public class ShellActivity extends Activity {

    private static final String TAG = "ShellActivity";
    /** Single virtual user inside a shell; space isolation is the shell. */
    private static final int VIRTUAL_USER_ID = 0;
    /** Splash only if launch is still pending after this long. */
    private static final long SPLASH_DELAY_MS = 700L;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Runnable splashRunnable;
    /** Clone task has reached the front; splash no longer needed. */
    private volatile boolean cloneTaskFront;
    /** User backed out: stop waiting, never bring the clone forward. */
    private volatile boolean userCancelled;
    /** Real install work in flight: only then may a splash show. */
    private volatile boolean installing;
    private boolean splashShown;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // No content view up front: this activity is a translucent
        // trampoline (ShellTheme), so host/desktop -> shell -> clone
        // reads as one direct switch. An opaque splash page here was
        // the visible "cut" between the two task switches. Only a
        // slow first-launch virtual install earns a splash.
        ShellConfig config = ShellConfig.load(this);
        String title = config.label != null && !config.label.isEmpty()
                ? config.label : "CloneSpace";
        splashRunnable = new Runnable() {
            @Override
            public void run() {
                // No splash for a normal open: the translucent
                // trampoline must read as a direct host -> clone
                // switch. The old transparent title text floated
                // over the still-visible host page for seconds
                // (the "Muse1" ghost in the 2026-12-23 screenshot)
                // while launch waited behind it. Only genuine
                // install work (first launch / update / GMS core)
                // earns a splash, and then an opaque one, so it
                // reads as its own page instead of a ghost overlay.
                if (cloneTaskFront || userCancelled || isFinishing()
                        || splashShown) {
                    return;
                }
                if (!installing) {
                    mainHandler.postDelayed(this, 300L);
                    return;
                }
                splashShown = true;
                TextView splash = new TextView(ShellActivity.this);
                splash.setText(title);
                splash.setTextSize(20f);
                splash.setGravity(Gravity.CENTER);
                splash.setTextColor(0xFF333333);
                splash.setBackgroundColor(0xFFFBF3E8);
                setContentView(splash);
            }
        };
        mainHandler.postDelayed(splashRunnable, SPLASH_DELAY_MS);

        // Clone-name seeding happens on the launch thread (it does a
        // synchronous SharedPreferences commit; on the main thread it
        // taxed every shell open before the switch could start).
        if (!config.hasTarget()) {
            toast("分身配置缺失，请在分身空间中重新生成");
            finish();
            return;
        }
        // Already running: jump straight to its task, like tapping
        // its recents card. The full path below (install check, GMS
        // check, launchApk, new log session) read as "reopening"
        // the clone every time, even though the engine eventually
        // resumed the same task.
        if (resumeRunningCloneTask(config.origPackage)) {
            finish();
            return;
        }
        new Thread(() -> launchClone(config), "shell-launch").start();
    }

    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        // singleTask: a second tap while this trampoline is still
        // waiting lands here instead of stacking a second launch.
        ShellConfig config = ShellConfig.load(this);
        if (config.hasTarget() && resumeRunningCloneTask(config.origPackage)) {
            finish();
        }
    }

    /**
     * Bring the clone's existing task to front if it is still alive.
     * Task identity is the shadow intent type
     * ("<orig>/<activity>#0@<process>"); liveness comes from the
     * guest pid registry, so a retained-but-dead card is not resumed
     * (the full launch path removes it and starts fresh). An
     * original-app update that landed while the clone runs applies
     * on its next cold start, same as resuming from recents.
     */
    private boolean resumeRunningCloneTask(String orig) {
        try {
            if (com.aiyakuaile.clonespace.engine.core.log.CloneLog
                    .getLivePids(VIRTUAL_USER_ID, orig).isEmpty()) {
                return false;
            }
            ActivityManager am = (ActivityManager)
                    getSystemService(ACTIVITY_SERVICE);
            if (am == null) return false;
            for (ActivityManager.AppTask task : am.getAppTasks()) {
                ActivityManager.RecentTaskInfo info = task.getTaskInfo();
                if (info == null || info.id == getTaskId()
                        || info.topActivity == null
                        || info.numActivities <= 0
                        || info.baseIntent == null) {
                    continue;
                }
                String type = info.baseIntent.getType();
                if (type != null && type.startsWith(orig + "/")
                        && type.contains("#" + VIRTUAL_USER_ID + "@")) {
                    task.moveToFront();
                    return true;
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "resume running clone failed", e);
        }
        return false;
    }

    private void launchClone(ShellConfig config) {
        String orig = config.origPackage;
        try {
            if (config.label != null && !config.label.isEmpty()) {
                CloneDisplayName.set(this, VIRTUAL_USER_ID, orig, config.label);
            }
            CloneSpaceCore core = CloneSpaceCore.get();
            if (needsInstall(core, orig)) {
                installing = true;
                InstallResult result = core.installPackageAsUser(orig, VIRTUAL_USER_ID);
                installing = false;
                if (result == null || !result.success) {
                    String msg = result != null && result.msg != null
                            ? result.msg : "unknown";
                    Log.e(TAG, "virtual install failed for " + orig + ": " + msg);
                    if (!userCancelled) {
                        runOnUiThread(() -> {
                            toast("分身初始化失败：" + msg);
                            finish();
                        });
                    }
                    return;
                }
            }
            if (userCancelled) {
                // Backed out during virtual install: do not launch.
                return;
            }
            if (!ensureGmsIfNeeded(core, orig)) {
                return;
            }
            if (userCancelled) {
                return;
            }
            boolean launched = core.launchApk(orig, VIRTUAL_USER_ID);
            if (!launched) {
                if (!userCancelled) {
                    runOnUiThread(() -> {
                        toast("分身启动失败，请确认原应用已安装");
                        finish();
                    });
                }
                return;
            }
            // launchApk only kicks off the bridge -> stub task switch;
            // the clone task is not front yet. Finishing now drops the
            // user back to the host/desktop for a beat, then the clone
            // task cuts in: the double switch. Stay (invisible) until
            // the clone task exists in front, then finish behind it.
            waitCloneTaskThenFinish(orig);
        } catch (Exception e) {
            installing = false;
            Log.e(TAG, "launch clone failed for " + orig, e);
            if (!userCancelled) {
                runOnUiThread(() -> {
                    toast("分身启动失败：" + e.getMessage());
                    finish();
                });
            }
        }
    }

    /**
     * A shell's virtual space starts empty: unlike a host space it
     * has no settings GMS switch, so nothing ever installed Google
     * Play services into it. A Google app (YouTube) launched there
     * finds no GMS and reports "device not compatible with Google
     * Play services" even though the device itself has it. When the
     * target needs GMS, virtual-install the GMS core into this shell
     * before launching. Checked on every launch, so shells created
     * before this fix heal themselves once updated. Domestic apps
     * without a GMS marker skip this entirely. Failures only warn:
     * some GMS-marked apps degrade gracefully without it, so the
     * launch still proceeds.
     */
    private boolean ensureGmsIfNeeded(CloneSpaceCore core, String orig) {
        boolean googleApp = orig != null && orig.startsWith("com.google.");
        try {
            if (!GmsCore.targetNeedsGms(orig)) {
                return true;
            }
            boolean corePresent = core.isInstallGms(VIRTUAL_USER_ID)
                    && core.isInstalled(GmsCore.GSF_PKG, VIRTUAL_USER_ID)
                    && core.isInstalled(GmsCore.VENDING_PKG, VIRTUAL_USER_ID);
            // Version drift: host GMS upgrades never reached the shell
            // (existence-only check), and a shell has no settings UI
            // to heal itself. Reinstall stale core packages.
            boolean stale = corePresent && gmsCoreStale(core);
            boolean freshGmsInstall = false;
            if (!corePresent || stale) {
                if (!core.isSupportGms()) {
                    Log.w(TAG, orig + " needs GMS but host GMS missing/disabled");
                    if (googleApp) {
                        if (!userCancelled) {
                            runOnUiThread(() -> {
                                toast("此应用需要 Google Play 服务，但设备未启用，"
                                        + "请在系统设置中启用后重试");
                                finish();
                            });
                        }
                        return false;
                    }
                    return true;
                }
                Log.i(TAG, "installing GMS core into shell for " + orig
                        + (stale ? " (stale core)" : ""));
                installing = true;
                InstallResult result = core.installGms(VIRTUAL_USER_ID);
                installing = false;
                freshGmsInstall = result != null && result.success;
                if (result == null || !result.success) {
                    String msg = result != null && result.msg != null
                            ? result.msg : "unknown";
                    Log.e(TAG, "GMS virtual install failed: " + msg);
                    if (googleApp) {
                        if (!userCancelled) {
                            runOnUiThread(() -> {
                                toast("Google Play 服务初始化失败：" + msg);
                                finish();
                            });
                        }
                        return false;
                    }
                    return true;
                }
            }
            // Blocking prewarm is only for Google apps facing a
            // freshly installed / not-yet-staged GMS (the YouTube
            // chimera race). A third-party app that merely carries
            // the gms.version meta-data (Muse, most Firebase apps)
            // must switch straight over: the old code waited for
            // the GMS main process to stay alive 3s on EVERY cold
            // shell open (pid dead = full wait, modules staged or
            // not), so the user stared at the host page with the
            // splash title ghosting over it. Warm GMS in the
            // background for those instead.
            prewarmGms(googleApp && freshGmsInstall, googleApp);
            return true;
        } catch (Exception e) {
            installing = false;
            Log.e(TAG, "ensure GMS failed for " + orig, e);
            return !googleApp;
        }
    }

    private boolean gmsCoreStale(CloneSpaceCore core) {
        for (String pkg : new String[]{GmsCore.GMS_PKG, GmsCore.GSF_PKG,
                GmsCore.VENDING_PKG}) {
            try {
                long host = getPackageManager().getPackageInfo(pkg, 0)
                        .getLongVersionCode();
                PackageInfo guest = CloneSpaceCore.getBPackageManager()
                        .getPackageInfo(pkg, 0, VIRTUAL_USER_ID);
                if (guest == null || host > guest.getLongVersionCode()) {
                    return true;
                }
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    /**
     * Prewarm GMS before the target launches. installGApps only
     * registers packages; chimera module staging (extract/download
     * into app_chimera/m) otherwise starts lazily on the target's
     * first bind and races its availability check -- YouTube saw a
     * half-staged GMS and self-finished. Start the chimera API
     * service inside the virtual space, wait (bounded) for module
     * APKs to appear and for the GMS main process to survive
     * chimera's post-staging self-restart. Warm, already-staged
     * shells skip the wait. Best effort: timeout still launches,
     * with a breadcrumb naming the staging state.
     */
    private void prewarmGms(boolean freshInstall, boolean googleApp) {
        try {
            java.io.File modules = new java.io.File(
                    com.aiyakuaile.clonespace.engine.core.env.BEnvironment
                            .getDeDataDir(GmsCore.GMS_PKG, VIRTUAL_USER_ID),
                    "app_chimera/m");
            boolean staged = countApks(modules) > 0;
            if (staged && !freshInstall) {
                // Modules already staged and GMS was not just
                // (re)installed: chimera's self-restart only follows
                // a newly staged module set, so there is nothing to
                // absorb. Kick the API service awake in the
                // background and launch immediately -- previously a
                // dead GMS pid here meant a >=3s blocking wait on
                // every cold open.
                new Thread(this::startGmsApiService, "gms-prewarm").start();
                return;
            }
            if (!googleApp) {
                // Third-party GMS consumer: never block its launch
                // on staging; it binds GMS asynchronously anyway.
                new Thread(this::startGmsApiService, "gms-prewarm").start();
                return;
            }
            int pidBefore = CloneSpaceCore.getGuestProcessPid(
                    GmsCore.GMS_PKG, GmsCore.GMS_PKG, VIRTUAL_USER_ID);
            if (staged && pidBefore > 0) {
                return;
            }
            startGmsApiService();
            long deadline = System.currentTimeMillis() + 30_000L;
            // Wait for staging, then for the GMS main process to stay
            // alive continuously. Chimera kills its own main process
            // (SIGKILL, no crash) when a freshly staged module set
            // activates; in the 2026-12-22 log that restart landed
            // ~1.8s after YouTube bound in, the API connection died
            // under it and YouTube self-finished. Absorb the restart
            // here, before the target launches.
            int stablePid = -1;
            long stableSince = 0L;
            int restarts = 0;
            while (!userCancelled && System.currentTimeMillis() < deadline) {
                int pid = CloneSpaceCore.getGuestProcessPid(
                        GmsCore.GMS_PKG, GmsCore.GMS_PKG, VIRTUAL_USER_ID);
                if (pid <= 0) {
                    if (stablePid > 0) {
                        restarts++;
                        stablePid = -1;
                        startGmsApiService();
                    }
                } else if (pid != stablePid) {
                    if (stablePid > 0) restarts++;
                    stablePid = pid;
                    stableSince = System.currentTimeMillis();
                } else if (countApks(modules) > 0
                        && System.currentTimeMillis() - stableSince >= 3_000L) {
                    break;
                }
                Thread.sleep(400L);
            }
            com.aiyakuaile.clonespace.engine.core.log.CloneLog.breadcrumb(
                    "gms prewarm staging modules=" + countApks(modules)
                            + " pid=" + stablePid + " restarts=" + restarts
                            + " dir=" + modules.getAbsolutePath());
        } catch (Exception e) {
            Log.w(TAG, "GMS prewarm failed", e);
        }
    }

    private void startGmsApiService() {
        try {
            android.content.Intent svc = new android.content.Intent();
            svc.setComponent(new android.content.ComponentName(GmsCore.GMS_PKG,
                    "com.google.android.gms.chimera.PersistentApiService"));
            CloneSpaceCore.getBActivityManager()
                    .startService(svc, null, false, VIRTUAL_USER_ID);
        } catch (Exception e) {
            Log.w(TAG, "GMS api service start failed", e);
        }
    }

    private int countApks(java.io.File dir) {
        java.io.File[] files = dir.listFiles();
        if (files == null) return 0;
        int count = 0;
        for (java.io.File f : files) {
            if (f.isDirectory()) count += countApks(f);
            else if (f.getName().endsWith(".apk")) count++;
        }
        return count;
    }

    /**
     * Install on first launch; reinstall when the original app on the
     * device is newer than the copy virtual-installed in this shell
     * (engine reinstall keeps clone data).
     */
    private boolean needsInstall(CloneSpaceCore core, String orig) {
        if (!core.isInstalled(orig, VIRTUAL_USER_ID)) {
            return true;
        }
        try {
            PackageInfo deviceInfo = getPackageManager().getPackageInfo(orig, 0);
            PackageInfo guestInfo = CloneSpaceCore.getBPackageManager()
                    .getPackageInfo(orig, 0, VIRTUAL_USER_ID);
            return guestInfo == null
                    || deviceInfo.getLongVersionCode() > guestInfo.getLongVersionCode();
        } catch (PackageManager.NameNotFoundException e) {
            // Original uninstalled: keep launching the existing copy.
            return false;
        } catch (Exception e) {
            Log.w(TAG, "version check failed, launching existing copy", e);
            return false;
        }
    }

    /**
     * Poll own app tasks until the clone stub task (base intent type
     * carries the original package, top is a stub activity) exists
     * apart from this shell task, then finish behind it with no
     * transition. Timeout finishes anyway so the shell never lingers.
     */
    private void waitCloneTaskThenFinish(String orig) {
        int shellTaskId = getTaskId();
        long deadline = System.currentTimeMillis() + 5000L;
        while (!userCancelled && System.currentTimeMillis() < deadline) {
            try {
                ActivityManager am = (ActivityManager)
                        getSystemService(ACTIVITY_SERVICE);
                if (am != null) {
                    for (ActivityManager.AppTask task : am.getAppTasks()) {
                        ActivityManager.RecentTaskInfo info = task.getTaskInfo();
                        if (info == null || info.id == shellTaskId
                                || info.topActivity == null
                                || info.numActivities <= 0) {
                            continue;
                        }
                        String type = info.baseIntent != null
                                ? info.baseIntent.getType() : null;
                        if (type != null && type.startsWith(orig + "/")) {
                            cloneTaskFront = true;
                            if (!userCancelled) {
                                runOnUiThread(this::finish);
                            }
                            return;
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            try {
                Thread.sleep(40L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        // Timeout (or cancellation): finish anyway so the shell never
        // lingers. After a user cancel the activity is already
        // finishing; do not touch the clone task either way.
        cloneTaskFront = true;
        if (!userCancelled) {
            runOnUiThread(this::finish);
        }
    }

    @Override
    public void onBackPressed() {
        // Abandon the wait. If launchApk has not run yet it is skipped
        // (see launchClone); if the bridge switch is already in
        // flight it cannot be recalled, but nothing here will wait
        // for it or bring it forward after this finish.
        userCancelled = true;
        finish();
    }

    @Override
    protected void onDestroy() {
        if (isFinishing()) {
            userCancelled = true;
        }
        if (splashRunnable != null) {
            mainHandler.removeCallbacks(splashRunnable);
        }
        super.onDestroy();
    }

    @Override
    public void finish() {
        if (splashRunnable != null) {
            mainHandler.removeCallbacks(splashRunnable);
        }
        super.finish();
        overridePendingTransition(0, 0);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
