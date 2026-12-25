package com.silospace.shell;

import android.app.Application;
import android.content.Context;
import android.util.Log;

import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.app.configuration.ClientConfiguration;

import java.io.File;

/**
 * Shell bootstrap: same engine attach sequence as the host app, minus
 * host UI concerns (app lock, remarks, update check). The engine takes
 * the host package from the context, so every generated shell runs its
 * own engine instance under its own uid; the single virtual user inside
 * is always 0 because space isolation is the shell package itself.
 */
public class ShellApplication extends Application {

    private static final String TAG = "ShellApplication";

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        try {
            CloneSpaceCore.get().onBeforeMainApplicationAttach(this, base);
        } catch (Exception e) {
            Log.e(TAG, "onBeforeMainApplicationAttach failed", e);
        }
        final ShellConfig shellConfig = ShellConfig.load(base);
        try {
            CloneSpaceCore.get().doAttachBaseContext(base, new ClientConfiguration() {
                @Override
                public String getHostPackageName() {
                    return base.getPackageName();
                }

                @Override
                public boolean isHideRoot() {
                    return shellConfig.hideRoot;
                }

                @Override
                public boolean isEnableDaemonService() {
                    return shellConfig.daemonEnable;
                }

                @Override
                public boolean isDisableFlagSecure() {
                    return shellConfig.disableFlagSecure;
                }

                @Override
                public boolean requestInstallPackage(File file, int userId) {
                    return false;
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "doAttachBaseContext failed", e);
        }
        try {
            CloneSpaceCore.get().onAfterMainApplicationAttach(this, base);
        } catch (Exception e) {
            Log.e(TAG, "onAfterMainApplicationAttach failed", e);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        try {
            CloneSpaceCore.get().doCreate();
        } catch (Exception e) {
            Log.e(TAG, "doCreate failed", e);
        }
    }
}
