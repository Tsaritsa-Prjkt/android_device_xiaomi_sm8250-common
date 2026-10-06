/*
 * Copyright (C) 2023-2026 The LineageOS Project
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.display;

import android.content.Context;
import android.database.ContentObserver;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Handler;
import android.os.SystemProperties;
import android.os.UserHandle;
import android.provider.Settings;
import android.util.Log;

public class SunlightController {
    private static final String TAG = "SunlightController";
    private static final String SUPPORT_PROP = "ro.vendor.display.sunlight.enable";

    public static final String KEY_SUNLIGHT_MODE = "sunlight_mode";
    private static final int LUX_TRIGGER = 12000;
    private static final int LUX_EXIT = 5000;
    private static final long EXIT_DEBOUNCE_MS = 3000;
    private static final int SUNLIGHT_ON = 23;
    private static final int SUNLIGHT_OFF = 0;
    private static final long HAL_RETRY_MS = 1000;
    private static final int MAX_HAL_RETRIES = 3;

    private final Context mContext;
    private final Handler mHandler;
    private final SensorManager mSensorManager;
    private final Sensor mLightSensor;
    private final ContentObserver mSettingObserver;

    private boolean mLightSensorRegistered;
    // Keep the requested state separate from the last successful HAL command.
    private boolean mRequestedMode;
    private boolean mInSunlightMode;
    private boolean mScreenOn;
    private boolean mIsDozing;
    private boolean mDestroyed;
    private float mLastLux = -1.0f;
    private int mHalRetryCount;

    public static boolean isSupported(Context context) {
        if (context == null || !SystemProperties.getBoolean(SUPPORT_PROP, false)) {
            return false;
        }
        final SensorManager sensorManager = context.getSystemService(SensorManager.class);
        return sensorManager != null && sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT) != null;
    }

    public static boolean isEnabled(Context context) {
        return Settings.System.getIntForUser(context.getContentResolver(),
                KEY_SUNLIGHT_MODE, 0, UserHandle.USER_CURRENT) != 0;
    }

    public static boolean isAutoBrightnessEnabled(Context context) {
        return Settings.System.getIntForUser(context.getContentResolver(),
                Settings.System.SCREEN_BRIGHTNESS_MODE, 0, UserHandle.USER_CURRENT)
                == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC;
    }

    private final Runnable mExitSunlightRunnable = this::exitSunlightMode;
    private final Runnable mHalRetryRunnable = this::applySunlightMode;

    private final SensorEventListener mLightSensorListener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            if (mDestroyed || !mLightSensorRegistered || event.values.length == 0) {
                return;
            }
            final float lux = event.values[0];
            if (!Float.isFinite(lux) || lux < 0) {
                return;
            }
            mLastLux = lux;

            if (lux >= LUX_TRIGGER) {
                mHandler.removeCallbacks(mExitSunlightRunnable);
                requestSunlightMode(true);
            } else if (lux < LUX_EXIT) {
                if (mRequestedMode && !mHandler.hasCallbacks(mExitSunlightRunnable)) {
                    mHandler.postDelayed(mExitSunlightRunnable, EXIT_DEBOUNCE_MS);
                }
            } else {
                // Keep the current mode within the hysteresis band.
                mHandler.removeCallbacks(mExitSunlightRunnable);
            }
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {}
    };

    public SunlightController(Context context, Handler handler) {
        mContext = context;
        mHandler = handler;

        mSensorManager = SystemProperties.getBoolean(SUPPORT_PROP, false)
                ? context.getSystemService(SensorManager.class) : null;
        mLightSensor = mSensorManager != null
                ? mSensorManager.getDefaultSensor(Sensor.TYPE_LIGHT) : null;

        if (mLightSensor == null) {
            mSettingObserver = null;
            return;
        }

        mSettingObserver = new ContentObserver(mHandler) {
            @Override
            public void onChange(boolean selfChange, Uri uri) {
                update();
            }
        };
        mContext.getContentResolver().registerContentObserver(
                Settings.System.getUriFor(KEY_SUNLIGHT_MODE),
                false, mSettingObserver, UserHandle.USER_CURRENT);
        mContext.getContentResolver().registerContentObserver(
                Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS_MODE),
                false, mSettingObserver, UserHandle.USER_CURRENT);
    }

    public void onScreenStateChanged(boolean screenOn, boolean isDozing) {
        mScreenOn = screenOn;
        mIsDozing = isDozing;
        update();
    }

    public void update() {
        if (mDestroyed || mLightSensor == null) {
            return;
        }

        final boolean shouldMonitor = mScreenOn && !mIsDozing && isEnabled(mContext)
                && !isAutoBrightnessEnabled(mContext);
        if (shouldMonitor) {
            if (!mLightSensorRegistered) {
                mLastLux = -1.0f;
                mLightSensorRegistered = mSensorManager.registerListener(
                        mLightSensorListener, mLightSensor, SensorManager.SENSOR_DELAY_NORMAL,
                        mHandler);
                if (!mLightSensorRegistered) {
                    Log.w(TAG, "Failed to register light sensor listener");
                }
            }
        } else {
            stopMonitoring();
            requestSunlightMode(false);
        }
    }

    private void stopMonitoring() {
        mHandler.removeCallbacks(mExitSunlightRunnable);
        if (mLightSensorRegistered) {
            mLightSensorRegistered = false;
            mSensorManager.unregisterListener(mLightSensorListener);
        }
        mLastLux = -1.0f;
    }

    private void exitSunlightMode() {
        if (!mDestroyed && mLightSensorRegistered && mLastLux >= 0 && mLastLux < LUX_EXIT) {
            requestSunlightMode(false);
        }
    }

    private void requestSunlightMode(boolean enabled) {
        if (mRequestedMode != enabled) {
            mRequestedMode = enabled;
            mHalRetryCount = 0;
            mHandler.removeCallbacks(mHalRetryRunnable);
        }
        if (!mHandler.hasCallbacks(mHalRetryRunnable)) {
            applySunlightMode();
        }
    }

    private void applySunlightMode() {
        if (mDestroyed || mInSunlightMode == mRequestedMode) {
            return;
        }
        final int mode = mRequestedMode ? SUNLIGHT_ON : SUNLIGHT_OFF;
        if (DfWrapper.setDisplayFeature(DfWrapper.FEATURE_SUNLIGHT_SCREEN, mode, 0)) {
            mInSunlightMode = mRequestedMode;
            mHalRetryCount = 0;
            Log.d(TAG, "Sunlight mode " + (mInSunlightMode ? "enabled" : "disabled"));
        } else if (mHalRetryCount < MAX_HAL_RETRIES) {
            mHalRetryCount++;
            mHandler.postDelayed(mHalRetryRunnable, HAL_RETRY_MS);
        } else {
            Log.w(TAG, "Failed to apply sunlight mode " + mode);
        }
    }

    public float getLastLux() {
        return mLastLux;
    }

    public void onDestroy() {
        mDestroyed = true;
        stopMonitoring();
        mHandler.removeCallbacks(mHalRetryRunnable);
        if (mInSunlightMode) {
            if (DfWrapper.setDisplayFeature(DfWrapper.FEATURE_SUNLIGHT_SCREEN, SUNLIGHT_OFF, 0)) {
                mInSunlightMode = false;
            } else {
                Log.w(TAG, "Failed to disable sunlight mode on destroy");
            }
        }
        mRequestedMode = false;
        if (mSettingObserver != null) {
            mContext.getContentResolver().unregisterContentObserver(mSettingObserver);
        }
    }
}
