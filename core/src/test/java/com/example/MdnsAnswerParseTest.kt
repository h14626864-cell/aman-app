package com.example

import com.example.adb.RawMdnsDiscovery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream

/**
 * The pairing port now comes from a hand-built mDNS query, so the answer parser is tested here on
 * packets built by hand: no phone, no network, but the same bytes a responder sends.
 */
class MdnsAnswerParseTest {

    private fun u16(out: ByteArrayOutputStream, v: Int) {
        out.write((v ushr 8) and 0xFF)
        out.write(v and 0xFF)
    }

    private fun name(out: ByteArrayOutputStream, value: String) {
        for (label in value.split('.')) {
            val bytes = label.toByteArray(Charsets.UTF_8)
            out.write(bytes.size)
            out.write(bytes)
        }
        out.write(0)
    }

    private fun header(out: ByteArrayOutputStream, answers: Int, additionals: Int = 0) {
        u16(out, 0)
        u16(out, 0x8400)
        u16(out, 1)
        u16(out, answers)
        u16(out, 0)
        u16(out, additionals)
        name(out, "_adb-tls-pairing._tcp.local")
        u16(out, 12)
        u16(out, 1)
    }

    @Test
    fun readsPairingPortFromSrvRecord() {
        val out = ByteArrayOutputStream()
        header(out, answers = 2)

        name(out, "_adb-tls-pairing._tcp.local")
        u16(out, 12); u16(out, 1); u16(out, 0); u16(out, 120)
        val ptrRdata = ByteArrayOutputStream().also { name(it, "adb-1a2b3c4d._adb-tls-pairing._tcp.local") }
        u16(out, ptrRdata.size())
        out.write(ptrRdata.toByteArray())

        name(out, "adb-1a2b3c4d._adb-tls-pairing._tcp.local")
        u16(out, 33); u16(out, 1); u16(out, 0); u16(out, 120)
        val srvRdata = ByteArrayOutputStream().also {
            u16(it, 0); u16(it, 0); u16(it, 41234)
            name(it, "Redmi.local")
        }
        u16(out, srvRdata.size())
        out.write(srvRdata.toByteArray())

        val bytes = out.toByteArray()
        assertEquals(41234, RawMdnsDiscovery.parseServicePort(bytes, bytes.size, "adb-tls-pairing"))
    }

    @Test
    fun readsPortWhenCompressionPointersAreUsed() {
        val out = ByteArrayOutputStream()
        header(out, answers = 1)
        out.write(0xC0); out.write(12)
        u16(out, 33); u16(out, 1); u16(out, 0); u16(out, 120)
        val srvRdata = ByteArrayOutputStream().also {
            u16(it, 0); u16(it, 0); u16(it, 37123)
            name(it, "Redmi.local")
        }
        u16(out, srvRdata.size())
        out.write(srvRdata.toByteArray())

        val bytes = out.toByteArray()
        assertEquals(37123, RawMdnsDiscovery.parseServicePort(bytes, bytes.size, "adb-tls-pairing"))
    }

    @Test
    fun ignoresAnswersForOtherServices() {
        val out = ByteArrayOutputStream()
        header(out, answers = 1)
        name(out, "adb-1a2b3c4d._adb-tls-connect._tcp.local")
        u16(out, 33); u16(out, 1); u16(out, 0); u16(out, 120)
        val srvRdata = ByteArrayOutputStream().also {
            u16(it, 0); u16(it, 0); u16(it, 5555)
            name(it, "Redmi.local")
        }
        u16(out, srvRdata.size())
        out.write(srvRdata.toByteArray())

        val bytes = out.toByteArray()
        assertNull(RawMdnsDiscovery.parseServicePort(bytes, bytes.size, "adb-tls-pairing"))
    }

    @Test
    fun returnsNullOnTruncatedPacket() {
        val bytes = byteArrayOf(0, 0, 0x84.toByte(), 0, 0, 1, 0, 1, 0, 0, 0, 0, 5, 97)
        assertNull(RawMdnsDiscovery.parseServicePort(bytes, bytes.size, "adb-tls-pairing"))
    }
}
