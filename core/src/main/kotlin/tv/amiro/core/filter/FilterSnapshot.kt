package tv.amiro.core.filter

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * A compact binary copy of a built [FilterEngine]'s rules, so the app can skip re-parsing the text lists at every
 * launch. [read] returns null for anything that is not a complete snapshot of the current [VERSION] with the
 * same [fingerprint], so callers fall back to parsing the text.
 */
object FilterSnapshot {
    const val VERSION = 1
    private const val MAGIC = 0x414D4653 // "AMFS"

    fun write(engine: FilterEngine, fingerprint: String, out: OutputStream) {
        val d = DataOutputStream(out)
        d.writeInt(MAGIC)
        d.writeInt(VERSION)
        d.writeUTF(fingerprint)
        val network = engine.networkRules()
        d.writeInt(network.size)
        for (r in network) {
            d.writeUTF(r.pattern)
            var flags = 0
            if (r.hostAnchor) flags = flags or 1
            if (r.startAnchor) flags = flags or 2
            if (r.endAnchor) flags = flags or 4
            if (r.exception) flags = flags or 8
            if (r.important) flags = flags or 16
            if (r.thirdParty == true) flags = flags or 32
            if (r.thirdParty == false) flags = flags or 64
            d.writeByte(flags)
            d.writeInt(r.typeMask)
            writeSet(d, r.includeDomains)
            writeSet(d, r.excludeDomains)
        }
        val cosmetic = engine.cosmeticRules()
        d.writeInt(cosmetic.size)
        for (r in cosmetic) {
            d.writeUTF(r.selector)
            writeSet(d, r.include)
            writeSet(d, r.exclude)
        }
        d.writeInt(MAGIC)
        d.flush()
    }

    fun read(input: InputStream, fingerprint: String): FilterEngine? = runCatching {
        val d = DataInputStream(input)
        if (d.readInt() != MAGIC || d.readInt() != VERSION || d.readUTF() != fingerprint) return null
        val n = d.readInt()
        val network = ArrayList<NetworkRule>(n)
        repeat(n) {
            val pattern = d.readUTF()
            val flags = d.readByte().toInt()
            val typeMask = d.readInt()
            val thirdParty = when {
                flags and 32 != 0 -> true
                flags and 64 != 0 -> false
                else -> null
            }
            network.add(NetworkRule(pattern, flags and 1 != 0, flags and 2 != 0, flags and 4 != 0, flags and 8 != 0,
                flags and 16 != 0, thirdParty, readSet(d), readSet(d), typeMask))
        }
        val c = d.readInt()
        val cosmetic = ArrayList<CosmeticRule>(c)
        repeat(c) { cosmetic.add(CosmeticRule(d.readUTF(), readSet(d), readSet(d))) }
        if (d.readInt() != MAGIC) return null
        FilterEngine.fromRules(network, cosmetic)
    }.getOrNull()

    private fun writeSet(d: DataOutputStream, set: Set<String>) {
        d.writeShort(set.size)
        set.forEach { d.writeUTF(it) }
    }

    private fun readSet(d: DataInputStream): Set<String> {
        val n = d.readUnsignedShort()
        if (n == 0) return emptySet()
        val s = HashSet<String>(n * 2)
        repeat(n) { s.add(d.readUTF()) }
        return s
    }
}
