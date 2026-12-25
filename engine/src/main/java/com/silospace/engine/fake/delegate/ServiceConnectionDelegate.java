package com.silospace.engine.fake.delegate;

import android.app.IServiceConnection;
import android.content.ComponentName;
import android.content.Intent;
import android.os.IBinder;
import android.os.RemoteException;

import android.os.IInterface;
import android.os.Parcel;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import black.android.app.BRIServiceConnectionO;
import com.silospace.engine.app.BActivityThread;
import com.silospace.engine.core.log.CloneLog;
import com.silospace.engine.fake.hook.ClassInvocationStub;
import com.silospace.engine.utils.MethodParameterUtils;
import com.silospace.engine.utils.compat.BuildCompat;


public class ServiceConnectionDelegate extends IServiceConnection.Stub {
    private static final Map<IBinder, ServiceConnectionDelegate> sServiceConnectDelegate = new HashMap<>();
    private final IServiceConnection mConn;
    private ComponentName mComponentName;
    private boolean mRewriteCallerIdentity;

    private ServiceConnectionDelegate(IServiceConnection mConn, ComponentName targetComponent, boolean rewriteCallerIdentity) {
        this.mConn = mConn;
        this.mComponentName = targetComponent;
        this.mRewriteCallerIdentity = rewriteCallerIdentity;
    }

    public static ServiceConnectionDelegate getDelegate(IBinder iBinder) {
        return sServiceConnectDelegate.get(iBinder);
    }

    public static IServiceConnection createProxy(IServiceConnection base, Intent intent) {
        return createProxy(base, intent, false);
    }

    public static IServiceConnection createProxy(IServiceConnection base, Intent intent, boolean rewriteCallerIdentity) {
        final IBinder iBinder = base.asBinder();
        ServiceConnectionDelegate delegate = sServiceConnectDelegate.get(iBinder);
        ComponentName comp = intent != null ? intent.getComponent() : null;
        if (delegate == null) {
            try {
                iBinder.linkToDeath(new IBinder.DeathRecipient() {
                    @Override
                    public void binderDied() {
                        sServiceConnectDelegate.remove(iBinder);
                        iBinder.unlinkToDeath(this, 0);
                    }
                }, 0);
            } catch (RemoteException e) {
                e.printStackTrace();
            }
            delegate = new ServiceConnectionDelegate(base, comp, rewriteCallerIdentity);
            sServiceConnectDelegate.put(iBinder, delegate);
        } else {
            if (comp != null) {
                // Same ServiceConnection reused for another service: the
                // cached first component would be reported on connect,
                // making GMS clients see the wrong service identity.
                delegate.mComponentName = comp;
            }
            delegate.mRewriteCallerIdentity = rewriteCallerIdentity;
        }
        return delegate;
    }

    @Override
    public void connected(ComponentName name, IBinder service) throws RemoteException {
        connected(name, service, false);
    }

    public void connected(ComponentName name, IBinder service, boolean dead) throws RemoteException {
        ComponentName reportedComp = mComponentName != null ? mComponentName : name;
        try {
            if (reportedComp != null && reportedComp.getPackageName() != null
                    && (reportedComp.getPackageName().startsWith("com.google.")
                    || "com.android.vending".equals(reportedComp.getPackageName()))) {
                CloneLog.breadcrumb("onServiceConnected " + reportedComp
                        + " service=" + (service == null ? "null" : "binder")
                        + " rewrite=" + mRewriteCallerIdentity + " dead=" + dead);
            }
        } catch (Throwable ignored) {}
        IBinder delivered = wrapSpecialServiceBinder(reportedComp, service);
        if (BuildCompat.isOreo()) {
            BRIServiceConnectionO.get(mConn).connected(reportedComp, delivered, dead);
        } else {
            mConn.connected(reportedComp, delivered);
        }
    }

    private IBinder wrapSpecialServiceBinder(ComponentName comp, IBinder service) {
        if (service == null || service instanceof ResilientBinderWrapper) {
            return service;
        }
        try {
            String desc = service.getInterfaceDescriptor();
            boolean knownGoogleOrBilling = "com.google.android.gms.common.internal.IGmsServiceBroker".equals(desc)
                    || "com.android.vending.billing.IInAppBillingService".equals(desc)
                    || "com.android.vending.licensing.ILicensingService".equals(desc)
                    || "com.google.android.finsky.externalreferrer.IGetInstallReferrerService".equals(desc);
            if (mRewriteCallerIdentity || knownGoogleOrBilling) {
                return new ResilientBinderWrapper(service, comp, desc, mRewriteCallerIdentity);
            }
        } catch (Throwable ignored) {
        }
        return service;
    }

    private static final class ResilientBinderWrapper implements IBinder {
        private static final Set<String> sLoggedErrors = ConcurrentHashMap.newKeySet();

        private final IBinder mBase;
        private final ComponentName mComp;
        private final String mDescriptor;
        private final boolean mRewriteCaller;
        private final Map<String, IInterface> mWrappedInterfaces = new ConcurrentHashMap<>();

        ResilientBinderWrapper(IBinder base, ComponentName comp, String descriptor, boolean rewriteCaller) {
            mBase = base;
            mComp = comp;
            mDescriptor = descriptor;
            mRewriteCaller = rewriteCaller;
        }

        @Override
        public String getInterfaceDescriptor() throws RemoteException {
            return mBase.getInterfaceDescriptor();
        }

        @Override
        public boolean pingBinder() {
            return mBase.pingBinder();
        }

