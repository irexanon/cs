package com.aiyakuaile.clonespace.engine.fake.service;

import android.content.Context;

import java.lang.reflect.Method;

import black.android.content.pm.BRILauncherAppsStub;
import black.android.os.BRServiceManager;
import com.aiyakuaile.clonespace.engine.fake.hook.BinderInvocationStub;
import com.aiyakuaile.clonespace.engine.utils.MethodParameterUtils;


public class ILauncherAppsProxy extends BinderInvocationStub {

    public ILauncherAppsProxy() {
        super(BRServiceManager.get().getService(Context.LAUNCHER_APPS_SERVICE));
    }

    @Override
    protected Object getWho() {
        return BRILauncherAppsStub.get().asInterface(BRServiceManager.get().getService(Context.LAUNCHER_APPS_SERVICE));
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(Context.LAUNCHER_APPS_SERVICE);
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @Override
    protected void onBindMethod() {
        super.onBindMethod();
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        MethodParameterUtils.replaceFirstAppPkg(args);
        
        return guardReturn(method, super.invoke(proxy, method, args), "ILauncherAppsProxy.invoke");
    }

}
