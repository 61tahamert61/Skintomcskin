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

fun loadBitmap(context: Context, uri: Uri): Bitmap? {
    return try {
        if (Build.VERSION.SDK_INT >= 28) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        }
    } catch (e: Exception) {
        null
    }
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
    } else {
        b
    }
    val d = IntArray(sb.width * sb.height)
    sb.getPixels(d, 0, sb.width, 0, 0, sb.width, sb.height)
    return Pix(sb.width, sb.height, d)
}

// Kaynak resmin bir bolgesini tw x th piksele indirger (alfa agirlikli ortalama)
fun sample(p: Pix, fx: Float, fy: Float, fw: Float, fh: Float, tw: Int, th: Int): IntArray {
    val out = IntArray(tw * th)
    for (ty in 0 until th) {
        for (tx in 0 until tw) {
            val x0 = ((fx + fw * tx / tw) * p.w).toInt().coerceIn(0, p.w - 1)
            val x1 = ((fx + fw * (tx + 1) / tw) * p.w).toInt().coerceIn(x0 + 1, p.w)
            val y0 = ((fy + fh * ty / th) * p.h).toInt().coerceIn(0, p.h - 1)
            val y1 = ((fy + fh * (ty + 1) / th) * p.h).toInt().coerceIn(y0 + 1, p.h)
            var r = 0L
            var g = 0L
            var b = 0L
            var n = 0L
            for (y in y0 until y1) {
                for (x in x0 until x1) {
                    val c = p.d[y * p.w + x]
                    val a = Color.alpha(c).toLong()
                    r += Color.red(c) * a
                    g += Color.green(c) * a
                    b += Color.blue(c) * a
                    n += a
                }
            }
            out[ty * tw + tx] = if (n == 0L) {
                Color.WHITE
            } else {
                Color.rgb((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
            }
        }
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

fun darken(c: Int, f: Float): Int {
    return Color.rgb(
        (Color.red(c) * f).toInt(),
        (Color.green(c) * f).toInt(),
        (Color.blue(c) * f).toInt()
    )
}

fun sub(c: IntArray, rowW: Int, x0: Int, y0: Int, w: Int, h: Int): IntArray {
    val out = IntArray(w * h)
    for (j in 0 until h) {
        for (i in 0 until w) {
            out[j * w + i] = c[(y0 + j) * rowW + x0 + i]
        }
    }
    return out
}

fun fillRect(skin: Bitmap, x: Int, y: Int, w: Int, h: Int, c: Int) {
    for (j in 0 until h) {
        for (i in 0 until w) {
            skin.setPixel(x + i, y + j, c)
        }
    }
}

fun putRect(skin: Bitmap, x: Int, y: Int, w: Int, h: Int, c: IntArray) {
    for (j in 0 until h) {
        for (i in 0 until w) {
            skin.setPixel(x + i, y + j, c[j * w + i])
        }
    }
}

// Minecraft kutu yerlesimi (64'luk birimlerle verilir, s ile olceklenir)
fun box(
    skin: Bitmap, s: Int, ox: Int, oy: Int, w: Int, d: Int, h: Int,
    front: IntArray, other: Int
) {
    fillRect(skin, (ox + d) * s, oy * s, w * s, d * s, other)
    fillRect(skin, (ox + d + w) * s, oy * s, w * s, d * s, other)
    fillRect(skin, ox * s, (oy + d) * s, d * s, h * s, other)
    putRect(skin, (ox + d) * s, (oy + d) * s, w * s, h * s, front)
    fillRect(skin, (ox + d + w) * s, (oy + d) * s, d * s, h * s, other)
    fillRect(skin, (ox + 2 * d + w) * s, (oy + d) * s, w * s, h * s, other)
}

fun mirrorFace(skin: Bitmap, sx: Int, sy: Int, dx: Int, dy: Int, w: Int, h: Int) {
    for (j in 0 until h) {
        for (i in 0 until w) {
            skin.setPixel(dx + (w - 1 - i), dy + j, skin.getPixel(sx + i, sy + j))
        }
    }
}

// Sag uzvu aynalayip sol uzva kopyalar (eski 64x32 -> yeni duzen)
fun mirrorBox(
    skin: Bitmap, s: Int, ox: Int, oy: Int, nx: Int, ny: Int, w: Int, d: Int, h: Int
) {
    mirrorFace(skin, (ox + d) * s, oy * s, (nx + d) * s, ny * s, w * s, d * s)
    mirrorFace(skin, (ox + d + w) * s, oy * s, (nx + d + w) * s, ny * s, w * s, d * s)
    mirrorFace(skin, (ox + d + w) * s, (oy + d) * s, nx * s, (ny + d) * s, d * s, h * s)
    mirrorFace(skin, ox * s, (oy + d) * s, (nx + d + w) * s, (ny + d) * s, d * s, h * s)
    mirrorFace(skin, (ox + d) * s, (oy + d) * s, (nx + d) * s, (ny + d) * s, w * s, h * s)
    mirrorFace(
        skin, (ox + 2 * d + w) * s, (oy + d) * s,
        (nx + 2 * d + w) * s, (ny + d) * s, w * s, h * s
    )
}

fun buildSkin(
    s: Int, head: IntArray, body: IntArray, rArm: IntArray,
    lArm: IntArray, rLeg: IntArray, lLeg: IntArray
): Bitmap {
    val skin = Bitmap.createBitmap(64 * s, 64 * s, Bitmap.Config.ARGB_8888)
    box(skin, s, 0, 0, 8, 8, 8, head, avg(head.copyOfRange(0, 8 * s * s)))
    box(skin, s, 16, 16, 8, 4, 12, body, avg(body))
    box(skin, s, 40, 16, 4, 4, 12, rArm, avg(rArm))
    box(skin, s, 32, 48, 4, 4, 12, lArm, avg(lArm))
    box(skin, s, 0, 16, 4, 4, 12, rLeg, avg(rLeg))
    box(skin, s, 16, 48, 4, 4, 12, lLeg, avg(lLeg))
    return skin
}

// s: 1 = 64, 2 = 128, 4 = 256, 8 = 512
fun makeSkin(
    src: Bitmap, p: Pix, mode: Mode, px: Float, py: Float, zoom: Float, s: Int = 2
): Bitmap? {
    return when (mode) {
        Mode.SKIN -> portSkin(src, s)
        Mode.PORTRE -> portrait(p, s, px, py, zoom)
        Mode.BOYDAN -> fullBody(p, s, px, py, zoom)
    }
}

// Baska bir skin dosyasini oldugu gibi tasir
fun portSkin(src: Bitmap, s: Int): Bitmap? {
    val w = src.width
    val h = src.height
    val legacy = w == 2 * h
    if (!(w == h || legacy)) return null
    val n = 64 * s
    val skin = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
    val rows = if (legacy) n / 2 else n
    for (y in 0 until rows) {
        for (x in 0 until n) {
            val sx = (x * w / n + w / (2 * n)).coerceIn(0, w - 1)
            val sy = (y * h / rows + h / (2 * rows)).coerceIn(0, h - 1)
            skin.setPixel(x, y, src.getPixel(sx, sy))
        }
    }
    if (legacy) {
        mirrorBox(skin, s, 40, 16, 32, 48, 4, 4, 12)
        mirrorBox(skin, s, 0, 16, 16, 48, 4, 4, 12)
    }
    return skin
}

// Kisi fotografi: kafa kutusu + altindaki govde
fun portrait(p: Pix, s: Int, px: Float, py: Float, zoom: Float): Bitmap {
    val hs = minOf(0.62f * p.w, 0.45f * p.h) / zoom
    val hx = (p.w - hs) * (px + 1f) / 2f
    val hy = (p.h - hs) * (py + 1f) / 2f
    val head = sample(p, hx / p.w, hy / p.h, hs / p.w, hs / p.h, 8 * s, 8 * s)
    val ty = minOf(hy + hs, 0.8f * p.h)
    val torso = sample(p, 0f, ty / p.h, 1f, (p.h - ty) / p.h, 16 * s, 12 * s)
    val body = sub(torso, 16 * s, 4 * s, 0, 8 * s, 12 * s)
    val rArm = sub(torso, 16 * s, 0, 0, 4 * s, 12 * s)
    val lArm = sub(torso, 16 * s, 12 * s, 0, 4 * s, 12 * s)
    val bottom = body.copyOfRange(body.size - 2 * s * 8 * s, body.size)
    val pants = darken(avg(bottom), 0.7f)
    val leg = IntArray(4 * s * 12 * s) { pants }
    return buildSkin(s, head, body, rArm, lArm, leg, leg)
}

// Boydan karakter: resim 16x32'lik figure bolunur
fun fullBody(p: Pix, s: Int, px: Float, py: Float, zoom: Float): Bitmap {
    val rh = minOf(p.h.toFloat(), 2f * p.w) / zoom
    val rw = rh / 2f
    val x0 = (p.w - rw) * (px + 1f) / 2f
    val y0 = (p.h - rh) * (py + 1f) / 2f
    val g = sample(p, x0 / p.w, y0 / p.h, rw / p.w, rh / p.h, 16 * s, 32 * s)
    val rowW = 16 * s
    return buildSkin(
        s,
        sub(g, rowW, 4 * s, 0, 8 * s, 8 * s),
        sub(g, rowW, 4 * s, 8 * s, 8 * s, 12 * s),
        sub(g, rowW, 0, 8 * s, 4 * s, 12 * s),
        sub(g, rowW, 12 * s, 8 * s, 4 * s, 12 * s),
        sub(g, rowW, 4 * s, 20 * s, 4 * s, 12 * s),
        sub(g, rowW, 8 * s, 20 * s, 4 * s, 12 * s)
    )
}

fun preview(skin: Bitmap, back: Boolean): Bitmap {
    val s = skin.width / 64
    val out = Bitmap.createBitmap(16 * s, 32 * s, Bitmap.Config.ARGB_8888)
    val from: IntArray = if (back) {
        intArrayOf(24, 8, 32, 20, 44, 52, 52, 20, 28, 52, 12, 20)
    } else {
        intArrayOf(8, 8, 20, 20, 44, 20, 36, 52, 4, 20, 20, 52)
    }
    val to = intArrayOf(
        4, 0, 8, 8,
        4, 8, 8, 12,
        0, 8, 4, 12,
        12, 8, 4, 12,
        4, 20, 4, 12,
        8, 20, 4, 12
    )
    for (i in 0 until 6) {
        val sx = from[i * 2]
        val sy = from[i * 2 + 1]
        val dx = to[i * 4]
        val dy = to[i * 4 + 1]
        val w = to[i * 4 + 2]
        val h = to[i * 4 + 3]
        for (y in 0 until h * s) {
            for (x in 0 until w * s) {
                out.setPixel(dx * s + x, dy * s + y, skin.getPixel(sx * s + x, sy * s + y))
            }
        }
    }
    return out
}

fun frontPreview(skin: Bitmap): Bitmap {
    return preview(skin, false)
}

fun backPreview(skin: Bitmap): Bitmap {
    return preview(skin, true)
}

fun saveSkin(context: Context, skin: Bitmap): Boolean {
    if (Build.VERSION.SDK_INT < 29) return false
    val values = ContentValues()
    values.put(
        MediaStore.Images.Media.DISPLAY_NAME,
        "skin_" + skin.width + "_" + System.currentTimeMillis() + ".png"
    )
    values.put(MediaStore.Images.Media.MIME_TYPE, "image/png")
    values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SkinMaker")
    val uri = context.contentResolver.insert(
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
    ) ?: return false
    return try {
        val stream = context.contentResolver.openOutputStream(uri) ?: return false
        stream.use { skin.compress(Bitmap.CompressFormat.PNG, 100, it) }
    } catch (e: Exception) {
        false
    }
}
enter
                )

                Spacer(Modifier.height(16.dp))
                Text(
                    "Skin boyutu",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for ((label, v) in listOf("64" to 1, "128" to 2, "256" to 4, "512" to 8)) {
                        if (sz == v) {
                            Button(
                                onClick = { sz = v },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp)
                            ) { Text(label) }
                        } else {
                            OutlinedButton(
                                onClick = { sz = v },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp)
                            ) { Text(label) }
                        }
                    }
                }
            }

            if (mode != Mode.SKIN) {
                Spacer(Modifier.height(12.dp))
                Panel {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Kırp ve ayarla",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(onClick = { setMode(mode) }) { Text("Sıfırla") }
                    }
                    Text("Yatay", color = muted, modifier = Modifier.fillMaxWidth())
                    Slider(
                        value = px,
                        onValueChange = { px = it },
                        valueRange = -1f..1f,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Dikey", color = muted, modifier = Modifier.fillMaxWidth())
                    Slider(
                        value = py,
                        onValueChange = { py = it },
                        valueRange = -1f..1f,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Yakınlık", color = muted, modifier = Modifier.fillMaxWidth())
                    Slider(
                        value = zoom,
                        onValueChange = { zoom = it },
                        valueRange = 1f..3f,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            val out = skin
            if (out != null) {
                Button(
                    onClick = {
                        val ok = saveSkin(context, out)
                        Toast.makeText(
                            context,
                            if (ok) "Galeriye kaydedildi" else "Kaydedilemedi",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Galeriye kaydet") }
                Spacer(Modifier.height(8.dp))
            }
            OutlinedButton(
                onClick = { picker.launch("image/*") },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Başka resim seç") }
            Spacer(Modifier.height(24.dp))
        }
    }
}Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Kırp ve ayarla",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(onClick = { setMode(mode) }) { Text("Sıfırla") }
                    }
                    Text("Yatay", color = muted, modifier = Modifier.fillMaxWidth())
                    Slider(
                        value = px,
                        onValueChange = { px = it },
                        valueRange = -1f..1f,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Dikey", color = muted, modifier = Modifier.fillMaxWidth())
                    Slider(
                        value = py,
                        onValueChange = { py = it },
                        valueRange = -1f..1f,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Yakınlık", color = muted, modifier = Modifier.fillMaxWidth())
                    Slider(
                        value = zoom,
                        onValueChange = { zoom = it },
                        valueRange = 1f..3f,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            val s = skin
            if (s != null) {
                Button(
                    onClick = {
                        val ok = saveSkin(context, s)
                        Toast.makeText(
                            context,
                            if (ok) "Galeriye kaydedildi" else "Kaydedilemedi",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Galeriye kaydet") }
                Spacer(Modifier.height(8.dp))
            }
            OutlinedButton(
                onClick = { picker.launch("image/*") },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Başka resim seç") }
            Spacer(Modifier.height(24.dp))
        }
    }
}
