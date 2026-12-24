package com.aiyakuaile.clonespace.engine.core.system.location;

import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.AtomicFile;
import android.util.SparseArray;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import black.android.location.BRILocationListener;
import black.android.location.BRILocationListenerStub;
import com.aiyakuaile.clonespace.engine.CloneSpaceCore;
import com.aiyakuaile.clonespace.engine.core.env.BEnvironment;
import com.aiyakuaile.clonespace.engine.core.policy.AppPolicyManager;
import com.aiyakuaile.clonespace.engine.core.system.ISystemService;
import com.aiyakuaile.clonespace.engine.entity.location.BCell;
import com.aiyakuaile.clonespace.engine.entity.location.BLocation;
import com.aiyakuaile.clonespace.engine.entity.location.BLocationConfig;
import com.aiyakuaile.clonespace.engine.fake.frameworks.BLocationManager;
import com.aiyakuaile.clonespace.engine.utils.CloseUtils;
import com.aiyakuaile.clonespace.engine.utils.FileUtils;
import com.aiyakuaile.clonespace.engine.utils.Slog;


public class BLocationManagerService extends IBLocationManagerService.Stub implements ISystemService {
    public static final String TAG = "BLocationManagerService";

    private static final double METERS_PER_LAT_DEG = 111_320.0;
    private static final float SPEED_WALK_MPS = 1.4f;
    private static final float SPEED_DRIVE_MPS = 11.0f;

    private static final BLocationManagerService sService = new BLocationManagerService();
    private final SparseArray<HashMap<String, BLocationConfig>> mLocationConfigs = new SparseArray<>();
    private final BLocationConfig mGlobalConfig = new BLocationConfig();
    private final Map<IBinder, LocationRecord> mLocationListeners = new ConcurrentHashMap<>();
    private final Map<String, MotionState> mMotionStates = new HashMap<>();
    private final java.util.Random mRandom = new java.util.Random();
    private final Executor mThreadPool = Executors.newCachedThreadPool();

    private static final class MotionState {
        double baseLat;
        double baseLon;
        int lastMode;
        double offsetNorthMeters;
        double offsetEastMeters;
        double headingRad;
        long lastTickMs;
    }

    public static BLocationManagerService get() {
        return sService;
    }

    private BLocationConfig getOrCreateConfig(int userId, String pkg) {
        synchronized (mLocationConfigs) {
            HashMap<String, BLocationConfig> pkgs = mLocationConfigs.get(userId);
            if (pkgs == null) {
                pkgs = new HashMap<>();
                mLocationConfigs.put(userId, pkgs);
            }
            BLocationConfig config = pkgs.get(pkg);
            if (config == null) {
                config = new BLocationConfig();
                config.pattern = BLocationManager.CLOSE_MODE;
                pkgs.put(pkg, config);
            }
            return config;
        }
    }

    // Virtual location is per clone app: config keyed by userId+package,
    // resolved against the guest's own package. No space-wide override.
    public int getPattern(int userId, String pkg) {
        synchronized (mLocationConfigs) {
            return getOrCreateConfig(userId, pkg).pattern;
        }
    }

    @Override
    public void setPattern(int userId, String pkg, int pattern) {
        synchronized (mLocationConfigs) {
            getOrCreateConfig(userId, pkg).pattern = pattern;
            save();
        }
    }

    @Override
    public void setCell(int userId, String pkg, BCell cell) {
        synchronized (mLocationConfigs) {
            getOrCreateConfig(userId, pkg).cell = cell;
            save();
        }
    }

    @Override
    public void setAllCell(int userId, String pkg, List<BCell> cells) {
        synchronized (mLocationConfigs) {
            getOrCreateConfig(userId, pkg).allCell = cells;
            save();
        }
    }

    @Override
    public void setNeighboringCell(int userId, String pkg, List<BCell> cells) {
        synchronized (mLocationConfigs) {
            getOrCreateConfig(userId, pkg).allCell = cells;
            save();
        }
    }

    @Override
    public List<BCell> getNeighboringCell(int userId, String pkg) {
        synchronized (mLocationConfigs) {
            return getOrCreateConfig(userId, pkg).allCell;
        }
    }

    @Override
    public void setGlobalCell(BCell cell) {
        synchronized (mGlobalConfig) {
            mGlobalConfig.cell = cell;
            save();
        }
    }

