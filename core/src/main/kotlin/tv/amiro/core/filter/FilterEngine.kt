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
    private val genericCosmetic: List<CosmeticRule>,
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

    /** CSS hiding the cosmetic selectors that apply on [pageHost], in chunks of at most 500 selectors. */
    fun cosmeticCss(pageHost: String): String {
        val host = pageHost.lowercase()
        val selectors = LinkedHashSet<String>()
        genericCosmetic.forEach { if (it.exclude.none { d -> domainMatches(host, d) }) selectors.add(it.selector) }
        var dot = -1
        while (true) {
            specificCosmetic[host.substring(dot + 1)]?.forEach {
                if (it.exclude.none { d -> domainMatches(host, d) }) selectors.add(it.selector)
            }
            dot = host.indexOf('.', dot + 1)
            if (dot < 0) break
        }
        if (selectors.isEmpty()) return ""
        return selectors.chunked(CHUNK).joinToString("\n") { it.joinToString(",") + "{display:none!important}" }
    }

    companion object {
        private const val MIN_TOKEN = 3
        private const val CHUNK = 500

        val EMPTY = FilterEngine(emptyMap(), emptyMap(), emptyList(), emptyList(), emptyMap(), 0, 0)

        private fun isTokenChar(c: Char) = c in 'a'..'z' || c in '0'..'9' || c == '%'

        fun build(lists: List<Sequence<String>>): FilterEngine {
            val byHost = HashMap<String, MutableList<NetworkRule>>()
            val byToken = HashMap<String, MutableList<NetworkRule>>()
            val fallback = ArrayList<NetworkRule>()
            val generic = ArrayList<CosmeticRule>()
            val specific = HashMap<String, MutableList<CosmeticRule>>()
            var count = 0
            var cosmetic = 0
            for (list in lists) for (line in list) {
                when (val r = runCatching { FilterParser.parse(line) }.getOrNull()) {
                    is NetworkRule -> {
                        count++
                        val hostKey = hostKeyOf(r)
                        if (hostKey != null) { byHost.getOrPut(hostKey) { ArrayList(1) }.add(r); continue }
                        val token = bestToken(r)
                        if (token != null) byToken.getOrPut(token) { ArrayList(1) }.add(r) else fallback.add(r)
                    }
                    is CosmeticRule -> {
                        cosmetic++
                        if (r.include.isEmpty()) generic.add(r)
                        else r.include.forEach { specific.getOrPut(it) { ArrayList(1) }.add(r) }
                    }
                }
            }
            return FilterEngine(byHost, byToken, fallback, generic, specific, count, cosmetic)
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
