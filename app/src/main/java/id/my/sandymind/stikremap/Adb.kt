package id.my.sandymind.stikremap

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.provider.Settings
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.math.BigInteger
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

private const val WIFI = "adb_wifi_enabled"

/** Izin shell dari HP ini sendiri lewat Wireless debugging, tanpa aplikasi lain. */
object Adb {
    val didukung = Build.VERSION.SDK_INT >= 30
    fun tersanding(c: Context) = didukung && simpanan(c).getBoolean("tersanding", false)
    fun aturTersanding(c: Context, v: Boolean) = simpanan(c).edit().putBoolean("tersanding", v).apply()

    private class Pengelola(kunci: PrivateKey, private val sertifikat: Certificate) : AbsAdbConnectionManager() {
        private val kunci = kunci
        init { api = Build.VERSION.SDK_INT; hostAddress = "127.0.0.1"; setTimeout(8, TimeUnit.SECONDS) }
        override fun getPrivateKey() = kunci
        override fun getCertificate() = sertifikat
        override fun getDeviceName() = "StikRemap"
    }

    @Synchronized private fun pengelola(c: Context): Pengelola {
        val fk = File(c.filesDir, "adb.key"); val fs = File(c.filesDir, "adb.crt")
        if (!fk.exists() || !fs.exists()) {
            val p = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            fs.writeBytes(sertifikatSendiri(p)); fk.writeBytes(p.private.encoded)
        }
        val kunci = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(fk.readBytes()))
        return Pengelola(kunci, CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(fs.readBytes())))
    }

    /** Menyandingkan dengan kode 6 angka, lalu meminta izin menyalakan Wireless debugging sendiri. */
    fun sandingkan(c: Context, port: Int, kode: String) {
        pengelola(c).use { it.pair("127.0.0.1", port, kode) }
        aturTersanding(c, true)
        runCatching { perintah(c, "pm grant --user ${android.os.Process.myUid() / 100000} ${c.packageName} ${Manifest.permission.WRITE_SECURE_SETTINGS}") }
    }

    fun bisaMenyalakan(c: Context) = c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED
    fun menyala(c: Context) = Settings.Global.getInt(c.contentResolver, WIFI, 0) == 1
    private fun adaWifi(c: Context) = c.getSystemService(ConnectivityManager::class.java).let { m -> @Suppress("DEPRECATION") m.allNetworks.any { m.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true } }

    /** Menjalankan satu perintah shell dan mengembalikan keluarannya. */
    private fun perintah(c: Context, p: String): String {
        val sebelumnya = menyala(c)
        if (!sebelumnya) {
            check(adaWifi(c)) { tl("Connect to Wi-Fi first, then press Start again.", "Sambungkan ke Wi-Fi dulu, lalu tekan Aktifkan lagi.") }
            check(bisaMenyalakan(c)) { tl("Turn on Wireless debugging in Developer options first.", "Nyalakan dulu Wireless debugging di Opsi pengembang.") }
            Settings.Global.putInt(c.contentResolver, WIFI, 1)
        }
        try {
            Pencari(c, "_adb-tls-connect._tcp").use { cari ->
                val batas = System.nanoTime() + 15_000_000_000; var galat: Throwable? = null
                while (System.nanoTime() < batas) {
                    val port = cari.port(1000) ?: continue
                    // Port lama kadang masih diumumkan sesaat setelah Wireless debugging dinyalakan ulang.
                    try {
                        pengelola(c).use { m -> check(m.connect("127.0.0.1", port)); return m.openStream("shell:$p").use { s -> s.openInputStream().bufferedReader().let { r -> runCatching { r.readText() }.getOrDefault("") } } }
                    } catch (e: Exception) {
                        if (e.javaClass.simpleName == "AdbPairingRequiredException") { aturTersanding(c, false); throw IllegalStateException(tl("Pairing was removed. Pair again.", "Penyandingan sudah dihapus. Sandingkan lagi.")) }
                        galat = e
                    }
                }
                throw IllegalStateException(tl("Wireless debugging did not answer.", "Wireless debugging tidak menjawab.") + (galat?.message?.let { " ($it)" } ?: ""))
            }
        } finally {
            // Tanpa USB debugging, mematikan Wireless debugging menghentikan adbd beserta program inti.
            val usb = Settings.Global.getInt(c.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
            if (!sebelumnya && usb && bisaMenyalakan(c)) Settings.Global.putInt(c.contentResolver, WIFI, 0)
        }
    }

    /** Program inti menyambung balik ke soket lokal, sehingga tidak bergantung lagi pada adb. */
    fun jalankan(c: Context, biner: String, vararg arg: String): Process {
        ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")).use { server ->
            val kode = BigInteger(128, SecureRandom()).toString(16); server.soTimeout = 5000
            val keluar = perintah(c, (listOf(biner, "lepas", "${server.localPort}", kode) + arg).joinToString(" ") { "'$it'" })
            repeat(4) {
                val s = try { server.accept() } catch (e: java.net.SocketTimeoutException) { throw IllegalStateException(keluar.trim().ifEmpty { tl("The helper did not start.", "Program inti tidak berjalan.") }) }
                // Aplikasi lain di HP bisa ikut menyambung; hanya yang tahu kodenya yang diterima.
                s.soTimeout = 2000
                val t = runCatching { barisPertama(s.getInputStream()) }.getOrNull()
                if (t == kode) { s.soTimeout = 0; return SoketProses(s) }
                s.close()
            }
            throw IllegalStateException(tl("The helper did not start.", "Program inti tidak berjalan."))
        }
    }

    private fun barisPertama(i: InputStream): String { val b = StringBuilder(); while (b.length < 64) { val x = i.read(); if (x < 0 || x == 10) break; b.append(x.toChar()) }; return b.toString() }

    private class SoketProses(private val s: Socket) : Process() {
        override fun getInputStream(): InputStream = s.getInputStream()
        override fun getErrorStream(): InputStream = ByteArrayInputStream(ByteArray(0))
        override fun getOutputStream(): OutputStream = object : OutputStream() {
            override fun write(b: Int) = s.getOutputStream().write(b)
            override fun close() = s.shutdownOutput()
        }
        override fun waitFor() = 0
        override fun exitValue() = 0
        override fun destroy() = s.close()
    }

    /** Sertifikat X.509 minimal; adbd hanya memeriksa kunci publiknya. */
    internal fun sertifikatSendiri(p: KeyPair): ByteArray {
        fun der(tag: Int, vararg isi: ByteArray): ByteArray {
            val b = isi.fold(ByteArray(0)) { a, x -> a + x }; val o = ByteArrayOutputStream(); o.write(tag)
            when { b.size < 128 -> o.write(b.size); b.size < 256 -> { o.write(0x81); o.write(b.size) }; else -> { o.write(0x82); o.write(b.size shr 8); o.write(b.size) } }
            o.write(b); return o.toByteArray()
        }
        val algo = der(0x30, der(0x06, byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 1, 1, 11)), der(0x05))
        val nama = der(0x30, der(0x31, der(0x30, der(0x06, byteArrayOf(0x55, 4, 3)), der(0x0C, "StikRemap".toByteArray()))))
        val masa = der(0x30, der(0x17, "250101000000Z".toByteArray()), der(0x17, "491231000000Z".toByteArray()))
        val isi = der(0x30, der(0xA0, der(0x02, byteArrayOf(2))), der(0x02, byteArrayOf(1)), algo, nama, masa, nama, p.public.encoded)
        val tanda = Signature.getInstance("SHA256withRSA").run { initSign(p.private); update(isi); sign() }
        return der(0x30, isi, algo, der(0x03, byteArrayOf(0), tanda))
    }
}

