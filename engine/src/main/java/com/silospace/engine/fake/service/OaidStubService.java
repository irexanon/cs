package com.silospace.engine.fake.service;

import android.app.Service;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import com.silospace.engine.core.device.DeviceProfile;
import com.silospace.engine.core.device.DeviceProfileManager;
import com.silospace.engine.utils.Slog;

/**
 * Virtual host-side service providing space- and per-app-isolated OAID / GAID
 * responses across Google Ad ID, Huawei HMS, Samsung, Lenovo/ZUI, HeyTap/OPPO,
 * Asus, Coolpad, and MSA AIDL protocols.
 */
public class OaidStubService extends Service {
    private static final String TAG = "OaidStubService";

    public static final String EXTRA_USER_ID = "_B_|_UserId";
    public static final String EXTRA_PACKAGE = "_B_|_pkg";

    private static final String DESC_GMS_ADID =
            "com.google.android.gms.ads.identifier.internal.IAdvertisingIdService";
    private static final String DESC_HUAWEI_OAID =
            "com.uodis.opendevice.aidl.OpenDeviceIdentifierService";
    private static final String DESC_SAMSUNG_OAID =
            "com.samsung.android.deviceidservice.IDeviceIdService";
    private static final String DESC_ZUI_OAID =
            "com.zui.deviceidservice.IDeviceidInterface";
    private static final String DESC_HEYTAP_OPENID =
            "com.heytap.openid.IOpenID";
    private static final String DESC_OPLUS_STDID =
            "com.oplus.stdid.IStdID";
    private static final String DESC_ASUS_DID =
            "com.asus.msa.SupplementaryDID.IDidAidlInterface";
    private static final String DESC_COOLPAD_DID =
            "com.coolpad.deviceidsupport.IDeviceIdManager";
    private static final String DESC_MSA_DID =
            "com.bun.lib.MsaIdInterface";

    private static final String[] KNOWN_DESCRIPTORS = {
            DESC_GMS_ADID,
            DESC_HUAWEI_OAID,
            DESC_SAMSUNG_OAID,
            DESC_ZUI_OAID,
            DESC_HEYTAP_OPENID,
            DESC_OPLUS_STDID,
            DESC_ASUS_DID,
            DESC_COOLPAD_DID,
            DESC_MSA_DID
    };

    private static final Set<String> OAID_ACTIONS = new HashSet<>(Arrays.asList(
            "com.google.android.gms.ads.identifier.service.START",
            "com.uodis.opendevice.OPENIDS_SERVICE",
            "action.com.heytap.openid.OPEN_ID_SERVICE",
            "action.com.oplus.stdid.OPEN_ID_SERVICE",
            "com.samsung.android.deviceidservice",
            "com.zui.deviceidservice",
            "com.asus.msa.action.ACCESS_DID",
            "com.coolpad.deviceidsupport",
            "com.mdid.msa.action.bindto.service",
            "com.bun.msa.action.bindto.service"
    ));

    private static final Set<String> OAID_PACKAGES = new HashSet<>(Arrays.asList(
            "com.huawei.hwid",
            "com.heytap.openid",
            "com.oplus.stdid",
            "com.samsung.android.deviceidservice",
            "com.zui.deviceidsupport",
            "com.asus.msa.SupplementaryDID",
            "com.coolpad.deviceidsupport",
            "com.mdid.msa"
    ));

    private static final String GMS_ADID_SERVICE_CLASS =
            "com.google.android.gms.ads.identifier.service.AdvertisingIdService";

    public static boolean isOaidOrGaidIntent(Intent intent) {
        if (intent == null) {
            return false;
        }
        String action = intent.getAction();
        if (action != null && OAID_ACTIONS.contains(action)) {
            return true;
        }
        ComponentName comp = intent.getComponent();
        if (comp != null) {
            if (OAID_PACKAGES.contains(comp.getPackageName())
                    || GMS_ADID_SERVICE_CLASS.equals(comp.getClassName())) {
                return true;
            }
        }
        String pkg = intent.getPackage();
        return pkg != null && OAID_PACKAGES.contains(pkg);
    }

