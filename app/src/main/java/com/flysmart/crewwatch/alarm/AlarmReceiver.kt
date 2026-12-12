package com.flysmart.crewwatch.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.flysmart.crewwatch.data.AlarmKind
import com.flysmart.crewwatch.data.DepartMode
import com.flysmart.crewwatch.data.SettingsStore

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val kind = runCatching { AlarmKind.valueOf(intent.getStringExtra(AlarmScheduler.EXTRA_KIND) ?: "") }
            .getOrDefault(AlarmKind.SHOWUP)
        val title = intent.getStringExtra(AlarmScheduler.EXTRA_TITLE) ?: "알람"
        val body = intent.getStringExtra(AlarmScheduler.EXTRA_BODY) ?: ""

        if (kind == AlarmKind.DEPART) {
            val sound = SettingsStore.load(context).departMode == DepartMode.SOUND
            Notifications.showDepart(context, title, body, sound)
        } else {
            Notifications.showFullScreenAlarm(context, title, body)
        }

        // 방금 울린 알람 다음 것을 다시 걸어둠
        if (kind == AlarmKind.SHOWUP || kind == AlarmKind.STANDBY || kind == AlarmKind.DEPART) {
            AlarmScheduler.rescheduleAll(context)
        }
    }
}
