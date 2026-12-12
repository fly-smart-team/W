package com.flysmart.crewwatch.model

import java.time.Instant
import java.time.LocalDate

/** 스케줄 한 칸의 종류 */
enum class DutyType(val label: String) {
    FLIGHT("비행"),
    HOME_SBY("홈 스탠바이"),
    COMPANY_SBY("회사 대기"),
    RESERVE("리저브"),
    LAYOVER("레이오버"),
    OFF("OFF"),
}

/** 비행 한 구간 (시각은 모두 UTC 기준 Instant) */
data class Leg(
    val flt: String,
    val dep: String,
    val arr: String,
    val std: Instant,
    val sta: Instant,
    val acft: String = "",
)

/**
 * 하루치 듀티.
 * - FLIGHT: showup, legs 사용
 * - HOME_SBY / COMPANY_SBY / RESERVE: start, end 사용 (COMPANY_SBY는 place도)
 * - LAYOVER: place 사용
 */
data class Duty(
    val type: DutyType,
    val date: LocalDate,
    val showup: Instant? = null,
    val start: Instant? = null,
    val end: Instant? = null,
    val legs: List<Leg> = emptyList(),
    val place: String = "",
    val note: String = "",
) {
    val firstLeg: Leg? get() = legs.firstOrNull()
    val lastLeg: Leg? get() = legs.lastOrNull()
    val isStandbyLike: Boolean
        get() = type == DutyType.HOME_SBY || type == DutyType.COMPANY_SBY || type == DutyType.RESERVE
}
