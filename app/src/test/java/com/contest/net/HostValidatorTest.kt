package com.contest.net

import com.contest.net.network.HostValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HostValidatorTest {

    @Test
    fun acceptsValidIpv4Ipv6AndDns() {
        assertTrue(HostValidator.isValid("ya.ru"))
        assertTrue(HostValidator.isValid("8.8.8.8"))
        assertTrue(HostValidator.isValid("192.168.0.1"))
        assertTrue(HostValidator.isValid("sub.domain-1.example.com"))
        assertTrue(HostValidator.isValid("2001:4860:4860::8888"))
        assertTrue(HostValidator.isValid("https://ya.ru/search"))
    }

    @Test
    fun normalizesSchemeAndPath() {
        assertEquals("ya.ru", HostValidator.normalize("  https://ya.ru/path  "))
        assertEquals("2001:4860:4860::8888", HostValidator.normalize("[2001:4860:4860::8888]"))
    }

    @Test
    fun rejectsInvalidAndDangerousInputs() {
        assertFalse(HostValidator.isValid(""))
        assertFalse(HostValidator.isValid("-c 5 8.8.8.8"))
        assertFalse(HostValidator.isValid("ya.ru; rm -rf /"))
        assertFalse(HostValidator.isValid("999.999.999.999"))
        assertFalse(HostValidator.isValid("bad host name"))
    }
}
