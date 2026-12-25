package app.catpause.application

import app.catpause.domain.MonitorEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MonitorUseCaseTest {
    private class Overlay : BreakOverlay {
        var remaining: Long? = null
        var deadline: Long? = null
        var confirm: (() -> Unit)? = null

        override fun show(remainingMillis: Long, endsAt: Long, onConfirmed: () -> Unit) {
            remaining = remainingMillis
            deadline = endsAt
            confirm = onConfirmed
        }

        override fun hide() {
            remaining = null
            deadline = null
            confirm = null
        }
    }

    private val overlay = Overlay()
    private val monitor = MonitorUseCase(overlay).apply { configure(mapOf("a" to 10, "b" to 10)) }
    private val resume = MonitorEvent.Resume("a", "First")

    @Test
    fun `returning from home keeps the same break deadline`() {
        monitor.onEvent(resume, 0)
        monitor.tick(10_000, 10_250)
        assertEquals(310_250L, overlay.deadline)
        monitor.onEvent(MonitorEvent.Home, 15_000)
        assertNull(overlay.deadline)
        monitor.onEvent(resume, 35_000)
        monitor.tick(36_000, 36_250)
        assertEquals(310_250L, overlay.deadline)
    }

    @Test
    fun `a late pause from the previous activity does not stop the timer`() {
        monitor.onEvent(resume, 0)
        monitor.onEvent(MonitorEvent.Resume("a", "Second"), 5_000)
        monitor.onEvent(MonitorEvent.Pause("a", "First"), 5_100)
        monitor.tick(9_999, 10_249)
        assertNull(overlay.remaining)
        monitor.tick(10_000, 10_250)
        assertEquals(300_000L, overlay.remaining)
    }

    @Test
    fun `a gap of exactly one second does not count as usage`() {
        monitor.onEvent(resume, 0)
        monitor.onEvent(MonitorEvent.Pause("a", "First"), 6_000)
        monitor.onEvent(resume, 7_000)
        monitor.tick(10_999, 11_249)
        assertNull(overlay.remaining)
        monitor.tick(11_000, 11_250)
        assertEquals(300_000L, overlay.remaining)
    }

    @Test
    fun `resetting the timer preserves the break but removing the app ends it`() {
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
    fun `confirming one break leaves the break for the other app running`() {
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
