package app.catpause.application

import app.catpause.domain.BreakDisplay
import app.catpause.domain.MonitorEvent
import app.catpause.domain.MonitorStateMachine

internal interface BreakOverlay {
    fun show(remainingMillis: Long, onConfirmed: () -> Unit)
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

    fun onEvent(event: MonitorEvent, time: Long) = render(state.accept(event, time, limits))

    fun tick(observedAt: Long, now: Long) = render(state.tick(observedAt, now, limits))

    private fun render(display: BreakDisplay) {
        when (display) {
            BreakDisplay.Hidden -> overlay.hide()
            BreakDisplay.Unchanged -> Unit
            is BreakDisplay.Visible -> overlay.show(display.remainingMillis, state::acknowledgeInterruption)
        }
    }
}
