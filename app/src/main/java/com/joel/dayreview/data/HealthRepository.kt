package com.joel.dayreview.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.aggregate.AggregationResult
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Reads the day's body metrics out of Health Connect. Any wearable that writes there works —
 * a Huawei band reaches it through Health Sync, which mirrors Huawei Health into Health Connect.
 */
class HealthRepository(private val context: Context) {

    private val zone: ZoneId = ZoneId.systemDefault()

    private val client: HealthConnectClient? by lazy {
        if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) {
            HealthConnectClient.getOrCreate(context)
        } else {
            null
        }
    }

    val available: Boolean get() = client != null

    suspend fun hasPermissions(): Boolean {
        val granted = client?.permissionController?.getGrantedPermissions() ?: return false
        return granted.containsAll(PERMISSIONS)
    }

    suspend fun read(date: LocalDate): HealthStats {
        val hc = client ?: return HealthStats(available = false)
        if (!hasPermissions()) return HealthStats(available = true, granted = false)

        val dayRange = TimeRangeFilter.between(date.atStartOfDay(), date.plusDays(1).atStartOfDay())

        val totals: AggregationResult = hc.aggregate(
            AggregateRequest(
                metrics = setOf(
                    StepsRecord.COUNT_TOTAL,
                    DistanceRecord.DISTANCE_TOTAL,
                    TotalCaloriesBurnedRecord.ENERGY_TOTAL,
                    HeartRateRecord.BPM_AVG,
                ),
                timeRangeFilter = dayRange,
            )
        )

        // Sleep for "today" is the night that ended this morning, so look back to yesterday noon.
        val sleepRange = TimeRangeFilter.between(
            date.minusDays(1).atTime(12, 0),
            date.atTime(LocalTime.NOON),
        )
        val sessions = hc.readRecords(ReadRecordsRequest(SleepSessionRecord::class, sleepRange)).records
        val sleepTotal = sessions.fold(Duration.ZERO) { acc, s -> acc + Duration.between(s.startTime, s.endTime) }
        val firstSleep = sessions.minByOrNull { it.startTime }
        val lastSleep = sessions.maxByOrNull { it.endTime }

        val exercises = hc.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, dayRange)).records
            .map { session ->
                Workout(
                    title = session.title ?: ExerciseTitles.of(session.exerciseType),
                    duration = Duration.between(session.startTime, session.endTime),
                )
            }
            .filter { it.duration >= Duration.ofMinutes(1) }

        return HealthStats(
            available = true,
            granted = true,
            steps = totals[StepsRecord.COUNT_TOTAL],
            distanceMeters = totals[DistanceRecord.DISTANCE_TOTAL]?.inMeters,
            activeCalories = totals[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories,
            averageHeartRate = totals[HeartRateRecord.BPM_AVG],
            sleep = sleepTotal.takeIf { !it.isZero },
            sleepStart = firstSleep?.startTime?.let { LocalDateTime.ofInstant(it, zone).toLocalTime() },
            sleepEnd = lastSleep?.endTime?.let { LocalDateTime.ofInstant(it, zone).toLocalTime() },
            workouts = exercises,
        )
    }

    companion object {
        val PERMISSIONS: Set<String> = setOf(
            HealthPermission.getReadPermission(StepsRecord::class),
            HealthPermission.getReadPermission(SleepSessionRecord::class),
            HealthPermission.getReadPermission(HeartRateRecord::class),
            HealthPermission.getReadPermission(DistanceRecord::class),
            HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
            HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        )

        const val HEALTH_CONNECT_PACKAGE = "com.google.android.apps.healthdata"
    }
}

private object ExerciseTitles {
    fun of(type: Int): String = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Walk"
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "Run"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING,
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "Cycle"
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL,
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "Swim"
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
        ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "Strength training"
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Yoga"
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Hike"
        else -> "Workout"
    }
}
