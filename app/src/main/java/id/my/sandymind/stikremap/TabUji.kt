package id.my.sandymind.stikremap

import android.os.Build
import android.os.CombinedVibration
import android.os.VibrationEffect
import android.view.InputDevice
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Suppress("DEPRECATION")
private fun getar(id: Int): (() -> Unit)? {
    val d = InputDevice.getDevice(id) ?: return null
    val efek = VibrationEffect.createOneShot(800, 255)
    if (Build.VERSION.SDK_INT >= 31) d.vibratorManager.let { m -> return if (m.vibratorIds.isEmpty()) null else ({ m.vibrate(CombinedVibration.createParallel(efek)) }) }
    return if (d.vibrator.hasVibrator()) ({ d.vibrator.vibrate(efek) }) else null
}

@Composable
fun TabUji() {
    var pilih by remember { mutableStateOf<Int?>(null) }
    val stik = PilihStik(pilih) { pilih = it }
    if (RemapService.status?.startsWith("AKTIF") == true) Text(tl("Remapping is active: this is what games receive.", "Pemindahan aktif: inilah yang diterima game."), color = Hijau, fontSize = 13.sp)
    if (stik == null) return
    val k = Masukan.baca(stik.id)
    var pernah by remember(stik.id) { mutableStateOf(emptySet<Int>()) }
    LaunchedEffect(k) { pernah = pernah + k.kode }

    Redup(tl("Press every button one by one. Green bar: it has been detected. Still gray after pressing: probably broken.", "Tekan semua tombol satu per satu. Garis hijau: pernah terbaca. Tetap abu-abu setelah ditekan: kemungkinan rusak."))
    Gambar(k)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (baris in TOMBOL.chunked(6)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (t in baris) KartuTombol(t, k.nilai(t), t.kode in pernah, Modifier.weight(1f))
            repeat(6 - baris.size) { Spacer(Modifier.weight(1f)) }
        }
    }

    var bundar by remember(stik.id) { mutableStateOf<Kebundaran?>(null) }
    LaunchedEffect(k) { bundar?.catat(k) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Analog(tl("Stick L", "Analog L"), k.lx, k.ly, bundar, bundar?.kiri, Modifier.weight(1f))
        Analog(tl("Stick R", "Analog R"), k.rx, k.ry, bundar, bundar?.kanan, Modifier.weight(1f))
    }

    var drift by remember(stik.id) { mutableStateOf<Drift?>(null) }
    val g = remember(stik.id) { getar(stik.id) }
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(bundar != null, { bundar = if (bundar == null) Kebundaran() else null }, { Text(tl("Test circularity", "Uji kebundaran")) })
        FilterChip(drift != null, { drift = if (drift == null) Drift() else null }, { Text(tl("Check drift", "Cek drift")) })
        FilterChip(false, { g?.invoke() }, { Text(tl("Vibrate", "Getar")) }, enabled = g != null)
        FilterChip(false, { pernah = emptySet() }, { Text(tl("Reset test", "Ulangi uji")) })
    }
    if (bundar != null) Redup(tl("Rotate both sticks fully a few times. The smaller the error, the better.", "Putar kedua analog penuh beberapa kali. Makin kecil galatnya, makin baik."))
    drift?.let { d -> KartuDrift(d, stik.id, { drift = Drift() }, { drift = null }) }
}

