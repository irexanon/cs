package com.silospace.engine.core.system.pm.installer;

import com.silospace.engine.core.env.BEnvironment;
import com.silospace.engine.core.system.pm.BPackageSettings;
import com.silospace.engine.entity.pm.InstallOption;
import com.silospace.engine.utils.FileUtils;


public class RemoveAppExecutor implements Executor {
    @Override
    public int exec(BPackageSettings ps, InstallOption option, int userId) {
        FileUtils.deleteDir(BEnvironment.getAppDir(ps.pkg.packageName));
        return 0;
    }
}
