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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.*
import androidx.compose.runtime.*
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

            MyApplicationTheme {
                AlarmScreenContent(
                    prayerName = prayerName,
                    prayerTime = prayerTime,
                    onDismiss = {
                        dismissAlarm()
                    }
                )
            }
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

    var currentTimeStr by remember {
        mutableStateOf(SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date()))
    }

    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1000)
            currentTimeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        }
    }

    val gradient = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF0F172A),
            Color(0xFF1E1B4B),
            Color(0xFF431407),
            Color(0xFF0F172A)
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(gradient)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            // Top Badge
            Surface(
                shape = RoundedCornerShape(100.dp),
                color = Color(0xFFEF4444).copy(alpha = 0.2f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Alarm,
                        contentDescription = null,
                        tint = Color(0xFFFCA5A5),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "AGRESİF SABAH ALARMI",
                        color = Color(0xFFFCA5A5),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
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
                        .background(Color(0xFFF59E0B).copy(alpha = 0.15f))
                )
                Box(
                    modifier = Modifier
                        .size(120.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF59E0B).copy(alpha = 0.3f))
                        .border(2.dp, Color(0xFFFCD34D), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.WbTwilight,
                        contentDescription = "Güneş Doğuşu",
                        tint = Color(0xFFFEF3C7),
                        modifier = Modifier.size(56.dp)
                    )
                }
            }

            // Current Time
            Text(
                text = currentTimeStr,
                fontSize = 48.sp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                letterSpacing = 2.sp
            )

            // Message Cards
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.08f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = prayerName,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFCD34D),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Güneş Doğuşuna Tam 1 Saat Kaldı!",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFE2E8F0),
                        textAlign = TextAlign.Center
                    )
                    if (prayerTime.isNotBlank()) {
                        Text(
                            text = "Güneş Vakti: $prayerTime",
                            fontSize = 14.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Sabah namazını kaçırmamak için kalkma vakti. Alarm siz kapatana kadar çalacaktır.",
                        fontSize = 13.sp,
                        color = Color(0xFFCBD5E1),
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Big Stop Button
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .testTag("dismiss_alarm_button")
            ) {
                Text(
                    text = "ALARMI KAPAT",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    letterSpacing = 1.5.sp
                )
            }
        }
    }
}
