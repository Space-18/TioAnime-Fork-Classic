package com.axiel7.tioanime3.utils

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import androidx.core.content.res.ResourcesCompat
import com.axiel7.tioanime3.BuildConfig
import com.axiel7.tioanime3.R
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Holiday greeting shown over the home screen at startup: snow on December 25 and fireworks on
 * January 1 (device local date). Shown every time the app is opened that day, lasts a few seconds, closes on tap and is
 * skipped when the system animations are turned off.
 *
 * Debug builds can force it: `adb shell am start -n com.axiel7.tioanime3/.activity.MainActivity
 * --es holiday christmas|newyear`.
 */
object HolidayAnimation {

    enum class Kind { CHRISTMAS, NEW_YEAR }

    const val EXTRA_FORCE = "holiday"
    const val EXTRA_AFTER_LOGIN = "holidayAfterLogin"

    fun today(calendar: Calendar = Calendar.getInstance()): Kind? {
        val month = calendar.get(Calendar.MONTH)
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        return when {
            month == Calendar.DECEMBER && day == 25 -> Kind.CHRISTMAS
            month == Calendar.JANUARY && day == 1 -> Kind.NEW_YEAR
            else -> null
        }
    }

    fun maybeShow(activity: Activity) {
        val forced = if (BuildConfig.DEBUG) {
            when (activity.intent?.getStringExtra(EXTRA_FORCE)) {
                "christmas" -> Kind.CHRISTMAS
                "newyear" -> Kind.NEW_YEAR
                else -> null
            }
        } else null

        // Only when the app is opened (launcher icon or right after logging in), not when
        // MainActivity is recreated by other navigation such as up/back from a child screen.
        val intent = activity.intent
        val opened = (intent?.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER)) ||
            intent?.getBooleanExtra(EXTRA_AFTER_LOGIN, false) == true
        if (forced == null && !opened) return

        val calendar = Calendar.getInstance()
        val kind = forced ?: today(calendar) ?: return
        if (animationsDisabled(activity)) return

        val root = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val view = HolidayAnimationView(activity, kind, calendar.get(Calendar.YEAR))
        root.addView(view, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
    }

    private fun animationsDisabled(context: Context): Boolean = try {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    } catch (_: Exception) {
        false
    }
}

