package tv.amiro.core.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class ReleaseInfo(val version: String, val apkUrl: String, val notes: String)

private const val DAY_MS = 24L * 60 * 60 * 1000

/** Parses GitHub's `releases/latest` response. */
fun parseLatestRelease(json: String): ReleaseInfo? = runCatching {
    val o = Json.parseToJsonElement(json).jsonObject
    val tag = o["tag_name"]?.jsonPrimitive?.contentOrNull ?: return null
    val apk = o["assets"]?.jsonArray?.map { it.jsonObject }?.firstOrNull { a: JsonObject ->
        a["name"]?.jsonPrimitive?.contentOrNull?.endsWith(".apk", ignoreCase = true) == true
    } ?: return null
    val url = apk["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: return null
    ReleaseInfo(tag.removePrefix("v").removePrefix("V"), url, o["body"]?.jsonPrimitive?.contentOrNull ?: "")
}.getOrNull()

private fun parts(v: String): List<Int>? {
    val core = v.trim().substringBefore('-').substringBefore('+')
    if (core.isEmpty()) return null
    return core.split('.').map { it.toIntOrNull() ?: return null }
}

fun isNewer(candidate: String, current: String): Boolean {
    val a = parts(candidate) ?: return false
    val b = parts(current) ?: return true
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}

fun shouldCheck(now: Long, lastCheckAt: Long): Boolean = now < lastCheckAt || now - lastCheckAt >= DAY_MS
