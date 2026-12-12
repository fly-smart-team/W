package com.flysmart.crewwatch.data

import android.content.Context
import com.flysmart.crewwatch.model.Duty
import com.flysmart.crewwatch.model.DutyType
import com.flysmart.crewwatch.model.Leg
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate

/**
 * 스케줄 저장소.
 * 지금은 저장된 스케줄이 없으면 샘플 스케줄을 보여줍니다.
 * 나중에 PDF 변환 결과(JSON)를 save()로 넣으면 실제 스케줄로 바뀝니다.
 * JSON 형식은 README의 "스케줄 데이터 형식"을 참고하세요.
 */
object ScheduleRepository {
    private const val PREF = "schedule"
    private const val KEY_JSON = "json"

    private val _version = MutableStateFlow(0)
    /** 스케줄이 바뀔 때마다 1씩 증가 → 화면이 이 값을 보고 다시 그림 */
    val version: StateFlow<Int> = _version

    fun load(context: Context): List<Duty> {
        // 1순위: 저장된 스케줄  2순위: app/src/main/assets/schedule.json  3순위: 샘플
        val json = context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_JSON, null)
            ?: readAsset(context)
        if (json.isNullOrBlank()) return SampleSchedule.build()
        return try {
            parse(json).sortedWith(compareBy({ it.date }, { it.showup ?: it.start ?: Instant.EPOCH }))
        } catch (e: Exception) {
            SampleSchedule.build()
        }
    }

    private fun readAsset(context: Context): String? = try {
        context.assets.open("schedule.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
    } catch (e: Exception) {
        null
    }

    fun save(context: Context, json: String) {
        parse(json) // 형식이 틀리면 여기서 예외가 나서 저장하지 않음
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY_JSON, json).apply()
        _version.value++
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().remove(KEY_JSON).apply()
        _version.value++
    }

    fun parse(json: String): List<Duty> {
        val root = JSONObject(json)
        val arr = root.getJSONArray("duties")
        val out = ArrayList<Duty>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out += Duty(
                type = DutyType.valueOf(o.getString("type")),
                date = LocalDate.parse(o.getString("date")),
                showup = o.instantOrNull("showup"),
                start = o.instantOrNull("start"),
                end = o.instantOrNull("end"),
                legs = o.optJSONArray("legs")?.toLegs() ?: emptyList(),
                place = o.optString("place", ""),
                note = o.optString("note", ""),
            )
        }
        return out
    }

    private fun JSONObject.instantOrNull(key: String): Instant? =
        if (has(key) && !isNull(key)) Instant.parse(getString(key)) else null

    private fun JSONArray.toLegs(): List<Leg> = (0 until length()).map { i ->
        val l = getJSONObject(i)
        Leg(
            flt = l.getString("flt"),
            dep = l.getString("dep"),
            arr = l.getString("arr"),
            std = Instant.parse(l.getString("std")),
            sta = Instant.parse(l.getString("sta")),
            acft = l.optString("acft", ""),
        )
    }
}
