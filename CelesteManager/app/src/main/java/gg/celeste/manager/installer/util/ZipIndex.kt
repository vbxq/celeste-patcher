package gg.celeste.manager.installer.util

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

object ZipIndex {
    // android maps a library straight out of the apk, where a page is 4 or 16 KB
    private const val PAGE = 16_384L
    private const val TAIL = 66_000L

    private class Entry(val at: Int, val length: Int, val name: String, val start: Long)

    /**
     * Takes the files [unwanted] says out of [zip], which gets shorter by them: those behind move up by whole pages, so each keeps its
     * alignment. Returns their names.
     */
    fun drop(zip: File, unwanted: (name: String) -> Boolean): List<String> = RandomAccessFile(zip, "rw").use { raf ->
        val tail = raf.read(maxOf(0, raf.length() - TAIL), raf.length())
        val end = (tail.limit() - 22 downTo 0).firstOrNull { tail.getInt(it) == 0x06054b50 } ?: throw IOException("${zip.name} has no end of a zip")
        val listAt = tail.getInt(end + 16).toLong() and 0xFFFFFFFFL
        val list = raf.read(listAt, listAt + tail.getInt(end + 12))

        val entries = ArrayList<Entry>()
        var p = 0
        while (p + 46 <= list.limit() && list.getInt(p) == 0x02014b50) {
            val name = list.short(p + 28)
            val length = 46 + name + list.short(p + 30) + list.short(p + 32)
            entries += Entry(p, length, String(list.array(), p + 46, name), list.getInt(p + 42).toLong() and 0xFFFFFFFFL)
            p += length
        }
        val (dropped, kept) = entries.partition { unwanted(it.name) }
        if (dropped.isEmpty()) return@use emptyList()

        val places = entries.sortedBy { it.start }
        val ends = places.indices.associate { places[it] to (places.getOrNull(it + 1)?.start ?: listAt) }
        var to = 0L
        for (entry in kept.sortedBy { it.start }) {
            to += Math.floorMod(entry.start - to, PAGE)
            raf.moveUp(entry.start, to, ends.getValue(entry) - entry.start)
            list.putInt(entry.at + 42, to.toInt())
            to += ends.getValue(entry) - entry.start
        }
        raf.seek(to)
        for (entry in kept) raf.write(list.array(), entry.at, entry.length)
        val last = ByteBuffer.wrap(tail.array().copyOfRange(end, tail.limit())).order(ByteOrder.LITTLE_ENDIAN)
        last.putShort(8, kept.size.toShort()).putShort(10, kept.size.toShort()).putInt(12, kept.sumOf { it.length }).putInt(16, to.toInt())
        raf.write(last.array())
        raf.setLength(raf.filePointer)
        dropped.map { it.name }
    }

    private fun RandomAccessFile.moveUp(from: Long, to: Long, length: Long) {
        if (from == to) return
        val buffer = ByteArray(1 shl 20)
        var done = 0L
        while (done < length) {
            val n = minOf(buffer.size.toLong(), length - done).toInt()
            seek(from + done)
            readFully(buffer, 0, n)
            seek(to + done)
            write(buffer, 0, n)
            done += n
        }
    }

    private fun RandomAccessFile.read(from: Long, to: Long): ByteBuffer {
        val bytes = ByteArray((to - from).toInt())
        seek(from)
        readFully(bytes)
        return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    }

    private fun ByteBuffer.short(at: Int) = getShort(at).toInt() and 0xFFFF
}
