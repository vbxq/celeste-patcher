package gg.celeste.manager.installer.util

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Inflater

/** A few files out of a zip that stays where it is: its list is read, then only their parts of it */
class RemoteZip(private val read: (from: Long, to: Long) -> ByteArray, size: Long) {
    private class Entry(val name: String, val method: Int, val packed: Int, val size: Int, val header: Long, val span: Int)

    private val entries: Map<String, Entry>

    init {
        val tail = read(maxOf(0, size - TAIL), size).little()
        val end = (tail.limit() - 22 downTo 0).firstOrNull { tail.getInt(it) == 0x06054b50 } ?: throw IOException("no end of a zip")
        val length = tail.getInt(end + 12)
        val start = tail.getInt(end + 16).toLong() and 0xFFFFFFFFL
        val list = read(start, start + length).little()
        val found = HashMap<String, Entry>()
        var p = 0
        while (p + 46 <= length && list.getInt(p) == 0x02014b50) {
            val (name, extra, comment) = Triple(list.short(p + 28), list.short(p + 30), list.short(p + 32))
            val text = String(list.array(), p + 46, name)
            // the extra field beside the file may be longer than the one of the list: it pads the file to its alignment
            val span = 30 + name + extra + PADDING + list.getInt(p + 20)
            found[text] = Entry(text, list.short(p + 10), list.getInt(p + 20), list.getInt(p + 24), list.getInt(p + 42).toLong() and 0xFFFFFFFFL, span)
            p += 46 + name + extra + comment
        }
        entries = found
    }

    /** the files of [names] that are there; those that stand close together come in one go */
    fun files(names: Collection<String>): Map<String, ByteArray> {
        val out = HashMap<String, ByteArray>()
        val runs = ArrayList<MutableList<Entry>>()
        for (e in names.mapNotNull { entries[it] }.sortedBy { it.header }) {
            val last = runs.lastOrNull()?.last()
            if (last != null && e.header - (last.header + last.span) < GAP) runs.last() += e else runs += mutableListOf(e)
        }
        for (run in runs) {
            val start = run.first().header
            val part = read(start, run.last().let { it.header + it.span }).little()
            for (e in run) out[e.name] = unpack(e, part, (e.header - start).toInt())
        }
        return out
    }

    private fun unpack(e: Entry, part: ByteBuffer, at: Int): ByteArray {
        if (part.getInt(at) != 0x04034b50) throw IOException("${e.name} is not where the zip says")
        val data = at + 30 + part.short(at + 26) + part.short(at + 28)
        if (e.method == 0) return part.array().copyOfRange(data, data + e.packed)
        val out = ByteArray(e.size)
        val inflater = Inflater(true)
        try {
            inflater.setInput(part.array(), data, e.packed)
            var n = 0
            while (n < out.size) {
                val more = inflater.inflate(out, n, out.size - n)
                if (more == 0) throw IOException("${e.name} is cut short")
                n += more
            }
        } finally {
            inflater.end()
        }
        return out
    }

    companion object {
        private const val TAIL = 66_000L
        private const val PADDING = 4_096
        private const val GAP = 100_000

        private fun ByteArray.little() = ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN)
        private fun ByteBuffer.short(at: Int) = getShort(at).toInt() and 0xFFFF

        fun at(address: String): RemoteZip {
            val size = ask(address, 0, 1).let { (it, answer) ->
                answer.close()
                it.getHeaderField("Content-Range")?.substringAfterLast('/')?.toLongOrNull() ?: throw IOException("$address does not say how long it is")
            }
            return RemoteZip({ from, to ->
                val end = minOf(to, size)
                val (_, answer) = ask(address, from, end)
                val part = answer.use { it.readBytes() }
                if (part.size.toLong() != end - from) throw IOException("${part.size} bytes came instead of ${end - from}")
                part
            }, size)
        }

        // the address leads to another one made for this very question, so each part asks again
        private fun ask(address: String, from: Long, to: Long): Pair<HttpURLConnection, java.io.InputStream> {
            val c = URL(address).openConnection() as HttpURLConnection
            c.connectTimeout = 20_000
            c.readTimeout = 60_000
            c.setRequestProperty("Range", "bytes=$from-${to - 1}")
            c.setRequestProperty("Accept-Encoding", "identity")
            if (c.responseCode != 206) {
                c.disconnect()
                throw IOException("$address answered ${c.responseCode} to a part")
            }
            return c to c.inputStream
        }
    }
}