        @Override
        public boolean isBinderAlive() {
            return mBase.isBinderAlive();
        }

        @Override
        public IInterface queryLocalInterface(String descriptor) {
            IInterface cached = descriptor != null ? mWrappedInterfaces.get(descriptor) : null;
            if (cached != null) {
                return cached;
            }
            IInterface local = mBase.queryLocalInterface(descriptor);
            if (!mRewriteCaller) {
                // Virtual in-space services (including in-space GMS) must preserve
                // the guest package name; return raw local interface when present.
                return local;
            }
            IInterface target = local;
            if (target == null && descriptor != null && !descriptor.isEmpty()) {
                target = resolveAidStubInterface(descriptor);
            }
            if (target == null) {
                return null;
            }
            IInterface proxied = wrapAidlInterface(target, descriptor);
            if (proxied != null) {
                mWrappedInterfaces.put(descriptor, proxied);
                return proxied;
            }
            return target;
        }

        private IInterface resolveAidStubInterface(String descriptor) {
            String stubName = descriptor + "$Stub";
            ClassLoader[] loaders = new ClassLoader[]{
                    getGuestClassLoader(),
                    Thread.currentThread().getContextClassLoader(),
                    ResilientBinderWrapper.class.getClassLoader()
            };
            for (ClassLoader loader : loaders) {
                if (loader == null) continue;
                try {
                    Class<?> stubClass = Class.forName(stubName, false, loader);
                    Method asInterface = stubClass.getMethod("asInterface", IBinder.class);
                    Object iface = asInterface.invoke(null, mBase);
                    if (iface instanceof IInterface) {
                        return (IInterface) iface;
                    }
                } catch (Throwable ignored) {
                }
            }
            return null;
        }

        private IInterface wrapAidlInterface(final IInterface target, final String descriptor) {
            try {
                Class<?>[] interfaces = MethodParameterUtils.getAllInterface(target.getClass());
                if (interfaces == null || interfaces.length == 0) {
                    return null;
                }
                ClassLoader loader = target.getClass().getClassLoader();
                if (loader == null) {
                    loader = getGuestClassLoader();
                }
                if (loader == null) {
                    loader = ResilientBinderWrapper.class.getClassLoader();
                }
                return (IInterface) Proxy.newProxyInstance(loader, interfaces, (proxy, method, args) -> {
                    String methodName = method.getName();
                    if ("asBinder".equals(methodName) && (args == null || args.length == 0)) {
                        // Preserve underlying Binder/BinderProxy so Parcel.writeStrongBinder succeeds.
                        return mBase;
                    }
                    if (mRewriteCaller) {
                        MethodParameterUtils.replaceGuestPkg(args);
                        MethodParameterUtils.fixAttributionSources(args);
                    }
                    try {
                        Object res = method.invoke(target, args);
                        return ClassInvocationStub.guardReturn(method, res, "ResilientBinderWrapper." + methodName);
                    } catch (Throwable t) {
                        Throwable cause = t;
                        while (cause instanceof InvocationTargetException && cause.getCause() != null) {
                            cause = cause.getCause();
                        }
                        if (cause instanceof SecurityException || isUidOrPkgMismatch(cause)) {
                            logOnce("aid_" + descriptor + "_" + methodName,
                                    "bound-binder failSoft " + mComp + " " + methodName + ": " + cause.getMessage());
                            Class<?> rt = method.getReturnType();
                            Object fallback = (rt == int.class || rt == long.class || rt == short.class || rt == byte.class)
                                    ? -1 : null;
                            return ClassInvocationStub.guardReturn(method, fallback, "ResilientBinderWrapper.failSoft");
                        }
                        throw cause;
                    }
                });
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static ClassLoader getGuestClassLoader() {
            try {
                android.app.Application app = BActivityThread.getApplication();
                return app != null ? app.getClassLoader() : null;
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static boolean isUidOrPkgMismatch(Throwable t) {
            if (!(t instanceof IllegalArgumentException)) return false;
            String msg = t.getMessage();
            if (msg == null) return false;
            return msg.contains("does not belong to")
                    || msg.contains("Calling uid")
                    || msg.contains("calling uid")
                    || msg.contains("Unknown package")
                    || msg.contains("Invalid package")
                    || msg.contains("AttributionSource");
        }

        private static void logOnce(String key, String msg) {
            if (sLoggedErrors.size() < 64 && sLoggedErrors.add(key)) {
                try {
                    CloneLog.breadcrumb(msg);
                } catch (Throwable ignored) {
                }
            }
        }

        @Override
        public void dump(java.io.FileDescriptor fd, String[] args) throws RemoteException {
            mBase.dump(fd, args);
        }

        @Override
        public void dumpAsync(java.io.FileDescriptor fd, String[] args) throws RemoteException {
            mBase.dumpAsync(fd, args);
        }

        @Override
        public boolean transact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            try {
                return mBase.transact(code, data, reply, flags);
            } catch (SecurityException e) {
                logOnce("transact_" + mDescriptor + "_" + code,
                        "broker transact SecurityException " + mComp + " desc=" + mDescriptor + ": " + e.getMessage());
                throw e;
            }
        }

        @Override
        public void linkToDeath(DeathRecipient recipient, int flags) throws RemoteException {
            mBase.linkToDeath(recipient, flags);
        }

        @Override
        public boolean unlinkToDeath(DeathRecipient recipient, int flags) {
            return mBase.unlinkToDeath(recipient, flags);
        }
    }
}