@SuppressLint("ViewConstructor")
class HolidayAnimationView(
    context: Context,
    private val kind: HolidayAnimation.Kind,
    year: Int,
) : View(context) {

    private val density = resources.displayMetrics.density
    private val random = Random(System.nanoTime())

    private val title = when (kind) {
        HolidayAnimation.Kind.CHRISTMAS -> context.getString(R.string.holiday_christmas)
        HolidayAnimation.Kind.NEW_YEAR -> context.getString(R.string.holiday_new_year, year)
    }
    private val subtitle = context.getString(R.string.holiday_subtitle)

    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#fcbe01")
        textAlign = Paint.Align.CENTER
        textSize = TITLE_SP * resources.displayMetrics.scaledDensity
        typeface = ResourcesCompat.getFont(context, R.font.asap)
        isFakeBoldText = true
        setShadowLayer(12 * density, 0f, 0f, Color.argb(200, 0, 0, 0))
    }
    private val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = SUBTITLE_SP * resources.displayMetrics.scaledDensity
        typeface = ResourcesCompat.getFont(context, R.font.asap)
        setShadowLayer(8 * density, 0f, 0f, Color.argb(200, 0, 0, 0))
    }
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val backgroundPaint = Paint()

    private var lastFrameNs = 0L
    private var elapsedMs = 0f
    private var closing = false
    private var textScale = 0f

    // ---- Snow ----
    private class Flake(
        var x: Float, var y: Float, val radius: Float, val speed: Float,
        val swayAmp: Float, val swaySpeed: Float, var phase: Float,
        val crystal: Boolean, var angle: Float, val spin: Float, val alpha: Int,
    )
    private val flakes = mutableListOf<Flake>()

    // ---- Fireworks ----
    private class Rocket(var x: Float, var y: Float, val vy: Float, val targetY: Float, val color: Int)
    private class Spark(
        var x: Float, var y: Float, var vx: Float, var vy: Float,
        var life: Float, val maxLife: Float, val color: Int, val size: Float,
    )
    private val rockets = mutableListOf<Rocket>()
    private val sparks = mutableListOf<Spark>()
    private var nextRocketMs = 0f
    private val fireworkColors = intArrayOf(
        Color.parseColor("#fcbe01"), Color.parseColor("#ff5252"), Color.parseColor("#40c4ff"),
        Color.parseColor("#e040fb"), Color.parseColor("#69f0ae"), Color.WHITE,
    )

    init {
        isClickable = true
        contentDescription = title
        alpha = 0f
        translationZ = 100 * density
        animate().alpha(1f).setDuration(FADE_IN_MS).start()
        android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 700
            startDelay = 150
            interpolator = OvershootInterpolator(2.2f)
            addUpdateListener { textScale = it.animatedValue as Float }
            start()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        announceForAccessibility(title)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        backgroundPaint.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(Color.argb(200, 6, 12, 21), Color.argb(120, 6, 12, 21), Color.argb(200, 6, 12, 21)),
            null, Shader.TileMode.CLAMP
        )
        // Fit title and subtitle to the width (small screens / large font scale), recomputed from
        // the base size so they grow back after rotating to landscape.
        val maxWidth = w * 0.9f
        fitText(titlePaint, title, TITLE_SP, maxWidth)
        fitText(subtitlePaint, subtitle, SUBTITLE_SP, maxWidth)
        // MainActivity handles rotation itself: spread existing flakes over the new size.
        if (oldw > 0 && oldh > 0) {
            val sx = w.toFloat() / oldw
            val sy = h.toFloat() / oldh
            flakes.forEach { it.x *= sx; it.y *= sy }
        }
        if (kind == HolidayAnimation.Kind.CHRISTMAS && flakes.isEmpty()) {
            repeat(110) { flakes += newFlake(w, h, anywhere = true) }
        }
    }

    private fun fitText(paint: Paint, text: String, baseSp: Float, maxWidth: Float) {
        paint.textSize = baseSp * resources.displayMetrics.scaledDensity
        val measured = paint.measureText(text)
        if (measured > maxWidth) paint.textSize *= maxWidth / measured
    }

    private fun newFlake(w: Int, h: Int, anywhere: Boolean): Flake {
        val crystal = random.nextFloat() < 0.18f
        val radius = if (crystal) (5f + random.nextFloat() * 6f) * density else (1.2f + random.nextFloat() * 3.3f) * density
        return Flake(
            x = random.nextFloat() * w,
            y = if (anywhere) random.nextFloat() * h else -radius * 2,
            radius = radius,
            speed = (35f + random.nextFloat() * 90f) * density * (if (crystal) 0.7f else 1f),
            swayAmp = (6f + random.nextFloat() * 18f) * density,
            swaySpeed = 0.6f + random.nextFloat() * 1.4f,
            phase = random.nextFloat() * (2 * PI).toFloat(),
            crystal = crystal,
            angle = random.nextFloat() * 60f,
            spin = (random.nextFloat() - 0.5f) * 90f,
            alpha = 150 + random.nextInt(105),
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = System.nanoTime()
        val dt = if (lastFrameNs == 0L) 0f else min((now - lastFrameNs) / 1_000_000_000f, 0.05f)
        lastFrameNs = now
        elapsedMs += dt * 1000f

        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), backgroundPaint)
        when (kind) {
            HolidayAnimation.Kind.CHRISTMAS -> drawSnow(canvas, dt)
            HolidayAnimation.Kind.NEW_YEAR -> drawFireworks(canvas, dt)
        }
        drawTitle(canvas)

        if (!closing && elapsedMs >= DURATION_MS) close()
        postInvalidateOnAnimation()
    }

    private fun drawSnow(canvas: Canvas, dt: Float) {
        val w = width
        val h = height
        for (i in flakes.indices) {
            val f = flakes[i]
            f.y += f.speed * dt
            f.phase += f.swaySpeed * dt
            f.angle += f.spin * dt
            val x = f.x + sin(f.phase) * f.swayAmp
            if (f.y - f.radius > h) flakes[i] = newFlake(w, h, anywhere = false)
            if (f.crystal) {
                linePaint.color = Color.WHITE
                linePaint.alpha = f.alpha
                linePaint.strokeWidth = 1.4f * density
                for (arm in 0 until 3) {
                    val a = Math.toRadians((f.angle + arm * 60f).toDouble())
                    val dx = (cos(a) * f.radius).toFloat()
                    val dy = (sin(a) * f.radius).toFloat()
                    canvas.drawLine(x - dx, f.y - dy, x + dx, f.y + dy, linePaint)
                }
            } else {
                particlePaint.color = Color.WHITE
                particlePaint.alpha = f.alpha
                canvas.drawCircle(x, f.y, f.radius, particlePaint)
            }
        }
    }

    private fun drawFireworks(canvas: Canvas, dt: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        // Launch new rockets until shortly before the greeting closes.
        if (!closing && elapsedMs >= nextRocketMs && elapsedMs < DURATION_MS - 900) {
            rockets += Rocket(
                x = w * (0.15f + random.nextFloat() * 0.7f),
                y = h,
                vy = -(h * (0.9f + random.nextFloat() * 0.35f)),
                targetY = h * (0.12f + random.nextFloat() * 0.3f),
                color = fireworkColors[random.nextInt(fireworkColors.size)],
            )
            nextRocketMs = elapsedMs + 280f + random.nextFloat() * 320f
        }

        val rocketIt = rockets.iterator()
        while (rocketIt.hasNext()) {
            val r = rocketIt.next()
            r.y += r.vy * dt
            linePaint.color = r.color
            linePaint.alpha = 220
            linePaint.strokeWidth = 2.5f * density
            canvas.drawLine(r.x, r.y, r.x, r.y + 18 * density, linePaint)
            if (r.y <= r.targetY) {
                explode(r.x, r.y, r.color)
                rocketIt.remove()
            }
        }

        val gravity = 160f * density
        val sparkIt = sparks.iterator()
        while (sparkIt.hasNext()) {
            val s = sparkIt.next()
            s.life -= dt
            if (s.life <= 0f) { sparkIt.remove(); continue }
            val drag = 1f - 1.6f * dt
            s.vx *= drag
            s.vy = s.vy * drag + gravity * dt
            s.x += s.vx * dt
            s.y += s.vy * dt
            val fade = (s.life / s.maxLife).coerceIn(0f, 1f)
            linePaint.color = s.color
            linePaint.alpha = (255 * fade).toInt()
            linePaint.strokeWidth = s.size
            // Short trail opposite to the motion.
            canvas.drawLine(s.x, s.y, s.x - s.vx * 0.045f, s.y - s.vy * 0.045f, linePaint)
        }
    }

    private fun explode(x: Float, y: Float, color: Int) {
        val count = 55 + random.nextInt(30)
        val power = (130f + random.nextFloat() * 120f) * density
        val second = if (random.nextFloat() < 0.4f) fireworkColors[random.nextInt(fireworkColors.size)] else color
        repeat(count) { i ->
            val angle = (i.toFloat() / count) * 2 * PI.toFloat() + random.nextFloat() * 0.15f
            val speed = power * (0.55f + random.nextFloat() * 0.45f)
            val life = 1.0f + random.nextFloat() * 0.7f
            sparks += Spark(
                x, y, cos(angle) * speed, sin(angle) * speed,
                life, life, if (i % 2 == 0) color else second, (1.6f + random.nextFloat() * 1.4f) * density,
            )
        }
    }

    private fun drawTitle(canvas: Canvas) {
        if (textScale <= 0f) return
        val cx = width / 2f
        val cy = height / 2f
        canvas.save()
        canvas.scale(textScale, textScale, cx, cy)
        canvas.drawText(title, cx, cy, titlePaint)
        canvas.drawText(subtitle, cx, cy + titlePaint.textSize * 0.9f, subtitlePaint)
        canvas.restore()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        close()
        return true
    }

    private fun close() {
        if (closing) return
        closing = true
        animate().cancel()
        animate().alpha(0f).setDuration(FADE_OUT_MS).withEndAction {
            (parent as? ViewGroup)?.removeView(this)
        }.start()
    }

    private companion object {
        const val DURATION_MS = 4500f
        const val TITLE_SP = 38f
        const val SUBTITLE_SP = 16f
        const val FADE_IN_MS = 350L
        const val FADE_OUT_MS = 600L
    }
}
