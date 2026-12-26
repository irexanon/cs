package com.silospace.engine.proxy;

import android.app.Service;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.core.device.DeviceProfile;
import com.silospace.engine.core.device.DeviceProfileManager;
import com.silospace.engine.utils.Slog;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Local stub service implementing the 7 standard OEM OAID and Google Play
 * AdvertisingIdService binder interfaces, matching the exact service targets
 * and AIDL transaction codes verified from c.apk's OaidStubService.
 *
 * Returns each clone's isolated {@link DeviceProfile} OAID / GAID so cloned
 * apps cannot read the host device's real advertising or OEM identifiers.
 */
public class OaidStubService extends Service {
    private static final String TAG = "OaidStubService";

    private static final String EXTRA_REAL = "real";
    private static final String EXTRA_USER_ID = "userId";
    private static final String EXTRA_PKG = "pkg";

    public static final String KEY_HEYTAP =
            "com.heytap.openid#com.heytap.openid.IdentifyService";
    public static final String KEY_HUAWEI =
            "com.huawei.hwid#com.huawei.hms.opendeviceidentifier.OpenDeviceIdentifierBindService";
    public static final String KEY_SAMSUNG =
            "com.samsung.android.deviceidservice#com.samsung.android.deviceidservice.DeviceIdService";
    public static final String KEY_ASUS =
            "com.asus.msa.SupplementaryDID#com.asus.msa.SupplementaryDID.SupplementaryDIDService";
    public static final String KEY_COOLPAD =
            "com.coolpad.deviceidsupport#com.coolpad.deviceidsupport.DeviceIdService";
    public static final String KEY_ZUI =
            "com.zui.deviceidservice#com.zui.deviceidservice.DeviceidService";
    public static final String KEY_GMS_AD =
            "com.google.android.gms#com.google.android.gms.ads.identifier.service.AdvertisingIdService";

    private static final Set<String> OAID_STUB_SET = new HashSet<>();
    private static final Map<String, String> ACTION_TO_KEY = new HashMap<>();

    static {
        OAID_STUB_SET.add(KEY_HEYTAP);
        OAID_STUB_SET.add(KEY_HUAWEI);
        OAID_STUB_SET.add(KEY_SAMSUNG);
        OAID_STUB_SET.add(KEY_ASUS);
        OAID_STUB_SET.add(KEY_COOLPAD);
        OAID_STUB_SET.add(KEY_ZUI);
        OAID_STUB_SET.add(KEY_GMS_AD);

        // Common implicit bind actions used by OEM OAID SDKs and GMS AdvertisingIdClient
        ACTION_TO_KEY.put("action.com.heytap.openid.OPEN_ID_SERVICE", KEY_HEYTAP);
        ACTION_TO_KEY.put("com.uodis.opendevice.OPENIDS_SERVICE", KEY_HUAWEI);
        ACTION_TO_KEY.put("com.asus.msa.action.ACCESS_DID", KEY_ASUS);
        ACTION_TO_KEY.put("com.zui.deviceidservice.DeviceidService", KEY_ZUI);
        ACTION_TO_KEY.put("com.google.android.gms.ads.identifier.service.START", KEY_GMS_AD);
    }

