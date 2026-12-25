package app.catpause.presentation

import app.catpause.R
import kotlin.random.Random

internal class CatScenes(private val seed: Long = Random.nextLong()) {
    private enum class Action { MUSIC, GAME, READING }

    private data class Scene(val portrait: Int, val action: Action, val animation: Int, val loopMillis: Long) {
        fun follows(previous: Scene?) = portrait != previous?.portrait && action != previous?.action

        fun duration(random: Random): Long {
            val minLoops = (18_000L + loopMillis - 1) / loopMillis
            val maxLoops = 35_000L / loopMillis
            return random.nextLong(minLoops, maxLoops + 1) * loopMillis
        }
    }

    private data class Slot(val scene: Scene, val until: Long)

    private val scenes = listOf(
        Scene(R.drawable.cat_tabby, Action.MUSIC, R.drawable.break_guitar, 6_740),
        Scene(R.drawable.cat_calico, Action.MUSIC, R.drawable.break_guitar_calico, 7_380),
        Scene(R.drawable.cat_tuxedo, Action.MUSIC, R.drawable.break_piano_tuxedo, 6_860),
        Scene(R.drawable.cat_tortoiseshell, Action.MUSIC, R.drawable.break_guitar_tortoiseshell, 4_940),
        Scene(R.drawable.cat_tabby, Action.GAME, R.drawable.break_game_tabby, 6_000),
        Scene(R.drawable.cat_calico, Action.GAME, R.drawable.break_game_calico, 6_000),
        Scene(R.drawable.cat_tuxedo, Action.GAME, R.drawable.break_game_tuxedo, 6_000),
        Scene(R.drawable.cat_tortoiseshell, Action.GAME, R.drawable.break_game_tortoiseshell, 6_000),
        Scene(R.drawable.cat_tabby, Action.READING, R.drawable.break_reading_tabby, 7_200),
        Scene(R.drawable.cat_calico, Action.READING, R.drawable.break_reading_calico, 7_200),
        Scene(R.drawable.cat_tuxedo, Action.READING, R.drawable.break_reading_tuxedo, 7_200),
        Scene(R.drawable.cat_tortoiseshell, Action.READING, R.drawable.break_reading_tortoiseshell, 7_200)
    )

    private var deadline: Long? = null
    private var random = Random(seed)
    private val lineup = mutableListOf<Slot>()

    fun drawable(endsAt: Long, elapsedMillis: Long, motionEnabled: Boolean): Int {
        if (deadline != endsAt) {
            // Replaying the seed restores the same timeline after visiting another app.
            random = Random(seed xor endsAt)
            lineup.clear()
            deadline = endsAt
        }
        while (lineup.isEmpty() || lineup.last().until <= elapsedMillis) {
            check(appendRound(scenes))
        }
        if (!motionEnabled) return lineup.first().scene.portrait
        return lineup.first { elapsedMillis < it.until }.scene.animation
    }

    // Backtrack if the remaining combinations would force a repeated cat or action.
    private fun appendRound(remaining: List<Scene>): Boolean {
        if (remaining.isEmpty()) return true
        val previous = lineup.lastOrNull()
        for (scene in remaining.shuffled(random)) {
            if (!scene.follows(previous?.scene)) continue
            lineup.add(Slot(scene, (previous?.until ?: 0L) + scene.duration(random)))
            if (appendRound(remaining - scene)) return true
            lineup.removeAt(lineup.lastIndex)
        }
        return false
    }
}
