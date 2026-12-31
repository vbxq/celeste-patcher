package gg.celeste.signed

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

class NotOurs(why: String) : Exception(why)

/** What a release says of its files, once one of our keys was found to have signed it. [rank]: the later key of keys.txt outranks the first */
class SignedList private constructor(val version: String, val rank: Int, private val files: List<Entry>, private val list: ByteArray, private val signature: String) {
    class Entry(val name: String, val size: Long, val sha256: String, val number: Long) {
        fun check(body: InputStream) {
            val digest = MessageDigest.getInstance("SHA-256")
            var size = 0L
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val n = body.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
                size += n
            }
            if (size != this.size || digest.digest().joinToString("") { "%02x".format(it) } != sha256) throw NotOurs("$name is not the file that was signed")
        }

        fun check(file: File) = file.inputStream().use { check(it) }
    }

    /** where this release, and no later one, has the file */
    fun address(entry: Entry) = "$RELEASES/download/v$version/${entry.name}"

    fun isAbove(other: SignedList): Boolean {
        if (rank != other.rank) return rank > other.rank
        val (mine, theirs) = listOf(version, other.version).map { it.split(".").map(String::toInt) }
        val at = mine.indices.firstOrNull { mine[it] != theirs[it] } ?: return false
        return mine[at] > theirs[at]
    }

    fun isOf(list: ByteArray) = this.list.contentEquals(list)

    /** the signature and the list in one file, replaced in one gesture */
    fun write(to: File) = replace(to, "$signature\n".toByteArray() + list)

    fun file(name: String) = files.firstOrNull { it.name == name } ?: throw NotOurs("the list of $version has no $name")

    companion object {
        private const val RELEASES = "https://github.com/vbxq/celeste-patcher/releases"
        const val NEWEST = "$RELEASES/latest/download/"
        const val LIST = "celeste.json"
        const val SIGNATURE = "celeste.json.sig"
        const val LONGEST = 65536L
        private val VERSION = Regex("""\d{1,9}\.\d{1,9}\.\d{1,9}""")
        private val HEX = Regex("[0-9a-f]{128}")

        fun open(list: ByteArray, signature: String, product: String, keys: List<String>) = open(list, signature, listOf(product), keys)

        fun open(list: ByteArray, signature: String, products: List<String>, keys: List<String>): SignedList {
            val sign = signature.trim()
            if (!HEX.matches(sign)) throw NotOurs("the list has no signature")
            val rank = keys.indexOfFirst { Ed25519.signed(bytes(it), list, bytes(sign)) }
            if (rank < 0) throw NotOurs("the list is not signed by Celeste")
            return try {
                val root = Json.parseToJsonElement(String(list, Charsets.UTF_8)).jsonObject
                fun JsonElement?.text() = this!!.jsonPrimitive.content
                if (root["product"].text() !in products) throw NotOurs("the list is for ${root["product"].text()}")
                val version = root["version"].text()
                if (!VERSION.matches(version)) throw NotOurs("the list has no version")
                SignedList(version, rank, root["files"]!!.jsonArray.map { it.jsonObject }.map {
                    Entry(it["name"].text(), it["size"]!!.jsonPrimitive.long, it["sha256"].text(), it["number"]!!.jsonPrimitive.long)
                }, list, sign)
            } catch (e: NotOurs) {
                throw e
            } catch (e: Exception) {
                throw NotOurs("the list can not be read: $e")
            }
        }

        fun read(from: File, products: List<String>, keys: List<String>): SignedList {
            val all = from.readBytes()
            val end = all.indexOf('\n'.code.toByte())
            if (end < 0) throw NotOurs("${from.name} is cut")
            return open(all.copyOfRange(end + 1, all.size), String(all, 0, end), products, keys)
        }

        fun replace(file: File, body: ByteArray) {
            val new = File(file.parentFile, "${file.name}.new")
            new.outputStream().use {
                it.write(body)
                it.fd.sync()
            }
            if (!new.renameTo(file)) throw java.io.IOException("${file.name} can not be written")
        }

        private fun bytes(hex: String) = ByteArray(hex.length / 2) { hex.substring(2 * it, 2 * it + 2).toInt(16).toByte() }
    }
}

/**
 * The highest key that has signed a list this copy believed, in a [file] of its own: nothing that forgets a script or a release forgets it.
 * The key itself is written, not its place, which moves when a key is retired.
 */
class Believed(private val file: File, private val product: String, private val keys: List<String>) {
    fun rank() = if (file.exists()) keys.indexOf(file.readText().trim()).coerceAtLeast(0) else 0

    fun open(list: ByteArray, signature: String): SignedList {
        val opened = SignedList.open(list, signature, product, keys)
        val seen = rank()
        if (opened.rank < seen) throw NotOurs("the list is signed by a key that is not used any more")
        if (opened.rank > seen) SignedList.replace(file, keys[opened.rank].toByteArray())
        return opened
    }
}

/**
 * One file of a release, kept in [folder] with the signed list it came with. The list names the file by its sum and is replaced in one
 * gesture: whatever stops the writing, what was kept before is still whole. Every reading looks at the signature and the sum again.
 */
class Kept(private val folder: File, private val name: String, private val products: List<String>, private val keys: List<String>) {
    class Held(val file: File, val list: SignedList, val entry: SignedList.Entry)

    private val words = File(folder, "$name.signed")

    private fun held(list: SignedList) = list.file(name).let { Held(File(folder, "${it.sha256.take(16)}-$name"), list, it) }

    /** null: nothing is kept that may be used, [fault] is told why when something was there */
    fun now(fault: (Throwable) -> Unit = {}): Held? = try {
        if (words.exists()) held(SignedList.read(words, products, keys)).also { it.entry.check(it.file) } else null
    } catch (e: Exception) {
        fault(e)
        null
    }

    /** what a list offers, null when it is not above what is [held] */
    fun offer(list: SignedList, held: Held?): Held? {
        val offer = held(list)
        val above = held == null || list.rank > held.list.rank || list.rank == held.list.rank && offer.entry.number > held.entry.number
        return offer.takeIf { above }
    }

    /** the file is looked at before anything of it is in its place; the one of [held] stays until the next, it may be running */
    fun keep(offer: Held, body: ByteArray, held: Held?): File {
        offer.entry.check(body.inputStream())
        folder.mkdirs()
        SignedList.replace(offer.file, body)
        offer.list.write(words)
        clear(offer.file, held?.file)
        return offer.file
    }

    fun forget() {
        words.delete()
        clear()
    }

    private fun clear(vararg but: File?) {
        for (old in folder.listFiles().orEmpty()) if (old.name.endsWith("-$name") && old !in but) old.delete()
    }
}
