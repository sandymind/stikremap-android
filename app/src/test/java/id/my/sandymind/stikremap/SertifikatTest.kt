package id.my.sandymind.stikremap

import org.junit.Assert.*
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

class SertifikatTest {
    @Test fun sah() {
        val p = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val s = CertificateFactory.getInstance("X.509").generateCertificate(Adb.sertifikatSendiri(p).inputStream()) as X509Certificate
        s.verify(p.public); assertEquals("CN=StikRemap", s.subjectX500Principal.name); assertEquals(p.public, s.publicKey)
    }
}
