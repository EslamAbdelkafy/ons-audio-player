package com.ons.audioplayer.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.MediaStyleNotificationHelper
import com.google.common.collect.ImmutableList
import com.ons.audioplayer.MainActivity
import com.ons.audioplayer.R
import java.io.File
import java.util.Collections
import java.util.concurrent.Executors

class OnsPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var notificationProvider: OnsMediaNotificationProvider? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        ensureMediaNotificationChannel()
        val provider = OnsMediaNotificationProvider(this)
        notificationProvider = provider
        setMediaNotificationProvider(provider)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        if (player.audioSessionId != C.AUDIO_SESSION_ID_UNSET && player.audioSessionId > 0) {
            AudioSessionHolder.update(player.audioSessionId)
        }

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val session = MediaSession.Builder(this, player)
            .setSessionActivity(sessionPendingIntent)
            .build()
        mediaSession = session
        addSession(session)

        player.addListener(
            object : Player.Listener {
                override fun onAudioSessionIdChanged(audioSessionId: Int) {
                    if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId > 0) {
                        AudioSessionHolder.update(audioSessionId)
                    }
                }
            },
        )
    }

    private fun ensureMediaNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "System media playback controls and lockscreen notification for Ons"
                    setSound(null, null)
                    enableVibration(false)
                    enableLights(false)
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        notificationProvider?.shutdown()
        notificationProvider = null
        AudioSessionHolder.clear()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "ons_media_controls_v3"
        const val NOTIFICATION_ID = 1001
    }
}

/**
 * Deterministic Media3 Notification Provider that builds a full Android MediaStyle notification
 * with explicit Prev / Play-Pause / Next actions, compact view indices (0, 1, 2), CATEGORY_TRANSPORT,
 * VISIBILITY_PUBLIC, and non-blocking async artwork loading with LRU caching.
 */
