package com.aura.browser.feature.browser.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Matrix
import android.media.AudioManager
import android.provider.Settings
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import kotlin.math.abs
import kotlin.math.roundToInt

enum class GestureKind { BRIGHTNESS, VOLUME, ZOOM }

/**
 * Hosts a [GeckoView] and, while [gesturesEnabled] (fullscreen video), adds the gestures a native
 * video app has:
 * - vertical swipe on the left half: brightness
 * - vertical swipe on the right half: volume
 * - pinch: zoom the video picture only (the page's controls stay where they are)
 *
 * A touch that starts in the middle band is held back from the page until it is clear what it is.
 * If it turns out to be a brightness/volume swipe or a pinch, the page never sees it (so the player's
 * controls do not pop up as if the screen had been tapped). If it is a tap, a press-and-hold or any other
 * swipe, the held touch is replayed to the page, so the page's own controls still work.
 */
class VideoGestureLayout(context: Context) : FrameLayout(context) {

    fun interface Listener {
        fun onFeedback(kind: GestureKind, percent: Int)
    }

    private enum class Mode { NONE, PENDING, FORWARD, BRIGHTNESS, VOLUME, ZOOM }

    val geckoView = GeckoView(context)
    var listener: Listener? = null

    /** Receives (scale, focusX, focusY) as fractions of the screen; returns false if the page can't zoom its video. */
    var zoomSink: ((Float, Float, Float) -> Boolean)? = null

