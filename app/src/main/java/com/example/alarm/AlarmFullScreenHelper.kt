package com.example.alarm

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import java.util.Locale

enum class OemFamily {
    HUAWEI_HONOR,
    XIAOMI,
    OPPO_REALME,
    VIVO,
    ONEPLUS,
    SAMSUNG,
    OTHER
}

data class OemAlarmGuidance(
    val family: OemFamily,
    val manufacturerLabel: String,
    val steps: List<String>,
    val candidateIntents: List<Intent>
)

/**
 * Alarm ve vakit bildirimi tam ekran uyandırma yardımcıları:
 * - Android 14+ USE_FULL_SCREEN_INTENT kontrolü ve ayar yönlendirmesi
 * - 10 saniyelik SCREEN_BRIGHT_WAKE_LOCK | ACQUIRE_CAUSES_WAKEUP | ON_AFTER_RELEASE
 * - Üreticiye özel (Huawei/Xiaomi/Oppo/Vivo/OnePlus/Samsung) rehber ve ayar kısayolları
 */
object AlarmFullScreenHelper {

    private const val TAG = "AlarmFullScreenHelper"
    const val DEFAULT_SCREEN_WAKELOCK_TIMEOUT_MS = 10_000L

    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return true
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return true
        return try {
            manager.canUseFullScreenIntent()
        } catch (e: Exception) {
            Log.w(TAG, "Unable to check canUseFullScreenIntent", e)
            true
        }
    }

    fun shouldShowFullScreenIntentWarning(context: Context): Boolean = !canUseFullScreenIntent(context)

    fun canDrawOverlays(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                Settings.canDrawOverlays(context)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to check canDrawOverlays", e)
                true
            }
        } else {
            true
        }
    }

    fun shouldShowOverlayPermissionWarning(context: Context): Boolean = !canDrawOverlays(context)

    fun openOverlayPermissionSettings(context: Context) {
        val packageUri = Uri.parse("package:${context.packageName}")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStartActivity(context, intent)) return
        }
        openAppDetailsSettings(context)
    }

    fun openFullScreenIntentSettings(context: Context) {
        val packageUri = Uri.parse("package:${context.packageName}")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStartActivity(context, intent)) return
        }
        openAppDetailsSettings(context)
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        tryStartActivity(context, intent)
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val requestIntent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (tryStartActivity(context, requestIntent)) return

        val listIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (tryStartActivity(context, listIntent)) return

        openAppDetailsSettings(context)
    }

    /**
     * Ekranı garanti uyandırmak için kısa süreli (varsayılan 10 sn) parlak wake lock alır.
     */
    @Suppress("DEPRECATION")
    fun acquireScreenWakeLock(
        context: Context,
        tag: String = "PrayerApp:AlarmScreenWakeLock",
        timeoutMs: Long = DEFAULT_SCREEN_WAKELOCK_TIMEOUT_MS
    ): PowerManager.WakeLock? {
        return try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                ?: return null
            val flags = PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                PowerManager.ACQUIRE_CAUSES_WAKEUP or
                PowerManager.ON_AFTER_RELEASE
            powerManager.newWakeLock(flags, tag).apply {
                setReferenceCounted(false)
                acquire(timeoutMs)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to acquire screen wake lock ($tag)", e)
            null
        }
    }

    fun releaseWakeLockSafely(wakeLock: PowerManager.WakeLock?) {
        if (wakeLock == null) return
        try {
            if (wakeLock.isHeld) {
                wakeLock.release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to release wake lock safely", e)
        }
    }

    fun detectOemFamily(manufacturer: String = Build.MANUFACTURER.orEmpty()): OemFamily {
        val normalized = manufacturer.trim().lowercase(Locale.US)
        return when {
            normalized.contains("huawei") || normalized.contains("honor") -> OemFamily.HUAWEI_HONOR
            normalized.contains("xiaomi") || normalized.contains("redmi") || normalized.contains("poco") -> OemFamily.XIAOMI
            normalized.contains("oppo") || normalized.contains("realme") -> OemFamily.OPPO_REALME
            normalized.contains("vivo") -> OemFamily.VIVO
            normalized.contains("oneplus") -> OemFamily.ONEPLUS
            normalized.contains("samsung") -> OemFamily.SAMSUNG
            else -> OemFamily.OTHER
        }
    }

    fun needsOemAlarmGuide(manufacturer: String = Build.MANUFACTURER.orEmpty()): Boolean =
        detectOemFamily(manufacturer) != OemFamily.OTHER

    fun oemDisplayName(manufacturer: String = Build.MANUFACTURER.orEmpty()): String =
        when (detectOemFamily(manufacturer)) {
            OemFamily.HUAWEI_HONOR -> "Huawei / Honor"
            OemFamily.XIAOMI -> "Xiaomi / Redmi / Poco"
            OemFamily.OPPO_REALME -> "Oppo / Realme"
            OemFamily.VIVO -> "Vivo"
            OemFamily.ONEPLUS -> "OnePlus"
            OemFamily.SAMSUNG -> "Samsung"
            OemFamily.OTHER -> manufacturer.ifBlank { "Android" }
        }

    fun buildOemGuidance(
        context: Context,
        manufacturer: String = Build.MANUFACTURER.orEmpty()
    ): OemAlarmGuidance {
        val pkg = context.packageName
        val family = detectOemFamily(manufacturer)
        val commonSteps = listOf(
            "Yukarıdaki 'Diğer uygulamaların üzerinde gösterme' iznini verin (Android 10+ arka plandan alarm ekranını doğrudan açar).",
            "Uygulama izinlerinden 'Kilit ekranında göster' iznini açın.",
            "'Otomatik başlatma' (Auto-start) seçeneğini etkinleştirin.",
            "Pil optimizasyonunu kapatarak arka planda kısıtlamayı kaldırın."
        )

        val candidates = when (family) {
            OemFamily.HUAWEI_HONOR -> listOf(
                componentIntent(
                    "com.huawei.systemmanager",
                    "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"
                ),
                componentIntent(
                    "com.huawei.systemmanager",
                    "com.huawei.systemmanager.optimize.process.ProtectActivity"
                ),
                componentIntent(
                    "com.huawei.systemmanager",
                    "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity"
                ),
                componentIntent(
                    "com.hihonor.systemmanager",
                    "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"
                )
            )
            OemFamily.XIAOMI -> listOf(
                Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                    setClassName(
                        "com.miui.securitycenter",
                        "com.miui.permcenter.permissions.PermissionsEditorActivity"
                    )
                    putExtra("extra_pkgname", pkg)
                },
                Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                    putExtra("extra_pkgname", pkg)
                },
                componentIntent(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"
                )
            )
            OemFamily.OPPO_REALME -> listOf(
                componentIntent(
                    "com.coloros.safecenter",
                    "com.coloros.safecenter.permission.startup.StartupAppListActivity"
                ),
                componentIntent(
                    "com.oppo.safe",
                    "com.oppo.safe.permission.startup.StartupAppListActivity"
                ),
                componentIntent(
                    "com.coloros.safecenter",
                    "com.coloros.safecenter.startupapp.StartupAppListActivity"
                )
            )
            OemFamily.VIVO -> listOf(
                componentIntent(
                    "com.iqoo.secure",
                    "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"
                ),
                componentIntent(
                    "com.iqoo.secure",
                    "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"
                ),
                componentIntent(
                    "com.vivo.permissionmanager",
                    "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"
                )
            )
            OemFamily.ONEPLUS -> listOf(
                componentIntent(
                    "com.oneplus.security",
                    "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity"
                )
            )
            OemFamily.SAMSUNG -> listOf(
                componentIntent(
                    "com.samsung.android.lool",
                    "com.samsung.android.sm.ui.battery.BatteryActivity"
                ),
                componentIntent(
                    "com.samsung.android.sm",
                    "com.samsung.android.sm.ui.battery.BatteryActivity"
                ),
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
                }
            )
            OemFamily.OTHER -> emptyList()
        }

        return OemAlarmGuidance(
            family = family,
            manufacturerLabel = oemDisplayName(manufacturer),
            steps = commonSteps,
            candidateIntents = candidates
        )
    }

    fun openOemSettingsOrAppDetails(
        context: Context,
        manufacturer: String = Build.MANUFACTURER.orEmpty()
    ) {
        val guidance = buildOemGuidance(context, manufacturer)
        for (intent in guidance.candidateIntents) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (tryStartActivity(context, intent)) {
                return
            }
        }
        openAppDetailsSettings(context)
    }

    private fun componentIntent(pkg: String, cls: String): Intent =
        Intent().apply { component = ComponentName(pkg, cls) }

    private fun tryStartActivity(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
