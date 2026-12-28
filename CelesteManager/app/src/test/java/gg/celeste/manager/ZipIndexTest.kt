package gg.celeste.manager

import gg.celeste.manager.installer.util.ZipIndex
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class ZipIndexTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun starts(zip: File, names: Collection<String>, data: Map<String, ByteArray>): Map<String, Int> {
        val all = String(zip.readBytes(), Charsets.ISO_8859_1)
        return names.associateWith { all.indexOf(String(data.getValue(it), Charsets.ISO_8859_1)) }
    }

    @Test
    fun aDroppedFileLeavesNoRoomAndTheOthersKeepTheirAlignment() = dropped("lib/x86_64/lib1.so", "lib/x86_64/lib2.so")

    @Test
    fun theFirstAndTheLastFileGoToo() = dropped("lib/x86_64/lib0.so", "lib/x86_64/lib6.so")

    private fun dropped(vararg names: String) {
        val files = (0 until 7).associate { "lib/x86_64/lib$it.so" to ByteArray(60_000 + it * 777) { n -> (n * n / (it + 3)).toByte() } }
        val zip = folder.newFile("libs.apk")
        ZipOutputStream(zip.outputStream()).use { out ->
            for ((name, bytes) in files) {
                out.putNextEntry(ZipEntry(name).apply {
                    method = ZipEntry.STORED
                    size = bytes.size.toLong()
                    crc = CRC32().apply { update(bytes) }.value
                })
                out.write(bytes)
            }
        }
        val before = starts(zip, files.keys, files)
        val length = zip.length()
        val gone = names.toList()

        assertEquals(gone, ZipIndex.drop(zip) { it in gone })

        val left = files.keys - gone.toSet()
        ZipFile(zip).use { read ->
            assertEquals(left, read.entries().asSequence().map { it.name }.toSet())
            for (name in left) assertArrayEquals(name, files[name], read.getInputStream(read.getEntry(name)).readBytes())
        }
        val after = starts(zip, left, files)
        for (name in left) assertEquals(name, before.getValue(name) % 16_384, after.getValue(name) % 16_384)
        assertTrue("$length -> ${zip.length()}", zip.length() < length - gone.sumOf { files.getValue(it).size } + 16_384)
    }

    @Test
    fun nothingToDropLeavesTheFileAsItIs() {
        val zip = folder.newFile("one.apk")
        ZipOutputStream(zip.outputStream()).use { it.putNextEntry(ZipEntry("a")); it.write(1) }
        val before = zip.readBytes()
        assertEquals(emptyList<String>(), ZipIndex.drop(zip) { it == "b" })
        assertArrayEquals(before, zip.readBytes())
    }
}
