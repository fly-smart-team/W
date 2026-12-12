package com.flysmart.crewwatch.ui

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import com.flysmart.crewwatch.alarm.AlarmScheduler
import com.flysmart.crewwatch.data.AlarmSettings
import com.flysmart.crewwatch.data.CalendarSync
import com.flysmart.crewwatch.data.DepartMode
import com.flysmart.crewwatch.data.Fmt
import com.flysmart.crewwatch.data.ScheduleRepository
import com.flysmart.crewwatch.data.SettingsStore

/** 알람 설정 화면 (오른쪽으로 밀면 닫힘) */
class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SettingsScreen() }
    }
}

@Composable
private fun SettingsScreen() {
    val context = LocalContext.current
    var s by remember { mutableStateOf(SettingsStore.load(context)) }
    var syncStatus by remember { mutableStateOf(CalendarSync.status(context)) }
    val listState = rememberScalingLazyListState()

    fun update(newS: AlarmSettings) {
        s = newS
        SettingsStore.save(context, newS)
        AlarmScheduler.rescheduleAll(context)
    }

    MaterialTheme {
        Scaffold(
            modifier = Modifier.background(Palette.Black),
            positionIndicator = { PositionIndicator(scalingLazyListState = listState) },
        ) {
            ScalingLazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item {
                    Text("알람 설정", color = Palette.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }

                item {
                    StepperRow(
                        label = "쇼업 전 알람",
                        value = Fmt.offsetLabel(s.showupOffsetMin),
                        color = Palette.Amber,
                        onMinus = {
                            update(s.copy(showupOffsetMin = (s.showupOffsetMin - AlarmSettings.SHOWUP_STEP)
                                .coerceAtLeast(AlarmSettings.SHOWUP_MIN)))
                        },
                        onPlus = {
                            update(s.copy(showupOffsetMin = (s.showupOffsetMin + AlarmSettings.SHOWUP_STEP)
                                .coerceAtMost(AlarmSettings.SHOWUP_MAX)))
                        },
                    )
                }

                item {
                    StepperRow(
                        label = "출발 알람",
                        value = if (s.departOffsetMin == 0) "STD 정각" else "STD ${s.departOffsetMin}분 전",
                        color = Palette.Cyan,
                        onMinus = {
                            update(s.copy(departOffsetMin = (s.departOffsetMin - AlarmSettings.DEPART_STEP).coerceAtLeast(0)))
                        },
                        onPlus = {
                            update(s.copy(departOffsetMin = (s.departOffsetMin + AlarmSettings.DEPART_STEP)
                                .coerceAtMost(AlarmSettings.DEPART_MAX)))
                        },
                    )
                }

                item {
                    SettingChip("출발 알람 방식", s.departMode.label) {
                        val modes = DepartMode.entries
                        update(s.copy(departMode = modes[(modes.indexOf(s.departMode) + 1) % modes.size]))
                    }
                }

                item {
                    SettingChip("스누즈", "${s.snoozeMin}분") {
                        val opts = AlarmSettings.SNOOZE_OPTIONS
                        val i = opts.indexOf(s.snoozeMin).let { if (it < 0) 0 else it }
                        update(s.copy(snoozeMin = opts[(i + 1) % opts.size]))
                    }
                }

                item {
                    SettingChip("스탠바이·리저브 알람", if (s.standbyAlarm) "켜짐 (시작 전 같은 시간)" else "꺼짐") {
                        update(s.copy(standbyAlarm = !s.standbyAlarm))
                    }
                }

                item {
                    SettingChip("구글 캘린더 동기화", syncStatus) {
                        if (CalendarSync.isConfigured) {
                            CalendarSync.syncNow(context)
                            Toast.makeText(context, "캘린더에서 스케줄을 받아옵니다", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "캘린더 주소가 설정되지 않았습니다", Toast.LENGTH_SHORT).show()
                        }
                        syncStatus = CalendarSync.status(context)
                    }
                }

                item {
                    SettingChip("테스트", "1분 후 알람 울리기") {
                        AlarmScheduler.testInOneMinute(context)
                        Toast.makeText(context, "1분 후 알람이 울립니다", Toast.LENGTH_SHORT).show()
                    }
                }

                item {
                    SettingChip("저장된 스케줄 지우기", "기본 스케줄로 되돌리기") {
                        ScheduleRepository.clear(context)
                        AlarmScheduler.rescheduleAll(context)
                        Toast.makeText(context, "저장된 스케줄을 지웠습니다", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
}

@Composable
private fun StepperRow(
    label: String,
    value: String,
    color: Color,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Palette.Card, RoundedCornerShape(26.dp))
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Button(
            onClick = onMinus,
            modifier = Modifier.size(36.dp),
            colors = ButtonDefaults.secondaryButtonColors(),
        ) { Text("−", fontSize = 18.sp) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = Palette.Gray, fontSize = 11.sp)
            Text(value, color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Button(
            onClick = onPlus,
            modifier = Modifier.size(36.dp),
            colors = ButtonDefaults.secondaryButtonColors(),
        ) { Text("+", fontSize = 18.sp) }
    }
}

@Composable
private fun SettingChip(label: String, value: String, onClick: () -> Unit) {
    Chip(
        onClick = onClick,
        label = { Text(label) },
        secondaryLabel = { Text(value) },
        colors = ChipDefaults.secondaryChipColors(),
        modifier = Modifier.fillMaxWidth(),
    )
}
