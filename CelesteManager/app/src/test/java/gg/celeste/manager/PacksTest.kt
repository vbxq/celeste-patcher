package gg.celeste.manager

import gg.celeste.manager.installer.util.Packs
import gg.celeste.manager.installer.util.RemoteZip
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PacksTest {
    private val files = (0 until 40).associate { "res/raw/$it.mp3" to ByteArray(9_000 + it * 700) { n -> (n * it % 251).toByte() } }
    private val zip = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z ->
            files.entries.forEachIndexed { n, (name, bytes) ->
                z.putNextEntry(ZipEntry(name).apply {
                    if (n % 2 == 0) {
                        method = ZipEntry.STORED
                        size = bytes.size.toLong()
                        crc = CRC32().apply { update(bytes) }.value
                    }
                })
                z.write(bytes)
            }
        }
    }.toByteArray()

    private fun remote(log: MutableList<Long> = mutableListOf()) = RemoteZip({ from, to ->
        log += to - from
        zip.copyOfRange(from.toInt(), minOf(to.toInt(), zip.size))
    }, zip.size.toLong())

    @Test
    fun filesComeOutOfAZipThatWasNotFetchedWhole() {
        val wanted = listOf("res/raw/0.mp3", "res/raw/1.mp3", "res/raw/39.mp3", "res/raw/none.mp3")
        val found = remote().files(wanted)
        assertEquals(wanted.dropLast(1).toSet(), found.keys)
        for ((name, bytes) in found) assertArrayEquals(name, files[name], bytes)
    }

    @Test
    fun aFileWithAnotherSumIsRefused() {
        val packs = Packs("1", mapOf("assets/sounds/1.mp3" to Packs.Part("res/raw/1.mp3", "0".repeat(64))))
        assertThrows(IllegalStateException::class.java) { packs.checked(packs.files(remote())) }
    }

    @Test
    fun theListNamesTheFourPacksOfTheShop() {
        val packs = Packs.read(File("src/main/assets/packs.json").readText())
        assertEquals(setOf("sounds", "fonts", "packs"), packs.sums.keys.map { it.split('/')[1] }.toSet())
        assertEquals(setOf("lottie", "emoji_terms"), packs.whole.keys)
    }

    @Test
    fun aPackIsMadeOfTheTextOurHostKeeps() {
        val zip = Packs.zipped("""{"a.lottiejson":"{\"v\":1}","b.jsona":"{\"coeur\":[\"\u2764\"]}"}""".encodeToByteArray())
        val read = RemoteZip({ from, to -> zip.copyOfRange(from.toInt(), minOf(to.toInt(), zip.size)) }, zip.size.toLong()).files(listOf("a.lottiejson", "b.jsona"))
        assertEquals(mapOf("a.lottiejson" to "{\"v\":1}", "b.jsona" to "{\"coeur\":[\"\u2764\"]}"), read.mapValues { it.value.decodeToString() })
    }

    /** asks the tracker, so only when told: PACKS_ONLINE=1 */
    @Test
    fun theFilesOfTheListAreStillAtTheTracker() {
        assumeTrue("PACKS_ONLINE is not set", System.getenv("PACKS_ONLINE") != null)
        val packs = Packs.read(File("src/main/assets/packs.json").readText())
        assertEquals(packs.files.keys, packs.checked(packs.files(RemoteZip.at("https://tracker.vendetta.rocks/tracker/download/${packs.version}/base"))).keys)
    }
}
