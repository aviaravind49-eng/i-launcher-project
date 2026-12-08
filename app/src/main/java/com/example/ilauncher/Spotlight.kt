package com.example.ilauncher

import android.content.Context
import android.graphics.Color
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.dynamicanimation.animation.DynamicAnimation

/** Pull-down search: dimmed backdrop, concave glass field, convex glass results card, spring entrance. */
class Spotlight(
    ctx: Context,
    private val apps: () -> List<AppEntry>,
    private val onPick: (AppEntry, View) -> Unit
) : FrameLayout(ctx) {

    private val dim = View(ctx)
    private val content = LinearLayout(ctx)
    private val field = EditText(ctx)
    private val list = LinearLayout(ctx)
    private val card = GlassPanel(ctx, 24f)
    private var first: AppEntry? = null
    private val contentLp = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    init {
        visibility = GONE
        dim.setBackgroundColor(0xAA000000.toInt())
        dim.setOnClickListener { hide() }
        addView(dim, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

        content.orientation = LinearLayout.VERTICAL
        val bar = GlassPanel(ctx, 16f, GlassStyle.CONCAVE)
        field.background = null
        field.hint = "Search"
        field.setHintTextColor(0x99FFFFFF.toInt())
        field.setTextColor(Color.WHITE)
        field.typeface = Fonts.bold
        field.textSize = 17f
        field.inputType = InputType.TYPE_CLASS_TEXT
        field.imeOptions = EditorInfo.IME_ACTION_GO
        field.setSingleLine()
        field.setPadding(dpi(16f), 0, dpi(16f), 0)
        field.setOnEditorActionListener { _, _, _ -> first?.let { onPick(it, this); hide() }; true }
        field.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) { refresh(s?.toString().orEmpty()) }
            override fun afterTextChanged(s: Editable?) {}
        })
        bar.addView(field, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        content.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpi(50f)))

        list.orientation = LinearLayout.VERTICAL
        card.addView(list, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        card.visibility = GONE
        val clp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        clp.topMargin = dpi(12f)
        content.addView(card, clp)

        contentLp.setMargins(dpi(16f), dpi(12f), dpi(16f), 0)
        addView(content, contentLp)
    }

    fun setTopInset(px: Int) {
        contentLp.topMargin = px + dpi(12f)
        content.layoutParams = contentLp
    }

    private fun refresh(q: String) {
        list.removeAllViews()
        val m = if (q.isBlank()) emptyList() else apps().filter { it.label.contains(q.trim(), true) }.take(7)
        m.forEach { list.addView(row(it)) }
        card.visibility = if (m.isEmpty()) GONE else VISIBLE
        first = m.firstOrNull()
    }

    private fun row(a: AppEntry): View {
        val r = LinearLayout(context)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(dpi(14f), dpi(10f), dpi(14f), dpi(10f))
        val img = ImageView(context)
        img.setImageDrawable(a.drawable(context))
        img.clipToOutline = true
        img.outlineProvider = SquircleOutline
        img.foreground = GlassDrawable(0f, GlassStyle.ICON, true)
        r.addView(img, LinearLayout.LayoutParams(dpi(40f), dpi(40f)))
        val t = tv(context, a.label, 17f)
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.marginStart = dpi(14f)
        r.addView(t, lp)
        r.setOnClickListener { onPick(a, r); hide() }
        r.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> v.alpha = 0.6f
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> v.alpha = 1f
            }
            false
        }
        return r
    }

    fun show() {
        if (visibility == VISIBLE) return
        field.setText("")
        visibility = VISIBLE
        dim.alpha = 0f
        dim.animate().alpha(1f).setDuration(220).start()
        content.alpha = 0f
        content.translationY = -dp(30f)
        content.animate().alpha(1f).setDuration(180).start()
        content.spring(DynamicAnimation.TRANSLATION_Y, 0f, 0.7f, 500f)
        field.requestFocus()
        post {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    fun hide() {
        if (visibility != VISIBLE) return
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(windowToken, 0)
        dim.animate().alpha(0f).setDuration(180).start()
        content.animate().alpha(0f).setDuration(160).withEndAction { visibility = GONE }.start()
    }
}
