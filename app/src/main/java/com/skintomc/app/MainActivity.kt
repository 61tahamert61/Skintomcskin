package com.skintomc.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                SkinScreen()
            }
        }
    }
}

@Composable
fun SkinScreen() {
    val context = LocalContext.current
    var skin by remember { mutableStateOf<Bitmap?>(null) }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val bmp = loadBitmap(context, uri)
            if (bmp != null) {
                skin = makeSkin(bmp)
            } else {
                Toast.makeText(context, "Fotoğraf açılamadı", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        val s = skin
        if (s != null) {
            val preview = remember(s) { frontPreview(s) }
            Image(
                bitmap = preview.asImageBitmap(),
                contentDescription = "Önizleme",
                filterQuality = FilterQuality.None,
                modifier = Modifier.size(140.dp, 280.dp)
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = {
                val ok = saveSkin(context, s)
                Toast.makeText(
                    context,
                    if (ok) "Galeriye kaydedildi" else "Kaydedilemedi",
                    Toast.LENGTH_SHORT
                ).show()
            }) { Text("Galeriye kaydet") }
            Spacer(Modifier.height(8.dp))
        }
        Button(onClick = { picker.launch("image/*") }) { Text("Fotoğraf seç") }
    }
}

class Pix(val w: Int, val h: Int, val d: IntArray)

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

fun sample(p: Pix, fx: Float, fy: Float, fw: Float, fh: Float, tw: Int, th: Int): IntArray {
    val out = IntArray(tw * th)
    for (ty in 0 until th) for (tx in 0 until tw) {
        val x0 = ((fx + fw * tx / tw) * p.w).toInt().coerceIn(0, p.w - 1)
        val x1 = ((fx + fw * (tx + 1) / tw) * p.w).toInt().coerceIn(x0 + 1, p.w)
        val y0 = ((fy + fh * ty / th) * p.h).toInt().coerceIn(0, p.h - 1)
        val y1 = ((fy + fh * (ty + 1) / th) * p.h).toInt().coerceIn(y0 + 1, p.h)
        var r = 0
        var g = 0
        var b = 0
        var n = 0
        for (y in y0 until y1) for (x in x0 until x1) {
            val c = p.d[y * p.w + x]
            r += Color.red(c)
            g += Color.green(c)
            b += Color.blue(c)
            n++
        }
        out[ty * tw + tx] = Color.rgb(r / n, g / n, b / n)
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

fun cols(c: IntArray, rowW: Int, x0: Int, w: Int, h: Int): IntArray {
    val out = IntArray(w * h)
    for (j in 0 until h) for (i in 0 until w) out[j * w + i] = c[j * rowW + x0 + i]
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

fun makeSkin(src: Bitmap): Bitmap {
    val p = toPix(src)
    val skin = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)

    val hs = minOf(0.62f * p.w, 0.45f * p.h)
    val hw = hs / p.w
    val hh = hs / p.h
    val head = sample(p, (1f - hw) / 2f, 0.06f, hw, hh, 8, 8)
    val torso = sample(p, 0f, 0.5f, 1f, 0.5f, 16, 12)

    val rightArm = cols(torso, 16, 0, 4, 12)
    val body = cols(torso, 16, 4, 8, 12)
    val leftArm = cols(torso, 16, 12, 4, 12)
    val hair = avg(head.copyOfRange(0, 8))
    val pants = darken(avg(body.copyOfRange(80, 96)), 0.7f)
    val legFront = IntArray(4 * 12) { pants }

    box(skin, 0, 0, 8, 8, 8, head, hair)
    box(skin, 16, 16, 8, 4, 12, body, avg(body))
    box(skin, 40, 16, 4, 4, 12, rightArm, avg(rightArm))
    box(skin, 32, 48, 4, 4, 12, leftArm, avg(leftArm))
    box(skin, 0, 16, 4, 4, 12, legFront, pants)
    box(skin, 16, 48, 4, 4, 12, legFront, pants)
    return skin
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
