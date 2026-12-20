package app.catpause

import app.catpause.application.BreakOverlay
import app.catpause.application.MonitorUseCase
import app.catpause.domain.MonitorEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MonitorUseCaseTest {
    private class Overlay : BreakOverlay {
        var remaining: Long? = null
        var confirm: (() -> Unit)? = null

        override fun show(remainingMillis: Long, onConfirmed: () -> Unit) {
            remaining = remainingMillis
            confirm = onConfirmed
        }

        override fun hide() {
            remaining = null
            confirm = null
        }
    }

    private val overlay = Overlay()
    private val monitor = MonitorUseCase(overlay).apply { configure(mapOf("a" to 10, "b" to 10)) }
    private val resume = MonitorEvent.Resume("a", "First")

    @Test
    fun latePauseFromPreviousActivityDoesNotStopTheTimer() {
        monitor.onEvent(resume, 0)
        monitor.onEvent(MonitorEvent.Resume("a", "Second"), 5_000)
        monitor.onEvent(MonitorEvent.Pause("a", "First"), 5_100)
        monitor.tick(9_999, 10_249)
        assertNull(overlay.remaining)
        monitor.tick(10_000, 10_250)
        assertEquals(300_000L, overlay.remaining)
    }

    @Test
    fun aGapOfExactlyOneSecondDoesNotCountAsUsage() {
        monitor.onEvent(resume, 0)
        monitor.onEvent(MonitorEvent.Pause("a", "First"), 6_000)
        monitor.onEvent(resume, 7_000)
        monitor.tick(10_999, 11_249)
        assertNull(overlay.remaining)
        monitor.tick(11_000, 11_250)
        assertEquals(300_000L, overlay.remaining)
    }

    @Test
    fun resetPreservesBreakButRemovingTheAppDiscardsIt() {
        monitor.onEvent(resume, 0)
        monitor.tick(10_000, 10_250)
        monitor.onEvent(MonitorEvent.ResetUsage, 11_000)
        assertNull(overlay.remaining)
        monitor.onEvent(resume, 20_000)
        monitor.tick(20_000, 20_250)
        assertEquals(290_000L, overlay.remaining)
        monitor.configure(mapOf("b" to 10))
        monitor.configure(mapOf("a" to 10))
        monitor.onEvent(resume, 21_000)
        monitor.tick(21_000, 21_250)
        assertNull(overlay.remaining)
    }

    @Test
    fun confirmingOneBreakLeavesTheOtherAppsBreakRunning() {
        monitor.onEvent(resume, 0)
        monitor.tick(10_000, 10_250)
        monitor.onEvent(MonitorEvent.Resume("b", "Second"), 11_000)
        assertNull(overlay.remaining)
        monitor.tick(21_000, 21_250)
        checkNotNull(overlay.confirm).invoke()
        monitor.onEvent(MonitorEvent.Home, 22_000)
        monitor.onEvent(resume, 23_000)
        monitor.tick(23_000, 23_250)
        assertEquals(287_000L, overlay.remaining)
    }
}