    @Override
    public void setGlobalAllCell(List<BCell> cells) {
        synchronized (mGlobalConfig) {
            mGlobalConfig.allCell = cells;
            save();
        }
    }

    @Override
    public void setGlobalNeighboringCell(List<BCell> cells) {
        synchronized (mGlobalConfig) {
            mGlobalConfig.neighboringCellInfo = cells;
            save();
        }
    }

    @Override
    public List<BCell> getGlobalNeighboringCell() {
        synchronized (mGlobalConfig) {
            return mGlobalConfig.neighboringCellInfo;
        }
    }

    @Override
    public BCell getCell(int userId, String pkg) {
        BLocationConfig config = getOrCreateConfig(userId, pkg);
        switch (config.pattern) {
            case BLocationManager.OWN_MODE:
                // Enabled for this app: never leak the real cell.
                return null;
            case BLocationManager.GLOBAL_MODE:
                return mGlobalConfig.cell;
            case BLocationManager.CLOSE_MODE:
            default:
                return null;
        }
    }

    @Override
    public List<BCell> getAllCell(int userId, String pkg) {
        BLocationConfig config = getOrCreateConfig(userId, pkg);
        switch (config.pattern) {
            case BLocationManager.OWN_MODE:
                return new java.util.ArrayList<>();
            case BLocationManager.GLOBAL_MODE:
                return mGlobalConfig.allCell;
            case BLocationManager.CLOSE_MODE:
            default:
                return null;
        }
    }

    @Override
    public void setLocation(int userId, String pkg, BLocation location) {
        synchronized (mLocationConfigs) {
            getOrCreateConfig(userId, pkg).location = location;
            save();
        }
    }

    @Override
    public BLocation getLocation(int userId, String pkg) {
        BLocationConfig config = getOrCreateConfig(userId, pkg);
        BLocation base;
        switch (config.pattern) {
            case BLocationManager.OWN_MODE:
                base = config.location;
                break;
            case BLocationManager.GLOBAL_MODE:
                base = mGlobalConfig.location;
                break;
            case BLocationManager.CLOSE_MODE:
            default:
                return null;
        }
        if (base == null || base.isEmpty()) {
            return base;
        }
        return applyMotionAndJitter(userId, pkg, base);
    }

    private BLocation applyMotionAndJitter(int userId, String pkg, BLocation base) {
        int moveMode = AppPolicyManager.getLocationMoveMode(userId, pkg);
        float radiusMeters = AppPolicyManager.getLocationRadiusMeters(userId, pkg);
        if (moveMode == AppPolicyManager.MOVE_STATIC && radiusMeters <= 0f) {
            return base;
        }

        double northMeters = 0.0;
        double eastMeters = 0.0;
        float speed = 0f;
        float bearing = 0f;
        float accuracy = radiusMeters > 0f ? Math.max(10f, Math.min(35f, radiusMeters * 0.25f)) : 12f;

        if (moveMode != AppPolicyManager.MOVE_STATIC) {
            String key = userId + ":" + pkg;
            long now = System.currentTimeMillis();
            synchronized (mMotionStates) {
                MotionState state = mMotionStates.get(key);
                if (state == null
                        || Double.compare(state.baseLat, base.getLatitude()) != 0
                        || Double.compare(state.baseLon, base.getLongitude()) != 0
                        || state.lastMode != moveMode) {
                    state = new MotionState();
                    state.baseLat = base.getLatitude();
                    state.baseLon = base.getLongitude();
                    state.lastMode = moveMode;
                    state.headingRad = mRandom.nextDouble() * Math.PI * 2.0;
                    state.lastTickMs = now;
                    mMotionStates.put(key, state);
                }
                double dtSec = Math.min(10.0, Math.max(0.0, (now - state.lastTickMs) / 1000.0));
                state.lastTickMs = now;

                float targetSpeed = (moveMode == AppPolicyManager.MOVE_DRIVE) ? SPEED_DRIVE_MPS : SPEED_WALK_MPS;
                speed = targetSpeed * (0.85f + mRandom.nextFloat() * 0.3f);
                if (dtSec > 0.05) {
                    // Gentle natural meandering turn
                    state.headingRad += (mRandom.nextDouble() - 0.5) * Math.toRadians(24.0);
                    double step = speed * dtSec;
                    state.offsetNorthMeters += Math.cos(state.headingRad) * step;
                    state.offsetEastMeters += Math.sin(state.headingRad) * step;

                    double maxBound = radiusMeters > 0f ? radiusMeters : (moveMode == AppPolicyManager.MOVE_DRIVE ? 1200.0 : 300.0);
                    double dist = Math.hypot(state.offsetNorthMeters, state.offsetEastMeters);
                    if (dist > maxBound) {
                        // Gently steer back toward the anchor pin
                        state.headingRad = Math.atan2(-state.offsetEastMeters, -state.offsetNorthMeters)
                                + (mRandom.nextDouble() - 0.5) * Math.toRadians(35.0);
                        double clampScale = maxBound / dist;
                        state.offsetNorthMeters *= clampScale;
                        state.offsetEastMeters *= clampScale;
                    }
                }
                northMeters = state.offsetNorthMeters;
                eastMeters = state.offsetEastMeters;
                double deg = Math.toDegrees(state.headingRad) % 360.0;
                if (deg < 0) deg += 360.0;
                bearing = (float) deg;
            }
            if (radiusMeters > 0f) {
                double microJitter = Math.min(4.0, radiusMeters * 0.1);
                double angle = mRandom.nextDouble() * Math.PI * 2.0;
                double r = Math.sqrt(mRandom.nextDouble()) * microJitter;
                northMeters += Math.cos(angle) * r;
                eastMeters += Math.sin(angle) * r;
            }
        } else {
            // Static with random radius jitter
            double angle = mRandom.nextDouble() * Math.PI * 2.0;
            double r = Math.sqrt(mRandom.nextDouble()) * radiusMeters;
            northMeters = Math.cos(angle) * r;
            eastMeters = Math.sin(angle) * r;
        }

        double cosLat = Math.max(0.01, Math.cos(Math.toRadians(base.getLatitude())));
        double newLat = Math.max(-89.999, Math.min(89.999, base.getLatitude() + (northMeters / METERS_PER_LAT_DEG)));
        double newLon = base.getLongitude() + (eastMeters / (METERS_PER_LAT_DEG * cosLat));
        if (newLon > 180.0) newLon -= 360.0;
        if (newLon < -180.0) newLon += 360.0;
        return new BLocation(newLat, newLon, base.getAltitude(), speed, bearing, accuracy);
    }

