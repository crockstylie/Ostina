package fr.antoinehory.ostinati.data.engine

import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState

/**
 * Contrôleur `android.media.session.MediaSession` natif (API 29+, zéro dépendance externe)
 * pour le pilotage depuis les boutons AVRCP des écouteurs / casques Bluetooth (Lot 8.6) :
 * Play / Pause / Stop / Morceau suivant / Morceau précédent.
 *
 * Isolé dans `data/engine/` conformément à la règle d'or de découplage (`domain/` pur).
 */
class OstinatiMediaSessionController(
    context: Context,
    private val onPlay: () -> Unit,
    private val onPause: () -> Unit,
    private val onStop: () -> Unit,
    private val onSkipToNext: () -> Unit,
    private val onSkipToPrevious: () -> Unit
) {
    private var session: MediaSession? = null
    private var enabled: Boolean = true

    init {
        session = runCatching {
            MediaSession(context.applicationContext, SESSION_TAG).apply {
                setCallback(object : MediaSession.Callback() {
                    override fun onPlay() {
                        if (enabled) this@OstinatiMediaSessionController.onPlay()
                    }

                    override fun onPause() {
                        if (enabled) this@OstinatiMediaSessionController.onPause()
                    }

                    override fun onStop() {
                        if (enabled) this@OstinatiMediaSessionController.onStop()
                    }

                    override fun onSkipToNext() {
                        if (enabled) this@OstinatiMediaSessionController.onSkipToNext()
                    }

                    override fun onSkipToPrevious() {
                        if (enabled) this@OstinatiMediaSessionController.onSkipToPrevious()
                    }
                })
                isActive = false
            }
        }.getOrNull()
    }

    fun setEnabled(isEnabled: Boolean) {
        enabled = isEnabled
        session?.isActive = isEnabled
    }

    fun setActive(active: Boolean) {
        session?.isActive = active && enabled
    }

    fun updateMetadata(title: String, composer: String, durationMs: Long = 0L) {
        val ms = session ?: return
        val metadata = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, composer)
            .apply {
                if (durationMs > 0L) putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs)
            }
            .build()
        ms.setMetadata(metadata)
    }

    fun updatePlaybackState(isPlaying: Boolean, positionMs: Long, isStopped: Boolean = false) {
        val ms = session ?: return
        val actions = PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_STOP or
            PlaybackState.ACTION_SKIP_TO_NEXT or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS
        val stateCode = when {
            isStopped -> PlaybackState.STATE_STOPPED
            isPlaying -> PlaybackState.STATE_PLAYING
            else -> PlaybackState.STATE_PAUSED
        }
        val state = PlaybackState.Builder()
            .setActions(actions)
            .setState(stateCode, positionMs.coerceAtLeast(0L), if (isPlaying) 1.0f else 0.0f)
            .build()
        ms.setPlaybackState(state)
    }

    fun release() {
        runCatching {
            session?.isActive = false
            session?.release()
        }
        session = null
    }

    companion object {
        private const val SESSION_TAG = "OstinatiPupitreMediaSession"
    }
}
