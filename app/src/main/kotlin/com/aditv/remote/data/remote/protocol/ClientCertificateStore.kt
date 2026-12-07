package com.aditv.remote.data.remote.protocol

import android.content.Context
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Security
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.util.Date
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

class CertificatePinMismatchException(
    val expectedFingerprint: String,
    val actualFingerprint: String,
) : CertificateException(
    "TV certificate fingerprint mismatch (expected=${expectedFingerprint.take(12)}…, actual=${actualFingerprint.take(12)}…)",
)

fun Throwable.findCertificatePinMismatch(): CertificatePinMismatchException? {
    var cursor: Throwable? = this
    var depth = 0
    while (cursor != null && depth < 16) {
        if (cursor is CertificatePinMismatchException) return cursor
        cursor = cursor.cause
        depth++
    }
    return null
}

/**
 * Generates and persists the client RSA-2048 X.509 certificate used by Android TV Remote v2
 * mutual TLS sockets on pairing (6467) and remote control (6466) ports, and verifies
 * per-host SHA-256 server certificate pins.
 */
class ClientCertificateStore(private val context: Context) {

    private val lock = Any()
    private val keyStoreFile: File
        get() = File(context.filesDir, KEYSTORE_FILE_NAME)

    data class TlsSessionConfig(
        val sslContext: SSLContext,
        val clientPublicKey: RSAPublicKey,
        val getServerPublicKey: () -> RSAPublicKey?,
        val getServerCertFingerprint: () -> String?,
    )

    fun createTlsSessionConfig(expectedServerFingerprint: String? = null): TlsSessionConfig {
        val keyStore = getOrCreateKeyStore()
        val cert = keyStore.getCertificate(KEY_ALIAS) as X509Certificate
        val clientPubKey = cert.publicKey as RSAPublicKey

        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        kmf.init(keyStore, KEYSTORE_PASSWORD)

        var capturedServerKey: RSAPublicKey? = null
        var capturedServerFingerprint: String? = null

        val pinningTrustManager = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                val leaf = chain?.firstOrNull()
                capturedServerKey = leaf?.publicKey as? RSAPublicKey
                val actualFingerprint = leaf?.let(::computeSha256Fingerprint)
                capturedServerFingerprint = actualFingerprint
                if (!verifyFingerprint(expectedServerFingerprint, actualFingerprint)) {
                    throw CertificatePinMismatchException(
                        expectedFingerprint = expectedServerFingerprint.orEmpty(),
                        actualFingerprint = actualFingerprint ?: "MISSING",
                    )
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }

        val sslContext = SSLContext.getInstance("TLS")
        sslContext.init(kmf.keyManagers, arrayOf<TrustManager>(pinningTrustManager), SecureRandom())

        return TlsSessionConfig(
            sslContext = sslContext,
            clientPublicKey = clientPubKey,
            getServerPublicKey = { capturedServerKey },
            getServerCertFingerprint = { capturedServerFingerprint },
        )
    }

    private fun getOrCreateKeyStore(): KeyStore = synchronized(lock) {
        val keyStore = KeyStore.getInstance("PKCS12")
        if (keyStoreFile.exists()) {
            runCatching {
                keyStoreFile.inputStream().use { input ->
                    keyStore.load(input, KEYSTORE_PASSWORD)
                }
                if (keyStore.containsAlias(KEY_ALIAS)) {
                    return@synchronized keyStore
                }
            }
        }

        ensureBouncyCastleRegistered()
        val keyPairGenerator = KeyPairGenerator.getInstance("RSA")
        keyPairGenerator.initialize(2048, SecureRandom())
        val keyPair = keyPairGenerator.generateKeyPair()

        val now = System.currentTimeMillis()
        val notBefore = Date(now - 86_400_000L)
        val notAfter = Date(now + 10L * 365L * 86_400_000L)
        val subject = X500Name("CN=ADI TV Remote, O=ADITV, C=US")
        val serial = BigInteger(64, SecureRandom())

        val certBuilder = JcaX509v3CertificateBuilder(
            subject,
            serial,
            notBefore,
            notAfter,
            subject,
            keyPair.public,
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA").build(keyPair.private)
        val certificate = JcaX509CertificateConverter().getCertificate(certBuilder.build(signer))

        keyStore.load(null, null)
        keyStore.setKeyEntry(
            KEY_ALIAS,
            keyPair.private,
            KEYSTORE_PASSWORD,
            arrayOf(certificate),
        )
        keyStoreFile.outputStream().use { output ->
            keyStore.store(output, KEYSTORE_PASSWORD)
        }
        keyStore
    }

    private fun ensureBouncyCastleRegistered() {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(BouncyCastleProvider())
        }
    }

    companion object {
        private const val KEYSTORE_FILE_NAME = "aditv_client.p12"
        private const val KEY_ALIAS = "aditv_remote_client"
        private val KEYSTORE_PASSWORD = "aditv_local_keystore".toCharArray()

        fun computeSha256Fingerprint(cert: X509Certificate): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
            return digest.joinToString(separator = "") { b ->
                "%02X".format(b.toInt() and 0xFF)
            }
        }

        fun verifyFingerprint(expected: String?, actual: String?): Boolean {
            if (expected.isNullOrBlank()) return true
            if (actual.isNullOrBlank()) return false
            return expected.equals(actual, ignoreCase = true)
        }
    }
}
