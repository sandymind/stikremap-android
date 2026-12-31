package id.my.sandymind.stikremap

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import rikka.shizuku.Shizuku

data class Aturan(val dari: Set<Int> = emptySet(), val ke: Int = 0)

/** Format yang dibaca inti Rust; juga dipakai untuk menyimpan. */
fun keTeks(a: List<Aturan>) = a.filter { it.dari.isNotEmpty() }.joinToString(",") { r -> r.dari.sorted().joinToString("+") { "%x".format(it) } + "=" + "%x".format(r.ke) }
fun dariTeks(t: String) = t.split(',').mapNotNull { b ->
    runCatching { val (d, k) = b.split('='); Aturan(d.split('+').map { it.toInt(16) }.toSet(), k.toInt(16)) }.getOrNull()
}

const val SHIZUKU = "moe.shizuku.privileged.api"
enum class Izin { BELUM_TERPASANG, BELUM_JALAN, BELUM_DIIZINKAN, SIAP }

fun izinShizuku(c: Context): Izin = when {
    Shizuku.pingBinder() -> if (!Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) Izin.SIAP else Izin.BELUM_DIIZINKAN
    runCatching { c.packageManager.getPackageInfo(SHIZUKU, 0) }.isSuccess -> Izin.BELUM_JALAN
    else -> Izin.BELUM_TERPASANG
}

/**
 * Menjalankan program inti langsung dengan izin shell. UserService Shizuku tidak dipakai karena
 * gagal dimulai di sebagian Android 16 (NullPointerException di LoadedApk.makeApplication).
 * `newProcess` disembunyikan di API 13, tetapi server Shizuku tetap mendukungnya.
 */
private fun prosesShell(vararg perintah: String): Process {
    val m = Shizuku::class.java.getDeclaredMethod("newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
    m.isAccessible = true
    return m.invoke(null, perintah, null, null) as Process
}

/** Layanan latar depan, supaya pemindahan tetap aktif saat game dibuka. */
class RemapService : Service() {
    companion object {
        /** null = tidak aktif. Selain itu baris status dari program inti. */
        var status by mutableStateOf<String?>(null); private set
        var galat by mutableStateOf<String?>(null)
        fun mulai(c: Context, aturan: String, stik: Info) { galat = null; ContextCompat.startForegroundService(c, Intent(c, RemapService::class.java).putExtra("aturan", aturan).putExtra("sasaran", stik.sasaran).putExtra("nama", stik.nama)) }
        fun henti(c: Context) { c.stopService(Intent(c, RemapService::class.java)) }
    }

    private val utas = Handler(Looper.getMainLooper())
    private var proses: Process? = null
    private var aturan = ""; private var sasaran = ""; private var nama = ""
    private val terlambat = Runnable { gagal(tl("No response. Try again.", "Tidak ada respons. Coba lagi.")) }

    private fun jalankan() {
        utas.postDelayed(terlambat, 30_000)
        Thread {
            var pesan: String? = null
            runCatching {
                val p = sambung()
                utas.post { if (hidup) proses = p else tutup(p) }
                p.inputStream.bufferedReader().forEachLine { b -> if (b.startsWith("GAGAL")) pesan = b.removePrefix("GAGAL").trim() else utas.post { terima(b) } }
            }.onFailure { pesan = (it.cause ?: it).let { e -> e.message ?: e.toString() } }
            utas.post { if (hidup) gagal(pesan ?: tl("The helper stopped.", "Program inti berhenti.")) }
        }.start()
    }

    private fun sambung(): Process {
        val biner = "${applicationInfo.nativeLibraryDir}/libstikremap.so"
        val shizuku = izinShizuku(this) == Izin.SIAP
        if (Adb.tersanding(this)) runCatching { return Adb.jalankan(this, biner, "jalan", aturan, sasaran) }.onFailure { if (!shizuku) throw it }
        return prosesShell(biner, "jalan", aturan, sasaran)
    }

    private fun terima(b: String) {
        if (!hidup) return
        utas.removeCallbacks(terlambat); status = b
        getSystemService(NotificationManager::class.java).notify(1, notifikasi())
    }

    /** Menutup stdin membuat program inti melepas stik asli lalu selesai. */
    private fun tutup(p: Process) = Thread { runCatching { p.outputStream.close() }; Thread.sleep(1500); runCatching { p.destroy() } }.start()

    private var hidup = true
    private fun gagal(p: String?) { galat = tl("Could not remap: ", "Pemindahan gagal: ") + (p ?: "?"); stopSelf() }

    private fun notifikasi(): Notification {
        val buka = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val henti = PendingIntent.getService(this, 1, Intent(this, RemapService::class.java).setAction("henti"), PendingIntent.FLAG_IMMUTABLE)
        val teks = if (status?.startsWith("AKTIF") == true) tl("Buttons are remapped", "Tombol sedang dipindahkan") else tl("Waiting for the controller", "Menunggu stik tersambung")
        return Notification.Builder(this, "aktif").setSmallIcon(android.R.drawable.ic_menu_manage).setContentTitle(nama).setContentText(teks).setContentIntent(buka).setOngoing(true)
            .addAction(Notification.Action.Builder(null, tl("Stop", "Hentikan"), henti).build()).build()
    }

    override fun onBind(i: Intent?) = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (i == null || i.action == "henti") { stopSelf(); return START_NOT_STICKY }
        aturan = i.getStringExtra("aturan").orEmpty(); sasaran = i.getStringExtra("sasaran").orEmpty(); nama = i.getStringExtra("nama").orEmpty(); status = "MULAI"
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("aktif", tl("Remapping", "Pemindahan tombol"), NotificationManager.IMPORTANCE_LOW))
        ServiceCompat.startForeground(this, 1, notifikasi(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        jalankan()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        hidup = false; utas.removeCallbacks(terlambat)
        proses?.let(::tutup); proses = null; status = null
        super.onDestroy()
    }
}
