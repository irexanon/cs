package com.silospace.engine.core.system.pm.installer;


import java.io.File;
import java.io.IOException;

import com.silospace.engine.core.env.BEnvironment;
import com.silospace.engine.core.system.pm.BPackageSettings;
import com.silospace.engine.entity.pm.InstallOption;
import com.silospace.engine.utils.FileUtils;
import com.silospace.engine.utils.NativeUtils;


public class CopyExecutor implements Executor {

    @Override
    public int exec(BPackageSettings ps, InstallOption option, int userId) {
        try {
            File origBase = new File(ps.pkg.baseCodePath);
            File newBase = BEnvironment.getBaseApkDir(ps.pkg.packageName);
            if (!origBase.getAbsolutePath().equals(newBase.getAbsolutePath())) {
                if (newBase.exists()) {
                    newBase.setWritable(true);
                }
                if (option.isFlag(InstallOption.FLAG_URI_FILE)) {
                    boolean b = FileUtils.renameTo(origBase, newBase);
                    if (!b) {
                        FileUtils.copyFile(origBase, newBase);
                    }
                } else {
                    FileUtils.copyFile(origBase, newBase);
                }
            }
            if (newBase.exists()) {
                newBase.setReadOnly();
            }
            ps.pkg.baseCodePath = newBase.getAbsolutePath();

            if (ps.pkg.splitCodePaths != null && ps.pkg.splitCodePaths.length > 0) {
                String[] virtualSplitPaths = new String[ps.pkg.splitCodePaths.length];
                for (int i = 0; i < ps.pkg.splitCodePaths.length; i++) {
                    String splitName = ps.pkg.splitNames != null && i < ps.pkg.splitNames.length
                            ? ps.pkg.splitNames[i] : "split" + i;
                    File origSplit = new File(ps.pkg.splitCodePaths[i]);
                    File newSplit = BEnvironment.getSplitApkDir(ps.pkg.packageName, splitName);
                    if (!origSplit.getAbsolutePath().equals(newSplit.getAbsolutePath())) {
                        if (newSplit.exists()) {
                            newSplit.setWritable(true);
                        }
                        FileUtils.copyFile(origSplit, newSplit);
                    }
                    if (newSplit.exists()) {
                        newSplit.setReadOnly();
                    }
                    virtualSplitPaths[i] = newSplit.getAbsolutePath();
                }
                ps.pkg.splitCodePaths = virtualSplitPaths;
            }

            File libDir = BEnvironment.getAppLibDir(ps.pkg.packageName);
            NativeUtils.copyNativeLib(newBase, libDir);
            if (ps.pkg.splitCodePaths != null) {
                for (String splitPath : ps.pkg.splitCodePaths) {
                    NativeUtils.copyNativeLib(new File(splitPath), libDir);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
            return -1;
        }
        return 0;
    }
}
