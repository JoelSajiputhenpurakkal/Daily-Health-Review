package com.joel.dayreview.data

import java.time.Duration
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Turns the day's raw numbers into one readable paragraph. Deliberately rule-based and offline:
 * it only mentions what it actually measured, and it comments on the numbers rather than
 * listing them (e.g. how sleep compares to 7h, screen time to 3h).
 */
object SummaryComposer {

    // Resolved per call so a locale change at runtime is picked up.
    private val timeFormat: DateTimeFormatter
        get() = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

    fun compose(day: DaySummary): String {
        val parts = mutableListOf<String>()

        sleepSentence(day.health)?.let { parts += it }
        calendarSentence(day.calendar)?.let { parts += it }
        movementSentence(day.health)?.let { parts += it }
        screenSentence(day.usage)?.let { parts += it }
        closingSentence(day)?.let { parts += it }

        if (parts.isEmpty()) {
            return "No data for ${day.date}. Grant Health Connect, calendar and usage access, " +
                "and the review will fill itself in tomorrow night."
        }
        return parts.joinToString(" ")
    }

    fun headline(day: DaySummary): String {
        val steps = day.health.steps
        val screen = day.usage.screenTime
        return when {
            steps != null && steps >= 10_000 -> "Strong day on your feet"
            day.health.sleep != null && day.health.sleep < Duration.ofHours(6) -> "Short night, long day"
            screen > Duration.ofHours(6) -> "A heavily screen-lit day"
            day.calendar.meetingTime > Duration.ofHours(5) -> "The calendar owned today"
            steps != null && steps < 3_000 -> "A quiet, seated day"
            else -> "Day in review"
        }
    }

    private fun sleepSentence(health: HealthStats): String? {
        val sleep = health.sleep ?: return null
        val quality = when {
            sleep >= Duration.ofHours(8) -> "a genuinely full night"
            sleep >= Duration.ofHours(7) -> "a solid night"
            sleep >= Duration.ofHours(6) -> "slightly under the 7h mark"
            else -> "well short of what you need"
        }
        val window = if (health.sleepStart != null && health.sleepEnd != null) {
            " (${health.sleepStart.format(timeFormat)} to ${health.sleepEnd.format(timeFormat)})"
        } else {
            ""
        }
        return "You slept ${sleep.humanize()}$window — $quality."
    }

    private fun calendarSentence(calendar: CalendarStats): String? {
        if (!calendar.granted) return null
        val timed = calendar.events.filterNot { it.allDay }
        if (timed.isEmpty()) {
            return if (calendar.events.isEmpty()) "The calendar was clear." else null
        }
        val meetings = calendar.meetingTime
        val longest = calendar.busiestGap
        val tail = if (longest != null && longest.duration >= Duration.ofHours(1)) {
            ", the longest being \"${longest.title}\" at ${longest.start.format(timeFormat)}"
        } else {
            ""
        }
        return "You had ${timed.size} scheduled ${plural(timed.size, "event")} totalling " +
            "${meetings.humanize()}$tail."
    }

    private fun movementSentence(health: HealthStats): String? {
        val steps = health.steps ?: return null
        val distance = health.distanceMeters?.let { " (%.1f km)".format(Locale.getDefault(), it / 1000) } ?: ""
        val verdict = when {
            steps >= 12_000 -> "well past a normal active day"
            steps >= 8_000 -> "a properly active day"
            steps >= 5_000 -> "moderate movement"
            else -> "a low-movement day"
        }
        val workout = health.workouts.maxByOrNull { it.duration.seconds }
        val workoutText = workout?.let { " You logged ${it.title.lowercase(Locale.getDefault())} for ${it.duration.humanize()}." } ?: ""
        val heart = health.averageHeartRate?.let { " Average heart rate sat at $it bpm." } ?: ""
        return "You walked ${"%,d".format(Locale.getDefault(), steps)} steps$distance — $verdict.$workoutText$heart"
    }

    private fun screenSentence(usage: UsageStats): String? {
        if (!usage.granted || usage.screenTime.isZero) return null
        val top = usage.topApps.firstOrNull()
        val share = top?.let {
            val pct = (it.duration.seconds.toDouble() / usage.screenTime.seconds * 100).roundToInt()
            ", ${it.duration.humanize()} of it in ${it.label}${if (pct >= 25) " alone ($pct%)" else ""}"
        } ?: ""
        val unlocks = if (usage.unlocks > 0) " You picked the phone up ${usage.unlocks} times." else ""
        return "Screen time came to ${usage.screenTime.humanize()}$share.$unlocks"
    }

    private fun closingSentence(day: DaySummary): String? {
        val sleep = day.health.sleep
        val steps = day.health.steps
        val screen = day.usage.screenTime
        return when {
            sleep != null && sleep < Duration.ofHours(6) && screen > Duration.ofHours(4) ->
                "Worth an earlier phone-down tonight — the short sleep and the screen hours are related."
            steps != null && steps < 3_000 && day.calendar.meetingTime > Duration.ofHours(4) ->
                "A desk-bound day; a walk between tomorrow's meetings would balance it out."
            sleep != null && sleep >= Duration.ofHours(7) && steps != null && steps >= 8_000 ->
                "Rest and movement both landed today — repeat this one."
            else -> null
        }
    }

    private fun plural(count: Int, word: String) = if (count == 1) word else "${word}s"
}

fun Duration.humanize(): String {
    val hours = toHours()
    val minutes = toMinutes() % 60
    return when {
        hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
        hours > 0 -> "${hours}h"
        else -> "${minutes}m"
    }
}
