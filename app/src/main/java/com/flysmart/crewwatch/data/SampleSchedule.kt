package com.flysmart.crewwatch.data

import com.flysmart.crewwatch.model.Duty
import com.flysmart.crewwatch.model.DutyType
import com.flysmart.crewwatch.model.Leg
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * 시연용 샘플 스케줄. 오늘 날짜를 기준으로 매번 새로 만들어서
 * 언제 열어도 "다가오는 비행"이 보이게 합니다.
 */
object SampleSchedule {

    fun build(now: ZonedDateTime = ZonedDateTime.now()): List<Duty> {
        val zone = now.zone
        fun at(d: LocalDate, h: Int, m: Int): Instant = d.atTime(h, m).atZone(zone).toInstant()

        val list = mutableListOf<Duty>()
        var d = now.toLocalDate()

        // 이미 오늘 쇼업 시각(07:40)이 지났으면 오늘은 홈 스탠바이, 비행은 내일
        if (now.toLocalTime().isAfter(LocalTime.of(7, 40))) {
            list += Duty(DutyType.HOME_SBY, d, start = at(d, 5, 0), end = at(d, 17, 0))
            d = d.plusDays(1)
        }

        val std = at(d, 9, 40)
        list += Duty(
            type = DutyType.FLIGHT,
            date = d,
            showup = at(d, 7, 40),
            legs = listOf(Leg("KE017", "ICN", "LAX", std, std.plus(Duration.ofMinutes(630)), "B777-300ER")),
            note = "LAX 레이오버",
        )
        list += Duty(DutyType.LAYOVER, d.plusDays(1), place = "LAX")

        val d3 = d.plusDays(2)
        val rStd = at(d3, 3, 30)
        list += Duty(
            type = DutyType.FLIGHT,
            date = d3,
            showup = rStd.minus(Duration.ofMinutes(90)),
            legs = listOf(Leg("KE018", "LAX", "ICN", rStd, rStd.plus(Duration.ofMinutes(780)), "B777-300ER")),
        )
        list += Duty(DutyType.OFF, d3.plusDays(1))

        val d5 = d3.plusDays(2)
        list += Duty(DutyType.RESERVE, d5, start = at(d5, 8, 0), end = at(d5, 20, 0))
        return list
    }
}
