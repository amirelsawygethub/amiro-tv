package tv.amiro.core.net

import java.net.URI

sealed interface UrlResult {
    data class Ok(val url: String) : UrlResult
    data class Invalid(val message: String) : UrlResult
}

private const val NEED_ADDRESS = "Enter a web address like cno.to"
private const val WEB_ONLY = "Only web addresses (http or https) are supported"

/** Turns whatever was typed with the remote into a usable http(s) URL, or explains why it cannot. */
fun normalizeUserUrl(input: String): UrlResult {
    var s = input.trim()
    if (s.isEmpty() || s.any { it.isWhitespace() }) return UrlResult.Invalid(NEED_ADDRESS)
    // Repair "https//x" and "http//x" (colon lost on the TV keyboard).
    Regex("^(https?)//", RegexOption.IGNORE_CASE).find(s)?.let { s = it.groupValues[1] + "://" + s.substring(it.range.last + 1) }
    val schemeMatch = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*)://").find(s)
    val scheme: String
    val rest: String
    if (schemeMatch != null) {
        scheme = schemeMatch.groupValues[1].lowercase()
        if (scheme != "http" && scheme != "https") return UrlResult.Invalid(WEB_ONLY)
        rest = s.substring(schemeMatch.range.last + 1)
    } else {
        scheme = "https"
        rest = s
    }
    val cut = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
    val hostPort = (if (cut < 0) rest else rest.substring(0, cut)).lowercase()
    val tail = if (cut < 0) "/" else rest.substring(cut).let { if (it.startsWith("/")) it else "/$it" }
    val host = hostPort.substringBefore(':')
    if (!host.contains('.') || host.startsWith('.') || host.endsWith('.') ||
        !host.all { it.isLetterOrDigit() || it == '.' || it == '-' }
    ) return UrlResult.Invalid(NEED_ADDRESS)
    val url = "$scheme://$hostPort$tail"
    return if (runCatching { URI(url) }.isSuccess) UrlResult.Ok(url) else UrlResult.Invalid(NEED_ADDRESS)
}

/** Lower-case host of an http(s) URL without port, or null. */
fun hostOf(url: String): String? {
    val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase() ?: return null
    if (scheme != "http" && scheme != "https") return null
    return uri.host?.lowercase()?.trimEnd('.')
}

private val TWO_LEVEL_SUFFIXES = setOf(
    "co.uk", "org.uk", "ac.uk", "gov.uk", "com.eg", "gov.eg", "edu.eg", "org.eg", "net.eg",
    "com.sa", "com.au", "co.jp", "com.br", "co.in", "com.tr", "co.za",
)

private val IPV4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

/** eTLD+1 using a small embedded suffix list; good enough for same-site decisions. */
fun registrableDomain(host: String): String {
    val h = host.lowercase().trimEnd('.')
    if (IPV4.matches(h) || h.contains(':')) return h
    val labels = h.split('.')
    if (labels.size <= 2) return h
    val lastTwo = labels.takeLast(2).joinToString(".")
    return if (lastTwo in TWO_LEVEL_SUFFIXES) labels.takeLast(3).joinToString(".") else lastTwo
}

fun isSameSite(hostA: String, hostB: String): Boolean = registrableDomain(hostA) == registrableDomain(hostB)
