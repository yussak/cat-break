package app.catpause.presentation

import app.catpause.R
import org.junit.Assert.assertEquals
import org.junit.Test

class CatScenesTest {
    @Test
    fun `the same break keeps its cat across app switches and motion settings`() {
        val scenes = CatScenes(seed = 42L)
        val pairs = mapOf(
            R.drawable.break_guitar to R.drawable.cat_tabby,
            R.drawable.break_guitar_calico to R.drawable.cat_calico,
            R.drawable.break_guitar_tortoiseshell to R.drawable.cat_tortoiseshell,
            R.drawable.break_guitar_tuxedo to R.drawable.cat_tuxedo
        )
        val players = (1L..100L).map { index ->
            val deadline = index * 310_000L
            val guitar = scenes.drawable(deadline, true)
            scenes.drawable(deadline + 20_000L, true)
            assertEquals(pairs.getValue(guitar), scenes.drawable(deadline, false))
            assertEquals(guitar, scenes.drawable(deadline, true))
            guitar
        }
        assertEquals(pairs.keys, players.toSet())
    }
}
