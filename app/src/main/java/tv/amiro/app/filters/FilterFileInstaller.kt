package tv.amiro.app.filters

import tv.amiro.core.filter.FilterEngine
import java.io.File

/** Installs a downloaded filter list only if it really is one (more than 1,000 parsed rules); otherwise keeps the old file. */
class FilterFileInstaller(private val dir: File) {
    fun install(name: String, text: String): Boolean {
        val head = text.take(1024).trimStart().lowercase()
        if (head.startsWith("<") || head.contains("<html")) return false
        val engine = FilterEngine.build(listOf(text.lineSequence()))
        if (engine.networkRuleCount + engine.cosmeticRuleCount <= MIN_RULES) return false
        dir.mkdirs()
        val tmp = File(dir, "$name.tmp")
        tmp.writeText(text)
        val target = File(dir, name)
        if (!tmp.renameTo(target)) {
            target.delete()
            if (!tmp.renameTo(target)) { tmp.delete(); return false }
        }
        return true
    }

    companion object { const val MIN_RULES = 1000 }
}