    var gesturesEnabled: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            if (!value) resetEffects()
        }

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var mode = Mode.NONE
    private var pendingDown: MotionEvent? = null
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var level = 0f
    private var zoom = 1f
    private var zoomedByPage = false

    private val longPressRunnable = Runnable {
        // Finger held still: let the page have the touch (press-and-hold features such as 2x speed).
        if (mode == Mode.PENDING) startForwarding(null)
    }

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                if (!zoomedByPage) {
                    geckoView.pivotX = detector.focusX
                    geckoView.pivotY = detector.focusY
                }
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                zoom = (zoom * detector.scaleFactor).coerceIn(1f, MAX_ZOOM)
                applyZoom(detector.focusX / width.coerceAtLeast(1), detector.focusY / height.coerceAtLeast(1))
                listener?.onFeedback(GestureKind.ZOOM, (zoom * 100).roundToInt())
                return true
            }
        },
    )

    init {
        addView(geckoView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun bindSession(session: GeckoSession) {
        if (geckoView.session !== session) {
            geckoView.releaseSession()
            geckoView.setSession(session)
        }
    }

    fun release() {
        resetEffects()
        geckoView.releaseSession()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (!gesturesEnabled) return false

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                clearPending()
                downX = ev.x
                downY = ev.y
                lastY = ev.y
                val inSafeBand = downY > height * 0.12f && downY < height * 0.80f
                if (inSafeBand) {
                    // Hold the touch back from the page until we know what it is.
                    pendingDown = MotionEvent.obtain(ev)
                    mode = Mode.PENDING
                    postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout().toLong())
                    return true
                }
                mode = Mode.NONE
                return false
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                // Pinch that started on a touch the page already has (top / bottom strip).
                if (mode == Mode.NONE && ev.pointerCount == 2) {
                    beginZoom(ev)
                    return true
                }
            }
        }
        return mode != Mode.NONE
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (!gesturesEnabled) return super.onTouchEvent(ev)

        when (mode) {
            Mode.NONE -> return super.onTouchEvent(ev)
            Mode.PENDING -> handlePending(ev)
            Mode.FORWARD -> {
                forward(ev)
                if (isEnd(ev)) endGesture()
            }
            Mode.ZOOM -> {
                scaleDetector.onTouchEvent(ev)
                if (isEnd(ev)) endGesture()
            }
            Mode.BRIGHTNESS, Mode.VOLUME -> {
                if (ev.actionMasked == MotionEvent.ACTION_MOVE) {
                    val delta = (lastY - ev.y) / height * SWIPE_GAIN
                    lastY = ev.y
                    level = (level + delta).coerceIn(0f, 1f)
                    if (mode == Mode.BRIGHTNESS) applyBrightness(level) else applyVolume(level)
                }
                if (isEnd(ev)) endGesture()
            }
        }
        return true
    }

    private fun handlePending(ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                if (ev.pointerCount != 1) return
                val dx = ev.x - downX
                val dy = ev.y - downY
                val farEnough = abs(dx) > touchSlop * 2 || abs(dy) > touchSlop * 2
                if (!farEnough) return
                if (abs(dy) > abs(dx) * 1.5f) {
                    removeCallbacks(longPressRunnable)
                    clearPending()
                    beginAdjust(left = downX < width / 2f)
                    lastY = ev.y
                } else {
                    startForwarding(ev)
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (ev.pointerCount == 2) {
                    removeCallbacks(longPressRunnable)
                    clearPending()
                    beginZoom(ev)
                }
            }
            MotionEvent.ACTION_UP -> {
                // A plain tap: replay it so the page's controls react.
                removeCallbacks(longPressRunnable)
                val down = pendingDown
                pendingDown = null
                mode = Mode.NONE
                if (down != null) {
                    forward(down)
                    down.recycle()
                    forward(ev)
                }
            }
            MotionEvent.ACTION_CANCEL -> endGesture()
        }
    }

    /** Hands the held-back touch (and everything after it) over to the page. */
    private fun startForwarding(current: MotionEvent?) {
        removeCallbacks(longPressRunnable)
        val down = pendingDown ?: return
        pendingDown = null
        mode = Mode.FORWARD
        forward(down)
        down.recycle()
        if (current != null) forward(current)
    }

    private fun forward(event: MotionEvent) {
        val copy = MotionEvent.obtain(event)
        if (geckoView.scaleX != 1f || geckoView.scaleY != 1f) {
            val inverse = Matrix()
            if (geckoView.matrix.invert(inverse)) copy.transform(inverse)
        }
        geckoView.dispatchTouchEvent(copy)
        copy.recycle()
    }

    private fun beginZoom(ev: MotionEvent) {
        mode = Mode.ZOOM
        scaleDetector.onTouchEvent(ev)
    }

    private fun applyZoom(focusX: Float, focusY: Float) {
        val scale = if (zoom < 1.02f) 1f else zoom
        val handled = zoomSink?.invoke(scale, focusX, focusY) == true
        zoomedByPage = handled
        if (handled) {
            geckoView.scaleX = 1f
            geckoView.scaleY = 1f
        } else {
            // The page has no content script to zoom its video: fall back to scaling the whole view.
            geckoView.scaleX = scale
            geckoView.scaleY = scale
        }
    }

    private fun isEnd(ev: MotionEvent) =
        ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL

    private fun endGesture() {
        removeCallbacks(longPressRunnable)
        clearPending()
        mode = Mode.NONE
    }

    private fun clearPending() {
        pendingDown?.recycle()
        pendingDown = null
    }

    override fun onDetachedFromWindow() {
        resetEffects()
        super.onDetachedFromWindow()
    }

    private fun beginAdjust(left: Boolean) {
        if (left) {
            mode = Mode.BRIGHTNESS
            level = currentBrightness()
        } else {
            mode = Mode.VOLUME
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            level = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
        }
    }

    private fun currentBrightness(): Float {
        val window = hostActivity()?.window ?: return 0.5f
        val explicit = window.attributes.screenBrightness
        if (explicit >= 0f) return explicit
        val system = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        }.getOrDefault(128)
        return (system / 255f).coerceIn(0f, 1f)
    }

    private fun applyBrightness(value: Float) {
        val window = hostActivity()?.window ?: return
        val attributes = window.attributes
        attributes.screenBrightness = value.coerceAtLeast(MIN_BRIGHTNESS)
        window.attributes = attributes
        listener?.onFeedback(GestureKind.BRIGHTNESS, (value * 100).roundToInt())
    }

    private fun applyVolume(value: Float) {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (value * max).roundToInt().coerceIn(0, max), 0)
        listener?.onFeedback(GestureKind.VOLUME, (value * 100).roundToInt())
    }

    private fun resetEffects() {
        removeCallbacks(longPressRunnable)
        clearPending()
        mode = Mode.NONE
        if (zoom != 1f) {
            zoom = 1f
            zoomSink?.invoke(1f, 0.5f, 0.5f)
        }
        zoomedByPage = false
        geckoView.scaleX = 1f
        geckoView.scaleY = 1f
        hostActivity()?.window?.let { window ->
            val attributes = window.attributes
            if (attributes.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
                attributes.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = attributes
            }
        }
    }

    private fun hostActivity(): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    private companion object {
        const val MAX_ZOOM = 4f
        const val MIN_BRIGHTNESS = 0.02f
        const val SWIPE_GAIN = 1.4f
    }
}
