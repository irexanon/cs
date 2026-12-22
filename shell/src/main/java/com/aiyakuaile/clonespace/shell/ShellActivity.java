package com.aiyakuaile.clonespace.shell;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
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
 * Launcher entry of a generated shell clone. Ensures the original app and GMS
 * (when needed) are virtual-installed and prewarmed inside this shell before
 * launching through the engine.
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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ShellConfig config = ShellConfig.load(this);
        String title = config.label != null && !config.label.isEmpty()
                ? config.label : "CloneSpace";
        splashRunnable = () -> {
            if (cloneTaskFront || userCancelled || isFinishing()) {
                return;
            }
            TextView splash = new TextView(this);
            splash.setText(title);
            splash.setTextSize(20f);
            splash.setGravity(Gravity.CENTER);
            splash.setTextColor(0xFF333333);
            splash.setShadowLayer(6f, 0f, 1f, 0x66FFFFFF);
            splash.setBackgroundColor(Color.TRANSPARENT);
            setContentView(splash);
        };
        mainHandler.postDelayed(splashRunnable, SPLASH_DELAY_MS);

        if (config.hasTarget() && config.label != null && !config.label.isEmpty()) {
            CloneDisplayName.set(this, VIRTUAL_USER_ID, config.origPackage, config.label);
        }
        if (!config.hasTarget()) {
            toast("分身配置缺失，请在分身空间中重新生成");
            finish();
            return;
        }
        new Thread(() -> launchClone(config), "shell-launch").start();
    }

    private void launchClone(ShellConfig config) {
        String orig = config.origPackage;
        try {
            CloneSpaceCore core = CloneSpaceCore.get();
            if (needsInstall(core, orig)) {
                InstallResult result = core.installPackageAsUser(orig, VIRTUAL_USER_ID);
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
            waitCloneTaskThenFinish(orig);
        } catch (Exception e) {
            Log.e(TAG, "launch clone failed for " + orig, e);
            if (!userCancelled) {
                runOnUiThread(() -> {
                    toast("分身启动失败：" + e.getMessage());
                    finish();
                });
            }
        }
    }

    private boolean ensureGmsIfNeeded(CloneSpaceCore core, String orig) {
        boolean googleApp = orig != null && orig.startsWith("com.google.");
        try {
            if (!GmsCore.targetNeedsGms(orig)) {
                return true;
            }
            boolean corePresent = core.isInstallGms(VIRTUAL_USER_ID)
                    && core.isInstalled(GmsCore.GSF_PKG, VIRTUAL_USER_ID)
                    && core.isInstalled(GmsCore.VENDING_PKG, VIRTUAL_USER_ID);
            boolean stale = corePresent && gmsCoreStale(core);
            if (!corePresent || stale) {
                if (!core.isSupportGms()) {
                    Log.w(TAG, orig + " needs GMS but host GMS missing/disabled");
                    if (googleApp) {
                        if (!userCancelled) {
                            runOnUiThread(() -> {
                                toast("此应用需要 Google Play 服务，但设备未启用，请在系统设置中启用后重试");
                                finish();
                            });
                        }
                        return false;
                    }
                    return true;
                }
                Log.i(TAG, "installing GMS core into shell for " + orig
                        + (stale ? " (stale core)" : ""));
                InstallResult result = core.installGms(VIRTUAL_USER_ID);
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
            prewarmGms();
            return true;
        } catch (Exception e) {
            Log.e(TAG, "ensure GMS failed for " + orig, e);
            return !googleApp;
        }
    }

    private boolean gmsCoreStale(CloneSpaceCore core) {
        for (String pkg : new String[]{GmsCore.GMS_PKG, GmsCore.GSF_PKG, GmsCore.VENDING_PKG}) {
            try {
                long host = getPackageManager().getPackageInfo(pkg, 0).getLongVersionCode();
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

    private void prewarmGms() {
        try {
            java.io.File modules = new java.io.File(
                    com.aiyakuaile.clonespace.engine.core.env.BEnvironment
                            .getDeDataDir(GmsCore.GMS_PKG, VIRTUAL_USER_ID),
                    "app_chimera/m");
            boolean staged = countApks(modules) > 0;
            int pidBefore = CloneSpaceCore.getGuestProcessPid(
                    GmsCore.GMS_PKG, GmsCore.GMS_PKG, VIRTUAL_USER_ID);
            if (staged && pidBefore > 0) {
                return;
            }
            startGmsApiService();
            long deadline = System.currentTimeMillis() + 30_000L;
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
            return false;
        } catch (Exception e) {
            Log.w(TAG, "version check failed, launching existing copy", e);
            return false;
        }
    }

    private void waitCloneTaskThenFinish(String orig) {
        int shellTaskId = getTaskId();
        long deadline = System.currentTimeMillis() + 5000L;
        while (!userCancelled && System.currentTimeMillis() < deadline) {
            try {
                ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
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
                            Thread.sleep(150L);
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
                Thread.sleep(80L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        cloneTaskFront = true;
        if (!userCancelled) {
            runOnUiThread(this::finish);
        }
    }

    @Override
    public void onBackPressed() {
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
