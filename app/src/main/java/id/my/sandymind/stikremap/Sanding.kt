package id.my.sandymind.stikremap

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Penyandingan Wireless debugging. Kode 6 angka hilang begitu halaman Setelan ditinggalkan,
 * jadi kodenya diketik di notifikasi.
 */
class SandingService : Service() {
    companion object {
        var pesan by mutableStateOf<String?>(null)
        var berjalan by mutableStateOf(false); private set
        fun mulai(c: Context) { pesan = null; ContextCompat.startForegroundService(c, Intent(c, SandingService::class.java)) }
    }
    private val utas = Handler(Looper.getMainLooper())
    @Volatile private var hidup = true
    @Volatile private var port = 0
    private val batas = Runnable { stopSelf() }

    override fun onBind(i: Intent?) = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val m = getSystemService(NotificationManager::class.java)
        m.createNotificationChannel(NotificationChannel("sanding", tl("Pairing", "Penyandingan"), NotificationManager.IMPORTANCE_HIGH))
        val kode = i?.let { RemoteInput.getResultsFromIntent(it) }?.getCharSequence("kode")?.filter(Char::isDigit)?.toString()
        ServiceCompat.startForeground(this, 2, if (kode != null) isi(tl("Pairing...", "Menyandingkan...")) else if (port > 0) isiKode() else isi(tl("Tap \"Pair device with pairing code\" in Wireless debugging.", "Ketuk \"Sambungkan perangkat dengan kode penghubung\" di Wireless debugging.")), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        if (kode != null) { sandingkan(kode); return START_NOT_STICKY }
        if (berjalan) return START_NOT_STICKY
        berjalan = true; utas.postDelayed(batas, 300_000)
        Thread {
            Pencari(this, "_adb-tls-pairing._tcp").use { c ->
                while (hidup) { val p = c.port(700) ?: continue; port = p; utas.post { if (hidup) m.notify(2, isiKode()) } }
            }
        }.start()
        return START_NOT_STICKY
    }

    private fun sandingkan(kode: String) = Thread {
        val h = runCatching { Adb.sandingkan(this, port, kode) }
        utas.post {
            if (h.isSuccess) { pesan = null; selesai(tl("Paired. Go back to StikRemap and press Start.", "Sudah tersanding. Kembali ke StikRemap lalu tekan Aktifkan.")) }
            else { pesan = tl("Pairing failed. Check the code and try again.", "Penyandingan gagal. Periksa kodenya lalu coba lagi.") + " (${h.exceptionOrNull()?.message})"; if (hidup) getSystemService(NotificationManager::class.java).notify(2, isiKode(pesan)) }
        }
    }.start()

    private fun selesai(t: String) {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        getSystemService(NotificationManager::class.java).notify(3, dasar(t).setAutoCancel(true).build()); stopSelf()
    }

    private fun dasar(t: String) = Notification.Builder(this, "sanding").setSmallIcon(android.R.drawable.ic_menu_manage).setContentTitle("StikRemap").setContentText(t).setStyle(Notification.BigTextStyle().bigText(t))
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
    private fun isi(t: String) = dasar(t).setOngoing(true).setOnlyAlertOnce(true).build()
    private fun isiKode(t: String? = null): Notification {
        val p = PendingIntent.getForegroundService(this, 3, Intent(this, SandingService::class.java), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val masuk = RemoteInput.Builder("kode").setLabel(tl("6-digit code", "Kode 6 angka")).build()
        return dasar(t ?: tl("Pairing screen found. Type the 6-digit code here.", "Layar penyandingan ditemukan. Ketik kode 6 angka di sini.")).setOngoing(true)
            .addAction(Notification.Action.Builder(null, tl("Enter code", "Masukkan kode"), p).addRemoteInput(masuk).build()).build()
    }

    override fun onDestroy() { hidup = false; berjalan = false; utas.removeCallbacks(batas); super.onDestroy() }
}
