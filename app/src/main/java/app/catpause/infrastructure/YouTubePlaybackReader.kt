package app.catpause.infrastructure

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.catpause.domain.YOUTUBE
import app.catpause.domain.YouTubePlayback

private fun Context.listenerName() = ComponentName(this, PlaybackListener::class.java)

internal fun Context.hasPlaybackAccess(): Boolean =
    getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(listenerName())

// Listener callbacks and the foreground timer both run on the main thread.
class PlaybackListener : NotificationListenerService() {
    private var youtubeKeys: Set<String>? = null

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == YOUTUBE) youtubeKeys = null
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.packageName == YOUTUBE) youtubeKeys = null
    }

    // Only rescan the notification list on first use or when YouTube changes it.
    internal fun mediaNotifications(): List<StatusBarNotification> {
        val keys = youtubeKeys
        if (keys != null) {
            return if (keys.isEmpty()) emptyList() else getActiveNotifications(keys.toTypedArray()).toList()
        }
        val media = activeNotifications.filter { it.youtubeToken() != null }
        youtubeKeys = media.map { it.key }.toSet()
        return media
    }

    override fun onListenerConnected() {
        youtubeKeys = null
        connected = this
    }

    override fun onListenerDisconnected() {
        clear()
    }

    override fun onDestroy() {
        clear()
        super.onDestroy()
    }

    private fun clear() {
        if (connected === this) {
            connected = null
            lastSample = null
        }
    }

    companion object {
        internal var connected: PlaybackListener? = null
            private set
        internal var lastSample: YouTubePlayback? = null
    }
}

@Suppress("DEPRECATION")
private fun StatusBarNotification.youtubeToken(): MediaSession.Token? {
    if (packageName != YOUTUBE) return null
    return notification.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION)
}

internal fun Context.readYouTubePlayback(): YouTubePlayback? {
    if (!hasPlaybackAccess()) return null
    val sessions = runCatching {
        getSystemService(MediaSessionManager::class.java).getActiveSessions(listenerName())
            .filter { it.packageName == YOUTUBE }
    }.getOrDefault(emptyList())
    val controller = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
        ?: sessions.firstOrNull()
    // Match the exact session so a stale notification cannot exempt another video.
    val media = runCatching {
        PlaybackListener.connected?.mediaNotifications()?.firstOrNull {
            val token = it.youtubeToken()
            token != null && (controller == null || token == controller.sessionToken)
        }
    }.getOrNull()
    val source = controller ?: media?.youtubeToken()?.let { MediaController(this, it) } ?: return null
    if (source.packageName != YOUTUBE) return null
    val metadata = source.metadata
    return YouTubePlayback(
        source.playbackState?.state == PlaybackState.STATE_PLAYING,
        metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?.takeIf { it.isNotBlank() } ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
        media?.notification?.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    )
}
