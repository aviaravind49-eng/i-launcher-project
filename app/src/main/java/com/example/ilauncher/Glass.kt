package com.example.ilauncher

import android.content.Context
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import kotlin.math.max
import kotlin.math.min

enum class GlassStyle { CONVEX, CONCAVE, ICON }

/**
 * Draws the glass look: CONVEX = domed lens (bright top-left rim, soft bottom refraction),
 * CONCAVE = inset well (dark inner top shadow, bright bottom lip), ICON = light gloss over app icons.
 */
class GlassDrawable(
    private val radiusDp: Float,
    private val kind: GlassStyle,
    private val squircle: Boolean = false
) : Drawable() {

    private val path = Path()
    private val rect = RectF()
    private val fillP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hiP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadeP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val clamp = Shader.TileMode.CLAMP

    override fun onBoundsChange(b: Rect) {
        rect.set(b)
        path.reset()
        val d = Resources.getSystem().displayMetrics.density
        if (rect.width() <= 0f || rect.height() <= 0f) return
        if (squircle) {
            val p = Squircle.path(rect.width(), rect.height())
            p.offset(rect.left, rect.top)
            path.addPath(p)
        } else {
            val r = min(radiusDp * d, min(rect.width(), rect.height()) / 2f)
            path.addRoundRect(rect, r, r, Path.Direction.CW)
        }
        val l = rect.left; val t = rect.top; val r2 = rect.right; val bt = rect.bottom
        val w = rect.width(); val h = rect.height()
        when (kind) {
            GlassStyle.CONVEX -> {
                fillP.color = 0x22FFFFFF
                hiP.shader = RadialGradient(l + 0.28f * w, t + 0.12f * h, max(w, h) * 0.75f,
                    intArrayOf(0x70FFFFFF, 0x00FFFFFF), null, clamp)
                shadeP.shader = LinearGradient(0f, t + 0.5f * h, 0f, bt, 0x00000000, 0x30000000, clamp)
                glowP.shader = LinearGradient(0f, bt - 0.18f * h, 0f, bt, 0x00FFFFFF, 0x44FFFFFF, clamp)
                rimP.shader = LinearGradient(l, t, r2, bt,
                    intArrayOf(0xDDFFFFFF.toInt(), 0x22FFFFFF, 0x22FFFFFF, 0xAAFFFFFF.toInt()),
                    floatArrayOf(0f, .35f, .65f, 1f), clamp)
            }
            GlassStyle.CONCAVE -> {
                fillP.color = 0x22000000
                hiP.shader = LinearGradient(0f, t, 0f, t + 0.35f * h, 0x70000000, 0x00000000, clamp)
                shadeP.shader = LinearGradient(l, t, l + 0.5f * w, t, 0x30000000, 0x00000000, clamp)
                glowP.shader = LinearGradient(0f, bt - 0.3f * h, 0f, bt, 0x00FFFFFF, 0x66FFFFFF, clamp)
                rimP.shader = LinearGradient(0f, t, 0f, bt,
                    intArrayOf(0x66000000, 0x11FFFFFF, 0xCCFFFFFF.toInt()),
                    floatArrayOf(0f, .5f, 1f), clamp)
            }
            GlassStyle.ICON -> {
                fillP.color = 0x00000000
                hiP.shader = LinearGradient(0f, t, 0f, t + 0.5f * h, 0x38FFFFFF, 0x00FFFFFF, clamp)
                shadeP.shader = LinearGradient(0f, t + 0.6f * h, 0f, bt, 0x00000000, 0x22000000, clamp)
                glowP.shader = LinearGradient(0f, bt - 0.15f * h, 0f, bt, 0x00FFFFFF, 0x30FFFFFF, clamp)
                rimP.shader = LinearGradient(l, t, r2, bt,
                    intArrayOf(0xBBFFFFFF.toInt(), 0x10FFFFFF, 0x10FFFFFF, 0x88FFFFFF.toInt()),
                    floatArrayOf(0f, .4f, .6f, 1f), clamp)
            }
        }
        rimP.strokeWidth = 1.2f * d
    }

    override fun draw(c: Canvas) {
        if (rect.isEmpty) return
        c.save()
        c.clipPath(path)
        if (fillP.color != 0) c.drawPath(path, fillP)
        c.drawPath(path, hiP)
        c.drawPath(path, shadeP)
        c.drawPath(path, glowP)
        c.restore()
        c.drawPath(path, rimP)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** Rounded container: blurred wallpaper backdrop (aligned to the screen) + glass foreground. */
class GlassPanel(
    ctx: Context,
    private val radiusDp: Float,
    kind: GlassStyle = GlassStyle.CONVEX,
    private val blurred: Boolean = true
) : FrameLayout(ctx) {

    private val loc = IntArray(2)
    private val seen = IntArray(2)
    private val dst = RectF()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.6f) })
    }
    private val pre = ViewTreeObserver.OnPreDrawListener {
        getLocationOnScreen(seen)
        if (seen[0] != loc[0] || seen[1] != loc[1]) invalidate()
        true
    }

    init {
        setWillNotDraw(false)
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) {
                val r = min(radiusDp * v.resources.displayMetrics.density, min(v.width, v.height) / 2f)
                o.setRoundRect(0, 0, v.width, v.height, r)
            }
        }
        foreground = GlassDrawable(radiusDp, kind)
        if (kind != GlassStyle.CONCAVE) elevation = 4f * resources.displayMetrics.density
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (blurred) viewTreeObserver.addOnPreDrawListener(pre)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(pre)
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        if (!blurred) return
        getLocationOnScreen(loc)
        dst.set(-loc[0].toFloat(), -loc[1].toFloat(),
            -loc[0].toFloat() + Wallpaper.w, -loc[1].toFloat() + Wallpaper.h)
        c.drawBitmap(Wallpaper.blur, null, dst, paint)
    }
}
