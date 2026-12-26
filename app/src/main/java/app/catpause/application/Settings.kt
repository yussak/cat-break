package app.catpause.application

import app.catpause.domain.YouTubeRule

internal interface SettingsRepository {
    var youtubeRule: YouTubeRule
    var enabled: Boolean
    var focusMode: Boolean
    var landscapeMode: Boolean
    val appLimits: Map<String, Int>
    fun limitFor(packageName: String): Int?
    fun setLimit(packageName: String, seconds: Int)
    fun removeTarget(packageName: String)
    fun isTargetEnabled(packageName: String): Boolean
    fun setTargetEnabled(packageName: String, enabled: Boolean)

    val activeLimits: Map<String, Int>
        get() = appLimits.filterKeys(::isTargetEnabled)

    companion object {
        const val DEBUG_LIMIT_SECONDS = 3
        const val DEFAULT_LIMIT_SECONDS = 5 * 60
        const val MIN_MINUTES = 1
        const val MAX_MINUTES = 1_440
    }
}

internal enum class MonitoringStatus {
    OFF, NEEDS_TARGET, NEEDS_USAGE_ACCESS, NEEDS_OVERLAY, ACTIVE
}

internal fun monitoringStatus(
    enabled: Boolean,
    hasTargets: Boolean,
    usageAllowed: Boolean,
    overlayAllowed: Boolean
): MonitoringStatus = when {
    !enabled -> MonitoringStatus.OFF
    !hasTargets -> MonitoringStatus.NEEDS_TARGET
    !usageAllowed -> MonitoringStatus.NEEDS_USAGE_ACCESS
    !overlayAllowed -> MonitoringStatus.NEEDS_OVERLAY
    else -> MonitoringStatus.ACTIVE
}
