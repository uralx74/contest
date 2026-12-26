package com.contest.net.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import java.io.File

data class PingProbeResult(
    val host: String,
    val success: Boolean,
    val rttMs: Double?,
    val errorReason: String? = null,
    val bindingFailed: Boolean = false
)

object PingOutputParser {

    // Matches: time=18.4 ms, time=0.412 ms, time=18 ms, time<1 ms, time<0.1 ms
    private val rttLineRegex = Regex("""time\s*([=<])\s*([0-9]+(?:\.[0-9]+)?)\s*ms""", RegexOption.IGNORE_CASE)

    // Matches summary: rtt min/avg/max/mdev = 14.2/14.2/14.2/0.0 ms
    // or round-trip min/avg/max = 12.1/12.1/12.1 ms
    private val summaryAvgRegex = Regex(
        """(?:rtt|round-trip)\s+min/avg/max(?:/[a-z]+)?\s*=\s*[0-9.]+/([0-9.]+)/[0-9.]+""",
        RegexOption.IGNORE_CASE
    )

    // Matches: 1 packets transmitted, 1 received  OR  1 packets transmitted, 1 packets received
    private val receivedCountRegex = Regex(
        """(\d+)\s+(?:packets\s+)?received""",
        RegexOption.IGNORE_CASE
    )

    fun parse(
        host: String,
        exitCode: Int,
        output: String,
        elapsedFallbackMs: Double
    ): PingProbeResult {
        val rttMatch = rttLineRegex.find(output)
        val parsedRtt: Double? = when {
            rttMatch != null -> {
                val op = rttMatch.groupValues[1]
                val num = rttMatch.groupValues[2].toDoubleOrNull()
                if (op == "<" && num != null) (num / 2.0).coerceAtLeast(0.1) else num
            }
            else -> summaryAvgRegex.find(output)?.groupValues?.get(1)?.toDoubleOrNull()
        }

        val receivedCount = receivedCountRegex.find(output)?.groupValues?.get(1)?.toIntOrNull()
        val isSuccess = when {
            receivedCount != null -> receivedCount > 0
            exitCode == 0 && (parsedRtt != null || output.contains("bytes from", ignoreCase = true)) -> true
            exitCode == 0 && output.isNotBlank() && !output.contains("100% packet loss", ignoreCase = true) -> true
            else -> false
        }

        return if (isSuccess) {
            PingProbeResult(
                host = host,
                success = true,
                rttMs = parsedRtt ?: elapsedFallbackMs
            )
        } else {
            PingProbeResult(
                host = host,
                success = false,
                rttMs = null,
                errorReason = classifyError(output)
            )
        }
    }

    fun isInterfaceBindPermissionError(output: String): Boolean {
        val lower = output.lowercase()
        return lower.contains("operation not permitted") ||
            lower.contains("so_bindtodevice") ||
            lower.contains("permission denied") ||
            lower.contains("bind to device")
    }

    fun classifyError(output: String): String {
        val lower = output.lowercase()
        return when {
            lower.contains("unknown host") ||
                lower.contains("bad address") ||
                lower.contains("temporary failure in name resolution") ||
                lower.contains("name or service not known") -> "Ошибка DNS"
            lower.contains("network is unreachable") -> "Сеть недоступна"
            lower.contains("host unreachable") ||
                lower.contains("destination host unreachable") -> "Узел недоступен"
            lower.contains("message too long") ||
                lower.contains("frag needed") -> "Превышен MTU"
            lower.contains("operation not permitted") ||
                lower.contains("permission denied") -> "Нет доступа к ICMP"
            else -> "Таймаут"
        }
    }
}

interface PingRunner {
    suspend fun pingOnce(
        host: String,
        timeoutSeconds: Int,
        interfaceName: String? = null,
        packetSizeBytes: Int = 56
    ): PingProbeResult
}

/**
 * Executes the native Android /system/bin/ping (or ping6 for IPv6) command,
 * supporting custom payload sizes (`-s`) and interface pinning (`-I`).
 */
