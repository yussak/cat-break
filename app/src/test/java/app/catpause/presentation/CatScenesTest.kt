package app.catpause.presentation

import app.catpause.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class CatScenesTest {
    private val pairs = mapOf(
        R.drawable.break_guitar to R.drawable.cat_tabby,
        R.drawable.break_guitar_calico to R.drawable.cat_calico,
        R.drawable.break_guitar_tortoiseshell to R.drawable.cat_tortoiseshell,
        R.drawable.break_guitar_tuxedo to R.drawable.cat_tuxedo
    )

    @Test
    fun `each minute includes all four cats without consecutive repeats`() {
        val scenes = CatScenes(seed = 42L)
        val orders = (1L..100L).map { index ->
            val deadline = index * 310_000L
            val players = (0 until 20).map { slot ->
                val remaining = 300_000L - slot * 15_000L
                val player = scenes.drawable(deadline, remaining, true)
                assertEquals(player, scenes.drawable(deadline, remaining - 14_999L, true))
                player
            }
            players.chunked(4).forEach { assertEquals(pairs.keys, it.toSet()) }
            players.zipWithNext().forEach { (a, b) -> assertNotEquals(a, b) }
            players
        }
        assertEquals(pairs.keys, orders.map { it.first() }.toSet())
    }

    @Test
    fun `returning to a break resumes its schedule while reduced motion keeps one portrait`() {
        val scenes = CatScenes(seed = 42L)
        val first = scenes.drawable(310_000L, 300_000L, true)
        val later = scenes.drawable(310_000L, 210_000L, true)
        scenes.drawable(320_000L, 220_000L, true)
        assertEquals(later, scenes.drawable(310_000L, 209_000L, true))
        for (remaining in 300_000L downTo 1L step 1_000L) {
            assertEquals(pairs.getValue(first), scenes.drawable(310_000L, remaining, false))
        }
    }
}
