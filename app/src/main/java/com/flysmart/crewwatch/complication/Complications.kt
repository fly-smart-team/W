package com.flysmart.crewwatch.complication

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.flysmart.crewwatch.data.AlarmPlanner
import com.flysmart.crewwatch.data.Fmt
import com.flysmart.crewwatch.data.ScheduleLogic
import com.flysmart.crewwatch.data.ScheduleRepository
import com.flysmart.crewwatch.data.SettingsStore
import com.flysmart.crewwatch.ui.MainActivity
import com.flysmart.crewwatch.ui.SettingsActivity
import java.time.Instant
import java.time.LocalDate

/** 워치페이스 칸에 보여줄 내용: short = 짧은 칸, long = 긴 칸 */
data class CplxContent(val shortText: String, val title: String, val longText: String)

/** 4가지 컴플리케이션의 공통 동작 */
abstract class BaseComplicationService : SuspendingComplicationDataSourceService() {

    abstract val preview: CplxContent

    /** 칸을 눌렀을 때 열 화면 (기본: 앱 첫 화면) */
    open val tapActivity: Class<*> = MainActivity::class.java
    abstract fun content(context: Context, now: Instant): CplxContent?

    override fun getPreviewData(type: ComplicationType): ComplicationData? = build(type, preview)

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val c = content(applicationContext, Instant.now()) ?: return NoDataComplicationData()
        return build(request.complicationType, c)
    }

    private fun build(type: ComplicationType, c: CplxContent): ComplicationData? {
        val tap = PendingIntent.getActivity(
            this, tapActivity.name.hashCode(), Intent(this, tapActivity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val desc = PlainComplicationText.Builder(c.longText).build()
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                PlainComplicationText.Builder(c.shortText).build(), desc,
            ).setTitle(PlainComplicationText.Builder(c.title).build())
                .setTapAction(tap)
                .build()

            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
                PlainComplicationText.Builder(c.longText).build(), desc,
            ).setTitle(PlainComplicationText.Builder(c.title).build())
                .setTapAction(tap)
                .build()

            else -> null
        }
    }
}

/** 다음 비행 (또는 오늘 스탠바이·리저브) */
class FlightComplicationService : BaseComplicationService() {
    override val preview = CplxContent("KE017", "ICN-LAX", "KE017 ICN → LAX")

    override fun content(context: Context, now: Instant): CplxContent? {
        val duties = ScheduleRepository.load(context)
        val today = ScheduleLogic.today(duties, LocalDate.now())
        if (today != null && today.isStandbyLike && today.end?.isAfter(now) == true) {
            val start = today.start?.let { Fmt.local(it) } ?: ""
            val end = today.end?.let { Fmt.local(it) } ?: ""
            val short = when (today.type.name) {
                "HOME_SBY" -> "SBY"
                "COMPANY_SBY" -> "대기"
                else -> "RSV"
            }
            return CplxContent(short, "$start-$end", "${today.type.label} $start–$end")
        }
        val f = ScheduleLogic.nextFlight(duties, now) ?: return null
        // 다음에 탈 구간 (이미 출발한 구간은 건너뜀). 왕복이라도 GMP-GMP 대신 GMP-RSU 처럼 보임
        val leg = f.legs.firstOrNull { it.sta.isAfter(now) } ?: f.firstLeg ?: return null
        return CplxContent(leg.flt, "${leg.dep}-${leg.arr}", Fmt.flightLine(f))
    }
}

/** 다음 쇼업 시각 */
class ShowupComplicationService : BaseComplicationService() {
    override val preview = CplxContent("07:40", "SHOW", "쇼업 07:40")

    override fun content(context: Context, now: Instant): CplxContent? {
        val f = ScheduleLogic.nextFlight(ScheduleRepository.load(context), now) ?: return null
        val t = f.showup ?: return null
        return CplxContent(Fmt.local(t), "SHOW", "쇼업 ${Fmt.local(t)} · ${f.firstLeg?.flt ?: ""}")
    }
}

/** 다음 출발 시각 (STD) */
class DepartComplicationService : BaseComplicationService() {
    override val preview = CplxContent("09:40", "STD", "출발 STD 09:40")

    override fun content(context: Context, now: Instant): CplxContent? {
        val f = ScheduleLogic.nextFlight(ScheduleRepository.load(context), now) ?: return null
        val leg = f.legs.firstOrNull { it.std.isAfter(now) } ?: f.firstLeg ?: return null
        return CplxContent(Fmt.local(leg.std), "STD", "출발 STD ${Fmt.local(leg.std)} · ${leg.flt}")
    }
}

/** 다음 알람 */
class AlarmComplicationService : BaseComplicationService() {
    override val preview = CplxContent("04:40", "ALM", "알람 04:40")

    // ALM 칸을 누르면 알람 설정 화면이 열림
    override val tapActivity: Class<*> = SettingsActivity::class.java

    override fun content(context: Context, now: Instant): CplxContent? {
        val a = AlarmPlanner.nextAny(ScheduleRepository.load(context), SettingsStore.load(context), now) ?: return null
        return CplxContent(Fmt.local(a.at), "ALM", "알람 ${Fmt.local(a.at)} · ${a.title}")
    }
}

/** 스케줄·설정이 바뀌면 워치페이스 칸을 즉시 새로고침 */
object ComplicationUpdater {
    fun updateAll(context: Context) {
        listOf(
            FlightComplicationService::class.java,
            ShowupComplicationService::class.java,
            DepartComplicationService::class.java,
            AlarmComplicationService::class.java,
        ).forEach { cls ->
            runCatching {
                ComplicationDataSourceUpdateRequester
                    .create(context, ComponentName(context, cls))
                    .requestUpdateAll()
            }
        }
    }
}
