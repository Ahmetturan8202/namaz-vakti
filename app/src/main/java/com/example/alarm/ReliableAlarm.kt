package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.MainActivity

/**
 * OEM pil yönetimi (ör. Honor/Huawei Android 17) tarafından setExactAndAllowWhileIdle
 * alarmlarının +72 saat ertelenmesini önlemek için setAlarmClock kullanan merkezi zamanlayıcı.
 */
object ReliableAlarm {

    private const val TAG = "ReliableAlarm"
    private const val REQUEST_CODE_SHOW_INTENT = 99010

    fun schedule(
        context: Context,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent
    ): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        val showIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val showPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_SHOW_INTENT,
            showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return try {
            val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showPendingIntent)
            alarmManager.setAlarmClock(info, pendingIntent)
            true
        } catch (se: SecurityException) {
            Log.w(TAG, "setAlarmClock denied, falling back to setAndAllowWhileIdle", se)
            fallbackSchedule(alarmManager, triggerAtMillis, pendingIntent)
        } catch (e: Exception) {
            Log.e(TAG, "setAlarmClock failed, trying fallback", e)
            fallbackSchedule(alarmManager, triggerAtMillis, pendingIntent)
        }
    }

    private fun fallbackSchedule(
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent
    ): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
            true
        } catch (se: SecurityException) {
            Log.w(TAG, "setAndAllowWhileIdle denied, falling back to set", se)
            try {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                true
            } catch (e: Exception) {
                Log.e(TAG, "Final set() fallback failed", e)
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Fallback alarm schedule failed", e)
            false
        }
    }
}
