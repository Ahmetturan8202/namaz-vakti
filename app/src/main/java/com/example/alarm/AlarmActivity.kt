package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.service.AlarmService
import com.example.ui.theme.AppDimens
import com.example.ui.theme.CountdownTextStyle
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkPrimary
import com.example.ui.theme.DarkSurfaceContainer
import com.example.ui.theme.DarkSurfaceContainerHigh
import com.example.ui.theme.MyApplicationTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AlarmActivity : ComponentActivity() {

    companion object {
        internal fun shouldDismissOnDestroy(
            isFinishing: Boolean,
            isChangingConfigurations: Boolean
        ): Boolean = isFinishing && !isChangingConfigurations
    }

    private var hasDismissed = false
    private var stopReceiverRegistered = false

    private val alarmStoppedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AlarmService.ACTION_ALARM_STOPPED) {
                hasDismissed = true
                finish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        turnScreenOnAndShowWhenLocked()
        super.onCreate(savedInstanceState)
        runCatching { window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }

        val filter = IntentFilter(AlarmService.ACTION_ALARM_STOPPED)
        runCatching {
            ContextCompat.registerReceiver(
                this,
                alarmStoppedReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            stopReceiverRegistered = true
        }

        val prayerName = intent.getStringExtra("prayer_name") ?: "Sabah Namazı Vakti Çıkıyor"
        val prayerTime = intent.getStringExtra("prayer_time") ?: ""
        val usedSnoozes = intent.getIntExtra(com.example.receiver.AlarmSnoozeReceiver.EXTRA_USED_SNOOZE_COUNT, 0)
        val startedAtMs = intent.getLongExtra(AlarmService.EXTRA_ALARM_STARTED_AT_MS, System.currentTimeMillis())
        val intentSunriseMs = intent.getLongExtra(AlarmService.EXTRA_SUNRISE_MILLIS, 0L)
        val wakeConfig = WakeTaskPreferences.readConfig(this)

        setContent {
            val isAlarmActive by AlarmService.isAlarmActive.collectAsState()
            var sawActive by remember { mutableStateOf(isAlarmActive) }
            LaunchedEffect(isAlarmActive) {
                if (isAlarmActive) {
                    sawActive = true
                } else if (sawActive && !hasDismissed) {
                    hasDismissed = true
                    finish()
                }
            }

            var resolvedSunriseMs by remember {
                mutableStateOf(
                    AlarmService.resolveSunriseMillis(
                        prayerTime = prayerTime,
                        intentSunriseMillis = intentSunriseMs,
                        dbSunriseTime = null,
                        nowMillis = startedAtMs
                    )
                )
            }
            LaunchedEffect(prayerTime, intentSunriseMs, startedAtMs) {
                if (resolvedSunriseMs == null) {
                    val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(startedAtMs))
                    val dbSunrise = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching {
                            com.example.data.local.AppDatabase.getInstance(this@AlarmActivity).prayerDao().getDay(todayStr)?.sunrise
                        }.getOrNull()
                    }
                    resolvedSunriseMs = AlarmService.resolveSunriseMillis(prayerTime, intentSunriseMs, dbSunrise, startedAtMs)
                }
            }

            MyApplicationTheme {
                AlarmScreenContent(
                    prayerName = prayerName,
                    prayerTime = prayerTime,
                    wakeConfig = wakeConfig,
                    usedSnoozes = usedSnoozes,
                    startedAtMs = startedAtMs,
                    sunriseMillis = resolvedSunriseMs,
                    onSnooze = {
                        snoozeAlarm(prayerName, prayerTime, usedSnoozes, resolvedSunriseMs)
                    },
                    onDismiss = {
                        dismissAlarm()
                    }
                )
            }
        }
    }

    private fun snoozeAlarm(prayerName: String, prayerTime: String, usedSnoozes: Int, sunriseMillis: Long?) {
        runCatching {
            val snoozeIntent = Intent(this, AlarmService::class.java).apply {
                action = AlarmService.ACTION_SNOOZE_ALARM
                putExtra("prayer_name", prayerName)
                putExtra("prayer_time", prayerTime)
                putExtra(com.example.receiver.AlarmSnoozeReceiver.EXTRA_USED_SNOOZE_COUNT, usedSnoozes)
                if (sunriseMillis != null) {
                    putExtra(AlarmService.EXTRA_SUNRISE_MILLIS, sunriseMillis)
                }
            }
            startService(snoozeIntent)
        }
    }

    private fun turnScreenOnAndShowWhenLocked() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
            } else {
                @Suppress("DEPRECATION")
                window?.addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                )
            }
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun dismissAlarm() {
        if (hasDismissed) {
            finish()
            return
        }
        hasDismissed = true
        try {
            val stopIntent = Intent(this, AlarmService::class.java).apply {
                action = AlarmService.ACTION_STOP_ALARM
            }
            startService(stopIntent)
            stopService(stopIntent)
        } catch (e: Exception) {
            android.util.Log.e("AlarmActivity", "Error stopping AlarmService", e)
        }

        try {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
            notificationManager?.cancel(AlarmService.NOTIFICATION_ID)
            notificationManager?.cancel(com.example.notification.NotificationHelper.TEST_ALARM_REQUEST_CODE)
        } catch (e: Exception) {
            android.util.Log.e("AlarmActivity", "Error cancelling notification", e)
        }

        finish()
    }

    override fun onDestroy() {
        if (stopReceiverRegistered) {
            runCatching { unregisterReceiver(alarmStoppedReceiver) }
            stopReceiverRegistered = false
        }
        if (shouldDismissOnDestroy(isFinishing, isChangingConfigurations)) {
            dismissAlarm()
        }
        super.onDestroy()
    }
}

