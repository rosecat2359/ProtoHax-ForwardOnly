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
    private var shadowAlpha = 0.28f
    private var shadowDy = 0.05f

    private var pressAnimator: ValueAnimator? = null
    private var colorAnimator: ValueAnimator? = null
    private var breathAnimator: ValueAnimator? = null

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val volumePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconPath = Path()

    init {
        iconPaint.style = Paint.Style.STROKE
        iconPaint.strokeCap = Paint.Cap.ROUND
        iconPaint.color = 0xE6FFFFFF.toInt()
        edgePaint.style = Paint.Style.STROKE
        edgePaint.strokeCap = Paint.Cap.ROUND
        edgePaint.color = 0x24FFFFFF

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

        // Soft drop shadow — lifts the orb off the background; deepens on press.
        val shadowCenterY = cy + shadowDy * r
        shadowPaint.shader = RadialGradient(
            cx, shadowCenterY, r * 1.08f,
            intArrayOf(withAlpha(Color.BLACK, (shadowAlpha * 255).toInt()), Color.TRANSPARENT),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, shadowCenterY, r * 1.08f, shadowPaint)

        // Ball body: subtle same-hue volume gradient (brighter top, deeper edge).
        volumePaint.shader = RadialGradient(
            cx, cy * 0.92f, r,
            intArrayOf(shade(currentColor, 1.06f), currentColor, shade(currentColor, 0.88f)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r, volumePaint)

        // Thin bright rim on the top edge — light catching the material.
        edgePaint.strokeWidth = r * 0.05f
        canvas.drawArc(cx - r, cy - r, cx + r, cy + r, -150f, 120f, false, edgePaint)

        // State glyph: power while idle/connecting, checkmark when connected.
        iconPaint.strokeWidth = r * 0.13f
        iconPaint.color = if (state == State.CONNECTED) 0xEBFFFFFF.toInt() else 0xE6FFFFFF.toInt()
        drawGlyph(canvas, cx, cy, r * 0.62f)

        canvas.restore()
    }

    private fun drawGlyph(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        if (state == State.CONNECTED) {
            // Checkmark, bounding box roughly symmetric around (cx, cy).
            iconPath.reset()
            iconPath.moveTo(cx - s * 0.7f, cy + 0.15f * s)
            iconPath.lineTo(cx - 0.1f * s, cy + 0.55f * s)
            iconPath.lineTo(cx + 0.8f * s, cy - 0.5f * s)
            canvas.drawPath(iconPath, iconPaint)
        } else {
            // Power glyph centered on (cx, cy).
            canvas.drawArc(
                cx - s, cy - s, cx + s, cy + s,
                -52f, 284f, false, iconPaint
            )
            canvas.drawLine(cx, cy - 0.9f * s, cx, cy + 0.05f * s, iconPaint)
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
        val pressed = target < 1f
        val fromAlpha = shadowAlpha
        val toAlpha = if (pressed) 0.40f else 0.28f
        val fromDy = shadowDy
        val toDy = if (pressed) 0.10f else 0.05f
        pressAnimator = ValueAnimator.ofFloat(scale, target).apply {
            this.duration = duration
            this.interpolator = interpolator
            addUpdateListener {
                val f = it.animatedFraction
                scale = it.animatedValue as Float
                shadowAlpha = fromAlpha + (toAlpha - fromAlpha) * f
                shadowDy = fromDy + (toDy - fromDy) * f
                invalidate()
            }
            start()
        }
    }

    private fun shade(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    companion object {
        val COLOR_IDLE = Color.rgb(44, 44, 46)          // systemGray6
        val COLOR_CONNECTING = Color.rgb(10, 132, 255)  // systemBlue
        val COLOR_CONNECTED = Color.rgb(48, 209, 88)    // systemGreen
    }
}
