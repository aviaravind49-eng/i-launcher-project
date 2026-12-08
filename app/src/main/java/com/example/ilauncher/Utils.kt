package com.example.ilauncher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Path
import android.graphics.Typeface
import android.os.Build
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.TextView
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

val View.dens: Float get() = resources.displayMetrics.density
fun View.dp(v: Float): Float = v * dens
fun View.dpi(v: Float): Int = (v * dens).toInt()

object Fonts {
    lateinit var bold: Typeface
    fun init(c: Context) {
        bold = c.resources.getFont(R.font.sf_pro_display_bold)
    }
}

fun tv(ctx: Context, text: String, sp: Float, color: Int = Color.WHITE): TextView {
    val t = TextView(ctx)
    t.text = text
    t.textSize = sp
    t.setTextColor(color)
    t.typeface = Fonts.bold
    t.includeFontPadding = false
    return t
}

private val running = java.util.WeakHashMap<View, HashMap<DynamicAnimation.ViewProperty, SpringAnimation>>()

/** iOS-style spring on any view property. Cancels the previous spring on the same property. */
fun View.spring(prop: DynamicAnimation.ViewProperty, to: Float, damping: Float = 0.6f, stiffness: Float = 400f) {
    val m = running.getOrPut(this) { HashMap() }
    m[prop]?.cancel()
    val a = SpringAnimation(this, prop, to)
    a.spring.setDampingRatio(damping)
    a.spring.setStiffness(stiffness)
    m[prop] = a
    a.start()
}

fun View.springScale(to: Float, damping: Float = 0.6f, stiffness: Float = 400f) {
    spring(DynamicAnimation.SCALE_X, to, damping, stiffness)
    spring(DynamicAnimation.SCALE_Y, to, damping, stiffness)
}

fun Context.reg(r: BroadcastReceiver, f: IntentFilter) {
    if (Build.VERSION.SDK_INT >= 33) registerReceiver(r, f, Context.RECEIVER_NOT_EXPORTED)
    else registerReceiver(r, f)
}

object Squircle {
    /** Superellipse (n=5) approximating the iOS continuous corner. */
    fun path(w: Float, h: Float, n: Double = 5.0): Path {
        val p = Path()
        val a = w / 2f
        val b = h / 2f
        val e = 2.0 / n
        val steps = 96
        for (i in 0..steps) {
            val t = 2.0 * PI * i / steps
            val c = cos(t)
            val s = sin(t)
            val x = a + a * (sign(c) * abs(c).pow(e)).toFloat()
            val y = b + b * (sign(s) * abs(s).pow(e)).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        return p
    }
}

object SquircleOutline : ViewOutlineProvider() {
    override fun getOutline(view: View, outline: Outline) {
        if (view.width > 0 && view.height > 0) {
            outline.setPath(Squircle.path(view.width.toFloat(), view.height.toFloat()))
        }
    }
}
