// SPDX-License-Identifier: Apache-2.0

package org.lineageos.settings.poweroffalarm;

import android.content.Context;
import android.os.Bundle;
import android.widget.Toast;

import androidx.preference.SwitchPreferenceCompat;

import com.android.settingslib.widget.SettingsBasePreferenceFragment;

import org.lineageos.settings.R;

public class PowerOffAlarmSettingsFragment extends SettingsBasePreferenceFragment {

    private SwitchPreferenceCompat mPowerOffAlarmPreference;

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.power_off_alarm_settings, rootKey);

        mPowerOffAlarmPreference = findPreference(PowerOffAlarmUtils.PREF_POWER_OFF_ALARM);
        mPowerOffAlarmPreference.setOnPreferenceChangeListener((preference, value) -> {
            boolean enabled = (Boolean) value;
            if (PowerOffAlarmUtils.setEnabled(requireContext(), enabled)) {
                return true;
            }

            Toast.makeText(requireContext(), enabled ? R.string.power_off_alarm_error
                    : R.string.power_off_alarm_cancel_error, Toast.LENGTH_LONG).show();
            return !enabled;
        });
    }

    @Override
    public void onResume() {
        super.onResume();

        Context context = requireContext();
        boolean enabled = PowerOffAlarmUtils.isEnabled(context);
        boolean available = PowerOffAlarmUtils.isAvailable(context);
        mPowerOffAlarmPreference.setChecked(enabled);
        mPowerOffAlarmPreference.setEnabled(available || enabled);
        mPowerOffAlarmPreference.setSummary(available ? R.string.power_off_alarm_summary
                : R.string.power_off_alarm_unavailable);
    }
}
