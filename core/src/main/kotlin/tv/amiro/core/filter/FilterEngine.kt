package tv.amiro.core.filter

import tv.amiro.core.net.hostOf
import tv.amiro.core.net.isSameSite

/**
 * Adblock-style request and element-hiding engine. Immutable and thread-safe once built.
 * Supported syntax is documented in the implementation plan (Task 3).
 */
class FilterEngine private constructor(
    private val byHost: Map<String, List<NetworkRule>>,
    private val byToken: Map<String, List<NetworkRule>>,
    private val fallback: List<NetworkRule>,
    /** Generic hiding selectors keyed by one class (`.x`) or id (`#x`) a page must contain for them to match. */
    private val genericByToken: Map<String, List<String>>,
    /** Generic hiding selectors without such a key (attribute selectors and the like): these always apply. */
    private val genericOther: List<String>,
    private val scopedCosmetic: List<CosmeticRule>,
    val networkRuleCount: Int,
    /** Selector -> domains where that selector must not be hidden. */
    private val cosmeticExceptions: Map<String, List<String>> = emptyMap(),
    private val genericHideDomains: List<String> = emptyList(),
) {
    private val genericOtherCss: String by lazy { toCss(genericOther) }

    fun shouldBlock(url: String, pageUrl: String, type: ResourceType): Boolean {
        if (networkRuleCount == 0) return false
        val u = url.lowercase()
        val reqHost = hostOf(u) ?: return false
        val pageHost = hostOf(pageUrl)
        val third = pageHost?.let { !isSameSite(reqHost, it) } ?: true
        val ctx = Ctx(u, reqHost, pageHost, third, type.bit)

        var blocked = false
        var excepted = false
        var importantBlock = false
        val visit: (NetworkRule) -> Unit = { r ->
            if (!(r.exception && excepted) && !(!r.exception && importantBlock) && matches(r, ctx)) {
                if (r.exception) excepted = true
                else { blocked = true; if (r.important) importantBlock = true }
            }
        }
        // Host index: every suffix of the request host.
        var h = reqHost
        while (true) {
            byHost[h]?.forEach(visit)
            val dot = h.indexOf('.')
            if (dot < 0) break
            h = h.substring(dot + 1)
        }
        // Token index.
        forEachToken(u) { tok -> byToken[tok]?.forEach(visit) }
        fallback.forEach(visit)

        return importantBlock || (blocked && !excepted)
    }

    /**
     * CSS hiding the ad elements known for [pageHost] before the page is inspected: its site-specific rules and
     * the generic rules that are not keyed by a class or id. Generic rules keyed by a class or id come from
     * [genericSelectorsFor] once the page reports the classes and ids it uses, so a page never carries thousands
     * of unused selectors. Rules of at most 500 selectors.
     */
    fun cosmeticCss(pageHost: String): String {
        val host = pageHost.lowercase()
        val excepted = exceptedOn(host)
        val scoped = scopedCosmetic.filter { r ->
            r.selector !in excepted &&
                r.excludeDomains.none { domainMatches(host, it) } &&
                (r.includeDomains.isEmpty() || r.includeDomains.any { domainMatches(host, it) })
        }.map { it.selector }
        val generic = when {
            genericHideDomains.any { domainMatches(host, it) } -> ""
            excepted.isEmpty() -> genericOtherCss
            else -> toCss(genericOther.filter { it !in excepted })
        }
        val extra = toCss(scoped)
        return if (extra.isEmpty()) generic else if (generic.isEmpty()) extra else generic + "\n" + extra
    }

    /** Generic selectors keyed by any of [tokens] (each `.class` or `#id` found on the page) that apply on [pageHost]. */
    fun genericSelectorsFor(pageHost: String, tokens: Collection<String>): List<String> {
        if (genericByToken.isEmpty()) return emptyList()
        val host = pageHost.lowercase()
        if (genericHideDomains.any { domainMatches(host, it) }) return emptyList()
        val excepted = exceptedOn(host)
        val out = ArrayList<String>()
        for (t in tokens) genericByToken[t]?.forEach { if (it !in excepted) out += it }
        return out
    }

    private fun exceptedOn(host: String): Set<String> =
        if (cosmeticExceptions.isEmpty()) emptySet()
        else cosmeticExceptions.filterValues { ds -> ds.any { it.isEmpty() || domainMatches(host, it) } }.keys

    /** Everything needed to rebuild this engine, for [FilterSnapshot]. */
    internal fun parts() = Parts(
        network = byHost.values.flatten() + byToken.values.flatten() + fallback,
        generic = genericOther + genericByToken.values.flatten(),
        scoped = scopedCosmetic,
        exceptions = cosmeticExceptions,
        genericHide = genericHideDomains,
    )

    internal class Parts(
        val network: List<NetworkRule>,
        val generic: List<String>,
        val scoped: List<CosmeticRule>,
        val exceptions: Map<String, List<String>>,
        val genericHide: List<String>,
    )

    private class Ctx(val url: String, val reqHost: String, val pageHost: String?, val third: Boolean, val typeBit: Int)

    private fun matches(r: NetworkRule, c: Ctx): Boolean {
        if (r.typeMask and c.typeBit == 0) return false
        if (r.thirdParty != null && r.thirdParty != c.third) return false
        if (r.includeDomains.isNotEmpty() || r.excludeDomains.isNotEmpty()) {
            val ph = c.pageHost ?: return false
            if (r.excludeDomains.any { domainMatches(ph, it) }) return false
            if (r.includeDomains.isNotEmpty() && r.includeDomains.none { domainMatches(ph, it) }) return false
        }
        return patternMatches(r, c.url)
    }

    companion object {
        val EMPTY: FilterEngine = FilterEngine(emptyMap(), emptyMap(), emptyList(), emptyMap(), emptyList(), emptyList(), 0)

        fun build(lists: List<Sequence<String>>): FilterEngine {
            val network = ArrayList<NetworkRule>()
            val generic = ArrayList<String>()
            val scoped = ArrayList<CosmeticRule>()
            val seenGeneric = HashSet<String>()
            val exceptions = HashMap<String, MutableList<String>>()
            val genericHide = ArrayList<String>()
            for (seq in lists) for (line in seq) {
                when (val p = runCatching { FilterParser.parse(line) }.getOrNull()) {
                    null -> Unit
                    is Parsed.CosmeticException -> exceptions.getOrPut(p.selector) { ArrayList(1) } += p.domains.ifEmpty { listOf("") }
                    is Parsed.GenericHide -> genericHide += p.domain
                    is Parsed.Cosmetic -> {
                        val r = p.rule
                        if (r.includeDomains.isEmpty() && r.excludeDomains.isEmpty()) {
                            if (seenGeneric.add(r.selector)) generic += r.selector
                        } else scoped += r
                    }
                    is Parsed.Network -> network += p.rule
                }
            }
            return fromParts(Parts(network, generic, scoped, exceptions, genericHide))
        }

        internal fun fromParts(parts: Parts): FilterEngine {
            val byHost = HashMap<String, MutableList<NetworkRule>>()
            val byToken = HashMap<String, MutableList<NetworkRule>>()
            val fallback = ArrayList<NetworkRule>()
            for (r in parts.network) {
                val hostKey = if (r.hostAnchored) literalHostKey(r.pattern) else null
                if (hostKey != null) byHost.getOrPut(hostKey) { ArrayList(1) } += r
                else {
                    val tok = bestToken(r)
                    if (tok != null) byToken.getOrPut(tok) { ArrayList(1) } += r else fallback += r
                }
            }
            val genericByToken = HashMap<String, MutableList<String>>()
            val genericOther = ArrayList<String>()
            for (sel in parts.generic) {
                val key = selectorKey(sel)
                if (key != null) genericByToken.getOrPut(key) { ArrayList(1) } += sel else genericOther += sel
            }
            return FilterEngine(byHost, byToken, fallback, genericByToken, genericOther, parts.scoped, parts.network.size,
                parts.exceptions, parts.genericHide)
        }

        /**
         * A class (`.x`) or id (`#x`) that any element matching [selector] needs to exist on the page, or null.
         * Only plain top-level parts count: nothing inside quotes, brackets or parentheses, and no selector
         * lists or escapes.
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

        private fun isTokenChar(c: Char) = c in 'a'..'z' || c in '0'..'9' || c == '%'

        /** `||ads.example^...` → "ads.example" when the host part is a complete literal host. */
        private fun literalHostKey(p: String): String? {
            var i = 0
            while (i < p.length && (p[i].isLetterOrDigit() || p[i] == '.' || p[i] == '-' || p[i] == '_')) i++
            if (i == 0) return null
            if (i < p.length && p[i] != '^' && p[i] != '/' && p[i] != ':') return null
            val host = p.substring(0, i).trimEnd('.')
            return host.ifEmpty { null }
        }

        /** Longest token of at least 3 chars that is bounded by non-token chars (so it is a whole token of any matching URL). */
        private fun bestToken(r: NetworkRule): String? {
            val p = r.pattern
            var best: String? = null
            var i = 0
            while (i < p.length) {
                if (!isTokenChar(p[i])) { i++; continue }
                val s = i
                while (i < p.length && isTokenChar(p[i])) i++
                val leftOk = if (s == 0) (r.hostAnchored || r.startAnchored) else p[s - 1] != '*'
                val rightOk = if (i == p.length) r.endAnchored else p[i] != '*'
                if (leftOk && rightOk && i - s >= 3 && (best == null || i - s > best.length)) best = p.substring(s, i)
            }
            return best
        }

        private inline fun forEachToken(u: String, f: (String) -> Unit) {
            var i = 0
            while (i < u.length) {
                if (!isTokenChar(u[i])) { i++; continue }
                val s = i
                while (i < u.length && isTokenChar(u[i])) i++
                if (i - s >= 3) f(u.substring(s, i))
            }
        }

        internal fun domainMatches(host: String, domain: String): Boolean =
            host == domain || (host.length > domain.length && host.endsWith(domain) && host[host.length - domain.length - 1] == '.')

        private fun isSeparator(c: Char) = !(c.isLetterOrDigit() || c == '_' || c == '-' || c == '.' || c == '%')

        internal fun patternMatches(r: NetworkRule, url: String): Boolean {
            val p = r.pattern
            if (r.hostAnchored) {
                val hostStart = url.indexOf("://").let { if (it < 0) return false else it + 3 }
                var hostEnd = hostStart
                while (hostEnd < url.length && url[hostEnd] != '/' && url[hostEnd] != '?' && url[hostEnd] != '#' && url[hostEnd] != ':') hostEnd++
                var pos = hostStart
                while (pos < hostEnd) {
                    if (matchAt(p, 0, url, pos, r.endAnchored)) return true
                    val dot = url.indexOf('.', pos)
                    if (dot < 0 || dot >= hostEnd) break
                    pos = dot + 1
                }
                return false
            }
            if (r.startAnchored) return matchAt(p, 0, url, 0, r.endAnchored)
            // Unanchored: try positions where the leading literal appears.
            var litEnd = 0
            while (litEnd < p.length && p[litEnd] != '*' && p[litEnd] != '^') litEnd++
            if (litEnd == 0) {
                for (s in 0..url.length) if (matchAt(p, 0, url, s, r.endAnchored)) return true
                return false
            }
            val lit = p.substring(0, litEnd)
            var from = url.indexOf(lit)
            while (from >= 0) {
                if (matchAt(p, 0, url, from, r.endAnchored)) return true
                from = url.indexOf(lit, from + 1)
            }
            return false
        }

        private fun matchAt(p: String, pi0: Int, u: String, ui0: Int, endAnchored: Boolean): Boolean {
            var pi = pi0
            var ui = ui0
            while (true) {
                if (pi == p.length) return !endAnchored || ui == u.length
                val c = p[pi]
                when {
                    c == '*' -> {
                        while (pi < p.length && p[pi] == '*') pi++
                        if (pi == p.length) return true
                        for (k in ui..u.length) if (matchAt(p, pi, u, k, endAnchored)) return true
                        return false
                    }
                    c == '^' -> {
                        if (ui == u.length) { pi++; continue }
                        if (!isSeparator(u[ui])) return false
                        pi++; ui++
                    }
                    ui < u.length && u[ui] == c -> { pi++; ui++ }
                    else -> return false
                }
            }
        }

        fun toCss(selectors: List<String>): String =
            if (selectors.isEmpty()) "" else selectors.chunked(500).joinToString("\n") { it.joinToString(",") + "{display:none!important}" }
    }
}
