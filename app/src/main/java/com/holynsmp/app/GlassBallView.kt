package com.holynsmp.app

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import kotlin.math.min

/**
 * Liquid-glass ball: translucent material with a top specular highlight,
 * bottom reflection, thin bright rim, state-colored breathing glow, and
 * spring-like press/rel ease motion (Apple-style fluid interaction:
 * instant feedback on touch-down, interruptible animations).
 */
class GlassBallView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class State { IDLE, CONNECTING, CONNECTED }

    var state: State = State.IDLE
        set(value) {
            if (field == value) return
            field = value
            updateState()
        }

    private var scale = 1f
    private var breath = 0.25f
    private var currentGlowColor = Color.TRANSPARENT

    private var pressAnimator: ValueAnimator? = null
    private var colorAnimator: ValueAnimator? = null
    private var breathAnimator: ValueAnimator? = null

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val reflectionPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        // Touch feedback must start on press, instantly.
        setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    animateScaleTo(0.95f, 100L, DecelerateInterpolator(1.2f))
                    true
                }
                MotionEvent.ACTION_UP -> {
                    animateScaleTo(1f, 420L, OvershootInterpolator(0.8f))
                    performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    animateScaleTo(1f, 220L, DecelerateInterpolator(1.2f))
                    true
                }
                else -> true
            }
        }
        // The interaction that preceded the release was a tap: critical damp,
        // but a touch of bounce (overshoot 0.8) makes the ball feel alive.
        rimPaint.style = Paint.Style.STROKE
        rimPaint.strokeWidth = dp(2f)
        rimPaint.color = 0x4DFFFFFF
        iconPaint.style = Paint.Style.STROKE
        iconPaint.strokeCap = Paint.Cap.ROUND
        iconPaint.color = 0xCCFFFFFF.toInt()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) / 2f - dp(2f)

        canvas.save()
        canvas.scale(scale, scale, cx, cy)

        // 1. State glow (breathing), drawn behind the ball.
        if (currentGlowColor != Color.TRANSPARENT) {
            glowPaint.shader = RadialGradient(
                cx, cy, r * 1.55f,
                intArrayOf(withAlpha(currentGlowColor, (breath * 190).toInt()), Color.TRANSPARENT),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, r * 1.55f, glowPaint)
        }

        // 2. Ball body: translucent blue-grey glass.
        bodyPaint.shader = RadialGradient(
            cx, cy * 0.85f, r,
            intArrayOf(0x66FFFFFF, 0x338F9BC6, 0x146B76A3),
            floatArrayOf(0f, 0.72f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r, bodyPaint)

        // 3. Top specular highlight — light catching the material.
        highlightPaint.shader = RadialGradient(
            cx, cy - r * 0.48f, r * 0.78f,
            intArrayOf(0xB3FFFFFF.toInt(), 0x00FFFFFF),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawOval(
            cx - r * 0.74f, cy - r * 0.98f,
            cx + r * 0.74f, cy - r * 0.08f, highlightPaint
        )

        // 4. Bottom inner reflection — thickness reads as glass.
        reflectionPaint.shader = RadialGradient(
            cx, cy + r * 0.72f, r * 0.9f,
            intArrayOf(0x30FFFFFF, 0x00FFFFFF),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawOval(
            cx - r * 0.82f, cy + r * 0.3f,
            cx + r * 0.82f, cy + r * 1.12f, reflectionPaint
        )

        // 5. Bright rim — the edge where light refracts.
        canvas.drawCircle(cx, cy, r, rimPaint)

        // 6. Power glyph hint (tap to connect).
        drawPowerGlyph(canvas, cx, cy, r * 0.34f)

        canvas.restore()
    }

    private fun drawPowerGlyph(canvas: Canvas, cx: Float, cy: Float, ir: Float) {
        iconPaint.strokeWidth = ir * 0.16f
        val rect = RectF(cx - ir, cy - ir * 0.62f, cx + ir, cy + ir * 1.38f)
        canvas.drawArc(rect, -52f, 284f, false, iconPaint)
        canvas.drawLine(cx, cy - ir * 0.55f, cx, cy + ir * 0.18f, iconPaint)
    }

    private fun updateState() {
        val targetColor = when (state) {
            State.IDLE -> Color.TRANSPARENT
            State.CONNECTING -> Color.rgb(84, 156, 255)  // calm blue
            State.CONNECTED -> Color.rgb(64, 224, 150)   // living green
        }
        // Interruptible: any in-flight color/breath animation is replaced
        // from its current value, never restarted from the target.
        colorAnimator?.cancel()
        colorAnimator = ValueAnimator.ofObject(ArgbEvaluator(), currentGlowColor, targetColor).apply {
            duration = 380L
            addUpdateListener {
                currentGlowColor = it.animatedValue as Int
                invalidate()
            }
            start()
        }
        breathAnimator?.cancel()
        if (state == State.CONNECTING || state == State.CONNECTED) {
            breath = 0.25f
            breathAnimator = ValueAnimator.ofFloat(0.12f, 0.55f).apply {
                duration = 1300L
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                addUpdateListener {
                    breath = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            breath = 0.25f
            invalidate()
        }
    }

    private fun animateScaleTo(target: Float, duration: Long, interpolator: android.view.animation.Interpolator) {
        pressAnimator?.cancel()  // start from the presentation (current) value
        pressAnimator = ValueAnimator.ofFloat(scale, target).apply {
            this.duration = duration
            this.interpolator = interpolator
            addUpdateListener {
                scale = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
}
