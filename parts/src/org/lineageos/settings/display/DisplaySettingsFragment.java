/*
 * Copyright (C) 2018 The LineageOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.lineageos.settings.display;

import android.content.ContentResolver;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.provider.Settings;

import androidx.preference.Preference;
import androidx.preference.Preference.OnPreferenceChangeListener;
import androidx.preference.PreferenceFragment;
import androidx.preference.TwoStatePreference;

import org.lineageos.settings.R;

public class DisplaySettingsFragment extends PreferenceFragment implements
        OnPreferenceChangeListener {

    private TwoStatePreference mTrueTonePreference;
    private TwoStatePreference mSunlightModePreference;

    private final ContentObserver mSunlightSettingsObserver = new ContentObserver(
            new Handler(Looper.getMainLooper())) {
        @Override
        public void onChange(boolean selfChange, Uri uri) {
            refreshSunlightPreference();
        }
    };

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.display_settings, rootKey);

        mTrueTonePreference = findPreference(TrueToneController.KEY_TRUE_TONE);
        if (mTrueTonePreference != null) {
            if (TrueToneController.isSupported(getContext())) {
                mTrueTonePreference.setChecked(Settings.System.getIntForUser(
                        getContext().getContentResolver(), TrueToneController.KEY_TRUE_TONE,
                        0, UserHandle.USER_CURRENT) != 0);
                mTrueTonePreference.setOnPreferenceChangeListener(this);
            } else {
                getPreferenceScreen().removePreference(mTrueTonePreference);
            }
        }

        mSunlightModePreference = findPreference(SunlightController.KEY_SUNLIGHT_MODE);
        if (mSunlightModePreference != null) {
            if (SunlightController.isSupported(getContext())) {
                mSunlightModePreference.setOnPreferenceChangeListener(this);
                refreshSunlightPreference();
            } else {
                getPreferenceScreen().removePreference(mSunlightModePreference);
                mSunlightModePreference = null;
            }
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        if (mSunlightModePreference != null) {
            final ContentResolver resolver = getContext().getContentResolver();
            resolver.registerContentObserver(
                    Settings.System.getUriFor(SunlightController.KEY_SUNLIGHT_MODE),
                    false, mSunlightSettingsObserver, UserHandle.USER_CURRENT);
            resolver.registerContentObserver(
                    Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS_MODE),
                    false, mSunlightSettingsObserver, UserHandle.USER_CURRENT);
            refreshSunlightPreference();
        }
    }

    @Override
    public void onStop() {
        if (mSunlightModePreference != null) {
            getContext().getContentResolver().unregisterContentObserver(mSunlightSettingsObserver);
        }
        super.onStop();
    }

    private void refreshSunlightPreference() {
        if (mSunlightModePreference == null || getContext() == null) {
            return;
        }
        mSunlightModePreference.setChecked(SunlightController.isEnabled(getContext()));
        mSunlightModePreference.setEnabled(
                !SunlightController.isAutoBrightnessEnabled(getContext()));
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        if (TrueToneController.KEY_TRUE_TONE.equals(preference.getKey())) {
            boolean enabled = (boolean) newValue;
            Settings.System.putIntForUser(getContext().getContentResolver(),
                    TrueToneController.KEY_TRUE_TONE, enabled ? 1 : 0,
                    UserHandle.USER_CURRENT);
            return true;
        }
        if (SunlightController.KEY_SUNLIGHT_MODE.equals(preference.getKey())) {
            if (SunlightController.isAutoBrightnessEnabled(getContext())) {
                return false;
            }
            boolean enabled = (boolean) newValue;
            return Settings.System.putIntForUser(getContext().getContentResolver(),
                    SunlightController.KEY_SUNLIGHT_MODE, enabled ? 1 : 0,
                    UserHandle.USER_CURRENT);
        }
        return false;
    }
}
