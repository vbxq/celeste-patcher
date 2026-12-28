package gg.celeste.manager.installer.util

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/**
 * The strings of a Hermes bundle. The name in the sentences a person reads is found by what a string is, never by its place,
 * so it holds for any version of the app: the same rules as tools/hermes_text.py of the iPhone's kit.
 */
class HermesText(val data: ByteArray) {
    private val ints = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
    private val hashes: Int
    private val store: Int
    private val offsets: IntArray
    private val sizes: IntArray // bytes
    private val wide: BooleanArray
    private val identifier: BooleanArray

    /** a place is an offset in the file and the bytes of a letter, 1 or 2 */
    data class Spot(val at: Int, val step: Int)

    init {
        require(data.size > 148 && ints.getLong(0) == MAGIC) { "no hermes bytecode" }
        val functionHeader = when (val version = ints.getInt(8)) {
            96 -> 16
            98 -> 12
            else -> error("hermes $version is not known")
        }
        require(ints.getInt(32) == data.size) { "the header has another form" }
        val functions = ints.getInt(40)
        val kindCount = ints.getInt(44)
        val identifiers = ints.getInt(48)
        val strings = ints.getInt(52)
        val overflows = ints.getInt(56)
        val kinds = 128 + functionHeader * functions
        hashes = kinds + 4 * kindCount
        val table = hashes + 4 * identifiers
        val over = table + 4 * strings
        store = (over + 8 * overflows + 3) and 3.inv()

        identifier = BooleanArray(strings)
        var next = 0
        repeat(kindCount) {
            val entry = ints.getInt(kinds + 4 * it)
            val end = next + (entry and Int.MAX_VALUE)
            if (entry < 0) identifier.fill(true, next, end)
            next = end
        }
        require(next == strings && identifier.count { it } == identifiers) { "the table of strings has another form" }

        offsets = IntArray(strings)
        sizes = IntArray(strings)
        wide = BooleanArray(strings)
        for (i in 0 until strings) {
            val entry = ints.getInt(table + 4 * i)
            wide[i] = entry and 1 == 1
            offsets[i] = entry ushr 1 and 0x7FFFFF
            sizes[i] = entry ushr 24
            if (sizes[i] == 255) {
                val far = over + 8 * offsets[i]
                offsets[i] = ints.getInt(far)
                sizes[i] = ints.getInt(far + 4)
            }
            if (wide[i]) sizes[i] *= 2
        }
    }

    val count get() = offsets.size
    fun isIdentifier(i: Int) = identifier[i]
    fun text(i: Int) = String(data, store + offsets[i], sizes[i], if (wide[i]) Charsets.UTF_16LE else Charsets.ISO_8859_1)

    /** where [name] stands in the sentences; one whose letters another kind of string reads too is left as it is */
    fun sentences(name: String): List<Spot> {
        val held = HashMap<Int, String>()
        val narrow = name.toByteArray(Charsets.ISO_8859_1)
        val broad = name.toByteArray(Charsets.UTF_16LE)
        for (i in 0 until count) if (holds(i, if (wide[i]) broad else narrow)) held[i] = text(i)
        val readable = held.filter { (i, text) -> !identifier[i] && isSentence(text) }

        class Sentence(val string: Int, val spots: List<Spot>)
        val found = readable.map { (i, text) ->
            val step = if (wide[i]) 2 else 1
            Sentence(i, Regex.fromLiteral(name).findAll(text).map { Spot(offsets[i] + it.range.first * step, step) }.toList())
        }
        val all = found.flatMap { s -> s.spots.map { it to s } }.sortedBy { it.first.at }
        val shared = HashSet<Sentence>()
        val longest = 2 * name.length
        for (j in 0 until count) {
            if (sizes[j] == 0 || j in readable) continue
            val end = offsets[j] + sizes[j]
            var k = all.binarySearch { it.first.at.compareTo(offsets[j] - longest) }.let { if (it < 0) -it - 1 else it }
            while (k > 0 && all[k - 1].first.at >= offsets[j] - longest) k--
            while (k < all.size && all[k].first.at < end) {
                val (spot, sentence) = all[k++]
                if (spot.at + name.length * spot.step > offsets[j]) shared += sentence
            }
        }
        return found.filter { it !in shared }.flatMap { it.spots }.distinct().sortedBy { it.at }.map { Spot(store + it.at, it.step) }
    }

