package com.diego.epicmusic.service

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.core.app.NotificationCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.diego.epicmusic.MainActivity
import com.diego.epicmusic.R
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@UnstableApi
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var player: ExoPlayer? = null
    private val fftProcessor = FftAudioProcessor()

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var notificationPulseJob: Job? = null
    private var spectrumFlushJob: Job? = null

    @Volatile
    private var artworkFrameIndex = 0

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                startNotificationColorPulse()
                startSpectrumFlushLoop()
            } else {
                stopNotificationColorPulse()
                stopSpectrumFlushLoop()
                SpectrumHub.clear()
                refreshNotificationSafe()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (mediaItem != null) {
                artworkFrameIndex = (artworkFrameIndex + 1) % DynamicArtworkGenerator.frameCount()
                refreshNotificationSafe()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()

        val baseProvider = DefaultMediaNotificationProvider.Builder(this)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_epic_music)
            }

        val dynamicProvider = object : MediaNotification.Provider {
            override fun createNotification(
                mediaSession: MediaSession,
                customLayout: ImmutableList<CommandButton>,
                actionFactory: MediaNotification.ActionFactory,
                onNotificationChangedCallback: MediaNotification.Provider.Callback
            ): MediaNotification {
                val base = baseProvider.createNotification(
                    mediaSession,
                    customLayout,
                    actionFactory,
                    onNotificationChangedCallback
                )
                val bytes = DynamicArtworkGenerator.getArtworkBytes(artworkFrameIndex)
                val artworkBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                val accentColor = DynamicArtworkGenerator.getAccentColor(artworkFrameIndex)
                val isPlaying = mediaSession.player.isPlaying

                val upgraded = Notification.Builder.recoverBuilder(this@PlaybackService, base.notification)
                    .setColor(accentColor)
                    .setColorized(true)
                    .setOngoing(isPlaying)
                    .setLargeIcon(artworkBitmap)
                    .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                    .setVisibility(Notification.VISIBILITY_PUBLIC)
                    .build()

                return MediaNotification(base.notificationId, upgraded)
            }

            override fun handleCustomCommand(
                session: MediaSession,
                action: String,
                extras: android.os.Bundle
            ): Boolean {
                return baseProvider.handleCustomCommand(session, action, extras)
            }
        }
        setMediaNotificationProvider(dynamicProvider)

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(fftProcessor))
                    .build()
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val exoPlayer = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .also { it.addListener(playerListener) }

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaSession.Builder(this, exoPlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
        player = exoPlayer
    }

    private fun startNotificationColorPulse() {
        notificationPulseJob?.cancel()
        notificationPulseJob = serviceScope.launch {
            while (isActive) {
                val p = player ?: break
                if (!p.isPlaying) break
                artworkFrameIndex = (artworkFrameIndex + 1) % DynamicArtworkGenerator.frameCount()
                refreshNotificationSafe()
                // Throttle seguro (2.2s) para rotar colores en la barra superior
                // sin afectar reproducción ni ser bloqueado por MIUI.
                delay(2200L)
            }
        }
    }

    private fun startSpectrumFlushLoop() {
        spectrumFlushJob?.cancel()
        spectrumFlushJob = serviceScope.launch {
            while (isActive) {
                val p = player ?: break
                if (!p.isPlaying) break
                if (SpectrumHub.isVisualizerActive) {
                    fftProcessor.flushReadySnapshots()
                    delay(16L) // ~60 Hz cuando la pantalla del reproductor está visible
                } else {
                    delay(120L) // Casi 0% CPU en segundo plano o pantalla apagada
                }
            }
        }
    }

    private fun stopSpectrumFlushLoop() {
        spectrumFlushJob?.cancel()
        spectrumFlushJob = null
    }

    private fun stopNotificationColorPulse() {
        notificationPulseJob?.cancel()
        notificationPulseJob = null
    }

    private fun refreshNotificationSafe() {
        val session = mediaSession ?: return
        if (session.player.mediaItemCount == 0) return
        try {
            onUpdateNotification(session, session.player.isPlaying)
        } catch (_: Throwable) {
            // Ignora fallos puntuales de actualización en segundo plano.
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        super.onUpdateNotification(session, startInForegroundRequired || (player?.isPlaying == true))
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val currentPlayer = mediaSession?.player ?: player
        val keepPlaying = currentPlayer != null &&
            currentPlayer.playWhenReady &&
            currentPlayer.mediaItemCount > 0 &&
            currentPlayer.playbackState != Player.STATE_ENDED
        if (!keepPlaying) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        stopNotificationColorPulse()
        stopSpectrumFlushLoop()
        serviceScope.cancel()
        SpectrumHub.clear()
        mediaSession?.run {
            player.removeListener(playerListener)
            player.release()
            release()
        }
        mediaSession = null
        player = null
        super.onDestroy()
    }
}
