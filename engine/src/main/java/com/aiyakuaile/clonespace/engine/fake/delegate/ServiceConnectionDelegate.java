package com.aiyakuaile.clonespace.engine.fake.delegate;

import android.app.IServiceConnection;
import android.content.ComponentName;
import android.content.Intent;
import android.os.IBinder;
import android.os.RemoteException;

import java.util.HashMap;
import java.util.Map;

import black.android.app.BRIServiceConnectionO;
import com.aiyakuaile.clonespace.engine.core.log.CloneLog;
import com.aiyakuaile.clonespace.engine.utils.compat.BuildCompat;


public class ServiceConnectionDelegate extends IServiceConnection.Stub {
    private static final Map<IBinder, ServiceConnectionDelegate> sServiceConnectDelegate = new HashMap<>();
    private final IServiceConnection mConn;
    private ComponentName mComponentName;

    private ServiceConnectionDelegate(IServiceConnection mConn, ComponentName targetComponent) {
        this.mConn = mConn;
        this.mComponentName = targetComponent;
    }

    public static ServiceConnectionDelegate getDelegate(IBinder iBinder) {
        return sServiceConnectDelegate.get(iBinder);
    }

    public static IServiceConnection createProxy(IServiceConnection base, Intent intent) {
        final IBinder iBinder = base.asBinder();
        ServiceConnectionDelegate delegate = sServiceConnectDelegate.get(iBinder);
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
            delegate = new ServiceConnectionDelegate(base, intent.getComponent());
            sServiceConnectDelegate.put(iBinder, delegate);
        } else if (intent != null && intent.getComponent() != null) {
            // Same ServiceConnection reused for another service: the
            // cached first component would be reported on connect,
            // making GMS clients see the wrong service identity.
            delegate.mComponentName = intent.getComponent();
        }
        return delegate;
    }

    @Override
    public void connected(ComponentName name, IBinder service) throws RemoteException {
        connected(name, service, false);
    }

    public void connected(ComponentName name, IBinder service, boolean dead) throws RemoteException {
        try {
            if (mComponentName != null && mComponentName.getPackageName() != null
                    && (mComponentName.getPackageName().startsWith("com.google.")
                    || "com.android.vending".equals(mComponentName.getPackageName()))) {
                CloneLog.breadcrumb("onServiceConnected " + mComponentName
                        + " service=" + (service == null ? "null" : "binder") + " dead=" + dead);
            }
        } catch (Throwable ignored) {}
        IBinder delivered = wrapSpecialServiceBinder(name, service);
        if (BuildCompat.isOreo()) {
            BRIServiceConnectionO.get(mConn).connected(mComponentName, delivered, dead);
        } else {
            mConn.connected(name, delivered);
        }
    }

    private IBinder wrapSpecialServiceBinder(ComponentName name, IBinder service) {
        if (service == null) return null;
        try {
            String desc = service.getInterfaceDescriptor();
            if ("com.google.android.gms.common.internal.IGmsServiceBroker".equals(desc)
                    || "com.android.vending.billing.IInAppBillingService".equals(desc)) {
                return new ResilientBinderWrapper(service, mComponentName != null ? mComponentName : name, desc);
            }
        } catch (Throwable ignored) {
        }
        return service;
    }

    private static final class ResilientBinderWrapper implements IBinder {
        private final IBinder mBase;
        private final ComponentName mComp;
        private final String mDescriptor;

        ResilientBinderWrapper(IBinder base, ComponentName comp, String descriptor) {
            mBase = base;
            mComp = comp;
            mDescriptor = descriptor;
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
        public android.os.IInterface queryLocalInterface(String descriptor) {
            return mBase.queryLocalInterface(descriptor);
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
        public boolean transact(int code, android.os.Parcel data, android.os.Parcel reply, int flags) throws RemoteException {
            try {
                return mBase.transact(code, data, reply, flags);
            } catch (SecurityException e) {
                try {
                    CloneLog.breadcrumb("broker transact SecurityException " + mComp + " desc=" + mDescriptor + ": " + e.getMessage());
                } catch (Throwable ignored) {}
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
