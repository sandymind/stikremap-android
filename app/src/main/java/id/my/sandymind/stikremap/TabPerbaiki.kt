package id.my.sandymind.stikremap

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import rikka.shizuku.Shizuku

@Composable
fun TabPerbaiki() {
    val c = LocalContext.current
    val aturan = remember { mutableStateListOf<Aturan>().apply { addAll(dariTeks(simpanan(c).getString("aturan", "")!!).ifEmpty { listOf(Aturan()) }) } }
    fun simpan() = simpanan(c).edit().putString("aturan", keTeks(aturan)).apply()
    var izin by remember { mutableStateOf(izinShizuku(c)) }
    var sanding by remember { mutableStateOf(Adb.tersanding(c)) }
    LaunchedEffect(Unit) { while (true) { izin = izinShizuku(c); sanding = Adb.tersanding(c); delay(800) } }
    val bisa = sanding || izin == Izin.SIAP
    val status = RemapService.status; val jalan = status != null
    var pilih by remember { mutableStateOf<Int?>(null) }
    var rekam by remember { mutableStateOf<Int?>(null) }
    val mintaNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    var beralih by remember { mutableStateOf(false) }
    if (!sanding && Adb.didukung && (!bisa || beralih)) KartuSanding(izin)
    else if (!bisa) KartuShizuku(izin)
    else if (!sanding && Adb.didukung && !jalan) TextButton({ beralih = true }) { Text(tl("Using Shizuku. Set up without it", "Memakai Shizuku. Siapkan tanpa Shizuku")) }
    RemapService.galat?.let { Text(it, color = Merah) }
    val stik = PilihStik(pilih) { pilih = it }

    Judul(tl("Button remapping", "Pemindahan tombol"))
    Redup(tl("Left: the working button you will press. Right: the button games receive.", "Kiri: tombol sehat yang akan Anda tekan. Kanan: tombol yang diterima game."))

    // Tombol dikumpulkan sampai semuanya dilepas, sehingga kombinasi juga bisa direkam.
    DisposableEffect(rekam, stik?.id) {
        val i = rekam
        if (i != null) {
            var kumpul = emptySet<Int>()
            Masukan.pendengar = { id, k ->
                if (id == stik?.id) {
                    if (k.kode.isNotEmpty()) kumpul = kumpul + k.kode
                    else if (kumpul.isNotEmpty()) { if (i < aturan.size) { aturan[i] = aturan[i].copy(dari = kumpul); simpan() }; rekam = null }
                }
            }
        }
        onDispose { Masukan.pendengar = null }
    }

    for ((i, a) in aturan.toList().withIndex()) Kartu {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pilihan(if (rekam == i) tl("Press a button...", "Tekan tombol...") else if (a.dari.isEmpty()) tl("(choose)", "(pilih)") else namaKode(a.dari), !jalan, Modifier.weight(1f), TOMBOL.map { it.kode }) { aturan[i] = a.copy(dari = setOf(it)); rekam = null; simpan() }
            Text("→", fontSize = 20.sp)
            Pilihan(if (a.ke == 0) tl("(disable)", "(matikan)") else namaKode(a.ke), !jalan, Modifier.weight(1f), listOf(0) + TOMBOL.map { it.kode }) { aturan[i] = a.copy(ke = it); simpan() }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ rekam = if (rekam == i) null else i }, enabled = !jalan && stik != null) { Text(if (rekam == i) tl("Cancel", "Batal") else tl("Record", "Rekam")) }
            TextButton({ aturan.removeAt(i); if (aturan.isEmpty()) aturan.add(Aturan()); rekam = null; simpan() }, enabled = !jalan) { Text(tl("Delete", "Hapus")) }
        }
    }
    OutlinedButton({ aturan.add(Aturan()) }, enabled = !jalan) { Text(tl("+ Add", "+ Tambah")) }

    val siap = bisa && stik != null && aturan.any { it.dari.isNotEmpty() }
    Button({
        if (jalan) RemapService.henti(c) else {
            rekam = null
            if (Build.VERSION.SDK_INT >= 33) mintaNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
            RemapService.mulai(c, keTeks(aturan), stik!!)
        }
    }, Modifier.fillMaxWidth().height(52.dp), enabled = jalan || siap, colors = ButtonDefaults.buttonColors(containerColor = if (jalan) Merah else Biru, contentColor = androidx.compose.ui.graphics.Color.White)) {
        Text(if (jalan) tl("Stop", "Hentikan") else tl("Start", "Aktifkan"), fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
    when {
        status?.startsWith("AKTIF") == true -> {
            Text(tl("Active. Open your game, it keeps working in the background.", "Aktif. Buka game Anda, pemindahannya tetap jalan di latar belakang."), color = Hijau, fontWeight = FontWeight.SemiBold)
            if (status.startsWith("AKTIF 0")) Redup(tl("Android lists two controllers for this model. The original one stays silent.", "Android mencantumkan dua stik untuk model ini. Stik aslinya diam."))
        }
        status == "MENUNGGU" -> Text(tl("Waiting for the controller to connect...", "Menunggu stik tersambung..."), color = Biru)
        jalan -> Text(tl("Preparing...", "Menyiapkan..."), color = Biru)
        !bisa -> Redup(tl("Finish the setup above first.", "Selesaikan dulu persiapan di atas."))
    }
}

/** Membuka Opsi pengembang tepat di baris Wireless debugging. */
private fun bukaWireless(c: android.content.Context) {
    val kunci = "toggle_adb_wireless"
    val i = Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        .putExtra(":settings:fragment_args_key", kunci).putExtra(":settings:show_fragment_args", android.os.Bundle().apply { putString(":settings:fragment_args_key", kunci) })
    runCatching { c.startActivity(i) }.onFailure { runCatching { c.startActivity(Intent(android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS)) } }
}

@Composable
private fun KartuSanding(izin: Izin) {
    val c = LocalContext.current
    var ditolak by remember { mutableStateOf(false) }
    val pengembang = android.provider.Settings.Global.getInt(c.contentResolver, android.provider.Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
    fun mulai() { SandingService.mulai(c); bukaWireless(c) }
    val minta = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) mulai() else ditolak = true }
    Kartu(Biru) {
        Judul(tl("One-time setup", "Persiapan sekali saja"))
        Redup(tl("Android doesn't let apps change buttons for other games. Pair StikRemap with Wireless debugging once to allow it, no root needed. Your phone must be on Wi-Fi. Testing in the second tab works without this.",
            "Android tidak mengizinkan aplikasi mengubah tombol untuk game lain. Sandingkan StikRemap dengan Wireless debugging sekali saja untuk mengizinkannya, tanpa root. HP harus tersambung ke Wi-Fi. Uji stik di tab kedua bisa dipakai tanpa ini."))
        if (!pengembang) {
            Text(tl("First turn on Developer options: open About phone and tap Build number 7 times.", "Nyalakan dulu Opsi pengembang: buka Tentang ponsel, lalu ketuk Nomor build 7 kali."))
            Button({ runCatching { c.startActivity(Intent(android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS)) } }) { Text(tl("Open About phone", "Buka Tentang ponsel")) }
        } else {
            Text(tl("1. Press the button below, then open Wireless debugging and turn it on. If asked, choose Always allow on this network.\n2. Tap \"Pair device with pairing code\".\n3. Type the 6-digit code in the StikRemap notification.",
                "1. Tekan tombol di bawah, buka Wireless debugging (Proses debug nirkabel), lalu nyalakan. Kalau ditanya, pilih Selalu izinkan di jaringan ini.\n2. Ketuk \"Pair device with pairing code\" (Sambungkan dengan kode).\n3. Ketik kode 6 angka itu di notifikasi StikRemap."))
            Button({ if (Build.VERSION.SDK_INT >= 33) minta.launch(Manifest.permission.POST_NOTIFICATIONS) else mulai() }) { Text(tl("Start setup", "Mulai persiapan")) }
            if (ditolak) Text(tl("Notifications are needed to type the code. Allow them in the app settings.", "Notifikasi diperlukan untuk mengetik kode. Izinkan di setelan aplikasi."), color = Merah)
        }
        SandingService.pesan?.let { Text(it, color = Merah) }
        if (izin == Izin.BELUM_DIIZINKAN) TextButton({ runCatching { Shizuku.requestPermission(1) } }) { Text(tl("Use Shizuku instead", "Pakai Shizuku saja")) }
        if (izin == Izin.BELUM_JALAN) TextButton({ c.packageManager.getLaunchIntentForPackage(SHIZUKU)?.let(c::startActivity) }) { Text(tl("Use Shizuku instead", "Pakai Shizuku saja")) }
    }
}

