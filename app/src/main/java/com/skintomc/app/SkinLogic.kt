package com.skintomc.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

enum class Mode { PORTRE, BOYDAN, SKIN }

class Pix(val w: Int, val h: Int, val d: IntArray)

fun looksLikeSkin(b: Bitmap): Boolean {
    val ok = listOf(64, 128, 256, 512)
    return (b.width == b.height && b.width in ok) || (b.width == 2 * b.height && b.width in ok)
}

fun loadBitmap(context: Context, uri: Uri): Bitmap? = try {
    if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(
            ImageDecoder.createSource(context.contentResolver, uri)
        ) { decoder, _, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
    }
} catch (e: Exception) {
    null
}

fun toPix(b: Bitmap): Pix {
    val k = minOf(1f, 512f / maxOf(b.width, b.height))
    val sb = if (k < 1f) {
        Bitmap.createScaledBitmap(
            b,
            (b.width * k).toInt().coerceAtLeast(1),
            (b.height * k).toInt().coerceAtLeast(1),
            true
        )
    } else b
    val d = IntArray(sb.width * sb.height)
    sb.getPixels(d, 0, sb.width, 0, 0, sb.width, sb.height)
    return Pix(sb.width, sb.height, d)
}

// Kaynak resmin bir bölgesini tw x th piksele indirger (alfa ağırlıklı ortalama)
fun sample(p: Pix, fx: Float, fy: Float, fw: Float, fh: Float, tw: Int, th: Int): IntArray {
    val out = IntArray(tw * th)
    for (ty in 0 until th) for (tx in 0 until tw) {
        val x0 = ((fx + fw * tx / tw) * p.w).toInt().coerceIn(0, p.w - 1)
        val x1 = ((fx + fw * (tx + 1) / tw) * p.w).toInt().coerceIn(x0 + 1, p.w)
        val y0 = ((fy + fh * ty / th) * p.h).toInt().coerceIn(0, p.h - 1)
        val y1 = ((fy + fh * (ty + 1) / th) * p.h).toInt().coerceIn(y0 + 1, p.h)
        var r = 0L
        var g = 0L
        var b = 0L
        var n = 0L
        for (y in y0 until y1) for (x in x0 until x1) {
            val c = p.d[y * p.w + x]
            val a = Color.alpha(c).toLong()
            r += Color.red(c) * a
            g += Color.green(c) * a
            b += Color.blue(c) * a
            n += a
        }
        out[ty * tw + tx] = if (n == 0L) Color.WHITE
        else Color.rgb((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
    }
    return out
}

fun avg(c: IntArray): Int {
    var r = 0
    var g = 0
    var b = 0
    for (v in c) {
        r += Color.red(v)
        g += Color.green(v)
        b += Color.blue(v)
    }
    val n = c.size.coerceAtLeast(1)
    return Color.rgb(r / n, g / n, b / n)
}

fun darken(c: Int, f: Float): Int =
    Color.rgb((Color.red(c) * f).toInt(), (Color.green(c) * f).toInt(), (Color.blue(c) * f).toInt())

fun sub(c: IntArray, rowW: Int, x0: Int, y0: Int, w: Int, h: Int): IntArray {
    val out = IntArray(w * h)
    for (j in 0 until h) for (i in 0 until w) out[j * w + i] = c[(y0 + j) * rowW + x0 + i]
    return out
}

fun fill(skin: Bitmap, x: Int, y: Int, w: Int, h: Int, c: Int) {
    for (j in 0 until h) for (i in 0 until w) skin.setPixel(x + i, y + j, c)
}

fun put(skin: Bitmap, x: Int, y: Int, w: Int, h: Int, c: IntArray) {
    for (j in 0 until h) for (i in 0 until w) skin.setPixel(x + i, y + j, c[j * w + i])
}

// Minecraft kutu yerleşimi: üst, alt, sağ, ön, sol, arka
fun box(skin: Bitmap, ox: Int, oy: Int, w: Int, d: Int, h: Int, front: IntArray, other: Int) {
    fill(skin, ox + d, oy, w, d, other)
    fill(skin, ox + d + w, oy, w, d, other)
    fill(skin, ox, oy + d, d, h, other)
    put(skin, ox + d, oy + d, w, h, front)
    fill(skin, ox + d + w, oy + d, d, h, other)
    fill(skin, ox + 2 * d + w, oy + d, w, h, other)
}

fun mirrorFace(skin: Bitmap, sx: Int, sy: Int, dx: Int, dy: Int, w: Int, h: Int) {
    for (j in 0 until h) for (i in 0 until w) {
        skin.setPixel(dx + (w - 1 - i), dy + j, skin.getPixel(sx + i, sy + j))
    }
}

// Sağ uzvu aynalayıp sol uzva kopyalar (eski 64x32 -> 64x64 dönüşümü)
fun mirrorBox(skin: Bitmap, ox: Int, oy: Int, nx: Int, ny: Int, w: Int, d: Int, h: Int) {
    mirrorFace(skin, ox + d, oy, nx + d, ny, w, d)
    mirrorFace(skin, ox + d + w, oy, nx + d + w, ny, w, d)
    mirrorFace(skin, ox + d + w, oy + d, nx, ny + d, d, h)
    mirrorFace(skin, ox, oy + d, nx + d + w, ny + d, d, h)
    mirrorFace(skin, ox + d, oy + d, nx + d, ny + d, w, h)
    mirrorFace(skin, ox + 2 * d + w, oy + d, nx + 2 * d + w, ny + d, w, h)
}

fun build(
    head: IntArray, body: IntArray, rArm: IntArray,
    lArm: IntArray, rLeg: IntArray, lLeg: IntArray
): Bitmap {
    val skin = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
    box(skin, 0, 0, 8, 8, 8, head, avg(head.copyOfRange(0, 8)))
    box(skin, 16, 16, 8, 4, 12, body, avg(body))
    box(skin, 40, 16, 4, 4, 12, rArm, avg(rArm))
    box(skin, 32, 48, 4, 4, 12, lArm, avg(lArm))
    box(skin, 0, 16, 4, 4, 12, rLeg, avg(rLeg))
    box(skin, 16, 48, 4, 4, 12, lLeg, avg(lLeg))
    return skin
}

fun makeSkin(src: Bitmap, p: Pix, mode: Mode, px: Float, py: Float, zoom: Float): Bitmap? =
    when (mode) {
        Mode.SKIN -> portSkin(src)
        Mode.PORTRE -> portrait(p, px, py, zoom)
        Mode.BOYDAN -> fullBody(p, px, py, zoom)
    }

// Başka bir skin dosyasını olduğu gibi taşır
fun portSkin(src: Bitmap): Bitmap? {
    val w = src.width
    val h = src.height
    val legacy = w == 2 * h
    if (!(w == h || legacy)) return null
    val skin = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
    val rows = if (legacy) 32 else 64
    for (y in 0 until rows) for (x in 0 until 64) {
        val sx = (x * w / 64 + w / 128).coerceIn(0, w - 1)
        val sy = (y * h / rows + h / (2 * rows)).coerceIn(0, h - 1)
        skin.setPixel(x, y, src.getPixel(sx, sy))
    }
    if (legacy) {
        mirrorBox(skin, 40, 16, 32, 48, 4, 4, 12)
        mirrorBox(skin, 0, 16, 16, 48, 4, 4, 12)
    }
    return skin
}

// Kişi fotoğrafı: kafa kutusu + altındaki gövde
fun portrait(p: Pix, px: Float, py: Float, zoom: Float): Bitmap {
    val hs = minOf(0.62f * p.w, 0.45f * p.h) / zoom
    val hx = (p.w - hs) * (px + 1f) / 2f
    val hy = (p.h - hs) * (py + 1f) / 2f
    val head = sample(p, hx / p.w, hy / p.h, hs / p.w, hs / p.h, 8, 8)
    val ty = minOf(hy + hs, 0.8f * p.h)
    val torso = sample(p, 0f, ty / p.h, 1f, (p.h - ty) / p.h, 16, 12)
    val body = sub(torso, 16, 4, 0, 8, 12)
    val rArm = sub(torso, 16, 0, 0, 4, 12)
    val lArm = sub(torso, 16, 12, 0, 4, 12)
    val pants = darken(avg(body.copyOfRange(80, 96)), 0.7f)
    val leg = IntArray(4 * 12) { pants }
    return build(head, body, rArm, lArm, leg, leg)
}

// Boydan karakter: resim 16x32'lik figüre bölünür
fun fullBody(p: Pix, px: Float, py: Float, zoom: Float): Bitmap {
    val rh = minOf(p.h.toFloat(), 2f * p.w) / zoom
    val rw = rh / 2f
    val x0 = (p.w - rw) * (px + 1f) / 2f
    val y0 = (p.h - rh) * (py + 1f) / 2f
    val g = sample(p, x0 / p.w, y0 / p.h, rw / p.w, rh / p.h, 16, 32)
    return build(
        sub(g, 16, 4, 0, 8, 8),
        sub(g, 16, 4, 8, 8, 12),
        sub(g, 16, 0, 8, 4, 12),
        sub(g, 16, 12, 8, 4, 12),
        sub(g, 16, 4, 20, 4, 12),
        sub(g, 16, 8, 20, 4, 12)
    )
}

fun frontPreview(skin: Bitmap): Bitmap {
    val out = Bitmap.createBitmap(16, 32, Bitmap.Config.ARGB_8888)
    fun copy(sx: Int, sy: Int, w: Int, h: Int, dx: Int, dy: Int) {
        for (y in 0 until h) for (x in 0 until w) {
            out.setPixel(dx + x, dy + y, skin.getPixel(sx + x, sy + y))
        }
    }
    copy(8, 8, 8, 8, 4, 0)
    copy(20, 20, 8, 12, 4, 8)
    copy(44, 20, 4, 12, 0, 8)
    copy(36, 52, 4, 12, 12, 8)
    copy(4, 20, 4, 12, 4, 20)
    copy(20, 52, 4, 12, 8, 20)
    return out
}

fun backPreview(skin: Bitmap): Bitmap {
    val out = Bitmap.createBitmap(16, 32, Bitmap.Config.ARGB_8888)
    fun copy(sx: Int, sy: Int, w: Int, h: Int, dx: Int, dy: Int) {
        for (y in 0 until h) for (x in 0 until w) {
            out.setPixel(dx + x, dy + y, skin.getPixel(sx + x, sy + y))
        }
    }
    copy(24, 8, 8, 8, 4, 0)
    copy(32, 20, 8, 12, 4, 8)
    copy(44, 52, 4, 12, 0, 8)
    copy(52, 20, 4, 12, 12, 8)
    copy(28, 52, 4, 12, 4, 20)
    copy(12, 20, 4, 12, 8, 20)
    return out
}

fun saveSkin(context: Context, skin: Bitmap): Boolean {
    if (Build.VERSION.SDK_INT < 29) return false
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "skin_${System.currentTimeMillis()}.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SkinMaker")
    }
    val uri = context.contentResolver.insert(
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
    ) ?: return false
    return try {
        context.contentResolver.openOutputStream(uri)?.use {
            skin.compress(Bitmap.CompressFormat.PNG, 100, it)
        } ?: false
    } catch (e: Exception) {
        false
    }
}
