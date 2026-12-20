package app.catpause.infrastructure

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import app.catpause.domain.MonitorEvent
import kotlin.math.abs

internal class UsageEventReader(context: Context) {
    private val usageStats = context.getSystemService(UsageStatsManager::class.java)
    private val homePackage by lazy { context.packageManager.defaultHomePackage() }
    private var queryEnd: Long? = null
    private var lastObservation = 0L

    fun restart() {
        queryEnd = null
    }

    fun read(wallTime: Long, now: Long, emit: (MonitorEvent, Long) -> Unit): Long {
        // Allow the system time to record a transition before deciding whether to draw a cat.
        val until = wallTime - EVENT_DELAY_MILLIS
        val observedAt = now - EVENT_DELAY_MILLIS
        val previousEnd = queryEnd
        if (previousEnd != null &&
            abs((until - previousEnd) - (observedAt - lastObservation)) > CLOCK_JUMP_MILLIS
        ) {
            queryEnd = null
            emit(MonitorEvent.ResetUsage, observedAt)
        }
        val from = queryEnd
        if (until > (from ?: 0L)) {
            val events = usageStats.queryEvents(from ?: (until - INITIAL_LOOKBACK_MILLIS), until)
            if (events == null) {
                queryEnd = null
                emit(MonitorEvent.ResetUsage, observedAt)
            } else {
                val event = UsageEvents.Event()
                while (events.hasNextEvent() && events.getNextEvent(event)) {
                    // The initial query selects the foreground app, then starts a fresh session.
                    val eventTime = if (from == null) observedAt else {
                        (observedAt - (until - event.timeStamp)).coerceAtLeast(lastObservation)
                    }
                    event.toMonitorEvent()?.let { emit(it, eventTime) }
                }
                queryEnd = until
                lastObservation = observedAt
            }
        }

        return observedAt
    }

    private fun UsageEvents.Event.toMonitorEvent(): MonitorEvent? {
        val app = packageName
        return when (eventType) {
            UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.KEYGUARD_SHOWN ->
                MonitorEvent.ResetUsage
            UsageEvents.Event.ACTIVITY_RESUMED -> when (app) {
                null -> null
                homePackage -> MonitorEvent.Home
                else -> MonitorEvent.Resume(app, className.orEmpty())
            }
            UsageEvents.Event.ACTIVITY_PAUSED -> app?.let { MonitorEvent.Pause(it, className.orEmpty()) }
            else -> null
        }
    }

    private companion object {
        const val EVENT_DELAY_MILLIS = 250L
        const val INITIAL_LOOKBACK_MILLIS = 15_000L
        const val CLOCK_JUMP_MILLIS = 2_000L
    }
}

internal fun PackageManager.defaultHomePackage(): String? {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    return resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        ?.takeUnless { it == "android" }
}
