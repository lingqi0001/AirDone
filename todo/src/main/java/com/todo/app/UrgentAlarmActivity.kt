package com.todo.app

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Full-screen urgent reminder alarm UI presented over the lock screen when an urgent reminder fires.
 * Plays the device alarm ringtone + vibration pattern and supports Snooze (9m), Complete, and Stop.
 */
class UrgentAlarmActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguageStore.wrapContext(newBase))
    }

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var alarmIntent by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableLockscreenPresentation()
        startAlarmFeedback()

        alarmIntent = intent
        setContent {
            val currentAlarm = alarmIntent ?: return@setContent
            val reminderId = currentAlarm.getStringExtra(ReminderAlarmScheduler.EXTRA_REMINDER_ID).orEmpty()
            val listId = currentAlarm.getStringExtra(ReminderAlarmScheduler.EXTRA_LIST_ID)
            val title = currentAlarm.getStringExtra(ReminderAlarmScheduler.EXTRA_TITLE).orEmpty()
            val notes = currentAlarm.getStringExtra(ReminderAlarmScheduler.EXTRA_NOTES).orEmpty()
            val dark = isSystemInDarkTheme()
            GlasmioTheme(isDark = dark, colorScheme = io.github.neoruaa.glasmio.core.glasmioColorScheme(dark, accent = Color(0xFFD07252))) {
                val backdrop = rememberLayerBackdrop()
                // This activity has its own root, so the skin has to be provided here as well.
                val pixel = if (rememberAppSkinController().current == AppSkin.Pixel) {
                    rememberReminderPixelColors()
                } else null
                androidx.compose.runtime.CompositionLocalProvider(LocalReminderPixel provides pixel) {
                GlasmioBackdropProvider(backdrop = backdrop) {
                    UrgentAlarmScreen(
                        title = title.ifBlank { getString(R.string.action_new_reminder) },
                        notes = notes,
                        onOpenDetails = {
                            stopAlarmFeedback()
                            ReminderAlarmScheduler.dismissAlarmNotification(this, reminderId)
                            startActivity(reminderNotificationIntent(this, reminderId, listId))
                            finish()
                        },
                        onSnooze = {
                            stopAlarmFeedback()
                            ReminderAlarmScheduler.dismissAlarmNotification(this, reminderId)
                            ReminderAlarmScheduler.scheduleSnooze(
                                context = this,
                                reminderId = reminderId,
                                listId = listId,
                                title = title,
                                notes = notes,
                            )
                            finish()
                        },
                        onComplete = fun() {
                            stopAlarmFeedback()
                            ReminderAlarmScheduler.dismissAlarmNotification(this, reminderId)
                            ReminderAlarmScheduler.completeReminderFromAlarm(
                                context = this,
                                reminderId = reminderId,
                                listId = listId,
                            )
                            finish()
                        },
                        onStop = {
                            stopAlarmFeedback()
                            ReminderAlarmScheduler.dismissAlarmNotification(this, reminderId)
                            finish()
                        },
                    )
                }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        alarmIntent = intent
        stopAlarmFeedback()
        startAlarmFeedback()
    }

    override fun onDestroy() {
        stopAlarmFeedback()
        super.onDestroy()
    }

    private fun enableLockscreenPresentation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            km?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun startAlarmFeedback() {
        runCatching {
            val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (alarmUri != null) {
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    setDataSource(applicationContext, alarmUri)
                    isLooping = true
                    prepare()
                    start()
                }
            }
        }
        runCatching {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            val pattern = longArrayOf(0L, 650L, 450L, 650L, 900L)
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        }
    }

    private fun stopAlarmFeedback() {
        runCatching {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        mediaPlayer = null
        runCatching { vibrator?.cancel() }
        vibrator = null
    }
}

@Composable
private fun UrgentAlarmScreen(
    title: String,
    notes: String,
    onSnooze: () -> Unit,
    onComplete: (() -> Unit)?,
    onStop: () -> Unit,
    onOpenDetails: () -> Unit,
) {
    val pulse by rememberInfiniteTransition(label = "alarmPulse").animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseScale",
    )
    val nowTime = Instant.now()
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1C1C1E),
                        Color(0xFF281718),
                        Color(0xFF141416),
                    ),
                ),
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .graphicsLayer {
                        scaleX = pulse
                        scaleY = pulse
                    }
                    .calendarChip(Color(0xFFFF3B30).copy(alpha = 0.22f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .calendarChip(Color(0xFFFF3B30), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    ReminderUrgentAlarmIcon(tint = Color.White, size = 30.dp)
                }
            }

            Spacer(Modifier.height(22.dp))

            Text(
                text = stringResource(R.string.urgent_alarm_screen_label),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFFF6961),
            )

            Spacer(Modifier.height(8.dp))

            if (reminderPixelOn()) PixelLabel(nowTime, Color.White, 54f)
            else Text(
                text = nowTime,
                fontSize = 54.sp,
                fontWeight = FontWeight.Light,
                color = Color.White,
            )

            Spacer(Modifier.height(20.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .calendarChip(Color(0xFF2C2C2E).copy(alpha = 0.88f), ContinuousRoundedRectangle(26.dp))
                    .padding(horizontal = 20.dp, vertical = 20.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = title,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (notes.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = notes,
                            fontSize = 15.sp,
                            color = Color(0xFF98989F),
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            androidx.compose.material3.TextButton(
                onClick = onOpenDetails,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text(stringResource(R.string.label_details))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .swipeActionSurface(Color(0xFFFF9F0A), Capsule())
                    .clickable(onClick = onSnooze),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.urgent_alarm_snooze),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (onComplete != null) Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .swipeActionSurface(Color(0xFF0A84FF), Capsule())
                        .clickable(onClick = onComplete),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.urgent_alarm_complete),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .swipeActionSurface(Color(0xFF3A3A3C), Capsule())
                        .clickable(onClick = onStop),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.urgent_alarm_stop),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        }
    }
}
