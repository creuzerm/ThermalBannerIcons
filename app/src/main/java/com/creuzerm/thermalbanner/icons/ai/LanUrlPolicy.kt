package com.creuzerm.thermalbanner.icons.ai

import java.net.URI

/**
 * Where the app may talk to a vision server without encryption. Plain `http://` is allowed only to an address on the
 * user's own network (a private or loopback IP, `localhost`, a one-word host name, or a `.local`, `.lan`, `.home.arpa`
 * or `.internal` name), because the API key and the icon travel with every request. Anything else must use `https://`.
 * The host is judged as typed; no name is looked up.
 */
object LanUrlPolicy {

    private val LOCAL_SUFFIXES = listOf(".local", ".lan", ".home.arpa", ".internal")

    /** Null when [baseUrl] may be used, or a short reason it may not. */
    fun problemWith(baseUrl: String): String? {
        val trimmed = baseUrl.trim()
        if (trimmed.isEmpty()) return null
        val uri = runCatching { URI(trimmed) }.getOrNull()
        val scheme = uri?.scheme?.lowercase()
        val host = uri?.host?.trim('[', ']')?.lowercase()
        if (scheme != "http" && scheme != "https") return "The address must begin with http:// or https://."
        if (host.isNullOrBlank()) return "The address has no server name."
        if (scheme == "http" && !isOnOwnNetwork(host)) {
            return "Plain http:// only works for a server on your own network. Use https:// for this address."
        }
        return null
    }

    /** True for a host that can only be on the user's own network, judged from the host as typed. */
    fun isOnOwnNetwork(host: String): Boolean {
        val h = host.trim('[', ']').lowercase().trimEnd('.')
        if (h == "localhost" || h.endsWith(".localhost")) return true
        if (LOCAL_SUFFIXES.any { h.endsWith(it) }) return true
        ipv4Octets(h)?.let { o ->
            return o[0] == 10 || o[0] == 127 ||
                (o[0] == 172 && o[1] in 16..31) ||
                (o[0] == 192 && o[1] == 168) ||
                (o[0] == 169 && o[1] == 254)
        }
        if (':' in h) {
            return h == "::1" || h.startsWith("fc") || h.startsWith("fd") || h.startsWith("fe8") ||
                h.startsWith("fe9") || h.startsWith("fea") || h.startsWith("feb")
        }
        // A one-word name such as "nas" or "ollama-box" only resolves on a local network.
        return '.' !in h && h.isNotEmpty()
    }

    private fun ipv4Octets(h: String): List<Int>? {
        val parts = h.split('.')
        if (parts.size != 4) return null
        val nums = parts.map { p -> p.toIntOrNull()?.takeIf { p.isNotEmpty() && p.all(Char::isDigit) && it in 0..255 } }
        return if (nums.any { it == null }) null else nums.map { it!! }
    }
}
