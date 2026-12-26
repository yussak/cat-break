package app.catpause.presentation

import app.catpause.R

internal class LandscapeScenes {
    private val photos = mutableListOf(
        R.drawable.scene_lake, R.drawable.scene_dunes, R.drawable.scene_canyon,
        R.drawable.scene_ridges, R.drawable.scene_ferns, R.drawable.scene_waves,
        R.drawable.scene_valley, R.drawable.scene_snow, R.drawable.scene_pier
    )
    private var index = photos.size
    private var currentEnd: Long? = null

    // The overlay may be detached and shown again during the same break.
    fun drawable(endsAt: Long): Int {
        if (endsAt != currentEnd) {
            if (index == photos.size) {
                val previous = photos.lastOrNull().takeIf { currentEnd != null }
                photos.shuffle()
                if (photos.first() == previous) java.util.Collections.swap(photos, 0, 1)
                index = 0
            }
            index++
            currentEnd = endsAt
        }
        return photos[index - 1]
    }
}
