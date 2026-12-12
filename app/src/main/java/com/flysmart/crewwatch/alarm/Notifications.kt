package com.flysmart.crewwatch.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import com.flysmart.crewwatch.R

object Notifications {
    private const val CH_ALARM = "alarm"
    private const val CH_DEPART_VIBE = "depart_vibe"
    private const val CH_DEPART_SOUND = "depart_sound"

    const val ID_ALARM = 1
    private const val ID_DEPART = 2

    private val DEPART_PATTERN = longArrayOf(0, 600, 300, 600, 300, 600)

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return

        nm.createNotificationChannel(
            NotificationChannel(CH_ALARM, "출근 알람", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "쇼업 전 알람 (소리·진동은 알람 화면에서 직접 재생)"
                setSound(null, null)
                enableVibration(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_DEPART_VIBE, "출발 알림 (진동)", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = DEPART_PATTERN
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_DEPART_SOUND, "출발 알림 (소리)", NotificationManager.IMPORTANCE_HIGH).apply {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                setSound(uri, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
                enableVibration(true)
                vibrationPattern = DEPART_PATTERN
            }
        )
    }

    /** 쇼업 알람: 전체 화면 알람(AlarmActivity)을 띄움 */
    fun showFullScreenAlarm(context: Context, title: String, body: String) {
        ensureChannels(context)
        val intent = Intent(context, AlarmActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            .putExtra(AlarmScheduler.EXTRA_TITLE, title)
            .putExtra(AlarmScheduler.EXTRA_BODY, body)
        val pi = PendingIntent.getActivity(
            context, 10, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(context, CH_ALARM)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(title)
            .setContentText(body.replace('\n', ' '))
            .setCategory(Notification.CATEGORY_ALARM)
            .setFullScreenIntent(pi, true)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
        context.getSystemService(NotificationManager::class.java)?.notify(ID_ALARM, n)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            // 백그라운드 실행이 막히면 위의 전체 화면 알림이 대신 띄워줌
        }
    }

    /** 출발 알람: 진동(또는 소리) 알림 */
    fun showDepart(context: Context, title: String, body: String, sound: Boolean) {
        ensureChannels(context)
        val n = Notification.Builder(context, if (sound) CH_DEPART_SOUND else CH_DEPART_VIBE)
            .setSmallIcon(R.drawable.ic_plane)
            .setContentTitle(title)
            .setContentText(body.replace('\n', ' '))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java)?.notify(ID_DEPART, n)
    }

    fun cancelAlarm(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(ID_ALARM)
    }
}