    /**
     * Checks if the given bindService intent targets one of the 7 OAID / AdvertisingId
     * services. If so, returns an explicit Intent targeting {@link OaidStubService}
     * carrying the matched key, userId, and guest package name; otherwise null.
     */
    @Nullable
    public static Intent createOaidServiceStubIntent(
            @Nullable Intent origIntent, int userId, @Nullable String guestPkg) {
        if (origIntent == null) {
            return null;
        }
        String matchedKey = null;
        ComponentName component = origIntent.getComponent();
        if (component != null) {
            String key = component.getPackageName() + "#" + component.getClassName();
            if (OAID_STUB_SET.contains(key)) {
                matchedKey = key;
            }
        }
        if (matchedKey == null) {
            String action = origIntent.getAction();
            if (action != null) {
                matchedKey = ACTION_TO_KEY.get(action);
            }
        }
        if (matchedKey == null) {
            return null;
        }
        Intent stubIntent = new Intent();
        stubIntent.setComponent(new ComponentName(
                CloneSpaceCore.getHostPkg(), OaidStubService.class.getName()));
        stubIntent.putExtra(EXTRA_REAL, matchedKey);
        stubIntent.putExtra(EXTRA_USER_ID, userId);
        if (guestPkg != null) {
            stubIntent.putExtra(EXTRA_PKG, guestPkg);
        }
        return stubIntent;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        if (intent == null) {
            return null;
        }
        try {
            String real = intent.getStringExtra(EXTRA_REAL);
            int userId = intent.getIntExtra(EXTRA_USER_ID, 0);
            String pkg = intent.getStringExtra(EXTRA_PKG);
            if (real == null) {
                return null;
            }
            DeviceProfile profile = (pkg != null && !pkg.isEmpty())
                    ? DeviceProfileManager.getOrCreate(userId, pkg)
                    : DeviceProfileManager.getOrCreate(userId);
            final String oaid = profile.effectiveOaid();
            final String gaid = profile.effectiveGaid();
            final String imei = profile.imei != null ? profile.imei : "";

            switch (real) {
                case KEY_HEYTAP:
                    return new HeyTapBinder(oaid);
                case KEY_HUAWEI:
                    return new HuaweiBinder(oaid);
                case KEY_SAMSUNG:
                    return new SamsungBinder(oaid);
                case KEY_ASUS:
                    return new AsusBinder(oaid);
                case KEY_COOLPAD:
                    return new CoolpadBinder(oaid, imei);
                case KEY_ZUI:
                    return new ZuiBinder(oaid);
                case KEY_GMS_AD:
                    return new GmsAdvertisingIdBinder(gaid);
                default:
                    return null;
            }
        } catch (Throwable t) {
            Slog.w(TAG, "onBind failed", t);
            return null;
        }
    }

    /** 1. com.heytap.openid.IOpenID (tx 1 = getSerID) */
    private static final class HeyTapBinder extends Binder {
        private static final String DESCRIPTOR = "com.heytap.openid.IOpenID";
        private final String mOaid;

        HeyTapBinder(String oaid) {
            mOaid = oaid;
        }

        @Override
        protected boolean onTransact(int code, @NonNull Parcel data, @Nullable Parcel reply, int flags)
                throws RemoteException {
            if (code == INTERFACE_TRANSACTION) {
                if (reply != null) reply.writeString(DESCRIPTOR);
                return true;
            }
            if (code == FIRST_CALL_TRANSACTION) {
                data.enforceInterface(DESCRIPTOR);
                if (reply != null) {
                    reply.writeNoException();
                    reply.writeString(mOaid);
                }
                return true;
            }
            return super.onTransact(code, data, reply, flags);
        }
    }

    /** 2. com.uodis.opendevice.aidl.OpenDeviceIdentifierService (tx 1 = getOaid, tx 2 = isOaidTrackLimited) */
    private static final class HuaweiBinder extends Binder {
        private static final String DESCRIPTOR = "com.uodis.opendevice.aidl.OpenDeviceIdentifierService";
        private final String mOaid;

        HuaweiBinder(String oaid) {
            mOaid = oaid;
        }

        @Override
        protected boolean onTransact(int code, @NonNull Parcel data, @Nullable Parcel reply, int flags)
                throws RemoteException {
            if (code == INTERFACE_TRANSACTION) {
                if (reply != null) reply.writeString(DESCRIPTOR);
                return true;
            }
            if (code == FIRST_CALL_TRANSACTION) {
                data.enforceInterface(DESCRIPTOR);
                if (reply != null) {
                    reply.writeNoException();
                    reply.writeString(mOaid);
                }
                return true;
            }
            if (code == FIRST_CALL_TRANSACTION + 1) {
                data.enforceInterface(DESCRIPTOR);
                if (reply != null) {
                    reply.writeNoException();
                    reply.writeInt(0);
                }
                return true;
            }
            return super.onTransact(code, data, reply, flags);
        }
    }

