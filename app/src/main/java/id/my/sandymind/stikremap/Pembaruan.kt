package id.my.sandymind.stikremap

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class Rilis(val versi: String, val halaman: String, val unduh: String, val sha: String, val ukuran: Long)

sealed interface Update {
    data object Mengecek : Update
    data object Terbaru : Update
    data object GagalCek : Update
    data class Ada(val r: Rilis, val galat: String? = null) : Update
    data class Mengunduh(val r: Rilis, val persen: Int) : Update
    data class Memasang(val r: Rilis) : Update
}

/** Update dari GitHub Releases. Sidik jari diperiksa di sini, tanda tangan APK diperiksa Android. */
object Pembaruan {
    var keadaan by mutableStateOf<Update>(Update.Mengecek)
    private val utas by lazy { Handler(Looper.getMainLooper()) }
    private var terakhir = 0L
    /** Sesi pemasangan yang sedang berlaku; kabar dari sesi lama diabaikan. */
    @Volatile var sesi = -1; private set

    fun baru(a: String, b: String): Boolean {
        fun angka(v: String): List<Int>? = v.removePrefix("v").split('.').map { it.toIntOrNull() }.let { l -> if (null in l) null else l.filterNotNull() }
        val x = angka(a) ?: return false; val y = angka(b) ?: return false
        for (i in 0 until maxOf(x.size, y.size)) { val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }; if (d != 0) return d > 0 }
        return false
    }

    /** null bila tidak ada yang lebih baru; melempar bila rilisnya tidak bisa dipercaya. */
    fun baca(d: JSONObject, kini: String, asal: String): Rilis? {
        val versi = d.getString("tag_name").removePrefix("v"); if (!baru(versi, kini)) return null
        val aset = d.getJSONArray("assets"); val a = (0 until aset.length()).map { aset.getJSONObject(it) }.first { it.getString("name").endsWith(".apk") }
        val unduh = a.getString("browser_download_url"); require(unduh.startsWith(asal)) { "url" }
        val sha = a.getString("digest"); require(Regex("sha256:[0-9a-fA-F]{64}").matches(sha)) { "digest" }
        val ukuran = a.getLong("size"); require(ukuran in 1..300_000_000) { "size" }
        return Rilis(versi, d.optString("html_url").takeIf { it.startsWith(asal) } ?: "${asal}releases/latest", unduh, sha.drop(7).lowercase(), ukuran)
    }

    private fun buka(u: String) = (URL(u).openConnection() as HttpURLConnection).apply { connectTimeout = 12_000; readTimeout = 20_000; setRequestProperty("User-Agent", "StikRemap/${BuildConfig.VERSION_NAME}") }

    /** Dipanggil saat dibuka dan berkala; paling sering tiap 12 jam kecuali diminta. */
    fun cek(paksa: Boolean = false) {
        val kini = System.currentTimeMillis()
        if (keadaan is Update.Mengunduh || keadaan is Update.Memasang || (!paksa && kini - terakhir < 12 * 3_600_000L)) return
        terakhir = kini; if (keadaan !is Update.Ada) keadaan = Update.Mengecek
        Thread {
            val h = runCatching { val c = buka(BuildConfig.RILIS_API); try { check(c.responseCode == 200); baca(JSONObject(c.inputStream.bufferedReader().readText()), BuildConfig.VERSION_NAME, BuildConfig.RILIS_ASAL) } finally { c.disconnect() } }
            utas.post { keadaan = if (h.isFailure) { terakhir = 0; Update.GagalCek } else h.getOrNull()?.let { Update.Ada(it) } ?: Update.Terbaru }
        }.start()
    }

    fun pasang(c: Context, r: Rilis) {
        val app = c.applicationContext; keadaan = Update.Mengunduh(r, 0)
        Thread {
            val f = File(app.cacheDir, "update.apk")
            val h = runCatching {
                unduh(r, f)
                utas.post { keadaan = Update.Memasang(r) }
                serahkan(app, f)
            }
            f.delete()
            h.onFailure { e -> gagal(r, e.message ?: e.toString()) }
        }.start()
    }

    fun gagal(r: Rilis, pesan: String?) { utas.post { keadaan = Update.Ada(r, pesan) } }

    private fun unduh(r: Rilis, f: File) {
        val c = buka(r.unduh); val md = MessageDigest.getInstance("SHA-256"); var total = 0L; var persen = 0
        try {
            check(c.responseCode == 200) { tl("Download failed", "Unduhan gagal") + " (${c.responseCode})" }
            c.inputStream.use { i -> f.outputStream().use { o ->
                val b = ByteArray(1 shl 16)
                while (true) {
                    val n = i.read(b); if (n < 0) break
                    total += n; check(total <= r.ukuran) { tl("The download has the wrong size.", "Ukuran unduhan tidak cocok.") }
                    md.update(b, 0, n); o.write(b, 0, n)
                    val p = (total * 100 / r.ukuran).toInt(); if (p != persen) { persen = p; utas.post { if (keadaan is Update.Mengunduh) keadaan = Update.Mengunduh(r, p) } }
                }
            } }
        } finally { c.disconnect() }
        check(total == r.ukuran && md.digest().joinToString("") { "%02x".format(it) } == r.sha) { tl("The download is damaged, so it was not installed.", "File unduhan rusak, jadi tidak dipasang.") }
    }

    private fun serahkan(c: Context, f: File) {
        val p = c.packageManager.packageInstaller
        val s = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(c.packageName); setSize(f.length())
            // Bila sebelumnya dipasang oleh StikRemap sendiri, Android 12+ boleh melewati konfirmasi.
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        // Sesi lama tertinggal bila dialog Android ditutup tanpa jawaban.
        sesi = -1; p.mySessions.forEach { runCatching { p.abandonSession(it.sessionId) } }
        val id = p.createSession(s); sesi = id
        p.openSession(id).use { x ->
            x.openWrite("StikRemap.apk", 0, f.length()).use { o -> f.inputStream().use { it.copyTo(o) }; x.fsync(o) }
            val i = Intent(c, HasilPasang::class.java).setPackage(c.packageName)
            x.commit(PendingIntent.getBroadcast(c, id, i, PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)).intentSender)
        }
    }

    /** Versi baru bila aplikasi dibuka pertama kali setelah diperbarui. */
    fun baruDiperbarui(c: Context): String? {
        val s = simpanan(c); val lama = s.getString("versi", null); val kini = BuildConfig.VERSION_NAME
        if (lama != kini) s.edit().putString("versi", kini).apply()
        return kini.takeIf { lama != null && baru(kini, lama) }
    }
}

