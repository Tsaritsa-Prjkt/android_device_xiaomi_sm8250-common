// SPDX-License-Identifier: Apache-2.0

package org.lineageos.settings.poweroffalarm;

import android.os.Bundle;
import android.view.MenuItem;

import com.android.settingslib.collapsingtoolbar.CollapsingToolbarBaseActivity;

public class PowerOffAlarmActivity extends CollapsingToolbarBaseActivity {

    private static final String TAG_POWER_OFF_ALARM = "power_off_alarm";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (savedInstanceState == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(com.android.settingslib.collapsingtoolbar.R.id.content_frame,
                            new PowerOffAlarmSettingsFragment(), TAG_POWER_OFF_ALARM)
                    .commit();
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            onBackPressed();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
