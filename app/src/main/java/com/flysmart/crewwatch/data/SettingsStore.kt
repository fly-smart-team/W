package com.flysmart.crewwatch.data

import android.content.Context

enum class DepartMode(val label: String) {
    VIBRATE("진동만"),
    SOUND("소리+진동"),
    OFF("끄기"),
}

/** 개인별 알람 설정 */
data class AlarmSettings(
    val showupOffsetMin: Int = 180,   // 쇼업 몇 분 전에 알람 (기본 3시간)
    val departOffsetMin: Int = 0,     // STD 몇 분 전에 출발 알람 (기본 정각)
    val departMode: DepartMode = DepartMode.VIBRATE,
    val snoozeMin: Int = 5,
    val standbyAlarm: Boolean = false, // 스탠바이·대기·리저브 시작 전에도 알람
) {
    companion object {
        const val SHOWUP_MIN = 30
        const val SHOWUP_MAX = 360
        const val SHOWUP_STEP = 10
        const val DEPART_MAX = 60
        const val DEPART_STEP = 5
        val SNOOZE_OPTIONS = listOf(5, 10, 15)
    }
}

object SettingsStore {
    private const val PREF = "settings"

    fun load(context: Context): AlarmSettings {
        val p = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val def = AlarmSettings()
        return AlarmSettings(
            showupOffsetMin = p.getInt("showupOffsetMin", def.showupOffsetMin),
            departOffsetMin = p.getInt("departOffsetMin", def.departOffsetMin),
            departMode = runCatching { DepartMode.valueOf(p.getString("departMode", def.departMode.name)!!) }
                .getOrDefault(def.departMode),
            snoozeMin = p.getInt("snoozeMin", def.snoozeMin),
            standbyAlarm = p.getBoolean("standbyAlarm", def.standbyAlarm),
        )
    }

    fun save(context: Context, s: AlarmSettings) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putInt("showupOffsetMin", s.showupOffsetMin)
            .putInt("departOffsetMin", s.departOffsetMin)
            .putString("departMode", s.departMode.name)
            .putInt("snoozeMin", s.snoozeMin)
            .putBoolean("standbyAlarm", s.standbyAlarm)
            .apply()
    }
}
