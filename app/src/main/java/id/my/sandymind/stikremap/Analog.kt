package id.my.sandymind.stikremap

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot

/** Pemeriksaan drift, sama dengan versi Windows: posisi saat dilepas, goyangan, dan kembalinya ke tengah. */
enum class Tahap { LEPAS, GERAKKAN, SELESAI }
enum class Tingkat { NORMAL, RINGAN, SEDANG, PARAH }

data class HasilDrift(val pusat: Float, val goyang: Float, val kembali: Int) {
    // Game memakai deadzone sekitar 0,24; lewat dari itu karakter bergerak sendiri.
    val tingkat = when { pusat > .24f || goyang > .25f -> Tingkat.PARAH; pusat > .15f || goyang > .10f -> Tingkat.SEDANG; pusat > .08f || goyang > .05f -> Tingkat.RINGAN; else -> Tingkat.NORMAL }
    val deadzone get() = ceil(((pusat + goyang / 2) * 100 + 2) / 5).toInt() * 5
    val judul get() = when (tingkat) { Tingkat.NORMAL -> tl("No drift", "Tidak drift"); Tingkat.RINGAN -> tl("Slight drift", "Drift ringan"); Tingkat.SEDANG -> tl("Moderate drift", "Drift sedang"); Tingkat.PARAH -> tl("Severe drift", "Drift parah") }
    val saran get() = when (tingkat) {
        Tingkat.NORMAL -> tl("The stick is fine, no need to replace it.", "Analog masih bagus, tidak perlu diganti.")
        Tingkat.RINGAN -> tl("No need to replace it yet. Recalibrate the controller, or set a deadzone of about $deadzone% in the game.", "Belum perlu diganti. Kalibrasi ulang stiknya, atau atur deadzone di game sekitar $deadzone%.")
        Tingkat.SEDANG -> tl("Try recalibrating, and clean around the stick with contact cleaner. Meanwhile, set a deadzone of about $deadzone% in the game. If nothing changes, replace the stick.", "Coba kalibrasi dan bersihkan sela analog dengan contact cleaner. Sementara itu atur deadzone di game sekitar $deadzone%. Kalau tetap sama, ganti analognya.")
        Tingkat.PARAH -> tl("Replace the stick module. Pick one that fits your controller model; Hall effect and TMR types resist drift better. It usually needs soldering, so take it to a repair shop if you are not used to that.", "Sebaiknya ganti modul analognya. Pilih yang cocok dengan model stik; jenis Hall effect atau TMR lebih tahan drift. Penggantiannya perlu solder, jadi bawa ke tukang servis bila belum terbiasa.")
    }
}

class Drift {
    companion object { const val JEDA = 1.0; const val DIAM = 3.0; const val ULANG = 3 }
    private class Sumbu {
        var minX = 0f; var minY = 0f; var maksX = 0f; var maksY = 0f; var ada = false
        var pusat = 0f; var goyang = 0f; var didorong = false; var ax = 0f; var ay = 0f; var sejak = 0.0; var kembali = 0
        fun diam(x: Float, y: Float) {
            if (!ada) { minX = x; maksX = x; minY = y; maksY = y; ada = true }
            minX = minOf(minX, x); maksX = maxOf(maksX, x); minY = minOf(minY, y); maksY = maxOf(maksY, y)
            pusat = maxOf(pusat, hypot(x, y)); goyang = maxOf(maksX - minX, maksY - minY)
        }
        /** Setelah didorong penuh, posisi yang bertahan 0,35 detik di dekat tengah dianggap posisi lepas. */
        fun gerak(x: Float, y: Float, t: Double) {
            if (hypot(x, y) > .8f) didorong = true
            if (hypot(x - ax, y - ay) > .04f) { ax = x; ay = y; sejak = t }
            if (didorong && hypot(x, y) < .5f && t - sejak >= .35) { pusat = maxOf(pusat, hypot(x, y)); kembali++; didorong = false }
        }
    }
    var tahap = Tahap.LEPAS; private set
    private var mulai: Double? = null; private var kini = 0.0; private val s = listOf(Sumbu(), Sumbu())

    fun catat(k: Keadaan, t: Double) {
        val m = mulai ?: t.also { mulai = it }; kini = t
        for ((i, v) in listOf(k.lx to k.ly, k.rx to k.ry).withIndex()) when {
            tahap == Tahap.LEPAS && t - m >= JEDA -> s[i].diam(v.first, v.second)
            tahap == Tahap.GERAKKAN -> s[i].gerak(v.first, v.second, t)
        }
        if (tahap == Tahap.LEPAS && t - m >= JEDA + DIAM) { tahap = Tahap.GERAKKAN; s.forEach { it.sejak = t } }
        if (tahap == Tahap.GERAKKAN && s.all { it.kembali >= ULANG }) tahap = Tahap.SELESAI
    }
    val sisa get() = maxOf(0.0, JEDA + DIAM - (kini - (mulai ?: kini)))
    val kembali get() = s.map { minOf(it.kembali, ULANG) }
    val hasil get() = s.map { HasilDrift(it.pusat, it.goyang, it.kembali) }
    fun akhiri() { tahap = Tahap.SELESAI }
}

/** Jarak terjauh analog di tiap arah. */
class Kebundaran {
    companion object { const val SEKTOR = 48 }
    val kiri = FloatArray(SEKTOR); val kanan = FloatArray(SEKTOR)
    fun catat(k: Keadaan) { catat(kiri, k.lx, k.ly); catat(kanan, k.rx, k.ry) }
    private fun catat(s: FloatArray, x: Float, y: Float) {
        val r = hypot(x, y); if (r < .3f) return
        val a = (atan2(y, x) / (2 * PI) + 1) % 1; val i = (a * SEKTOR).toInt() % SEKTOR
        s[i] = maxOf(s[i], r)
    }
    /** Rata-rata selisih dari lingkaran sempurna, setelah semua arah pernah dilewati. */
    fun galat(s: FloatArray): Float? = if (s.any { it == 0f }) null else s.map { abs(it - 1) }.average().toFloat() * 100
}