    @Override
    public void setGlobalLocation(BLocation location) {
        synchronized (mGlobalConfig) {
            mGlobalConfig.location = location;
            save();
        }
    }

    @Override
    public BLocation getGlobalLocation() {
        synchronized (mGlobalConfig) {
            return mGlobalConfig.location;
        }
    }

    @Override
    public void requestLocationUpdates(IBinder listener, String packageName, int userId) throws RemoteException {
        if (listener == null || !listener.pingBinder()) {
            return;
        }
        LocationRecord record = new LocationRecord(packageName, userId);
        if (mLocationListeners.putIfAbsent(listener, record) != null) {
            return;
        }
        try {
            listener.linkToDeath(new DeathRecipient() {
                @Override
                public void binderDied() {
                    try {
                        listener.unlinkToDeath(this, 0);
                    } catch (Throwable ignored) {
                    }
                    mLocationListeners.remove(listener);
                }
            }, 0);
        } catch (RemoteException e) {
            mLocationListeners.remove(listener);
            throw e;
        }
        addTask(listener);
    }

    @Override
    public void removeUpdates(IBinder listener) throws RemoteException {
        if (listener == null || !listener.pingBinder()) {
            return;
        }
        mLocationListeners.remove(listener);
    }

    private void addTask(IBinder locationListener) {
        mThreadPool.execute(() -> {
            BLocation lastLocation = null;
            long lastSent = 0;
            while (locationListener.pingBinder()
                    && mLocationListeners.containsKey(locationListener)) {
                LocationRecord locationRecord = mLocationListeners.get(locationListener);
                if (locationRecord == null) break;
                int moveMode = AppPolicyManager.getLocationMoveMode(locationRecord.userId, locationRecord.packageName);
                float radius = AppPolicyManager.getLocationRadiusMeters(locationRecord.userId, locationRecord.packageName);
                long minIntervalMs = (moveMode != AppPolicyManager.MOVE_STATIC || radius > 0f) ? 1000L : 3000L;
                long now = System.currentTimeMillis();
                if (lastLocation == null || now - lastSent >= minIntervalMs) {
                    BLocation location = getLocation(locationRecord.userId, locationRecord.packageName);
                    if (location != null
                            && (!location.equals(lastLocation) || now - lastSent >= minIntervalMs)) {
                        lastLocation = location;
                        lastSent = now;
                        IInterface iInterface = BRILocationListenerStub.get().asInterface(locationListener);
                        CloneSpaceCore.get().getHandler().post(
                                () -> BRILocationListener.get(iInterface)
                                        .onLocationChanged(location.convert2SystemLocation()));
                    }
                }
                try {
                    Thread.sleep(500);
                } catch (InterruptedException ignored) {
                    break;
                }
            }
            mLocationListeners.remove(locationListener);
        });
    }

