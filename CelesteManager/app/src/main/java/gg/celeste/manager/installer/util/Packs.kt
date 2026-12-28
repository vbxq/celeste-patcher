package gg.celeste.manager.installer.util

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * What Google's shop brings after an installation, and only to its own, listed with its sums in assets/packs.json:
 * [files], sounds and fonts, are taken from the last version of Discord that still had them inside. Their packs are named in the manifest as
 * "fused modules", and the app reads them where a pack of the shop would be;
 * [whole] packs, animations and the words of emojis, were in the code of that version and are kept by our media host, each as one text of
 * all its files under the name of its sum. CelesteXposed puts them where the shop's library keeps what it brought, the only place the app
 * opens them from.
 */
@Serializable
class Packs(val version: String, val files: Map<String, Part>, val whole: Map<String, Whole> = emptyMap()) {
    @Serializable
    class Part(val at: String, val sha256: String)

    @Serializable
    class Whole(val sha256: String) {
        val url get() = "https://media.celeste.gg/assets/content/$sha256"
    }

    /** each file as it is fetched, by its place in the app, and its sum */
    val sums: Map<String, String> get() = files.mapValues { it.value.sha256 } + whole.entries.associate { (name, it) -> place(name) to it.sha256 }

    fun files(zip: RemoteZip): Map<String, ByteArray> {
        val found = zip.files(files.values.map { it.at })
        return files.entries.mapNotNull { (to, part) -> found[part.at]?.let { to to it } }.toMap()
    }

    /** throws when one is not the file it should be */
    fun checked(found: Map<String, ByteArray>): Map<String, ByteArray> = found.onEach { (to, bytes) ->
        val sum = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        check(sum == sums[to]) { "$to is not the file it should be" }
    }

    companion object {
        fun place(whole: String) = "assets/packs/$whole.zip"

        /** the zip the app opens, out of the text our host keeps */
        fun zipped(text: ByteArray): ByteArray = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                for ((name, content) in Json.decodeFromString<Map<String, String>>(text.decodeToString())) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(content.encodeToByteArray())
                }
            }
        }.toByteArray()
        fun read(json: String) = Json.decodeFromString<Packs>(json)
    }
}
