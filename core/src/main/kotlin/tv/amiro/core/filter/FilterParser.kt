package tv.amiro.core.filter

/** A parsed network rule. [pattern] is lowercase and excludes anchors. */
internal class NetworkRule(
    val pattern: String,
    val hostAnchor: Boolean,
    val startAnchor: Boolean,
    val endAnchor: Boolean,
    val exception: Boolean,
    val important: Boolean,
    /** true = only third-party, false = only first-party, null = both. */
    val thirdParty: Boolean?,
    val includeDomains: Set<String>,
    val excludeDomains: Set<String>,
    /** Bit mask of [ResourceType] ordinals this rule applies to. */
    val typeMask: Int,
) {
    private val segments: List<String> = pattern.split('*')

    fun matchesUrl(url: String, hostStart: Int, hostEnd: Int): Boolean {
        if (hostAnchor) {
            var pos = hostStart
            while (pos < hostEnd) {
                if ((pos == hostStart || url[pos - 1] == '.') && matchFrom(url, pos)) return true
                pos++
            }
            return false
        }
        if (startAnchor) return matchFrom(url, 0)
        for (pos in 0..url.length) if (matchFrom(url, pos)) return true
        return false
    }

    /** Matches the pattern with its first segment anchored at [start]. */
    private fun matchFrom(url: String, start: Int): Boolean {
        var p = segmentAt(url, start, segments[0])
        if (p < 0) return false
        if (segments.size == 1) return !endAnchor || p == url.length
        for (i in 1 until segments.size) {
            val seg = segments[i]
            val last = i == segments.size - 1
            if (last && endAnchor) {
                var q = p
                while (q <= url.length) {
                    if (segmentAt(url, q, seg) == url.length) return true
                    q++
                }
                return false
            }
            if (seg.isEmpty()) continue
            var q = p
            var found = -1
            while (q <= url.length) {
                val e = segmentAt(url, q, seg)
                if (e >= 0) { found = e; break }
                q++
            }
            if (found < 0) return false
            p = found
        }
        return true
    }

    /** Returns the end index if [seg] matches at [pos], else -1. '^' matches a separator or the end of the URL. */
    private fun segmentAt(url: String, pos: Int, seg: String): Int {
        var p = pos
        for (c in seg) {
            if (c == '^') {
                if (p == url.length) continue
                if (!isSeparator(url[p])) return -1
                p++
            } else {
                if (p >= url.length || url[p] != c) return -1
                p++
            }
        }
        return p
    }

    fun appliesTo(type: ResourceType, isThirdParty: Boolean, pageHost: String): Boolean {
        if (typeMask and (1 shl type.ordinal) == 0) return false
        if (thirdParty != null && thirdParty != isThirdParty) return false
        if (includeDomains.isNotEmpty() && includeDomains.none { domainMatches(pageHost, it) }) return false
        if (excludeDomains.any { domainMatches(pageHost, it) }) return false
        return true
    }

    companion object {
        fun isSeparator(c: Char): Boolean = !(c.isLetterOrDigit() || c == '_' || c == '-' || c == '.' || c == '%')
    }
}

internal class CosmeticRule(val selector: String, val include: Set<String>, val exclude: Set<String>)

internal fun domainMatches(host: String, domain: String): Boolean =
    host == domain || host.endsWith(".$domain")

internal object FilterParser {
    private val ALL_TYPES = (1 shl ResourceType.entries.size) - 1
    private val DEFAULT_TYPES = ALL_TYPES and (1 shl ResourceType.DOCUMENT.ordinal).inv()

    private val TYPE_OPTIONS = mapOf(
        "script" to ResourceType.SCRIPT,
        "image" to ResourceType.IMAGE,
        "stylesheet" to ResourceType.STYLESHEET, "css" to ResourceType.STYLESHEET,
        "subdocument" to ResourceType.SUBDOCUMENT, "frame" to ResourceType.SUBDOCUMENT,
        "xmlhttprequest" to ResourceType.XHR, "xhr" to ResourceType.XHR,
        "media" to ResourceType.MEDIA,
        "font" to ResourceType.FONT,
        "document" to ResourceType.DOCUMENT, "doc" to ResourceType.DOCUMENT,
        "other" to ResourceType.OTHER,
    )

    private val SKIP_OPTIONS = setOf("redirect", "redirect-rule", "csp", "removeparam", "popup", "popunder", "rewrite",
        "replace", "header", "permissions", "urltransform", "cname", "generichide", "elemhide", "specifichide",
        "genericblock", "inline-script", "inline-font", "badfilter", "empty", "mp4", "webrtc", "websocket", "ping",
        "object", "object-subrequest")

