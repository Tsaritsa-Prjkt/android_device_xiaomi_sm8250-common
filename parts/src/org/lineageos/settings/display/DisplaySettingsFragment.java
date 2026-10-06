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

import android.os.Bundle;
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
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        if (TrueToneController.KEY_TRUE_TONE.equals(preference.getKey())) {
            boolean enabled = (boolean) newValue;
            Settings.System.putIntForUser(getContext().getContentResolver(),
                    TrueToneController.KEY_TRUE_TONE, enabled ? 1 : 0,
                    UserHandle.USER_CURRENT);
            DfWrapper.setDisplayFeature(DfWrapper.FEATURE_TRUE_TONE, enabled ? 1 : 0, 0);
            return true;
        }
        return false;
    }
}
