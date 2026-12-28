package gg.celeste.manager.installer.util

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest

/**
 * Sounds and fonts that Google's shop brings after an installation, and only to its own: they stand in assets/packs.json with their sums, and
 * are taken from the last version of Discord that still had them inside. Named as "fused modules", they are read where a pack of the shop would be.
 */
@Serializable
class Packs(val version: String, val files: Map<String, Part>) {
    @Serializable
    class Part(val at: String, val sha256: String)

    val names get() = files.keys.map { it.removePrefix("assets/").substringBefore('/') }.distinct()

    /** the files in their new places */
    fun from(zip: RemoteZip): Map<String, ByteArray> {
        val found = zip.files(files.values.map { it.at })
        return check { found[files.getValue(it).at] }
    }

    /** one that is missing, or whose sum is not the known one, is refused */
    fun check(read: (path: String) -> ByteArray?): Map<String, ByteArray> = files.mapValues { (to, part) ->
        val bytes = read(to) ?: error("${part.at} is not in $version")
        val sum = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        check(sum == part.sha256) { "$to is not the file it should be" }
        bytes
    }

    companion object {
        fun read(json: String) = Json.decodeFromString<Packs>(json)
    }
}
