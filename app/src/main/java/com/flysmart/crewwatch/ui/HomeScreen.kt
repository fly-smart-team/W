package com.flysmart.crewwatch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import com.flysmart.crewwatch.data.AlarmPlanner
import com.flysmart.crewwatch.data.AlarmSettings
import com.flysmart.crewwatch.data.Fmt
import com.flysmart.crewwatch.data.PlannedAlarm
import com.flysmart.crewwatch.data.ScheduleLogic
import com.flysmart.crewwatch.data.ScheduleRepository
import com.flysmart.crewwatch.data.SettingsStore
import com.flysmart.crewwatch.model.Duty
import com.flysmart.crewwatch.model.DutyType
import com.flysmart.crewwatch.model.Leg
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private val HM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun HomeScreen(
    refresh: Int,
    ambient: Boolean = false,
    ambientTick: Int = 0,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val version by ScheduleRepository.version.collectAsState()
    val duties = remember(refresh, version) { ScheduleRepository.load(context) }
    val settings = remember(refresh) { SettingsStore.load(context) }

    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = ZonedDateTime.now()
            delay(1000L - System.currentTimeMillis() % 1000L)
        }
    }

    // 상시표시 중에는 1분마다 오는 ambientTick 으로 시각을 갱신
    val ambientNow = remember(ambientTick, ambient) { ZonedDateTime.now() }
    if (ambient) {
        AmbientHero(ambientNow, duties, settings)
        return
    }

    val nowI = now.toInstant()
    val today = now.toLocalDate()
    val focusDuty = ScheduleLogic.focus(duties, today, nowI)
    val nextWork = focusDuty?.let { ScheduleLogic.nextWorking(duties, it.date) }
    val nextFlight = ScheduleLogic.nextFlight(duties, nowI)
    val upcoming = ScheduleLogic.upcoming(duties, today)
    val nextAlarm = AlarmPlanner.nextAny(duties, settings, nowI)

    val listState = rememberScalingLazyListState()
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp

    MaterialTheme {
        Scaffold(
            modifier = Modifier.background(Palette.Black),
            positionIndicator = { PositionIndicator(scalingLazyListState = listState) },
        ) {
            ScalingLazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                autoCentering = AutoCenteringParams(itemIndex = 0),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item {
                    Hero(
                        now = now,
                        todayDuty = focusDuty,
                        nextWork = nextWork,
                        nextAlarm = nextAlarm,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(screenHeight),
                    )
                }

                if (nextFlight != null) {
                    item { SectionTitle("비행 계획 · ${Fmt.day(nextFlight.date)}") }
                    items(nextFlight.legs) { leg -> LegCard(leg) }
                }

                if (upcoming.isNotEmpty()) {
                    item { SectionTitle("다가오는 일정") }
                    items(upcoming) { d -> UpcomingRow(d) }
                }

                item {
                    Chip(
                        onClick = onOpenSettings,
                        label = { Text("알람 설정") },
                        secondaryLabel = {
                            Text("쇼업 ${Fmt.offsetLabel(settings.showupOffsetMin)} · ${settings.departMode.label}")
                        },
                        colors = ChipDefaults.secondaryChipColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/** 첫 화면: 가운데 큰 현재 시각 + 오늘 듀티 + 다음 알람 */
@Composable
private fun Hero(
    now: ZonedDateTime,
    todayDuty: Duty?,
    nextWork: Duty?,
    nextAlarm: PlannedAlarm?,
    modifier: Modifier = Modifier,
) {
    val nowI = now.toInstant()
    Column(
        modifier = modifier.padding(horizontal = 22.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val today = now.toLocalDate()
        val focusDate = todayDuty?.date ?: today
        val dayTag = when (focusDate) {
            today -> "${Fmt.day(today)} · TODAY"
            today.plusDays(1) -> "${Fmt.day(focusDate)} · 내일"
            else -> "${Fmt.day(focusDate)} · 다음 근무"
        }
        Text(dayTag, color = if (focusDate != today) Palette.Cyan else Palette.Gray, fontSize = 11.sp)
        DutyHeader(todayDuty)
        Text(
            HM.format(now),
            color = Palette.White,
            fontSize = 46.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
        Text("${Fmt.zoneLabel(nowI)} · ${Fmt.utc(nowI)}", color = Palette.Gray, fontSize = 11.sp)
        Spacer(Modifier.height(6.dp))

        when {
            todayDuty != null && todayDuty.type == DutyType.FLIGHT -> FlightTimes(todayDuty, nowI)
            todayDuty != null && todayDuty.isStandbyLike -> {
                StandbyInfo(todayDuty, nowI)
                NextLine(nextWork)
            }
            else -> NextLine(nextWork)
        }

        if (nextAlarm != null) {
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .background(Palette.AmberBg, RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(
                    "알람 ${Fmt.local(nextAlarm.at)} · ${Fmt.until(nowI, nextAlarm.at)}",
                    color = Palette.Amber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun DutyHeader(d: Duty?) {
    if (d == null || d.type == DutyType.OFF) {
        Text("OFF", color = Palette.Dim, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        return
    }
    when (d.type) {
        DutyType.FLIGHT ->
            Text(
                Fmt.flightLine(d),
                color = Palette.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        DutyType.LAYOVER ->
            Text("레이오버 ${d.place}", color = Palette.Gray, fontSize = 13.sp)
        else -> Box(
            modifier = Modifier
                .background(Palette.dutyBg(d.type), RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = 2.dp),
        ) {
            Text(d.type.label, color = Palette.dutyColor(d.type), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun FlightTimes(d: Duty, now: Instant) {
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        d.showup?.let { TimeCell("쇼업", it, Palette.Cyan, now) }
        d.firstLeg?.let { TimeCell("출발 STD", it.std, Palette.White, now) }
    }
}

@Composable
private fun TimeCell(label: String, t: Instant, color: Color, now: Instant) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Palette.Gray, fontSize = 10.sp)
        Text(
            Fmt.local(t),
            color = color,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
        Text(Fmt.until(now, t), color = Palette.Dim, fontSize = 9.sp)
    }
}

@Composable
private fun StandbyInfo(d: Duty, now: Instant) {
    val start = d.start
    val end = d.end
    if (start == null || end == null) return
    Text(
        "${Fmt.local(start)} – ${Fmt.local(end)}",
        color = Palette.White,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
    )
    val status = when {
        now.isBefore(start) -> "시작까지 ${Fmt.until(now, start).removeSuffix(" 후")}"
        now.isBefore(end) -> "남은 시간 ${Fmt.until(now, end).removeSuffix(" 후")}"
        else -> "종료"
    }
    Text(status, color = Palette.dutyColor(d.type), fontSize = 11.sp)
}

@Composable
private fun NextLine(next: Duty?) {
    if (next == null) return
    Spacer(Modifier.height(4.dp))
    Text(
        "다음 · ${Fmt.day(next.date)}\n${Fmt.dutyLine(next)}",
        color = Palette.Gray,
        fontSize = 10.sp,
        textAlign = TextAlign.Center,
        lineHeight = 13.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        color = Palette.Gray,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun LegCard(leg: Leg) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Palette.Card, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(leg.flt, color = Palette.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(leg.acft, color = Palette.Gray, fontSize = 11.sp)
        }
        Text(
            "${leg.dep} ${Fmt.local(leg.std)} → ${leg.arr} ${Fmt.local(leg.sta)}",
            color = Palette.Cyan,
            fontSize = 13.sp,
            fontFamily = FontFamily.Monospace,
        )
        Text(
            "${Fmt.utc(leg.std)} → ${Fmt.utc(leg.sta)} · 블록 ${Fmt.block(leg.std, leg.sta)}",
            color = Palette.Dim,
            fontSize = 10.sp,
        )
    }
}

@Composable
private fun UpcomingRow(d: Duty) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Palette.Card, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(28.dp)
                .background(Palette.dutyColor(d.type), RoundedCornerShape(2.dp)),
        )
        Spacer(Modifier.width(8.dp))
        Column {
            Text(Fmt.day(d.date), color = Palette.Gray, fontSize = 10.sp)
            Text(
                Fmt.dutyLine(d),
                color = Palette.White,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 상시표시(AOD) 화면: 화면 손상을 막기 위해 검은 바탕에 글자만, 색 배경 없이.
 */
@Composable
private fun AmbientHero(now: ZonedDateTime, duties: List<Duty>, settings: AlarmSettings) {
    val nowI = now.toInstant()
    val today = now.toLocalDate()
    val focus = ScheduleLogic.focus(duties, today, nowI)
    val alarm = AlarmPlanner.nextAny(duties, settings, nowI)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Palette.Black)
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val dayLabel = Fmt.day(focus?.date ?: today)
        Text(dayLabel, color = Palette.Dim, fontSize = 11.sp)
        if (focus != null) {
            val line = when (focus.type) {
                DutyType.FLIGHT -> Fmt.flightLine(focus)
                else -> Fmt.dutyLine(focus)
            }
            Text(line, color = Palette.Gray, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            HM.format(now),
            color = Palette.White,
            fontSize = 46.sp,
            fontWeight = FontWeight.Normal,
            fontFamily = FontFamily.Monospace,
        )
        Text("${Fmt.zoneLabel(nowI)} · ${Fmt.utc(nowI)}", color = Palette.Dim, fontSize = 11.sp)
        if (focus != null && focus.type == DutyType.FLIGHT) {
            Spacer(Modifier.height(6.dp))
            val show = focus.showup?.let { "SHOW ${Fmt.local(it)}" } ?: ""
            val std = focus.firstLeg?.let { "STD ${Fmt.local(it.std)}" } ?: ""
            Text("$show   $std", color = Palette.Gray, fontSize = 14.sp, fontFamily = FontFamily.Monospace)
        }
        if (alarm != null) {
            Spacer(Modifier.height(4.dp))
            Text("ALM ${Fmt.local(alarm.at)}", color = Palette.Dim, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
        }
    }
}
