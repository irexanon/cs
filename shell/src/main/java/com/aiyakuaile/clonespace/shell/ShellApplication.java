package com.aiyakuaile.clonespace.shell;

import android.app.Application;
import android.content.Context;
import android.util.Log;

import com.aiyakuaile.clonespace.engine.CloneSpaceCore;
import com.aiyakuaile.clonespace.engine.app.configuration.ClientConfiguration;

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
        try {
            CloneSpaceCore.get().doAttachBaseContext(base, new ClientConfiguration() {
                @Override
                public String getHostPackageName() {
                    return base.getPackageName();
                }

                @Override
                public boolean isHideRoot() {
                    return false;
                }

                @Override
                public boolean isEnableDaemonService() {
                    return false;
                }

                @Override
                public boolean isDisableFlagSecure() {
                    return false;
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
