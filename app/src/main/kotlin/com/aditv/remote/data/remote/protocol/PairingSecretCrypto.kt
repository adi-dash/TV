package com.aditv.remote.data.remote.protocol

import java.math.BigInteger
import java.security.MessageDigest
import java.security.interfaces.RSAPublicKey

/**
 * Computes and verifies the 32-byte SHA-256 pairing secret required by
 * Android TV Remote Service v2 (Polo pairing over TLS port 6467).
 */
object PairingSecretCrypto {

    private val HEX_6_REGEX = Regex("^[0-9A-Fa-f]{6}$")

    fun parseHexPin(pin: String): ByteArray? {
        val normalized = pin.trim().uppercase()
        if (!HEX_6_REGEX.matches(normalized)) return null
        return ByteArray(3) { i ->
            val hi = normalized[i * 2].digitToInt(16)
            val lo = normalized[i * 2 + 1].digitToInt(16)
            ((hi shl 4) or lo).toByte()
        }
    }

    fun computeDigest(
        clientPublicKey: RSAPublicKey,
        serverPublicKey: RSAPublicKey,
        pinNonceSuffix: ByteArray,
    ): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(clientPublicKey.modulus.toUnsignedBytes())
        digest.update(clientPublicKey.publicExponent.toUnsignedBytes())
        digest.update(serverPublicKey.modulus.toUnsignedBytes())
        digest.update(serverPublicKey.publicExponent.toUnsignedBytes())
        digest.update(pinNonceSuffix)
        return digest.digest()
    }

    fun computeAndVerifySecret(
        clientPublicKey: RSAPublicKey,
        serverPublicKey: RSAPublicKey,
        pin: String,
    ): Result<ByteArray> {
        val pinBytes = parseHexPin(pin)
            ?: return Result.failure(IllegalArgumentException("Enter a valid 6-character hex PIN."))
        val nonceSuffix = pinBytes.copyOfRange(1, 3)
        val digest = computeDigest(clientPublicKey, serverPublicKey, nonceSuffix)
        if (digest[0] != pinBytes[0]) {
            return Result.failure(IllegalArgumentException("PIN mismatch. Check the code shown on your TV."))
        }
        return Result.success(digest)
    }

    /**
     * Converts a BigInteger to big-endian unsigned bytes without BigInteger's leading 0x00 sign byte.
     */
    fun BigInteger.toUnsignedBytes(): ByteArray {
        val signed = toByteArray()
        return if (signed.size > 1 && signed[0] == 0.toByte()) {
            signed.copyOfRange(1, signed.size)
        } else {
            signed
        }
    }
}
