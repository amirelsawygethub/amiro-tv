package tv.amiro.core.filter

/** One parsed network rule. [pattern] is lower-case and may contain `*` and `^`. */
internal class NetworkRule(
    val pattern: String,
    val hostAnchored: Boolean,
    val startAnchored: Boolean,
    val endAnchored: Boolean,
    val exception: Boolean,
    val important: Boolean,
    /** null = any, true = third-party only, false = first-party only. */
    val thirdParty: Boolean?,
    val includeDomains: List<String>,
    val excludeDomains: List<String>,
    val typeMask: Int,
)

internal class CosmeticRule(val selector: String, val includeDomains: List<String>, val excludeDomains: List<String>)

internal sealed interface Parsed {
    class Network(val rule: NetworkRule) : Parsed
    class Cosmetic(val rule: CosmeticRule) : Parsed
    /** `example.com#@#.sel`: the selector is not hidden on those domains. */
    class CosmeticException(val selector: String, val domains: List<String>) : Parsed
    /** `@@||example.com^$generichide`: generic hiding rules are off on that domain. */
    class GenericHide(val domain: String) : Parsed
}

internal object FilterParser {
    private val ALL_TYPES = ResourceType.entries.fold(0) { acc, t -> acc or t.bit }
    private val DEFAULT_TYPES = ALL_TYPES and ResourceType.DOCUMENT.bit.inv()

    private val TYPE_NAMES: Map<String, Int> = mapOf(
        "script" to ResourceType.SCRIPT.bit,
        "image" to ResourceType.IMAGE.bit,
        "stylesheet" to ResourceType.STYLESHEET.bit, "css" to ResourceType.STYLESHEET.bit,
        "subdocument" to ResourceType.SUBDOCUMENT.bit, "frame" to ResourceType.SUBDOCUMENT.bit,
        "xmlhttprequest" to ResourceType.XHR.bit, "xhr" to ResourceType.XHR.bit,
        "media" to ResourceType.MEDIA.bit,
        "font" to ResourceType.FONT.bit,
        "document" to ResourceType.DOCUMENT.bit, "doc" to ResourceType.DOCUMENT.bit,
        "other" to ResourceType.OTHER.bit, "object" to ResourceType.OTHER.bit,
        "ping" to ResourceType.OTHER.bit, "websocket" to ResourceType.OTHER.bit,
        "all" to ALL_TYPES,
    )

    /** Options that change behaviour in ways we do not implement: the whole rule is skipped. */
    private val UNSUPPORTED = setOf(
        "redirect", "redirect-rule", "csp", "removeparam", "rewrite", "header", "permissions", "replace",
        "urlskip", "denyallow", "badfilter", "generichide", "ghide", "elemhide", "ehide", "specifichide", "shide",
        "inline-script", "inline-font", "to", "method", "urltransform", "uritransform", "empty", "mp4", "cname",
        "genericblock", "content", "jsinject", "urlblock", "webrtc", "sitekey", "rewrite",
    )

    private val PROCEDURAL = listOf(
        ":has-text(", ":-abp-", ":matches-css", ":upward(", ":remove(", ":style(", ":xpath(", ":min-text-length(",
        ":watch-attr(", ":nth-ancestor(", ":matches-path(", ":others(", ":if(", ":if-not(", ":matches-attr(",
        ":matches-prop(", ":remove-attr(", ":remove-class(", ":shadow(",
    )

    fun parse(raw: String): Parsed? {
        val line = raw.trim()
        if (line.isEmpty() || line.startsWith("!") || line.startsWith("[")) return null
        val exIdx = line.indexOf("#@#")
        if (exIdx >= 0) return parseCosmeticException(line, exIdx)
        if (line.startsWith("@@||")) parseGenericHide(line)?.let { return it }
        if ( line.contains("#?#") || line.contains("#$#") || line.contains("#@?#") ||
            line.contains("#@$#") || line.contains("##+js") || line.contains("##^") || line.contains("#%#")
        ) return null
        val hashIdx = line.indexOf("##")
        if (hashIdx >= 0) return parseCosmetic(line, hashIdx)
        return parseNetwork(line)
    }

    private fun parseCosmeticException(line: String, idx: Int): Parsed? {
        val selector = line.substring(idx + 3).trim()
        if (selector.isEmpty() || line.contains("#@#+js") || selector.startsWith("^")) return null
        val (inc, _) = splitDomains(line.substring(0, idx), ',')
        return Parsed.CosmeticException(selector, inc)
    }

