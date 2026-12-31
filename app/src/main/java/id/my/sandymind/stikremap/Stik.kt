package id.my.sandymind.stikremap

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** `kode` = kode kernel yang dipakai inti Rust, `kunci` = kode tombol Android. */
data class Tombol(val nama: String, val kode: Int, val kunci: Int)

val TOMBOL = listOf(
    Tombol("LB", 0x136, KeyEvent.KEYCODE_BUTTON_L1), Tombol("LT", 0x138, KeyEvent.KEYCODE_BUTTON_L2), Tombol("L3", 0x13d, KeyEvent.KEYCODE_BUTTON_THUMBL),
    Tombol("RB", 0x137, KeyEvent.KEYCODE_BUTTON_R1), Tombol("RT", 0x139, KeyEvent.KEYCODE_BUTTON_R2), Tombol("R3", 0x13e, KeyEvent.KEYCODE_BUTTON_THUMBR),
    Tombol("A", 0x130, KeyEvent.KEYCODE_BUTTON_A), Tombol("B", 0x131, KeyEvent.KEYCODE_BUTTON_B), Tombol("X", 0x133, KeyEvent.KEYCODE_BUTTON_X), Tombol("Y", 0x134, KeyEvent.KEYCODE_BUTTON_Y),
    Tombol("UP", 0x220, KeyEvent.KEYCODE_DPAD_UP), Tombol("DOWN", 0x221, KeyEvent.KEYCODE_DPAD_DOWN), Tombol("LEFT", 0x222, KeyEvent.KEYCODE_DPAD_LEFT), Tombol("RIGHT", 0x223, KeyEvent.KEYCODE_DPAD_RIGHT),
    Tombol("SELECT", 0x13a, KeyEvent.KEYCODE_BUTTON_SELECT), Tombol("START", 0x13b, KeyEvent.KEYCODE_BUTTON_START), Tombol("HOME", 0x13c, KeyEvent.KEYCODE_BUTTON_MODE),
)

fun label(nama: String) = when (nama) { "UP" -> tl(nama, "ATAS"); "DOWN" -> tl(nama, "BAWAH"); "LEFT" -> tl(nama, "KIRI"); "RIGHT" -> tl(nama, "KANAN"); else -> nama }
fun namaKode(kode: Int) = TOMBOL.find { it.kode == kode }?.let { label(it.nama) } ?: "#%x".format(kode)
fun namaKode(kode: Set<Int>) = kode.sorted().joinToString("+") { namaKode(it) }

/** Keadaan stik seperti yang diterima aplikasi dari Android. Sumbu Y positif ke bawah. */
data class Keadaan(
    val tekan: Set<Int> = emptySet(), val hat: Set<Int> = emptySet(),
    val lx: Float = 0f, val ly: Float = 0f, val rx: Float = 0f, val ry: Float = 0f, val lt: Float = 0f, val rt: Float = 0f,
) {
    val kode: Set<Int> get() = tekan + hat + (if (lt > .24f) setOf(0x138) else emptySet()) + (if (rt > .24f) setOf(0x139) else emptySet())
    fun nilai(t: Tombol) = when (t.kode) {
        0x138 -> maxOf(lt, if (t.kode in tekan) (if (lt > 0f) lt else 1f) else 0f)
        0x139 -> maxOf(rt, if (t.kode in tekan) (if (rt > 0f) rt else 1f) else 0f)
        else -> if (t.kode in kode) 1f else 0f
    }
}

data class Info(val id: Int, val nama: String, val vid: Int, val pid: Int) { val sasaran get() = "%04x:%04x".format(vid, pid) }

/** Stik yang tersambung dan keadaan terakhirnya. Hanya dipakai di utas utama. */
object Masukan {
    val daftar = mutableStateListOf<Info>()
    private val keadaan = HashMap<Int, Keadaan>()
    private var versi by mutableIntStateOf(0)
    /** Dipanggil pada setiap perubahan, untuk perekaman tombol. */
    var pendengar: ((Int, Keadaan) -> Unit)? = null
    var terakhir by mutableStateOf<Int?>(null)

    fun baca(id: Int?): Keadaan { versi; return id?.let { keadaan[it] } ?: Keadaan() }

    fun pindai() {
        val baru = InputDevice.getDeviceIds().toList().mapNotNull { InputDevice.getDevice(it) }.filter { !it.isVirtual && punyaStik(it) }
            .map { Info(it.id, it.name.removeSuffix(" (StikRemap)").removeSuffix(" Consumer Control").ifBlank { tl("Controller", "Stik") }, it.vendorId, it.productId) }
        if (baru == daftar.toList()) return
        daftar.clear(); daftar.addAll(baru)
        keadaan.keys.retainAll(baru.map { it.id }.toSet()); versi++
    }

    /** Sentuh dan sidik jari sebagian HP ikut mengaku punya tombol, jadi sumbu analog juga diperiksa. */
    private fun punyaStik(d: InputDevice) = d.sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD &&
        (d.getMotionRange(MotionEvent.AXIS_X, InputDevice.SOURCE_JOYSTICK) != null || d.hasKeys(KeyEvent.KEYCODE_BUTTON_A)[0])

    private fun ubah(id: Int, f: (Keadaan) -> Keadaan) {
        val lama = keadaan[id] ?: Keadaan(); val baru = f(lama)
        if (baru == lama) return
        keadaan[id] = baru; terakhir = id; versi++
        pendengar?.invoke(id, baru)
    }

    /** true bila peristiwanya milik stik, sehingga tidak ikut menggerakkan tampilan. */
    fun tombol(e: KeyEvent): Boolean {
        if (daftar.none { it.id == e.deviceId }) return false
        val t = TOMBOL.find { it.kunci == e.keyCode }
        val kode = when { e.scanCode in 0x130..0x13f || e.scanCode in 0x220..0x223 -> e.scanCode; t != null -> t.kode; else -> return e.keyCode == KeyEvent.KEYCODE_BACK }
        // Android membuat tombol D-pad tiruan dari hat; hat sudah dibaca di `gerak`.
        if (e.repeatCount == 0) ubah(e.deviceId) { it.copy(tekan = if (e.action == KeyEvent.ACTION_DOWN) it.tekan + kode else it.tekan - kode) }
        return true
    }

    fun gerak(e: MotionEvent): Boolean {
        if (!e.isFromSource(InputDevice.SOURCE_JOYSTICK) || daftar.none { it.id == e.deviceId }) return false
        val d = e.device
        fun ada(a: Int) = d?.getMotionRange(a, InputDevice.SOURCE_JOYSTICK) != null
        val z = ada(MotionEvent.AXIS_Z) && ada(MotionEvent.AXIS_RZ)
        val hx = e.getAxisValue(MotionEvent.AXIS_HAT_X); val hy = e.getAxisValue(MotionEvent.AXIS_HAT_Y)
        ubah(e.deviceId) {
            it.copy(
                hat = buildSet { if (hy < -.5f) add(0x220); if (hy > .5f) add(0x221); if (hx < -.5f) add(0x222); if (hx > .5f) add(0x223) },
                lx = e.x, ly = e.y,
                rx = e.getAxisValue(if (z) MotionEvent.AXIS_Z else MotionEvent.AXIS_RX), ry = e.getAxisValue(if (z) MotionEvent.AXIS_RZ else MotionEvent.AXIS_RY),
                lt = maxOf(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE)),
                rt = maxOf(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS)),
            )
        }
        return true
    }
}