    /** 3. com.samsung.android.deviceidservice.IDeviceIdService (tx 1 = getOAID, tx 2 = getVAID, tx 3 = getAAID) */
    private static final class SamsungBinder extends Binder {
        private static final String DESCRIPTOR = "com.samsung.android.deviceidservice.IDeviceIdService";
        private final String mOaid;

        SamsungBinder(String oaid) {
            mOaid = oaid;
        }

        @Override
        protected boolean onTransact(int code, @NonNull Parcel data, @Nullable Parcel reply, int flags)
                throws RemoteException {
            if (code == INTERFACE_TRANSACTION) {
                if (reply != null) reply.writeString(DESCRIPTOR);
                return true;
            }
            switch (code) {
                case FIRST_CALL_TRANSACTION:
                    data.enforceInterface(DESCRIPTOR);
                    if (reply != null) {
                        reply.writeNoException();
                        reply.writeString(mOaid);
                    }
                    return true;
                case FIRST_CALL_TRANSACTION + 1:
                case FIRST_CALL_TRANSACTION + 2:
                    data.enforceInterface(DESCRIPTOR);
                    if (reply != null) {
                        reply.writeNoException();
                        reply.writeString("");
                    }
                    return true;
                default:
                    return super.onTransact(code, data, reply, flags);
            }
        }
    }

    /** 4. com.asus.msa.SupplementaryDID.IDidAidlInterface (1=isSupport, 2=getUDID, 3=getOAID, 4=getVAID, 5=getAAID) */
    private static final class AsusBinder extends Binder {
        private static final String DESCRIPTOR = "com.asus.msa.SupplementaryDID.IDidAidlInterface";
        private final String mOaid;

        AsusBinder(String oaid) {
            mOaid = oaid;
        }

        @Override
        protected boolean onTransact(int code, @NonNull Parcel data, @Nullable Parcel reply, int flags)
                throws RemoteException {
            if (code == INTERFACE_TRANSACTION) {
                if (reply != null) reply.writeString(DESCRIPTOR);
                return true;
            }
            switch (code) {
                case 1: // isSupport
                    data.enforceInterface(DESCRIPTOR);
                    if (reply != null) {
                        reply.writeNoException();
                        reply.writeInt(1);
                    }
                    return true;
                case 3: // getOAID
                    data.enforceInterface(DESCRIPTOR);
                    if (reply != null) {
                        reply.writeNoException();
                        reply.writeString(mOaid);
                    }
                    return true;
                case 2: // getUDID
                case 4: // getVAID
                case 5: // getAAID
                    data.enforceInterface(DESCRIPTOR);
                    if (reply != null) {
                        reply.writeNoException();
                        reply.writeString(null);
                    }
                    return true;
                default:
                    return super.onTransact(code, data, reply, flags);
            }
        }
    }

    /** 5. com.coolpad.deviceidsupport.IDeviceIdManager (1=getUDID, 2=getOAID, 3=getVAID, 4=getAAID, 5=getIMEI, 6=isCoolOs, 7=getCoolOsVersion) */
    private static final class CoolpadBinder extends Binder {
        private static final String DESCRIPTOR = "com.coolpad.deviceidsupport.IDeviceIdManager";
        private final String mOaid;
        private final String mImei;

        CoolpadBinder(String oaid, String imei) {
            mOaid = oaid;
            mImei = imei;
        }

