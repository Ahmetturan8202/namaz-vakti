package com.example.data.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object UpdateNotifier {

    private const val TAG = "UpdateNotifier"
    const val CHANNEL_ID_UPDATES = "channel_app_updates"
    const val UPDATE_NOTIFICATION_ID = 7001
    const val INSTALL_CONFIRM_NOTIFICATION_ID = 7002
    const val UPDATE_FAILED_NOTIFICATION_ID = 7003

    const val ACTION_START_IN_APP_UPDATE = "com.example.ACTION_START_IN_APP_UPDATE"

    fun ensureChannelCreated(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val channel = NotificationChannel(
            CHANNEL_ID_UPDATES,
            "Güncellemeler",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Yeni uygulama sürümü hazır olduğunda bildirir"
        }
        manager.createNotificationChannel(channel)
    }

    fun showUpdateAvailableNotification(context: Context, info: UpdateManifestInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        ensureChannelCreated(context)
        val startIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_START_IN_APP_UPDATE
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(UpdateInstaller.EXTRA_VERSION_CODE, info.versionCode)
            putExtra(UpdateInstaller.EXTRA_VERSION_NAME, info.versionName)
            putExtra(UpdateInstaller.EXTRA_APK_URL, info.apkUrl)
            putExtra(UpdateInstaller.EXTRA_SHA256, info.sha256)
            putExtra(UpdateInstaller.EXTRA_NOTES, info.notes)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            UPDATE_NOTIFICATION_ID,
            startIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val bodyText = if (info.notes.isNotBlank()) {
            info.notes
        } else {
            "Yeni sürüm ${info.versionName} indirilip kurulmaya hazır. Dokunarak başlatın."
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_crescent)
            .setColor(androidx.core.content.ContextCompat.getColor(context, R.color.brand_primary))
            .setContentTitle("Yeni sürüm ${info.versionName} hazır")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.notify(UPDATE_NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            Log.w(TAG, "Failed showing update notification", e)
        }
    }

    fun showInstallConfirmationNotification(context: Context, confirmIntent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        ensureChannelCreated(context)
        val launchIntent = Intent(confirmIntent).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            INSTALL_CONFIRM_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_crescent)
            .setColor(androidx.core.content.ContextCompat.getColor(context, R.color.brand_primary))
            .setContentTitle("Güncelleme onayı bekleniyor")
            .setContentText("Güncellemeyi kurmak için dokunun")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.notify(INSTALL_CONFIRM_NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            Log.w(TAG, "Failed showing install confirmation notification", e)
        }
    }

    fun showManualUpdateLinkNotification(context: Context, info: UpdateManifestInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        ensureChannelCreated(context)
        val viewIntent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(info.apkUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            UPDATE_FAILED_NOTIFICATION_ID,
            viewIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val message = "Otomatik kurulum tamamlanamadı. Sürüm ${info.versionName} dosyasını tarayıcıdan indirmek için dokunun."
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_crescent)
            .setColor(androidx.core.content.ContextCompat.getColor(context, R.color.brand_primary))
            .setContentTitle("Güncelleme elle indirilmeli")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.notify(UPDATE_FAILED_NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            Log.w(TAG, "Failed showing manual update link notification", e)
        }
    }

    fun showConflictReinstallNotification(context: Context, info: UpdateManifestInfo?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        ensureChannelCreated(context)
        val openIntent = if (info != null && info.apkUrl.isNotBlank()) {
            Intent(Intent.ACTION_VIEW, android.net.Uri.parse(info.apkUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            UPDATE_FAILED_NOTIFICATION_ID + 1,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val message = "Uyumsuzluk veya imza çakışması nedeniyle kurulum yapılamadı. Uygulamayı kaldırıp yeniden kurun."
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_crescent)
            .setColor(androidx.core.content.ContextCompat.getColor(context, R.color.brand_primary))
            .setContentTitle("Uygulamayı kaldırıp yeniden kurun")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.notify(UPDATE_FAILED_NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            Log.w(TAG, "Failed showing conflict reinstall notification", e)
        }
    }

    fun extractUpdateFromIntent(intent: Intent?): UpdateManifestInfo? {
        if (intent?.action != ACTION_START_IN_APP_UPDATE) return null
        val versionCode = intent.getIntExtra(UpdateInstaller.EXTRA_VERSION_CODE, -1)
        val versionName = intent.getStringExtra(UpdateInstaller.EXTRA_VERSION_NAME).orEmpty()
        val apkUrl = intent.getStringExtra(UpdateInstaller.EXTRA_APK_URL).orEmpty()
        if (versionCode <= 0 || versionName.isBlank() || apkUrl.isBlank()) return null
        return UpdateManifestInfo(
            versionCode = versionCode,
            versionName = versionName,
            apkUrl = apkUrl,
            sha256 = intent.getStringExtra(UpdateInstaller.EXTRA_SHA256).orEmpty(),
            notes = intent.getStringExtra(UpdateInstaller.EXTRA_NOTES).orEmpty()
        )
    }

    fun consumeUpdateFromIntent(intent: Intent?): UpdateManifestInfo? {
        val info = extractUpdateFromIntent(intent) ?: return null
        intent?.action = null
        intent?.removeExtra(UpdateInstaller.EXTRA_VERSION_CODE)
        intent?.removeExtra(UpdateInstaller.EXTRA_VERSION_NAME)
        intent?.removeExtra(UpdateInstaller.EXTRA_APK_URL)
        intent?.removeExtra(UpdateInstaller.EXTRA_SHA256)
        intent?.removeExtra(UpdateInstaller.EXTRA_NOTES)
        return info
    }
}
