package id.my.sandymind.stikremap

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class PembaruanTest {
    private val asal = "https://github.com/sandymind/stikremap-android/"
    private fun rilis(tag: String = "v0.10.0", url: String = "${asal}releases/download/v0.10.0/StikRemap.apk", digest: Any? = "sha256:" + "A".repeat(64)) =
        JSONObject().put("tag_name", tag).put("html_url", "https://jahat.example/").put("assets", org.json.JSONArray(listOf(JSONObject().put("name", "baca.txt"), JSONObject().put("name", "StikRemap.apk").put("browser_download_url", url).put("size", 5).put("digest", digest ?: JSONObject.NULL))))
    @Test fun urutanVersi() { assertTrue(Pembaruan.baru("v0.10.0", "0.9.9")); assertTrue(Pembaruan.baru("1.0", "0.9.9")); assertFalse(Pembaruan.baru("0.2.0", "0.2.0")); assertFalse(Pembaruan.baru("0.1.9", "0.2.0")); assertFalse(Pembaruan.baru("v1.0-beta", "0.2.0")) }
    @Test fun sah() { val r = Pembaruan.baca(rilis(), "0.2.0", asal)!!; assertEquals("0.10.0", r.versi); assertEquals("a".repeat(64), r.sha); assertEquals("${asal}releases/latest", r.halaman); assertNull(Pembaruan.baca(rilis(), "0.10.0", asal)) }
    @Test fun ditolak() { for (d in listOf(rilis(url = "https://jahat.example/a.apk"), rilis(digest = null), rilis(digest = "sha256:123"))) assertTrue(runCatching { Pembaruan.baca(d, "0.2.0", asal) }.isFailure) }
}
