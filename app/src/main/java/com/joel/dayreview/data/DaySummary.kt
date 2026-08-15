package com.joel.dayreview.data

import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime

/** Everything the app knows about one day, from all three sources. */
data class DaySummary(
    val date: LocalDate,
    val health: HealthStats,
    val calendar: CalendarStats,
    val usage: UsageStats,
)

data class HealthStats(
    val available: Boolean = false,
    val granted: Boolean = false,
    val steps: Long? = null,
    val distanceMeters: Double? = null,
    val activeCalories: Double? = null,
    val averageHeartRate: Long? = null,
    val sleep: Duration? = null,
    val sleepStart: LocalTime? = null,
    val sleepEnd: LocalTime? = null,
    val workouts: List<Workout> = emptyList(),
)

data class Workout(val title: String, val duration: Duration)

data class CalendarStats(
    val granted: Boolean = false,
    val events: List<CalendarEvent> = emptyList(),
) {
    val meetingTime: Duration get() = events.fold(Duration.ZERO) { acc, e -> acc + e.duration }
    val busiestGap: CalendarEvent? get() = events.maxByOrNull { it.duration.seconds }
}

data class CalendarEvent(
    val title: String,
    val start: LocalTime,
    val end: LocalTime,
    val allDay: Boolean,
) {
    val duration: Duration
        get() = if (allDay) Duration.ZERO else Duration.between(start, end).let {
            if (it.isNegative) Duration.ZERO else it
        }
}

data class UsageStats(
    val granted: Boolean = false,
    val screenTime: Duration = Duration.ZERO,
    val unlocks: Int = 0,
    val topApps: List<AppUsage> = emptyList(),
)

data class AppUsage(val label: String, val duration: Duration)
