package com.example.ilauncher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.BatteryManager
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.min

object Battery {
    fun read(ctx: Context): Pair<Int, Boolean> {
        val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val lv = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val sc = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val st = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val ch = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
        return Pair(if (lv < 0 || sc <= 0) 0 else lv * 100 / sc, ch)
    }
}

class ClockFace(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tick = object : Runnable {
        override fun run() {
            invalidate()
            postDelayed(this, 1000L - System.currentTimeMillis() % 1000L)
        }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); post(tick) }
    override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        val d = dens
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) / 2f
        p.style = Paint.Style.FILL
        p.color = 0xFFF8F8FA.toInt()
        c.drawCircle(cx, cy, r, p)
        p.color = Color.BLACK
        p.strokeCap = Paint.Cap.ROUND
        for (i in 0 until 12) {
            c.save()
            c.rotate(i * 30f, cx, cy)
            val big = i % 3 == 0
            p.strokeWidth = (if (big) 3f else 1.5f) * d
            c.drawLine(cx, cy - r + 6 * d, cx, cy - r + (if (big) 15 else 11) * d, p)
            c.restore()
        }
        val cal = Calendar.getInstance()
        val s = cal.get(Calendar.SECOND) + cal.get(Calendar.MILLISECOND) / 1000f
        val m = cal.get(Calendar.MINUTE) + s / 60f
        val h = (cal.get(Calendar.HOUR) % 12) + m / 60f
        hand(c, cx, cy, h * 30f, r * 0.5f, 4.5f * d, Color.BLACK)
        hand(c, cx, cy, m * 6f, r * 0.78f, 3f * d, Color.BLACK)
        hand(c, cx, cy, s * 6f, r * 0.84f, 1.6f * d, 0xFFFF9500.toInt())
        p.style = Paint.Style.FILL
        p.color = 0xFFFF9500.toInt()
        c.drawCircle(cx, cy, 3.5f * d, p)
    }

    private fun hand(c: Canvas, cx: Float, cy: Float, deg: Float, len: Float, w: Float, color: Int) {
        c.save()
        c.rotate(deg, cx, cy)
        p.color = color
        p.strokeWidth = w
        c.drawLine(cx, cy, cx, cy - len, p)
        c.restore()
    }
}

class BatteryView(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var lvl = 0
    private var charging = false
    private val oval = RectF()
    private val rx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { refresh() }
    }

    private fun refresh() {
        val (l, c) = Battery.read(context)
        lvl = l; charging = c; invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        context.reg(rx, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        refresh()
    }

    override fun onDetachedFromWindow() {
        try { context.unregisterReceiver(rx) } catch (_: Exception) {}
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        val d = dens
        val pad = 16 * d
        val dia = height - 2 * pad
        oval.set(pad + 5 * d, pad + 5 * d, pad + dia - 5 * d, pad + dia - 5 * d)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 10 * d
        p.strokeCap = Paint.Cap.ROUND
        p.color = 0x44FFFFFF
        c.drawArc(oval, 0f, 360f, false, p)
        p.color = if (charging) 0xFF30D158.toInt() else if (lvl <= 20) 0xFFFF453A.toInt() else Color.WHITE
        c.drawArc(oval, -90f, 360f * lvl / 100f, false, p)
        p.style = Paint.Style.FILL
        p.typeface = Fonts.bold
        p.textAlign = Paint.Align.LEFT
        p.color = Color.WHITE
        p.textSize = 40 * d
        val x = pad * 2 + dia
        c.drawText("$lvl%", x, height / 2f + 6 * d, p)
        p.textSize = 14 * d
        p.color = 0xB3FFFFFF.toInt()
        c.drawText(if (charging) "Charging" else "On Battery", x, height / 2f + 30 * d, p)
    }
}

object Widgets {
    /** Glass card + small caption under it, like the iOS "Widget Name" label. gap = horizontal gap (dp) to neighbours. */
    fun holder(ctx: Context, content: View, caption: String, gap: Float = 0f): LinearLayout {
        val d = ctx.resources.displayMetrics.density
        val col = LinearLayout(ctx)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding((gap * d).toInt(), 0, (gap * d).toInt(), 0)
        val panel = GlassPanel(ctx, 24f)
        panel.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        col.addView(panel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val t = tv(ctx, caption, 10.5f, 0xCCFFFFFF.toInt())
        t.gravity = Gravity.CENTER
        t.setShadowLayer(3f, 0f, 1f, 0x66000000)
        col.addView(t, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (18 * d).toInt()))
        return col
    }

    fun clock(ctx: Context): LinearLayout {
        val pad = (14 * ctx.resources.displayMetrics.density).toInt()
        val box = FrameLayout(ctx)
        box.setPadding(pad, pad, pad, pad)
        box.addView(ClockFace(ctx), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        return holder(ctx, box, "Clock", 6f)
    }

    fun calendar(ctx: Context): LinearLayout {
        val d = ctx.resources.displayMetrics.density
        val box = LinearLayout(ctx)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding((16 * d).toInt(), (14 * d).toInt(), (16 * d).toInt(), (10 * d).toInt())
        val now = Date()
        box.addView(tv(ctx, SimpleDateFormat("EEEE", Locale.getDefault()).format(now).uppercase(), 13f, 0xFFFF453A.toInt()))
        box.addView(tv(ctx, SimpleDateFormat("d", Locale.getDefault()).format(now), 52f))
        box.addView(tv(ctx, SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(now), 12f, 0xB3FFFFFF.toInt()))
        return holder(ctx, box, "Calendar", 6f)
    }

    fun battery(ctx: Context) = holder(ctx, BatteryView(ctx), "Battery", 6f)
}
