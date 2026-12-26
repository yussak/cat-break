package app.catpause.domain

import java.text.Normalizer

internal const val YOUTUBE = "com.google.android.youtube"

internal fun keywordKey(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase().filterNot(Char::isWhitespace)

internal data class YouTubeRule(val enabled: Boolean = false, val words: List<String> = emptyList()) {
    private val keys = words.map(::keywordKey).filter(String::isNotEmpty)

    fun matches(title: String?): Boolean {
        if (!enabled || title.isNullOrBlank()) return false
        val normalized = keywordKey(title)
        return keys.any { it in normalized }
    }
}

internal data class YouTubePlayback(
    val playing: Boolean,
    val sessionTitle: String?,
    val notificationTitle: String?
) {
    val title get() = sessionTitle?.takeUnless(String::isBlank) ?: notificationTitle

    fun excludedBy(rule: YouTubeRule) = playing && rule.matches(title)
}
