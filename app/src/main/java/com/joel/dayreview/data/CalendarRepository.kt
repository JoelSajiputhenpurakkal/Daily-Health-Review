package com.joel.dayreview.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Pulls the day's events straight from the system calendar provider — no account wiring needed. */
class CalendarRepository(private val context: Context) {

    private val zone: ZoneId = ZoneId.systemDefault()

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    fun read(date: LocalDate): CalendarStats {
        if (!hasPermission()) return CalendarStats(granted = false)

        val dayStart = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().apply {
            ContentUris.appendId(this, dayStart)
            ContentUris.appendId(this, dayEnd)
        }.build()

        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.STATUS,
        )

        val events = mutableListOf<CalendarEvent>()
        context.contentResolver.query(
            uri,
            projection,
            "${CalendarContract.Instances.VISIBLE} = 1",
            null,
            "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val status = cursor.getInt(4)
                if (status == CalendarContract.Instances.STATUS_CANCELED) continue
                val allDay = cursor.getInt(3) == 1
                events += CalendarEvent(
                    title = cursor.getString(0)?.takeIf { it.isNotBlank() } ?: "(no title)",
                    start = cursor.getLong(1).toLocalTime(),
                    end = cursor.getLong(2).toLocalTime(),
                    allDay = allDay,
                )
            }
        }

        return CalendarStats(granted = true, events = events)
    }

    private fun Long.toLocalTime(): LocalTime =
        Instant.ofEpochMilli(this).atZone(zone).toLocalTime()
}
