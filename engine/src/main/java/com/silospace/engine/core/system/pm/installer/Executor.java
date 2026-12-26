package com.silospace.engine.core.system.pm.installer;

import com.silospace.engine.core.system.pm.BPackageSettings;
import com.silospace.engine.entity.pm.InstallOption;


public interface Executor {
    public static final String TAG = "InstallExecutor";

    int exec(BPackageSettings ps, InstallOption option, int userId);
}