    private val PROCEDURAL = listOf(":has-text(", ":xpath(", ":upward(", ":remove(", ":style(", ":matches-css",
        ":min-text-length(", ":watch-attr(", ":others(", ":if(", ":if-not(", ":matches-path(", ":-abp-",
        ":matches-attr(", ":matches-prop(", ":remove-attr(", ":remove-class(", ":contains(")

    /** Returns a [NetworkRule], a [CosmeticRule], or null for comments, unsupported and malformed lines. */
    fun parse(rawLine: String): Any? {
        val line = rawLine.trim()
        if (line.isEmpty() || line.startsWith('!') || line.startsWith('[')) return null
        val cosmeticIdx = line.indexOf("##").takeIf { it >= 0 }
        if (line.contains("#@#") || line.contains("#?#") || line.contains("#$#") || line.contains("#%#")) return null
        if (cosmeticIdx != null) return parseCosmetic(line, cosmeticIdx)
        if (line.contains("#+js") || line.contains("##^")) return null
        return parseNetwork(line)
    }

    private fun parseCosmetic(line: String, idx: Int): CosmeticRule? {
        val selector = line.substring(idx + 2).trim()
        if (selector.isEmpty() || selector.startsWith('+') || selector.startsWith('^')) return null
        if (PROCEDURAL.any { selector.contains(it) }) return null
        if (selector.contains('{') || selector.contains('}')) return null
        val include = HashSet<String>()
        val exclude = HashSet<String>()
        line.substring(0, idx).split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.forEach {
            if (it.startsWith('~')) exclude.add(it.substring(1)) else include.add(it)
        }
        if (include.any { it.contains('*') || it.contains('/') }) return null
        return CosmeticRule(selector, include, exclude)
    }

    private fun parseNetwork(input: String): NetworkRule? {
        var line = input
        val exception = line.startsWith("@@")
        if (exception) line = line.substring(2)
        var important = false
        var thirdParty: Boolean? = null
        val includeDomains = HashSet<String>()
        val excludeDomains = HashSet<String>()
        var includeTypes = 0
        var excludeTypes = 0

        val dollar = line.lastIndexOf('$')
        if (dollar >= 0) {
            val options = line.substring(dollar + 1)
            line = line.substring(0, dollar)
            if (options.isEmpty()) return null
            for (raw in options.split(',')) {
                val opt = raw.trim().lowercase()
                val name = opt.substringBefore('=')
                val negated = name.startsWith('~')
                val bare = name.removePrefix("~")
                when {
                    bare in SKIP_OPTIONS -> return null
                    bare == "important" -> important = true
                    bare == "third-party" || bare == "3p" -> thirdParty = !negated
                    bare == "first-party" || bare == "1p" -> thirdParty = negated
                    bare == "match-case" || bare == "all" -> Unit
                    bare == "domain" || bare == "from" -> {
                        val value = opt.substringAfter('=', "")
                        if (value.isEmpty()) return null
                        for (d in value.split('|')) {
                            if (d.startsWith('~')) excludeDomains.add(d.substring(1)) else includeDomains.add(d)
                        }
                    }
                    bare in TYPE_OPTIONS -> {
                        val bit = 1 shl TYPE_OPTIONS.getValue(bare).ordinal
                        if (negated) excludeTypes = excludeTypes or bit else includeTypes = includeTypes or bit
                    }
                    else -> return null
                }
            }
        }

        if (line.length >= 2 && line.startsWith('/') && line.endsWith('/')) return null // regex rule
        var hostAnchor = false
        var startAnchor = false
        var endAnchor = false
        if (line.startsWith("||")) { hostAnchor = true; line = line.substring(2) }
        else if (line.startsWith("|")) { startAnchor = true; line = line.substring(1) }
        if (line.endsWith("|")) { endAnchor = true; line = line.dropLast(1) }
        val pattern = line.lowercase().replace(Regex("\\*+"), "*")
        if (pattern.isEmpty() || pattern == "*") return null
        if (pattern.any { it.isWhitespace() }) return null

        val typeMask = when {
            includeTypes != 0 -> includeTypes and excludeTypes.inv()
            excludeTypes != 0 -> ALL_TYPES and excludeTypes.inv()
            else -> DEFAULT_TYPES
        }
        if (typeMask == 0) return null
        return NetworkRule(pattern, hostAnchor, startAnchor, endAnchor, exception, important, thirdParty,
            includeDomains, excludeDomains, typeMask)
    }
}
