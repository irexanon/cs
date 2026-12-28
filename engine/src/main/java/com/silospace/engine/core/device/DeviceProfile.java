package com.silospace.engine.core.device;

import android.os.Build;

import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

/**
 * A stable fake device identity for one clone space.
 *
 * Generated once from a catalog of real, popular models so every field is
 * internally consistent (brand / model / device / fingerprint / Android
 * version all belong to the same phone), with randomized identifiers
 * (ANDROID_ID, IMEI, IMSI, ICCID, MAC, serial). Persisted per space by
 * {@link DeviceProfileManager}; every app in the space sees the same
 * identity, different spaces see different identities.
 */
public class DeviceProfile {

    // Device identity (from catalog)
    public String brand;
    public String manufacturer;
    public String model;
    public String device;
    public String product;
    public String board;
    public String hardware;
    public String fingerprint;
    public String buildId;
    public String display;
    public String release;
    public int sdk;
    public String securityPatch;
    public String tac;
    public String displayName;
    public String incremental;

    // Randomized identifiers
    public String androidId;
    public String imei;
    public String imei2;
    public String imsi;
    public String iccid;
    public String simSerial;
    public String macAddress;
    public String serial;
    public String operatorNumeric;
    public String operatorName;

    // Extended OAID / Ad ID / wireless / telephony spoofing fields
    public String oaid;
    public String gaid;
    public String bluetoothMac;
    public String bluetoothName;
    public String wifiSsid;
    public String wifiBssid;
    public String phoneNumber;
    public String simCountryIso;

    private static class CatalogEntry {
        final String brand, manufacturer, model, device, product, board, hardware;
        final String fingerprint, buildId, display, release, securityPatch, tac;
        final String displayName;
        final int sdk;

        CatalogEntry(String displayName, String brand, String manufacturer, String model, String device,
                     String product, String board, String hardware, String fingerprint,
                     String buildId, String display, String release, int sdk,
                     String securityPatch, String tac) {
            this.displayName = displayName;
            this.brand = brand;
            this.manufacturer = manufacturer;
            this.model = model;
            this.device = device;
            this.product = product;
            this.board = board;
            this.hardware = hardware;
            this.fingerprint = fingerprint;
            this.buildId = buildId;
            this.display = display;
            this.release = release;
            this.sdk = sdk;
            this.securityPatch = securityPatch;
            this.tac = tac;
        }
    }