@Composable
private fun KartuDrift(d: Drift, id: Int, ulang: () -> Unit, tutup: () -> Unit) {
    // Stik yang diam tidak mengirim apa pun, jadi waktunya dihitung dari layar.
    var waktu by remember(d) { mutableLongStateOf(0L) }
    LaunchedEffect(d) { while (d.tahap != Tahap.SELESAI) withFrameNanos { d.catat(Masukan.baca(id), it / 1e9); waktu = it } }
    waktu
    Kartu(Biru) {
        when (d.tahap) {
            Tahap.LEPAS -> { Judul(tl("Step 1 of 2: let go of both sticks and don't touch them", "Tahap 1 dari 2: lepaskan kedua analog, jangan disentuh") + " (${kotlin.math.ceil(d.sisa).toInt()})"); TextButton(tutup) { Text(tl("Cancel", "Batal")) } }
            Tahap.GERAKKAN -> {
                Judul(tl("Step 2 of 2: push each stick all the way, then let go", "Tahap 2 dari 2: dorong tiap analog sampai mentok, lalu lepaskan"))
                Text("L ${d.kembali[0]}/${Drift.ULANG}     R ${d.kembali[1]}/${Drift.ULANG}", fontSize = 18.sp)
                Redup(tl("Push in different directions. After letting go, wait for the count to go up.", "Dorong ke arah yang berbeda-beda. Setelah dilepas, tunggu angkanya bertambah."))
                Row { TextButton({ d.akhiri(); waktu++ }) { Text(tl("Show result now", "Lihat hasil sekarang")) }; TextButton(tutup) { Text(tl("Cancel", "Batal")) } }
            }
            Tahap.SELESAI -> {
                for ((n, h) in listOf(tl("Stick L", "Analog L"), tl("Stick R", "Analog R")).zip(d.hasil)) {
                    Text("$n: ${h.judul}", fontWeight = FontWeight.Bold, color = when (h.tingkat) { Tingkat.NORMAL -> Hijau; Tingkat.RINGAN -> Biru; else -> Merah })
                    Redup(tl("offset %.0f%%, jitter %.0f%%", "geser %.0f%%, goyang %.0f%%").format(h.pusat * 100, h.goyang * 100) + if (h.kembali == 0) tl(", not pushed yet", ", belum didorong") else "")
                    Text(h.saran, fontSize = 14.sp)
                }
                Redup(tl("If you touched a stick during step 1, check again. Some controllers have a built-in deadzone that hides small drift.", "Kalau analog tersentuh saat tahap 1, ulangi. Sebagian stik punya deadzone bawaan yang menutupi drift kecil."))
                Row { TextButton(ulang) { Text(tl("Check again", "Ulangi cek")) }; TextButton(tutup) { Text(tl("Close", "Tutup")) } }
            }
        }
    }
}

@Composable
private fun KartuTombol(t: Tombol, v: Float, pernah: Boolean, m: Modifier) {
    val tekan = v > .05f; val s = MaterialTheme.colorScheme
    Row(m.height(44.dp).clip(RoundedCornerShape(6.dp)).background(if (tekan) Biru else s.surfaceContainerHigh)) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(if (pernah) Hijau else s.outlineVariant))
        Column(Modifier.padding(start = 5.dp).align(Alignment.CenterVertically)) {
            Text(label(t.nama), fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, color = if (tekan) Color.White else s.onSurfaceVariant)
            Text("%.2f".format(Locale.US, v), fontSize = 14.sp, lineHeight = 17.sp, color = if (tekan) Color.White else s.onSurface)
        }
    }
}

@Composable
private fun Analog(judul: String, x: Float, y: Float, b: Kebundaran?, sektor: FloatArray?, m: Modifier) {
    val garis = MaterialTheme.colorScheme.outlineVariant
    Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(judul, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Canvas(Modifier.fillMaxWidth(.85f).aspectRatio(1f).padding(6.dp)) {
            val jari = size.width / 2.15f
            if (sektor != null) for (i in sektor.indices) if (sektor[i] > 0f) {
                fun titik(j: Int): Offset { val a = (j + .5f) / sektor.size * 2 * PI.toFloat(); return center + Offset(cos(a), sin(a)) * (sektor[j % sektor.size] * jari) }
                drawPath(Path().apply { moveTo(center.x, center.y); titik(i).let { lineTo(it.x, it.y) }; titik(i + 1).let { lineTo(it.x, it.y) }; close() }, Biru.copy(alpha = .25f))
            }
            drawCircle(garis, jari, style = Stroke(1.dp.toPx()))
            drawLine(garis, center - Offset(jari, 0f), center + Offset(jari, 0f), 1.dp.toPx()); drawLine(garis, center - Offset(0f, jari), center + Offset(0f, jari), 1.dp.toPx())
            val t = center + Offset(x, y) * jari
            drawLine(Biru, center, t, 2.dp.toPx()); drawCircle(Biru, 6.dp.toPx(), t)
        }
        Text("X %.3f   Y %.3f".format(Locale.US, x, -y + 0f), fontSize = 13.sp)
        if (b != null && sektor != null) Text(b.galat(sektor)?.let { tl("Error", "Galat") + " %.1f%%".format(it) } ?: tl("Rotate fully", "Putar penuh"), fontSize = 13.sp, color = Biru)
    }
}