/** Mencari port adb yang diumumkan HP ini sendiri. Perangkat lain di jaringan yang sama diabaikan. */
class Pencari(c: Context, jenis: String) : AutoCloseable {
    private val nsd = c.getSystemService(NsdManager::class.java)
    private val temuan = LinkedBlockingQueue<NsdServiceInfo>()
    private val port = LinkedBlockingQueue<Int>()
    @Volatile private var hidup = true
    private val dengar = object : NsdManager.DiscoveryListener {
        override fun onServiceFound(s: NsdServiceInfo) { temuan.put(s) }
        override fun onServiceLost(s: NsdServiceInfo) {}
        override fun onDiscoveryStarted(t: String) {}
        override fun onDiscoveryStopped(t: String) {}
        override fun onStartDiscoveryFailed(t: String, k: Int) {}
        override fun onStopDiscoveryFailed(t: String, k: Int) {}
    }
    init {
        nsd.discoverServices(jenis, NsdManager.PROTOCOL_DNS_SD, dengar)
        Thread { while (hidup) { temuan.poll(500, TimeUnit.MILLISECONDS)?.let(::uraikan) } }.start()
    }
    /** Android lama hanya sanggup menguraikan satu layanan pada satu waktu. */
    @Suppress("DEPRECATION")
    private fun uraikan(s: NsdServiceInfo) {
        val selesai = LinkedBlockingQueue<Boolean>()
        runCatching {
            nsd.resolveService(s, object : NsdManager.ResolveListener {
                override fun onResolveFailed(i: NsdServiceInfo, k: Int) { selesai.put(false) }
                override fun onServiceResolved(i: NsdServiceInfo) { if (milikSendiri(i.host)) port.put(i.port); selesai.put(true) }
            })
        }.onFailure { selesai.put(false) }
        if (selesai.poll(3, TimeUnit.SECONDS) == false && hidup) { Thread.sleep(300); temuan.put(s) }
    }
    private fun milikSendiri(a: InetAddress?) = a != null && runCatching { NetworkInterface.getNetworkInterfaces().toList().any { n -> n.inetAddresses.toList().any { it.hostAddress?.substringBefore('%') == a.hostAddress?.substringBefore('%') } } }.getOrDefault(false)
    fun port(ms: Long): Int? = port.poll(ms, TimeUnit.MILLISECONDS)
    override fun close() { hidup = false; runCatching { nsd.stopServiceDiscovery(dengar) } }
}
