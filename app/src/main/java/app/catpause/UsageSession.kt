package app.catpause

internal class UsageSession {
    private var foregroundSince: Long? = null
    private var elapsedBeforePause = 0L
    private var interruptionHandled = false

    fun enter(now: Long) {
        if (foregroundSince == null) foregroundSince = now
    }

    fun pause(now: Long) {
        val startedAt = foregroundSince ?: return
        elapsedBeforePause += now - startedAt
        foregroundSince = null
    }

    fun finishVisit() {
        if (!interruptionHandled) return
        foregroundSince = null
        elapsedBeforePause = 0L
        interruptionHandled = false
    }

    fun remaining(now: Long, limit: Long): Long? {
        val startedAt = foregroundSince ?: return null
        if (interruptionHandled) return null
        return (limit - elapsedBeforePause - (now - startedAt)).coerceAtLeast(0)
    }

    fun acknowledgeInterruption() {
        interruptionHandled = true
    }
}
