package com.example.ilauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Dynamic Island that lives inside the launcher. stage: 0 = idle pill, 1 = compact (live activity),
 * 2 = expanded. A single bouncy spring drives size and content fade, like the real thing.
 */
class IslandView(ctx: Context) : View(ctx) {
    private var stage = 0f
    private val holder = FloatValueHolder(0f)
    private val anim = SpringAnimation(holder).apply {
        setSpring(SpringForce(0f).setDampingRatio(0.6f).setStiffness(260f))
        setMinimumVisibleChange(0.002f)
        addUpdateListener { _, v, _ -> stage = v; invalidate() }
    }
    private val black = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.bold }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val arc = RectF()
    private val rectNow = RectF()
    private val timeFmt = SimpleDateFormat("h:mm", Locale.getDefault())
    private var cx = 0f
    private var cy = 0f
    private var pressed = false

    private val reset = Runnable { if (stage < 1.5f) go(0f) }
    private val collapse = Runnable { go(0f) }

    fun place(centerX: Float, centerY: Float) { cx = centerX; cy = centerY; invalidate() }
    private fun go(t: Float) { anim.animateToFinalPosition(t) }

    /** Short live-activity style pulse (e.g. charger connected). */
    fun pulse(ms: Long = 3200) {
        removeCallbacks(reset); removeCallbacks(collapse)
        go(1f)
        postDelayed(reset, ms)
    }

    override fun onDraw(c: Canvas) {
        val d = dens
        val idleW = 122 * d
        val idleH = 36 * d
        val compW = 205 * d
        val expW = min(width - 24 * d, 360 * d)
        val expH = 150 * d
        val s = stage
        val w = max(if (s <= 1f) idleW + (compW - idleW) * s else compW + (expW - compW) * (s - 1f), idleW * 0.8f)
        val h = max(if (s <= 1f) idleH else idleH + (expH - idleH) * (s - 1f), idleH * 0.85f)
        val l = cx - w / 2f
        val t = cy - idleH / 2f
        rectNow.set(l, t, l + w, t + h)
        val rad = min(h / 2f, 46 * d)
        c.drawRoundRect(rectNow, rad, rad, black)

        val (lvl, charging) = Battery.read(context)
        val green = 0xFF30D158.toInt()

        val a1 = ((s - 0.55f) / 0.4f).coerceIn(0f, 1f) * (1f - ((s - 1.15f) / 0.35f).coerceIn(0f, 1f))
        if (a1 > 0f) {
            txt.textSize = 15 * d
            txt.color = green; txt.alpha = (255 * a1).toInt()
            txt.textAlign = Paint.Align.LEFT
            c.drawText(if (charging) "Charging" else "Battery", l + 22 * d, cy + 5.5f * d, txt)
            txt.textAlign = Paint.Align.RIGHT
            c.drawText("$lvl%", rectNow.right - 22 * d, cy + 5.5f * d, txt)
        }
        val a2 = ((s - 1.6f) / 0.4f).coerceIn(0f, 1f)
        if (a2 > 0f) {
            txt.textAlign = Paint.Align.LEFT
            txt.textSize = 36 * d
            txt.color = Color.WHITE; txt.alpha = (255 * a2).toInt()
            c.drawText(timeFmt.format(Date()), l + 24 * d, t + 66 * d, txt)
            txt.textSize = 14 * d
            txt.color = 0xFFAAAAAA.toInt(); txt.alpha = (255 * a2).toInt()
            c.drawText(if (charging) "Charging" else "On battery", l + 24 * d, t + 94 * d, txt)
            val rc = rectNow.right - 24 * d - 30 * d
            val ry = t + 82 * d
            arc.set(rc - 26 * d, ry - 26 * d, rc + 26 * d, ry + 26 * d)
            ring.strokeWidth = 7 * d
            ring.color = 0x33FFFFFF; ring.alpha = (51 * a2).toInt()
            c.drawArc(arc, 0f, 360f, false, ring)
            ring.color = if (charging) green else Color.WHITE; ring.alpha = (255 * a2).toInt()
            c.drawArc(arc, -90f, 360f * lvl / 100f, false, ring)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { pressed = rectNow.contains(e.x, e.y); return pressed }
            MotionEvent.ACTION_UP -> if (pressed) {
                pressed = false
                removeCallbacks(reset); removeCallbacks(collapse)
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                if (stage > 1.4f) go(0f) else { go(2f); postDelayed(collapse, 6000) }
                return true
            }
            MotionEvent.ACTION_CANCEL -> pressed = false
        }
        return pressed
    }
}
