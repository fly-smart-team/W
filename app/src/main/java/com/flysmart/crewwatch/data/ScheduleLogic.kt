package com.flysmart.crewwatch.data

import com.flysmart.crewwatch.model.Duty
import com.flysmart.crewwatch.model.DutyType
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 화면·알람·컴플리케이션이 같이 쓰는 스케줄 계산 */
object ScheduleLogic {

    fun today(duties: List<Duty>, date: LocalDate): Duty? = duties.firstOrNull { it.date == date }

    /** date 이후의 일정 (오늘 제외) */
    fun upcoming(duties: List<Duty>, date: LocalDate, limit: Int = 6): List<Duty> =
        duties.filter { it.date.isAfter(date) }.take(limit)

    /** date 이후 첫 근무 (OFF·레이오버 제외) */
    fun nextWorking(duties: List<Duty>, date: LocalDate): Duty? =
        duties.firstOrNull { it.date.isAfter(date) && it.type != DutyType.OFF && it.type != DutyType.LAYOVER }

    /** 듀티가 이미 끝났는지 (비행은 마지막 도착, 스탠바이·리저브는 종료 시각 기준) */
    fun isFinished(d: Duty, now: Instant): Boolean = when (d.type) {
        DutyType.FLIGHT -> d.lastLeg?.sta?.isBefore(now) ?: false
        DutyType.HOME_SBY, DutyType.COMPANY_SBY, DutyType.RESERVE -> d.end?.isBefore(now) ?: false
        DutyType.LAYOVER, DutyType.OFF -> true
    }

    /**
     * 첫 화면에 크게 보여줄 듀티.
     * 오늘 듀티가 진행 중이거나 남아 있으면 오늘 것, 이미 끝났거나 OFF면 다음 근무.
     */
    fun focus(duties: List<Duty>, date: LocalDate, now: Instant): Duty? {
        val t = today(duties, date)
        if (t != null && !isFinished(t, now)) return t
        return nextWorking(duties, date)
    }

    /** 아직 끝나지 않은 가장 가까운 비행 */
    fun nextFlight(duties: List<Duty>, now: Instant): Duty? =
        duties.firstOrNull { it.type == DutyType.FLIGHT && (it.lastLeg?.sta ?: Instant.EPOCH).isAfter(now) }
}

enum class AlarmKind { SHOWUP, STANDBY, DEPART, SNOOZE, TEST }

data class PlannedAlarm(
    val kind: AlarmKind,
    val at: Instant,        // 알람이 울릴 시각
    val event: Instant,     // 기준 이벤트 시각 (쇼업, STD 등)
    val title: String,
    val body: String,
)

object AlarmPlanner {

    /** 다음 쇼업(또는 스탠바이) 알람 */
    fun nextShowup(duties: List<Duty>, s: AlarmSettings, now: Instant): PlannedAlarm? {
        val offset = Duration.ofMinutes(s.showupOffsetMin.toLong())
        return duties.mapNotNull { d ->
            when {
                d.type == DutyType.FLIGHT && d.showup != null -> PlannedAlarm(
                    AlarmKind.SHOWUP, d.showup.minus(offset), d.showup,
                    "쇼업 ${Fmt.offsetLabel(s.showupOffsetMin)}",
                    "${Fmt.flightLine(d)}\n쇼업 ${Fmt.local(d.showup)} · 출발 ${d.firstLeg?.let { Fmt.local(it.std) } ?: "-"}",
                )
                d.isStandbyLike && s.standbyAlarm && d.start != null -> PlannedAlarm(
                    AlarmKind.STANDBY, d.start.minus(offset), d.start,
                    "${d.type.label} ${Fmt.offsetLabel(s.showupOffsetMin)}",
                    "${d.type.label} ${Fmt.local(d.start)} – ${d.end?.let { Fmt.local(it) } ?: ""}",
                )
                else -> null
            }
        }.filter { it.at.isAfter(now) }.minByOrNull { it.at }
    }

    /** 다음 출발(STD) 알람 */
    fun nextDepart(duties: List<Duty>, s: AlarmSettings, now: Instant): PlannedAlarm? {
        if (s.departMode == DepartMode.OFF) return null
        val offset = Duration.ofMinutes(s.departOffsetMin.toLong())
        return duties.filter { it.type == DutyType.FLIGHT }.flatMap { it.legs }.map { leg ->
            PlannedAlarm(
                AlarmKind.DEPART, leg.std.minus(offset), leg.std,
                if (s.departOffsetMin == 0) "출발 시각 · STD" else "STD ${s.departOffsetMin}분 전",
                "${leg.flt} ${leg.dep} → ${leg.arr}\nSTD ${Fmt.local(leg.std)}",
            )
        }.filter { it.at.isAfter(now) }.minByOrNull { it.at }
    }

    /** 화면·컴플리케이션에 보여줄 "다음 알람" */
    fun nextAny(duties: List<Duty>, s: AlarmSettings, now: Instant): PlannedAlarm? =
        listOfNotNull(nextShowup(duties, s, now), nextDepart(duties, s, now)).minByOrNull { it.at }
}

/** 시각·문구 포맷 */
object Fmt {
    private val hm: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val dayFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("M.d (E)", Locale.KOREAN)
    private val zoneName: DateTimeFormatter = DateTimeFormatter.ofPattern("zzz", Locale.ENGLISH)

    fun local(i: Instant, zone: ZoneId = ZoneId.systemDefault()): String = hm.format(i.atZone(zone))
    fun utc(i: Instant): String = hm.format(i.atZone(ZoneOffset.UTC)) + "Z"
    fun day(d: LocalDate): String = dayFmt.format(d)
    fun zoneLabel(i: Instant, z: ZoneId = ZoneId.systemDefault()): String = zoneName.format(i.atZone(z))

    fun until(now: Instant, t: Instant): String {
        val m = Duration.between(now, t).toMinutes()
        return when {
            m < 0 -> "지남"
            m < 60 -> "${m}분 후"
            else -> "${m / 60}시간 ${m % 60}분 후"
        }
    }

    fun offsetLabel(min: Int): String = when {
        min < 60 -> "${min}분 전"
        min % 60 == 0 -> "${min / 60}시간 전"
        else -> "${min / 60}시간 ${min % 60}분 전"
    }

    fun block(dep: Instant, arr: Instant): String {
        val m = Duration.between(dep, arr).toMinutes()
        return "%d:%02d".format(m / 60, m % 60)
    }

    fun flightLine(d: Duty): String {
        val first = d.firstLeg ?: return d.type.label
        val sep = if (d.legs.size > 1) "-" else " → "
        val route = (listOf(first.dep) + d.legs.map { it.arr }).joinToString(sep)
        return "${first.flt} $route"
    }

    /** 일정 목록용 한 줄 설명 */
    fun dutyLine(d: Duty): String = when (d.type) {
        DutyType.FLIGHT -> "${flightLine(d)} · 쇼업 ${d.showup?.let { local(it) } ?: "-"}"
        DutyType.HOME_SBY, DutyType.COMPANY_SBY, DutyType.RESERVE ->
            "${d.type.label} ${d.start?.let { local(it) } ?: ""}–${d.end?.let { local(it) } ?: ""}"
        DutyType.LAYOVER -> "레이오버 ${d.place}"
        DutyType.OFF -> "OFF"
    }
}