    private static final CatalogEntry[] CATALOG = {
            new CatalogEntry("Xiaomi 14", "Xiaomi", "Xiaomi", "23127PN0CC", "houji", "houji", "pineapple", "qcom",
                    "Xiaomi/houji/houji:14/UKQ1.230804.001/V816.0.5.0.UNCCNXM:user/release-keys",
                    "UKQ1.230804.001", "UKQ1.230804.001", "14", 34, "2024-01-01", "86123456"),
            new CatalogEntry("Redmi K70", "Redmi", "Xiaomi", "2311DRK48C", "manet", "manet", "kalama", "qcom",
                    "Redmi/manet/manet:14/UKQ1.230804.001/V816.0.3.0.UNMCNXM:user/release-keys",
                    "UKQ1.230804.001", "UKQ1.230804.001", "14", 34, "2023-12-01", "86234567"),
            new CatalogEntry("Pixel 8", "google", "Google", "Pixel 8", "shiba", "shiba", "zuma", "zuma",
                    "google/shiba/shiba:14/AP1A.240305.019.A1/11356764:user/release-keys",
                    "AP1A.240305.019.A1", "AP1A.240305.019.A1", "14", 34, "2024-03-05", "35345678"),
            new CatalogEntry("Pixel 7", "google", "Google", "Pixel 7", "panther", "panther", "gs201", "gs201",
                    "google/panther/panther:13/TQ3A.230901.001/10750268:user/release-keys",
                    "TQ3A.230901.001", "TQ3A.230901.001", "13", 33, "2023-09-05", "35456789"),
            new CatalogEntry("Samsung Galaxy S23", "samsung", "samsung", "SM-S9110", "dm1q", "dm1qxxx", "kalama", "qcom",
                    "samsung/dm1qxxx/dm1q:13/TP1A.220624.014/S9110ZCU2AWF1:user/release-keys",
                    "TP1A.220624.014", "TP1A.220624.014.S9110ZCU2AWF1", "13", 33, "2023-06-01", "35567890"),
            new CatalogEntry("Samsung Galaxy S24", "samsung", "samsung", "SM-S9210", "e1q", "e1qxxx", "pineapple", "qcom",
                    "samsung/e1qxxx/e1q:14/UP1A.231005.007/S9210ZCU1AXB5:user/release-keys",
                    "UP1A.231005.007", "UP1A.231005.007.S9210ZCU1AXB5", "14", 34, "2024-02-01", "35678901"),
            new CatalogEntry("OPPO Find X7", "OPPO", "OPPO", "PHZ110", "OP5A41", "PHZ110", "mt6989", "mt6989",
                    "OPPO/PHZ110/OP5A41:14/UKQ1.231108.001/V14.0.1:user/release-keys",
                    "UKQ1.231108.001", "PHZ110_14.0.0.801(CN01)", "14", 34, "2024-01-05", "86789012"),
            new CatalogEntry("vivo X100", "vivo", "vivo", "V2309A", "PD2309", "PD2309", "mt6989", "mt6989",
                    "vivo/PD2309/PD2309:14/UP1A.231005.007/compiler:user/release-keys",
                    "UP1A.231005.007", "PD2309_A_14.0.10.3.W10", "14", 34, "2024-01-01", "86890123"),
            new CatalogEntry("OnePlus 12", "OnePlus", "OnePlus", "PJD110", "OP595DL1", "PJD110", "pineapple", "qcom",
                    "OnePlus/PJD110/OP595DL1:14/UKQ1.230924.001/V14.0.0:user/release-keys",
                    "UKQ1.230924.001", "PJD110_14.0.0.701(CN01)", "14", 34, "2024-01-01", "86901234"),
            new CatalogEntry("HONOR Magic6", "HONOR", "HONOR", "BVL-AN00", "HNBVL", "BVL-AN00", "pineapple", "qcom",
                    "HONOR/BVL-AN00/HNBVL:14/UKQ1.230924.001/8.0.0.118:user/release-keys",
                    "UKQ1.230924.001", "BVL-AN00 8.0.0.118(C00E115R8P1)", "14", 34, "2024-01-01", "86012345"),
    };

    // MCC+MNC / operator pairs (China carriers)
    private static final String[][] OPERATORS = {
            {"46000", "China Mobile"},
            {"46001", "China Unicom"},
            {"46011", "China Telecom"},
    };

    /** Number of selectable catalog models. */
    public static int catalogSize() {
        return CATALOG.length;
    }

    /** Friendly model name shown in the picker, e.g. "Xiaomi 14". */
    public static String catalogDisplayName(int index) {
        return CATALOG[index].displayName;
    }

    /** Catalog index matching this profile, or -1 if it is not from the catalog. */
    public int catalogIndex() {
        for (int i = 0; i < CATALOG.length; i++) {
            if (CATALOG[i].device.equals(device) && CATALOG[i].model.equals(model)) {
                return i;
            }
        }
        return -1;
    }

    public static DeviceProfile generate() {
        return generate(new SecureRandom().nextInt(CATALOG.length));
    }

