package app.catpause.presentation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class LandscapeScenesTest {
    @Test
    fun `returning from another active break restores the original photo`() {
        val scenes = LandscapeScenes()
        val first = scenes.drawable(300_000L)
        assertNotEquals(first, scenes.drawable(340_000L))
        assertEquals(first, scenes.drawable(300_000L))
    }

    @Test
    fun `each cycle includes every photo once without repeating across cycles`() {
        val scenes = LandscapeScenes()
        val photos = (1L..90L).map { end ->
            scenes.drawable(end).also { assertEquals(it, scenes.drawable(end)) }
        }
        photos.chunked(9).forEach { assertEquals(9, it.distinct().size) }
        photos.zipWithNext().forEach { (a, b) -> assertNotEquals(a, b) }
    }
}