@OptIn(UnstableApi::class)
private class OnsMediaNotificationProvider(
    private val context: Context,
) : MediaNotification.Provider {

    private val bitmapCache = LruCache<String, Bitmap>(12)
    private val failedArtUris: MutableSet<String> = Collections.synchronizedSet(HashSet())
    private val pendingUris: MutableSet<String> = Collections.synchronizedSet(HashSet())
    private val mainHandler = Handler(Looper.getMainLooper())
    private val decodeExecutor = Executors.newSingleThreadExecutor()

    @Volatile
    private var isShutDown = false
    private var fallbackBitmap: Bitmap? = null

    override fun createNotification(
        mediaSession: MediaSession,
        customLayout: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        onNotificationChangedCallback: MediaNotification.Provider.Callback,
    ): MediaNotification {
        val artworkUri = mediaSession.player.mediaMetadata.artworkUri
        val uriKey = artworkUri?.toString()

        if (uriKey == null || uriKey in failedArtUris) {
            return buildMediaNotification(mediaSession, actionFactory, getOrCreateFallbackBitmap())
        }

        val cached = bitmapCache.get(uriKey)
        if (cached != null) {
            return buildMediaNotification(mediaSession, actionFactory, cached)
        }

        if (!isShutDown && pendingUris.add(uriKey)) {
            decodeExecutor.execute {
                try {
                    if (isShutDown) return@execute
                    val decoded = decodeArtworkDownsampled(artworkUri)
                    if (decoded != null) {
                        bitmapCache.put(uriKey, decoded)
                        mainHandler.post {
                            if (!isShutDown && mediaSession.player.mediaMetadata.artworkUri?.toString() == uriKey) {
                                onNotificationChangedCallback.onNotificationChanged(
                                    buildMediaNotification(mediaSession, actionFactory, decoded),
                                )
                            }
                        }
                    } else {
                        failedArtUris.add(uriKey)
                    }
                } finally {
                    pendingUris.remove(uriKey)
                }
            }
        }

        return buildMediaNotification(mediaSession, actionFactory, getOrCreateFallbackBitmap())
    }

    private fun buildMediaNotification(
        mediaSession: MediaSession,
        actionFactory: MediaNotification.ActionFactory,
        largeIcon: Bitmap,
    ): MediaNotification {
        val player = mediaSession.player
        val metadata = player.mediaMetadata
        val title = metadata.title?.toString()?.takeIf { it.isNotBlank() }
            ?: context.getString(R.string.app_name)
        val artist = metadata.artist?.toString()?.takeIf { it.isNotBlank() } ?: ""
        val album = metadata.albumTitle?.toString()?.takeIf { it.isNotBlank() }
        val isPlaying = player.playWhenReady && player.playbackState != Player.STATE_ENDED

        val prevAction = actionFactory.createMediaAction(
            mediaSession,
            IconCompat.createWithResource(context, R.drawable.ic_notif_prev),
            "Previous",
            Player.COMMAND_SEEK_TO_PREVIOUS,
        )
        val playPauseAction = actionFactory.createMediaAction(
            mediaSession,
            IconCompat.createWithResource(
                context,
                if (isPlaying) R.drawable.ic_notif_pause else R.drawable.ic_notif_play,
            ),
            if (isPlaying) "Pause" else "Play",
            Player.COMMAND_PLAY_PAUSE,
        )
        val nextAction = actionFactory.createMediaAction(
            mediaSession,
            IconCompat.createWithResource(context, R.drawable.ic_notif_next),
            "Next",
            Player.COMMAND_SEEK_TO_NEXT,
        )

        val builder = NotificationCompat.Builder(context, OnsPlaybackService.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_audio)
            .setLargeIcon(largeIcon)
            .setContentTitle(title)
            .setContentText(artist)
            .setSubText(album)
            .setContentIntent(mediaSession.sessionActivity)
            .setDeleteIntent(
                actionFactory.createMediaActionPendingIntent(
                    mediaSession,
                    Player.COMMAND_STOP.toLong(),
                ),
            )
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setOngoing(isPlaying)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .addAction(prevAction)
            .addAction(playPauseAction)
            .addAction(nextAction)
            .setStyle(
                MediaStyleNotificationHelper.MediaStyle(mediaSession)
                    .setShowActionsInCompactView(0, 1, 2),
            )

        return MediaNotification(OnsPlaybackService.NOTIFICATION_ID, builder.build())
    }

    override fun handleCustomCommand(
        session: MediaSession,
        action: String,
        extras: Bundle,
    ): Boolean = false

    fun shutdown() {
        isShutDown = true
        mainHandler.removeCallbacksAndMessages(null)
        decodeExecutor.shutdownNow()
        bitmapCache.evictAll()
        pendingUris.clear()
        failedArtUris.clear()
    }

    private fun decodeArtworkDownsampled(artworkUri: Uri): Bitmap? {
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (artworkUri.scheme == "file") {
                val file = File(artworkUri.path.orEmpty())
                if (!file.exists()) return null
                BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
            } else {
                context.contentResolver.openInputStream(artworkUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                } ?: return null
            }

            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null
            var sampleSize = 1
            while (boundsOpts.outWidth / sampleSize > MAX_ARTWORK_DIM ||
                boundsOpts.outHeight / sampleSize > MAX_ARTWORK_DIM
            ) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            if (artworkUri.scheme == "file") {
                BitmapFactory.decodeFile(artworkUri.path.orEmpty(), decodeOpts)
            } else {
                context.contentResolver.openInputStream(artworkUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                }
            }
        }.getOrNull()
    }

    private fun getOrCreateFallbackBitmap(): Bitmap {
        fallbackBitmap?.let { return it }
        val size = 256
        val s = size / 108f
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                size.toFloat(),
                size.toFloat(),
                intArrayOf(
                    Color.parseColor("#0F241D"),
                    Color.parseColor("#07110E"),
                    Color.parseColor("#050807"),
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                54f * s,
                54f * s,
                40f * s,
                Color.parseColor("#3034D399"),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(54f * s, 54f * s, 40f * s, glowPaint)

        // Headphone band
        val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 6.2f * s
            strokeCap = Paint.Cap.ROUND
        }
        val arcRect = RectF(29f * s, 32f * s, 79f * s, 82f * s)
        canvas.drawArc(arcRect, 180f, 180f, false, bandPaint)

        // Ear cups
        val cupPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#34D399")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(24f * s, 52f * s, 35f * s, 75f * s), 5.5f * s, 5.5f * s, cupPaint)
        canvas.drawRoundRect(RectF(73f * s, 52f * s, 84f * s, 75f * s), 5.5f * s, 5.5f * s, cupPaint)

        // Harmonic wave bars
        val sideBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A7F3D0")
            style = Paint.Style.FILL
        }
        val centerBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(42f * s, 53f * s, 46.5f * s, 68f * s), 2.25f * s, 2.25f * s, sideBarPaint)
        canvas.drawRoundRect(RectF(51.75f * s, 45f * s, 56.25f * s, 72f * s), 2.25f * s, 2.25f * s, centerBarPaint)
        canvas.drawRoundRect(RectF(61.5f * s, 53f * s, 66f * s, 68f * s), 2.25f * s, 2.25f * s, sideBarPaint)

        fallbackBitmap = bmp
        return bmp
    }

    companion object {
        private const val MAX_ARTWORK_DIM = 512
    }
}
