// SPDX-License-Identifier: Apache-2.0

package org.lineageos.settings.poweroffalarm;

import android.app.AlarmManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.IBinder;
import android.util.Log;

public class PowerOffAlarmService extends Service {

    private static final String TAG = "PowerOffAlarmService";

    private final PowerOffAlarmReceiver mReceiver = new PowerOffAlarmReceiver();
    private boolean mRegistered;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!PowerOffAlarmUtils.isEnabled(this)) {
            stopSelf(startId);
            return START_NOT_STICKY;
        }

        if (!mRegistered) {
            // Only runtime delivery of NEXT_ALARM_CLOCK_CHANGED is guaranteed.
            try {
                registerReceiver(mReceiver,
                        new IntentFilter(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED),
                        Context.RECEIVER_NOT_EXPORTED);
                mRegistered = true;
            } catch (SecurityException e) {
                Log.w(TAG, "Cannot register next alarm receiver", e);
                stopSelf(startId);
                return START_NOT_STICKY;
            }
        }

        // Catch changes between the original sync and registration, or a process restart.
        PowerOffAlarmUtils.update(this, false);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (mRegistered) {
            unregisterReceiver(mReceiver);
            mRegistered = false;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