        @Override
        protected boolean onTransact(int code, @NonNull Parcel data, @Nullable Parcel reply, int flags)
                throws RemoteException {
            if (code == INTERFACE_TRANSACTION) {
                if (reply != null) reply.writeString(DESCRIPTOR);
                return true;
            }
            switch (code) {
                case 2: // getOAID
                    data.enforceInterface(DESCRIPTOR);
                    if (reply != null) {
                        reply.writeNoException();
                        reply.writeString(mOaid);
                    }
                    return true;
                case 5: // getIMEI
                    data.enforceInterface(DESCRIPTOR);
                    if (reply != null) {
                        reply.writeNoException();
                        reply.writeString(mImei);
                    }
                    return true;
                case 6: // isCoolOs
                    data.enforceInterface(DESCRIPTOR);
                    if (reply != null) {
                        reply.writeNoException();
                        reply.writeInt(1);
                    }
                    return true;
                case 7: // getCoolOsVersion
                    data.enforceInterface(DESCRIPTOR);
                    if (reply != null) {
                        reply.writeNoException();
                        reply.writeInt(0);
                    }
                    return true;
                case 1:
                case 3:
                case 4:
                    data.enforceInterface(DESCRIPTOR);
                    if (reply != null) {
                        reply.writeNoException();
                        reply.writeString(null);
                    }
                    return true;
                default:
                    return super.onTransact(code, data, reply, flags);
            }
        }
    }

    /** 6. com.zui.deviceidservice.IDeviceidInterface (1=getOAID, 2=getUDID, 3=isSupport, 4=getVAID, 5=getAAID, 6=createAAIDForPackageName) */
    private static final class ZuiBinder extends Binder {
        private static final String DESCRIPTOR = "com.zui.deviceidservice.IDeviceidInterface";
        private final String mOaid;

        ZuiBinder(String oaid) {
            mOaid = oaid;
        }

        @Override
        protected boolean onTransact(int code, @NonNull Parcel data, @Nullable Parcel reply, int flags)
                throws RemoteException {
            if (code == INTERFACE_TRANSACTION) {
                if (reply != null) reply.writeString(DESCRIPTOR);
                return true;
            }
            switch (code) {
                case 1: // getOAID
                    data.enforceInterface(DESCRIPTOR);
                    if (reply != null) {
                        reply.writeNoException();
                        reply.writeString(mOaid);
                    }
                    return true;
                case 3: // isSupport
                    data.enforceInterface(DESCRIPTOR);
                    if (reply != null) {
                        reply.writeNoException();
                        reply.writeInt(1);
                    }
                    return true;
                case 6: // createAAIDForPackageName
                    data.enforceInterface(DESCRIPTOR);
                    if (reply != null) {
                        reply.writeNoException();
                        reply.writeInt(0);
                    }
                    return true;
                case 2:
                case 4:
                case 5:
                    data.enforceInterface(DESCRIPTOR);
                    if (reply != null) {
                        reply.writeNoException();
                        reply.writeString(null);
                    }
                    return true;
                default:
                    return super.onTransact(code, data, reply, flags);
            }
        }
    }

    /** 7. com.google.android.gms.ads.identifier.internal.IAdvertisingIdService (1=getId, 2=isLimitAdTrackingEnabled) */
    private static final class GmsAdvertisingIdBinder extends Binder {
        private static final String DESCRIPTOR =
                "com.google.android.gms.ads.identifier.internal.IAdvertisingIdService";
        private final String mGaid;

        GmsAdvertisingIdBinder(String gaid) {
            mGaid = gaid;
        }

        @Override
        protected boolean onTransact(int code, @NonNull Parcel data, @Nullable Parcel reply, int flags)
                throws RemoteException {
            if (code == INTERFACE_TRANSACTION) {
                if (reply != null) reply.writeString(DESCRIPTOR);
                return true;
            }
            if (code == 1) {
                data.enforceInterface(DESCRIPTOR);
                if (reply != null) {
                    reply.writeNoException();
                    reply.writeString(mGaid);
                }
                return true;
            }
            if (code == 2) {
                data.enforceInterface(DESCRIPTOR);
                if (data.dataAvail() >= 4) {
                    data.readInt();
                }
                if (reply != null) {
                    reply.writeNoException();
                    reply.writeInt(0);
                }
                return true;
            }
            return super.onTransact(code, data, reply, flags);
        }
    }
}
