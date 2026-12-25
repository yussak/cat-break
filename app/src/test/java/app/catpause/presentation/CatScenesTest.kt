package app.catpause.presentation

import app.catpause.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatScenesTest {
    private val byCat = mapOf(
        R.drawable.cat_tabby to listOf(
            R.drawable.break_guitar, R.drawable.break_game_tabby, R.drawable.break_reading_tabby
        ),
        R.drawable.cat_calico to listOf(
            R.drawable.break_guitar_calico, R.drawable.break_game_calico, R.drawable.break_reading_calico
        ),
        R.drawable.cat_tuxedo to listOf(
            R.drawable.break_piano_tuxedo, R.drawable.break_game_tuxedo, R.drawable.break_reading_tuxedo
        ),
        R.drawable.cat_tortoiseshell to listOf(
            R.drawable.break_guitar_tortoiseshell, R.drawable.break_game_tortoiseshell,
            R.drawable.break_reading_tortoiseshell
        )
    )

    private fun cat(id: Int) = byCat.entries.single { id in it.value }.key
    private fun action(id: Int) = byCat.getValue(cat(id)).indexOf(id)

    @Test
    fun `each round covers all combinations without repeating a cat or action across boundaries`() {
        val scenes = CatScenes(seed = 42L)
        val all = byCat.values.flatten().toSet()
        val first = mutableSetOf<Int>()
        for (deadline in 1L..100L) {
            // A long timeline exercises several rounds without assuming a five-minute break.
            val order = (0L..1_000_000L step 1_000L).map { scenes.drawable(deadline, it, true) }
                .filterIndexedChanges()
            first.add(order.first())
            assertTrue(order.size >= 24)
            order.chunked(12).filter { it.size == 12 }.forEach { assertEquals(all, it.toSet()) }
            order.zipWithNext().forEach { (a, b) ->
                assertNotEquals(cat(a), cat(b))
                assertNotEquals(action(a), action(b))
            }
        }
        assertEquals(all, first)
    }

    private fun List<Int>.filterIndexedChanges() = filterIndexed { i, id -> i == 0 || this[i - 1] != id }

    @Test
    fun `changes occur after a variable number of complete loops within the target range`() {
        val scenes = CatScenes(seed = 15L)
        val counts = mutableSetOf<Long>()
        var start = 0L
        repeat(36) {
            val id = scenes.drawable(1L, start, true)
            val loop = when (id) {
                R.drawable.break_guitar -> 6_740L
                R.drawable.break_guitar_calico -> 7_380L
                R.drawable.break_piano_tuxedo -> 6_860L
                R.drawable.break_guitar_tortoiseshell -> 4_940L
                else -> if (action(id) == 1) 6_000L else 7_200L
            }
            val duration = (18_000L..35_000L step 10L).first { scenes.drawable(1L, start + it, true) != id }
            assertEquals(id, scenes.drawable(1L, start + duration - 1, true))
            assertEquals(0L, duration % loop)
            counts.add(duration / loop)
            start += duration
        }
        assertTrue(counts.size > 1)
    }

    @Test
    fun `returning resumes the timeline and reduced motion always shows the first portrait`() {
        val scenes = CatScenes(seed = 42L)
        val first = scenes.drawable(310_000L, 0, true)
        for (elapsed in listOf(180_000L, 300_000L, 600_000L)) {
            val later = scenes.drawable(310_000L, elapsed, true)
            scenes.drawable(320_000L, 42_000L, true)
            assertEquals(later, scenes.drawable(310_000L, elapsed, true))
            assertEquals(cat(first), scenes.drawable(310_000L, elapsed, false))
        }
    }
}
