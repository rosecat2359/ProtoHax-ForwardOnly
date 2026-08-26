package com.holynsmp.app

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import kotlin.math.min

/**
 * A calm, Apple-style status orb. Not glass — a solid translucent ball with
 * a soft circular glow and restrained motion:
 *  - instant press feedback (scale down on touch-down),
 *  - spring-like release (critically damped with a touch of overshoot),
 *  - state color cross-fade (grey -> blue -> green),
 *  - gentle circular breathing while connecting/connected.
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
    private var breath = 1f
    private var currentColor = COLOR_IDLE

    private var pressAnimator: ValueAnimator? = null
    private var colorAnimator: ValueAnimator? = null
    private var breathAnimator: ValueAnimator? = null

    private val ballPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconPath = Path()

    init {
        ballPaint.color = COLOR_IDLE
        iconPaint.style = Paint.Style.STROKE
        iconPaint.strokeCap = Paint.Cap.ROUND
        iconPaint.color = 0xE6FFFFFF.toInt()

        setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    animateScaleTo(0.95f, 100L, DecelerateInterpolator(1.4f))
                    true
                }
                MotionEvent.ACTION_UP -> {
                    animateScaleTo(1f, 380L, OvershootInterpolator(0.7f))
                    performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    animateScaleTo(1f, 200L, DecelerateInterpolator(1.4f))
                    true
                }
                else -> true
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) / 2f * 0.88f

        canvas.save()
        canvas.scale(scale, scale, cx, cy)

        // Soft circular glow (always a circle — plain geometry, no surprises).
        val glowRadius = r * (1.15f + 0.12f * breath)
        glowPaint.shader = RadialGradient(
            cx, cy, glowRadius,
            intArrayOf(withAlpha(currentColor, (36 + 30 * breath).toInt()), Color.TRANSPARENT),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, glowRadius, glowPaint)

        // Ball body.
        ballPaint.color = currentColor
        canvas.drawCircle(cx, cy, r, ballPaint)

        // State glyph: power while idle/connecting, checkmark when connected.
        iconPaint.strokeWidth = r * 0.14f
        iconPaint.color = if (state == State.CONNECTED) 0xF2FFFFFF.toInt() else 0xE6FFFFFF.toInt()
        drawGlyph(canvas, cx, cy, r * 0.62f)

        canvas.restore()
    }

    private fun drawGlyph(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        if (state == State.CONNECTED) {
            // Checkmark.
            iconPath.reset()
            iconPath.moveTo(cx - s * 0.7f, cy)
            iconPath.lineTo(cx - s * 0.15f, cy + s * 0.55f)
            iconPath.lineTo(cx + s * 0.8f, cy - s * 0.6f)
            canvas.drawPath(iconPath, iconPaint)
        } else {
            // Power glyph.
            canvas.drawArc(
                cx - s, cy - s * 0.72f, cx + s, cy + s * 1.28f,
                -52f, 284f, false, iconPaint
            )
            canvas.drawLine(cx, cy - s * 0.62f, cx, cy + s * 0.12f, iconPaint)
        }
    }

    private fun updateState() {
        val targetColor = when (state) {
            State.IDLE -> COLOR_IDLE
            State.CONNECTING -> COLOR_CONNECTING
            State.CONNECTED -> COLOR_CONNECTED
        }
        // Interruptible color cross-fade from the live value.
        colorAnimator?.cancel()
        colorAnimator = ValueAnimator.ofObject(ArgbEvaluator(), currentColor, targetColor).apply {
            duration = 320L
            addUpdateListener {
                currentColor = it.animatedValue as Int
                invalidate()
            }
            start()
        }
        breathAnimator?.cancel()
        if (state == State.CONNECTING || state == State.CONNECTED) {
            breath = 0f
            breathAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1100L
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                addUpdateListener {
                    breath = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            breath = 0f
            invalidate()
        }
    }

    private fun animateScaleTo(target: Float, duration: Long, interpolator: android.view.animation.Interpolator) {
        pressAnimator?.cancel()  // always start from the presentation value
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

    companion object {
        val COLOR_IDLE = Color.rgb(44, 44, 46)          // systemGray6
        val COLOR_CONNECTING = Color.rgb(10, 132, 255)  // systemBlue
        val COLOR_CONNECTED = Color.rgb(48, 209, 88)    // systemGreen
    }
}
