package tv.amiro.core.filter

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * A compact binary copy of a built [FilterEngine], so the app can skip parsing the text lists at every launch.
 * [read] returns null for anything that is not a complete snapshot of this [VERSION] with the same
 * [fingerprint]; callers then parse the text again.
 */
object FilterSnapshot {
    const val VERSION = 1
    private const val MAGIC = 0x414D4653 // "AMFS"

    fun write(engine: FilterEngine, fingerprint: String, out: OutputStream) {
        val p = engine.parts()
        val d = DataOutputStream(out)
        d.writeInt(MAGIC)
        d.writeInt(VERSION)
        d.writeUTF(fingerprint)
        d.writeInt(p.network.size)
        for (r in p.network) {
            d.writeUTF(r.pattern)
            var flags = 0
            if (r.hostAnchored) flags = flags or 1
            if (r.startAnchored) flags = flags or 2
            if (r.endAnchored) flags = flags or 4
            if (r.exception) flags = flags or 8
            if (r.important) flags = flags or 16
            if (r.thirdParty == true) flags = flags or 32
            if (r.thirdParty == false) flags = flags or 64
            d.writeByte(flags)
            d.writeInt(r.typeMask)
            writeList(d, r.includeDomains)
            writeList(d, r.excludeDomains)
        }
        writeList(d, p.generic)
        d.writeInt(p.scoped.size)
        for (r in p.scoped) {
            d.writeUTF(r.selector)
            writeList(d, r.includeDomains)
            writeList(d, r.excludeDomains)
        }
        d.writeInt(p.exceptions.size)
        for ((sel, domains) in p.exceptions) {
            d.writeUTF(sel)
            writeList(d, domains)
        }
        writeList(d, p.genericHide)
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
            val third = when {
                flags and 32 != 0 -> true
                flags and 64 != 0 -> false
                else -> null
            }
            network += NetworkRule(pattern, flags and 1 != 0, flags and 2 != 0, flags and 4 != 0, flags and 8 != 0,
                flags and 16 != 0, third, readList(d), readList(d), typeMask)
        }
        val generic = readList(d)
        val sc = d.readInt()
        val scoped = ArrayList<CosmeticRule>(sc)
        repeat(sc) { scoped += CosmeticRule(d.readUTF(), readList(d), readList(d)) }
        val ec = d.readInt()
        val exceptions = HashMap<String, List<String>>(ec * 2)
        repeat(ec) { exceptions[d.readUTF()] = readList(d) }
        val genericHide = readList(d)
        if (d.readInt() != MAGIC) return null
        FilterEngine.fromParts(FilterEngine.Parts(network, generic, scoped, exceptions, genericHide))
    }.getOrNull()

    private fun writeList(d: DataOutputStream, list: List<String>) {
        d.writeInt(list.size)
        list.forEach { d.writeUTF(it) }
    }

    private fun readList(d: DataInputStream): List<String> {
        val n = d.readInt()
        if (n == 0) return emptyList()
        val out = ArrayList<String>(n)
        repeat(n) { out += d.readUTF() }
        return out
    }
}
