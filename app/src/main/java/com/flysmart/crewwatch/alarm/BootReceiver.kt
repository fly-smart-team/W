package com.flysmart.crewwatch.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 워치 재부팅·앱 업데이트·시간대 변경 후 알람을 다시 걸어둠 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmScheduler.rescheduleAll(context)
    }
}
