package app.catpause.domain

internal sealed interface MonitorEvent {
    data class Resume(val app: String, val activity: String) : MonitorEvent
    data class Pause(val app: String, val activity: String) : MonitorEvent
    data object Home : MonitorEvent
    data object ResetUsage : MonitorEvent
}

internal sealed interface BreakDisplay {
    data object Hidden : BreakDisplay
    data object Unchanged : BreakDisplay
    data class Visible(val remainingMillis: Long) : BreakDisplay
}

internal class MonitorStateMachine {
    private sealed interface Visit {
        data object Idle : Visit
        data class Active(val app: String, val activity: String) : Visit
        // A pause alone can be an in-app transition. Only another app confirms a switch.
        data class Paused(val app: String, val since: Long, val awaySince: Long?) : Visit
    }

    private var visit: Visit = Visit.Idle
    private val sessions = mutableMapOf<String, UsageSession>()
    val activeApp get() = (visit as? Visit.Active)?.app
    private val target: String?
        get() = when (val current = visit) {
            Visit.Idle -> null
            is Visit.Active -> current.app
            is Visit.Paused -> current.app
        }

    fun reset() {
        sessions.values.forEach(UsageSession::resetUsage)
        leave()
    }

    fun retainTargets(apps: Set<String>) {
        if (target !in apps) leave()
        sessions.keys.retainAll(apps)
    }

    fun acknowledgeInterruption() {
        sessions[target]?.acknowledgeInterruption()
    }

    fun accept(event: MonitorEvent, time: Long, limits: Map<String, Int>): BreakDisplay {
        confirmSwitch(time)
        when (event) {
            MonitorEvent.ResetUsage -> reset()
            MonitorEvent.Home -> {
                sessions[target]?.pause(time)
                leave()
            }
            is MonitorEvent.Pause -> {
                if (visit == Visit.Active(event.app, event.activity)) {
                    sessions.getValue(event.app).pause(time)
                    visit = Visit.Paused(event.app, time, null)
                }
                return BreakDisplay.Unchanged
            }
            is MonitorEvent.Resume -> {
                val previous = visit
                val app = target
                if (event.app == app) {
                    val gap = (previous as? Visit.Paused)?.since
                    val start = gap?.takeIf { time - it < GRACE_MILLIS } ?: time
                    sessions.getValue(app).enter(start)
                    visit = Visit.Active(app, event.activity)
                    return BreakDisplay.Unchanged
                }
                sessions[app]?.pause(time)
                if ((limits[event.app] ?: 0) > 0) {
                    leave()
                    sessions.getOrPut(event.app, ::UsageSession).enter(time)
                    visit = Visit.Active(event.app, event.activity)
                } else if (app != null) {
                    val paused = previous as? Visit.Paused
                    visit = Visit.Paused(app, paused?.since ?: time, paused?.awaySince ?: time)
                }
            }
        }
        return BreakDisplay.Hidden
    }

    // Usage events arrive late. Measure usage at the observation time, but give the
    // user the full break starting when the overlay is actually requested.
    fun tick(
        observedAt: Long, now: Long, limits: Map<String, Int>, excluded: Boolean = false
    ): BreakDisplay {
        confirmSwitch(observedAt)
        val session = sessions[target] ?: return BreakDisplay.Hidden
        val remaining = session.breakRemaining(now)
        return when (val current = visit) {
            Visit.Idle -> BreakDisplay.Hidden
            is Visit.Paused -> if (remaining > 0 && current.awaySince == null &&
                observedAt - current.since < GRACE_MILLIS
            ) BreakDisplay.Unchanged else BreakDisplay.Hidden
            is Visit.Active -> {
                if (excluded) {
                    session.pause(observedAt)
                    return if (remaining > 0) BreakDisplay.Visible(remaining) else BreakDisplay.Hidden
                }
                // After dismissal, start fresh even if Android never reports Home.
                session.enter(now)
                val limit = limits[current.app] ?: return BreakDisplay.Hidden
                when {
                    remaining > 0 -> BreakDisplay.Visible(remaining)
                    session.remaining(observedAt, limit * 1_000L) == 0L -> {
                        session.startBreak(now, BREAK_MILLIS)
                        BreakDisplay.Visible(BREAK_MILLIS)
                    }
                    else -> BreakDisplay.Hidden
                }
            }
        }
    }

    private fun confirmSwitch(time: Long) {
        val away = (visit as? Visit.Paused)?.awaySince ?: return
        if (time - away >= GRACE_MILLIS) leave()
    }

    private fun leave() {
        visit = Visit.Idle
    }

    companion object {
        const val BREAK_MILLIS = 5 * 60_000L
        private const val GRACE_MILLIS = 1_000L
    }
}
