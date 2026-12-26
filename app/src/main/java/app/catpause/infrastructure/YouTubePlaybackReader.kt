package app.catpause.infrastructure

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import app.catpause.domain.YOUTUBE

private fun Context.listenerName() = ComponentName(this, PlaybackListener::class.java)

internal fun Context.hasPlaybackAccess(): Boolean =
    getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(listenerName())

// Android requires an enabled notification listener for getActiveSessions.
class PlaybackListener : NotificationListenerService()

internal fun Context.playingYouTubeTitle(): String? {
    if (!hasPlaybackAccess()) return null
    val session = getSystemService(MediaSessionManager::class.java)
        .getActiveSessions(listenerName())
        .firstOrNull { it.packageName == YOUTUBE && it.playbackState?.state == PlaybackState.STATE_PLAYING }
        ?: return null
    val metadata = session.metadata ?: return null
    return metadata.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
        ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
}
