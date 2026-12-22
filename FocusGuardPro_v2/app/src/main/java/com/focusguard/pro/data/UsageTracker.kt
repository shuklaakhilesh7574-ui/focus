package com.focusguard.pro.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import java.util.Calendar

object UsageTracker {

    fun getTodayStartMillis(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun getAllTodayUsageSeconds(context: Context): Map<String, Long> {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val start = getTodayStartMillis()
        val end = System.currentTimeMillis()

        val events = usm.queryEvents(start, end)
        val event = UsageEvents.Event()

        val activeStart = mutableMapOf<String, Long>()
        val totalMillis = mutableMapOf<String, Long>()

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    activeStart[pkg] = event.timeStamp
                }
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> {
                    val began = activeStart.remove(pkg)
                    if (began != null && event.timeStamp >= began) {
                        totalMillis[pkg] = (totalMillis[pkg] ?: 0L) + (event.timeStamp - began)
                    }
                }
            }
        }

        for ((pkg, began) in activeStart) {
            if (end >= began) {
                totalMillis[pkg] = (totalMillis[pkg] ?: 0L) + (end - began)
            }
        }

        return totalMillis.mapValues { it.value / 1000L }
    }

    fun getTodayUsageSeconds(context: Context, packageName: String): Long {
        return getAllTodayUsageSeconds(context)[packageName] ?: 0L
    }

    fun getForegroundPackage(context: Context): String? {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val start = end - 1_800_000L
        val events = usm.queryEvents(start, end)
        val event = UsageEvents.Event()
        var lastResumedPkg: String? = null
        var lastResumedTime = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED &&
                event.timeStamp >= lastResumedTime
            ) {
                lastResumedPkg = event.packageName
                lastResumedTime = event.timeStamp
            }
        }
        if (lastResumedPkg != null) return lastResumedPkg

        val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, end - 3_600_000L, end)
        return stats?.maxByOrNull { it.lastTimeUsed }?.packageName
    }

    fun formatDuration(seconds: Long): String {
        val mins = seconds / 60
        val hrs = mins / 60
        val remMins = mins % 60
        return when {
            hrs > 0 -> "${hrs}h ${remMins}m"
            mins > 0 -> "${mins}m"
            else -> "${seconds}s"
        }
    }
}
