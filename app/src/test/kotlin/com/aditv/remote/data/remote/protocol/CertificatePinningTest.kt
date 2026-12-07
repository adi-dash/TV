package com.aditv.remote.data.remote.protocol

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.Security
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.util.Date
import javax.net.ssl.SSLHandshakeException

class CertificatePinningTest {

    private fun generateTestCert(commonName: String): X509Certificate {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(BouncyCastleProvider())
        }
        val gen = KeyPairGenerator.getInstance("RSA")
        gen.initialize(2048, SecureRandom())
        val pair = gen.generateKeyPair()
        val now = System.currentTimeMillis()
        val subject = X500Name("CN=$commonName")
        val builder = JcaX509v3CertificateBuilder(
            subject,
            BigInteger(64, SecureRandom()),
            Date(now - 60_000L),
            Date(now + 86_400_000L),
            subject,
            pair.public,
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA").build(pair.private)
        return JcaX509CertificateConverter().getCertificate(builder.build(signer))
    }

    @Test
    fun computeSha256Fingerprint_returns64HexCharsAndDiffersPerCert() {
        val certA = generateTestCert("TV-A")
        val certB = generateTestCert("TV-B")

        val fpA = ClientCertificateStore.computeSha256Fingerprint(certA)
        val fpB = ClientCertificateStore.computeSha256Fingerprint(certB)

        assertEquals(64, fpA.length)
        assertTrue(fpA.all { it in '0'..'9' || it in 'A'..'F' })
        assertNotEquals(fpA, fpB)
    }

    @Test
    fun verifyFingerprint_acceptsUnpinnedOrMatchingAndRejectsMismatch() {
        val fp = "A1B2C3D4E5F6".padEnd(64, '0')
        assertTrue(ClientCertificateStore.verifyFingerprint(null, fp))
        assertTrue(ClientCertificateStore.verifyFingerprint(fp, fp.lowercase()))
        assertFalse(ClientCertificateStore.verifyFingerprint(fp, "FFFF".padEnd(64, '1')))
        assertFalse(ClientCertificateStore.verifyFingerprint(fp, null))
    }

    @Test
    fun findCertificatePinMismatch_unwrapsNestedSslHandshakeException() {
        val mismatch = CertificatePinMismatchException("EXPECTED_PIN", "ACTUAL_PIN")
        val wrapped = SSLHandshakeException("Handshake failed").apply {
            initCause(mismatch)
        }
        val found = wrapped.findCertificatePinMismatch()
        assertNotNull(found)
        assertEquals("EXPECTED_PIN", found?.expectedFingerprint)
        assertEquals("ACTUAL_PIN", found?.actualFingerprint)
    }

    @Test
    fun fingerprintAndPairingSecretDigest_workEndToEndWithRsaCerts() {
        val clientCert = generateTestCert("ADI-Client")
        val serverCert = generateTestCert("ADI-TV-Server")

        val fp = ClientCertificateStore.computeSha256Fingerprint(serverCert)
        assertTrue(ClientCertificateStore.verifyFingerprint(fp, fp))
        assertFalse(
            ClientCertificateStore.verifyFingerprint(
                fp,
                ClientCertificateStore.computeSha256Fingerprint(clientCert),
            ),
        )

        val clientPub = clientCert.publicKey as RSAPublicKey
        val serverPub = serverCert.publicKey as RSAPublicKey
        val nonce = byteArrayOf(0x1F.toByte(), 0x8A.toByte())
        val expected = PairingSecretCrypto.computeDigest(clientPub, serverPub, nonce)
        val pin = "%02X%02X%02X".format(
            expected[0].toInt() and 0xFF,
            nonce[0].toInt() and 0xFF,
            nonce[1].toInt() and 0xFF,
        )

        val verified = PairingSecretCrypto.computeAndVerifySecret(clientPub, serverPub, pin)
        assertTrue(verified.isSuccess)
        assertEquals(32, verified.getOrThrow().size)
    }
}
