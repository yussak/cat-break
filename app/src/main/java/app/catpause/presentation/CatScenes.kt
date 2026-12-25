package app.catpause.presentation

import app.catpause.R
import kotlin.random.Random

internal class CatScenes(private val seed: Long = Random.nextLong()) {
    private data class Cat(val guitar: Int, val portrait: Int)

    private val cats = listOf(
        Cat(R.drawable.break_guitar, R.drawable.cat_tabby),
        Cat(R.drawable.break_guitar_tortoiseshell, R.drawable.cat_tortoiseshell),
        Cat(R.drawable.break_guitar_calico, R.drawable.cat_calico),
        Cat(R.drawable.break_guitar_tuxedo, R.drawable.cat_tuxedo)
    )

    // A break's deadline survives hiding the overlay and switching between monitored apps.
    fun drawable(endsAt: Long, motionEnabled: Boolean): Int {
        val cat = cats.random(Random(seed xor endsAt))
        return if (motionEnabled) cat.guitar else cat.portrait
    }
}
