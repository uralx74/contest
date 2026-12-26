package com.contest.net.network

/**
 * Validates and sanitizes IPv4, IPv6, and DNS hostnames before passing to ping.
 * Prevents command argument injection (e.g., leading '-' or shell metacharacters).
 */
object HostValidator {

    private val ipv4Regex = Regex(
        "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$"
    )

    private val ipv6CharsRegex = Regex("^[0-9a-fA-F:]+$")

    private val hostnameRegex = Regex(
        "^(?=.{1,253}$)(?!-)[A-Za-z0-9-]{1,63}(?<!-)(\\.(?!-)[A-Za-z0-9-]{1,63}(?<!-))*$"
    )

    fun normalize(raw: String): String {
        var trimmed = raw.trim()
        // Strip accidental http:// or https:// prefix and trailing path
        if (trimmed.startsWith("http://", ignoreCase = true)) {
            trimmed = trimmed.substring(7)
        } else if (trimmed.startsWith("https://", ignoreCase = true)) {
            trimmed = trimmed.substring(8)
        }
        val slashIndex = trimmed.indexOf('/')
        if (slashIndex >= 0) {
            trimmed = trimmed.substring(0, slashIndex)
        }
        // Handle bracketed IPv6 like [2001:4860:4860::8888]
        if (trimmed.startsWith("[") && trimmed.endsWith("]") && trimmed.length > 2) {
            trimmed = trimmed.substring(1, trimmed.length - 1)
        }
        return trimmed.trim()
    }

    fun isIpv4(host: String): Boolean = ipv4Regex.matches(host)

    fun isIpv6(host: String): Boolean {
        if (host.length !in 2..45 || ':' !in host) return false
        // A trailing dotted quad occupies two groups. Never resolve a name here.
        val numeric = if ('.' in host) {
            if (!isIpv4(host.substringAfterLast(':'))) return false
            host.substringBeforeLast(':') + ":0:0"
        } else host
        if (!ipv6CharsRegex.matches(numeric)) return false
        val sides = numeric.split("::")
        if (sides.size > 2) return false
        val parts = sides.filter(String::isNotEmpty).flatMap { it.split(':') }
        return parts.all { it.length in 1..4 } &&
            if (sides.size == 1) parts.size == 8 else parts.size < 8
    }

    fun isHostname(host: String): Boolean {
        if (!hostnameRegex.matches(host)) return false
        val lastLabel = host.substringAfterLast('.')
        // Reject all-numeric TLDs / invalid dotted-quads like 999.999.999.999
        return lastLabel.any { it.isLetter() }
    }

    fun isValid(raw: String): Boolean {
        val host = normalize(raw)
        if (host.isEmpty() || host.startsWith("-")) return false
        return isIpv4(host) || isIpv6(host) || isHostname(host)
    }

    fun isLocalTarget(raw: String): Boolean {
        val host = normalize(raw).lowercase()
        if (host == "localhost") return false
        if (isIpv4(host) || isIpv6(host)) {
            val ip = java.net.InetAddress.getByName(host)
            return ip.isLinkLocalAddress || ip.isSiteLocalAddress || ip.isMulticastAddress ||
                (ip.address.size == 16 && (ip.address.first().toInt() and 0xfe) == 0xfc)
        }
        return '.' !in host || host.endsWith(".local") || host.endsWith(".lan") || host.endsWith(".home.arpa")
    }

    fun validateOrError(raw: String): String? {
        val host = normalize(raw)
        if (host.isEmpty()) return "Введите IP-адрес или домен"
        if (host.startsWith("-")) return "Адрес не может начинаться с «-»"
        if (!isValid(host)) return "Некорректный IP или DNS-адрес"
        return null
    }
}
