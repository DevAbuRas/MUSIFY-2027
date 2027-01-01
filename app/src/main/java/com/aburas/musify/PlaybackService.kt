package com.aburas.musify

import android.media.audiofx.Equalizer
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.AudioAttributes as MediaAudioAttributes
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var audioEqualizer: Equalizer? = null

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this).build().apply {
            setAudioAttributes(MediaAudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
        }
        activePlayer = player
        mediaSession = MediaSession.Builder(this, player).build()
        try {
            audioEqualizer = Equalizer(0, player.audioSessionId).apply { enabled = true }
            activeEqualizer = audioEqualizer
        } catch (_: Exception) {
            audioEqualizer = null
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        activeEqualizer = null
        activePlayer = null
        audioEqualizer?.release()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        @Volatile private var activeEqualizer: Equalizer? = null
        @Volatile private var activePlayer: Player? = null
        fun pauseForExternalActivity() {
            try { activePlayer?.pause() } catch (_: Exception) { }
        }
        fun applyPreset(index: Int) {
            try {
                activeEqualizer?.let { eq ->
                    if (index < eq.numberOfPresets) eq.usePreset(index.toShort())
                }
            } catch (_: Exception) { }
        }
    }

    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }
}
