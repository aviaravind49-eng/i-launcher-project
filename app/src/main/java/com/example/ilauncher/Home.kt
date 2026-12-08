package com.example.ilauncher

import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 4 x 6 icon grid; children carry (col,row,spanX,spanY). */
class PageGrid(ctx: Context, private val cols: Int = 4, private val rows: Int = 6) : ViewGroup(ctx) {
    class LP(val col: Int, val row: Int, val sx: Int = 1, val sy: Int = 1) :
        ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    var padTop = 0
    var padBottom = 0
    var padH = 0

    override fun onMeasure(ws: Int, hs: Int) {
        val w = MeasureSpec.getSize(ws)
        val h = MeasureSpec.getSize(hs)
        setMeasuredDimension(w, h)
        val ph = if (padH == 0) dpi(14f) else padH
        val cw = (w - 2 * ph) / cols.toFloat()
        val ch = (h - padTop - padBottom) / rows.toFloat()
        for (i in 0 until childCount) {
            val v = getChildAt(i)
            val lp = v.layoutParams as LP
            v.measure(
                MeasureSpec.makeMeasureSpec((cw * lp.sx).toInt(), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec((ch * lp.sy).toInt(), MeasureSpec.EXACTLY)
            )
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val ph = if (padH == 0) dpi(14f) else padH
        val cw = (width - 2 * ph) / cols.toFloat()
        val ch = (height - padTop - padBottom) / rows.toFloat()
        for (i in 0 until childCount) {
            val v = getChildAt(i)
            val lp = v.layoutParams as LP
            val x = (ph + lp.col * cw).toInt()
            val y = (padTop + lp.row * ch).toInt()
            v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight)
        }
    }
}

/** App icon: iOS squircle + glass gloss + label, with a springy press. */
class AppIconView(
    ctx: Context,
    val app: AppEntry,
    private val labelOn: Boolean = true,
    private val maxIconDp: Float = 62f
) : LinearLayout(ctx) {
    val icon = ImageView(ctx)

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(0, dpi(4f), 0, 0)
        icon.setImageDrawable(app.drawable(ctx))
        icon.scaleType = ImageView.ScaleType.FIT_XY
        icon.clipToOutline = true
        icon.outlineProvider = SquircleOutline
        icon.foreground = GlassDrawable(0f, GlassStyle.ICON, true)
        addView(icon, LayoutParams(10, 10))
        if (labelOn) {
            val t = tv(ctx, app.label, 10.5f)
            t.maxLines = 1
            t.ellipsize = TextUtils.TruncateAt.END
            t.gravity = Gravity.CENTER
            t.setShadowLayer(3f, 0f, 1f, 0x66000000)
            val lp = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.topMargin = dpi(6f)
            addView(t, lp)
        }
        setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.springScale(0.88f, 0.7f, 800f)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.springScale(1f, 0.4f, 350f)
            }
            false
        }
    }

    override fun onMeasure(ws: Int, hs: Int) {
        val w = MeasureSpec.getSize(ws)
        val px = min(w * 0.74f, dp(maxIconDp)).toInt().coerceAtLeast(1)
        icon.layoutParams.width = px
        icon.layoutParams.height = px
        super.onMeasure(ws, hs)
    }
}

/** Horizontal pager with rubber-banding, spring settle and a pull-down gesture (Spotlight). */
class Pager(ctx: Context) : FrameLayout(ctx) {
    val pages = ArrayList<View>()
    var pos = 0f
        private set
    var onPull: (() -> Unit)? = null
    var onLong: (() -> Unit)? = null
    var onPos: ((Float) -> Unit)? = null
    var pullEnabled: () -> Boolean = { true }

    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var mode = 0 // 0 undecided, 1 horizontal drag, 2 pull down
    private var vt: VelocityTracker? = null
    private val holder = FloatValueHolder(0f)
    private val settle = SpringAnimation(holder).apply {
        setSpring(SpringForce(0f).setDampingRatio(0.82f).setStiffness(320f))
        setMinimumVisibleChange(0.5f)
        addUpdateListener { _, v, _ -> setPosPx(v) }
    }
    private val longRun = Runnable {
        if (mode == 0) {
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onLong?.invoke()
        }
    }