    public static DeviceProfile generate(int catalogIndex) {
        SecureRandom random = new SecureRandom();
        CatalogEntry entry = CATALOG[catalogIndex];
        DeviceProfile profile = new DeviceProfile();
        profile.brand = entry.brand;
        profile.manufacturer = entry.manufacturer;
        profile.model = entry.model;
        profile.device = entry.device;
        profile.product = entry.product;
        profile.board = entry.board;
        profile.hardware = entry.hardware;
        profile.fingerprint = entry.fingerprint;
        profile.buildId = entry.buildId;
        profile.display = entry.display;
        profile.release = entry.release;
        profile.sdk = entry.sdk;
        profile.securityPatch = entry.securityPatch;
        profile.tac = entry.tac;
        profile.displayName = entry.displayName;
        profile.incremental = parseIncremental(entry.fingerprint);
        applySystemVersion(profile);

        profile.androidId = randomHex(random, 16);
        profile.imei = makeImei(random, entry.tac);
        profile.imei2 = makeImei(random, entry.tac);
        String[] operator = OPERATORS[random.nextInt(OPERATORS.length)];
        profile.operatorNumeric = operator[0];
        profile.operatorName = operator[1];
        profile.imsi = operator[0] + randomDigits(random, 10);
        profile.iccid = makeIccid(random, operator[0]);
        profile.simSerial = profile.iccid;
        profile.macAddress = makeMac(random);
        profile.serial = randomAlphanumeric(random, 12);
        profile.oaid = makeUuid(random);
        profile.gaid = makeUuid(random);
        profile.bluetoothMac = makeMac(random);
        profile.bluetoothName = profile.displayModel();
        profile.wifiSsid = makeWifiSsid(random);
        profile.wifiBssid = deriveBssid(profile.macAddress);
        profile.phoneNumber = "";
        profile.simCountryIso = deriveCountryIso(profile.operatorNumeric);
        return profile;
    }

    private static String parseIncremental(String fingerprint) {
        // brand/product/device:release/buildId/incremental:type/tags
        String[] parts = fingerprint.split("[:/]");
        return parts.length > 5 ? parts[5] : "";
    }

    /**
     * Android version follows the real system: release / SDK / security
     * patch / build id come from the host device, and the fingerprint is
     * rebuilt around them so every version field stays coherent. Brand /
     * model / device identity and all randomized identifiers are untouched.
     * Must run before any Build-field spoofing in the process (host UI and
     * first guest launch both satisfy this).
     */
    public static void applySystemVersion(DeviceProfile profile) {
        profile.release = Build.VERSION.RELEASE;
        profile.sdk = Build.VERSION.SDK_INT;
        profile.securityPatch = Build.VERSION.SECURITY_PATCH;
        profile.buildId = Build.ID;
        profile.display = Build.ID;
        String incremental = profile.incremental == null || profile.incremental.isEmpty()
                ? Build.VERSION.INCREMENTAL : profile.incremental;
        profile.incremental = incremental;
        profile.fingerprint = profile.brand + "/" + profile.product + "/" + profile.device
                + ":" + profile.release + "/" + profile.buildId + "/" + incremental
                + ":user/release-keys";
    }

