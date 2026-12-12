package com.flysmart.crewwatch.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.flysmart.crewwatch.BuildConfig
import com.flysmart.crewwatch.alarm.AlarmScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * 구글 캘린더 연동.
 * Apps Script 웹 앱(server/calendar_feed.gs)이 내보내는 JSON을 받아 스케줄로 저장합니다.
 * 주소는 local.properties 의 calendar.url 로 정합니다.
 */
object CalendarSync {
    private const val PREF = "sync"
    private const val WORK_PERIODIC = "calendar_sync"
    private const val WORK_NOW = "calendar_sync_now"

    val isConfigured: Boolean get() = BuildConfig.CALENDAR_URL.isNotBlank()

    /** 1시간마다 자동 동기화 등록 */
    fun schedulePeriodic(context: Context) {
        if (!isConfigured) return
        val req = PeriodicWorkRequestBuilder<CalendarSyncWorker>(1, TimeUnit.HOURS)
            .setConstraints(networkConstraint())
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(WORK_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** 지금 바로 한 번 동기화 */
    fun syncNow(context: Context) {
        if (!isConfigured) return
        val req = OneTimeWorkRequestBuilder<CalendarSyncWorker>()
            .setConstraints(networkConstraint())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NOW, ExistingWorkPolicy.REPLACE, req)
    }

    private fun networkConstraint(): Constraints =
        Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** 설정 화면에 보여줄 상태 문구 */
    fun status(context: Context): String {
        if (!isConfigured) return "미설정 (README 참고)"
        val p = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val last = p.getLong("lastOk", 0L)
        val err = p.getString("lastError", null)
        val lastText = if (last == 0L) "아직 없음" else "마지막 ${Fmt.local(Instant.ofEpochMilli(last))}"
        return if (err.isNullOrBlank()) lastText else "$lastText · 오류: $err"
    }

    /** 실제 내려받기 (백그라운드 스레드에서 호출) */
    fun fetchAndSave(context: Context) {
        val p = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        try {
            val conn = (URL(BuildConfig.CALENDAR_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                instanceFollowRedirects = true
            }
            val body = try {
                if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                conn.disconnect()
            }
            if (body.contains("\"error\"")) error("토큰 확인 필요")
            ScheduleRepository.save(context, body) // 형식이 틀리면 예외
            p.edit().putLong("lastOk", System.currentTimeMillis()).remove("lastError").apply()
            AlarmScheduler.rescheduleAll(context)
        } catch (e: Exception) {
            p.edit().putString("lastError", e.message ?: e.javaClass.simpleName).apply()
            throw e
        }
    }
}

class CalendarSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            CalendarSync.fetchAndSave(applicationContext)
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
