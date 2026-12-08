package com.example.ilauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import java.io.File
import kotlin.math.max

/** Holds the screen-sized wallpaper and a pre-blurred copy used by every glass panel as its backdrop. */
object Wallpaper {
    lateinit var full: Bitmap
    lateinit var blur: Bitmap
    var w = 0
    var h = 0

    fun load(ctx: Context, w: Int, h: Int) {
        this.w = w
        this.h = h
        val f = File(ctx.filesDir, "wallpaper.jpg")
        val custom = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
        val src = custom ?: BitmapFactory.decodeResource(ctx.resources, R.drawable.wallpaper)
        full = centerCrop(src, w, h)
        blur = makeBlur(full)
    }

    fun save(ctx: Context, uri: Uri) {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        var s = 1
        while (o.outWidth / s > 2400) s *= 2
        val o2 = BitmapFactory.Options().apply { inSampleSize = s }
        val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o2) } ?: return
        File(ctx.filesDir, "wallpaper.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    }

    private fun centerCrop(src: Bitmap, w: Int, h: Int): Bitmap {
        val s = max(w.toFloat() / src.width, h.toFloat() / src.height)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val m = Matrix()
        m.postScale(s, s)
        m.postTranslate((w - src.width * s) / 2f, (h - src.height * s) / 2f)
        Canvas(out).drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    private fun makeBlur(b: Bitmap): Bitmap {
        val sw = max(1, b.width / 10)
        val sh = max(1, b.height / 10)
        val small = Bitmap.createScaledBitmap(b, sw, sh, true)
        val px = IntArray(sw * sh)
        small.getPixels(px, 0, sw, 0, 0, sw, sh)
        repeat(3) { boxBlur(px, sw, sh, 4) }
        return Bitmap.createBitmap(px, sw, sh, Bitmap.Config.ARGB_8888)
    }

    private fun boxBlur(px: IntArray, w: Int, h: Int, r: Int) {
        val tmp = IntArray(px.size)
        for (y in 0 until h) for (x in 0 until w) {
            var rr = 0; var g = 0; var b = 0; var n = 0
            for (k in -r..r) {
                val p = px[y * w + (x + k).coerceIn(0, w - 1)]
                rr += (p shr 16) and 255; g += (p shr 8) and 255; b += p and 255; n++
            }
            tmp[y * w + x] = (0xFF shl 24) or ((rr / n) shl 16) or ((g / n) shl 8) or (b / n)
        }
        for (y in 0 until h) for (x in 0 until w) {
            var rr = 0; var g = 0; var b = 0; var n = 0
            for (k in -r..r) {
                val p = tmp[(y + k).coerceIn(0, h - 1) * w + x]
                rr += (p shr 16) and 255; g += (p shr 8) and 255; b += p and 255; n++
            }
            px[y * w + x] = (0xFF shl 24) or ((rr / n) shl 16) or ((g / n) shl 8) or (b / n)
        }
    }
}
