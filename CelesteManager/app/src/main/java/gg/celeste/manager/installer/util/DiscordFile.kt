package gg.celeste.manager.installer.util

import com.android.apksig.ApkVerifier
import com.android.apksig.apk.ApkUtils
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.zip.ZipFile

/** Discord's files come by way of somebody else's tracker: only what Discord itself signed, in the version asked for, is taken */
object DiscordFile {
    // CN=Jason Citron, O=Hammer and Chisel
    private const val SIGNER = "3c39d23cf9367849a5c699395647fe0e5bfea5a1f1f40d8c717ddc70f8bfa113"

    fun check(apk: File, version: String) {
        val result = ApkVerifier.Builder(apk).setMinCheckedPlatformVersion(28).build().verify()
        check(result.isVerified) { "${apk.name} is not signed as it should be: ${result.errors.joinToString()}" }
        val signers = result.signerCertificates.map { sha256(it.encoded) }
        check(signers == listOf(SIGNER)) { "${apk.name} is not signed by Discord but by $signers" }
        val found = ZipFile(apk).use { zip ->
            val manifest = zip.getInputStream(zip.getEntry("AndroidManifest.xml")).readBytes()
            ApkUtils.getVersionCodeFromBinaryAndroidManifest(ByteBuffer.wrap(manifest))
        }
        check(found.toString() == version) { "${apk.name} is version $found, $version was asked for" }
    }

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