class HasilPasang : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) != Pembaruan.sesi) return
        val r = (Pembaruan.keadaan as? Update.Memasang)?.r
        when (val s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION") val tanya = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                runCatching { c.startActivity(tanya.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { if (r != null) Pembaruan.gagal(r, it.message) }
            }
            PackageInstaller.STATUS_SUCCESS -> {}
            else -> if (r != null) Pembaruan.gagal(r, when (s) {
                PackageInstaller.STATUS_FAILURE_ABORTED -> tl("Installation was cancelled, or Android blocked it.", "Pemasangan dibatalkan atau diblokir Android.")
                PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> tl("This copy has a different signature. Uninstall it, then install the version from GitHub.", "Tanda tangan aplikasi ini berbeda. Copot dulu, lalu pasang versi dari GitHub.")
                else -> tl("Could not install", "Gagal memasang") + ": " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
            })
        }
    }
}

/** Android menutup aplikasi saat diperbarui dan melarangnya membuka diri, jadi dipakai notifikasi. */
class SesudahUpdate : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        muatBahasa(c); val m = c.getSystemService(NotificationManager::class.java)
        m.createNotificationChannel(NotificationChannel("update", tl("Updates", "Update"), NotificationManager.IMPORTANCE_DEFAULT))
        m.notify(4, Notification.Builder(c, "update").setSmallIcon(android.R.drawable.stat_sys_download_done).setContentTitle("StikRemap ${BuildConfig.VERSION_NAME}").setAutoCancel(true)
            .setContentText(tl("Update installed. Tap to open.", "Update terpasang. Ketuk untuk membuka."))
            .setContentIntent(PendingIntent.getActivity(c, 4, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).build())
    }
}
