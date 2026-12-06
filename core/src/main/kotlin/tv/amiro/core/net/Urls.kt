package tv.amiro.core.net

import java.net.URI

sealed interface UrlResult {
    data class Ok(val url: String) : UrlResult
    data class Invalid(val message: String) : UrlResult
}

private const val MSG_ENTER = "Enter a web address like cno.to"
private const val MSG_SCHEME = "Only web addresses (http or https) are supported"
private val SCHEME = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*)://")
private val MISSING_COLON = Regex("^(https?)//", RegexOption.IGNORE_CASE)

/** Turns an address typed with the TV remote into a canonical http(s) URL, or explains why it cannot. */
fun normalizeUserUrl(input: String): UrlResult {
    var s = input.trim()
    if (s.isEmpty()) return UrlResult.Invalid(MSG_ENTER)
    s = MISSING_COLON.replace(s) { "${it.groupValues[1]}://" }
    val scheme = SCHEME.find(s)?.groupValues?.get(1)?.lowercase()
    if (scheme == null) {
        s = "https://$s"
    } else if (scheme != "http" && scheme != "https") {
        return UrlResult.Invalid(MSG_SCHEME)
    }
    val uri = try { URI(s.replace(" ", "%20")) } catch (e: Exception) { return UrlResult.Invalid(MSG_ENTER) }
    val host = uri.host?.lowercase() ?: return UrlResult.Invalid(MSG_ENTER)
    if (!host.contains('.') || host.startsWith('.') || host.endsWith('.')) return UrlResult.Invalid(MSG_ENTER)
    val port = if (uri.port != -1) ":${uri.port}" else ""
    val path = uri.rawPath.takeUnless { it.isNullOrEmpty() } ?: "/"
    val query = uri.rawQuery?.let { "?$it" } ?: ""
    val fragment = uri.rawFragment?.let { "#$it" } ?: ""
    return UrlResult.Ok("${uri.scheme.lowercase()}://$host$port$path$query$fragment")
}

/** Lowercase host without port, or null if [url] has none. */
fun hostOf(url: String): String? = try {
    URI(url.trim()).host?.lowercase()?.trimEnd('.')
} catch (e: Exception) {
    null
}

private val TWO_LEVEL_SUFFIXES = setOf(
    "co.uk", "org.uk", "ac.uk", "gov.uk", "com.eg", "gov.eg", "edu.eg", "org.eg", "net.eg",
    "com.sa", "com.au", "co.jp", "com.br", "co.in", "com.tr", "co.za",
)
private val IPV4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

/** The registrable domain (eTLD+1) of [host], using a small built-in suffix list. */
fun registrableDomain(host: String): String {
    val h = host.lowercase().trimEnd('.')
    if (IPV4.matches(h) || h.contains(':')) return h
    val labels = h.split('.')
    if (labels.size <= 2) return h
    val lastTwo = labels.takeLast(2).joinToString(".")
    return if (lastTwo in TWO_LEVEL_SUFFIXES) labels.takeLast(3).joinToString(".") else lastTwo
}

fun isSameSite(hostA: String, hostB: String): Boolean = registrableDomain(hostA) == registrableDomain(hostB)