    public void save() {
        synchronized (mGlobalConfig) {
            synchronized (mLocationConfigs) {
                Parcel parcel = Parcel.obtain();
                AtomicFile atomicFile = new AtomicFile(BEnvironment.getFakeLocationConf());
                FileOutputStream fileOutputStream = null;
                try {
                    mGlobalConfig.writeToParcel(parcel, 0);

                    parcel.writeInt(mLocationConfigs.size());
                    for (int i = 0; i < mLocationConfigs.size(); i++) {
                        int tmpUserId = mLocationConfigs.keyAt(i);
                        HashMap<String, BLocationConfig> configArrayMap = mLocationConfigs.valueAt(i);
                        parcel.writeInt(tmpUserId);
                        parcel.writeMap(configArrayMap);
                    }
                    parcel.setDataPosition(0);
                    fileOutputStream = atomicFile.startWrite();
                    FileUtils.writeParcelToOutput(parcel, fileOutputStream);
                    atomicFile.finishWrite(fileOutputStream);
                } catch (Throwable e) {
                    e.printStackTrace();
                    atomicFile.failWrite(fileOutputStream);
                } finally {
                    parcel.recycle();
                    CloseUtils.close(fileOutputStream);
                }
            }
        }
    }

    public void loadConfig() {
        Parcel parcel = Parcel.obtain();
        InputStream is = null;
        try {
            File fakeLocationConf = BEnvironment.getFakeLocationConf();
            if (!fakeLocationConf.exists()) {
                return;
            }
            is = new FileInputStream(BEnvironment.getFakeLocationConf());
            byte[] bytes = FileUtils.toByteArray(is);
            parcel.unmarshall(bytes, 0, bytes.length);
            parcel.setDataPosition(0);

            synchronized (mGlobalConfig) {
                mGlobalConfig.refresh(parcel);
            }

            synchronized (mLocationConfigs) {
                mLocationConfigs.clear();
                int size = parcel.readInt();
                for (int i = 0; i < size; i++) {
                    int userId = parcel.readInt();
                    HashMap<String, BLocationConfig> configArrayMap = parcel.readHashMap(BLocationConfig.class.getClassLoader());
                    if (configArrayMap != null) {
                        // Drop the legacy per-space entry; location is
                        // per clone app now (testing phase, no migration).
                        configArrayMap.remove("__clonespace_space__");
                        mLocationConfigs.put(userId, configArrayMap);
                    }
                    Slog.d(TAG, "load userId: " + userId + ", config: " + configArrayMap);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
            Slog.d(TAG, "bad config");
            FileUtils.deleteDir(BEnvironment.getFakeLocationConf());
        } finally {
            parcel.recycle();
            CloseUtils.close(is);
        }
    }

    @Override
    public BLocation getSavedLocation(int userId, String pkg) {
        synchronized (mLocationConfigs) {
            return getOrCreateConfig(userId, pkg).location;
        }
    }

    @Override
    public void clearConfig(int userId, String pkg) {
        synchronized (mMotionStates) {
            mMotionStates.remove(userId + ":" + pkg);
        }
        synchronized (mLocationConfigs) {
            HashMap<String, BLocationConfig> pkgs = mLocationConfigs.get(userId);
            if (pkgs != null && pkgs.remove(pkg) != null) {
                save();
            }
        }
    }

    @Override
    public void clearUserConfigs(int userId) {
        String prefix = userId + ":";
        synchronized (mMotionStates) {
            mMotionStates.keySet().removeIf(k -> k.startsWith(prefix));
        }
        synchronized (mLocationConfigs) {
            if (mLocationConfigs.get(userId) != null) {
                mLocationConfigs.remove(userId);
                save();
            }
        }
    }

    @Override
    public void systemReady() {
        loadConfig();
        for (IBinder iBinder : mLocationListeners.keySet()) {
            addTask(iBinder);
        }
    }
}
