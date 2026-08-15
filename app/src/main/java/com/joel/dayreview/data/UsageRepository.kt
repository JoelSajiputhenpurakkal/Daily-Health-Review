package com.joel.dayreview.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Process
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

/**
 * Screen time from UsageStatsManager. Foreground events are replayed rather than using
 * daily buckets, so the numbers line up with Digital Wellbeing and per-app time is exact.
 */
class UsageRepository(private val context: Context) {

    private val zone: ZoneId = ZoneId.systemDefault()

    fun hasPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun read(date: LocalDate): UsageStats {
        if (!hasPermission()) return UsageStats(granted = false)

        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = minOf(
            date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
            System.currentTimeMillis(),
        )
        if (end <= start) return UsageStats(granted = true)

        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = manager.queryEvents(start, end)

        val perPackage = mutableMapOf<String, Long>()
        val foregroundSince = mutableMapOf<String, Long>()
        var unlocks = 0
        val event = UsageEvents.Event()

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED ->
                    foregroundSince[event.packageName] = event.timeStamp

                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> {
                    foregroundSince.remove(event.packageName)?.let { since ->
                        perPackage.merge(event.packageName, event.timeStamp - since, Long::plus)
                    }
                }

                UsageEvents.Event.KEYGUARD_HIDDEN -> unlocks++
            }
        }
        // Whatever is still on screen when the window closes.
        foregroundSince.forEach { (pkg, since) -> perPackage.merge(pkg, end - since, Long::plus) }

        val launcher = defaultLauncherPackage()
        val visible = perPackage
            .filterKeys { it != context.packageName && it != launcher }
            .filterValues { it >= Duration.ofSeconds(30).toMillis() }

        val top = visible.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { AppUsage(label(it.key), Duration.ofMillis(it.value)) }

        return UsageStats(
            granted = true,
            screenTime = Duration.ofMillis(visible.values.sum()),
            unlocks = unlocks,
            topApps = top,
        )
    }

    private fun defaultLauncherPackage(): String? =
        context.packageManager
            .resolveActivity(
                android.content.Intent(android.content.Intent.ACTION_MAIN)
                    .addCategory(android.content.Intent.CATEGORY_HOME),
                PackageManager.MATCH_DEFAULT_ONLY,
            )
            ?.activityInfo
            ?.packageName

    private fun label(packageName: String): String = runCatching {
        val info: ApplicationInfo = context.packageManager.getApplicationInfo(packageName, 0)
        context.packageManager.getApplicationLabel(info).toString()
    }.getOrDefault(packageName)
}
