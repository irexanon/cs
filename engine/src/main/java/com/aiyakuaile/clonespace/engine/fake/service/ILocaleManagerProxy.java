package com.aiyakuaile.clonespace.engine.fake.service;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.LocaleList;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import black.android.app.BRILocaleManagerStub;
import black.android.os.BRServiceManager;
import com.aiyakuaile.clonespace.engine.CloneSpaceCore;
import com.aiyakuaile.clonespace.engine.fake.hook.BinderInvocationStub;
import com.aiyakuaile.clonespace.engine.utils.Slog;

/**
 * ILocaleManager ("locale" service, API 33+) proxy.
 *
 * The real service requires CHANGE_CONFIGURATION (or the calling uid to own
 * the target package) for setApplicationLocales. A guest runs under the host
 * uid but passes its own package name, so apps that set per-app locales
 * (e.g. YouTube) die with SecurityException. We keep the locale list locally,
 * keyed by virtual space + guest package, and never call the real service
 * for application locales. System locales still pass through.
 */
public class ILocaleManagerProxy extends BinderInvocationStub {

    private static final String TAG = "ILocaleManagerProxy";
    private static final String SERVICE_NAME = "locale";
    private static final String PREFS_NAME = "clonespace_app_locales";

    // Fallback when host context is unavailable in this process.
    private static final Map<String, String> sMemoryStore = new ConcurrentHashMap<>();

    public ILocaleManagerProxy() {
        super(safeGetService());
    }

    private static android.os.IBinder safeGetService() {
        try {
            return BRServiceManager.get().getService(SERVICE_NAME);
        } catch (Throwable t) {
            // Registration must never break guest startup; a null base
            // makes injectHook() skip this proxy entirely.
            Slog.e(TAG, "locale service lookup failed, proxy disabled", t);
            return null;
        }
    }

    @Override
    protected Object getWho() {
        try {
            android.os.IBinder binder = BRServiceManager.get().getService(SERVICE_NAME);
            if (binder == null) {
                return null;
            }
            return BRILocaleManagerStub.get().asInterface(binder);
        } catch (Throwable t) {
            Slog.e(TAG, "locale service unavailable, proxy disabled", t);
            return null;
        }
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(SERVICE_NAME);
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        String name = method.getName();
        switch (name) {
            case "setApplicationLocales": {
                // (String appPackageName, int userId, LocaleList locales)
                try {
                    storeLocales(firstStringArg(args), firstLocaleListArg(args));
                } catch (Throwable t) {
                    Slog.w(TAG, "storeLocales failed", t);
                }
                return guardReturn(method, null, "ILocaleManagerProxy.invoke");
            }
            case "getApplicationLocales": {
                // (String appPackageName, int userId) -> LocaleList
                try {
                    return guardReturn(method, loadLocales(firstStringArg(args)), "ILocaleManagerProxy.invoke");
                } catch (Throwable t) {
                    Slog.w(TAG, "loadLocales failed", t);
                    return guardReturn(method, LocaleList.getEmptyLocaleList(), "ILocaleManagerProxy.invoke");
                }
            }
            case "setOverrideLocaleConfig": {
                // Test-only override, requires a privileged permission; no-op.
                return guardReturn(method, null, "ILocaleManagerProxy.invoke");
            }
            case "getOverrideLocaleConfig": {
                return guardReturn(method, null, "ILocaleManagerProxy.invoke");
            }
            default: {
                try {
                    return guardReturn(method, super.invoke(proxy, method, args), "ILocaleManagerProxy.invoke");
                } catch (Throwable t) {
                    Throwable cause = unwrap(t);
                    if (cause instanceof SecurityException) {
                        Slog.w(TAG, name + " denied by system, returning default", cause);
                        return guardReturn(method, defaultValue(method), "ILocaleManagerProxy.catchDefault");
                    }
                    if (cause instanceof Error) {
                        // Proxy-layer linkage error: fail open to the
                        // real service instead of killing the guest.
                        Slog.e(TAG, name + " proxy error, delegating raw", cause);
                        return guardReturn(method, invokeBaseRaw(method, args), "ILocaleManagerProxy.invoke");
                    }
                    throw cause;
                }
            }
        }
    }

    private static Throwable unwrap(Throwable t) {
        while (t instanceof InvocationTargetException && t.getCause() != null) {
            t = t.getCause();
        }
        return t;
    }



    private static String firstStringArg(Object[] args) {
        if (args != null) {
            for (Object arg : args) {
                if (arg instanceof String) {
                    return (String) arg;
                }
            }
        }
        return null;
    }

    private static LocaleList firstLocaleListArg(Object[] args) {
        if (args != null) {
            for (Object arg : args) {
                if (arg instanceof LocaleList) {
                    return (LocaleList) arg;
                }
            }
        }
        return null;
    }

    private static String storeKey(String pkg) {
        String packageName = pkg != null ? pkg : CloneSpaceCore.getAppPackageName();
        if (packageName == null) {
            return null;
        }
        // Virtual space id separates the same app cloned into different spaces.
        // The userId argument from the guest is the real Android user, not the space.
        return CloneSpaceCore.getUserId() + ":" + packageName;
    }

    private static SharedPreferences prefs() {
        try {
            Context context = CloneSpaceCore.getContext();
            if (context != null) {
                return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            }
        } catch (Throwable t) {
            Slog.w(TAG, "locale prefs unavailable", t);
        }
        return null;
    }

    private static void storeLocales(String pkg, LocaleList locales) {
        String key = storeKey(pkg);
        if (key == null) {
            return;
        }
        String tags = locales == null ? "" : locales.toLanguageTags();
        sMemoryStore.put(key, tags);
        SharedPreferences prefs = prefs();
        if (prefs != null) {
            // commit: the guest may be killed right after setting locales.
            prefs.edit().putString(key, tags).commit();
        }
    }

    private static LocaleList loadLocales(String pkg) {
        String key = storeKey(pkg);
        if (key == null || Build.VERSION.SDK_INT < 33) {
            return LocaleList.getEmptyLocaleList();
        }
        String tags = sMemoryStore.get(key);
        if (tags == null) {
            SharedPreferences prefs = prefs();
            if (prefs != null) {
                tags = prefs.getString(key, null);
            }
        }
        if (tags == null || tags.isEmpty()) {
            return LocaleList.getEmptyLocaleList();
        }
        try {
            return LocaleList.forLanguageTags(tags);
        } catch (Throwable t) {
            Slog.w(TAG, "bad stored locale tags: " + tags, t);
            return LocaleList.getEmptyLocaleList();
        }
    }

    private static Object defaultValue(Method method) {
        Class<?> type = method.getReturnType();
        if (type == LocaleList.class) {
            return LocaleList.getEmptyLocaleList();
        }
        if (type == boolean.class) {
            return false;
        }
        if (type == int.class) {
            return 0;
        }
        return null;
    }
}
