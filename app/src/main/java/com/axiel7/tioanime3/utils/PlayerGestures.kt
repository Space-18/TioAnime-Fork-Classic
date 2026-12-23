package com.axiel7.tioanime3.utils

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import com.axiel7.tioanime3.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Vertical swipe gestures on the player: left half = brightness (only this window),
 * right half = media volume. Taps and horizontal moves are left to the PlayerView
 * (show/hide controls), so the normal controls keep working.
 */
class PlayerGestures(
    private val activity: Activity,
    private val target: View,
    private val indicator: View,
) {
    private enum class Mode { NONE, BRIGHTNESS, VOLUME }

    private val audio = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val maxVolume = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    private val touchSlop = ViewConfiguration.get(activity).scaledTouchSlop
    private val icon: ImageView = indicator.findViewById(R.id.gesture_icon)
    private val progress: ProgressBar = indicator.findViewById(R.id.gesture_progress)
    private val label: TextView = indicator.findViewById(R.id.gesture_text)
    private val hide = Runnable { indicator.visibility = View.GONE }

    /** Screen lock: every touch is swallowed and reported to [onLockedTouch]. */
    var locked = false
    /** Gestures off (e.g. picture-in-picture): touches go to the PlayerView untouched. */
    var disabled = false
    var onLockedTouch: (() -> Unit)? = null

    private var mode = Mode.NONE
    private var ignore = false
    private var downX = 0f
    private var downY = 0f
    private var startBrightness = 0f
    private var startVolume = 0f

    @SuppressLint("ClickableViewAccessibility")
    fun attach() {
        target.setOnTouchListener { _, e -> onTouch(e) }
    }

    /** Returns true only while a brightness/volume swipe is in progress. */
    private fun onTouch(e: MotionEvent): Boolean {
        if (locked) {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) onLockedTouch?.invoke()
            return true
        }
        if (disabled) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                mode = Mode.NONE
                downX = e.x
                downY = e.y
                // Skip the top/bottom edges: status bar pull-down and gesture navigation live there.
                val edge = target.height * 0.08f
                ignore = e.y < edge || e.y > target.height - edge
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                if (ignore || e.pointerCount > 1) return mode != Mode.NONE
                val dy = downY - e.y
                if (mode == Mode.NONE) {
                    if (abs(dy) < touchSlop * 2 || abs(dy) < abs(e.x - downX) * 1.5f) return false
                    mode = if (downX < target.width / 2f) Mode.BRIGHTNESS else Mode.VOLUME
                    startBrightness = currentBrightness()
                    startVolume = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                    downY = e.y // start counting from here so the value doesn't jump
                    return true
                }
                // A full swipe over ~80% of the view height goes from 0 to 100%.
                val delta = (downY - e.y) / (target.height * 0.8f)
                when (mode) {
                    Mode.BRIGHTNESS -> setBrightness(startBrightness + delta)
                    Mode.VOLUME -> setVolume(startVolume + delta * maxVolume)
                    Mode.NONE -> Unit
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val handled = mode != Mode.NONE
                mode = Mode.NONE
                if (handled) {
                    indicator.removeCallbacks(hide)
                    indicator.postDelayed(hide, 700)
                }
                return handled
            }
        }
        return mode != Mode.NONE
    }

    /** Window brightness 0..1; when the app never set it, start from the system value. */
    private fun currentBrightness(): Float {
        val own = activity.window.attributes.screenBrightness
        if (own >= 0f) return own
        val system = runCatching {
            Settings.System.getInt(activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        }.getOrDefault(128)
        return (system / 255f).coerceIn(0.01f, 1f)
    }

    private fun setBrightness(value: Float) {
        val v = value.coerceIn(0.01f, 1f)
        val params = activity.window.attributes
        params.screenBrightness = v
        activity.window.attributes = params
        show(R.drawable.ic_gesture_brightness, (v * 100).roundToInt())
    }

    private fun setVolume(value: Float) {
        val v = value.roundToInt().coerceIn(0, maxVolume)
        if (v != audio.getStreamVolume(AudioManager.STREAM_MUSIC)) {
            runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0) }
        }
        val percent = v * 100 / maxVolume
        show(if (v == 0) R.drawable.ic_gesture_volume_off else R.drawable.ic_gesture_volume, percent)
    }

    private fun show(iconRes: Int, percent: Int) {
        indicator.removeCallbacks(hide)
        icon.setImageResource(iconRes)
        progress.progress = percent
        label.text = "$percent%"
        indicator.visibility = View.VISIBLE
    }
}
