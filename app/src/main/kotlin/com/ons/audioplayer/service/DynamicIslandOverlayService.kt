package com.ons.audioplayer.service

import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.ons.audioplayer.MainActivity
import com.ons.audioplayer.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Floating system-wide Dynamic Island pill that stays at the top of the screen
 * over other apps when the user enables it and grants SYSTEM_ALERT_WINDOW.
 */
class DynamicIslandOverlayService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var rootPill: LinearLayout? = null
    private var collapsedRow: LinearLayout? = null
    private var expandedBox: LinearLayout? = null
    private var collapsedTitle: TextView? = null
    private var collapsedDot: View? = null
    private var expandedTitle: TextView? = null
    private var expandedArtist: TextView? = null
    private var playPauseBtn: ImageButton? = null

    private var isExpanded = false
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(WINDOW_SERVICE) as? WindowManager
        connectController()
        buildOverlayView()
        observePlaybackSnapshot()
    }

    private fun connectController() {
        val token = SessionToken(this, ComponentName(this, OnsPlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { mediaController = future.get() }
            },
            ContextCompat.getMainExecutor(this),
        )
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics,
        ).toInt()
    }

    private fun buildOverlayView() {
        val pillBg = GradientDrawable().apply {
            setColor(Color.parseColor("#EE080D10"))
            cornerRadius = dp(28).toFloat()
            setStroke(dp(1), Color.parseColor("#662DD4BF"))
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = pillBg
            setPadding(dp(12), dp(6), dp(12), dp(6))
            elevation = dp(10).toFloat()
        }

        // Compact collapsed capsule
        val dot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#2DD4BF"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(9), dp(9)).apply {
                marginEnd = dp(8)
            }
        }
        collapsedDot = dot

        val compactTitle = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(155)
            text = getString(R.string.app_name)
        }
        collapsedTitle = compactTitle

        val compactRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(dot)
            addView(compactTitle)
            setOnClickListener { toggleExpanded() }
        }
        collapsedRow = compactRow

        // Expanded Dynamic Island controls
        val expTitle = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        expandedTitle = expTitle

        val expArtist = TextView(this).apply {
            setTextColor(Color.parseColor("#A2B5B2"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        expandedArtist = expArtist

        val prevBtn = createControlButton(android.R.drawable.ic_media_previous) {
            mediaController?.let { ctrl ->
                if (ctrl.hasPreviousMediaItem()) ctrl.seekToPreviousMediaItem() else ctrl.seekTo(0L)
                ctrl.play()
            }
        }

        val playBtn = createControlButton(android.R.drawable.ic_media_play) {
            mediaController?.let { ctrl ->
                if (ctrl.isPlaying) ctrl.pause() else ctrl.play()
            }
        }
        playPauseBtn = playBtn

        val nextBtn = createControlButton(android.R.drawable.ic_media_next) {
            mediaController?.let { ctrl ->
                if (ctrl.hasNextMediaItem()) ctrl.seekToNextMediaItem() else if (ctrl.mediaItemCount > 0) ctrl.seekTo(0, 0L)
                ctrl.play()
            }
        }

        val openBtn = createControlButton(android.R.drawable.ic_menu_view) {
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(intent)
            setExpanded(false)
        }

        val collapseBtn = createControlButton(android.R.drawable.ic_menu_close_clear_cancel) {
            setExpanded(false)
        }

        val controlsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(2))
            addView(prevBtn)
            addView(playBtn)
            addView(nextBtn)
            addView(openBtn)
            addView(collapseBtn)
        }

        val expandedContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            minimumWidth = dp(270)
            setPadding(dp(6), dp(4), dp(6), dp(4))
            addView(expTitle)
            addView(expArtist)
            addView(controlsRow)
        }
        expandedBox = expandedContainer

        root.addView(compactRow)
        root.addView(expandedContainer)
        rootPill = root

        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(10)
        }

        runCatching {
            windowManager?.addView(root, params)
            root.visibility = View.GONE
        }.onFailure {
            stopSelf()
        }
    }

    private fun createControlButton(iconRes: Int, onClick: () -> Unit): ImageButton {
        return ImageButton(this).apply {
            setImageResource(iconRes)
            setColorFilter(Color.WHITE)
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(36)).apply {
                marginStart = dp(4)
                marginEnd = dp(4)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun toggleExpanded() {
        setExpanded(!isExpanded)
    }

    private fun setExpanded(expand: Boolean) {
        isExpanded = expand
        collapsedRow?.visibility = if (expand) View.GONE else View.VISIBLE
        expandedBox?.visibility = if (expand) View.VISIBLE else View.GONE
    }

    private fun observePlaybackSnapshot() {
        scope.launch {
            AudioSessionHolder.playbackSnapshot.collect { snap ->
                val root = rootPill ?: return@collect
                if (!snap.hasActiveTrack) {
                    root.visibility = View.GONE
                    return@collect
                }
                root.visibility = View.VISIBLE
                collapsedTitle?.text = snap.title.ifBlank { getString(R.string.app_name) }
                expandedTitle?.text = snap.title.ifBlank { getString(R.string.app_name) }
                expandedArtist?.text = snap.artist
                (collapsedDot?.background as? GradientDrawable)?.setColor(
                    if (snap.isPlaying) Color.parseColor("#2DD4BF") else Color.parseColor("#E5BE67"),
                )
                playPauseBtn?.setImageResource(
                    if (snap.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                )
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        runCatching {
            rootPill?.let { windowManager?.removeView(it) }
        }
        rootPill = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onDestroy()
    }

    companion object {
        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            runCatching {
                context.startService(Intent(context, DynamicIslandOverlayService::class.java))
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, DynamicIslandOverlayService::class.java))
            }
        }
    }
}
