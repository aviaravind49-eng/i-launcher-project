package com.example.ilauncher

import android.app.Activity
import android.app.ActivityOptions
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.Space
import android.widget.TextView
import android.widget.Toast
import androidx.dynamicanimation.animation.DynamicAnimation
import kotlin.math.max
import kotlin.math.min

class MainActivity : Activity() {

    private lateinit var root: FrameLayout
    private lateinit var bg: ImageView
    private lateinit var home: FrameLayout
    private lateinit var pager: Pager
    private lateinit var dock: GlassPanel
    private lateinit var pill: GlassPanel
    private lateinit var island: IslandView
    private lateinit var spotlight: Spotlight
    private var libScroll: ScrollView? = null

    private var apps: List<AppEntry> = emptyList()
    private var topInset = 0
    private var bottomInset = 0
    private var cutoutCx = -1f
    private var cutoutCy = -1f
    private var screenW = 0

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private fun dp(v: Float) = v * resources.displayMetrics.density
    private fun dpi(v: Float) = (v * resources.displayMetrics.density).toInt()

    // ---------------------------------------------------------------- lifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.isNavigationBarContrastEnforced = false

        Fonts.init(this)
        val b = windowManager.currentWindowMetrics.bounds
        screenW = b.width()
        Wallpaper.load(this, b.width(), b.height())

        root = FrameLayout(this)
        bg = ImageView(this)
        bg.scaleType = ImageView.ScaleType.FIT_XY
        bg.setImageBitmap(Wallpaper.full)
        root.addView(bg, MATCH, MATCH)

        home = FrameLayout(this)
        pager = Pager(this)
        pager.onPull = { spotlight.show() }
        pager.onLong = { pickWallpaper() }
        pager.pullEnabled = { pager.current() < pager.pages.size - 1 }
        home.addView(pager, MATCH, MATCH)

        dock = GlassPanel(this, 34f)
        home.addView(dock, FrameLayout.LayoutParams(MATCH, dpi(92f)).apply {
            gravity = Gravity.BOTTOM
            leftMargin = dpi(12f); rightMargin = dpi(12f)
        })

