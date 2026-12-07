package com.aditv.remote.data.remote.protocol

import com.aditv.remote.data.remote.protocol.PairingSecretCrypto.toUnsignedBytes
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey

class PairingSecretCryptoTest {

    @Test
    fun parseHexPin_validatesSixHexChars() {
        assertNull(PairingSecretCrypto.parseHexPin("12345"))
        assertNull(PairingSecretCrypto.parseHexPin("12345G"))
        assertArrayEquals(
            byteArrayOf(0xA1.toByte(), 0xB2.toByte(), 0xC3.toByte()),
            PairingSecretCrypto.parseHexPin("a1b2c3"),
        )
    }

    @Test
    fun toUnsignedBytes_stripsLeadingZeroSignByte() {
        val value = BigInteger(1, byteArrayOf(0xFF.toByte(), 0x01))
        // BigInteger.toByteArray() prefixes 0x00 for positive numbers whose MSB is 1.
        assertEquals(3, value.toByteArray().size)
        assertArrayEquals(byteArrayOf(0xFF.toByte(), 0x01), value.toUnsignedBytes())
    }

    @Test
    fun computeAndVerifySecret_acceptsMatchingPinAndRejectsMismatch() {
        val gen = KeyPairGenerator.getInstance("RSA")
        gen.initialize(2048)
        val clientPub = gen.generateKeyPair().public as RSAPublicKey
        val serverPub = gen.generateKeyPair().public as RSAPublicKey

        val nonce = byteArrayOf(0x4E.toByte(), 0x7A.toByte())
        val expectedDigest = PairingSecretCrypto.computeDigest(clientPub, serverPub, nonce)
        val matchingPin = "%02X%02X%02X".format(
            expectedDigest[0].toInt() and 0xFF,
            nonce[0].toInt() and 0xFF,
            nonce[1].toInt() and 0xFF,
        )

        val success = PairingSecretCrypto.computeAndVerifySecret(clientPub, serverPub, matchingPin)
        assertTrue(success.isSuccess)
        assertArrayEquals(expectedDigest, success.getOrThrow())

        val wrongFirstByte = ((expectedDigest[0].toInt() and 0xFF) xor 0xFF)
        val mismatchPin = "%02X%02X%02X".format(
            wrongFirstByte,
            nonce[0].toInt() and 0xFF,
            nonce[1].toInt() and 0xFF,
        )
        val failure = PairingSecretCrypto.computeAndVerifySecret(clientPub, serverPub, mismatchPin)
        assertTrue(failure.isFailure)
    }
}
