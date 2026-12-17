package app.nova.os.update

/** Vergleicht Versionen der Form x.y.z (auch in Tags wie "v0.2.0"). Nach DiPlay (GPL-3.0). */
object UpdateVersion {
    private val TRIPLE = Regex("(\\d+)\\.(\\d+)\\.(\\d+)")

    fun parse(value: String): Triple<Int, Int, Int>? =
        TRIPLE.find(value)?.let { m -> Triple(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }

    fun isNewer(remote: String, installed: String): Boolean {
        val target = parse(remote) ?: return false
        val current = parse(installed) ?: return true
        if (target.first != current.first) return target.first > current.first
        if (target.second != current.second) return target.second > current.second
        return target.third > current.third
    }
}