        pill = makePill()
        home.addView(pill, FrameLayout.LayoutParams(WRAP, dpi(30f)).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        })
        root.addView(home, MATCH, MATCH)

        island = IslandView(this)
        root.addView(island, FrameLayout.LayoutParams(MATCH, dpi(190f)).apply { gravity = Gravity.TOP })

        spotlight = Spotlight(this, { apps }, { a, v -> launch(a, v) })
        root.addView(spotlight, MATCH, MATCH)

        pager.onPos = { p ->
            val t = (p - (pager.pages.size - 2)).coerceIn(0f, 1f)
            dock.alpha = 1f - t
            pill.alpha = 1f - t
            dock.translationY = t * dp(40f)
        }

        root.setOnApplyWindowInsetsListener { _, ins ->
            val sb = ins.getInsets(WindowInsets.Type.systemBars())
            topInset = sb.top
            bottomInset = sb.bottom
            val r = ins.displayCutout?.boundingRectTop
            if (r != null && !r.isEmpty) { cutoutCx = r.centerX().toFloat(); cutoutCy = r.centerY().toFloat() }
            applyInsets()
            ins
        }
        setContentView(root)
        root.requestApplyInsets()

        listen(Intent.ACTION_POWER_CONNECTED, Intent.ACTION_POWER_DISCONNECTED) { island.pulse() }
        val pk = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addDataScheme("package")
        }
        listenFilter(pk) { reload() }
        reload()
    }

    private fun listen(a1: String, a2: String, action: () -> Unit) {
        listenFilter(IntentFilter().apply { addAction(a1); addAction(a2) }, action)
    }

    private fun listenFilter(f: IntentFilter, action: () -> Unit) {
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { action() }
        }
        (this as Context).reg(r, f)
    }

    override fun onResume() {
        super.onResume()
        // Coming back from an app: the home screen zooms in from slightly larger, like iOS.
        if (home.alpha < 1f) {
            home.scaleX = 1.15f; home.scaleY = 1.15f
            home.springScale(1f, 0.85f, 280f)
            home.animate().alpha(1f).setDuration(240).start()
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (spotlight.isShown) spotlight.hide() else pager.goTo(0)
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (spotlight.isShown) spotlight.hide() else pager.goTo(0)
    }

    private fun reload() {
        Thread {
            val list = Repo.load(this)
            runOnUiThread { apps = list; buildAll() }
        }.start()
    }

    // ---------------------------------------------------------------- layout

    private fun applyInsets() {
        val dockH = dpi(92f)
        val dockBot = bottomInset + dpi(8f)
        (dock.layoutParams as FrameLayout.LayoutParams).apply { height = dockH; bottomMargin = dockBot }
        dock.requestLayout()
        (pill.layoutParams as FrameLayout.LayoutParams).bottomMargin = dockBot + dockH + dpi(10f)
        pill.requestLayout()
        for (p in pager.pages) if (p is PageGrid) {
            p.padTop = topInset + dpi(16f)
            p.padBottom = bottomInset + dpi(148f)
            p.requestLayout()
        }
        libScroll?.setPadding(0, topInset + dpi(16f), 0, bottomInset + dpi(24f))
        if (cutoutCx >= 0f) island.place(cutoutCx, cutoutCy) else island.place(screenW / 2f, dp(12f) + dp(18f))
        spotlight.setTopInset(topInset)
    }

    private fun makePill(): GlassPanel {
        val p = GlassPanel(this, 15f)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dpi(14f), 0, dpi(16f), 0)
        val ic = ImageView(this)
        ic.setImageResource(android.R.drawable.ic_menu_search)
        ic.setColorFilter(0xCCFFFFFF.toInt())
        row.addView(ic, LinearLayout.LayoutParams(dpi(14f), dpi(14f)))
        val t = tv(this, "Search", 12.5f, 0xE6FFFFFF.toInt())
        row.addView(t, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dpi(6f) })
        p.addView(row, FrameLayout.LayoutParams(WRAP, MATCH))
        p.setOnClickListener { spotlight.show() }
        p.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> v.springScale(0.93f, 0.7f, 800f)
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> v.springScale(1f, 0.45f, 350f)
            }
            false
        }
        return p
    }

    private fun icon(a: AppEntry, label: Boolean = true, max: Float = 62f): AppIconView {
        val v = AppIconView(this, a, label, max)
        v.setOnClickListener { launch(a, v) }
        v.setOnLongClickListener { showMenu(a, v); true }
        return v
    }

    private inner class Flow {
        private var grid = PageGrid(this@MainActivity)
        private var occ = Array(6) { BooleanArray(4) }

        init { pager.addPage(grid) }

        fun place(v: View, sx: Int, sy: Int) {
            while (true) {
                for (r in 0..(6 - sy)) for (c in 0..(4 - sx)) {
                    if (fits(c, r, sx, sy)) {
                        for (rr in r until r + sy) for (cc in c until c + sx) occ[rr][cc] = true
                        grid.addView(v, PageGrid.LP(c, r, sx, sy))
                        return
                    }
                }
                grid = PageGrid(this@MainActivity)
                occ = Array(6) { BooleanArray(4) }
                pager.addPage(grid)
            }
        }

        private fun fits(c: Int, r: Int, sx: Int, sy: Int): Boolean {
            for (rr in r until r + sy) for (cc in c until c + sx) if (occ[rr][cc]) return false
            return true
        }
    }

    private fun pickDock(): List<AppEntry> {
        val pm = packageManager
        val intents = listOf(
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:")),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        )
        val out = ArrayList<AppEntry>()
        for (i in intents) {
            @Suppress("DEPRECATION")
            val pkg = pm.resolveActivity(i, 0)?.activityInfo?.packageName ?: continue
            if (out.any { it.pkg == pkg }) continue
            val a = apps.firstOrNull { it.pkg == pkg } ?: continue
            out.add(a)
            if (out.size == 4) break
        }
        return out
    }

    private fun buildAll() {
        pager.clearPages()
        val dockApps = pickDock()
        val used = dockApps.map { it.pkg + "/" + it.cls }.toSet()
        val rest = apps.filter { (it.pkg + "/" + it.cls) !in used }
            .sortedWith(compareBy<AppEntry>({ IconPack.orderOf(it.key) }, { it.label.lowercase() }))

        val flow = Flow()
        flow.place(Widgets.clock(this), 2, 2)
        flow.place(Widgets.calendar(this), 2, 2)
        flow.place(Widgets.battery(this), 4, 2)
        for (a in rest) flow.place(icon(a), 1, 1)
        pager.addPage(libraryView(apps))

        dock.removeAllViews()
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dpi(10f), 0, dpi(10f), 0)
        for (a in dockApps) {
            val v = icon(a, false, 60f)
            v.gravity = Gravity.CENTER
            row.addView(v, LinearLayout.LayoutParams(0, MATCH, 1f))
        }
        dock.addView(row, MATCH, MATCH)
        applyInsets()
        pager.goTo(0)
    }

    // ---------------------------------------------------------------- App Library

    private fun groupOf(a: AppEntry): String = when (a.category) {
        ApplicationInfo.CATEGORY_SOCIAL, ApplicationInfo.CATEGORY_NEWS -> "Social"
        ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_AUDIO,
        ApplicationInfo.CATEGORY_GAME, ApplicationInfo.CATEGORY_IMAGE -> "Entertainment"
        ApplicationInfo.CATEGORY_PRODUCTIVITY, ApplicationInfo.CATEGORY_MAPS -> "Productivity"
        else -> "Utilities"
    }

    private fun libraryView(all: List<AppEntry>): View {
        val sv = ScrollView(this)
        sv.isVerticalScrollBarEnabled = false
        sv.overScrollMode = View.OVER_SCROLL_NEVER
        sv.clipToPadding = false
        libScroll = sv
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dpi(20f), 0, dpi(20f), 0)
        sv.addView(col, ViewGroup.LayoutParams(MATCH, WRAP))

        col.addView(tv(this, "App Library", 30f))
        val bar = GlassPanel(this, 14f, GlassStyle.CONCAVE)
        val hint = tv(this, "App Library", 16f, 0x99FFFFFF.toInt())
        hint.gravity = Gravity.CENTER_VERTICAL
        hint.setPadding(dpi(16f), 0, 0, 0)
        bar.addView(hint, FrameLayout.LayoutParams(MATCH, MATCH))
        bar.setOnClickListener { spotlight.show() }
        col.addView(bar, LinearLayout.LayoutParams(MATCH, dpi(46f)).apply { topMargin = dpi(14f); bottomMargin = dpi(18f) })

        val groups = all.groupBy { groupOf(it) }
        val names = listOf("Social", "Entertainment", "Productivity", "Utilities").filter { groups[it]?.isNotEmpty() == true }
        val gap = dpi(14f)
        val tile = (screenW - dpi(40f) - gap) / 2
        for (i in names.indices step 2) {
            val rowL = LinearLayout(this)
            rowL.orientation = LinearLayout.HORIZONTAL
            for (j in i until min(i + 2, names.size)) {
                rowL.addView(libTile(names[j], groups[names[j]]!!, tile),
                    LinearLayout.LayoutParams(tile, WRAP).apply { if (j % 2 == 1) marginStart = gap })
            }
            col.addView(rowL, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dpi(16f) })
        }
        return sv
    }

    private fun libTile(name: String, list: List<AppEntry>, size: Int): View {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        val panel = GlassPanel(this, 26f)
        val grid = LinearLayout(this)
        grid.orientation = LinearLayout.VERTICAL
        grid.setPadding(dpi(8f), dpi(8f), dpi(8f), dpi(8f))
        val items = list.sortedBy { IconPack.orderOf(it.key) }.take(4)
        for (r in 0..1) {
            val rowL = LinearLayout(this)
            for (c in 0..1) {
                val idx = r * 2 + c
                if (idx < items.size) {
                    val v = icon(items[idx], false, 34f)
                    v.gravity = Gravity.CENTER
                    rowL.addView(v, LinearLayout.LayoutParams(0, MATCH, 1f))
                } else rowL.addView(Space(this), LinearLayout.LayoutParams(0, MATCH, 1f))
            }
            grid.addView(rowL, LinearLayout.LayoutParams(MATCH, 0, 1f))
        }
        panel.addView(grid, MATCH, MATCH)
        box.addView(panel, LinearLayout.LayoutParams(size, size))
        val t = tv(this, name, 13f)
        t.gravity = Gravity.CENTER
        box.addView(t, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dpi(6f) })
        return box
    }

    // ---------------------------------------------------------------- launching + menu

    private fun launch(app: AppEntry, v: View) {
        try {
            val opts = ActivityOptions.makeScaleUpAnimation(v, 0, 0, v.width, v.height)
            startActivity(app.intent(), opts.toBundle())
            home.animate().scaleX(1.18f).scaleY(1.18f).alpha(0f)
                .setDuration(260).setInterpolator(DecelerateInterpolator()).start()
        } catch (e: Exception) {
            Toast.makeText(this, "Can't open ${app.label}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showMenu(app: AppEntry, anchor: View) {
        anchor.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        val menuW = dpi(220f)
        val panel = GlassPanel(this, 18f)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dpi(4f), dpi(4f), dpi(4f), dpi(4f))
        panel.addView(col, MATCH, WRAP)
        val pw = PopupWindow(panel, menuW, WRAP, true)
        pw.setBackgroundDrawable(ColorDrawable(0))

        fun item(text: String, color: Int, action: () -> Unit) {
            val t = tv(this, text, 16f, color)
            t.setPadding(dpi(16f), dpi(13f), dpi(16f), dpi(13f))
            t.setOnClickListener { pw.dismiss(); action() }
            col.addView(t, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        item("Open", Color.WHITE) { launch(app, anchor) }
        item("App Info", Color.WHITE) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}")))
        }
        item("Remove App", 0xFFFF453A.toInt()) {
            startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.pkg}")))
        }

        val loc = IntArray(2)
        anchor.getLocationOnScreen(loc)
        val estH = dpi(160f)
        val x = (loc[0] + anchor.width / 2 - menuW / 2).coerceIn(dpi(12f), screenW - menuW - dpi(12f))
        val below = loc[1] + anchor.height + dpi(8f) + estH < root.height - bottomInset
        val y = if (below) loc[1] + anchor.height + dpi(8f) else loc[1] - estH - dpi(8f)
        panel.pivotX = (loc[0] + anchor.width / 2 - x).toFloat()
        panel.pivotY = if (below) 0f else estH.toFloat()
        panel.scaleX = 0.4f; panel.scaleY = 0.4f; panel.alpha = 0f
        pw.showAtLocation(root, Gravity.NO_GRAVITY, x, max(y, topInset))
        panel.springScale(1f, 0.62f, 520f)
        panel.animate().alpha(1f).setDuration(120).start()
    }

    // ---------------------------------------------------------------- wallpaper picker

    private fun pickWallpaper() {
        try {
            startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), 77)
        } catch (_: Exception) {}
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 77 && resultCode == RESULT_OK && data?.data != null) {
            try {
                Wallpaper.save(this, data.data!!)
                val b = windowManager.currentWindowMetrics.bounds
                Wallpaper.load(this, b.width(), b.height())
                bg.setImageBitmap(Wallpaper.full)
                buildAll()
            } catch (_: Exception) {
                Toast.makeText(this, "Couldn't load that image", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