    private fun holds(i: Int, name: ByteArray): Boolean {
        val from = store + offsets[i]
        val step = if (wide[i]) 2 else 1
        for (at in from..from + sizes[i] - name.size step step) {
            var n = 0
            while (n < name.size && data[at + n] == name[n]) n++
            if (n == name.size) return true
        }
        return false
    }

    /**
     * Writes [to] over every [from] of the file, whose length it has. A name of the program that shares those letters changes everywhere
     * at once; its hash, kept beside it, has to follow. Returns the places changed.
     */
    fun replaceEverywhere(from: String, to: String): List<IntArray> {
        val old = from.toByteArray(Charsets.US_ASCII)
        val new = to.toByteArray(Charsets.US_ASCII)
        require(old.size == new.size) { "'$from' and '$to' do not have the same length" }
        val changed = ArrayList<IntArray>()
        var at = 0
        while (at <= data.size - old.size) {
            var n = 0
            while (n < old.size && data[at + n] == old[n]) n++
            if (n < old.size) {
                at++
                continue
            }
            new.copyInto(data, at)
            changed += intArrayOf(at, new.size)
            at += new.size
        }
        var nth = 0
        val places = changed.map { it[0] }
        for (i in 0 until count) {
            if (!identifier[i]) continue
            val hash = hashes + 4 * nth++
            val start = store + offsets[i]
            if (places.any { it < start + sizes[i] && it + new.size > start }) {
                ints.putInt(hash, hash(i))
                changed += intArrayOf(hash, 4)
            }
        }
        return changed
    }

    fun hash(i: Int): Int {
        var h = 0
        val start = store + offsets[i]
        for (at in start until start + sizes[i] step if (wide[i]) 2 else 1) {
            val letter = if (wide[i]) ints.getShort(at).toInt() and 0xFFFF else data[at].toInt() and 0xFF
            h = (h + letter) * 1025
            h = h xor (h ushr 6)
        }
        return h
    }

    /** the hash kept for the [nth] identifier */
    fun keptHash(nth: Int) = ints.getInt(hashes + 4 * nth)

    fun write(spots: List<Spot>, name: String): List<IntArray> = spots.map { (at, step) ->
        val letters = name.toByteArray(if (step == 2) Charsets.UTF_16LE else Charsets.ISO_8859_1)
        letters.copyInto(data, at)
        intArrayOf(at, letters.size)
    }

    /** a bundle ends with the sum of what stands before */
    fun sign(): IntArray {
        val md = MessageDigest.getInstance("SHA-1")
        md.update(data, 0, data.size - 20)
        md.digest().copyInto(data, data.size - 20)
        return intArrayOf(data.size - 20, 20)
    }

    companion object {
        private const val MAGIC = 0x1F1903C103BC1FC6L

        private val CODE = Regex("=>|\\bfunction\\b|\\breturn\\b|\\{\\{|\\}\\);|\\bconst |</?[a-z]+[ >]|\\bvar |__closure|;\\s*$")
        private val ON_THE_WIRE = Regex("Discord (?:iOS|Android|Client|client|Web|Embedded)")
        private val ADDRESS = Regex("https?://|wss?://")
        private val FILE = Regex("\\.(?:tsx?|jsx?|js|png|webp|svg|json|lottie\\w*|riv|mp3)$|^(?:\\.\\./|\\./|@|/|modules/|assets/)")
        private val ONE_WORD = Regex("[A-Za-z0-9_$.:/#@%+=?&~*-]+")
        private val STOP = Regex("[a-z][.!?]$")
        private val HEADER = Regex("^(?:X-|Mozilla|Content-)|User-Agent|/\\d+\\.\\d+")
        private val FOR_DEVELOPERS = Regex("^\\[[A-Za-z]|\\b(?:undefined|null|Error:|DEPRECATED|TODO|must be|expected|invariant|not initialized)\\b")
        private val END = Regex("[.!?…。！？]$")

        /** what a person reads, and not the name of a module, an event, a header, an address or a line of code */
        fun isSentence(text: String): Boolean {
            val spaced = text.any { it.isWhitespace() }
            return when {
                CODE.containsMatchIn(text) || ON_THE_WIRE.matches(text) -> false
                text.first() in "^(" && text.last() in "$)" -> false
                !spaced && ADDRESS.containsMatchIn(text) -> false
                FILE.containsMatchIn(text) -> false
                ONE_WORD.matches(text) && !STOP.containsMatchIn(text) -> false
                HEADER.containsMatchIn(text) || FOR_DEVELOPERS.containsMatchIn(text) -> false
                else -> spaced || END.containsMatchIn(text) || text.any { it.code > 127 }
            }
        }
    }
}
