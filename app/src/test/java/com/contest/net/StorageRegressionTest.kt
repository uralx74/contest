package com.contest.net

import com.contest.net.data.*
import com.contest.net.network.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.*
import java.util.concurrent.TimeUnit

class StorageRegressionTest {
    @get:Rule val dir = TemporaryFolder()

    @Test fun deletedProfilesStayDeleted() {
        val file = File(dir.root, "profiles.json")
        assertTrue(ProfileFile(file).load().isNotEmpty())
        ProfileFile(file).save(emptyList())
        assertTrue(ProfileFile(file).load().isEmpty())
    }

    @Test fun corruptProfilesAreNotOverwritten() {
        val file = dir.newFile().apply { writeText("[bad") }
        assertThrows(IllegalStateException::class.java) { ProfileFile(file).load() }
        assertEquals("[bad", file.readText())
        assertEquals("[bad", File(file.path + ".damaged").readText())
    }

    @Test fun recoverProfilesUsesPreviousGoodRevision() {
        val file = File(dir.root, "backup.json")
        val store = ProfileFile(file)
        val profiles = store.load()
        store.save(emptyList())
        file.writeText("[bad")
        assertEquals(profiles, store.recover())
        assertEquals(profiles, store.load())
    }

    @Test fun localNetworkPermissionIsLimitedToLocalTargets() {
        listOf("192.168.0.1", "10.8.1.2", "fe80::1", "fd00::1", "router.local").forEach {
            assertTrue(it, HostValidator.isLocalTarget(it))
        }
        listOf("127.0.0.1", "::1", "8.8.8.8", "example.org").forEach {
            assertFalse(it, HostValidator.isLocalTarget(it))
        }
    }

    @Test fun writeFailureIsVisible() {
        val missing = ProfileFile(File(dir.root, "missing/profiles.json"))
        assertThrows(IOException::class.java) { missing.save(emptyList()) }
    }

    @Test fun ipv6MustBeCompleteOrLegitimatelyCompressed() {
        listOf(":", "1:2", "a:b:c", "1::2::3", "1:2:3:4:5:6:7:8::", ":::").forEach {
            assertFalse(it, HostValidator.isValid(it))
        }
        listOf("::", "::1", "1:2:3:4:5:6:7::", "1:2:3:4:5:6:7:8", "::ffff:192.0.2.1").forEach {
            assertTrue(it, HostValidator.isValid(it))
        }
    }

    @Test fun unlimitedRangeAndClipboardAreBounded() {
        assertEquals(3600, ProfileLimits.intervalRange(true, 60).last)
        assertEquals(90, ProfileLimits.intervalRange(false, 90).last)
        val out = LimitedText(10)
        out.append("1234567890")
        assertThrows(TextLimitReached::class.java) { out.append("x") }
    }

    private class Silent : Process() {
        @Volatile var killed = false
        override fun getInputStream(): InputStream = error("Must not read before completion")
        override fun getErrorStream(): InputStream = ByteArrayInputStream(byteArrayOf())
        override fun getOutputStream() = ByteArrayOutputStream()
        override fun waitFor(): Int = error("Unbounded wait")
        override fun waitFor(timeout: Long, unit: TimeUnit): Boolean {
            require(unit.toMillis(timeout) <= 1000)
            return false
        }
        override fun exitValue() = 0
        override fun destroy() { killed = true }
    }

    @Test fun bindingFailureNeverRetriesOnAnotherNetwork() = runBlocking {
        val calls = mutableListOf<List<String>>()
        val runner = SystemPingExecutor { command ->
            calls.add(command)
            object : Process() {
                override fun getInputStream() = "ping: SO_BINDTODEVICE: Operation not permitted".byteInputStream()
                override fun getErrorStream() = ByteArrayInputStream(byteArrayOf())
                override fun getOutputStream() = ByteArrayOutputStream()
                override fun waitFor() = 2
                override fun waitFor(timeout: Long, unit: TimeUnit) = true
                override fun exitValue() = 2
                override fun destroy() {}
            }
        }
        repeat(2) { assertTrue(runner.pingOnce("127.0.0.1", 1, "wlan0").bindingFailed) }
        assertEquals(2, calls.size)
        assertTrue(calls.all { it.contains("-I") && it.contains("wlan0") })
    }

    @Test fun silentProcessGetsKilledWithoutReadingStdout() = runBlocking {
        val process = Silent()
        val result = SystemPingExecutor { process }.pingOnce("127.0.0.1", 1)
        assertFalse(result.success)
        assertTrue(process.killed)
        assertEquals("Таймаут", result.errorReason)
    }
}