class SystemPingExecutor(
    private val startProcess: (List<String>) -> Process = { ProcessBuilder(it).redirectErrorStream(true).start() }
) : PingRunner {

    private val pingBinary: String by lazy {
        when {
            File("/system/bin/ping").canExecute() -> "/system/bin/ping"
            File("/bin/ping").canExecute() -> "/bin/ping"
            else -> "ping"
        }
    }

    private val ping6Binary: String by lazy {
        when {
            File("/system/bin/ping6").canExecute() -> "/system/bin/ping6"
            File("/bin/ping6").canExecute() -> "/bin/ping6"
            else -> pingBinary
        }
    }

    override suspend fun pingOnce(
        host: String,
        timeoutSeconds: Int,
        interfaceName: String?,
        packetSizeBytes: Int
    ): PingProbeResult = withContext(Dispatchers.IO) {
        val cleanHost = HostValidator.normalize(host)
        if (!HostValidator.isValid(cleanHost)) {
            return@withContext PingProbeResult(
                host = host,
                success = false,
                rttMs = null,
                errorReason = "Некорректный адрес"
            )
        }

        val timeout = timeoutSeconds.coerceIn(1, 10)
        val size = packetSizeBytes.coerceIn(8, 8192)
        if (interfaceName != null && !interfaceName.matches(Regex("^[a-zA-Z0-9._:-]+$"))) {
            return@withContext PingProbeResult(cleanHost, false, null, "Некорректный интерфейс", true)
        }
        executeBinary(cleanHost, timeout, interfaceName, size)
    }

    private suspend fun executeBinary(
        host: String,
        timeoutSeconds: Int,
        interfaceName: String?,
        packetSizeBytes: Int
    ): PingProbeResult {
        val binary = if (HostValidator.isIpv6(host)) ping6Binary else pingBinary
        val cmd = buildList {
            add(binary)
            add("-c")
            add("1")
            add("-W")
            add(timeoutSeconds.toString())
            if (packetSizeBytes != 56) {
                add("-s")
                add(packetSizeBytes.toString())
            }
            if (!interfaceName.isNullOrBlank() && interfaceName.matches(Regex("^[a-zA-Z0-9._:-]+$"))) {
                add("-I")
                add(interfaceName)
            }
            add(host)
        }

        val startNs = System.nanoTime()
        return suspendCancellableCoroutine { cont ->
            // waitFor(timeout) remains independent of stdout, including a silent or blocked child.
            Dispatchers.IO.dispatch(cont.context, Runnable {
                if (!cont.isActive) return@Runnable
                var process: Process? = null
                try {
                    val proc = startProcess(cmd)
                    process = proc
                    cont.invokeOnCancellation { try { proc.destroyForcibly() } catch (_: Exception) { } }
                    val remaining = TimeUnit.SECONDS.toNanos(timeoutSeconds.toLong()) -
                        (System.nanoTime() - startNs)
                    val result = if (remaining <= 0 || !proc.waitFor(remaining, TimeUnit.NANOSECONDS)) {
                        proc.destroyForcibly()
                        PingProbeResult(host, false, null, "Таймаут")
                    } else {
                        // A single (-c 1) ping produces a short, finite response.
                        val output = proc.inputStream.bufferedReader().use { it.readText() }
                        val elapsed = (System.nanoTime() - startNs) / 1_000_000.0
                        val parsed = PingOutputParser.parse(host, proc.exitValue(), output, elapsed)
                        if (interfaceName != null && !parsed.success &&
                            (PingOutputParser.isInterfaceBindPermissionError(output) ||
                                output.contains("no such device", true) ||
                                output.contains("unknown iface", true))
                        ) parsed.copy(errorReason = "Привязка к $interfaceName не удалась", bindingFailed = true)
                        else parsed
                    }
                    cont.resume(result)
                } catch (e: CancellationException) {
                    cont.cancel(e)
                } catch (e: Exception) {
                    cont.resume(PingProbeResult(host, false, null, e.message?.take(60) ?: "Ошибка запуска ping"))
                } finally {
                    try { process?.destroy() } catch (_: Exception) { }
                }
            })
        }
    }
}
