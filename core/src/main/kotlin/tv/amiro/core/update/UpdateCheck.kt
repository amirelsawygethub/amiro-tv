package tv.amiro.core.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class ReleaseInfo(val version: String, val apkUrl: String, val notes: String)

private const val DAY_MS = 24L * 60 * 60 * 1000

/** Parses GitHub's `releases/latest` JSON. Returns null when there is no `.apk` asset or the JSON is invalid. */
fun parseLatestRelease(json: String): ReleaseInfo? = try {
    val root = Json.parseToJsonElement(json).jsonObject
    val tag = root["tag_name"]?.jsonPrimitive?.contentOrNull ?: return null
    val apk = root["assets"]?.jsonArray
        ?.map { it.jsonObject }
        ?.firstOrNull { (it.str("name") ?: "").endsWith(".apk", ignoreCase = true) }
        ?.str("browser_download_url")
        ?: return null
    ReleaseInfo(tag.removePrefix("v"), apk, root.str("body") ?: "")
} catch (e: Exception) {
    null
}

private fun JsonObject.str(key: String) = this[key]?.jsonPrimitive?.contentOrNull

private fun parts(v: String): List<Int>? {
    val core = v.trim().removePrefix("v").substringBefore('-').substringBefore('+')
    val p = core.split('.')
    if (p.isEmpty() || p.size > 4) return null
    return p.map { it.toIntOrNull() ?: return null }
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

fun shouldCheck(now: Long, lastCheckAt: Long): Boolean = now - lastCheckAt >= DAY_MS
