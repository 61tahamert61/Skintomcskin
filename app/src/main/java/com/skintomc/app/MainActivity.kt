package com.skintomc.app

import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private val SkinColors = darkColorScheme(
    primary = Color(0xFF6BBF59),
    onPrimary = Color(0xFF0B2A06),
    secondary = Color(0xFF8AB4F8),
    background = Color(0xFF151518),
    onBackground = Color(0xFFECECF1),
    surface = Color(0xFF222227),
    onSurface = Color(0xFFECECF1),
    surfaceVariant = Color(0xFF2E2E35),
    onSurfaceVariant = Color(0xFFA0A0AB),
    outline = Color(0xFF4A4A55)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = SkinColors) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    SkinScreen()
                }
            }
        }
    }
}

@Composable
fun Panel(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            content()
        }
    }
}

@Composable
fun PreviewPane(title: String, bmp: Bitmap) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF2E3A4A))
                .padding(10.dp)
        ) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = title,
                filterQuality = FilterQuality.None,
                modifier = Modifier.size(100.dp, 200.dp)
            )
        }
    }
}

@Composable
fun SkinScreen() {
    val context = LocalContext.current
    var src by remember { mutableStateOf<Bitmap?>(null) }
    var mode by remember { mutableStateOf(Mode.PORTRE) }
    var px by remember { mutableStateOf(0f) }
    var py by remember { mutableStateOf(-0.7f) }
    var zoom by remember { mutableStateOf(1f) }
    var sz by remember { mutableStateOf(2) }

    fun setMode(m: Mode) {
        mode = m
        px = 0f
        zoom = 1f
        py = if (m == Mode.PORTRE) -0.7f else 0f
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val bmp = loadBitmap(context, uri)
            if (bmp != null) {
                src = bmp
                setMode(if (looksLikeSkin(bmp)) Mode.SKIN else Mode.PORTRE)
            } else {
                Toast.makeText(context, "Fotoğraf açılamadı", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val pix = remember(src) { src?.let { toPix(it) } }
    val skin = remember(src, mode, px, py, zoom, sz) {
        val s = src
        val p = pix
        if (s == null || p == null) null else makeSkin(s, p, mode, px, py, zoom, sz)
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(8.dp))
        Text(
            "Skin Maker",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            "Resmi Minecraft skin'ine çevir",
            style = MaterialTheme.typography.bodyMedium,
            color = muted
        )
        Spacer(Modifier.height(20.dp))

        if (src == null) {
            Panel {
                Text(
                    "Başlamak için bir resim seç",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Kişi fotoğrafı, boydan karakter resmi ya da hazır bir skin dosyası olabilir. Her şey telefonunda işlenir.",
                    textAlign = TextAlign.Center,
                    color = muted
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { picker.launch("image/*") },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Resim seç") }
            }
        } else {
            Panel {
                val cur = skin
                if (cur != null) {
                    val front = remember(cur) { frontPreview(cur) }
                    val back = remember(cur) { backPreview(cur) }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        PreviewPane("Ön", front)
                        PreviewPane("Arka", back)
                    }
                } else {
                    Text(
                        "Bu resim skin dosyası gibi görünmüyor. Skin dosyası kare ya da 2:1 olmalı.",
                        textAlign = TextAlign.Center,
                        color = muted
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Panel {
                Text(
                    "Resim türü",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (m in Mode.values()) {
                        val label = when (m) {
                            Mode.PORTRE -> "Portre"
                            Mode.BOYDAN -> "Boydan"
                            Mode.SKIN -> "Skin"
                        }
                        if (mode == m) {
                            Button(
                                onClick = { setMode(m) },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp)
                            ) { Text(label) }
                        } else {
                            OutlinedButton(
                                onClick = { setMode(m) },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp)
                            ) { Text(label) }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                val hint = when (mode) {
                    Mode.PORTRE -> "Kişi fotoğrafı: kafa ve gövde resimden alınır, bacaklar pantolon rengiyle dolar."
                    Mode.BOYDAN -> "Önden boydan karakter resmi: resim kafa, kol, gövde ve bacaklara bölünür."
                    Mode.SKIN -> "Hazır skin dosyası: olduğu gibi taşınır, eski 64×32 skinler yeni düzene çevrilir."
                }
                Text(
                    hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                    textAlign = TextAlign.Center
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
