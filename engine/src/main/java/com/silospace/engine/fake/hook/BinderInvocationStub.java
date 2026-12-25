package com.silospace.engine.fake.hook;

import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import android.os.RemoteException;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.FileDescriptor;
import java.lang.reflect.Method;
import java.util.Map;

import black.android.os.BRServiceManager;
import com.silospace.engine.utils.MethodParameterUtils;


public abstract class BinderInvocationStub extends ClassInvocationStub implements IBinder {
    private IBinder mBaseBinder;

    public BinderInvocationStub(IBinder baseBinder) {
        mBaseBinder = baseBinder;
    }

    @Override
    protected void onBindMethod() {
    }

    /**
     * Whether invoke() rewrites guest-package string args to the host
     * package before dispatch. Real system services validate a
     * callerPackageName argument against the calling uid ("Package does
     * not belong to uid"); a guest passes its own package but runs under
     * the host uid, so the call is rejected unless rewritten. This used
     * to be done per proxy (MediaRouter, audio, connectivity, telephony
     * via replaceGuestPkg; appops/launcher/location/etc. via the IPC
     * replaceFirst/AllAppPkg), and every proxy missing it leaked the
     * guest package to the real service on unhooked methods and on
     * hooks delegating raw. Doing it here covers all binder services
     * uniformly, including proxies that override invoke() and call
     * super.invoke().
     *
     * Guest-equality only, no IPC (isInstalled is a cross-process call),
     * fail-open: a failed rewrite never breaks the guest call.
     *
     * Opt out only where a package argument is a virtual-space identity
     * the hooks resolve themselves, not a caller package for the real
     * service: IPackageManagerProxy (package queries) and
     * IAccountManagerProxy (per-package account visibility).
     */
    protected boolean rewriteGuestPackageArgs() {
        return true;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        if (rewriteGuestPackageArgs()) {
            MethodParameterUtils.replaceGuestPkg(args);
            MethodParameterUtils.fixAttributionSources(args);
        }
        return guardReturn(method, super.invoke(proxy, method, args), "BinderInvocationStub.invoke");
    }

    @Nullable
    @Override
    public String getInterfaceDescriptor() throws RemoteException {
        return mBaseBinder == null ? null : mBaseBinder.getInterfaceDescriptor();
    }

    @Override
    public boolean pingBinder() {
        return mBaseBinder != null && mBaseBinder.pingBinder();
    }

    @Override
    public boolean isBinderAlive() {
        return mBaseBinder != null && mBaseBinder.isBinderAlive();
    }

    @Nullable
    @Override
    public IInterface queryLocalInterface(@NonNull String descriptor) {
        return (IInterface) getProxyInvocation();
    }

    @Override
    public void dump(@NonNull FileDescriptor fd, @Nullable String[] args) throws RemoteException {
        if (mBaseBinder != null) {
            mBaseBinder.dump(fd, args);
        }
    }

    @Override
    public void dumpAsync(@NonNull FileDescriptor fd, @Nullable String[] args) throws RemoteException {
        if (mBaseBinder != null) {
            mBaseBinder.dumpAsync(fd, args);
        }
    }

    @Override
    public boolean transact(int code, @NonNull Parcel data, @Nullable Parcel reply, int flags) throws RemoteException {
        return mBaseBinder != null && mBaseBinder.transact(code, data, reply, flags);
    }

    @Override
    public void linkToDeath(@NonNull DeathRecipient recipient, int flags) throws RemoteException {
        if (mBaseBinder != null) {
            mBaseBinder.linkToDeath(recipient, flags);
        }
    }

    @Override
    public boolean unlinkToDeath(@NonNull DeathRecipient recipient, int flags) {
        return mBaseBinder != null && mBaseBinder.unlinkToDeath(recipient, flags);
    }


    protected void replaceSystemService(String name) {
        Map<String, IBinder> services = BRServiceManager.get().sCache();
        services.put(name, this);
    }
}
