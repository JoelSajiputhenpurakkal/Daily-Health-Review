package com.joel.dayreview.data

import android.content.Context
import java.time.LocalDate

/** Fans out to the three sources and assembles the day. */
class DayRepository(context: Context) {

    private val app = context.applicationContext
    val health = HealthRepository(app)
    val calendar = CalendarRepository(app)
    val usage = UsageRepository(app)

    suspend fun load(date: LocalDate = LocalDate.now()): DaySummary = DaySummary(
        date = date,
        health = runCatching { health.read(date) }.getOrElse { HealthStats(available = health.available) },
        calendar = runCatching { calendar.read(date) }.getOrElse { CalendarStats() },
        usage = runCatching { usage.read(date) }.getOrElse { UsageStats() },
    )
}