@Composable
private fun Gambar(k: Keadaan) {
    val tinta = MaterialTheme.colorScheme.onSurface; val kosong = MaterialTheme.colorScheme.surface
    val badan = if (androidx.compose.foundation.isSystemInDarkTheme()) Color(0xFF466080) else Color(0xFFC4D8EE)
    val ukur = rememberTextMeasurer()
    Canvas(Modifier.fillMaxWidth().aspectRatio(360f / 316f)) { scale(size.width / 360f, Offset.Zero) { stik(k, tinta, kosong, badan, ukur) } }
}

/** Gambar stik dalam bidang 360 x 316, sama dengan versi Windows. */
private fun DrawScope.stik(k: Keadaan, tinta: Color, kosong: Color, badan: Color, ukur: TextMeasurer) {
    val kode = k.kode; val g = Stroke(2f); val gb = Stroke(2.5f)
    fun isi(b: Int) = if (b in kode) Biru else kosong
    for (cermin in listOf(false, true)) {
        fun x(v: Float) = if (cermin) 360 - v else v
        val p = Path().apply {
            moveTo(180f, 80f); lineTo(x(88f), 80f)
            cubicTo(x(58f), 80f, x(47f), 96f, x(40f), 118f); cubicTo(x(24f), 165f, x(8f), 215f, x(6f), 256f)
            cubicTo(x(4f), 300f, x(34f), 318f, x(58f), 292f); cubicTo(x(80f), 268f, x(90f), 242f, x(122f), 242f); lineTo(180f, 242f)
        }
        drawPath(p, badan, style = gb); drawLine(badan, Offset(x(26f), 172f), Offset(x(104f), 243f), 1f)
    }
    for ((x, v, b) in listOf(Triple(108f, k.nilai(TOMBOL[1]), 0x136), Triple(252f, k.nilai(TOMBOL[4]), 0x137))) {
        val a = Offset(x - 13, 6f); val u = Size(26f, 36f); val r = CornerRadius(9f)
        drawRoundRect(kosong, a, u, r); clipRect(a.x, 42 - 36 * v, a.x + 26, 42f) { drawRoundRect(Biru, a, u, r) }; drawRoundRect(tinta, a, u, r, g)
        drawRoundRect(isi(b), Offset(x - 19, 52f), Size(38f, 12f), CornerRadius(5f)); drawRoundRect(tinta, Offset(x - 19, 52f), Size(38f, 12f), CornerRadius(5f), g)
    }
    for ((c, v, b) in listOf(Triple(Offset(90f, 136f), Offset(k.lx, k.ly), 0x13d), Triple(Offset(226f, 198f), Offset(k.rx, k.ry), 0x13e))) {
        drawCircle(badan, 32f, c, style = gb); drawCircle(isi(b), 22f, c + v * 9f); drawCircle(tinta, 22f, c + v * 9f, style = g)
    }
    val dpad = Offset(134f, 198f); drawCircle(badan, 32f, dpad, style = gb)
    for ((d, b) in listOf(Offset(0f, -1f) to 0x220, Offset(0f, 1f) to 0x221, Offset(-1f, 0f) to 0x222, Offset(1f, 0f) to 0x223)) {
        val n = Offset(-d.y, d.x)
        val p = Path().apply { listOf(d * 5f, d * 12f + n * 7f, d * 23f + n * 7f, d * 23f - n * 7f, d * 12f - n * 7f).forEachIndexed { i, o -> (dpad + o).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }; close() }
        drawPath(p, isi(b)); drawPath(p, tinta, style = g)
    }
    val muka = Offset(270f, 136f); drawCircle(badan, 32f, muka, style = gb)
    for ((d, b, n) in listOf(Triple(Offset(0f, 1f), 0x130, "A"), Triple(Offset(1f, 0f), 0x131, "B"), Triple(Offset(-1f, 0f), 0x133, "X"), Triple(Offset(0f, -1f), 0x134, "Y"))) {
        val c = muka + d * 17f; drawCircle(isi(b), 9.5f, c); drawCircle(tinta, 9.5f, c, style = g)
        val t = ukur.measure(n, TextStyle(if (b in kode) Color.White else tinta, (11f / density / fontScale).sp)); drawText(t, topLeft = c - Offset(t.size.width / 2f, t.size.height / 2f))
    }
    for ((c, j, b) in listOf(Triple(Offset(154f, 136f), 8f, 0x13a), Triple(Offset(206f, 136f), 8f, 0x13b), Triple(Offset(180f, 106f), 11f, 0x13c))) { drawCircle(isi(b), j, c); drawCircle(tinta, j, c, style = g) }
}
