package app.catpause.presentation

import app.catpause.R
import app.catpause.domain.MonitorStateMachine
import kotlin.random.Random

internal class CatScenes(private val seed: Long = Random.nextLong()) {
    private data class Cat(val animation: Int, val portrait: Int)

    private val cats = listOf(
        Cat(R.drawable.break_guitar, R.drawable.cat_tabby),
        Cat(R.drawable.break_guitar_tortoiseshell, R.drawable.cat_tortoiseshell),
        Cat(R.drawable.break_guitar_calico, R.drawable.cat_calico),
        Cat(R.drawable.break_piano_tuxedo, R.drawable.cat_tuxedo)
    )

    private var deadline: Long? = null
    private var lineup = emptyList<Cat>()

    fun drawable(endsAt: Long, remainingMillis: Long, motionEnabled: Boolean): Int {
        if (deadline != endsAt) {
            // Recreate the same order when returning from another app's break.
            val random = Random(seed xor endsAt)
            lineup = buildList<Cat> {
                while (size * SLOT_MILLIS < MonitorStateMachine.BREAK_MILLIS) {
                    val round = cats.shuffled(random).toMutableList()
                    if (round.first() == lastOrNull()) round.reverse()
                    addAll(round)
                }
            }
            deadline = endsAt
        }
        if (!motionEnabled) return lineup.first().portrait
        val elapsed = MonitorStateMachine.BREAK_MILLIS - remainingMillis
        val index = (elapsed / SLOT_MILLIS).toInt().coerceIn(lineup.indices)
        return lineup[index].animation
    }

    private companion object {
        const val SLOT_MILLIS = 15_000L
    }
}