    public static ComponentName virtualComponentForIntent(Intent intent) {
        if (intent != null && intent.getComponent() != null) {
            return intent.getComponent();
        }
        String action = intent != null ? intent.getAction() : null;
        String pkg = intent != null ? intent.getPackage() : null;
        if ("com.google.android.gms.ads.identifier.service.START".equals(action)
                || "com.google.android.gms".equals(pkg)) {
            return new ComponentName("com.google.android.gms", GMS_ADID_SERVICE_CLASS);
        }
        if ("com.uodis.opendevice.OPENIDS_SERVICE".equals(action)
                || "com.huawei.hwid".equals(pkg)) {
            return new ComponentName("com.huawei.hwid", "com.uodis.opendevice.aidl.OpenDeviceIdentifierService");
        }
        if ("action.com.heytap.openid.OPEN_ID_SERVICE".equals(action)
                || "com.heytap.openid".equals(pkg)) {
            return new ComponentName("com.heytap.openid", "com.heytap.openid.IdentifyService");
        }
        if ("action.com.oplus.stdid.OPEN_ID_SERVICE".equals(action)
                || "com.oplus.stdid".equals(pkg)) {
            return new ComponentName("com.oplus.stdid", "com.oplus.stdid.IdentifyService");
        }
        if ("com.samsung.android.deviceidservice".equals(action)
                || "com.samsung.android.deviceidservice".equals(pkg)) {
            return new ComponentName("com.samsung.android.deviceidservice",
                    "com.samsung.android.deviceidservice.DeviceIdService");
        }
        if ("com.zui.deviceidservice".equals(action)
                || "com.zui.deviceidsupport".equals(pkg)) {
            return new ComponentName("com.zui.deviceidsupport", "com.zui.deviceidservice.DeviceidService");
        }
        if ("com.asus.msa.action.ACCESS_DID".equals(action)
                || "com.asus.msa.SupplementaryDID".equals(pkg)) {
            return new ComponentName("com.asus.msa.SupplementaryDID",
                    "com.asus.msa.SupplementaryDID.SupplementaryDIDService");
        }
        if ("com.coolpad.deviceidsupport".equals(action)
                || "com.coolpad.deviceidsupport".equals(pkg)) {
            return new ComponentName("com.coolpad.deviceidsupport",
                    "com.coolpad.deviceidsupport.DeviceIdService");
        }
        if ("com.mdid.msa.action.bindto.service".equals(action)
                || "com.bun.msa.action.bindto.service".equals(action)
                || "com.mdid.msa".equals(pkg)) {
            return new ComponentName("com.mdid.msa", "com.bun.miitmdid.core.MsaService");
        }
        return new ComponentName(
                pkg != null && !pkg.isEmpty() ? pkg : "com.google.android.gms",
                GMS_ADID_SERVICE_CLASS);
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        int userId = 0;
        String pkg = null;
        if (intent != null) {
            userId = intent.getIntExtra(EXTRA_USER_ID, 0);
            pkg = intent.getStringExtra(EXTRA_PACKAGE);
            Uri data = intent.getData();
            if (data != null && "silospace".equals(data.getScheme())) {
                try {
                    String segment = data.getPath();
                    if (segment != null && segment.startsWith("/")) {
                        String[] parts = segment.substring(1).split("/", 2);
                        if (parts.length >= 1) {
                            userId = Integer.parseInt(parts[0]);
                        }
                        if (parts.length >= 2 && !parts[1].isEmpty()) {
                            pkg = parts[1];
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        DeviceProfile profile = (pkg != null && !pkg.isEmpty())
                ? DeviceProfileManager.getOrCreate(userId, pkg)
                : DeviceProfileManager.getOrCreate(userId);
        return new OaidBinder(profile);
    }

    private static final class OaidBinder extends Binder {
        private final DeviceProfile mProfile;

        OaidBinder(DeviceProfile profile) {
            mProfile = profile;
        }

        private String safeOaid() {
            if (mProfile != null && mProfile.oaid != null && !mProfile.oaid.isEmpty()) {
                return mProfile.oaid;
            }
            return "00000000-0000-0000-0000-000000000000";
        }

        private String safeGaid() {
            if (mProfile != null && mProfile.gaid != null && !mProfile.gaid.isEmpty()) {
                return mProfile.gaid;
            }
            return "00000000-0000-0000-0000-000000000000";
        }

        private String safeImei() {
            if (mProfile != null && mProfile.imei != null && !mProfile.imei.isEmpty()) {
                return mProfile.imei;
            }
            return "861234560000001";
        }

        @Override
        protected boolean onTransact(int code, @NonNull Parcel data, @Nullable Parcel reply, int flags)
                throws RemoteException {
            if (code == INTERFACE_TRANSACTION) {
                if (reply != null) {
                    reply.writeString(DESC_GMS_ADID);
                }
                return true;
            }
            if (reply == null) {
                return false;
            }

            final int startPos = data.dataPosition();
            String matched = null;
            for (String candidate : KNOWN_DESCRIPTORS) {
                try {
                    data.setDataPosition(startPos);
                    data.enforceInterface(candidate);
                    matched = candidate;
                    break;
                } catch (SecurityException ignored) {
                }
            }
            if (matched == null) {
                data.setDataPosition(startPos);
                return super.onTransact(code, data, reply, flags);
            }

            try {
                switch (matched) {
                    case DESC_GMS_ADID:
                        if (code == 1 || code == 3) {
                            reply.writeNoException();
                            reply.writeString(safeGaid());
                            return true;
                        }
                        if (code == 2) {
                            reply.writeNoException();
                            reply.writeInt(0); // limitAdTracking = false
                            return true;
                        }
                        if (code == 4) {
                            reply.writeNoException();
                            return true;
                        }
                        break;

                    case DESC_HUAWEI_OAID:
                        if (code == 1) {
                            reply.writeNoException();
                            reply.writeString(safeOaid());
                            return true;
                        }
                        if (code == 2) {
                            reply.writeNoException();
                            reply.writeInt(0); // isOaidTrackLimited = false
                            return true;
                        }
                        break;

                    case DESC_SAMSUNG_OAID:
                        if (code == 1 || code == 2 || code == 3) {
                            reply.writeNoException();
                            reply.writeString(safeOaid());
                            return true;
                        }
                        break;

                    case DESC_ZUI_OAID:
                        if (code == 3) {
                            reply.writeNoException();
                            reply.writeInt(1); // isSupport = true
                            return true;
                        }
                        if (code == 1 || code == 2 || code == 4 || code == 5) {
                            reply.writeNoException();
                            reply.writeString(safeOaid());
                            return true;
                        }
                        break;

                    case DESC_HEYTAP_OPENID:
                    case DESC_OPLUS_STDID:
                        if (code == 1) {
                            String pkg = data.readString();
                            String sign = data.readString();
                            String type = data.readString();
                            String oaid = safeOaid();
                            if ("GUID".equals(type) || "OUID".equals(type) || "DUID".equals(type)
                                    || "AUID".equals(type) || "APID".equals(type)) {
                                String compact = oaid.replace("-", "").toLowerCase(Locale.US);
                                reply.writeNoException();
                                reply.writeString("OUID".equals(type) ? oaid : compact);
                            } else {
                                reply.writeNoException();
                                reply.writeString(oaid);
                            }
                            return true;
                        }
                        break;

                    case DESC_ASUS_DID:
                        if (code == 1) {
                            reply.writeNoException();
                            reply.writeInt(1);
                            return true;
                        }
                        if (code >= 2 && code <= 5) {
                            reply.writeNoException();
                            reply.writeString(safeOaid());
                            return true;
                        }
                        break;

                    case DESC_COOLPAD_DID:
                        if (code == 5) {
                            reply.writeNoException();
                            reply.writeString(safeImei());
                            return true;
                        }
                        if (code == 6) {
                            reply.writeNoException();
                            reply.writeInt(0);
                            return true;
                        }
                        if (code >= 1 && code <= 4) {
                            reply.writeNoException();
                            reply.writeString(safeOaid());
                            return true;
                        }
                        break;

                    case DESC_MSA_DID:
                        if (code == 1 || code == 2) {
                            reply.writeNoException();
                            reply.writeInt(1);
                            return true;
                        }
                        if (code >= 3 && code <= 5) {
                            reply.writeNoException();
                            reply.writeString(safeOaid());
                            return true;
                        }
                        if (code == 6) {
                            reply.writeNoException();
                            return true;
                        }
                        break;
                }
            } catch (Throwable t) {
                Slog.w(TAG, "onTransact error for " + matched + " code=" + code, t);
            }
            return super.onTransact(code, data, reply, flags);
        }
    }
}
