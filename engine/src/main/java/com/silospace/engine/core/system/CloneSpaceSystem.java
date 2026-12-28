package com.silospace.engine.core.system;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.util.Log;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.core.env.AppSystemEnv;
import com.silospace.engine.core.env.BEnvironment;
import com.silospace.engine.core.system.accounts.BAccountManagerService;
import com.silospace.engine.core.system.am.BActivityManagerService;
import com.silospace.engine.core.system.am.BJobManagerService;
import com.silospace.engine.core.system.location.BLocationManagerService;
import com.silospace.engine.core.system.notification.BNotificationManagerService;
import com.silospace.engine.core.system.os.BStorageManagerService;
import com.silospace.engine.core.system.pm.BPackageInstallerService;
import com.silospace.engine.core.system.pm.BPackageManagerService;

import com.silospace.engine.core.system.user.BUserHandle;
import com.silospace.engine.core.system.user.BUserManagerService;
import com.silospace.engine.entity.pm.InstallOption;
import com.silospace.engine.utils.FileUtils;

import com.silospace.engine.core.system.JarManager;


public class CloneSpaceSystem {
    private static CloneSpaceSystem sCloneSpaceSystem;
    private final List<ISystemService> mServices = new ArrayList<>();
    private final static AtomicBoolean isStartup = new AtomicBoolean(false);

    public static CloneSpaceSystem getSystem() {
        if (sCloneSpaceSystem == null) {
            synchronized (CloneSpaceSystem.class) {
                if (sCloneSpaceSystem == null) {
                    sCloneSpaceSystem = new CloneSpaceSystem();
                }
            }
        }
        return sCloneSpaceSystem;
    }

    public void startup() {
        if (isStartup.getAndSet(true))
            return;
        BEnvironment.load();

        mServices.add(BPackageManagerService.get());
        mServices.add(BUserManagerService.get());
        mServices.add(BActivityManagerService.get());
        mServices.add(BJobManagerService.get());
        mServices.add(BStorageManagerService.get());
        mServices.add(BPackageInstallerService.get());

        mServices.add(BProcessManagerService.get());
        mServices.add(BAccountManagerService.get());
        mServices.add(BLocationManagerService.get());
        mServices.add(BNotificationManagerService.get());

        for (ISystemService service : mServices) {
            service.systemReady();
        }

        List<String> preInstallPackages = AppSystemEnv.getPreInstallPackages();
        for (String preInstallPackage : preInstallPackages) {
            try {
                if (!BPackageManagerService.get().isInstalled(preInstallPackage, BUserHandle.USER_ALL)) {
                    PackageInfo packageInfo = CloneSpaceCore.getPackageManager().getPackageInfo(preInstallPackage, 0);
                    BPackageManagerService.get().installPackageAsUser(packageInfo.applicationInfo.sourceDir, InstallOption.installBySystem(), BUserHandle.USER_ALL);
                }
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        
        JarManager.getInstance().initializeAsync();
        
        
     
    }
}
