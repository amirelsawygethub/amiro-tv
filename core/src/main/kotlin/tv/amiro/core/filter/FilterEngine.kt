package tv.amiro.core.filter

import tv.amiro.core.net.hostOf
import tv.amiro.core.net.isSameSite

/**
 * Adblock-style network and cosmetic filter engine.
 *
 * Network rules are indexed so each request only checks a handful of candidates:
 * host-anchored rules by their anchored host (looked up for every suffix of the request host),
 * other rules by one bounded token (looked up for every token of the request URL), and the
 * few rules with neither in a small fallback list.
 */
class FilterEngine private constructor(
    private val byHost: Map<String, List<NetworkRule>>,
    private val byToken: Map<String, List<NetworkRule>>,
    private val fallback: List<NetworkRule>,
    /** Generic hiding rules keyed by one class (`.x`) or id (`#x`) the page must contain for them to match. */
    private val genericByToken: Map<String, List<CosmeticRule>>,
    /** Generic hiding rules with no such key (attribute selectors and the like); these always apply. */
    private val genericOther: List<CosmeticRule>,
    private val specificCosmetic: Map<String, List<CosmeticRule>>,
    val networkRuleCount: Int,
    val cosmeticRuleCount: Int = 0,
) {
    fun shouldBlock(url: String, pageUrl: String, type: ResourceType): Boolean {
        val lower = url.lowercase()
        val schemeEnd = lower.indexOf("://")
        if (schemeEnd < 0) return false
        var hostStart = schemeEnd + 3
        var hostEnd = hostStart
        while (hostEnd < lower.length && lower[hostEnd] !in "/?#") hostEnd++
        val at = lower.lastIndexOf('@', hostEnd - 1)
        if (at >= hostStart) hostStart = at + 1
        var hostOnlyEnd = hostEnd
        val colon = lower.indexOf(':', hostStart)
        if (colon in hostStart until hostEnd) hostOnlyEnd = colon
        val host = lower.substring(hostStart, hostOnlyEnd)
        if (host.isEmpty()) return false
        val pageHost = hostOf(pageUrl) ?: host
        val thirdParty = !isSameSite(host, pageHost)

        var blocked = false
        var excepted = false
        fun check(rule: NetworkRule): Boolean {
            if (!rule.appliesTo(type, thirdParty, pageHost)) return false
            if (!rule.matchesUrl(lower, hostStart, hostOnlyEnd)) return false
            if (rule.exception) { excepted = true; return false }
            if (rule.important) return true
            blocked = true
            return false
        }

        var dot = -1
        while (true) {
            val suffix = host.substring(dot + 1)
            byHost[suffix]?.forEach { if (check(it)) return true }
            dot = host.indexOf('.', dot + 1)
            if (dot < 0) break
        }
        if (byToken.isNotEmpty()) {
            var i = 0
            while (i < lower.length) {
                if (isTokenChar(lower[i])) {
                    val s = i
                    while (i < lower.length && isTokenChar(lower[i])) i++
                    if (i - s >= MIN_TOKEN) byToken[lower.substring(s, i)]?.forEach { if (check(it)) return true }
                } else i++
            }
        }
        for (rule in fallback) if (check(rule)) return true
        return blocked && !excepted
    }

    /**
     * CSS that hides the rules for [pageHost] known before the page is inspected: the site-specific rules plus
     * the few generic rules that are not keyed by a class or id. Generic rules keyed by a class or id come from
     * [genericSelectorsFor] once the page reports which classes and ids it uses. Chunks of at most 500 selectors.
     */
    fun cosmeticCss(pageHost: String): String {
        val host = pageHost.lowercase()
        val selectors = LinkedHashSet<String>()
        genericOther.forEach { if (it.appliesOn(host)) selectors.add(it.selector) }
        var dot = -1
        while (true) {
            specificCosmetic[host.substring(dot + 1)]?.forEach { if (it.appliesOn(host)) selectors.add(it.selector) }
            dot = host.indexOf('.', dot + 1)
            if (dot < 0) break
        }
        return toCss(selectors)
    }

    /** Generic selectors keyed by any of [tokens] (each `.class` or `#id`, as found on the page) that apply on [pageHost]. */
    fun genericSelectorsFor(pageHost: String, tokens: Collection<String>): List<String> {
        if (genericByToken.isEmpty()) return emptyList()
        val host = pageHost.lowercase()
        val out = ArrayList<String>()
        for (t in tokens) genericByToken[t]?.forEach { if (it.appliesOn(host)) out.add(it.selector) }
        return out
    }

    /** Every distinct rule, for [FilterSnapshot]. */
    internal fun networkRules(): List<NetworkRule> = byHost.values.flatten() + byToken.values.flatten() + fallback

    internal fun cosmeticRules(): List<CosmeticRule> {
        val seen = java.util.IdentityHashMap<CosmeticRule, Unit>()
        genericByToken.values.forEach { l -> l.forEach { seen[it] = Unit } }
        genericOther.forEach { seen[it] = Unit }
        specificCosmetic.values.forEach { l -> l.forEach { seen[it] = Unit } }
        return seen.keys.toList()
    }

    companion object {
        private const val MIN_TOKEN = 3
        private const val CHUNK = 500

        val EMPTY = FilterEngine(emptyMap(), emptyMap(), emptyList(), emptyMap(), emptyList(), emptyMap(), 0, 0)

        /** Joins selectors into `display:none` rules of at most [CHUNK] selectors each. */
        fun toCss(selectors: Collection<String>): String {
            if (selectors.isEmpty()) return ""
            return selectors.chunked(CHUNK).joinToString("\n") { it.joinToString(",") + "{display:none!important}" }
        }

        private fun CosmeticRule.appliesOn(host: String) = exclude.none { d -> domainMatches(host, d) }

        private fun isTokenChar(c: Char) = c in 'a'..'z' || c in '0'..'9' || c == '%'

        fun build(lists: List<Sequence<String>>): FilterEngine {
            val network = ArrayList<NetworkRule>()
            val cosmetic = ArrayList<CosmeticRule>()
            for (list in lists) for (line in list) {
                when (val r = runCatching { FilterParser.parse(line) }.getOrNull()) {
                    is NetworkRule -> network.add(r)
                    is CosmeticRule -> cosmetic.add(r)
                }
            }
            return fromRules(network, cosmetic)
        }

        internal fun fromRules(network: List<NetworkRule>, cosmetic: List<CosmeticRule>): FilterEngine {
            val byHost = HashMap<String, MutableList<NetworkRule>>()
            val byToken = HashMap<String, MutableList<NetworkRule>>()
            val fallback = ArrayList<NetworkRule>()
            val genericByToken = HashMap<String, MutableList<CosmeticRule>>()
            val genericOther = ArrayList<CosmeticRule>()
            val specific = HashMap<String, MutableList<CosmeticRule>>()
            for (r in network) {
                val hostKey = hostKeyOf(r)
                if (hostKey != null) { byHost.getOrPut(hostKey) { ArrayList(1) }.add(r); continue }
                val token = bestToken(r)
                if (token != null) byToken.getOrPut(token) { ArrayList(1) }.add(r) else fallback.add(r)
            }
            for (r in cosmetic) {
                if (r.include.isEmpty()) {
                    val key = selectorKey(r.selector)
                    if (key != null) genericByToken.getOrPut(key) { ArrayList(1) }.add(r) else genericOther.add(r)
                } else r.include.forEach { specific.getOrPut(it) { ArrayList(1) }.add(r) }
            }
            return FilterEngine(byHost, byToken, fallback, genericByToken, genericOther, specific, network.size, cosmetic.size)
        }

        /**
         * A class (`.x`) or id (`#x`) that any element matching [selector] needs to exist on the page, or null.
         * Only plain top-level parts count: nothing inside brackets or parentheses, and no selector lists or escapes.
         */
        internal fun selectorKey(selector: String): String? {
            if (selector.contains('\\')) return null
            var depth = 0
            var key: String? = null
            var i = 0
            while (i < selector.length) {
                val c = selector[i]
                when {
                    c == '"' || c == '\'' -> {
                        val end = selector.indexOf(c, i + 1)
                        if (end < 0) return null
                        i = end + 1
                        continue
                    }
                    c == '[' || c == '(' -> depth++
                    c == ']' || c == ')' -> depth--
                    depth == 0 && c == ',' -> return null
                    depth == 0 && key == null && (c == '.' || c == '#') -> {
                        var j = i + 1
                        while (j < selector.length && (selector[j].isLetterOrDigit() || selector[j] == '-' || selector[j] == '_')) j++
                        if (j > i + 1) key = selector.substring(i, j)
                        i = j
                        continue
                    }
                }
                i++
            }
            return key
        }

        /** The anchored host of a `||host^` or `||host/` rule, if it is a complete host. */
        private fun hostKeyOf(r: NetworkRule): String? {
            if (!r.hostAnchor) return null
            val p = r.pattern
            var i = 0
            while (i < p.length && p[i] !in "^/*:?|") i++
            if (i == 0 || i == p.length) return null
            if (p[i] != '^' && p[i] != '/') return null
            return p.substring(0, i)
        }

        /** Longest token that is bounded on both sides by non-token literals or anchors, so it is a whole URL token. */
        private fun bestToken(r: NetworkRule): String? {
            val p = r.pattern
            var best: String? = null
            var i = 0
            while (i < p.length) {
                if (isTokenChar(p[i])) {
                    val s = i
                    while (i < p.length && isTokenChar(p[i])) i++
                    val leftOk = if (s == 0) r.hostAnchor || r.startAnchor else p[s - 1] != '*'
                    val rightOk = if (i == p.length) r.endAnchor else p[i] != '*'
                    if (leftOk && rightOk && i - s >= MIN_TOKEN && (best == null || i - s > best.length)) best = p.substring(s, i)
                } else i++
            }
            return best
        }
    }
}
