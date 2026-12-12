package com.flysmart.crewwatch.alarm

import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.flysmart.crewwatch.data.Fmt
import com.flysmart.crewwatch.data.SettingsStore
import com.flysmart.crewwatch.ui.Palette
import java.time.Instant

/** 쇼업 전 알람 화면: 소리 + 반복 진동, 스누즈 / 끄기 */
class AlarmActivity : ComponentActivity() {

    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val title = intent.getStringExtra(AlarmScheduler.EXTRA_TITLE) ?: "알람"
        val body = intent.getStringExtra(AlarmScheduler.EXTRA_BODY) ?: ""
        val snoozeMin = SettingsStore.load(this).snoozeMin

        startAlert()
        handler.postDelayed({ dismiss() }, 3 * 60_000L) // 3분 지나면 자동으로 멈춤

        setContent {
            AlarmScreen(
                title = title,
                body = body,
                snoozeMin = snoozeMin,
                onSnooze = {
                    AlarmScheduler.snooze(this, snoozeMin, title, body)
                    dismiss()
                },
                onDismiss = { dismiss() },
            )
        }
    }

    private fun startAlert() {
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }
        vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 400, 800, 400), 0))

        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        ringtone = uri?.let { RingtoneManager.getRingtone(this, it) }?.apply {
            audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            isLooping = true
            play()
        }
    }

    private fun stopAlert() {
        ringtone?.stop()
        ringtone = null
        vibrator?.cancel()
        vibrator = null
    }

    private fun dismiss() {
        handler.removeCallbacksAndMessages(null)
        stopAlert()
        Notifications.cancelAlarm(this)
        finish()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        stopAlert()
        super.onDestroy()
    }
}

@Composable
private fun AlarmScreen(
    title: String,
    body: String,
    snoozeMin: Int,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
) {
    MaterialTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Palette.Black)
                .border(5.dp, Palette.Amber, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 24.dp),
            ) {
                Text(title, color = Palette.Amber, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(
                    Fmt.local(Instant.now()),
                    color = Palette.White,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                )
                Text(
                    body,
                    color = Palette.Gray,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 16.sp,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Button(
                        onClick = onSnooze,
                        modifier = Modifier.size(58.dp),
                        colors = ButtonDefaults.secondaryButtonColors(),
                    ) {
                        Text("${snoozeMin}분", fontSize = 13.sp)
                    }
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.size(58.dp),
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = Palette.Amber,
                            contentColor = Palette.Black,
                        ),
                    ) {
                        Text("끄기", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
