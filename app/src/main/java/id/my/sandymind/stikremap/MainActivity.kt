package id.my.sandymind.stikremap

import android.hardware.input.InputManager
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Biru = Color(0xFF2F6FE4); val Hijau = Color(0xFF22A054); val Merah = Color(0xFFD23C3C)

class MainActivity : ComponentActivity(), InputManager.InputDeviceListener {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s); enableEdgeToEdge(); muatBahasa(this)
        getSystemService(InputManager::class.java).registerInputDeviceListener(this, null)
        setContent {
            val gelap = isSystemInDarkTheme()
            MaterialTheme(if (gelap) darkColorScheme(primary = Color(0xFF8AB0F7), surface = Color(0xFF16181D), background = Color(0xFF16181D)) else lightColorScheme(primary = Biru, surface = Color(0xFFF8F8F8), background = Color(0xFFF8F8F8))) { Surface(Modifier.fillMaxSize()) { Layar() } }
        }
    }
    override fun onResume() { super.onResume(); Masukan.pindai() }
    override fun onDestroy() { getSystemService(InputManager::class.java).unregisterInputDeviceListener(this); super.onDestroy() }
    override fun onInputDeviceAdded(id: Int) = Masukan.pindai()
    override fun onInputDeviceRemoved(id: Int) = Masukan.pindai()
    override fun onInputDeviceChanged(id: Int) = Masukan.pindai()
    override fun dispatchKeyEvent(e: KeyEvent) = Masukan.tombol(e) || super.dispatchKeyEvent(e)
    override fun dispatchGenericMotionEvent(e: MotionEvent) = Masukan.gerak(e) || super.dispatchGenericMotionEvent(e)
}

@Composable
fun Layar() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // Pop up muncul setiap aplikasi dibuka, seperti versi Windows.
    var tentang by rememberSaveable { mutableStateOf(true) }
    val c = androidx.compose.ui.platform.LocalContext.current
    var kabar by remember { mutableStateOf(Pembaruan.baruDiperbarui(c)) }
    LaunchedEffect(Unit) { while (true) { Pembaruan.cek(); kotlinx.coroutines.delay(600_000) } }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(16.dp, 10.dp, 8.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.ikon), null, Modifier.size(32.dp))
            Text("StikRemap", Modifier.padding(start = 10.dp).weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            for ((t, id) in listOf("EN" to false, "ID" to true)) {
                val pilih = indonesia == id
                Text(t, Modifier.clip(RoundedCornerShape(8.dp)).background(if (pilih) Biru else Color.Transparent).clickable(role = Role.RadioButton) { aturBahasa(c, id) }.padding(12.dp, 8.dp),
                    color = if (pilih) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            if (Pembaruan.keadaan is Update.Ada || Pembaruan.keadaan is Update.Memasang) Button({ tentang = true }, contentPadding = PaddingValues(12.dp, 0.dp), colors = ButtonDefaults.buttonColors(Hijau, Color.White)) { Text("Update") }
            else TextButton({ tentang = true }) { Text(tl("About", "Tentang")) }
        }
        PrimaryTabRow(tab) {
            for ((i, t) in listOf(tl("Fix buttons", "Perbaiki tombol"), tl("Test the result", "Uji hasil akhir")).withIndex()) Tab(tab == i, { tab = i }, text = { Text(t, fontSize = 15.sp) })
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).widthIn(max = 640.dp).align(Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            kabar?.let { v -> Kartu(Hijau) { Text(tl("StikRemap has been updated to version $v.", "StikRemap sudah diperbarui ke versi $v.")); TextButton({ kabar = null }) { Text(tl("Dismiss", "Tutup kabar")) } } }
            if (tab == 0) TabPerbaiki() else TabUji()
        }
    }
    if (tentang) Tentang { tentang = false }
}

@Composable
fun Kartu(warna: Color? = null, isi: @Composable ColumnScope.() -> Unit) = OutlinedCard(
    Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
    border = androidx.compose.foundation.BorderStroke(if (warna == null) 1.dp else 2.dp, warna ?: MaterialTheme.colorScheme.outlineVariant),
) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = isi) }

@Composable fun Judul(t: String) = Text(t, fontSize = 16.sp, fontWeight = FontWeight.Bold)
@Composable fun Redup(t: String) = Text(t, fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** Daftar stik; mengembalikan yang dipilih. */
@Composable
fun PilihStik(pilih: Int?, atur: (Int) -> Unit): Info? {
    val d = Masukan.daftar
    val kini = d.find { it.id == pilih } ?: d.firstOrNull()
    Judul(tl("Connected controllers", "Stik yang tersambung") + " (${d.size})")
    if (d.isEmpty()) Redup(tl("No controller found. Connect one over Bluetooth, USB, or a dongle.", "Belum ada stik. Sambungkan lewat Bluetooth, USB, atau dongle."))
    for (i in d) Kartu(if (i.id == kini?.id) Biru else null) {
        Row(Modifier.fillMaxWidth().clickable { atur(i.id) }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(i.nama, fontWeight = FontWeight.SemiBold); Redup("ID ${i.sasaran.uppercase()}") }
            if (Masukan.baca(i.id).kode.isNotEmpty()) Text(tl("pressed", "ditekan"), color = Biru, fontSize = 13.sp)
        }
    }
    return kini
}
