package app.catpause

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
        assertNull(session.remaining(100_000, 60_000))
        session.enter(100_000)
        assertEquals(40_000L, session.remaining(100_000, 60_000))
        assertEquals(0L, session.remaining(140_000, 60_000))
    }

    @Test
    fun leavingTheAppOrLockingTheDeviceRestartsTheTimer() {
        val session = UsageSession()
        session.enter(0)
        session.pause(59_000)
        session.reset()
        assertNull(session.remaining(60_000, 60_000))
        session.enter(61_000)
        assertEquals(60_000L, session.remaining(61_000, 60_000))
    }

    @Test
    fun finishingTheInterruptionSuppressesDuplicateOverlaysUntilTheNextSession() {
        val session = UsageSession()
        session.enter(0)
        session.acknowledgeInterruption()
        session.enter(60_001)
        assertNull(session.remaining(60_001, 60_000))
        session.reset()
        session.enter(70_000)
        assertEquals(60_000L, session.remaining(70_000, 60_000))
    }
}
