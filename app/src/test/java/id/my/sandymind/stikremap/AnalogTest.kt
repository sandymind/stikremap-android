package id.my.sandymind.stikremap

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class AnalogTest {
    private fun jalankan(lepas: Float, goyang: Float, balik: Float): Drift {
        val d = Drift(); var t = 0.0; var n = 0
        while (d.tahap == Tahap.LEPAS) { n++; d.catat(Keadaan(lx = lepas + if (n % 2 == 0) goyang else 0f), t); t += .016 }
        repeat(Drift.ULANG) { repeat(20) { d.catat(Keadaan(lx = 1f, rx = 1f), t); t += .016 }; repeat(40) { d.catat(Keadaan(lx = balik, rx = .01f), t); t += .016 } }
        return d
    }
    @Test fun bagus() { val d = jalankan(.02f, .01f, .03f); assertEquals(Tahap.SELESAI, d.tahap); assertTrue(d.hasil.all { it.tingkat == Tingkat.NORMAL }) }
    @Test fun driftSaatDiam() = assertEquals(listOf(Tingkat.PARAH, Tingkat.NORMAL), jalankan(.3f, 0f, .3f).hasil.map { it.tingkat })
    @Test fun driftSaatKembali() { val h = jalankan(0f, 0f, .2f).hasil[0]; assertEquals(Tingkat.SEDANG, h.tingkat); assertEquals(25, h.deadzone) }
    @Test fun bergetar() = assertEquals(Tingkat.SEDANG, jalankan(0f, .12f, 0f).hasil[0].tingkat)
    @Test fun kebundaran() {
        val k = Kebundaran(); for (i in 0 until 720) { val a = Math.toRadians(i / 2.0); k.catat(Keadaan(lx = (cos(a) * .9).toFloat(), ly = (sin(a) * .9).toFloat())) }
        assertEquals(10f, k.galat(k.kiri)!!, .2f); assertNull(k.galat(k.kanan))
    }
    @Test fun aturanJadiTeks() { assertEquals("13d=136,130+131=0", keTeks(listOf(Aturan(setOf(0x13d), 0x136), Aturan(setOf(0x131, 0x130), 0), Aturan(emptySet(), 0x130)))); assertEquals(listOf(Aturan(setOf(0x13d), 0x136)), dariTeks("13d=136,rusak")) }
    @Test fun pelatukPenuh() { val lt = TOMBOL.first { it.nama == "LT" }; assertEquals(1f, Keadaan(tekan = setOf(0x138)).nilai(lt)); assertEquals(.5f, Keadaan(tekan = setOf(0x138), lt = .5f).nilai(lt)) }
}
