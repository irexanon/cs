package com.aiyakuaile.clonespace.engine.app.configuration;

import java.io.File;


public abstract class ClientConfiguration {

    public boolean isHideRoot() {
        return false;
    }



    public abstract String getHostPackageName();

    public boolean isEnableDaemonService() {
        return true;
    }

    public boolean isEnableLauncherActivity() {
        // Direct launch: the splash trampoline (white page + icon pop
        // animation, then bridge, then guest) made opening a clone
        // visibly jump through intermediate pages. Shipping clone
        // engines switch straight to the clone task.
        return false;
    }

    
    public boolean isDisableFlagSecure() {
        return false;
    }

    
    public boolean requestInstallPackage(File file, int userId) {
        return false;
    }
}
