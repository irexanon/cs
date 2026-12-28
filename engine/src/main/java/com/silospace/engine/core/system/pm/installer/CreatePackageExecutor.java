package com.silospace.engine.core.system.pm.installer;

import com.silospace.engine.core.env.BEnvironment;
import com.silospace.engine.core.system.pm.BPackageSettings;
import com.silospace.engine.entity.pm.InstallOption;
import com.silospace.engine.utils.FileUtils;


public class CreatePackageExecutor implements Executor {

    @Override
    public int exec(BPackageSettings ps, InstallOption option, int userId) {
        FileUtils.deleteDir(BEnvironment.getAppDir(ps.pkg.packageName));

        
        FileUtils.mkdirs(BEnvironment.getAppDir(ps.pkg.packageName));
        FileUtils.mkdirs(BEnvironment.getAppLibDir(ps.pkg.packageName));
        return 0;
    }
}
