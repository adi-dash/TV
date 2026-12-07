package com.aditv.remote.data.remote.protocol

import com.aditv.remote.data.model.RemoteDirection
import com.aditv.remote.data.model.RemoteKeyCode
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * Zero-codegen manual Protobuf wire codec + length-delimited varint framing
 * for Android TV Remote Protocol v2 (pairing port 6467 & remote port 6466).
 */
object RemoteV2FrameCodec {

    private const val WIRE_VARINT = 0
    private const val WIRE_64BIT = 1
    private const val WIRE_LEN = 2
    private const val WIRE_32BIT = 5

    const val PAIRING_STATUS_OK = 200
    const val PAIRING_ENCODING_HEX = 3
    const val PAIRING_PIN_HEX_LENGTH = 6
    const val PAIRING_ROLE_INPUT = 1
    const val PROTOCOL_VERSION_2 = 2
    const val DEFAULT_ACTIVE_FEATURES = 622

    sealed interface ProtoValue {
        data class Varint(val value: Long) : ProtoValue
        data class Bytes(val value: ByteArray) : ProtoValue
    }

    data class PairingResponse(
        val status: Int,
        val serverName: String? = null,
        val hasRequestAck: Boolean = false,
        val hasOption: Boolean = false,
        val hasConfigAck: Boolean = false,
        val hasSecretAck: Boolean = false,
    )

    sealed interface RemoteIncoming {
        data class PingRequest(val val1: Int) : RemoteIncoming
        data class VolumeUpdate(
            val level: Int,
            val max: Int,
            val muted: Boolean,
        ) : RemoteIncoming
        data class ImeFocusUpdate(
            val active: Boolean,
            val imeCounter: Int,
            val fieldCounter: Int,
        ) : RemoteIncoming
        data object ConfigureAckOrOther : RemoteIncoming
    }

    fun encodeVarint(value: Int): ByteArray {
        val out = ByteArrayOutputStream(5)
        var v = value.toLong() and 0xFFFFFFFFL
        while ((v and 0x7FL.inv()) != 0L) {
            out.write(((v and 0x7FL) or 0x80L).toInt())
            v = v ushr 7
        }
        out.write(v.toInt())
        return out.toByteArray()
    }

    fun decodeVarint(input: InputStream): Int {
        var result = 0L
        var shift = 0
        while (shift < 35) {
            val b = input.read()
            if (b == -1) {
                throw EOFException("Unexpected EOF while reading varint")
            }
            result = result or ((b.toLong() and 0x7FL) shl shift)
            if ((b and 0x80) == 0) {
                return result.toInt()
            }
            shift += 7
        }
        throw IOException("Malformed varint exceeded 32-bit length")
    }

    fun writeFramedMessage(output: OutputStream, payload: ByteArray) {
        output.write(encodeVarint(payload.size))
        output.write(payload)
        output.flush()
    }