@Composable
private fun KartuShizuku(izin: Izin) {
    val c = LocalContext.current
    Kartu(Biru) {
        Judul(tl("Setup: Shizuku", "Persiapan: Shizuku"))
        Redup(tl("Android doesn't let apps change buttons for other games. Shizuku is a free app that grants this without root. Testing in the second tab works without it.",
            "Android tidak mengizinkan aplikasi mengubah tombol untuk game lain. Shizuku adalah aplikasi gratis yang memberi izin itu tanpa root. Uji stik di tab kedua bisa dipakai tanpa Shizuku."))
        val (teks, tombol) = when (izin) {
            Izin.BELUM_TERPASANG -> tl("1. Install Shizuku.", "1. Pasang Shizuku.") to tl("Get Shizuku", "Pasang Shizuku")
            Izin.BELUM_JALAN -> tl("2. Open Shizuku and start it with Wireless debugging. This is needed again after every restart of the phone.", "2. Buka Shizuku lalu jalankan lewat Wireless debugging. Ini perlu diulang setiap HP dinyalakan ulang.") to tl("Open Shizuku", "Buka Shizuku")
            else -> tl("3. Allow StikRemap to use Shizuku.", "3. Izinkan StikRemap memakai Shizuku.") to tl("Allow", "Izinkan")
        }
        Text(teks)
        Button({
            when (izin) {
                Izin.BELUM_TERPASANG -> runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$SHIZUKU"))) }
                Izin.BELUM_JALAN -> c.packageManager.getLaunchIntentForPackage(SHIZUKU)?.let(c::startActivity)
                else -> runCatching { Shizuku.requestPermission(1) }
            }
        }) { Text(tombol) }
    }
}

@Composable
private fun Pilihan(teks: String, aktif: Boolean, m: Modifier, kode: List<Int>, atur: (Int) -> Unit) {
    var buka by remember { mutableStateOf(false) }
    Box(m) {
        OutlinedButton({ buka = true }, Modifier.fillMaxWidth(), enabled = aktif, contentPadding = PaddingValues(8.dp)) { Text(teks, maxLines = 1) }
        DropdownMenu(buka, { buka = false }) { for (k in kode) DropdownMenuItem({ Text(if (k == 0) tl("(disable)", "(matikan)") else namaKode(k)) }, { buka = false; atur(k) }) }
    }
}
