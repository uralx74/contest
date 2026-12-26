package com.contest.net

import com.contest.net.network.PingOutputParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PingOutputParserTest {

    @Test
    fun parsesStandardAndroidIputilsSuccess() {
        val output = """
            PING ya.ru (77.88.55.242) 56(84) bytes of data.
            64 bytes from 77.88.55.242: icmp_seq=1 ttl=56 time=18.4 ms

            --- ya.ru ping statistics ---
            1 packets transmitted, 1 received, 0% packet loss, time 0ms
            rtt min/avg/max/mdev = 18.412/18.412/18.412/0.000 ms
        """.trimIndent()

        val result = PingOutputParser.parse("ya.ru", exitCode = 0, output = output, elapsedFallbackMs = 25.0)
        assertTrue(result.success)
        assertEquals(18.4, result.rttMs!!, 0.01)
        assertNull(result.errorReason)
    }

    @Test
    fun parsesSubMillisecondReply() {
        val output = """
            64 bytes from 192.168.1.1: icmp_seq=1 ttl=64 time<1 ms
            1 packets transmitted, 1 packets received, 0% packet loss
        """.trimIndent()

        val result = PingOutputParser.parse("192.168.1.1", exitCode = 0, output = output, elapsedFallbackMs = 1.0)
        assertTrue(result.success)
        assertEquals(0.5, result.rttMs!!, 0.01)
    }

    @Test
    fun parsesTimeoutAsLoss() {
        val output = """
            PING 10.255.255.1 (10.255.255.1) 56(84) bytes of data.

            --- 10.255.255.1 ping statistics ---
            1 packets transmitted, 0 received, 100% packet loss, time 0ms
        """.trimIndent()

        val result = PingOutputParser.parse("10.255.255.1", exitCode = 1, output = output, elapsedFallbackMs = 2000.0)
        assertFalse(result.success)
        assertNull(result.rttMs)
        assertEquals("Таймаут", result.errorReason)
    }

    @Test
    fun classifiesDnsError() {
        val output = "ping: unknown host nonexistent.invalid"
        val result = PingOutputParser.parse("nonexistent.invalid", exitCode = 2, output = output, elapsedFallbackMs = 10.0)
        assertFalse(result.success)
        assertEquals("Ошибка DNS", result.errorReason)
    }

    @Test
    fun detectsInterfaceBindPermissionError() {
        val output = "ping: SO_BINDTODEVICE eth0: Operation not permitted"
        assertTrue(PingOutputParser.isInterfaceBindPermissionError(output))
    }
}
