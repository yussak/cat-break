package app.catpause.application

import app.catpause.domain.BreakDisplay
import app.catpause.domain.MonitorEvent
import app.catpause.domain.MonitorStateMachine

internal interface BreakOverlay {
    fun show(remainingMillis: Long, endsAt: Long, onConfirmed: () -> Unit)
    fun hide()
}

internal class MonitorUseCase(private val overlay: BreakOverlay) {
    private val state = MonitorStateMachine()
    private var limits = emptyMap<String, Int>()

    fun configure(limitsInSeconds: Map<String, Int>) {
        limits = limitsInSeconds
        state.retainTargets(limits.keys)
        reset()
    }

    fun reset() {
        state.reset()
        overlay.hide()
    }

    fun onEvent(event: MonitorEvent, time: Long) = render(state.accept(event, time, limits), time)

    val activeApp get() = state.activeApp

    fun tick(observedAt: Long, now: Long, excluded: Boolean = false) =
        render(state.tick(observedAt, now, limits, excluded), now)

    private fun render(display: BreakDisplay, now: Long) {
        when (display) {
            BreakDisplay.Hidden -> overlay.hide()
            BreakDisplay.Unchanged -> Unit
            is BreakDisplay.Visible -> overlay.show(
                display.remainingMillis, now + display.remainingMillis, state::acknowledgeInterruption
            )
        }
    }
}