    fun current(): Int = pos.roundToInt().coerceIn(0, max(0, pages.size - 1))

    fun clearPages() {
        settle.cancel()
        pages.clear()
        removeAllViews()
        pos = 0f
    }

    fun addPage(v: View) {
        pages.add(v)
        addView(v, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        applyTransforms()
    }

    fun goTo(i: Int, velocity: Float = 0f) {
        val target = i.coerceIn(0, max(0, pages.size - 1)) * width.toFloat()
        settle.cancel()
        settle.setStartValue(pos * width)
        settle.setStartVelocity(velocity)
        settle.animateToFinalPosition(target)
    }

    private fun setPosPx(px: Float) {
        pos = px / max(1, width)
        applyTransforms()
        onPos?.invoke(pos)
    }

    private fun applyTransforms() {
        val w = width.toFloat()
        for ((i, p) in pages.withIndex()) {
            val d = i - pos
            val a = min(abs(d), 1f)
            p.translationX = d * w
            p.scaleX = 1f - 0.08f * a
            p.scaleY = 1f - 0.08f * a
            p.visibility = if (abs(d) < 1.05f) View.VISIBLE else View.INVISIBLE
        }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        applyTransforms()
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x; downY = e.y; lastX = e.x; mode = 0
                settle.cancel()
                vt?.recycle()
                vt = VelocityTracker.obtain()
                vt?.addMovement(e)
            }
            MotionEvent.ACTION_MOVE -> {
                vt?.addMovement(e)
                val dx = e.x - downX
                val dy = e.y - downY
                if (abs(dx) > slop && abs(dx) > abs(dy)) { mode = 1; removeCallbacks(longRun); return true }
                if (dy > slop && dy > abs(dx) && pullEnabled()) { mode = 2; removeCallbacks(longRun); return true }
            }
        }
        return false
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        vt?.addMovement(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                postDelayed(longRun, 650)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (mode == 0 && (abs(e.x - downX) > slop || abs(e.y - downY) > slop)) {
                    removeCallbacks(longRun)
                    val dx = e.x - downX
                    val dy = e.y - downY
                    mode = if (abs(dx) > abs(dy)) 1 else if (dy > 0 && pullEnabled()) 2 else 3
                }
                if (mode == 1) {
                    val dx = e.x - lastX
                    lastX = e.x
                    val last = (pages.size - 1).toFloat()
                    val k = if (pos < 0f || pos > last) 0.35f else 1f
                    val np = pos - k * dx / max(1, width)
                    setPosPx(np * width)
                } else if (mode == 2) {
                    val dy = min(e.y - downY, dp(200f))
                    val ty = max(0f, dy) * 0.3f
                    pages.getOrNull(current())?.translationY = ty
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longRun)
                if (mode == 1) {
                    vt?.computeCurrentVelocity(1000)
                    val vx = vt?.xVelocity ?: 0f
                    val proj = pos - vx / max(1, width) * 0.18f
                    val target = proj.roundToInt()
                        .coerceIn(floor(pos).toInt(), ceil(pos).toInt())
                        .coerceIn(0, max(0, pages.size - 1))
                    goTo(target, -vx)
                } else if (mode == 2) {
                    val pulled = e.y - downY > dp(90f) && e.actionMasked == MotionEvent.ACTION_UP
                    for (p in pages) p.spring(DynamicAnimation.TRANSLATION_Y, 0f, 0.7f, 300f)
                    if (pulled) onPull?.invoke()
                }
                mode = 0
                vt?.recycle()
                vt = null
            }
        }
        return true
    }
}
