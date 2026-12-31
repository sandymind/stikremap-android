package id.my.sandymind.stikremap

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

@Composable
private fun StatusUpdate(buka: (String) -> Unit) {
    val c = androidx.compose.ui.platform.LocalContext.current
    when (val u = Pembaruan.keadaan) {
        Update.Mengecek -> Redup(tl("Checking for updates...", "Mengecek update..."))
        Update.Terbaru -> { Text(tl("You have the latest version", "Anda memakai versi terbaru"), color = Hijau, fontSize = 14.sp); TextButton({ Pembaruan.cek(true) }) { Text(tl("Check again", "Cek lagi")) } }
        Update.GagalCek -> { Text(tl("Couldn't check for updates. Check your internet connection.", "Tidak bisa mengecek update. Periksa internet."), color = Merah, fontSize = 14.sp, textAlign = TextAlign.Center); TextButton({ Pembaruan.cek(true) }) { Text(tl("Check again", "Cek lagi")) } }
        is Update.Ada -> {
            Text(tl("Version ${u.r.versi} is available", "Versi ${u.r.versi} sudah tersedia"), fontWeight = FontWeight.Bold)
            u.galat?.let { Text(it, color = Merah, fontSize = 14.sp, textAlign = TextAlign.Center) }
            Button({ Pembaruan.pasang(c, u.r) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(Biru, Color.White)) { Text(if (u.galat == null) tl("Update now", "Update sekarang") else tl("Try again", "Coba lagi")) }
            if (RemapService.status != null) Redup(tl("Remapping stops during the update. Press Start again afterwards.", "Pemindahan berhenti saat update. Tekan Aktifkan lagi sesudahnya."))
            TextButton({ buka(u.r.halaman) }) { Text(if (u.galat == null) tl("See what's new", "Lihat perubahannya") else tl("Download in browser", "Unduh lewat browser")) }
        }
        is Update.Mengunduh -> { Redup(tl("Downloading update... ${u.persen}%", "Mengunduh update... ${u.persen}%")); LinearProgressIndicator({ u.persen / 100f }, Modifier.fillMaxWidth()) }
        // Android tidak memberi kabar bila dialognya ditinggalkan, jadi selalu ada tombol mengulang.
        is Update.Memasang -> { Redup(tl("Installing. If Android asks, allow StikRemap to install apps, then choose Update.", "Memasang. Kalau Android bertanya, izinkan StikRemap memasang aplikasi, lalu pilih Update."))
            TextButton({ Pembaruan.pasang(c, u.r) }) { Text(tl("Try again", "Coba lagi")) }
        }
    }
}

@Composable
fun Tentang(tutup: () -> Unit) {
    var qris by remember { mutableStateOf(false) }
    val tautan = LocalUriHandler.current
    Dialog({ if (qris) qris = false else tutup() }) {
        Surface(shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
                if (qris) {
                    Image(painterResource(R.drawable.qris), "QRIS", Modifier.heightIn(max = 520.dp))
                    Redup(tl("Scan with any Indonesian e-wallet or banking app. Thank you!", "Scan pakai e-wallet atau m-banking apa saja. Terima kasih!"))
                    TextButton({ qris = false }) { Text(tl("Back", "Kembali")) }
                } else {
                    Image(painterResource(R.drawable.logo), "Sandy Mind", Modifier.width(180.dp).padding(vertical = 8.dp), colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface))
                    Text("StikRemap", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Redup(tl("Version ", "Versi ") + BuildConfig.VERSION_NAME)
                    StatusUpdate { tautan.openUri(it) }
                    Text(tl("Move a broken controller button to another one, and test buttons and stick drift.", "Memindahkan tombol stik yang rusak ke tombol lain, serta menguji tombol dan drift analog."), textAlign = TextAlign.Center, fontSize = 14.sp)
                    @Composable fun tombol(t: String, latar: Color, teks: Color, aksi: () -> Unit) = Button(aksi, Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(latar, teks)) { Text(t) }
                    tombol("sandymind.my.id", MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurface) { tautan.openUri("http://sandymind.my.id/") }
                    tombol(tl("Support via Saweria", "Dukung via Saweria"), Color(0xFFFAAE2B), Color(0xFF1D2330)) { tautan.openUri("https://saweria.co/sandymind") }
                    tombol(tl("Support via QRIS", "Dukung via QRIS"), Color(0xFFE8232F), Color.White) { qris = true }
                    Redup(tl("© 2026 Sandy Mind · Made in Palu", "© 2026 Sandy Mind · Dibuat di Palu"))
                    TextButton(tutup) { Text(tl("Close", "Tutup")) }
                }
            }
        }
    }
}
