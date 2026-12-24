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
    private var lastTransition = -1L
    private var nextCheck = 0L

    fun restart(since: Long = 0L) {
        lastTransition = since - 1
        queryEnd = null
    }

    fun read(wallTime: Long, now: Long, emit: (MonitorEvent, Long) -> Unit): Long? {
        // Allow the system time to record a transition before deciding whether to draw a cat.
        val until = wallTime - EVENT_DELAY_MILLIS
        val observedAt = now - EVENT_DELAY_MILLIS
        // A clock adjustment while asleep can invalidate the lock timestamp.
        if (queryEnd == null && lastTransition > wallTime) restart()
        val previousEnd = queryEnd
        if (previousEnd != null &&
            abs((until - previousEnd) - (observedAt - lastObservation)) > CLOCK_JUMP_MILLIS
        ) {
            restart()
            emit(MonitorEvent.ResetUsage, observedAt)
        }
        val from = queryEnd
        if (from != null && until <= from) return observedAt

        // On startup the foreground activity may have been open for hours.
        // Periodically overlap queries to catch transitions recorded after our last read.
        val recheck = from == null || now >= nextCheck
        val start = when {
            from == null -> maxOf(lastTransition + 1, wallTime - now, until - INITIAL_LOOKBACK_MILLIS)
            recheck -> from - 2 * CHECK_MILLIS
            else -> from
        }
        if (start >= until) return null
        // Keep the cursor and timer intact so the next poll retries the whole gap.
        val events = usageStats.queryEvents(start.coerceAtLeast(0L), until) ?: return null
        val event = UsageEvents.Event()
        val alreadySeen = lastTransition
        while (events.hasNextEvent() && events.getNextEvent(event)) {
            if (event.timeStamp <= alreadySeen) continue
            val transition = event.toMonitorEvent() ?: continue
            val time = if (from == null) observedAt else {
                (observedAt - (until - event.timeStamp)).coerceAtLeast(lastObservation)
            }
            emit(transition, time)
            lastTransition = event.timeStamp
        }
        if (recheck) nextCheck = now + CHECK_MILLIS
        queryEnd = until
        lastObservation = observedAt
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
        const val INITIAL_LOOKBACK_MILLIS = 24 * 60 * 60_000L
        const val CHECK_MILLIS = 30_000L
        const val CLOCK_JUMP_MILLIS = 2_000L
    }
}

internal fun PackageManager.defaultHomePackage(): String? {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    return resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        ?.takeUnless { it == "android" }
}
