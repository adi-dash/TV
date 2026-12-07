package com.aditv.remote.data.remote.protocol

import com.aditv.remote.data.model.AppShortcut
import com.aditv.remote.data.model.RemoteDirection
import com.aditv.remote.data.model.RemoteKeyCode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class RemoteV2FrameCodecTest {

    @Test
    fun varintRoundTrip_handlesSingleAndMultiByteValues() {
        val values = listOf(0, 1, 127, 128, 300, 16384, 65535)
        for (value in values) {
            val encoded = RemoteV2FrameCodec.encodeVarint(value)
            val decoded = RemoteV2FrameCodec.decodeVarint(ByteArrayInputStream(encoded))
            assertEquals("Mismatch for $value", value, decoded)
        }
    }

    @Test
    fun framedMessageRoundTrip_preservesPayload() {
        val payload = RemoteV2FrameCodec.buildPairingRequest("com.aditv.remote", "Pixel 9")
        val out = ByteArrayOutputStream()
        RemoteV2FrameCodec.writeFramedMessage(out, payload)

        val decoded = RemoteV2FrameCodec.readFramedMessage(ByteArrayInputStream(out.toByteArray()))
        assertArrayEquals(payload, decoded)
    }

    @Test
    fun buildRemoteKeyInject_encodesExpectedKeyCodeAndDirection() {
        val keys = listOf(
            RemoteKeyCode.DPAD_CENTER to 23,
            RemoteKeyCode.SEARCH to 84,
            RemoteKeyCode.VOICE_ASSIST to 231,
        )
        for ((key, expectedCode) in keys) {
            val bytes = RemoteV2FrameCodec.buildRemoteKeyInject(
                keyCode = key,
                direction = RemoteDirection.SHORT,
            )
            val topFields = RemoteV2FrameCodec.readFields(bytes)
            val injectBytes = (topFields[10]?.single() as RemoteV2FrameCodec.ProtoValue.Bytes).value
            val injectFields = RemoteV2FrameCodec.readFields(injectBytes)

            val keyCode = (injectFields[1]?.single() as RemoteV2FrameCodec.ProtoValue.Varint).value.toInt()
            val direction = (injectFields[2]?.single() as RemoteV2FrameCodec.ProtoValue.Varint).value.toInt()

            assertEquals(expectedCode, keyCode)
            assertEquals(RemoteDirection.SHORT.protoValue, direction)
        }
    }

    @Test
    fun parsePairingResponse_extractsAckAndStatus() {
        val ackBody = RemoteV2FrameCodec.ProtoWriter()
            .writeString(1, "Living Room Bravia")
            .toByteArray()
        val frame = RemoteV2FrameCodec.ProtoWriter()
            .writeVarint(1, 2)
            .writeVarint(2, 200)
            .writeBytes(11, ackBody)
            .toByteArray()

        val parsed = RemoteV2FrameCodec.parsePairingResponse(frame)
        assertEquals(200, parsed.status)
        assertTrue(parsed.hasRequestAck)
        assertEquals("Living Room Bravia", parsed.serverName)
    }

    @Test
    fun parseRemoteIncoming_extractsPingVolumeAndImeFocus() {
        val pingBody = RemoteV2FrameCodec.ProtoWriter().writeVarint(1, 42).toByteArray()
        val pingFrame = RemoteV2FrameCodec.ProtoWriter().writeBytes(8, pingBody).toByteArray()
        val ping = RemoteV2FrameCodec.parseRemoteIncoming(pingFrame)
        assertEquals(RemoteV2FrameCodec.RemoteIncoming.PingRequest(42), ping)

        val volBody = RemoteV2FrameCodec.ProtoWriter()
            .writeVarint(6, 100)
            .writeVarint(7, 28)
            .writeVarint(8, 1)
            .toByteArray()
        val volFrame = RemoteV2FrameCodec.ProtoWriter().writeBytes(50, volBody).toByteArray()
        val vol = RemoteV2FrameCodec.parseRemoteIncoming(volFrame)
        assertEquals(
            RemoteV2FrameCodec.RemoteIncoming.VolumeUpdate(level = 28, max = 100, muted = true),
            vol,
        )

        val imeStatus = RemoteV2FrameCodec.ProtoWriter().writeVarint(1, 3).toByteArray()
        val imeShow = RemoteV2FrameCodec.ProtoWriter()
            .writeVarint(1, 7)
            .writeBytes(2, imeStatus)
            .toByteArray()
        val imeFrame = RemoteV2FrameCodec.ProtoWriter().writeBytes(22, imeShow).toByteArray()
        val ime = RemoteV2FrameCodec.parseRemoteIncoming(imeFrame)
        assertEquals(
            RemoteV2FrameCodec.RemoteIncoming.ImeFocusUpdate(active = true, imeCounter = 7, fieldCounter = 3),
            ime,
        )
    }

    @Test
    fun buildRemoteAppLinkLaunch_andNormalizeUri_encodeExpectedField90() {
        assertEquals(
            "market://launch?id=com.google.android.youtube.tv",
            AppShortcut.normalizeAppLaunchUri(" com.google.android.youtube.tv "),
        )
        assertEquals(
            "https://www.netflix.com",
            AppShortcut.normalizeAppLaunchUri("https://www.netflix.com"),
        )
        assertEquals(
            "market://launch?id=com.plexapp.android",
            AppShortcut.normalizeAppLaunchUri("market://launch?id=com.plexapp.android"),
        )

        val link = AppShortcut.normalizeAppLaunchUri("com.plexapp.android")
        val frame = RemoteV2FrameCodec.buildRemoteAppLinkLaunch(link)
        val outer = RemoteV2FrameCodec.readFields(frame)
        val innerBytes = (outer[90]?.single() as RemoteV2FrameCodec.ProtoValue.Bytes).value
        val inner = RemoteV2FrameCodec.readFields(innerBytes)
        val encodedLink = (inner[1]?.single() as RemoteV2FrameCodec.ProtoValue.Bytes).value.decodeToString()
        assertEquals("market://launch?id=com.plexapp.android", encodedLink)
    }

    @Test
    fun buildRemoteImeBatchEdit_encodesCountersTextAndSelectionOffsets() {
        val frame = RemoteV2FrameCodec.buildRemoteImeBatchEdit(
            text = "Interstellar",
            imeCounter = 4,
            fieldCounter = 2,
        )
        val outer = RemoteV2FrameCodec.readFields(frame)
        val batchBytes = (outer[21]?.single() as RemoteV2FrameCodec.ProtoValue.Bytes).value
        val batchFields = RemoteV2FrameCodec.readFields(batchBytes)

        assertEquals(4L, (batchFields[1]?.single() as RemoteV2FrameCodec.ProtoValue.Varint).value)
        assertEquals(2L, (batchFields[2]?.single() as RemoteV2FrameCodec.ProtoValue.Varint).value)

        val editInfoBytes = (batchFields[3]?.single() as RemoteV2FrameCodec.ProtoValue.Bytes).value
        val editInfoFields = RemoteV2FrameCodec.readFields(editInfoBytes)
        val statusBytes = (editInfoFields[2]?.single() as RemoteV2FrameCodec.ProtoValue.Bytes).value
        val statusFields = RemoteV2FrameCodec.readFields(statusBytes)

        val text = (statusFields[3]?.single() as RemoteV2FrameCodec.ProtoValue.Bytes).value.decodeToString()
        val selStart = (statusFields[4]?.single() as RemoteV2FrameCodec.ProtoValue.Varint).value.toInt()
        val selEnd = (statusFields[5]?.single() as RemoteV2FrameCodec.ProtoValue.Varint).value.toInt()

        assertEquals("Interstellar", text)
        assertEquals(12, selStart)
        assertEquals(12, selEnd)
    }
}
