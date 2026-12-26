package app.catpause.domain

import org.junit.Assert.*
import org.junit.Test

class YouTubeTest {
    private val rule = YouTubeRule(true, listOf("study with me", "勉強配信", " "))

    @Test fun normalizeAndMatchAnyNonemptyPhrase() {
        assertTrue(rule.matches("【朝】ＳＴＵＤＹ　WithMe 2H"))
        assertTrue(rule.matches("夜の勉強 配信"))
        assertFalse(rule.matches("Vlog"))
        assertFalse(rule.matches(null))
        assertFalse(rule.copy(enabled = false).matches("勉強配信"))
    }

    @Test fun preferSessionAndRequirePlayback() {
        val sample = YouTubePlayback(true, "Vlog", "勉強配信")
        assertFalse(sample.excludedBy(rule))
        assertTrue(sample.copy(sessionTitle = " ").excludedBy(rule))
        assertFalse(sample.copy(playing = false, sessionTitle = null).excludedBy(rule))
        assertFalse(YouTubePlayback(true, null, null).excludedBy(rule))
    }

    @Test fun preserveElapsedAndNeverCancelAnActiveBreak() {
        val state = MonitorStateMachine()
        val limits = mapOf(YOUTUBE to 5)
        state.accept(MonitorEvent.Resume(YOUTUBE, "watch"), 0, limits)
        fun tick(time: Long, excluded: Boolean) = state.tick(time, time, limits, excluded)
        assertEquals(BreakDisplay.Hidden, tick(4000, true))
        assertEquals(BreakDisplay.Hidden, tick(100000, true))
        assertEquals(BreakDisplay.Hidden, tick(101000, false))
        assertEquals(BreakDisplay.Hidden, tick(101999, false))
        assertEquals(BreakDisplay.Visible(300000), tick(102000, false))
        assertEquals(BreakDisplay.Visible(299000), tick(103000, true))
        assertEquals(BreakDisplay.Hidden, tick(403000, true))
        assertEquals(BreakDisplay.Hidden, tick(404000, false))
    }
}