    /** Only the plain form `@@||host^$generichide` (or ghide/elemhide) is supported. */
    private fun parseGenericHide(line: String): Parsed? {
        val dollar = line.lastIndexOf('$')
        if (dollar < 0) return null
        val opts = line.substring(dollar + 1).lowercase().split(',').map { it.trim() }
        if (opts.none { it == "generichide" || it == "ghide" || it == "elemhide" || it == "ehide" }) return null
        if (!opts.all { it in setOf("generichide", "ghide", "elemhide", "ehide", "document", "doc") }) return null
        val host = line.substring(4, dollar).lowercase().trimEnd('^', '/', '|')
        if (host.isEmpty() || !host.all { it.isLetterOrDigit() || it == '.' || it == '-' }) return null
        return Parsed.GenericHide(host)
    }

    private fun parseCosmetic(line: String, idx: Int): Parsed? {
        val selector = line.substring(idx + 2).trim()
        if (selector.isEmpty() || PROCEDURAL.any { selector.contains(it) } || selector.contains('{') || selector.contains('}')) return null
        val (inc, exc) = splitDomains(line.substring(0, idx), ',')
        return Parsed.Cosmetic(CosmeticRule(selector, inc, exc))
    }

    private fun parseNetwork(line0: String): Parsed? {
        var line = line0
        val exception = line.startsWith("@@")
        if (exception) line = line.substring(2)

        var optionText: String? = null
        val dollar = line.lastIndexOf('$')
        if (dollar >= 0 && !(line.startsWith("/") && dollar < line.lastIndexOf('/'))) {
            optionText = line.substring(dollar + 1)
            line = line.substring(0, dollar)
        }
        // Regular-expression rules are not supported.
        if (line.length >= 2 && line.startsWith("/") && line.endsWith("/")) return null

        var important = false
        var thirdParty: Boolean? = null
        var include = emptyList<String>()
        var exclude = emptyList<String>()
        var positive = 0
        var negative = 0
        if (optionText != null) {
            if (optionText.isEmpty()) return null
            for (opt0 in optionText.split(',')) {
                val opt = opt0.trim().lowercase()
                if (opt.isEmpty()) return null
                val name = opt.substringBefore('=')
                val neg = name.startsWith("~")
                val bare = name.removePrefix("~")
                when {
                    bare in UNSUPPORTED -> return null
                    bare == "important" -> important = true
                    bare == "match-case" -> Unit
                    bare == "popup" || bare == "popunder" -> if (!neg) positive = positive or POPUP_MARK
                    bare == "third-party" || bare == "3p" || bare == "strict3p" -> thirdParty = !neg
                    bare == "first-party" || bare == "1p" || bare == "strict1p" -> thirdParty = neg
                    bare == "domain" || bare == "from" -> {
                        val value = opt.substringAfter('=', "")
                        if (value.isEmpty()) return null
                        val d = splitDomains(value, '|')
                        include = d.first; exclude = d.second
                    }
                    bare in TYPE_NAMES -> if (neg) negative = negative or TYPE_NAMES.getValue(bare) else positive = positive or TYPE_NAMES.getValue(bare)
                    else -> return null
                }
            }
        }
        val onlyPopup = positive == POPUP_MARK
        if (onlyPopup) return null
        positive = positive and POPUP_MARK.inv()
        val mask = (if (positive != 0) positive else DEFAULT_TYPES) and negative.inv()
        if (mask == 0) return null

        var pattern = line.lowercase()
        var hostAnchored = false
        var start = false
        var end = false
        if (pattern.startsWith("||")) { hostAnchored = true; pattern = pattern.substring(2) }
        else if (pattern.startsWith("|")) { start = true; pattern = pattern.substring(1) }
        if (pattern.endsWith("|")) { end = true; pattern = pattern.dropLast(1) }
        while (pattern.startsWith("*") && !hostAnchored && !start) pattern = pattern.substring(1)
        while (pattern.endsWith("*") && !end) pattern = pattern.dropLast(1)
        if (pattern.isEmpty() || pattern.all { it == '*' || it == '^' }) return null
        if (pattern.contains('|')) return null

        return Parsed.Network(NetworkRule(pattern, hostAnchored, start, end, exception, important, thirdParty, include, exclude, mask))
    }

    private fun splitDomains(text: String, sep: Char): Pair<List<String>, List<String>> {
        val inc = ArrayList<String>()
        val exc = ArrayList<String>()
        for (d0 in text.split(sep)) {
            val d = d0.trim().lowercase()
            if (d.isEmpty()) continue
            if (d.startsWith("~")) exc += d.substring(1) else inc += d
        }
        return inc to exc
    }

    private const val POPUP_MARK = 1 shl 30
}