@Composable
fun AlarmScreenContent(
    prayerName: String,
    prayerTime: String,
    wakeConfig: WakeTaskConfig = WakeTaskConfig(),
    usedSnoozes: Int = 0,
    startedAtMs: Long = System.currentTimeMillis(),
    sunriseMillis: Long? = null,
    onSnooze: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val scale by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var currentTimeStr by remember {
        mutableStateOf(SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date()))
    }
    var elapsedMs by remember { mutableLongStateOf((System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L)) }
    var showTaskChallenge by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1000)
            val now = System.currentTimeMillis()
            nowMs = now
            currentTimeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(now))
            elapsedMs = (now - startedAtMs).coerceAtLeast(0L)
        }
    }

    val hasTask = wakeConfig.taskType != WakeTaskType.NONE
    val canSnooze = WakeTaskLogic.canSnoozeBeforeSunrise(
        usedSnoozes = usedSnoozes,
        maxSnoozes = wakeConfig.maxSnoozes,
        snoozeMinutes = wakeConfig.snoozeMinutes,
        nowMillis = nowMs,
        sunriseMillis = sunriseMillis
    )
    val showForceDismiss = WakeTaskLogic.shouldShowForceDismiss(elapsedMs)

    val gradient = Brush.verticalGradient(
        colors = listOf(
            DarkBackground,
            DarkSurfaceContainer,
            DarkSurfaceContainerHigh,
            DarkBackground
        )
    )

    MyApplicationTheme(darkTheme = true) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(gradient)
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(AppDimens.SpaceXL),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppDimens.CardRadius)
            ) {
                // Top Badge
                Surface(
                    shape = RoundedCornerShape(AppDimens.PillRadius),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = AppDimens.SpaceMD,
                            vertical = AppDimens.SpaceXS
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Alarm,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "AGRESİF SABAH ALARMI",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                // Pulsing Alarm Icon
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(160.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(160.dp)
                            .scale(scale)
                            .clip(CircleShape)
                            .background(DarkPrimary.copy(alpha = 0.16f))
                    )
                    Box(
                        modifier = Modifier
                            .size(120.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.WbTwilight,
                            contentDescription = "Güneş Doğuşu",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(56.dp)
                        )
                    }
                }

                // Current Time (tabular CountdownTextStyle)
                Text(
                    text = currentTimeStr,
                    style = CountdownTextStyle,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )

                // Message Card
                Card(
                    shape = RoundedCornerShape(AppDimens.CardRadius),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f)
                    ),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppDimens.SpaceLG),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                    ) {
                        Text(
                            text = prayerName,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Güneş Doğuşuna Tam 1 Saat Kaldı!",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        if (prayerTime.isNotBlank()) {
                            Text(
                                text = "Güneş Vakti: $prayerTime",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(AppDimens.SpaceXXS))
                        Text(
                            text = "Sabah namazını kaçırmamak için kalkma vakti. Alarm siz kapatana kadar çalacaktır.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(modifier = Modifier.height(AppDimens.SpaceXS))

                if (showTaskChallenge && hasTask) {
                    WakeTaskPanel(
                        config = wakeConfig,
                        showForceDismiss = showForceDismiss,
                        onCompleted = onDismiss,
                        onCancelTask = { showTaskChallenge = false },
                        onForceDismiss = onDismiss
                    )
                } else {
                    // Big Pill Stop Button
                    Button(
                        onClick = {
                            if (hasTask) {
                                showTaskChallenge = true
                            } else {
                                onDismiss()
                            }
                        },
                        shape = RoundedCornerShape(AppDimens.PillRadius),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .testTag("dismiss_alarm_button")
                    ) {
                        Text(
                            text = if (hasTask) "GÖREVİ AÇ VE KAPAT" else "ALARMI KAPAT",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.2.sp
                            )
                        )
                    }

                    if (canSnooze) {
                        OutlinedButton(
                            onClick = onSnooze,
                            shape = RoundedCornerShape(AppDimens.PillRadius),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("snooze_alarm_button")
                        ) {
                            Text(
                                text = "Ertele (${wakeConfig.snoozeMinutes} dk) · ${wakeConfig.maxSnoozes - usedSnoozes} hak kaldı",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }

                    if (hasTask && showForceDismiss) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .heightIn(min = AppDimens.MinTouchTarget)
                                .testTag("alarm_force_dismiss_button")
                        ) {
                            Text(
                                text = "Yine de kapat",
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
