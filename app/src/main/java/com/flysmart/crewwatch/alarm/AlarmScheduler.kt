package com.flysmart.crewwatch.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.flysmart.crewwatch.complication.ComplicationUpdater
import com.flysmart.crewwatch.data.AlarmKind
import com.flysmart.crewwatch.data.AlarmPlanner
import com.flysmart.crewwatch.data.PlannedAlarm
import com.flysmart.crewwatch.data.ScheduleRepository
import com.flysmart.crewwatch.data.SettingsStore
import com.flysmart.crewwatch.ui.MainActivity
import java.time.Duration
import java.time.Instant

/**
 * 알람 등록 담당.
 * 항상 "다음 쇼업 알람 1개 + 다음 출발 알람 1개"만 걸어두고,
 * 알람이 울리거나 스케줄·설정이 바뀌면 다시 계산합니다.
 */
object AlarmScheduler {
    const val EXTRA_KIND = "kind"
    const val EXTRA_TITLE = "title"
    const val EXTRA_BODY = "body"

    private const val RC_SHOWUP = 1001
    private const val RC_DEPART = 1002
    private const val RC_SNOOZE = 1003
    private const val RC_TEST = 1004

    fun rescheduleAll(context: Context) {
        val duties = ScheduleRepository.load(context)
        val settings = SettingsStore.load(context)
        val now = Instant.now()

        val showup = AlarmPlanner.nextShowup(duties, settings, now)
        if (showup != null) set(context, RC_SHOWUP, showup) else cancel(context, RC_SHOWUP)

        val depart = AlarmPlanner.nextDepart(duties, settings, now)
        if (depart != null) set(context, RC_DEPART, depart) else cancel(context, RC_DEPART)

        ComplicationUpdater.updateAll(context)
    }

    fun snooze(context: Context, minutes: Int, title: String, body: String) {
        val at = Instant.now().plus(Duration.ofMinutes(minutes.toLong()))
        set(context, RC_SNOOZE, PlannedAlarm(AlarmKind.SNOOZE, at, at, title, body))
    }

    /** 시연·점검용: 1분 뒤 쇼업 알람 화면 띄우기 */
    fun testInOneMinute(context: Context) {
        val at = Instant.now().plus(Duration.ofMinutes(1))
        set(context, RC_TEST, PlannedAlarm(AlarmKind.TEST, at, at, "테스트 알람", "1분 후 알람 테스트입니다"))
    }

    private fun set(context: Context, rc: Int, alarm: PlannedAlarm) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(context, rc, alarm)
        val atMs = alarm.at.toEpochMilli()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
            return
        }
        val showIntent = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        am.setAlarmClock(AlarmManager.AlarmClockInfo(atMs, showIntent), pi)
    }

    private fun cancel(context: Context, rc: Int) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            context, rc, baseIntent(context, rc),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        am.cancel(pi)
        pi.cancel()
    }

    private fun baseIntent(context: Context, rc: Int): Intent =
        Intent(context, AlarmReceiver::class.java).setAction("com.flysmart.crewwatch.ALARM_$rc")

    private fun pending(context: Context, rc: Int, alarm: PlannedAlarm): PendingIntent {
        val intent = baseIntent(context, rc)
            .putExtra(EXTRA_KIND, alarm.kind.name)
            .putExtra(EXTRA_TITLE, alarm.title)
            .putExtra(EXTRA_BODY, alarm.body)
        return PendingIntent.getBroadcast(
            context, rc, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
