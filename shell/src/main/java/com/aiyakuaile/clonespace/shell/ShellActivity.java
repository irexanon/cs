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
    private volatile boolean launchDone;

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
        splashRunnable = () -> {
            if (launchDone || isFinishing()) {
                return;
            }
            TextView splash = new TextView(this);
            splash.setText(title);
            splash.setTextSize(20f);
            splash.setGravity(Gravity.CENTER);
            splash.setBackgroundColor(Color.WHITE);
            setContentView(splash);
        };
        mainHandler.postDelayed(splashRunnable, SPLASH_DELAY_MS);

        if (config.hasTarget() && config.label != null && !config.label.isEmpty()) {
            // Seed the clone name into this shell's own store so the
            // recents task card (guest process, virtual user 0) shows
            // the same name as the desktop icon and home card.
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
                    runOnUiThread(() -> {
                        toast("分身初始化失败：" + msg);
                        finish();
                    });
                    return;
                }
            }
            boolean launched = core.launchApk(orig, VIRTUAL_USER_ID);
            launchDone = true;
            if (!launched) {
                runOnUiThread(() -> {
                    toast("分身启动失败，请确认原应用已安装");
                    finish();
                });
                return;
            }
            // launchApk only kicks off the bridge -> stub task switch;
            // the clone task is not front yet. Finishing now drops the
            // user back to the host/desktop for a beat, then the clone
            // task cuts in: the double switch. Stay (invisible) until
            // the clone task exists in front, then finish behind it.
            waitCloneTaskThenFinish(orig);
        } catch (Exception e) {
            Log.e(TAG, "launch clone failed for " + orig, e);
            runOnUiThread(() -> {
                toast("分身启动失败：" + e.getMessage());
                finish();
            });
        }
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
        while (System.currentTimeMillis() < deadline) {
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
                            Thread.sleep(150L);
                            runOnUiThread(this::finish);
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
        runOnUiThread(this::finish);
    }

    @Override
    public void finish() {
        launchDone = true;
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