    fun readFramedMessage(input: InputStream, maxSize: Int = 65_536): ByteArray {
        val length = decodeVarint(input)
        if (length < 0 || length > maxSize) {
            throw IOException("Invalid Android TV v2 frame length: $length")
        }
        val buffer = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(buffer, offset, length - offset)
            if (read == -1) {
                throw EOFException("Unexpected EOF reading $length-byte payload")
            }
            offset += read
        }
        return buffer
    }

    // ---- Pairing Protocol (TLS Port 6467) ----

    fun buildPairingRequest(serviceName: String, clientName: String): ByteArray {
        val reqBody = ProtoWriter()
            .writeString(1, serviceName)
            .writeString(2, clientName)
            .toByteArray()
        return ProtoWriter()
            .writeVarint(1, PROTOCOL_VERSION_2)
            .writeVarint(2, PAIRING_STATUS_OK)
            .writeBytes(10, reqBody)
            .toByteArray()
    }

    fun buildPairingOptionHex6(): ByteArray {
        val encoding = ProtoWriter()
            .writeVarint(1, PAIRING_ENCODING_HEX)
            .writeVarint(2, PAIRING_PIN_HEX_LENGTH)
            .toByteArray()
        val option = ProtoWriter()
            .writeBytes(1, encoding)
            .writeVarint(3, PAIRING_ROLE_INPUT)
            .toByteArray()
        return ProtoWriter()
            .writeVarint(1, PROTOCOL_VERSION_2)
            .writeVarint(2, PAIRING_STATUS_OK)
            .writeBytes(20, option)
            .toByteArray()
    }

    fun buildPairingConfigurationHex6(): ByteArray {
        val encoding = ProtoWriter()
            .writeVarint(1, PAIRING_ENCODING_HEX)
            .writeVarint(2, PAIRING_PIN_HEX_LENGTH)
            .toByteArray()
        val config = ProtoWriter()
            .writeBytes(1, encoding)
            .writeVarint(2, PAIRING_ROLE_INPUT)
            .toByteArray()
        return ProtoWriter()
            .writeVarint(1, PROTOCOL_VERSION_2)
            .writeVarint(2, PAIRING_STATUS_OK)
            .writeBytes(30, config)
            .toByteArray()
    }

    fun buildPairingSecret(secretDigest: ByteArray): ByteArray {
        val secretMsg = ProtoWriter()
            .writeBytes(1, secretDigest)
            .toByteArray()
        return ProtoWriter()
            .writeVarint(1, PROTOCOL_VERSION_2)
            .writeVarint(2, PAIRING_STATUS_OK)
            .writeBytes(40, secretMsg)
            .toByteArray()
    }

    fun parsePairingResponse(payload: ByteArray): PairingResponse {
        val fields = readFields(payload)
        val status = (fields[2]?.firstOrNull() as? ProtoValue.Varint)?.value?.toInt() ?: 0
        val reqAckBytes = (fields[11]?.firstOrNull() as? ProtoValue.Bytes)?.value
        val serverName = reqAckBytes?.let { ack ->
            (readFields(ack)[1]?.firstOrNull() as? ProtoValue.Bytes)?.value?.decodeToString()
        }
        return PairingResponse(
            status = status,
            serverName = serverName,
            hasRequestAck = fields.containsKey(11),
            hasOption = fields.containsKey(20),
            hasConfigAck = fields.containsKey(31),
            hasSecretAck = fields.containsKey(41),
        )
    }

    // ---- Remote Control Protocol (TLS Port 6466) ----

    fun buildRemoteConfigure(
        model: String,
        vendor: String,
        packageName: String,
        appVersion: String,
    ): ByteArray {
        val deviceInfo = ProtoWriter()
            .writeString(1, model)
            .writeString(2, vendor)
            .writeVarint(3, 1)
            .writeString(4, "1")
            .writeString(5, packageName)
            .writeString(6, appVersion)
            .toByteArray()
        val configure = ProtoWriter()
            .writeVarint(1, DEFAULT_ACTIVE_FEATURES)
            .writeBytes(2, deviceInfo)
            .toByteArray()
        return ProtoWriter()
            .writeBytes(1, configure)
            .toByteArray()
    }

    fun buildRemoteSetActive(activeFeatures: Int = DEFAULT_ACTIVE_FEATURES): ByteArray {
        val setActive = ProtoWriter()
            .writeVarint(1, activeFeatures)
            .toByteArray()
        return ProtoWriter()
            .writeBytes(2, setActive)
            .toByteArray()
    }

    fun buildRemoteKeyInject(
        keyCode: RemoteKeyCode,
        direction: RemoteDirection,
    ): ByteArray {
        val inject = ProtoWriter()
            .writeVarint(1, keyCode.keyCode)
            .writeVarint(2, direction.protoValue)
            .toByteArray()
        return ProtoWriter()
            .writeBytes(10, inject)
            .toByteArray()
    }

    fun buildRemotePingResponse(val1: Int): ByteArray {
        val pingResponse = ProtoWriter()
            .writeVarint(1, val1)
            .toByteArray()
        return ProtoWriter()
            .writeBytes(9, pingResponse)
            .toByteArray()
    }

    fun buildRemoteImeBatchEdit(text: String, imeCounter: Int = 1, fieldCounter: Int = 1): ByteArray {
        val textFieldStatus = ProtoWriter()
            .writeVarint(1, 0)
            .writeVarint(2, 0)
            .writeString(3, text)
            .writeVarint(4, text.length)
            .writeVarint(5, text.length)
            .toByteArray()
        val editInfo = ProtoWriter()
            .writeVarint(1, 1)
            .writeBytes(2, textFieldStatus)
            .toByteArray()
        val batchEdit = ProtoWriter()
            .writeVarint(1, imeCounter)
            .writeVarint(2, fieldCounter)
            .writeBytes(3, editInfo)
            .toByteArray()
        return ProtoWriter()
            .writeBytes(21, batchEdit)
            .toByteArray()
    }

    /**
     * Encodes RemoteAppLinkLaunchRequest (outer RemoteMessage field 90, inner field 1 string app_link).
     */
    fun buildRemoteAppLinkLaunch(appLink: String): ByteArray {
        val request = ProtoWriter()
            .writeString(1, appLink)
            .toByteArray()
        return ProtoWriter()
            .writeBytes(90, request)
            .toByteArray()
    }

    fun parseRemoteIncoming(payload: ByteArray): RemoteIncoming {
        val fields = readFields(payload)
        val pingBytes = (fields[8]?.firstOrNull() as? ProtoValue.Bytes)?.value
        if (pingBytes != null) {
            val pingFields = readFields(pingBytes)
            val val1 = (pingFields[1]?.firstOrNull() as? ProtoValue.Varint)?.value?.toInt() ?: 0
            return RemoteIncoming.PingRequest(val1)
        }
        val imeShowBytes = (fields[22]?.firstOrNull() as? ProtoValue.Bytes)?.value
        if (imeShowBytes != null) {
            val imeFields = readFields(imeShowBytes)
            val statusBytes = (imeFields[2]?.firstOrNull() as? ProtoValue.Bytes)?.value
            val statusFields = statusBytes?.let(::readFields).orEmpty()
            val imeCounter = ((imeFields[1]?.firstOrNull() as? ProtoValue.Varint)?.value?.toInt() ?: 1).coerceAtLeast(1)
            val fieldCounter = ((statusFields[1]?.firstOrNull() as? ProtoValue.Varint)?.value?.toInt() ?: 1).coerceAtLeast(1)
            return RemoteIncoming.ImeFocusUpdate(
                active = true,
                imeCounter = imeCounter,
                fieldCounter = fieldCounter,
            )
        }
        val volumeBytes = (fields[50]?.firstOrNull() as? ProtoValue.Bytes)?.value
        if (volumeBytes != null) {
            val volFields = readFields(volumeBytes)
            val max = (volFields[6]?.firstOrNull() as? ProtoValue.Varint)?.value?.toInt() ?: 100
            val level = (volFields[7]?.firstOrNull() as? ProtoValue.Varint)?.value?.toInt() ?: 0
            val muted = ((volFields[8]?.firstOrNull() as? ProtoValue.Varint)?.value ?: 0L) != 0L
            return RemoteIncoming.VolumeUpdate(level = level, max = max, muted = muted)
        }
        return RemoteIncoming.ConfigureAckOrOther
    }

    // ---- Low-level Protobuf Wire Helpers ----

    fun readFields(bytes: ByteArray): Map<Int, List<ProtoValue>> {
        val result = linkedMapOf<Int, MutableList<ProtoValue>>()
        var index = 0
        while (index < bytes.size) {
            val (tag, nextIdx) = readVarintFromArray(bytes, index)
            index = nextIdx
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when (wireType) {
                WIRE_VARINT -> {
                    val (value, afterVarint) = readVarintFromArray(bytes, index)
                    index = afterVarint
                    result.getOrPut(fieldNumber) { mutableListOf() }.add(ProtoValue.Varint(value))
                }
                WIRE_LEN -> {
                    val (lenLong, afterLen) = readVarintFromArray(bytes, index)
                    val len = lenLong.toInt()
                    if (len < 0 || afterLen + len > bytes.size) {
                        throw IOException("Truncated length-delimited field $fieldNumber")
                    }
                    val slice = bytes.copyOfRange(afterLen, afterLen + len)
                    index = afterLen + len
                    result.getOrPut(fieldNumber) { mutableListOf() }.add(ProtoValue.Bytes(slice))
                }
                WIRE_64BIT -> {
                    if (index + 8 > bytes.size) throw IOException("Truncated 64-bit field")
                    index += 8
                }
                WIRE_32BIT -> {
                    if (index + 4 > bytes.size) throw IOException("Truncated 32-bit field")
                    index += 4
                }
                else -> throw IOException("Unsupported wire type $wireType")
            }
        }
        return result
    }

    private fun readVarintFromArray(bytes: ByteArray, startIndex: Int): Pair<Long, Int> {
        var result = 0L
        var shift = 0
        var idx = startIndex
        while (idx < bytes.size && shift < 64) {
            val b = bytes[idx].toInt() and 0xFF
            idx++
            result = result or ((b.toLong() and 0x7FL) shl shift)
            if ((b and 0x80) == 0) {
                return result to idx
            }
            shift += 7
        }
        throw IOException("Malformed varint in protobuf payload")
    }

    class ProtoWriter {
        private val buffer = ByteArrayOutputStream()

        fun writeVarint(fieldNumber: Int, value: Int): ProtoWriter {
            return writeVarintLong(fieldNumber, value.toLong() and 0xFFFFFFFFL)
        }

        private fun writeVarintLong(fieldNumber: Int, value: Long): ProtoWriter {
            val tag = (fieldNumber shl 3) or WIRE_VARINT
            writeRawVarint(tag.toLong())
            writeRawVarint(value)
            return this
        }

        fun writeBytes(fieldNumber: Int, value: ByteArray): ProtoWriter {
            val tag = (fieldNumber shl 3) or WIRE_LEN
            writeRawVarint(tag.toLong())
            writeRawVarint(value.size.toLong())
            buffer.write(value)
            return this
        }

        fun writeString(fieldNumber: Int, value: String): ProtoWriter {
            return writeBytes(fieldNumber, value.encodeToByteArray())
        }

        fun toByteArray(): ByteArray = buffer.toByteArray()

        private fun writeRawVarint(value: Long) {
            var v = value
            while ((v and 0x7FL.inv()) != 0L) {
                buffer.write(((v and 0x7FL) or 0x80L).toInt())
                v = v ushr 7
            }
            buffer.write(v.toInt())
        }
    }
}
