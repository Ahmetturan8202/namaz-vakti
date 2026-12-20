package com.example.data.update

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import androidx.core.content.IntentCompat

class UpdateInstallResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != UpdateInstaller.ACTION_INSTALL_RESULT) return

        val status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_FAILURE
        )
        val statusMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = IntentCompat.getParcelableExtra(
                    intent,
                    Intent.EXTRA_INTENT,
                    Intent::class.java
                )
                if (confirmIntent != null) {
                    if (isAppInForeground(context)) {
                        runCatching {
                            confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(confirmIntent)
                        }.onFailure { err ->
                            Log.w(TAG, "Unable to launch PackageInstaller confirmation intent, posting notification", err)
                            UpdateNotifier.showInstallConfirmationNotification(context.applicationContext, confirmIntent)
                        }
                    } else {
                        UpdateNotifier.showInstallConfirmationNotification(context.applicationContext, confirmIntent)
                    }
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                Log.i(TAG, "In-app APK update succeeded")
                UpdateInstaller.onInstallSucceeded(context.applicationContext)
            }

            else -> {
                Log.w(TAG, "PackageInstaller failed (status=$status): $statusMessage")
                val apkUrl = intent.getStringExtra(UpdateInstaller.EXTRA_APK_URL).orEmpty()
                val fallbackInfo = if (apkUrl.isNotBlank()) {
                    UpdateManifestInfo(
                        versionCode = intent.getIntExtra(UpdateInstaller.EXTRA_VERSION_CODE, 0),
                        versionName = intent.getStringExtra(UpdateInstaller.EXTRA_VERSION_NAME).orEmpty(),
                        apkUrl = apkUrl,
                        sha256 = intent.getStringExtra(UpdateInstaller.EXTRA_SHA256).orEmpty(),
                        notes = intent.getStringExtra(UpdateInstaller.EXTRA_NOTES).orEmpty()
                    )
                } else {
                    null
                }
                UpdateInstaller.onInstallFailed(
                    context = context.applicationContext,
                    info = fallbackInfo,
                    userAborted = status == PackageInstaller.STATUS_FAILURE_ABORTED
                )
            }
        }
    }

    private fun isAppInForeground(context: Context): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        val processes = am.runningAppProcesses ?: return false
        return processes.any {
            it.processName == context.packageName &&
                it.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        }
    }

    companion object {
        private const val TAG = "UpdateInstallReceiver"
    }
}
