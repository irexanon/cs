package top.niunaijun.blackbox.fake.service;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.Context;
import android.os.Build;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import black.android.content.BRClipboardManager;
import black.android.content.BRClipboardManagerOreo;
import black.android.content.BRIClipboardStub;
import black.android.os.BRServiceManager;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.app.BActivityThread;
import top.niunaijun.blackbox.core.env.SpacePolicyBridge;
import top.niunaijun.blackbox.fake.hook.BinderInvocationStub;
import top.niunaijun.blackbox.fake.hook.MethodHook;
import top.niunaijun.blackbox.fake.hook.ProxyMethods;

/**
 * System clipboard proxy with optional per-space Clipboard Isolation Guard.
 * When SpacePolicyBridge.isClipboardGuardEnabled() is true, each virtual userId keeps
 * its own isolated clipboard buffer instead of leaking data across spaces or to the host.
 */
public class IClipboardManagerProxy extends BinderInvocationStub {
    private static final Map<Integer, ClipData> ISOLATED_CLIPS = new ConcurrentHashMap<>();

    public IClipboardManagerProxy() {
        super(BRServiceManager.get().getService(Context.CLIPBOARD_SERVICE));
    }

    @Override
    protected Object getWho() {
        return BRIClipboardStub.get().asInterface(
                BRServiceManager.get().getService(Context.CLIPBOARD_SERVICE));
    }

    @Override
    protected void inject(Object base, Object proxy) {
        replaceSystemService(Context.CLIPBOARD_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Object manager = BlackBoxCore.getContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if (manager != null) {
                BRClipboardManagerOreo.get(manager)._set_mService((android.os.IInterface) proxy);
            }
        } else {
            BRClipboardManager.get()._set_sService((android.os.IInterface) proxy);
        }
    }

    @Override
    public boolean isBadEnv() {
        return BRServiceManager.get().getService(Context.CLIPBOARD_SERVICE) != this;
    }

    private static int currentUserId() {
        try {
            return BActivityThread.getUserId();
        } catch (Throwable ignored) {
            return 0;
        }
    }

    @ProxyMethods({"setPrimaryClip", "clearPrimaryClip", "getPrimaryClip",
            "getPrimaryClipDescription", "hasPrimaryClip", "hasClipboardText",
            "addPrimaryClipChangedListener", "removePrimaryClipChangedListener"})
    public static class ClipboardIdentity extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (SpacePolicyBridge.isClipboardGuardEnabled()) {
                String name = method.getName();
                int uid = currentUserId();
                switch (name) {
                    case "setPrimaryClip": {
                        if (args != null && args.length > 0 && args[0] instanceof ClipData) {
                            ISOLATED_CLIPS.put(uid, (ClipData) args[0]);
                        }
                        return null;
                    }
                    case "clearPrimaryClip": {
                        ISOLATED_CLIPS.remove(uid);
                        return null;
                    }
                    case "getPrimaryClip": {
                        return ISOLATED_CLIPS.get(uid);
                    }
                    case "getPrimaryClipDescription": {
                        ClipData data = ISOLATED_CLIPS.get(uid);
                        return data != null ? data.getDescription() : null;
                    }
                    case "hasPrimaryClip": {
                        ClipData data = ISOLATED_CLIPS.get(uid);
                        return data != null && data.getItemCount() > 0;
                    }
                    case "hasClipboardText": {
                        ClipData data = ISOLATED_CLIPS.get(uid);
                        if (data == null || data.getItemCount() == 0) return false;
                        CharSequence text = data.getItemAt(0).getText();
                        return text != null && text.length() > 0;
                    }
                    default:
                        break;
                }
            }

            Object[] actual = args != null ? args.clone() : new Object[0];
            Class<?>[] types = method.getParameterTypes();
            for (int i = 0; i < types.length && i < actual.length; i++) {
                if (types[i] != String.class) continue;
                actual[i] = BlackBoxCore.getHostPkg();
                int next = i + 1;
                if (next < types.length && next < actual.length && types[next] == String.class) {
                    actual[next++] = null;
                }
                if (next < types.length && next < actual.length && types[next] == int.class) {
                    actual[next] = BlackBoxCore.getHostUserId();
                }
                break;
            }
            return method.invoke(who, actual);
        }
    }
}
