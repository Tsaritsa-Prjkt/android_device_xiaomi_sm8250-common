// SPDX-License-Identifier: Apache-2.0

package org.lineageos.settings.poweroffalarm;

import android.app.AlarmManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.UserHandle;

public class PowerOffAlarmReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || UserHandle.myUserId() != UserHandle.USER_SYSTEM) {
            return;
        }

        String action = intent.getAction();
        if (AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED.equals(action)) {
            PowerOffAlarmUtils.update(context, false);
        } else if (Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            // A clock correction can change the RTC offset without changing the alarm.
            PowerOffAlarmUtils.update(context, true);
        } else if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            PowerOffAlarmUtils.restore(context);
        }
    }
}
