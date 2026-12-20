package app.catpause.domain

internal class UsageSession {
    private var foregroundSince: Long? = null
    private var elapsedBeforePause = 0L
    private var interruptionHandled = false
    private var breakEndsAt = 0L

    fun enter(now: Long) {
        if (foregroundSince == null) foregroundSince = maxOf(now, breakEndsAt)
    }

    fun pause(now: Long) {
        val startedAt = foregroundSince ?: return
        elapsedBeforePause += (now - startedAt).coerceAtLeast(0L)
        foregroundSince = null
    }

    fun finishVisit() {
        if (interruptionHandled) resetUsage()
    }

    fun resetUsage() {
        foregroundSince = null
        elapsedBeforePause = 0L
        interruptionHandled = false
    }

    fun remaining(now: Long, limit: Long): Long? {
        val startedAt = foregroundSince ?: return null
        if (interruptionHandled || now < startedAt) return null
        return (limit - elapsedBeforePause - (now - startedAt)).coerceAtLeast(0)
    }

    fun startBreak(now: Long, duration: Long) {
        breakEndsAt = now + duration
        elapsedBeforePause = 0L
        foregroundSince = breakEndsAt
    }

    fun breakRemaining(now: Long): Long = (breakEndsAt - now).coerceAtLeast(0L)

    fun acknowledgeInterruption() {
        breakEndsAt = 0L
        interruptionHandled = true
    }
}
