package com.example.alarm

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AppDimens
import kotlin.math.sqrt
import kotlin.random.Random

@Composable
fun WakeTaskPanel(
    config: WakeTaskConfig,
    showForceDismiss: Boolean,
    onCompleted: () -> Unit,
    onCancelTask: () -> Unit,
    onForceDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sensorManager = remember(context) {
        context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    }
    val hasAccelerometer = remember(sensorManager) {
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
    }
    val effectiveTask = remember(config, hasAccelerometer) {
        WakeTaskLogic.resolveEffectiveTask(config, hasAccelerometer)
    }

    Card(
        shape = RoundedCornerShape(AppDimens.CardRadius),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wake_task_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppDimens.SpaceLG),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceMD)
        ) {
            Text(
                text = when (effectiveTask) {
                    WakeTaskType.MATH -> "Alarmı kapatmak için soruyu çözün"
                    WakeTaskType.SHAKE -> "Alarmı kapatmak için telefonu sallayın"
                    WakeTaskType.SEQUENCE -> "Sayıları küçükten büyüğe seçin"
                    WakeTaskType.NONE -> "Alarmı kapat"
                },
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            when (effectiveTask) {
                WakeTaskType.MATH -> MathWakeTaskBody(
                    difficulty = config.difficulty,
                    questionCount = config.mathQuestionCount,
                    usedFallbackFromShake = config.taskType == WakeTaskType.SHAKE && !hasAccelerometer,
                    onCompleted = onCompleted
                )
                WakeTaskType.SHAKE -> ShakeWakeTaskBody(
                    sensorManager = sensorManager,
                    targetCount = config.shakeTargetCount,
                    onCompleted = onCompleted
                )
                WakeTaskType.SEQUENCE -> SequenceWakeTaskBody(
                    difficulty = config.difficulty,
                    onCompleted = onCompleted
                )
                WakeTaskType.NONE -> {
                    LaunchedEffect(Unit) {
                        onCompleted()
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onCancelTask,
                    modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                ) {
                    Text("Geri")
                }
                if (showForceDismiss) {
                    TextButton(
                        onClick = onForceDismiss,
                        modifier = Modifier
                            .heightIn(min = AppDimens.MinTouchTarget)
                            .testTag("wake_task_force_dismiss_button")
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

@Composable
private fun MathWakeTaskBody(
    difficulty: WakeTaskDifficulty,
    questionCount: Int,
    usedFallbackFromShake: Boolean,
    onCompleted: () -> Unit
) {
    val seed = rememberSaveable(difficulty, questionCount) { Random.nextLong() }
    val questions = remember(difficulty, questionCount, seed) {
        WakeTaskLogic.generateMathQuestions(difficulty, questionCount, Random(seed))
    }
    var index by rememberSaveable(seed) { mutableIntStateOf(0) }
    var answerText by rememberSaveable(seed) { mutableStateOf("") }
    var isWrong by rememberSaveable(seed) { mutableStateOf(false) }

    val current = questions.getOrNull(index) ?: return

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
    ) {
        if (usedFallbackFromShake) {
            Text(
                text = "İvmeölçer bulunamadığı için matematik görevine geçildi.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        Text(
            text = "Soru ${index + 1} / ${questions.size}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = current.expression,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        OutlinedTextField(
            value = answerText,
            onValueChange = {
                answerText = it.filter { ch -> ch.isDigit() || ch == '-' }
                isWrong = false
            },
            label = { Text("Sonuç") },
            singleLine = true,
            isError = isWrong,
            supportingText = if (isWrong) {
                { Text("Yanlış cevap, tekrar deneyin.") }
            } else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("wake_task_math_input")
        )
        Button(
            onClick = {
                if (WakeTaskLogic.verifyMathAnswer(current, answerText)) {
                    if (index + 1 >= questions.size) {
                        onCompleted()
                    } else {
                        index += 1
                        answerText = ""
                        isWrong = false
                    }
                } else {
                    isWrong = true
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("wake_task_math_submit")
        ) {
            Text("Doğrula")
        }
    }
}

@Composable
private fun ShakeWakeTaskBody(
    sensorManager: SensorManager?,
    targetCount: Int,
    onCompleted: () -> Unit
) {
    var shakeCount by rememberSaveable(targetCount) { mutableIntStateOf(0) }
    var lastShakeMs by rememberSaveable(targetCount) { mutableLongStateOf(0L) }
    var completed by rememberSaveable(targetCount) { mutableStateOf(false) }

    DisposableEffect(sensorManager, targetCount) {
        val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (completed) return
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val magnitude = sqrt((x * x + y * y + z * z).toDouble()) / SensorManager.GRAVITY_EARTH
                val now = System.currentTimeMillis()
                if (magnitude > 1.85 && now - lastShakeMs > 280L) {
                    lastShakeMs = now
                    val next = shakeCount + 1
                    shakeCount = next
                    if (next >= targetCount && !completed) {
                        completed = true
                        onCompleted()
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensorManager != null && accel != null) {
            sensorManager.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose {
            sensorManager?.unregisterListener(listener)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
    ) {
        Text(
            text = "$shakeCount / $targetCount",
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        LinearProgressIndicator(
            progress = { (shakeCount.toFloat() / targetCount.coerceAtLeast(1)).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
        )
        Text(
            text = "Telefonu sağa sola kararlı biçimde sallayın.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SequenceWakeTaskBody(
    difficulty: WakeTaskDifficulty,
    onCompleted: () -> Unit
) {
    val seed = rememberSaveable(difficulty) { Random.nextLong() }
    val challenge = remember(difficulty, seed) {
        WakeTaskLogic.generateSequenceChallenge(difficulty, Random(seed))
    }
    var selectedCount by rememberSaveable(seed) { mutableIntStateOf(0) }
    var selectedCsv by rememberSaveable(seed) { mutableStateOf("") }
    var wrongHint by rememberSaveable(seed) { mutableStateOf(false) }

    val selectedNumbers = remember(selectedCsv) {
        if (selectedCsv.isBlank()) emptySet()
        else selectedCsv.split(",").mapNotNull { it.toIntOrNull() }.toSet()
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
    ) {
        if (wrongHint) {
            Text(
                text = "Sıra yanlış! En küçük kalan sayıyı seçin.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        val rows = remember(challenge) { challenge.numbers.chunked(2) }
        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
            ) {
                pair.forEach { num ->
                    val isDone = num in selectedNumbers
                    if (isDone) {
                        Button(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                        ) {
                            Text(num.toString())
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                if (WakeTaskLogic.isNextSequenceNumber(challenge, selectedCount, num)) {
                                    wrongHint = false
                                    selectedCsv = (selectedNumbers + num).joinToString(",")
                                    val next = selectedCount + 1
                                    selectedCount = next
                                    if (next >= challenge.expectedOrder.size) {
                                        onCompleted()
                                    }
                                } else {
                                    wrongHint = true
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .testTag("wake_seq_num_$num")
                        ) {
                            Text(
                                text = num.toString(),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
