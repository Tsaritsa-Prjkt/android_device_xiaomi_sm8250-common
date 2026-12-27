// SPDX-License-Identifier: Apache-2.0

package org.lineageos.settings.poweroffalarm;

import android.app.AlarmManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.UserHandle;
import android.os.UserManager;
import android.util.Log;

import androidx.preference.PreferenceManager;

/** Mirrors the owner's next Android alarm to Qualcomm's single power-on alarm. */
public final class PowerOffAlarmUtils {

    private static final String TAG = "PowerOffAlarmUtils";
    private static final String PACKAGE = "com.qualcomm.qti.poweroffalarm";
    private static final String ACTION_SET = "org.codeaurora.poweroffalarm.action.SET_ALARM";
    private static final String ACTION_CANCEL = "org.codeaurora.poweroffalarm.action.CANCEL_ALARM";

    static final String PREF_POWER_OFF_ALARM = "power_off_alarm";
    private static final String PREF_POWER_OFF_ALARM_TIME = "power_off_alarm_time";

    private PowerOffAlarmUtils() {}

    private static SharedPreferences prefs(Context context) {
        // The application defaults to device-protected storage, including before unlock.
        return PreferenceManager.getDefaultSharedPreferences(context);
    }

    static boolean isAvailable(Context context) {
        return hasReceivers(context, true);
    }

    private static boolean hasReceivers(Context context, boolean requireSet) {
        if (UserHandle.myUserId() != UserHandle.USER_SYSTEM) {
            return false;
        }
        try {
            PackageManager pm = context.getPackageManager();
            return hasReceiver(pm, ACTION_CANCEL) && (!requireSet || hasReceiver(pm, ACTION_SET));
        } catch (SecurityException e) {
            Log.w(TAG, "Cannot query Qualcomm power-off alarm receivers", e);
            return false;
        }
    }

    private static boolean hasReceiver(PackageManager pm, String action) {
        return !pm.queryBroadcastReceivers(new Intent(action).setPackage(PACKAGE),
                PackageManager.MATCH_SYSTEM_ONLY).isEmpty();
    }

    static boolean isEnabled(Context context) {
        return UserHandle.myUserId() == UserHandle.USER_SYSTEM
                && prefs(context).getBoolean(PREF_POWER_OFF_ALARM, false);
    }

    static boolean setEnabled(Context context, boolean enabled) {
        if (UserHandle.myUserId() != UserHandle.USER_SYSTEM) {
            return false;
        }
        if (enabled && !startService(context)) {
            return false;
        }

        boolean success = sync(context, enabled, true);
        // Always honor an opt-out. Keep the old time for a later cancellation retry.
        if (success || !enabled) {
            prefs(context).edit().putBoolean(PREF_POWER_OFF_ALARM, enabled).apply();
        }
        if (!enabled || !success) {
            stopService(context);
        }
        return success;
    }

    public static void restore(Context context) {
        if (UserHandle.myUserId() != UserHandle.USER_SYSTEM) {
            return;
        }
        if (isEnabled(context)) {
            startService(context);
        }
        update(context, true);
    }

    private static boolean startService(Context context) {
        try {
            return context.startServiceAsUser(new Intent(context, PowerOffAlarmService.class),
                    UserHandle.SYSTEM) != null;
        } catch (IllegalStateException | SecurityException e) {
            Log.w(TAG, "Cannot start PowerOffAlarmService", e);
            return false;
        }
    }

    private static void stopService(Context context) {
        try {
            context.stopServiceAsUser(new Intent(context, PowerOffAlarmService.class),
                    UserHandle.SYSTEM);
        } catch (SecurityException e) {
            Log.w(TAG, "Cannot stop PowerOffAlarmService", e);
        }
    }

    static void update(Context context, boolean force) {
        sync(context, isEnabled(context), force);
    }

    private static boolean sync(Context context, boolean enabled, boolean force) {
        SharedPreferences prefs = prefs(context);
        long old = prefs.getLong(PREF_POWER_OFF_ALARM_TIME, 0L);
        if (!enabled && old == 0L) {
            return true;
        }

        try {
            long next = 0L;
            if (enabled) {
                AlarmManager alarms = context.getSystemService(AlarmManager.class);
                if (alarms == null) {
                    return false;
                }
                AlarmManager.AlarmClockInfo alarm = alarms.getNextAlarmClock();
                if (alarm != null && alarm.getTriggerTime() > System.currentTimeMillis()) {
                    next = alarm.getTriggerTime();
                } else if (old != 0L
                        && !context.getSystemService(UserManager.class).isUserUnlocked()) {
                    // Clock apps may not have restored their alarms during Direct Boot yet.
                    return true;
                }
            }
            if (!force && next == old) {
                return true;
            }
            // Still allow opt-out if only the cancellation receiver remains available.
            if (!hasReceivers(context, enabled)) {
                Log.w(TAG, "Qualcomm power-off alarm receiver unavailable");
                return false;
            }
            if (old != 0L && old != next) {
                // Qualcomm only cancels the exact timestamp it received previously.
                send(context, ACTION_CANCEL, old);
                prefs.edit().remove(PREF_POWER_OFF_ALARM_TIME).apply();
            }
            if (next != 0L) {
                // Pass epoch milliseconds unchanged. Qualcomm applies its own boot lead time.
                send(context, ACTION_SET, next);
                prefs.edit().putLong(PREF_POWER_OFF_ALARM_TIME, next).apply();
            }
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "Could not synchronize the power-off alarm", e);
            return false;
        }
    }

    private static void send(Context context, String action, long time) {
        context.sendBroadcastAsUser(new Intent(action)
                .setPackage(PACKAGE)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                .putExtra("time", time), UserHandle.SYSTEM);
    }
}
