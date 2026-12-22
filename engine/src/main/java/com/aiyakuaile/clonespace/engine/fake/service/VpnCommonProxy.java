package com.aiyakuaile.clonespace.engine.fake.service;

import java.lang.reflect.Method;
import java.util.List;

import black.com.android.internal.net.BRVpnConfig;
import black.com.android.internal.net.VpnConfigContext;
import com.aiyakuaile.clonespace.engine.CloneSpaceCore;
import com.aiyakuaile.clonespace.engine.app.BActivityThread;
import com.aiyakuaile.clonespace.engine.core.policy.AppPolicyManager;
import com.aiyakuaile.clonespace.engine.fake.hook.MethodHook;
import com.aiyakuaile.clonespace.engine.fake.hook.ProxyMethod;
import com.aiyakuaile.clonespace.engine.proxy.ProxyVpnService;
import com.aiyakuaile.clonespace.engine.utils.MethodParameterUtils;


public class VpnCommonProxy {
    @ProxyMethod("setVpnPackageAuthorization")
    public static class setVpnPackageAuthorization extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceFirstAppPkg(args);
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("prepareVpn")
    public static class PrepareVpn extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceFirstAppPkg(args);
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("establishVpn")
    public static class establishVpn extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            VpnConfigContext vpnConfigContext = BRVpnConfig.get(args[0]);
            vpnConfigContext._set_user(ProxyVpnService.class.getName());

            handlePackage(vpnConfigContext.allowedApplications());
            handlePackage(vpnConfigContext.disallowedApplications());
            return method.invoke(who, args);
        }

        private void handlePackage(List<String> applications) {
            if (applications == null)
                return;
            if (applications.contains(BActivityThread.getAppPackageName())) {
                applications.add(CloneSpaceCore.getHostPkg());
            }
        }
    }

    @ProxyMethod("getVpnConfig")
    public static class GetVpnConfig extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (AppPolicyManager.isHideVpnEnabled(CloneSpaceCore.getUserId(), CloneSpaceCore.getAppPackageName())) {
                return null;
            }
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("isAlwaysOnVpnPackageSupported")
    public static class IsAlwaysOnVpnPackageSupported extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (AppPolicyManager.isHideVpnEnabled(CloneSpaceCore.getUserId(), CloneSpaceCore.getAppPackageName())) {
                return false;
            }
            return method.invoke(who, args);
        }
    }

}