    public static String randomHex(SecureRandom random, int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(Character.forDigit(random.nextInt(16), 16));
        }
        return sb.toString();
    }

    public static String randomDigits(SecureRandom random, int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append((char) ('0' + random.nextInt(10)));
        }
        return sb.toString();
    }

    public static String randomAlphanumeric(SecureRandom random, int length) {
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(chars.charAt(random.nextInt(chars.length())));
        }
        return sb.toString();
    }

    /** TAC (8) + serial (6) + Luhn check digit = 15-digit IMEI. */
    public static String makeImei(SecureRandom random, String tac) {
        String prefix = (tac != null && tac.length() >= 8) ? tac.substring(0, 8) : "86123456";
        String body = prefix + randomDigits(random, 6);
        return body + luhnCheckDigit(body);
    }

    /** 89 (telecom) + 86 (China) + issuer + account + Luhn check = 20-digit ICCID. */
    public static String makeIccid(SecureRandom random, String operatorNumeric) {
        String issuer;
        if ("46001".equals(operatorNumeric)) {
            issuer = "01";
        } else if ("46011".equals(operatorNumeric)) {
            issuer = "11";
        } else {
            issuer = "00";
        }
        String body = "8986" + issuer + randomDigits(random, 13);
        return body + luhnCheckDigit(body);
    }

    private static int luhnCheckDigit(String body) {
        int sum = 0;
        boolean doubleDigit = true;
        for (int i = body.length() - 1; i >= 0; i--) {
            int digit = body.charAt(i) - '0';
            if (doubleDigit) {
                digit *= 2;
                if (digit > 9) {
                    digit -= 9;
                }
            }
            sum += digit;
            doubleDigit = !doubleDigit;
        }
        return (10 - (sum % 10)) % 10;
    }

    /** Locally administered unicast MAC, like a randomized Wi-Fi MAC. */
    public static String makeMac(SecureRandom random) {
        int[] firstOctets = {0x02, 0x06, 0x0A, 0x0E};
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("%02x", firstOctets[random.nextInt(firstOctets.length)]));
        for (int i = 0; i < 5; i++) {
            sb.append(String.format(":%02x", random.nextInt(256)));
        }
        return sb.toString();
    }

    private static final String[] WIFI_SSID_PREFIXES = {
            "TP-LINK_", "NETGEAR_", "ASUS_", "Xiaomi_", "HUAWEI-", "HomeWiFi_", "DIRECT-"
    };

    public static String makeUuid(SecureRandom random) {
        byte[] bytes = new byte[16];
        random.nextBytes(bytes);
        bytes[6] = (byte) ((bytes[6] & 0x0f) | 0x40);
        bytes[8] = (byte) ((bytes[8] & 0x3f) | 0x80);
        long msb = 0;
        long lsb = 0;
        for (int i = 0; i < 8; i++) msb = (msb << 8) | (bytes[i] & 0xffL);
        for (int i = 8; i < 16; i++) lsb = (lsb << 8) | (bytes[i] & 0xffL);
        return new UUID(msb, lsb).toString();
    }

    public static String makeWifiSsid(SecureRandom random) {
        String prefix = WIFI_SSID_PREFIXES[random.nextInt(WIFI_SSID_PREFIXES.length)];
        return prefix + randomAlphanumeric(random, 4);
    }

    public static String deriveCountryIso(String opNumeric) {
        if (opNumeric != null && opNumeric.startsWith("460")) {
            return "cn";
        }
        return "us";
    }

    private static String deriveBssid(String mac) {
        if (mac == null || mac.length() < 2) {
            return mac;
        }
        try {
            int first = Integer.parseInt(mac.substring(0, 2), 16);
            return String.format("%02x", first ^ 0x02) + mac.substring(2);
        } catch (NumberFormatException e) {
            return mac;
        }
    }

    /** Randomize hardware/SIM/network identifiers while preserving the device model fields. */
    public void randomizeIdentifiers() {
        SecureRandom random = new SecureRandom();
        String effectiveTac = (tac != null && tac.length() >= 8) ? tac : "86123456";
        androidId = randomHex(random, 16);
        imei = makeImei(random, effectiveTac);
        imei2 = makeImei(random, effectiveTac);
        String[] operator = OPERATORS[random.nextInt(OPERATORS.length)];
        operatorNumeric = operator[0];
        operatorName = operator[1];
        imsi = operator[0] + randomDigits(random, 10);
        iccid = makeIccid(random, operator[0]);
        simSerial = iccid;
        macAddress = makeMac(random);
        serial = randomAlphanumeric(random, 12);
        oaid = makeUuid(random);
        gaid = makeUuid(random);
        bluetoothMac = makeMac(random);
        if (bluetoothName == null || bluetoothName.isEmpty()) {
            bluetoothName = displayModel();
        }
        wifiSsid = makeWifiSsid(random);
        wifiBssid = deriveBssid(macAddress);
        simCountryIso = deriveCountryIso(operatorNumeric);
    }

    public DeviceProfile copy() {
        DeviceProfile copy = new DeviceProfile();
        copy.brand = brand;
        copy.manufacturer = manufacturer;
        copy.model = model;
        copy.device = device;
        copy.product = product;
        copy.board = board;
        copy.hardware = hardware;
        copy.fingerprint = fingerprint;
        copy.buildId = buildId;
        copy.display = display;
        copy.release = release;
        copy.sdk = sdk;
        copy.securityPatch = securityPatch;
        copy.tac = tac;
        copy.displayName = displayName;
        copy.incremental = incremental;
        copy.androidId = androidId;
        copy.imei = imei;
        copy.imei2 = imei2;
        copy.imsi = imsi;
        copy.iccid = iccid;
        copy.simSerial = simSerial;
        copy.macAddress = macAddress;
        copy.serial = serial;
        copy.operatorNumeric = operatorNumeric;
        copy.operatorName = operatorName;
        copy.oaid = oaid;
        copy.gaid = gaid;
        copy.bluetoothMac = bluetoothMac;
        copy.bluetoothName = bluetoothName;
        copy.wifiSsid = wifiSsid;
        copy.wifiBssid = wifiBssid;
        copy.phoneNumber = phoneNumber;
        copy.simCountryIso = simCountryIso;
        return copy;
    }

    /** BSSID companion for the Wi-Fi MAC (custom value if set, else derived). */
    public String bssid() {
        if (wifiBssid != null && !wifiBssid.isEmpty()) {
            return wifiBssid;
        }
        return deriveBssid(macAddress);
    }

    public String effectiveOaid() {
        if (oaid == null || oaid.isEmpty()) {
            oaid = makeUuid(new SecureRandom());
        }
        return oaid;
    }

    public String effectiveGaid() {
        if (gaid == null || gaid.isEmpty()) {
            gaid = makeUuid(new SecureRandom());
        }
        return gaid;
    }

    public String effectiveBluetoothMac() {
        if (bluetoothMac != null && !bluetoothMac.isEmpty()) {
            return bluetoothMac;
        }
        return macAddress != null && !macAddress.isEmpty() ? macAddress : "02:00:00:00:00:00";
    }

    public String effectiveBluetoothName() {
        if (bluetoothName != null && !bluetoothName.isEmpty()) {
            return bluetoothName;
        }
        return displayModel();
    }

    public String effectiveWifiSsid() {
        if (wifiSsid != null && !wifiSsid.isEmpty()) {
            return wifiSsid;
        }
        return "HomeWiFi_5G";
    }

    public String effectiveWifiBssid() {
        if (wifiBssid != null && !wifiBssid.isEmpty()) {
            return wifiBssid;
        }
        return deriveBssid(macAddress);
    }

    public String effectiveSimCountryIso() {
        if (simCountryIso != null && !simCountryIso.isEmpty()) {
            return simCountryIso;
        }
        return deriveCountryIso(operatorNumeric);
    }

    public String displayModel() {
        return displayName != null && !displayName.isEmpty()
                ? displayName : (manufacturer == null ? "" : manufacturer) + " " + (model == null ? "" : model);
    }

    /** System properties guest native code should see for this profile. */
    public Map<String, String> systemProperties() {
        Map<String, String> props = new LinkedHashMap<>();
        props.put("ro.product.brand", brand);
        props.put("ro.product.manufacturer", manufacturer);
        props.put("ro.product.model", model);
        props.put("ro.product.device", device);
        props.put("ro.product.name", product);
        props.put("ro.product.board", board);
        props.put("ro.hardware", hardware);
        props.put("ro.boot.hardware", hardware);
        props.put("ro.build.fingerprint", fingerprint);
        props.put("ro.build.id", buildId);
        props.put("ro.build.display.id", display);
        props.put("ro.build.version.release", release);
        props.put("ro.build.version.sdk", String.valueOf(sdk));
        props.put("ro.build.version.security_patch", securityPatch);
        if (incremental != null && !incremental.isEmpty()) {
            props.put("ro.build.version.incremental", incremental);
        }
        props.put("ro.serialno", serial);
        props.put("ro.boot.serialno", serial);
        // Partition-scoped variants apps commonly read directly
        for (String partition : new String[]{"system", "vendor", "odm", "product"}) {
            props.put("ro.product." + partition + ".brand", brand);
            props.put("ro.product." + partition + ".manufacturer", manufacturer);
            props.put("ro.product." + partition + ".model", model);
            props.put("ro.product." + partition + ".device", device);
            props.put("ro.product." + partition + ".name", product);
            props.put("ro." + partition + ".build.fingerprint", fingerprint);
            if (incremental != null && !incremental.isEmpty()) {
                props.put("ro." + partition + ".build.version.incremental", incremental);
            }
        }
        for (String extraPartition : new String[]{"system_ext", "bootimage", "vendor_dlkm"}) {
            props.put("ro." + extraPartition + ".build.fingerprint", fingerprint);
            if (incremental != null && !incremental.isEmpty()) {
                props.put("ro." + extraPartition + ".build.version.incremental", incremental);
            }
        }
        props.put("ro.build.type", "user");
        props.put("ro.build.tags", "release-keys");
        props.put("ro.kernel.qemu", "0");
        props.put("ro.boot.qemu", "0");
        return props;
    }

    private static String nonNull(String value) {
        return value == null ? "" : value;
    }

    public Properties toProperties() {
        Properties p = new Properties();
        p.setProperty("brand", nonNull(brand));
        p.setProperty("manufacturer", nonNull(manufacturer));
        p.setProperty("model", nonNull(model));
        p.setProperty("device", nonNull(device));
        p.setProperty("product", nonNull(product));
        p.setProperty("board", nonNull(board));
        p.setProperty("hardware", nonNull(hardware));
        p.setProperty("fingerprint", nonNull(fingerprint));
        p.setProperty("buildId", nonNull(buildId));
        p.setProperty("display", nonNull(display));
        p.setProperty("release", nonNull(release));
        p.setProperty("sdk", String.valueOf(sdk));
        p.setProperty("securityPatch", nonNull(securityPatch));
        p.setProperty("tac", nonNull(tac));
        p.setProperty("displayName", nonNull(displayName));
        p.setProperty("incremental", nonNull(incremental));
        p.setProperty("androidId", nonNull(androidId));
        p.setProperty("imei", nonNull(imei));
        p.setProperty("imei2", nonNull(imei2));
        p.setProperty("imsi", nonNull(imsi));
        p.setProperty("iccid", nonNull(iccid));
        p.setProperty("simSerial", nonNull(simSerial));
        p.setProperty("macAddress", nonNull(macAddress));
        p.setProperty("serial", nonNull(serial));
        p.setProperty("operatorNumeric", nonNull(operatorNumeric));
        p.setProperty("operatorName", nonNull(operatorName));
        p.setProperty("oaid", nonNull(oaid));
        p.setProperty("gaid", nonNull(gaid));
        p.setProperty("bluetoothMac", nonNull(bluetoothMac));
        p.setProperty("bluetoothName", nonNull(bluetoothName));
        p.setProperty("wifiSsid", nonNull(wifiSsid));
        p.setProperty("wifiBssid", nonNull(wifiBssid));
        p.setProperty("phoneNumber", nonNull(phoneNumber));
        p.setProperty("simCountryIso", nonNull(simCountryIso));
        return p;
    }

    public static DeviceProfile fromProperties(Properties p) {
        String[] required = {"brand", "model", "device", "fingerprint", "androidId", "imei", "imsi", "macAddress"};
        for (String key : required) {
            String value = p.getProperty(key);
            if (value == null || value.isEmpty()) {
                return null;
            }
        }
        DeviceProfile profile = new DeviceProfile();
        profile.brand = p.getProperty("brand");
        profile.manufacturer = p.getProperty("manufacturer", profile.brand);
        profile.model = p.getProperty("model");
        profile.device = p.getProperty("device");
        profile.product = p.getProperty("product", profile.device);
        profile.board = p.getProperty("board", "");
        profile.hardware = p.getProperty("hardware", "qcom");
        profile.fingerprint = p.getProperty("fingerprint");
        profile.buildId = p.getProperty("buildId", "");
        profile.display = p.getProperty("display", profile.buildId);
        profile.release = p.getProperty("release", "14");
        try {
            profile.sdk = Integer.parseInt(p.getProperty("sdk", "34"));
        } catch (NumberFormatException e) {
            profile.sdk = 34;
        }
        profile.securityPatch = p.getProperty("securityPatch", "");
        profile.tac = p.getProperty("tac", "");
        profile.displayName = p.getProperty("displayName", "");
        profile.incremental = p.getProperty("incremental", parseIncremental(profile.fingerprint));
        if (profile.displayName.isEmpty()) {
            int index = profile.catalogIndex();
            if (index >= 0) {
                profile.displayName = CATALOG[index].displayName;
            }
        }
        profile.androidId = p.getProperty("androidId");
        profile.imei = p.getProperty("imei");
        profile.imei2 = p.getProperty("imei2", profile.imei);
        profile.imsi = p.getProperty("imsi");
        profile.iccid = p.getProperty("iccid", "");
        profile.simSerial = p.getProperty("simSerial", profile.iccid);
        profile.macAddress = p.getProperty("macAddress");
        profile.serial = p.getProperty("serial", "");
        profile.operatorNumeric = p.getProperty("operatorNumeric", "46000");
        profile.operatorName = p.getProperty("operatorName", "");

        // Deterministic backfill for profiles saved before OAID/GAID/wireless fields existed
        // so IDs remain stable across launches even before re-saving.
        profile.oaid = p.getProperty("oaid", "");
        if (profile.oaid.isEmpty()) {
            profile.oaid = UUID.nameUUIDFromBytes(("oaid:" + profile.androidId + ":" + profile.imei).getBytes()).toString();
        }
        profile.gaid = p.getProperty("gaid", "");
        if (profile.gaid.isEmpty()) {
            profile.gaid = UUID.nameUUIDFromBytes(("gaid:" + profile.androidId + ":" + profile.imsi).getBytes()).toString();
        }
        profile.bluetoothMac = p.getProperty("bluetoothMac", "");
        if (profile.bluetoothMac.isEmpty()) {
            profile.bluetoothMac = deriveBssid(profile.macAddress);
        }
        profile.bluetoothName = p.getProperty("bluetoothName", "");
        if (profile.bluetoothName.isEmpty()) {
            profile.bluetoothName = profile.displayModel();
        }
        profile.wifiSsid = p.getProperty("wifiSsid", "");
        if (profile.wifiSsid.isEmpty()) {
            String suffix = profile.androidId.length() >= 4
                    ? profile.androidId.substring(0, 4).toUpperCase(java.util.Locale.ROOT)
                    : "5G01";
            profile.wifiSsid = "TP-LINK_" + suffix;
        }
        profile.wifiBssid = p.getProperty("wifiBssid", "");
        if (profile.wifiBssid.isEmpty()) {
            profile.wifiBssid = deriveBssid(profile.macAddress);
        }
        profile.phoneNumber = p.getProperty("phoneNumber", "");
        profile.simCountryIso = p.getProperty("simCountryIso", "");
        if (profile.simCountryIso.isEmpty()) {
            profile.simCountryIso = deriveCountryIso(profile.operatorNumeric);
        }
        return profile;
    }
}
