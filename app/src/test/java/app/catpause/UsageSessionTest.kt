package app.catpause

import app.catpause.domain.UsageSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UsageSessionTest {
    @Test
    fun countdownStartsOnEntryAndReachesZeroAtTheConfiguredLimit() {
        val session = UsageSession()
        assertNull(session.remaining(0, 60_000))
        session.enter(20_000)
        assertEquals(1L, session.remaining(79_999, 60_000))
        assertEquals(0L, session.remaining(80_000, 60_000))
        assertEquals(0L, session.remaining(90_000, 60_000))
    }

    @Test
    fun anotherActivityWithinTheTargetDoesNotRestartTheTimer() {
        val session = UsageSession()
        session.enter(0)
        session.enter(15_000)
        assertEquals(30_000L, session.remaining(30_000, 60_000))
    }

    @Test
    fun temporarilyLosingFocusExcludesTheTimeSpentAway() {
        val session = UsageSession()
        session.enter(0)
        session.pause(20_000)
        session.pause(40_000)
        session.finishVisit()
        assertNull(session.remaining(100_000, 60_000))
        session.enter(100_000)
        assertEquals(40_000L, session.remaining(100_000, 60_000))
        assertEquals(0L, session.remaining(140_000, 60_000))
    }

    @Test
    fun acknowledgingTheInterruptionResetsTheTimerWhenLeavingTheApp() {
        val session = UsageSession()
        session.enter(0)
        session.acknowledgeInterruption()
        session.enter(60_001)
        assertNull(session.remaining(60_001, 60_000))
        session.finishVisit()
        session.enter(70_000)
        assertEquals(60_000L, session.remaining(70_000, 60_000))
    }
}
