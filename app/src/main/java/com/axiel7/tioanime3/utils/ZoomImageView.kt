package com.axiel7.tioanime3.utils

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.appcompat.widget.AppCompatImageView

/**
 * ImageView with matrix-based zoom:
 * - Pinch zooms around the point between the fingers (no jumping), 1x–5x.
 * - Drag pans while zoomed; the image never leaves the edges.
 * - Double tap animates between fit and 2.5x at the tapped point.
 * - Single tap calls [onTap] (used to show/hide the viewer controls).
 * While zoomed it keeps the touch (parent ViewPager doesn't swipe); zoom out to change image.
 */
class ZoomImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : AppCompatImageView(context, attrs) {

    var onTap: (() -> Unit)? = null

    private val drawMatrix = Matrix()
    private val values = FloatArray(9)
    private val rect = RectF()
    private var baseScale = 1f
    private var animator: ValueAnimator? = null

    /** Zoom relative to "fit center" (1 = fit). */
    private val zoom: Float
        get() { drawMatrix.getValues(values); return values[Matrix.MSCALE_X] / baseScale }

    val isZoomed get() = zoom > 1.01f

    init {
        scaleType = ScaleType.MATRIX
    }

    override fun setImageDrawable(drawable: Drawable?) {
        super.setImageDrawable(drawable)
        resetToFit()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        resetToFit()
    }

    fun resetToFit() {
        animator?.cancel()
        val d = drawable ?: return
        if (width == 0 || height == 0 || d.intrinsicWidth <= 0 || d.intrinsicHeight <= 0) return
        baseScale = minOf(width / d.intrinsicWidth.toFloat(), height / d.intrinsicHeight.toFloat())
        drawMatrix.reset()
        drawMatrix.postScale(baseScale, baseScale)
        drawMatrix.postTranslate((width - d.intrinsicWidth * baseScale) / 2f, (height - d.intrinsicHeight * baseScale) / 2f)
        imageMatrix = drawMatrix
    }

    private fun zoomBy(factor: Float, fx: Float, fy: Float) {
        val target = (zoom * factor).coerceIn(1f, 5f)
        val f = target / zoom
        drawMatrix.postScale(f, f, fx, fy)
        keepInBounds()
        imageMatrix = drawMatrix
    }

    /** Centers the image on an axis where it's smaller than the view, otherwise clamps to the edges. */
    private fun keepInBounds() {
        val d = drawable ?: return
        rect.set(0f, 0f, d.intrinsicWidth.toFloat(), d.intrinsicHeight.toFloat())
        drawMatrix.mapRect(rect)
        val dx = when {
            rect.width() <= width -> (width - rect.width()) / 2f - rect.left
            rect.left > 0 -> -rect.left
            rect.right < width -> width - rect.right
            else -> 0f
        }
        val dy = when {
            rect.height() <= height -> (height - rect.height()) / 2f - rect.top
            rect.top > 0 -> -rect.top
            rect.bottom < height -> height - rect.bottom
            else -> 0f
        }
        drawMatrix.postTranslate(dx, dy)
    }

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            zoomBy(detector.scaleFactor, detector.focusX, detector.focusY)
            return true
        }
    })

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            onTap?.invoke()
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            val from = zoom
            val to = if (from > 1.01f) 1f else 2.5f
            animator?.cancel()
            animator = ValueAnimator.ofFloat(from, to).apply {
                duration = 220
                addUpdateListener { zoomBy((it.animatedValue as Float) / zoom, e.x, e.y) }
                start()
            }
            return true
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            if (!isZoomed || scaleDetector.isInProgress) return false
            drawMatrix.postTranslate(-dx, -dy)
            keepInBounds()
            imageMatrix = drawMatrix
            return true
        }
    })

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)
        // Keep the gesture while zooming/zoomed so the pager doesn't change image.
        parent?.requestDisallowInterceptTouchEvent(isZoomed || event.pointerCount > 1)
        return true
    }
}
