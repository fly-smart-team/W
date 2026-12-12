package com.flysmart.crewwatch.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.wear.ambient.AmbientLifecycleObserver
import com.flysmart.crewwatch.alarm.AlarmScheduler
import com.flysmart.crewwatch.alarm.Notifications
import com.flysmart.crewwatch.data.CalendarSync

class MainActivity : ComponentActivity() {

    // 설정 화면에서 돌아오면 다시 읽도록 하는 신호
    private val refresh = mutableIntStateOf(0)

    // 상시표시(AOD) 상태: 손목을 내리면 true, 1분마다 ambientTick 증가
    private val ambient = mutableStateOf(false)
    private val ambientTick = mutableIntStateOf(0)

    private val ambientCallback = object : AmbientLifecycleObserver.AmbientLifecycleCallback {
        override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
            ambient.value = true
        }

        override fun onExitAmbient() {
            ambient.value = false
            refresh.intValue++
        }

        override fun onUpdateAmbient() {
            ambientTick.intValue++
        }
    }

    private val ambientObserver = AmbientLifecycleObserver(this, ambientCallback)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycle.addObserver(ambientObserver)
        Notifications.ensureChannels(this)
        CalendarSync.schedulePeriodic(this)
        CalendarSync.syncNow(this)

        setContent {
            val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            HomeScreen(
                refresh = refresh.intValue,
                ambient = ambient.value,
                ambientTick = ambientTick.intValue,
                onOpenSettings = { startActivity(Intent(this, SettingsActivity::class.java)) },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        AlarmScheduler.rescheduleAll(this)
        refresh.intValue++
    }
}
